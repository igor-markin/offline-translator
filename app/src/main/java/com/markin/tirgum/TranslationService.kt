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
 * later). The requests wait in a queue, and the ones waiting when the engine is free go in one batch of up to
 * [BATCH]: the first message of a screen comes alone and fast, the rest together.
 */
class TranslationService : Service() {
    private val worker = Executors.newSingleThreadExecutor()

    private class Request(val text: String, val from: String?, val to: String, val callback: ITranslationCallback) {
        val at = System.nanoTime()
    }

    private val queue = ArrayDeque<Request>()

    override fun onBind(intent: Intent?): IBinder = binder

    private val binder = object : ITranslationService.Stub() {
        override fun translate(text: String?, fromLanguage: String?, toLanguage: String?, callback: ITranslationCallback?) {
            if (text == null || callback == null) return
            synchronized(queue) { queue.addLast(Request(text, fromLanguage, Text.code(toLanguage) ?: "ru", callback)) }
            worker.execute { next() }
        }
    }

    /** The requests waiting now with the languages of the first, up to [BATCH], through the engine together. */
    private fun next() {
        val batch = synchronized(queue) {
            val first = queue.firstOrNull() ?: return
            val same = queue.filter { it.from == first.from && it.to == first.to }.take(BATCH)
            queue.removeAll(same.toSet())
            same
        }
        run(batch)
    }

    private fun run(batch: List<Request>) {
        val app = Tirgum.get(this)
        val first = batch[0]
        val t0 = System.nanoTime()
        fun ms() = (System.nanoTime() - t0) / 1_000_000
        try {
            val res = app.engine.translateBatch(batch.map { it.text }, Text.code(first.from), first.to)
            val ms = ms()
            Log.d(TAG, "translated ${batch.size} messages, ${batch.sumOf { it.text.length }} chars ${first.from ?: "?"}→${first.to} in $ms ms")
            for ((req, r) in batch.zip(res)) {
                app.stats.record(req.text.length, ms, null)
                keep(app, req, t0, ms, r.text, null, r, batch.size)
                answer { req.callback.onTranslationResult(app.signed(r.text)) }
            }
        } catch (e: Throwable) {
            // one message of a batch may need a model that is not here: each alone, with its own answer
            if (batch.size > 1) { for (req in batch) run(listOf(req)); return }
            val message = if (e is Engine.Unavailable) e.message else e.message ?: e.toString()
            if (e !is Engine.Unavailable) Log.e(TAG, "translate failed", e)
            app.stats.record(first.text.length, ms(), message)
            keep(app, first, t0, ms(), null, message)
            answer {
                if (e is Engine.Unavailable) first.callback.onTranslationError(error(ErrorType.DETECTED_BUT_UNAVAILABLE, e.language, e.message))
                else first.callback.onTranslationError(error(ErrorType.UNEXPECTED, null, e.message))
            }
        }
    }

    /** Forkgram may be gone by now: its answer is lost, the next requests still go. */
    private fun answer(call: () -> Unit) {
        try { call() } catch (e: Exception) { Log.w(TAG, "callback failed", e) }
    }

    /** Into the journal; a journal that cannot be written does not stop the translation. */
    private fun keep(
        app: Tirgum, req: Request, t0: Long, ms: Long, out: String?, error: String?, res: Engine.Result? = null,
        batch: Int = 1,
    ) {
        if (!app.journaling) return
        try {
            val model = if (res?.english != null) app.hebrewModel() else null
            app.journal.add(
                req.text, req.from, req.to, ms, out, error, app.version, res?.english, model, res?.cached == true,
                app.threads, wait = (t0 - req.at) / 1_000_000, batch = batch, loadMs = res?.loadMs ?: 0,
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
        super.onDestroy()
    }

    companion object {
        const val TAG = "Tirgum"

        /** Messages in one batch at most: more would hold back the first ones of a screen. */
        const val BATCH = 4
    }
}
