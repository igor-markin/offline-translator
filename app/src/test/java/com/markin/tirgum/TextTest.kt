package com.markin.tirgum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TextTest {
    @Test fun linksAndLinesStay() {
        val s = "שלום עולם\n\n​​https://t.me/yediotnews25\nראו @yediotnews25 עכשיו"
        val pieces = Text.split(s)
        assertEquals(s, pieces.joinToString("") { it.before + it.text + it.after })
        assertFalse(pieces.first { it.text.startsWith("https") }.translate)
        assertFalse(pieces.first { it.text == "@yediotnews25" }.translate)
        assertEquals(listOf("שלום עולם", "ראו", "עכשיו"), pieces.filter { it.translate }.map { it.text })
    }

    @Test fun languageByLetters() {
        assertEquals("he", Text.language("ראש השב״כ", null))
        assertEquals("ru", Text.language("Привет, мир", "he"))
        assertEquals("en", Text.language("Hello", "he"))
        assertEquals("en", Text.language("Hello", null))
        assertEquals("he", Text.code("iw"))
        assertEquals(null, Text.code(""))
        assertEquals("ru", Text.code("ru-RU"))
    }
}
