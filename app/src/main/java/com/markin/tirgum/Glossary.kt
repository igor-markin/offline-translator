package com.markin.tirgum

/** Where a rule works: on the Hebrew before translation, on the English between the two models, on the Russian. */
enum class Stage { HE, EN, RU }

/**
 * One fix. On [Stage.HE] and [Stage.EN] with [mark] the words found go on as a number the translator keeps as it is
 * (9301…), and the number becomes [replace] in the Russian; without [mark] the words are replaced in place (English for
 * the next model). On [Stage.RU] a find and replace on the result.
 */
class Rule(val stage: Stage, val find: Regex, val replace: String, val mark: Boolean = false, val line: String = "")

/**
 * The dictionary of fixes (Igor 07.12: «нужны самые свежие модели и словарь»).
 *
 * Hebrew goes to Russian through English in two calls, and the dictionary works at each step. Measured on Igor's news of
 * 07.12 with this engine and models: the English is usually right («the Shin Bet», «oust») and en→ru spoils it
 * («Шин-беру», «Шин-Ши», «ШАШиной»). So most fixes are on the English: a name becomes a mark there, and the mark
 * becomes the Russian name. Numbers pass both models unchanged (same measurement, as in Hebrew Live).
 *
 * A mark lost on the way: that piece is translated again without the marks of that step.
 *
 * In the user's file a line is `left => right`. A left side with Hebrew letters works on the Hebrew; `en:` in front
 * works on the English; any other on the Russian. `/…/` on the left is a regular expression, `$1` on the right its
 * first group. Hebrew and English rules put the right side into the Russian as it is. Whole words only.
 */
object Glossary {
    private const val PREFIXES = "ובלמהשכ"

    /** Whole words: no letter or digit right before or after. */
    private fun word(pattern: String) = "(?<![\\p{L}\\p{N}])(?:$pattern)(?![\\p{L}\\p{N}])"

    /** A Hebrew term may come with prefix letters («השב״כ»): ה goes with it; the others stay («ושב״כ» → «ו» + mark). */
    private fun hebrewWord(pattern: String) = "(?<=^|[^\\p{L}\\p{N}]|[$PREFIXES])ה?(?:$pattern)(?![\\p{L}\\p{N}])"

    /** A literal phrase as a pattern: either quote mark, gershayim or geresh; any run of spaces; a hyphen or not. */
    fun literal(text: String): String {
        val out = StringBuilder()
        var space = false
        for (c in text.trim()) {
            if (c.isWhitespace()) { space = true; continue }
            if (space) { out.append("\\s+"); space = false }
            when (c) {
                '"', '״', '”', '“' -> out.append("(?:[\"״”“]|׳׳|'')")
                '\'', '׳', '’' -> out.append("['׳’]")
                '-', '‑', '–', '־' -> out.append("[-‑–־\\s]?")
                else -> out.append(Regex.escape(c.toString()))
            }
        }
        return out.toString()
    }

    private fun he(text: String, replace: String) =
        Rule(Stage.HE, Regex(hebrewWord(literal(text))), replace, mark = false, line = text)
    /** A Hebrew phrase that goes on as a mark and becomes [russian] as it is: for words both models get wrong. */
    private fun heMark(text: String, russian: String) =
        Rule(Stage.HE, Regex(hebrewWord(literal(text))), russian, mark = true, line = text)
    /** A Hebrew regular expression replaced in place, still Hebrew, by words the models translate well. */
    private fun heFix(pattern: String, replace: String) =
        Rule(Stage.HE, Regex(hebrewWord(pattern)), replace, mark = false, line = pattern)
    /** As [heMark] with a regular expression. */
    private fun heMarkRe(pattern: String, russian: String) =
        Rule(Stage.HE, Regex(hebrewWord(pattern)), russian, mark = true, line = pattern)
    private fun ru(pattern: String, replace: String) = Rule(Stage.RU, Regex(word(pattern)), replace, line = pattern)
    private fun en(pattern: String, replace: String, mark: Boolean = true) =
        Rule(Stage.EN, Regex(word(pattern)), replace, mark, pattern)

