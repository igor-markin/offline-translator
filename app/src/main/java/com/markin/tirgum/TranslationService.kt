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
 */
class TranslationService : Service() {
    private val worker = Executors.newSingleThreadExecutor()

    private class Request(val text: String, val from: String?, val to: String, val callback: ITranslationCallback) {
        val at = System.nanoTime()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private val binder = object : ITranslationService.Stub() {
        override fun translate(text: String?, fromLanguage: String?, toLanguage: String?, callback: ITranslationCallback?) {
            if (text == null || callback == null) return
            val req = Request(text, fromLanguage, Text.code(toLanguage) ?: "ru", callback)
            worker.execute { run(req) }
        }
    }

    private fun run(req: Request) {
        val app = Tirgum.get(this)
        val t0 = System.nanoTime()
        fun ms() = (System.nanoTime() - t0) / 1_000_000
        try {
            val res = app.engine.translateTraced(req.text, Text.code(req.from), req.to)
            Log.d(TAG, "translated ${req.text.length} chars ${req.from ?: "?"}→${req.to} in ${ms()} ms")
            app.stats.record(req.text.length, ms(), null)
            keep(app, req, t0, ms(), res.text, null, res)
            answer { req.callback.onTranslationResult(app.signed(res.text)) }
        } catch (e: Engine.Unavailable) {
            app.stats.record(req.text.length, ms(), e.message)
            keep(app, req, t0, ms(), null, e.message)
            answer { req.callback.onTranslationError(error(ErrorType.DETECTED_BUT_UNAVAILABLE, e.language, e.message)) }
        } catch (e: Throwable) {
            Log.e(TAG, "translate failed", e)
            app.stats.record(req.text.length, ms(), e.message ?: e.toString())
            keep(app, req, t0, ms(), null, e.message ?: e.toString())
            answer { req.callback.onTranslationError(error(ErrorType.UNEXPECTED, null, e.message)) }
        }
    }

    /** Forkgram may be gone by now: its answer is lost, the next requests still go. */
    private fun answer(call: () -> Unit) {
        try { call() } catch (e: Exception) { Log.w(TAG, "callback failed", e) }
    }

    /** Into the journal; a journal that cannot be written does not stop the translation. */
    private fun keep(
        app: Tirgum, req: Request, t0: Long, ms: Long, out: String?, error: String?, res: Engine.Result? = null,
    ) {
        if (!app.journaling) return
        try {
            val model = if (res?.english != null) app.hebrewModel() else null
            app.journal.add(
                req.text, req.from, req.to, ms, out, error, app.version, res?.english, model, res?.cached == true,
                app.threads, wait = (t0 - req.at) / 1_000_000, loadMs = res?.loadMs ?: 0,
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

    companion object { const val TAG = "Tirgum" }
}
