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
 */
class TranslationService : Service() {
    private val worker = Executors.newSingleThreadExecutor()

    override fun onBind(intent: Intent?): IBinder = binder

    private val binder = object : ITranslationService.Stub() {
        override fun translate(text: String?, fromLanguage: String?, toLanguage: String?, callback: ITranslationCallback?) {
            if (text == null || callback == null) return
            val app = Tirgum.get(this@TranslationService)
            worker.execute {
                val to = Text.code(toLanguage) ?: "ru"
                val t0 = System.nanoTime()
                fun ms() = (System.nanoTime() - t0) / 1_000_000
                try {
                    val res = app.engine.translateTraced(text, Text.code(fromLanguage), to)
                    Log.d(TAG, "translated ${text.length} chars ${fromLanguage ?: "?"}→$to in ${ms()} ms")
                    app.stats.record(text.length, ms(), null)
                    keep(app, text, fromLanguage, to, ms(), res.text, null, res)
                    callback.onTranslationResult(app.signed(res.text))
                } catch (e: Engine.Unavailable) {
                    app.stats.record(text.length, ms(), e.message)
                    keep(app, text, fromLanguage, to, ms(), null, e.message)
                    callback.onTranslationError(error(ErrorType.DETECTED_BUT_UNAVAILABLE, e.language, e.message))
                } catch (e: Throwable) {
                    Log.e(TAG, "translate failed", e)
                    app.stats.record(text.length, ms(), e.message ?: e.toString())
                    keep(app, text, fromLanguage, to, ms(), null, e.message ?: e.toString())
                    callback.onTranslationError(error(ErrorType.UNEXPECTED, null, e.message))
                }
            }
        }
    }

    /** Into the journal; a journal that cannot be written does not stop the translation. */
    private fun keep(
        app: Tirgum, text: String, from: String?, to: String, ms: Long, out: String?, error: String?,
        res: Engine.Result? = null,
    ) {
        if (!app.journaling) return
        try {
            val model = if (res?.english != null) app.hebrewModel() else null
            app.journal.add(text, from, to, ms, out, error, app.version, res?.english, model, res?.cached == true, app.threads)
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
