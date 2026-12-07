package com.markin.tirgum

/**
 * The dictionary of fixes (Igor 07.12: «нужны самые свежие модели и словарь»).
 *
 * Two kinds of rule:
 * - a Hebrew one ([Rule.source]): the Hebrew words go to the translator as a number mark it keeps as it is, and the
 *   mark becomes the Russian after it (the way of Hebrew Live's Terms). A mark lost on the way: that piece is translated
 *   again without the marks.
 * - a Russian one: a find and replace on the Russian result, for what Hebrew → English → Russian gets wrong
 *   («Шин Бет» → «ШАБАК»).
 *
 * Every rule matches whole words only. In the user's file a line is `left => right` (or `left = right`); a left side
 * with Hebrew letters is a Hebrew rule; `/…/` on the left is a regular expression, where `$1` on the right is its
 * first group.
 */
class Rule(val source: Boolean, val find: Regex, val replace: String, val line: String = "")

object Glossary {
    private const val HEBREW = "֐-׿"
    private const val PREFIXES = "ובלמהשכ"

    /** Whole words: no letter or digit right before or after. */
    private fun word(pattern: String) = "(?<![\\p{L}\\p{N}])(?:$pattern)(?![\\p{L}\\p{N}])"

    /** A Hebrew term may come with one or two prefix letters («השב״כ», «בשב״כ»): they go with it. */
    private fun hebrewWord(pattern: String) = "(?<![\\p{L}\\p{N}])[$PREFIXES]{0,2}(?:$pattern)(?![\\p{L}\\p{N}])"

    /** A literal phrase as a pattern: either quote mark, gershayim or geresh; any run of spaces; a hyphen or not. */
    fun literal(text: String): String {
        val out = StringBuilder()
        var space = false
        for (c in text.trim()) {
            if (c.isWhitespace()) { space = true; continue }
            if (space) { out.append("\\s+"); space = false }
            when (c) {
                '"', '״', '”', '“' -> out.append("[\"״”“]")
                '\'', '׳', '’' -> out.append("['׳’]")
                '-', '‑', '–' -> out.append("[-‑–\\s]?")
                else -> out.append(Regex.escape(c.toString()))
            }
        }
        return out.toString()
    }

    private fun russian(pattern: String, replace: String) = Rule(false, Regex(word(pattern)), replace, pattern)

    /**
     * Built-in fixes of the Russian, from Igor's news of 07.12 (yediotnews25) and the usual names in Israeli Russian
     * news. Applied in order, after the user's file.
     */
    val BUILT_IN: List<Rule> = listOf(
        // «Шин Бет», «Шин-бета» → «ШАБАК», «ШАБАКа»
        russian("Шин[-‑–\\s]?[Бб]ет(а|у|ом|е)?", "ШАБАК$1"),
        russian("Шабак(а|у|ом|е)?", "ШАБАК$1"),
        // «голову ШАБАКа», «голова Моссада» → «главу», «глава»
        russian("([Гг])олов(а|ы|у|ой|е)(?=\\s+(?:ШАБАК|Моссад|правительств|партии|оппозиции|штаба|Генштаба|МИД|полиции|разведк|армии|ЦАХАЛ))", "$1лав$2"),
        // «свергнуть главу ШАБАКа» → «сместить»: a man is removed from a post, not overthrown
        russian("свергнуть(?=\\s+(?:глав|руководител|начальник|директор|министр|председател|генерального|ШАБАК|Моссад))", "сместить"),
        russian("свержени(е|я|ю|ем|и)(?=\\s+(?:глав|руководител|начальник|директор|министр|председател|генерального))", "смещени$1"),
        // «IDF», «ИДФ» → «ЦАХАЛ»
        russian("IDF|ИДФ", "ЦАХАЛ"),
        russian("Мосад(а|у|ом|е)?", "Моссад$1"),
        // «Майкл Шемеш» → «Михаэль»: the name through English
        russian("Майклом", "Михаэлем"),
        russian("Майкла", "Михаэля"),
        russian("Майклу", "Михаэлю"),
        russian("Майкле", "Михаэле"),
        russian("Майкл", "Михаэль"),
        // «Гоффман», «зини»: the heads of the Mossad and the Shabak as Russian news write them
        russian("Гоффман(\\p{L}*)", "Гофман$1"),
        russian("зини", "Зини"),
        // «председатель Яшар Гади Айзенкот» → «председатель партии „Яшар!“»
        russian("председател(ь|я|ю|ем|е)\\s+Яшар!?", "председател$1 партии «Яшар!»"),
        // «после создания правительства» → «формирования»
        russian("создани(е|я|ю|ем|и)(?=\\s+(?:нового\\s+)?правительства)", "формировани$1"),
        // «в качестве карты на переговорах» → «козыря»
        russian("в качестве карты(?=\\s+на\\s+переговорах)", "в качестве козыря"),
        russian("карта(?=\\s+на\\s+переговорах)", "козырь"),
    )

