package com.markin.tirgum

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The real engine on this computer (scripts/host_jni.sh) with the real models:
 * ./gradlew testDebugUnitTest -Phost.lib=<dir> -Phost.models=<dir with heen/ and enru/> -Phost.texts=<dir>.
 * The news texts (news-2026-12-07.txt, journal-2026-12-08.txt) are third-party channel posts, so they are not kept in
 * this repository: -Phost.texts points at a local folder with them. Skipped without the models or the texts.
 */
class HostTranslateTest {
    private val models = System.getProperty("host.models")?.let { File(it) }
    private val texts = System.getProperty("host.texts")?.let { File(it) }

    private fun text(name: String): String {
        val f = texts?.let { File(it, name) }
        assumeTrue("no $name in -Phost.texts", f != null && f.isFile)
        return f!!.readText()
    }

    @Test fun igorsNews() {
        assumeTrue(models != null && File(models, "heen/model.bin").isFile)
        val engine = Engine({ mapOf("heen" to File(models, "heen"), "enru" to File(models, "enru")) }, { Glossary.BUILT_IN })
        val news = text("news-2026-12-07.txt")
        val t0 = System.nanoTime()
        val out = engine.translate(news, null, "ru")
        println("---- ${(System.nanoTime() - t0) / 1_000_000} ms ----\n$out\n----")
        val raw = Engine({ mapOf("heen" to File(models, "heen"), "enru" to File(models, "enru")) }, { emptyList() }).translate(news, null, "ru")
        println("---- without the dictionary ----\n$raw\n----")
        assertTrue(out.contains("https://t.me/yediotnews25"))
        assertTrue(out.contains("ШАБАК"))
        assertTrue(!out.contains("Шин"))
        assertTrue(out.contains("Михаэля Шемеша"))
        assertTrue(out.contains("Гофмана"))
    }

    /** Igor's journal of 08.12 (29 messages of yediotnews25; big he→en with -Phost.models pointing at it), with the dictionary of 08.12. */
    @Test fun journalOf0812() {
        assumeTrue(models != null && File(models, "heen/model.bin").isFile)
        val dirs = mapOf("heen" to File(models, "heen"), "enru" to File(models, "enru"))
        val news = text("journal-2026-12-08.txt").split("\n\n=====\n\n").map { it.trim() }
        val engine = Engine({ dirs }, { Glossary.BUILT_IN })
        engine.ensureLoaded()
        val t0 = System.nanoTime()
        val out = news.map { engine.translate(it, null, "ru") }
        println("---- ${news.size} messages, ${(System.nanoTime() - t0) / 1_000_000} ms ----")
        for (k in news.indices) println("== $k\n${out[k]}")
        val all = out.joinToString("\n")
        for (w in listOf("«Яхадут ха-Тора»", "«Дегель ха-Тора»", "«Яшар!»", "Мерц", "Разбираемся")) assertTrue("missing $w", all.contains(w))
        for (w in listOf("флага Торы", "Марч", "Мерец", "MKs", "Adv.", "шекелов", "Начальник штаба")) assertTrue("unexpected $w", !all.contains(w))
    }

    /** Igor's journal of Tirgum 1.0.8 (08.12 evening, 19 messages), with the dictionary of 1.0.9. */
    @Test fun journalOf108() {
        assumeTrue(models != null && File(models, "heen/model.bin").isFile)
        val dirs = mapOf("heen" to File(models, "heen"), "enru" to File(models, "enru"))
        val news = text("journal-2026-12-08-v108.txt").split("\n\n=====\n\n").map { it.trim() }
        val engine = Engine({ dirs }, { Glossary.BUILT_IN })
        engine.ensureLoaded()
        val t0 = System.nanoTime()
        val out = news.map { engine.translateTraced(it, null, "ru") }
        println("---- ${news.size} messages, ${(System.nanoTime() - t0) / 1_000_000} ms ----")
        for (k in news.indices) println("== $k\n${out[k].english}\n--\n${out[k].text}")
        val all = out.joinToString("\n") { it.text }
        for (w in listOf("Хили Тропер", "Кадош", "Бахарав-Миар", "Хагоэль", "Луис Хар", "Канаевск", "Гиди Вайц", "горячую линию 100")) assertTrue("missing $w", all.contains(w))
        for (w in listOf("Мерец", "Корпус", "Святой", "Солдат", "Трамп", "Heli", "начальнику штаба", "Haaretz", "Yoli", "по телефону", "отчет по")) assertTrue("unexpected $w", !all.contains(w))
        assertTrue("marks in the English", out.none { (it.english ?: "").contains(Regex("\\b93\\d\\d\\b")) })
    }

