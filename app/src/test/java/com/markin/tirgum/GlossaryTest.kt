package com.markin.tirgum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryTest {
    private fun fix(s: String) = Glossary.fixRussian(s, Glossary.BUILT_IN)

    @Test fun igorsNewsOf0712() {
        // the Russian Offline Translator gave for yediotnews25 (Igor's message 07.12 14:08)
        assertEquals("Я заменю главу ШАБАКа Зини", fix("Я заменю голову Шин Бет Зини"))
        assertEquals("сместить главу ШАБАКа, Давида Зини", fix("свергнуть главу Шин-бета, Давида Зини"))
        assertEquals("Согласно сообщению Михаэля Шемеша", fix("Согласно сообщению Майкла Шемеша"))
        assertEquals("председатель партии «Яшар!» Гади Айзенкот", fix("председатель Яшар Гади Айзенкот"))
        assertEquals("главу Моссада Романа Гофмана", fix("главу Моссада Романа Гоффмана"))
        assertEquals("использует Зини и Гофмана", fix("использует зини и Гоффмана"))
        assertEquals("после формирования правительства", fix("после создания правительства"))
        assertEquals("в качестве козыря на переговорах", fix("в качестве карты на переговорах"))
    }

    @Test fun journalOf0712() {
        assertEquals("бывшего главы ШАБАКа", fix("бывшего главы «Шабаха»"))
        assertEquals("Роненом Баром", fix("Роненом Барром"))
        assertEquals("в размере 3 млн. шекелей", fix("в размере 3 млн. нити"))
        assertEquals("Урсула фон дер Ляйен", fix("Урсула фон дер Лейне"))
        assertEquals("Герцог призвал", fix("Херцог призвал"))
        val (he, ru) = Glossary.mark("אור ירוק: האדמו\"ר מגור עודכן, והוא מורדם ומונשם. חברת yes מציגה", Glossary.BUILT_IN, Stage.HE)
        assertEquals(listOf("Гурский ребе", "в медикаментозной коме, на ИВЛ", "yes"), ru)
        assertEquals("אור ירוק: 9301 עודכן, והוא 9302. חברת 9303 מציגה", he)
        assertEquals("תומכי חיזבאללה חסמו כבישים וגשרים", Glossary.mark("תומכי חיזבאללה חסמו צירים וגשרים", Glossary.BUILT_IN, Stage.HE).first)
    }

    @Test fun wholeWordsOnly() {
        assertEquals("Майклсон", fix("Майклсон"))
        assertEquals("свергнуть режим", fix("свергнуть режим"))
        assertEquals("главой Моссада", fix("головой Моссада"))
        assertEquals("ЦАХАЛ", fix("IDF"))
    }

    @Test fun userFile() {
        val (rules, errors) = Glossary.parse(
            """
            # comment
            המבחן הוא מבחן המעשה => проверка — только делом
            Гоффман => Гофман
            /Яшар!?/ => «Яшар!»
            en: Bat Yam => Бат-Ям
            нет знака
            /([/ => x
            """.trimIndent()
        )
        assertEquals(4, rules.size)
        assertEquals(2, errors.size)
        assertEquals(listOf(Stage.HE, Stage.RU, Stage.RU, Stage.EN), rules.map { it.stage })
        assertTrue(rules[0].mark && rules[3].mark && !rules[1].mark)
        assertEquals("«Яшар!» и Гофман", Glossary.fixRussian("Яшар и Гоффман", rules))
    }

    @Test fun hebrewMarksKeepPrefixesAndQuotes() {
        val (rules, _) = Glossary.parse("שב\"כ => ШАБАК")
        val (marked, ru) = Glossary.mark("ראש השב״כ דוד זיני", rules, Stage.HE)
        assertEquals("ראש 9301 דוד זיני", marked)
        assertEquals(listOf("ШАБАК"), ru)
        assertEquals("head of ШАБАК", Glossary.unmark("head of 9301", ru))
        assertNull(Glossary.unmark("head of the service", ru))
        assertNull(Glossary.unmark("9301 and 9301", ru))
    }

    @Test fun englishMarksFollowHebrewOnes() {
        val (rules, _) = Glossary.parse("en: Zini => Зини\nen: /(?:the )?Shabak/ => ШАБАК")
        val (en, ru) = Glossary.mark("Shin Bet chief 9301 wants to oust Zini", rules + Glossary.BUILT_IN, Stage.EN, first = 1)
        assertEquals("9303 chief 9301 wants to oust 9302", en)
        assertEquals(listOf("Зини", "ШАБАК"), ru)
        assertEquals("глава ШАБАК Айзенкот Зини", Glossary.unmark("глава 9303 9301 9302", listOf("Айзенкот") + ru))
        assertNull(Glossary.unmark("глава 9301 Зини", listOf("Айзенкот") + ru))
    }

    @Test fun groupsAndDollars() {
        val (rules, _) = Glossary.parse("/Шин Бет(а)?/ => ШАБАК\$1\nцена => 5 \$")
        assertEquals("ШАБАКа", Glossary.fixRussian("Шин Бета", rules))
        assertEquals("ШАБАК", Glossary.fixRussian("Шин Бет", rules))
        assertEquals("5 \$", Glossary.fixRussian("цена", rules))
    }

    @Test fun iranItem() {
        val fix = { s: String -> Glossary.fixRussian(s, Glossary.BUILT_IN) }
        assertEquals("«Гора «Кирка»? Нет».", fix("\"Маунт Пикакс? Нет»."))
        assertEquals("о горе «Кирка» недалеко от Натанза", fix("о горе Пикакс недалеко от Натаназа"))
        assertEquals("Мохаммада Эслами, и Эслами пренебрежительно добавил", fix("Мохамеда Ислами, и Ислами добавил презрение"))
        assertEquals("лидер Моджтаба Хаменеи", fix("лидер Муджатба Хаменеи"))
        assertEquals("сказал: «Это гора».", fix("сказал: \"Это гора\"."))
    }

    @Test fun journalOf0812() {
        fun he(s: String) = Glossary.mark(s, Glossary.BUILT_IN, Stage.HE)
        assertEquals("הרב הירש הודיע לרב לנדו ולח\"כי 9301 כי" to listOf("«Дегель ха-Тора»"), he("הרב הירש הודיע לרב לנדו ולח\"כי דגל התורה כי"))
        assertEquals(listOf("«Яхадут ха-Тора»", "ШАС"), he("צוות המו\"מ של יהדות התורה, ובש\"ס").second)
        // the party Yashar: in quotes, with «!», after «מפלגת» or «מו"מ של»; the word «straight» stays
        assertEquals(listOf("«Яшар!»"), he("נערך לחתימה כבר הערב, ב\"ישר!\" מבקשים").second)
        assertEquals("נערך לחתימה כבר הערב, במפלגת 9301 מבקשים", he("נערך לחתימה כבר הערב, ב\"ישר!\" מבקשים").first)
        assertEquals(listOf("«Яшар!»"), he("הדוברות של מפלגת \"ישר\" סירבה").second)
        assertEquals(listOf("«Яшар!»"), he("צוותי המו״מ של ישר ויהדות").second)
        assertEquals(listOf("«Яшар!»"), he("לקדם מו\"מ עם מפלגת ישר").second)
        assertEquals(emptyList<String>(), he("הלך ישר הביתה").second)
        // Merz, not the month and not the party Meretz
        assertEquals(listOf("Фридрих Мерц", "Мерц"), he("קנצלר גרמניה, פרידריך מרץ, אמר. קנצלר גרמניה מרץ נגד").second)
        assertEquals(emptyList<String>(), he("במרץ 2026 ומפלגת מרצ").second)
        assertEquals(listOf("Разбираемся"), he("עושים סדר:").second)
        assertEquals("ראש המטה הכללי בהדלקת נר עם פצועי צה”ל", he("הרמטכ”ל בהדלקת נר עם פצועי צה”ל").first)
        fun en(s: String) = Glossary.mark(s, Glossary.BUILT_IN, Stage.EN).first
        assertEquals("all incumbent Knesset members, Knesset member Yaakov Asher", en("all incumbent MKs, MK Yaakov Asher"))
        assertEquals("lawyer Uri Applebom", en("Adv. Uri Applebom"))
        assertEquals("The Hermon resort will open", en("The Hermon site will open"))
        assertEquals("258 тысяч шекелей, Фото: сайт Хермон. Мерц подчеркнул", fix("258 тысяч шекелов, Фото: сайт Hermon. Марч подчеркнул"))
        assertEquals("Хермон в белом, на Хермоне", fix("Гермон в белом, на Гермоне"))
    }

    @Test fun journalOf108() {
        fun he(s: String) = Glossary.mark(s, Glossary.BUILT_IN, Stage.HE)
        // Merz named once: a bare «מרץ» further on is the chancellor; «במרץ» (in March) and «מרצ» stay
        val merz = he("קנצלר גרמניה, פרידריך מרץ, נשא הצהרה. בדבריו ציין מרץ כי במרץ 2026 ומרצ")
        assertEquals("קנצלר גרמניה, 9301, נשא הצהרה. בדבריו ציין הקנצלר 9302 כי במרץ 2026 ומרצ", merz.first)
        assertEquals(listOf("Фридрих Мерц", "Мерц"), merz.second)
        assertEquals(emptyList<String>(), he("בדבריו ציין מרץ כי").second)
        assertEquals("קנצלר גרמניה 9301 בהצהרה", he("קנצלר גרמניה מרץ בהצהרה").first)
        // names
        assertEquals("(Doron Kadosh)", he("(דורון קדוש)").first)
        // marks go in the order of the rules, not of the text
        fun en(s: String) = Glossary.mark(s, Glossary.BUILT_IN, Stage.EN).first
        assertEquals("informed Shabak chief David Zini", en("informed Shin Bet Chief of Staff David Zini"))
        assertEquals("from 09:00 in the morning \"General closure\"", en("from 09:00 a.m. \"General closure\""))
        assertEquals("report to the 100 hotline.", en("report to dispatch 100."))
        assertEquals("*Exclusive report by Yoli Barim, News 13*", en("*Exclusive exposure of Yoli Barim, News 13*"))
        assertEquals("A moving encounter at the base", en("An exciting encounter at the base"))
        assertEquals("Moving meeting at the base", en("Exciting meeting at the base"))
        assertEquals("report to the 100 hotline.", en("report to dispatcher 100."))
        assertEquals("Hili Tropper decided; Hili Tropper decided; Tropper expressed; The Tropper's Post", en("Heli Trooper decided; The Tropper Corps decided; Trooper expressed; The Trumper's Post"))
        assertEquals("before the swearing-in on Thursday; the swearing-in of the government", en("before the inauguration on Thursday; the inauguration of the government"))
        val fix = { s: String -> Glossary.fixRussian(s, Glossary.BUILT_IN) }
        assertEquals("Корпус Тропера, Тропера, Тропер", fix("Корпус Тропперса, Троппера, Троппер"))
        assertEquals("Хили Тропер решил; Хили Тропера", fix("Heli Trooper решил; Хели Тропера"))
        assertEquals("Гали Бахарав-Миара сообщила Бахарав-Миаре", fix("Гали Берб-Миара сообщила Бехарб-Миаре"))
        assertEquals("Луис Хар и Фернандо Марман, Луиса Хара", fix("Луис Херр и Фернандо Мерман, Луиса Херра"))
        assertEquals("*Эксклюзив: Йоэли Брим, Новости 13*", fix("*Эксклюзивный отчет по Йоэли Брим, Новости 13*"))
        assertEquals("Гиди Вайц в «Гаарец»: Как показала «Гаарец»", fix("Гвиди Вайц в «Гаарец»: Как показала Haaretz"))
        assertEquals("Шломо Канаевский, сын Хаима Канаевского", fix("Шломо Каниевский, сын Хаима Кеньевского"))
        assertEquals("Сообщение в Иране: Танкер", fix("Отчет в Иране: Танкер"))
    }
}
