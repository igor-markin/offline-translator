package com.markin.tirgum

import java.io.File

/**
 * The translator: Firefox's engine with Mozilla's models, Hebrew and English into Russian. Hebrew goes through English
 * (Mozilla trains only pairs with English, as Firefox does), then the dictionary fixes the Russian ([Glossary]).
 *
 * A message is cut into pieces: by lines, and around links and @names, which stay as they are. Each piece is
 * translated from its own language (a Russian line stays Russian), all pieces of one message in one batch.
 * Calls are serialized: one at a time; several messages can go in one call ([translateBatch]).
 */
class Engine(private val dirs: () -> Map<String, File>, private val rules: () -> List<Rule>) : AutoCloseable {
    private val models = HashMap<String, Long>()
    private var loadedFrom: Map<String, File> = emptyMap()

    /** Loads the models that are here now (again when a download added one). */
    @Synchronized
    fun ensureLoaded(): Set<String> {
        val now = dirs()
        if (now != loadedFrom) {
            val t0 = System.nanoTime()
            close()
            for ((pair, dir) in now) models[pair] = NativeBergamot.load(config(dir))
            loadedFrom = now
            loadMs += (System.nanoTime() - t0) / 1_000_000
        }
        return models.keys
    }

    /** Milliseconds spent loading models since the last [translateBatch] took them (journal of 08.12: slow first call). */
    private var loadMs = 0L

    /** `from` → `to` is possible with the models here. */
    @Synchronized
    fun can(from: String, to: String): Boolean = from == to || route(from, to) != null

    private fun route(from: String, to: String): Pair<Long, Long>? {
        ensureLoaded()
        if (from == "en") return models["en$to"]?.let { it to 0L }
        if (to == "en") return models["${from}en"]?.let { it to 0L }
        val a = models["${from}en"] ?: return null
        val b = models["en$to"] ?: return null
        return a to b
    }

    /** A translation and, for Hebrew, the English between the two models (with the dictionary's marks), for the journal. */
    data class Result(val text: String, val english: String?, val cached: Boolean = false, val loadMs: Long = 0)