    /** Igor's journal of Tirgum 1.0.9 (08–09.12, 59 messages), with the dictionary of 1.0.10. */
    @Test fun journalOf109() {
        assumeTrue(models != null && File(models, "heen/model.bin").isFile)
        val dirs = mapOf("heen" to File(models, "heen"), "enru" to File(models, "enru"))
        val news = text("journal-2026-12-09-v109.txt").split("\n\n=====\n\n").map { it.trim() }
        val engine = Engine({ dirs }, { Glossary.BUILT_IN })
        engine.ensureLoaded()
        val t0 = System.nanoTime()
        val out = news.map { engine.translateTraced(it, null, "ru") }
        println("---- ${news.size} messages, ${(System.nanoTime() - t0) / 1_000_000} ms ----")
        for (k in news.indices) println("== $k\n${out[k].english}\n--\n${out[k].text}")
        val all = out.joinToString("\n") { it.text }
        for (w in listOf("будет назначен", "Яаков Ашер будет", "Поруш", "Штарк", "Гольдкнопф", "Зохран Мамдани", "Башн", "Королевства",
            "заместителя главы «Моссада»", "таблеток каптагона", "не с их согласия", "не присутствовали", "к нормальной жизни",
            "блоком Айзенкота", "Палестинские СМИ", "средней тяжести", "приведени", "простое большинство", "сделки с заложниками")) {
            assertTrue("missing $w", all.contains(w))
        }
        for (w in listOf("фото председателя", "фото для", "показали фотографию", "сервер", "Сары", "Для семи", "Якоб", "Джейкоб", "серию", "пуль", "депутаты",
            "пропали без вести", "на их уме", "учреждения", "Аль-Хамина", "Так много", "Мадани", "Голдкнафф", "Пароша",
            "Фарш", "Праш", "прямой фракции", "умеренной манере", "доклады", "Инаугурац", "инаугурац", "захвату заложников",
            "регулярное большинство", "Палате президента")) {
            assertTrue("unexpected $w", !all.contains(w))
        }
    }

    /** Igor's journal of Tirgum 1.0.10 (10.12, 40 messages), with the dictionary of 1.0.11. */
    @Test fun journalOf110() {
        assumeTrue(models != null && File(models, "heen/model.bin").isFile)
        val dirs = mapOf("heen" to File(models, "heen"), "enru" to File(models, "enru"))
        val news = text("journal-2026-12-10-v110.txt").split("\n\n=====\n\n").map { it.trim() }
        val engine = Engine({ dirs }, { Glossary.BUILT_IN })
        engine.ensureLoaded()
        val t0 = System.nanoTime()
        val out = news.map { engine.translateTraced(it, null, "ru") }
        println("---- ${news.size} messages, ${(System.nanoTime() - t0) / 1_000_000} ms ----")
        for (k in news.indices) println("== $k\n${out[k].english}\n--\n${out[k].text}")
        val all = out.joinToString("\n") { it.text }
        for (w in MISSING_110) assertTrue("missing $w", all.contains(w))
        for (w in UNEXPECTED_110) assertTrue("unexpected $w", !all.contains(w))
    }

    private companion object {
        val MISSING_110 = listOf("абсорбции", "Абу Рукун", "генерал-майор", "друз", "квадроцикл", "передаче", "Дарио Амодеи",
            "Anthropic", "Мировой суд", "Нир Баркат", "«Ликуда»", "Айзенкот сделает", "полицейский автомобиль", "процедурами",
            "охранников", "Атали", "Яаков Ашер", "поименн", "«Оцма Йехудит»", "«Яхадут ха-Тора»")
        val UNEXPECTED_110 = listOf("посевов", "ассимилир", "борец", "свидетеля друзов", "кв.Т", "перекрыт", "Амуди", "Anthropoic",
            "ФАТХ", "Lикуд", "Linkud", "Блик", "Исакту", "Зелен", "Баракат", "автофото", "политических оповещений", "ашеры",
            "Атели", "супер ошибка", "моим именем", "году стало")
    }
}
