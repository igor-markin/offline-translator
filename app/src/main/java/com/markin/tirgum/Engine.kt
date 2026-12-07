package com.markin.tirgum

import java.io.File

/**
 * The translator: Firefox's engine with Mozilla's models, Hebrew and English into Russian. Hebrew goes through English
 * (Mozilla trains only pairs with English, as Firefox does), then the dictionary fixes the Russian ([Glossary]).
 *
 * A message is cut into pieces: by lines, and around links and @names, which stay as they are. Each piece is
 * translated from its own language (a Russian line stays Russian), all pieces of one message in one batch.
 * Calls are serialized: one at a time.
 */
class Engine(private val dirs: () -> Map<String, File>, private val rules: () -> List<Rule>) : AutoCloseable {
    private val models = HashMap<String, Long>()
    private var loadedFrom: Map<String, File> = emptyMap()

    /** Loads the models that are here now (again when a download added one). */
    @Synchronized
    fun ensureLoaded(): Set<String> {
        val now = dirs()
        if (now != loadedFrom) {
            close()
            for ((pair, dir) in now) models[pair] = NativeBergamot.load(config(dir))
            loadedFrom = now
        }
        return models.keys
    }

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

    /**
     * [text] into [to]. [from] is a hint for pieces whose language is not clear; null or empty: by the letters.
     * Throws [Unavailable] when a piece needs a model that is not here.
     */
    @Synchronized
    fun translate(text: String, from: String?, to: String): String {
        val pieces = Text.split(text)
        val rules = rules()
        // by language: the pieces and their marks
        val jobs = pieces.withIndex().filter { it.value.translate }.groupBy { Text.language(it.value.text, from) }
        val out = pieces.map { it.text }.toMutableList()
        for ((lang, items) in jobs) {
            if (lang == to) continue
            val (a, b) = route(lang, to) ?: throw Unavailable(lang)
            val marked = items.map { if (lang == "he" && to == "ru") Glossary.mark(it.value.text, rules) else it.value.text to emptyList() }
            val first = run(a, b, marked.map { it.first })
            val again = mutableListOf<Int>()
            for ((k, item) in items.withIndex()) {
                val terms = marked[k].second
                val res = if (terms.isEmpty()) first[k] else Glossary.unmark(first[k], terms)
                if (res == null) again += k else out[item.index] = res
            }
            if (again.isNotEmpty()) {
                // a mark lost on the way: those pieces without the Hebrew terms
                val plain = run(a, b, again.map { items[it].value.text })
                for ((j, k) in again.withIndex()) out[items[k].index] = plain[j]
            }
            if (to == "ru") for (item in items) out[item.index] = Glossary.fixRussian(out[item.index], rules)
        }
        return pieces.indices.joinToString("") { pieces[it].before + out[it] + pieces[it].after }
    }

    private fun run(a: Long, b: Long, texts: List<String>): List<String> =
        NativeBergamot.translateMany(a, b, texts.toTypedArray()).map { (it ?: "").trim() }

    class Unavailable(val language: String) : Exception("Нет модели для языка $language")

    @Synchronized
    override fun close() {
        for (m in models.values) NativeBergamot.free(m)
        models.clear()
        loadedFrom = emptyMap()
    }

    companion object {
        /**
         * As Firefox runs these models, but max-length-factor 3 (Hebrew Live 06.12: with 2 a one-word source is cut,
         * «שלום» → «Здравству»).
         */
        fun config(dir: File): String {
            val d = dir.absolutePath
            return """
                models: [$d/model.bin]
                vocabs: [$d/vocab.spm, $d/vocab.spm]
                shortlist: [$d/lex.bin, false]
                beam-size: 1
                normalize: 1.0
                word-penalty: 0
                max-length-break: 128
                mini-batch-words: 1024
                workspace: 128
                max-length-factor: 3.0
                skip-cost: true
                cpu-threads: 0
                quiet: true
                quiet-translation: true
                gemm-precision: int8shiftAlphaAll
                alignment: soft
            """.trimIndent()
        }
    }
}

/** Cutting a message into pieces, and the language of a piece. */
object Text {
    /** A piece: its text without the spaces around it, and whether it is translated at all. */
    data class Piece(val before: String, val text: String, val after: String, val translate: Boolean)

    /** Links, t.me, @names, e-mail: kept as they are. */
    private val KEEP = Regex("(?:https?://|www\\.|t\\.me/)\\S+|(?<![\\p{L}\\p{N}])@[A-Za-z0-9_]{3,}|[\\w.+-]+@[\\w-]+\\.[\\w.]+")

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
        val core = s.substring(start, end)
        out += Piece(s.substring(0, start), core, s.substring(end), core.any { it.isLetter() })
    }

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