    /**
     * The last translations: Forkgram asks again for the same message when it is scrolled back (journal of 07.12: 49
     * requests, 26 different texts, an ad 11 times), and a repeat now costs nothing.
     */
    private val cache = object : LinkedHashMap<String, Result>(CACHE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Result>?) = size > CACHE
    }

    /**
     * [text] into [to]. [from] is a hint for pieces whose language is not clear; null or empty: by the letters.
     * Throws [Unavailable] when a piece needs a model that is not here.
     */
    fun translate(text: String, from: String?, to: String): String = translateTraced(text, from, to).text

    /** As [translate], with the English of the Hebrew pieces; a repeat of a recent call comes from the cache. */
    fun translateTraced(text: String, from: String?, to: String): Result = translateBatch(listOf(text), from, to)[0]

    /**
     * Several messages in one call of the engine: Forkgram asks for a screenful at once, and one batch is faster than
     * the same messages one by one (Mac 08.12, big he→en on 4 cores: 1,0 s a message in a batch, 1,3 s alone). Each
     * from the cache when it is there. [Result.loadMs] of the first: the models loaded for this call.
     */
    @Synchronized
    fun translateBatch(texts: List<String>, from: String?, to: String): List<Result> {
        val rules = if (to == "ru") rules() else emptyList()
        ensureLoaded()
        val load = loadMs.also { loadMs = 0 }
        fun key(text: String) = "${from ?: ""}|$to|${System.identityHashCode(rules)}|$loadedFrom|$text"
        val out = texts.map { t -> cache[key(t)]?.copy(cached = true) }.toMutableList()
        val todo = out.indices.filter { out[it] == null }.map { texts[it] }.distinct()
        if (todo.isNotEmpty()) {
            val done = todo.zip(work(todo, from, to, rules)).toMap()
            for ((t, r) in done) cache[key(t)] = r
            for (i in out.indices) if (out[i] == null) out[i] = done[texts[i]]
        }
        return out.mapIndexed { i, r -> if (i == 0 && load > 0) r!!.copy(loadMs = load) else r!! }
    }

    /**
     * The speed test on the screen: [text] into Russian once to warm up, then once per count of [cores], milliseconds
     * each, past the cache. The engine is left with [after] cores.
     */
    @Synchronized
    fun measure(text: String, cores: List<Int>, after: Int): List<Pair<Int, Long>> {
        val rules = rules()
        ensureLoaded()
        try {
            NativeBergamot.setThreads(cores.first())
            work(listOf(text), "he", "ru", rules)
            return cores.map { n ->
                NativeBergamot.setThreads(n)
                val t0 = System.nanoTime()
                work(listOf(text), "he", "ru", rules)
                n to (System.nanoTime() - t0) / 1_000_000
            }
        } finally {
            NativeBergamot.setThreads(after)
        }
    }

    /** A piece to translate: which message, which piece of it, its text. */
    private class Ref(val message: Int, val index: Int, val text: String)

    private fun work(texts: List<String>, from: String?, to: String, rules: List<Rule>): List<Result> {
        val pieces = texts.map { Text.split(it) }
        val refs = pieces.flatMapIndexed { m, list ->
            list.withIndex().filter { it.value.translate }.map { Ref(m, it.index, it.value.text) }
        }
        val jobs = refs.groupBy { Text.language(it.text, from) }
        val out = pieces.map { list -> list.map { it.text }.toMutableList() }
        val english = pieces.map { list -> list.map { it.text }.toMutableList() }
        val hebrew = BooleanArray(texts.size)
        for ((lang, items) in jobs) {
            if (lang == to) continue
            val (a, b) = route(lang, to) ?: throw Unavailable(lang)
            val src = items.map { it.text }
            val done = when {
                to != "ru" -> run(a, b, src)
                lang == "en" -> toRussian(a, src.map { Item(it) }, rules)
                b == 0L -> run(a, 0, src)
                else -> {
                    val en = toEnglish(a, src, rules)
                    for ((k, item) in items.withIndex()) {
                        english[item.message][item.index] = en[k].text
                        hebrew[item.message] = true
                    }
                    toRussian(b, en, rules)
                }
            }.toMutableList<String?>()
            // marks lost at every try: the piece plainly, without the dictionary's marks
            val lost = done.indices.filter { done[it] == null }
            if (lost.isNotEmpty()) {
                val plain = run(a, b, lost.map { src[it] })
                for ((j, k) in lost.withIndex()) done[k] = plain[j]
            }
            for ((k, item) in items.withIndex()) {
                out[item.message][item.index] = if (to == "ru") Glossary.fixRussian(done[k]!!, rules) else done[k]!!
            }
        }
        return texts.indices.map { m ->
            val p = pieces[m]
            fun join(list: List<String>) = p.indices.joinToString("") { p[it].before + list[it] + p[it].after }
            Result(join(out[m]), if (hebrew[m]) join(english[m]) else null)
        }
    }

    /** English on its way to Russian: the text and the Russian of the marks in it (9301…). */
    private class Item(val text: String, val ru: List<String> = emptyList())

    /** Hebrew into English with the Hebrew rules; a piece that lost a mark is translated again without them. */
    private fun toEnglish(model: Long, texts: List<String>, rules: List<Rule>): List<Item> {
        val marked = texts.map { Glossary.mark(it, rules, Stage.HE) }
        val en = run(model, 0, marked.map { it.first })
        val items = en.indices.map { Item(en[it], marked[it].second) }.toMutableList()
        val lost = items.indices.filter { !Glossary.keeps(items[it].text, items[it].ru) }
        if (lost.isNotEmpty()) {
            val plain = run(model, 0, lost.map { texts[it] })
            for ((j, k) in lost.withIndex()) items[k] = Item(plain[j])
        }
        return items
    }

    /**
     * English into Russian with the English rules, marks numbered after those already in the English. A piece that
     * lost a mark goes again with only the in-place English fixes; null when even that loses a Hebrew mark.
     */
    private fun toRussian(model: Long, items: List<Item>, rules: List<Rule>): List<String?> {
        val marked = items.map { Glossary.mark(it.text, rules, Stage.EN, first = it.ru.size) }
        val out = run(model, 0, marked.map { it.first })
        val res = items.indices.map { Glossary.unmark(out[it], items[it].ru + marked[it].second) }.toMutableList()
        val noMarks = rules.filter { it.stage == Stage.EN && !it.mark }
        val again = res.indices.filter { res[it] == null }
        if (again.isNotEmpty()) {
            val texts = again.map { Glossary.mark(items[it].text, noMarks, Stage.EN).first }
            val out2 = run(model, 0, texts)
            for ((j, k) in again.withIndex()) res[k] = Glossary.unmark(out2[j], items[k].ru)
        }
        return res
    }

    private fun run(a: Long, b: Long, texts: List<String>): List<String> =
        NativeBergamot.translateMany(a, b, texts.toTypedArray()).map { (it ?: "").trim() }

    class Unavailable(val language: String) : Exception("Нет модели для языка $language")

    @Synchronized
    override fun close() {
        for (m in models.values) NativeBergamot.free(m)
        models.clear()
        cache.clear()
        loadedFrom = emptyMap()
    }

    companion object {
        const val CACHE = 300

        /**
         * As Firefox runs these models, but max-length-factor 3 (Hebrew Live 06.12: with 2 a one-word source is cut,
         * «שלום» → «Здравству»).
         */
        fun config(dir: File): String {
            val d = dir.absolutePath
            // OPUS-MT big (Helsinki-NLP, Tirgum 1.0.5): its own source and target vocabularies, no shortlist, no
            // precomputed alphas; Mozilla's models: one vocabulary, a shortlist, alphas
            val split = File(dir, "src.spm").isFile
            val lines = mutableListOf("models: [$d/model.bin]")
            lines += if (split) "vocabs: [$d/src.spm, $d/trg.spm]" else "vocabs: [$d/vocab.spm, $d/vocab.spm]"
            if (File(dir, "lex.bin").isFile) lines += "shortlist: [$d/lex.bin, false]"
            lines += listOf(
                "beam-size: 1", "normalize: 1.0", "word-penalty: 0", "max-length-break: 128", "mini-batch-words: 1024",
                "workspace: 128", "max-length-factor: 3.0", "skip-cost: true", "cpu-threads: 0", "quiet: true",
                "quiet-translation: true", "gemm-precision: " + (if (split) "int8shiftAll" else "int8shiftAlphaAll"),
                "alignment: soft",
            )
            return lines.joinToString("\n")
        }
    }
}

