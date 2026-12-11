package com.markin.tirgum

import android.content.Context
import java.io.File

/** What the screen and the service share in the app's process: the models, the dictionary and the translator. */
class Tirgum private constructor(context: Context) {
    val store = ModelStore(context.filesDir)
    val glossaryFile = File(context.filesDir, "glossary.txt")

    @Volatile private var cached: Pair<Long, List<Rule>>? = null

    init {
        // the dictionary shared with Hebrew Live and Chrome; without the file the app works with its own rules as before
        runCatching { SharedTerms.load(context.assets.open("tirgum-core/terms.tsv").bufferedReader().readText()) }
    }

    /** The user's rules (read again when the file changed), then the built-in ones. */
    fun rules(): List<Rule> {
        val stamp = if (glossaryFile.isFile) glossaryFile.lastModified() + glossaryFile.length() else 0L
        cached?.let { if (it.first == stamp) return it.second }
        val user = if (glossaryFile.isFile) Glossary.parse(glossaryFile.readText()).first else emptyList()
        val all = user + Glossary.BUILT_IN
        cached = stamp to all
        return all
    }

    /**
     * The model folders the engine loads: Hebrew → English is Mozilla's tiny, or OPUS-MT big when it is chosen and
     * downloaded (Igor 08.12: a switch, tiny stays).
     */
    fun dirs(): Map<String, java.io.File> {
        val all = store.dirs().toMutableMap()
        val big = all.remove(Packs.HEEN_BIG.pair)
        if (bigHebrew && big != null) all["heen"] = big
        return all
    }

    /** Which Hebrew → English model translates now: «big» or «tiny». */
    fun hebrewModel(): String = if (bigHebrew && store.isReady(Packs.HEEN_BIG)) "big" else "tiny"

    val engine = Engine({ dirs() }, { rules() })

    /** What Forkgram asked of the service: the screen shows it, so it is clear who translates. */
    val stats = Stats(context.getSharedPreferences("stats", Context.MODE_PRIVATE))

    /** The last translations, source and result, for review (Igor 07.12). */
    val journal = Journal(File(context.getExternalFilesDir(null) ?: context.filesDir, "journal.txt"))

    private val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** A line at the end of every translation for Forkgram: by this app, which version (Igor 07.12). On by default. */
    var signature: Boolean
        get() = settings.getBoolean("signature", true)
        set(value) { settings.edit().putBoolean("signature", value).apply() }

    /** Hebrew → English through OPUS-MT big instead of Mozilla's tiny. Off by default. */
    var bigHebrew: Boolean
        get() = settings.getBoolean("bigHebrew", false)
        set(value) { settings.edit().putBoolean("bigHebrew", value).apply() }

    /** Keep [journal]. On by default. */
    var journaling: Boolean
        get() = settings.getBoolean("journal", true)
        set(value) { settings.edit().putBoolean("journal", value).apply() }

    /**
     * Cores of each matrix multiply in the engine (Igor 08.12: the big Hebrew model was slow on one core). 4 by
     * default; 1 is the engine as Firefox runs it.
     */
    var threads: Int
        get() = settings.getInt("threads", 4)
        set(value) {
            settings.edit().putInt("threads", value).apply()
            NativeBergamot.setThreads(value)
        }

    init {
        NativeBergamot.setThreads(threads)
    }

    val version: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"

    /** The signature itself: «— Tirgum 1.0.4 · офлайн». */
    fun signed(text: String) = if (signature && text.isNotBlank()) "$text\n\n— Tirgum $version · офлайн" else text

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
