package com.markin.tirgum

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalTest {
    @Test fun keepsLastAndSplits() {
        val f = File.createTempFile("journal", ".txt").also { it.delete() }
        val j = Journal(f)
        for (i in 1..Journal.KEEP + 5) j.add("שלום $i\nשורה", "he", "ru", 10, "Привет $i\n\nабзац", null, "1.0.4")
        j.add("x", null, "ru", 1, null, "нет модели", "1.0.4")
        val all = j.read()
        assertEquals(Journal.KEEP, all.size)
        assertTrue(all.first().contains("שלום 7\nשורה"))
        assertTrue(all[all.size - 2].contains("Привет 205\n\nабзац"))
        assertTrue(all.last().contains("⚠️ Ошибка: нет модели"))
        j.add("שלום", "he", "ru", 5, "Привет", null, "1.0.5", english = "Hello", model = "big", cached = true, threads = 4)
        val last = j.read().last()
        assertTrue(last.contains("he→en big · ядер 4 · из кэша"))
        assertTrue(last.contains("שלום\n${Journal.ENGLISH}\nHello\n${Journal.SPLIT}\nПривет"))
        j.add("שלום", "he", "ru", 900, "Привет", null, "1.0.8", english = "Hello", model = "big", threads = 4, wait = 1200, loadMs = 2100)
        assertTrue(j.read().last().contains("· 900 мс · he→en big · ядер 4 · очередь 1200 мс · загрузка 2100 мс · Tirgum 1.0.8"))
        j.add("שלום", "he", "ru", 5, "Привет", null, "1.0.8", wait = 0)
        assertTrue(j.read().last().contains("· 5 мс · Tirgum 1.0.8"))
        j.add("שלום", "he", "ru", 0, "Привет", null, "1.0.10", model = "big", threads = 4, wait = 3000, joined = true)
        assertTrue(j.read().last().contains("· 0 мс · he→en big · ядер 4 · ждал такой же перевод · очередь 3000 мс · Tirgum"))
        j.add("שלום", "he", "ru", 800, "Привет", null, "1.0.10", wait = 2, idleMin = 12)
        assertTrue(j.read().last().contains("· 800 мс · простой 12 мин · очередь 2 мс · Tirgum"))
        j.add("שלום", "he", "ru", 800, "Привет", null, "1.0.10", idleMin = 0)
        assertTrue(!j.read().last().contains("простой"))
        j.clear()
        assertEquals(0, j.count())
    }
}
