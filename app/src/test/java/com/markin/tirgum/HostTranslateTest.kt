package com.markin.tirgum

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The real engine on this computer (scripts/host_jni.sh) with the real models:
 * ./gradlew testDebugUnitTest -Phost.lib=<dir> -Phost.models=<dir with heen/ and enru/>. Skipped without them.
 */
class HostTranslateTest {
    private val models = System.getProperty("host.models")?.let { File(it) }

    @Test fun igorsNews() {
        assumeTrue(models != null && File(models, "heen/model.bin").isFile)
        val engine = Engine({ mapOf("heen" to File(models, "heen"), "enru" to File(models, "enru")) }, { Glossary.BUILT_IN })
        val news = javaClass.getResource("/news-2026-12-07.txt")!!.readText()
        val t0 = System.nanoTime()
        val out = engine.translate(news, null, "ru")
        println("---- ${(System.nanoTime() - t0) / 1_000_000} ms ----\n$out\n----")
        val raw = Engine({ mapOf("heen" to File(models, "heen"), "enru" to File(models, "enru")) }, { emptyList() }).translate(news, null, "ru")
        println("---- без словаря ----\n$raw\n----")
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
        val news = javaClass.getResource("/journal-2026-12-08.txt")!!.readText().split("\n\n=====\n\n").map { it.trim() }
        val engine = Engine({ dirs }, { Glossary.BUILT_IN })
        engine.ensureLoaded()
        val t0 = System.nanoTime()
        val out = news.map { engine.translate(it, null, "ru") }
        println("---- ${news.size} сообщений, ${(System.nanoTime() - t0) / 1_000_000} мс ----")
        for (k in news.indices) println("== $k\n${out[k]}")
        val all = out.joinToString("\n")
        for (w in listOf("«Яхадут ха-Тора»", "«Дегель ха-Тора»", "«Яшар!»", "Мерц", "Разбираемся")) assertTrue("нет $w", all.contains(w))
        for (w in listOf("флага Торы", "Марч", "Мерец", "MKs", "Adv.", "шекелов", "Начальник штаба")) assertTrue("есть $w", !all.contains(w))
    }
}