    /**
     * Built-in fixes, from Igor's news of 07.12 (yediotnews25, the Eisenkot item and 60 more) and the usual names in
     * Israeli Russian news. Applied in order, after the user's file.
     */
    val BUILT_IN: List<Rule> = listOf(
        // Hebrew replaced in place before the first model: «הר המכוש» came out «Гора Миннесс», «Мише Нетанце»
        // (Iran item of 07.12); English left in the Hebrew keeps its case through both models («горе Пикакс»)
        he("הר המכוש", "Mount Pickaxe"),
        // journal of 07.12 (Tirgum 1.0.4), checked through this engine 08.12. «צירים» are roads here: both models made
        // them «axes» or «delegates»; as «כבישים» they come out «дороги»
        heFix("(חסמו|חוסמים|חוסמות|לחסום|חסימת|נחסמו)\\s+(?:את\\s+)?צירים", "$1 כבישים"),
        heFix("צירי\\s+(?:ה)?תנועה", "כבישים"),
        heFix("ציר\\s+נמל\\s+התעופה", "כביש נמל התעופה"),
        // words that both models got wrong: «Ребе Магор», «усечено и проветривается», «Да Компания»
        heMark("האדמו\"ר מגור", "Гурский ребе"),
        heMark("מורדם ומונשם", "в медикаментозной коме, на ИВЛ"),
        heMark("מורדמת ומונשמת", "в медикаментозной коме, на ИВЛ"),
        heMark("yes", "yes"),
        heMark("ג'יי-די ואנס", "Джей Ди Вэнс"),
        heMark("היימנוט קסאו", "Хайманот Касау"),
        heMark("שפת אמת", "Сфат Эмет"),
        heMark("חדשות 12", "«Новости 12»"),
        heMark("כאן חדשות", "«Кан Новости»"),
        // journal of 08.12 (Tirgum 1.0.6–1.0.7, big he→en): parties came out «комитеты флага Торы», «иудаизм Торы»,
        // «еврейство Торы», «прямой стороной», «Яшара», «Ясира», «Ешер», «на «Да!»», «ША»; the names do not decline
        heMark("דגל התורה", "«Дегель ха-Тора»"),
        heMark("יהדות התורה", "«Яхадут ха-Тора»"),
        heMark("ש\"ס", "ШАС"),
        // «ישר» is also the word «straight»: the party only in quotes, with «!», or after «מפלגת» / «מו"מ של». In quotes
        // it becomes «מפלגת ישר» first: «ב"ישר!"» as a bare mark came out «в «Яшар!» году» (Mac 08.12)
        heFix("(?<=מפלגת\\s)[\"״”“]ישר!?[\"״”“]", "ישר"),
        heFix("([בלמוש]?)[\"״”“]ישר!?[\"״”“]", "$1מפלגת ישר"),
        heMarkRe("ישר!|(?<=מפלגת\\s)ישר|(?<=מו[\"״]מ\\sשל\\s)ישר", "«Яшар!»"),
        // the German chancellor came out «Мерец», «Марч»; «מרצ» with a plain צ is the Israeli party Meretz. Journal of
        // 1.0.8: «בדבריו ציין מרץ» a line after «פרידריך מרץ» came out «Мерец отметил», so once he is named, a bare
        // «מרץ» further on is «הקנצלר מרץ» too («במרץ», «in March», keeps its prefix and stays)
        heFix(
            "(?<=(?:פרידריך|גרמניה,?)\\sמרץ[\\s\\S]{1,1500})(?<!פרידריך\\s)(?<!גרמניה\\s)(?<!גרמניה,\\s)" +
                "(?<!הקנצלר\\s)(?<!\\p{L})מרץ",
            "הקנצלר מרץ",
        ),
        heMark("פרידריך מרץ", "Фридрих Мерц"),
        heMarkRe("(?<=(?:גרמניה,?|הקנצלר)\\s)מרץ", "Мерц"),
        // a heading of explainers («Making order:» → «Заказ:»)
        heMark("עושים סדר", "Разбираемся"),
        // «Chief of Staff» came out «Начальник штаба»: the full title goes to the models
        heFix("רמטכ[\"״”“]ל", "ראש המטה הכללי"),
        // journal of 1.0.8 (08.12 evening): names both models got wrong. «קדוש» read as «holy» («Святой Дорон»): as
        // English in the Hebrew it keeps its case. Marks at the start of a heading spoiled it on the Mac (Bahrav-Miara
        // ate «Гиди Вайц в «Гаарец»:», ЯМАМ gave «Охватывающими встречами по телефону ЯМАМ»), and «Hili Tropper» in the
        // Hebrew came back «Heli Trooper» in Latin: those are fixed in the English and the Russian below
        he("דורון קדוש", "Doron Kadosh"),
        heMark("יעקב חגואל", "Яаков Хагоэль"),
        heMark("גיל לימון", "Гиль Лимон"),
        heMark("יואלי ברים", "Йоэли Брим"),
        heMark("נטורי קרתא", "«Нетурей Карта»"),

        // English between the models, replaced in place: a mark has no case and moves the words around it («ЦАХАЛ
        // бойца», «МАДА группа», measured on the news of 07.12), so the built-in rules give the second model English it
        // translates well, and the Russian rules below finish it. Marks are for the user's rules.
        en("(?:[Tt]he\\s+)?(?:Shin[-\\s]?Bet|ISA|Israel Security Agency|General Security Service)", "Shabak", mark = false),
        en("[Cc]hairman(?:\\s+of)?\\s+Yashar!?", "Chairman of the Yashar party", mark = false),
        en("[Dd]irected by(?=\\s)", "Under the direction of", mark = false),
        // the second model cuts English into sentences again, and a dot of an abbreviation ends one («Май. Генерал»,
        // «США Нападения»): abbreviations without dots
        en("U\\.S\\.(?:A\\.)?", "US", mark = false),
        en("U\\.N\\.", "UN", mark = false),
        en("Maj\\.\\s*Gen\\.", "Major General", mark = false),
        en("Brig\\.\\s*Gen\\.", "Brigadier General", mark = false),
        en("Lt\\.\\s*Gen\\.", "Lieutenant General", mark = false),
        en("Lt\\.\\s*Col\\.", "Lieutenant Colonel", mark = false),
        en("Col\\.", "Colonel", mark = false),
        en("Sgt\\.", "Sergeant", mark = false),
        en("res\\.", "reserve", mark = false),
        en("Dr\\.", "Dr", mark = false),
        // journal of 08.12: «MKs», «Adv.» stayed English in the Russian
        en("MKs", "Knesset members", mark = false),
        en("MK", "Knesset member", mark = false),
        en("Adv\\.", "lawyer", mark = false),
        en("Hermon\\s+site", "Hermon resort", mark = false),
        // journal of 1.0.8: «Shin Bet Chief of Staff» → «начальнику штаба ШАБАК» (ראש שב"כ, the head); «a.m.» ended a
        // sentence («с 09:00 утра. «Всеобщее закрытие» на весь Ливан»); «dispatch 100» → «чтобы отправить 100»
        en("Shabak\\s+[Cc]hief\\s+of\\s+[Ss]taff", "Shabak chief", mark = false),
        en("a\\.m\\.", "in the morning", mark = false),
        en("p\\.m\\.", "pm", mark = false),
        en("(?:dispatch(?:er)?|call center|emergency center)\\s+(10[0-6])", "the $1 hotline", mark = false),
        en("[Ee]xclusive\\s+exposure(?:\\s+of)?", "Exclusive report by", mark = false),
        en("([Aa])n?\\s+exciting\\s+(encounter|meeting)", "$1 moving $2", mark = false),
        en("Exciting\\s+(encounter|meeting)", "Moving $1", mark = false),
        // «חילי טרופר» came out «The Tropper Corps», «Heli Trooper», «Trooper expressed», «The Trumper's Post»
        en("(?:[Tt]he\\s+)?Tropper\\s+Corps|H[ei]li\\s+Tr(?:oo|o|u)m?pp?er", "Hili Tropper", mark = false),
        en("Tr(?:oo|u)m?per(?='s|\\s+expressed|\\s+said|\\s+wrote)", "Tropper", mark = false),
        en("(?:the\\s+)?inauguration(?=\\s+of\\s+the\\s+(?:new\\s+)?government|\\s+on\\s+(?:Sun|Mon|Tues|Wednes|Thurs)day)", "the swearing-in", mark = false),

        // Russian
        ru("Шин[-‑–\\s]?[БбШш]\\p{L}*|ШАШин\\p{L}*", "ШАБАК"),
        ru("[\"«]?Шабак(а|у|ом|е)?[\"»]?", "ШАБАК$1"),
        ru("[\"«]?(?:Хезболл|Хизбалл)(а|ы|е|у|ой)[\"»]?", "Хизбалл$1"),
        ru("ШАБ[ТСШ]?", "ШАБАК"),
        ru("MDA|MADA", "МАДА"),
        // «голову ШАБАКа», «голова Моссада» → «главу», «глава»
        ru("([Гг])олов(а|ы|у|ой|е)(?=\\s+(?:ШАБАК|Моссад|правительств|партии|оппозиции|штаба|Генштаба|МИД|полиции|разведк|армии|ЦАХАЛ|ЦРУ|CIA))", "$1лав$2"),
        // «главу ШАБАК» → «главу ШАБАКа»: «Shabak» comes out as «Шабак» without case
        ru("(глав[аыуеой]{1,2}|руководител[ья]|начальник[а]?|сотрудник\\p{L}*|бойц\\p{L}*)\\s+ШАБАК(?!\\p{L})", "$1 ШАБАКа"),
        // «свергнуть / вытеснить / снять главу» → «сместить»: a man is removed from a post, not overthrown
        ru("(?:свергнуть|вытеснить|снять|удалить)(?=\\s+(?:с\\s+должности\\s+)?(?:глав|руководител|начальник|директор|министр|председател|генерального|ШАБАК|Моссад))", "сместить"),
        ru("сместить\\s+с\\s+должности", "сместить"),
        ru("свержени(е|я|ю|ем|и)(?=\\s+(?:глав|руководител|начальник|директор|министр|председател|генерального))", "смещени$1"),
        ru("IDF|ИДФ", "ЦАХАЛ"),
        ru("Мосад(а|у|ом|е)?", "Моссад$1"),
        // names through English
        ru("Майклом", "Михаэлем"),
        ru("Майкла", "Михаэля"),
        ru("Майклу", "Михаэлю"),
        ru("Майкле", "Михаэле"),
        ru("Майкл", "Михаэль"),
        ru("Дэвид(\\p{L}*)", "Давид$1"),
        ru("Эйзенкот(\\p{L}*)", "Айзенкот$1"),
        // journal of 07.12
        ru("[\"«]?Шабах(а|у|ом|е)?[\"»]?", "ШАБАК$1"),
        ru("Барр(а|у|ом|е)?", "Бар$1"),
        ru("Херцог(\\p{L}*)", "Герцог$1"),
        ru("фон\\s+дер\\s+Лей(?:н|не|ен)", "фон дер Ляйен"),
        ru("Аракк?и", "Аракчи"),
        ru("((?:млн|млрд|тыс)\\.?|миллион\\p{L}*|миллиард\\p{L}*)\\s+(?:нити|шейк\\p{L}*|шейков)", "$1 шекелей"),
        ru("(?:Гоффман|Гуфман)(\\p{L}*)", "Гофман$1"),
        ru("зини", "Зини"),
        // journal of 08.12
        ru("шекелов", "шекелей"),
        ru("Hermon", "Хермон"),
        ru("Гермон(\\p{L}*)", "Хермон$1"),
        ru("Марч(а|у|ем|е)?", "Мерц$1"),
        ru("председател(ь|я|ю|ем|е)\\s+Яшар[а]?!?", "председател$1 партии «Яшар!»"),
        ru("создани(е|я|ю|ем|и)(?=\\s+(?:нового\\s+)?правительства)", "формировани$1"),
        ru("в качестве (?:карты|разменной монеты)(?=\\s+на\\s+переговорах)", "в качестве козыря"),
        ru("в качестве разменной монеты", "в качестве козыря на переговорах"),
        ru("карта(?=\\s+на\\s+переговорах)", "козырь"),
        // Iran item of 07.12: Mount Kolang Gaz La by Natanz, «гора Кирка» in Russian news
        ru("Маунт\\s+Пикакс\\p{L}*", "Гора «Кирка»"),
        ru("Пикакс\\p{L}*", "«Кирка»"),
        ru("Натаназ(\\p{L}*)", "Натанз$1"),
        ru("(?:Мох?амм?[ае]д|Мух?амм?[ае]д)(а|у|ом|е)?\\s+Ислами", "Мохаммад$1 Эслами"),
        ru("Ислами", "Эслами"),
        ru("(?:Муджатба|Муджтаба|Моджатба)", "Моджтаба"),
        ru("добавил(а|и)?\\s+(?:с\\s+)?(?:презрение|презрением)", "пренебрежительно добавил$1"),
        ru("(резко|жестко|жёстко)\\s+напал(а|и)?\\s+на", "резко раскритиковал$2"),
        // journal of 1.0.8
        ru("Тропперс?(\\p{L}*)", "Тропер$1"),
        ru("H[ei]li\\s+Tr\\p{L}+", "Хили Тропер"),
        ru("Хели(?=\\s+Тропер)", "Хили"),
        ru("(?:Берб|Бехрб|Бехарб|Бахарб|Бахрав|Бахарав)[-‑–]Миар(а|ы|е|у|ой)", "Бахарав-Миар$1"),
        ru("Луис(\\p{L}*)\\s+Херр?(\\p{L}*)", "Луис$1 Хар$2"),
        ru("Мерман(\\p{L}*)", "Марман$1"),
        ru("Эксклюзивн\\p{L}*\\s+(?:отч[её]т|экспозици\\p{L}*|разоблачени\\p{L}*)\\s+(?:по|от|о)\\s+", "Эксклюзив: "),
        ru("Гвиди", "Гиди"),
        ru("[«\"]?Haaretz[»\"]?", "«Гаарец»"),
        ru("К[аеэ]н[иье]евск(\\p{L}*)", "Канаевск$1"),
        ru("(?:Отчет|Отчёт)(?=\\s+(?:в|из)\\s+\\p{Lu})", "Сообщение"),
    )

