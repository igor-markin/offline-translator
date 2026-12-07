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
        j.clear()
        assertEquals(0, j.count())
    }
}