    /** The rules of the user's file and the lines it could not read («3: …»). */
    fun parse(text: String): Pair<List<Rule>, List<String>> {
        val rules = mutableListOf<Rule>()
        val errors = mutableListOf<String>()
        for ((i, raw) in text.lines().withIndex()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val at = line.indexOf("=>").takeIf { it >= 0 } ?: line.indexOf(" = ").takeIf { it >= 0 }
                ?: line.indexOf('=').takeIf { it > 0 }
            if (at == null) { errors += "${i + 1}: нет знака =>"; continue }
            val sep = if (line.startsWith("=>", at)) 2 else if (line.startsWith(" = ", at)) 3 else 1
            val left = line.substring(0, at).trim()
            val right = line.substring(at + sep).trim()
            if (left.isEmpty()) { errors += "${i + 1}: пустая левая часть"; continue }
            val regex = left.length > 2 && left.startsWith("/") && left.endsWith("/")
            val pattern = if (regex) left.substring(1, left.length - 1) else literal(left)
            val hebrew = left.any { it in '֐'..'׿' }
            try {
                val find = Regex(if (hebrew) hebrewWord(pattern) else word(pattern))
                rules += Rule(hebrew, find, if (regex) right else right.replace("$", "\\$"), line)
            } catch (e: Exception) {
                errors += "${i + 1}: ${e.message?.lineSequence()?.firstOrNull() ?: "ошибка в выражении"}"
            }
        }
        return rules to errors
    }

    /** `$1`…`$9` of [m] in [replace]; `\$` is a dollar sign. A group that did not match is empty. */
    fun expand(replace: String, m: MatchResult): String {
        val out = StringBuilder()
        var i = 0
        while (i < replace.length) {
            val c = replace[i]
            if (c == '\\' && i + 1 < replace.length) { out.append(replace[i + 1]); i += 2; continue }
            if (c == '$' && i + 1 < replace.length && replace[i + 1].isDigit()) {
                val g = replace[i + 1] - '0'
                out.append(m.groupValues.getOrNull(g) ?: "")
                i += 2
                continue
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    /** The Russian with every Russian rule applied in order. */
    fun fixRussian(text: String, rules: List<Rule>): String {
        var out = text
        for (r in rules) if (!r.source) out = r.find.replace(out) { expand(r.replace, it) }
        return out
    }

    /** The translator keeps a number as it is (Hebrew Live's measurement of marks, 07.12): 9301, 9302… */
    const val MARK_BASE = 9301
    fun markOf(i: Int) = (MARK_BASE + i).toString()

    /** [text] with its Hebrew terms as marks, and the Russian of each mark in order. */
    fun mark(text: String, rules: List<Rule>): Pair<String, List<String>> {
        val ru = mutableListOf<String>()
        var out = text
        for (r in rules) if (r.source) out = r.find.replace(out) { m -> ru += expand(r.replace, m); markOf(ru.size - 1) }
        return out to ru
    }

    /** The translation with each mark as its Russian; null when a mark is missing or doubled. */
    fun unmark(out: String, ru: List<String>): String? {
        var s = out
        for ((i, r) in ru.withIndex()) {
            val m = Regex("(?<![0-9])" + markOf(i) + "(?![0-9])")
            if (m.findAll(s).count() != 1) return null
            s = m.replace(s, Regex.escapeReplacement(r))
        }
        return s
    }

    /** The example the app's screen starts with: what a file line looks like. */
    const val EXAMPLE = """# Словарь правок. Строка: «что => на что». Пустые строки и # — пропускаются.
# Слева иврит — заменяется до перевода (метка проходит переводчик как есть).
# Слева русский — заменяется в готовом переводе. Только целые слова.
# /…/ слева — регулярное выражение, $1 справа — его первая группа.
#
# המבחן הוא מבחן המעשה => проверка — только делом
# Гоффман => Гофман
"""
}
