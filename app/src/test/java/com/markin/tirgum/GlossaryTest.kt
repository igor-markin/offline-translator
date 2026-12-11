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
        assertEquals("(9301)", en("(AfD)"))
        assertEquals("informed Shabak chief David Zini", en("informed Shin Bet Chief of Staff David Zini"))
        assertEquals("from 09:00 in the morning \"General closure\"", en("from 09:00 a.m. \"General closure\""))
        assertEquals("report to the 100 hotline.", en("report to dispatch 100."))
        assertEquals("*Exclusive report by Yoli Barim, News 13*", en("*Exclusive exposure of Yoli Barim, News 13*"))
        assertEquals("report to the 100 hotline.", en("report to dispatcher 100."))
        assertEquals("report to the 100 hotline.", en("report to the 100th Precinct."))
        assertEquals("Hili Tropper decided; Hili Tropper decided; Tropper expressed; The Tropper's Post", en("Heli Trooper decided; The Tropper Corps decided; Trooper expressed; The Trumper's Post"))
        assertEquals("before the swearing-in on Thursday; the swearing-in of the government", en("before the inauguration on Thursday; the inauguration of the government"))
        val fix = { s: String -> Glossary.fixRussian(s, Glossary.BUILT_IN) }
        assertEquals("Корпус Тропера, Тропера, Тропер", fix("Корпус Тропперса, Троппера, Троппер"))
        assertEquals("Хили Тропер решил; Хили Тропера", fix("Heli Trooper решил; Хели Тропера"))
        assertEquals("Гали Бахарав-Миара сообщила Бахарав-Миаре", fix("Гали Берб-Миара сообщила Бехарб-Миаре"))
        assertEquals("Луис Хар и Фернандо Марман, Луиса Хара", fix("Луис Херр и Фернандо Мерман, Луиса Херра"))
        assertEquals("Луис Хар и Фернандо Марман, Луиса Хара", fix("Луис Герр и Фернандо Мерман, Луиса Герра"))
        assertEquals("Луис Герман", fix("Луис Герман"))
        assertEquals("*Эксклюзив: Йоэли Брим, Новости 13*", fix("*Эксклюзивный отчет по Йоэли Брим, Новости 13*"))
        assertEquals("Гиди Вайц в «Гаарец»: Как показала «Гаарец»", fix("Гвиди Вайц в «Гаарец»: Как показала Haaretz"))
        assertEquals("Шломо Канаевский, сын Хаима Канаевского", fix("Шломо Каниевский, сын Хаима Кеньевского"))
        assertEquals("Сообщение в Иране: Танкер", fix("Отчет в Иране: Танкер"))
    }

    @Test fun journalOf109() {
        fun he(s: String) = Glossary.mark(s, Glossary.BUILT_IN, Stage.HE)
        // homographs: «תמונה ל…» is «will be appointed», not «picture»; «לשרת» after it is a minister, not a server
        assertEquals("מירב כהן תתמנה ליו\"ר הוועדה", he("מירב כהן תמונה ליו\"ר הוועדה").first)
        assertEquals("שירה שפירא תתמנה לתפקיד השרה של המורשת", he("שירה שפירא תמונה לשרת המורשת").first)
        assertEquals("צילום: תמונה של הכנסת", he("צילום: תמונה של הכנסת").first)
        assertEquals("לא קיבלה תפקיד של שרה בממשלה", he("לא קיבלה תפקיד שרה").first)
        assertEquals("לקראת ההשבעה של הממשלה", he("לקראת השבעת הממשלה").first)
        assertEquals("לו\"ז ליום ההשבעה של הממשלה ה-38", he("לו\"ז יום השבעת הממשלה ה-38").first)
        assertEquals("Yaakov Asher יכהן כסגן שר", he("יעקב אשר יכהן כסגן שר").first)
        assertEquals("יו\"ר 9301 יעקב אשר במעמד", he("יו\"ר יהדות התורה יעקב אשר במעמד").first)
        assertEquals("חוזרת בהדרגה לשגרה", he("חוזרת בהדרגה לסדרה").first)
        assertEquals("אלפי גלולות קפטגון", he("אלפי כדורי קפטגון").first)
        assertEquals("ו the Military Police עצרו", he("ומצ\"ח עצרו").first)
        assertEquals("שלא נכחו ולא נכחו", he("שנעדרו ונעדרו").first)
        assertEquals("אינה בהסכמתם", he("אינה על דעתם").first)
        assertEquals("כמשנה לראש the Mossad", he("כמשנה לראש המוסד").first)
        assertEquals("המוסד לביטוח לאומי", he("המוסד לביטוח לאומי").first)
        assertEquals("במגדל הממלכה בריאד", he("במגדל אל-ממלכה בריאד").first)
        assertEquals("ח\"כ אזולאי:", he("חה״כ אזולאי:").first)
        assertEquals("עם הגוש של איזנקוט", he("עם גוש איזנקוט").first)
        // names
        assertEquals("Porush ו Shtark; מאיר Porush; פרוש המילה", he("פרוש ושטארק; מאיר פרוש; פרוש המילה").first)
        assertEquals("Zohran Mamdani, Mamdani, Goldknopf, Dan Accadia, Amit Segal", he("זוהראן ממדאני, ממדאני, גולדקנופף, דן אכדיה, עמית סגל").first)
        val tax = he("\"למסות את העשירים\"")
        assertEquals("\"9301\"" to listOf("обложить налогом богатых"), tax)
        // journal of the evening of 09.12
        assertEquals("חלוקת תיקי השרים; החזרת כל החטופים; השבת הקרובה", he("חלוקת התיקים; השבת כל החטופים; השבת הקרובה").first)
        assertEquals("לטפל באופן לא פוליטי", he("לטפל באורח ממלכתי").first)
        assertEquals("(Attached: מסמכי; מצורפים: Yaniv Asor", he("(מצורפים מסמכי; מצורפים: יניב עשור").first)
        assertEquals(listOf("«Раам»", "разведбатальона «Харув»"), he("רע\"מ; סיירת חרוב").second)
        // «Yashar!» after «סיעת» and in single quotes
        assertEquals(listOf("«Яшар!»", "«Яшар!»"), he("נציג סיעת ישר; עם מפלגת 'ישר' בראשות").second)
        assertEquals("ישר ולעניין", he("ישר ולעניין").first)

        fun en(s: String) = Glossary.mark(s, Glossary.BUILT_IN, Stage.EN).first
        assertEquals("before swearing-in: The swearing-in of the new prime minister", en("before inauguration: The inauguration of the new prime minister"))
        assertEquals("as part of the hostage deal", en("as part of the hostage-taking deal"))
        assertEquals("lawyer Uri Applebom", en("Attorney Uri Applebom"))
        assertEquals("were submitted to the Knesset; a simple majority; the President's Residence; a traditional photo", en("were placed on the Knesset table; a regular majority; the President's House; a traditional picture"))
        assertEquals("with the Eisenkot bloc; Palestinian media: x; Footage of roadblocks", en("with Gush Eisenkot; Palestinian reports: x; Record of roadblocks"))
        assertEquals("the ministers will take the oath", en("the ministers will be sworn in"))
        assertEquals("reservist arrested; returning to normal life. This happened after", en("Reserve soldier arrested; returning to normal. The move comes after"))

        val fix = { s: String -> Glossary.fixRussian(s, Glossary.BUILT_IN) }
        assertEquals("мужчина получил ранения средней тяжести", fix("мужчина был ранен в умеренной манере"))
        assertEquals("Палестинские СМИ: Аракчи, Гольдкнопф, Гольдкнопфа", fix("Палестинские доклады: Арагчи, Голдкнафф, Голдкнаффа"))
        assertEquals("Азулай, Азулай; Поруша и Штарк; Поруш и Штарка; Амитом Сегалом", fix("Азуле, Азулаи; Пароша и Старк; Праш и Старка; Амитом Сигалом"))
        assertEquals("в отеле «Дан Акадия», к «Дан Акадия»", fix("в отеле Dan Acadia, к Дэну Акадии"))
        assertEquals("Мири Регев, Мири Регева", fix("Мири Реджев, Мири Реджева"))
        assertEquals("Мэр Зохран Мамдани", fix("Мэр Зоаран Мадани"))
        assertEquals("тысяч таблеток каптагона; Расписание на день", fix("тысяч таблеток каптагоня; Графико на день"))
        assertEquals("Председатель «Ликуда» Нетаньяху", fix("Председатель \" Ликуда» Нетаньяху"))
        assertEquals("Фракция «Яхадут ха-Тора»", Glossary.capitalLike("фракция «Яхадут ха-Тора»", "The «Яхадут ха-Тора» faction"))
        assertEquals("Фракция", Glossary.capitalLike("фракция", "סיעת"))
        assertEquals("и ещё", Glossary.capitalLike("и ещё", "and more"))
    }

    @Test fun journalOf110() {
        fun he(s: String) = Glossary.mark(s, Glossary.BUILT_IN, Stage.HE).first
        assertEquals("ישיבת סיעת Likud; ראש Likud", he("ישיבת סיעת הליכוד; ראש הליכוד"))
        assertEquals("Nir Barkat קרא; ו Barkat יצא מהחדר", he("ניר ברקת קרא; וברקת יצא מהחדר"))
        assertEquals("טראמפ: חושב ש Eisenkot יעשה; בראשות איזנקוט", he("טראמפ: חושב שאיזנקוט יעשה; בראשות איזנקוט"))
        assertEquals("ח״כ Kamil Abu Rukun (Major General in the reserves); Abu Rukun דחה", he("ח״כ כמיל אבו רוקן (אלוף במיל׳); אבו רוקן דחה"))
        assertEquals("יו״ר המפלגה Yaakov Asher מיועד", he("יו״ר המפלגה יעקב אשר מיועד"))
        assertEquals("ל the Druze community; the Druze community", he("לעדה הדרוזית; העדה הדרוזית"))
        assertEquals("handover meeting; handover meetings", he("פגישת חפיפה; פגישות חפיפה"))
        assertEquals("ו the Magistrate's Court בפתח תקווה", he("ובית משפט השלום בפתח תקווה"))
        assertEquals("משרד העלייה והקליטה והתפוצות", he("משרד העלייה, הקליטה והתפוצות"))
        assertEquals("ההליך will be a roll-call vote, ובו", he("ההליך יהיה שמי, ובו"))
        assertEquals("נפלה a slip of the tongue; תביא מאבטחים", he("נפלה טעות סופר; תביא סדרנים"))
        assertEquals("השחיתו a police car; על a quad bike", he("השחיתו ניידת משטרה; על טרקטורון"))
        assertEquals("צילומי החילוץ; לא הופעלו התרעות בהתאם לנהלים", he("תיעוד החילוץ; לא הופעלו התרעות על פי מדיניות"))
        assertEquals("ישולבו במשרדים; ישולב במשרד", he("יוטמעו במשרדים; יוטמע במשרד"))
        assertEquals("Dario Amodei; לדעת Atali; Amichai Atali", he("דאריו אמודי; לדעת אתאלי; עמיחי אתאלי"))
        assertEquals(listOf("«Оцма Йехудит»"), Glossary.mark("סיעות עוצמה יהודית", Glossary.BUILT_IN, Stage.HE).second)
        assertEquals("במפלגת 9301 הבהירו", he("ביהדות התורה הבהירו"))

        val fix = { s: String -> Glossary.fixRussian(s, Glossary.BUILT_IN) }
        assertEquals("лидера «Ликуд», «Ликуда»", fix("лидера «Linkud», «Lикуда»"))
        assertEquals("Дарио Амодеи, Anthropic; Абу Рукун, Абу Рукуна; Нир Баркат, Баркатом", fix("Дарио Амуди, Anthropoic; Абу Рук, Абу Рукка; Нир Баракат, Баракатом"))
        assertEquals("мировой суд в Петах-Тикве; к мировому суду", fix("магистратский суд ФАТХа в Петах-Тикве; к магистратскому суду"))
        assertEquals("по делам алии, абсорбции и диаспоры", fix("по делам алии, посевов и диаспоры"))
    }
}