/** Cutting a message into pieces, and the language of a piece. */
object Text {
    /** A piece: its text without the spaces around it, and whether it is translated at all. */
    data class Piece(val before: String, val text: String, val after: String, val translate: Boolean)

    /**
     * Links, t.me, @names, e-mail, emoji: kept as they are. Emoji went through the models broken (journal of 07.12:
     * «7️⃣2️⃣0️⃣2️⃣» → «7️ 👍2️2️2️👍», «➕» → «?», «🥂✨» → «↓»): en→ru loses or swaps them, so they skip both models.
     */
    private val KEEP = Regex(
        "(?:https?://|www\\.|t\\.me/)\\S+|(?<![\\p{L}\\p{N}])@[A-Za-z0-9_]{3,}|[\\w.+-]+@[\\w-]+\\.[\\w.]+|" +
            "(?:[0-9#*]\\uFE0F?\\u20E3|[\\p{So}\\x{1F1E6}-\\x{1F1FF}][\\uFE0F\\u200D\\x{1F3FB}-\\x{1F3FF}\\p{So}]*)+",
    )

    fun split(text: String): List<Piece> {
        val out = mutableListOf<Piece>()
        val lines = text.split("\n")
        for ((li, line) in lines.withIndex()) {
            var at = 0
            for (m in KEEP.findAll(line)) {
                add(out, line.substring(at, m.range.first))
                out += Piece("", m.value, "", false)
                at = m.range.last + 1
            }
            add(out, line.substring(at))
            if (li < lines.size - 1) out += Piece("", "\n", "", false)
        }
        return out
    }

    private fun add(out: MutableList<Piece>, s: String) {
        if (s.isEmpty()) return
        val start = s.indexOfFirst { !it.isWhitespace() && !isInvisible(it) }
        if (start < 0) { out += Piece("", s, "", false); return }
        val end = s.indexOfLast { !it.isWhitespace() && !isInvisible(it) } + 1
        var before = s.substring(0, start)
        var core = s.substring(start, end)
        // a list mark stays as it is
        BULLET.find(core)?.let { if (it.range.last + 1 < core.length) { before += it.value; core = core.substring(it.range.last + 1) } }
        // «דיווח: …», «ארה"ב: …»: the second model drops a short heading before a colon («Report: Major General…»
        // → «Ницан Алон…», measured 07.12), so the heading goes as a piece of its own
        val head = HEAD.find(core)
        if (head != null) {
            out += Piece(before, head.groupValues[1], "", true)
            before = head.groupValues[2]
            core = core.substring(head.range.last + 1)
        }
        out += Piece(before, core, s.substring(end), core.any { it.isLetter() })
    }

    private val BULLET = Regex("^[-–—•*·]\\s+")
    private val HEAD = Regex("^([^\\s:]+(?:\\s[^\\s:]+){0,2}:)(\\s+)(?=\\S+(?:\\s+\\S+){2})")

    private fun isInvisible(c: Char) = c == '​' || c == '‎' || c == '‏' || c == '﻿'

    /** "he" with Hebrew letters, "ru" when mostly Cyrillic, else the hint (when English or not given: "en"). */
    fun language(text: String, hint: String?): String {
        val letters = text.filter { it.isLetter() }
        if (letters.any { it in 'א'..'ת' }) return "he"
        if (letters.isNotEmpty() && letters.count { it in 'Ѐ'..'ӿ' } >= letters.length * 0.6) return "ru"
        return if (hint == "ru" || hint == "he" || hint.isNullOrEmpty()) "en" else hint
    }

    /** Telegram's and Android's codes as this app's («iw» is old Java for Hebrew). */
    fun code(lang: String?): String? = when (val l = lang?.lowercase()?.substringBefore('-')?.substringBefore('_')) {
        null, "", "auto", "und" -> null
        "iw" -> "he"
        else -> l
    }
}
