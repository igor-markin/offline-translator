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

    companion object {
        @Volatile private var instance: Tirgum? = null
        fun get(context: Context): Tirgum = instance ?: synchronized(this) {
            instance ?: Tirgum(context.applicationContext).also { instance = it }
        }
    }
}
