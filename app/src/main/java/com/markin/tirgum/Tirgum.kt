package com.markin.tirgum

import android.content.Context
import java.io.File

/** What the screen and the service share in the app's process: the models, the dictionary and the translator. */
class Tirgum private constructor(context: Context) {
    val store = ModelStore(context.filesDir)
    val glossaryFile = File(context.filesDir, "glossary.txt")

    @Volatile private var cached: Pair<Long, List<Rule>>? = null

    /** The user's rules (read again when the file changed), then the built-in ones. */
    fun rules(): List<Rule> {
        val stamp = if (glossaryFile.isFile) glossaryFile.lastModified() + glossaryFile.length() else 0L
        cached?.let { if (it.first == stamp) return it.second }
        val user = if (glossaryFile.isFile) Glossary.parse(glossaryFile.readText()).first else emptyList()
        val all = user + Glossary.BUILT_IN
        cached = stamp to all
        return all
    }

    val engine = Engine({ store.dirs() }, { rules() })

    /** What Forkgram asked of the service: the screen shows it, so it is clear who translates. */
    val stats = Stats(context.getSharedPreferences("stats", Context.MODE_PRIVATE))

    companion object {
        @Volatile private var instance: Tirgum? = null
        fun get(context: Context): Tirgum = instance ?: synchronized(this) {
            instance ?: Tirgum(context.applicationContext).also { instance = it }
        }
    }
}

/** Count of the service's translations, and the last one: when, how long, how many characters, or its error. */
class Stats(private val prefs: android.content.SharedPreferences) {
    data class Last(val count: Int, val at: Long, val chars: Int, val ms: Long, val error: String?)

    @Synchronized
    fun record(chars: Int, ms: Long, error: String?) {
        prefs.edit()
            .putInt("count", prefs.getInt("count", 0) + 1)
            .putLong("at", System.currentTimeMillis())
            .putInt("chars", chars)
            .putLong("ms", ms)
            .putString("error", error)
            .apply()
    }

    fun last() = Last(
        prefs.getInt("count", 0), prefs.getLong("at", 0), prefs.getInt("chars", 0), prefs.getLong("ms", 0),
        prefs.getString("error", null),
    )
}
