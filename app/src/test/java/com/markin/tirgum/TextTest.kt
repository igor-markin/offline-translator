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

    @Test fun bulletsAndHeadingsApart() {
        val s = " - דיווח: האלוף ניצן אלון הוא המועמד\nשעה: 10:30"
        val pieces = Text.split(s)
        assertEquals(s, pieces.joinToString("") { it.before + it.text + it.after })
        assertEquals(listOf("דיווח:", "האלוף ניצן אלון הוא המועמד", "שעה: 10:30"), pieces.filter { it.translate }.map { it.text })
    }

    @Test fun longerHeadingApart() {
        // journal of 1.0.9: a heading of four words before a colon vanished from the Russian
        val s = "גרסאות סותרות במגעים הקואליציוניים: בש\"ס מכחישים כל קשר עם גוש איזנקוט"
        assertEquals(listOf("גרסאות סותרות במגעים הקואליציוניים:", "בש\"ס מכחישים כל קשר עם גוש איזנקוט"), Text.split(s).filter { it.translate }.map { it.text })
        // a colon after eight words is a sentence, not a heading
        val long = "אחד שתיים שלוש ארבע חמש שש שבע שמונה: תשע עשר אחת עשרה"
        assertEquals(listOf(long), Text.split(long).filter { it.translate }.map { it.text })
    }

    @Test fun emojiStay() {
        val s = "7️⃣2️⃣0️⃣2️⃣ זו ההזדמנות שלכם 🥂✨\n➕ ספריית VOD ענקית\n🎁 Netflix"
        val pieces = Text.split(s)
        assertEquals(s, pieces.joinToString("") { it.before + it.text + it.after })
        assertEquals(listOf("זו ההזדמנות שלכם", "ספריית VOD ענקית", "Netflix"), pieces.filter { it.translate }.map { it.text })
        assertFalse(pieces.first { it.text.startsWith("7") }.translate)
        assertFalse(pieces.first { it.text == "🥂✨" }.translate)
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
