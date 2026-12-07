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
}
