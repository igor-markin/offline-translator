package com.markin.tirgum

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import dev.davidv.translator.ErrorType
import dev.davidv.translator.ITranslationCallback
import dev.davidv.translator.ITranslationService
import dev.davidv.translator.TranslationError
import java.util.concurrent.Executors

/**
 * The service Forkgram binds to: the interface of Offline Translator (dev.davidv.translator.ITranslationService),
 * so Forkgram's «Offline Translator» engine reaches this app. One translation at a time, off the binder thread.
 *
 * Forkgram asks for a screenful of messages at once (journal of 08.12: 8 messages at 16:13:34, the last ready 16 s
 * later), so the journal shows how long each waited. Several messages in one call of the engine were tried (Mac
 * 08.12, big he→en, 29 messages): not faster (35,8 s against 35,1 s) and a different Russian in 26 of 29, so no.
 *
 * Journal of 1.0.8 (08.12 18:55): 26 requests in 5 s, 19 of them already translated, and those waited 4,1–4,7 s in
 * the queue. So a repeat is answered from the cache right away, and a text already waiting in the queue is not
 * queued again: it gets the answer of the one in the queue. The order the engine takes texts in: [Queue].
 */
class TranslationService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    /** The journal file is written whole: off the binder thread for the answers from the cache. */
    private val writer = Executors.newSingleThreadExecutor()

    /** Texts waiting for the engine and in it, under its own lock. */
    private val queue = Queue<Request>()

    /** When the engine last finished a translation: the journal's «простой» (journal of 1.0.9: slower after a pause). */
    @Volatile private var lastDone = 0L

    private class Request(val text: String, val from: String?, val to: String, val callback: ITranslationCallback) {
        val at = System.nanoTime()
        val key = "${from ?: ""}|$to|$text"
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private val binder = object : ITranslationService.Stub() {
        override fun translate(text: String?, fromLanguage: String?, toLanguage: String?, callback: ITranslationCallback?) {
            if (text == null || callback == null) return
            val req = Request(text, fromLanguage, Text.code(toLanguage) ?: "ru", callback)
            if (fromCache(req)) return
            if (synchronized(queue) { queue.add(req.key, req.text.length, req) }) worker.execute { next() }
        }
    }

    /** A repeat of a recent translation, answered at once; false when it has to be translated. */
    private fun fromCache(req: Request): Boolean {
        val app = Tirgum.get(this)
        val res = try { app.engine.cached(req.text, Text.code(req.from), req.to) } catch (e: Throwable) { null } ?: return false
        app.stats.record(req.text.length, 0, null)
        answer { req.callback.onTranslationResult(app.signed(res.text)) }
        val t = System.nanoTime()
        writer.execute { keep(app, req, t, 0, res.text, null, res) }
        return true
    }

    /** One task per new text; each takes whichever text [Queue] puts first now, not necessarily its own. */
    private fun next() {
        val req = synchronized(queue) { queue.take() }?.second ?: return
        run(req)
    }

    private fun run(req: Request) {
        val app = Tirgum.get(this)
        val t0 = System.nanoTime()
        val idle = if (lastDone == 0L) null else (t0 - lastDone) / 60_000_000_000
        fun ms() = (System.nanoTime() - t0) / 1_000_000
        var res: Engine.Result? = null
        var failure: Throwable? = null
        try {
            res = app.engine.translateTraced(req.text, Text.code(req.from), req.to)
            Log.d(TAG, "translated ${req.text.length} chars ${req.from ?: "?"}→${req.to} in ${ms()} ms")
        } catch (e: Throwable) {
            if (e !is Engine.Unavailable) Log.e(TAG, "translate failed", e)
            failure = e
        }
        val ms = ms()
        val end = System.nanoTime()
        lastDone = end
        // the first in the list is this request; the others came while it waited and get the same answer
        val all = synchronized(queue) { queue.done(req.key) }.ifEmpty { listOf(req) }
        for ((i, r) in all.withIndex()) {
            val first = i == 0
            val took = if (first) ms else 0
            // the journal's «очередь»: for the first, until the engine took it; for the others, the whole wait
            val from = if (first) t0 else end
            val done = res
            if (done != null) {
                app.stats.record(r.text.length, took, null)
                answer { r.callback.onTranslationResult(app.signed(done.text)) }
                keep(app, r, from, took, done.text, null, done.copy(loadMs = if (first) done.loadMs else 0), joined = !first,
                    idle = if (first) idle else null)
                continue
            }
            val e = failure!!
            val message = if (e is Engine.Unavailable) e.message else e.message ?: e.toString()
            app.stats.record(r.text.length, took, message)
            answer {
                r.callback.onTranslationError(
                    if (e is Engine.Unavailable) error(ErrorType.DETECTED_BUT_UNAVAILABLE, e.language, e.message)
                    else error(ErrorType.UNEXPECTED, null, e.message),
                )
            }
            keep(app, r, from, took, null, message, joined = !first)
        }
    }

    /** Forkgram may be gone by now: its answer is lost, the next requests still go. */
    private fun answer(call: () -> Unit) {
        try { call() } catch (e: Exception) { Log.w(TAG, "callback failed", e) }
    }

    /** Into the journal; a journal that cannot be written does not stop the translation. */
    private fun keep(
        app: Tirgum, req: Request, t0: Long, ms: Long, out: String?, error: String?, res: Engine.Result? = null,
        joined: Boolean = false, idle: Long? = null,
    ) {
        if (!app.journaling) return
        try {
            val model = if (res?.english != null) app.hebrewModel() else null
            app.journal.add(
                req.text, req.from, req.to, ms, out, error, app.version, res?.english, model, res?.cached == true,
                app.threads, wait = (t0 - req.at) / 1_000_000, loadMs = res?.loadMs ?: 0, joined = joined, idleMin = idle,
            )
        }
        catch (e: Throwable) { Log.e(TAG, "journal failed", e) }
    }

    private fun error(type: Byte, language: String?, message: String?) = TranslationError().apply {
        this.type = type
        this.language = language
        this.message = message
    }

    override fun onDestroy() {
        worker.shutdown()
        writer.shutdown()
        super.onDestroy()
    }

    companion object { const val TAG = "Tirgum" }
}
