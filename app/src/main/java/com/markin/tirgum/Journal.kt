package com.markin.tirgum

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The last [KEEP] translations for Forkgram, the source and the result, so Igor can send them for review (07.12:
 * «надо накопить переводы, чтобы потом показать тебе»). A text file in the app's external folder: the share button
 * sends it, and `adb pull /sdcard/Android/data/dev.davidv.translator/files/journal.txt` reads it from the Mac.
 * Nothing leaves the phone by itself.
 */
class Journal(val file: File) {
    @Synchronized
    fun add(
        source: String, from: String?, to: String, ms: Long, result: String?, error: String?, version: String,
        english: String? = null, model: String? = null, cached: Boolean = false, threads: Int? = null,
        wait: Long? = null, loadMs: Long = 0, joined: Boolean = false, idleMin: Long? = null,
    ) {
        val time = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.US).format(Date())
        // the wait in the queue and the loading of the models are apart from the engine's time (journal of 08.12:
        // 8 messages at once, and 3 s for 64 letters after a pause)
        val extra = (if (model != null) " · he→en $model" else "") + (if (threads != null) " · ядер $threads" else "") +
            // journal of 1.0.9: a repeat that waited for the same text in the engine said «из кэша», and it is not
            (if (cached) " · из кэша" else "") + (if (joined) " · ждал такой же перевод" else "") +
            (if (idleMin != null && idleMin > 0) " · простой $idleMin мин" else "") +
            (if (wait != null && wait > 0) " · очередь $wait мс" else "") + (if (loadMs > 0) " · загрузка $loadMs мс" else "")
        val head = "$HEAD $time · ${from ?: "?"}→$to · $ms мс$extra · Tirgum $version"
        // the English between the two models shows which model made a mistake (Igor 08.12)
        val en = if (english != null) "\n$ENGLISH\n$english" else ""
        val body = if (error != null) "$source$en\n$SPLIT\n⚠️ Ошибка: $error" else "$source$en\n$SPLIT\n$result"
        val entries = (read() + "$head\n$body").takeLast(KEEP)
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(entries.joinToString("\n\n") + "\n")
        tmp.renameTo(file)
    }

    /** The entries, oldest first. */
    @Synchronized
    fun read(): List<String> {
        if (!file.isFile) return emptyList()
        return split(file.readText())
    }

    fun count() = read().size

    @Synchronized
    fun clear() { file.delete() }

    companion object {
        const val KEEP = 200
        const val HEAD = "═════"
        const val SPLIT = "───── перевод ─────"
        const val ENGLISH = "───── английский ─────"

        fun split(text: String): List<String> {
            val out = mutableListOf<String>()
            var cur: StringBuilder? = null
            for (line in text.lines()) {
                if (line.startsWith("$HEAD ")) { cur?.let { out += it.toString().trimEnd() }; cur = StringBuilder(line) }
                else cur?.append('\n')?.append(line)
            }
            cur?.let { out += it.toString().trimEnd() }
            return out
        }
    }
}