    /** The rules of the user's file and the lines it could not read («3: …»). */
    fun parse(text: String): Pair<List<Rule>, List<String>> {
        val rules = mutableListOf<Rule>()
        val errors = mutableListOf<String>()
        for ((i, raw) in text.lines().withIndex()) {
            var line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val english = line.startsWith("en:", ignoreCase = true)
            if (english) line = line.substring(3).trim()
            val at = line.indexOf("=>")
            if (at < 0) { errors += "${i + 1}: нет знака =>"; continue }
            val left = line.substring(0, at).trim()
            val right = line.substring(at + 2).trim()
            if (left.isEmpty()) { errors += "${i + 1}: пустая левая часть"; continue }
            val regex = left.length > 2 && left.startsWith("/") && left.endsWith("/")
            val pattern = if (regex) left.substring(1, left.length - 1) else literal(left)
            val stage = when {
                left.any { it in '֐'..'׿' } -> Stage.HE
                english -> Stage.EN
                else -> Stage.RU
            }
            try {
                val find = Regex(if (stage == Stage.HE) hebrewWord(pattern) else word(pattern))
                val replace = if (regex) right else right.replace("\\", "\\\\").replace("$", "\\$")
                rules += Rule(stage, find, replace, mark = stage != Stage.RU, line = raw.trim())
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
                out.append(m.groupValues.getOrNull(replace[i + 1] - '0') ?: "")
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
        for (r in rules) if (r.stage == Stage.RU) out = r.find.replace(out) { expand(r.replace, it) }
        return quotes(out)
    }

    /**
     * Straight quotes as Russian ones: «"Гора «Кирка»? …»» came out of the second model with both kinds (07.12). An
     * opening quote stands at the start or after a space or bracket, a closing one before a space, a sign or the end.
     */
    fun quotes(text: String): String =
        text.replace(OPEN_QUOTE, "«").replace(CLOSE_QUOTE, "»")

    private val OPEN_QUOTE = Regex("(?<=^|[\\s(\\[:—–-])\"(?=\\S)")
    private val CLOSE_QUOTE = Regex("(?<=\\S)\"(?=$|[\\s.,;:!?)\\]…—–-])")

    /** The translator keeps a number as it is: 9301, 9302… */
    const val MARK_BASE = 9301
    fun markOf(i: Int) = (MARK_BASE + i).toString()

    /**
     * [text] with the rules of [stage] applied: marks numbered from [first], and the Russian of each mark in order.
     * In-place replacements (English rules without a mark) go first, so a mark rule sees their result.
     */
    fun mark(text: String, rules: List<Rule>, stage: Stage, first: Int = 0): Pair<String, List<String>> {
        val ru = mutableListOf<String>()
        var out = text
        for (r in rules) if (r.stage == stage && !r.mark) out = r.find.replace(out) { expand(r.replace, it) }
        for (r in rules) if (r.stage == stage && r.mark) out = r.find.replace(out) { m ->
            ru += expand(r.replace, m)
            markOf(first + ru.size - 1)
        }
        return out to ru
    }

    /** Every mark of [ru] (numbered from [first]) is in [out] exactly once. */
    fun keeps(out: String, ru: List<String>, first: Int = 0): Boolean =
        ru.indices.all { i -> Regex("(?<![0-9])" + markOf(first + i) + "(?![0-9])").findAll(out).count() == 1 }

    /** The translation with each mark as its Russian; null when a mark is missing or doubled. */
    fun unmark(out: String, ru: List<String>): String? {
        if (!keeps(out, ru)) return null
        var s = out
        for ((i, r) in ru.withIndex()) s = Regex("(?<![0-9])" + markOf(i) + "(?![0-9])").replace(s, Regex.escapeReplacement(r))
        return s
    }

    /** What the screen shows before the user writes anything. */
    const val EXAMPLE = """# Словарь правок. Строка: «что => на что». Пустые строки и # пропускаются.
# Слева иврит: заменяется до перевода, справа русский как есть.
# en: в начале: правка английского между двумя моделями (иврит идёт через английский).
# Слева русский: правка готового перевода. Только целые слова.
# /…/ слева: регулярное выражение, $1 справа — его первая группа.
#
# המבחן הוא מבחן המעשה => проверка — только делом
# en: Bat Yam => Бат-Ям
# Гоффман => Гофман
"""
}
