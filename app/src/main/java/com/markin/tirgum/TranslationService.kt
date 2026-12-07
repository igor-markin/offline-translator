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
                try {
                    val t0 = System.nanoTime()
                    val out = app.engine.translate(text, Text.code(fromLanguage), to)
                    Log.d(TAG, "translated ${text.length} chars ${fromLanguage ?: "?"}→$to in ${(System.nanoTime() - t0) / 1_000_000} ms")
                    callback.onTranslationResult(out)
                } catch (e: Engine.Unavailable) {
                    callback.onTranslationError(error(ErrorType.DETECTED_BUT_UNAVAILABLE, e.language, e.message))
                } catch (e: Throwable) {
                    Log.e(TAG, "translate failed", e)
                    callback.onTranslationError(error(ErrorType.UNEXPECTED, null, e.message))
                }
            }
        }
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
