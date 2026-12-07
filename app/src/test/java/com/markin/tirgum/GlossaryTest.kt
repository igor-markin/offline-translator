package com.markin.tirgum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryTest {
    private fun fix(s: String) = Glossary.fixRussian(s, Glossary.BUILT_IN)

    @Test fun igorsNewsOf0712() {
        // the Russian Offline Translator gave for yediotnews25 (Igor's message 07.12 14:08)
        assertEquals("Я заменю главу ШАБАК Зини", fix("Я заменю голову Шин Бет Зини"))
        assertEquals("сместить главу ШАБАКа, Давида Зини", fix("свергнуть главу Шин-бета, Давида Зини"))
        assertEquals("Согласно сообщению Михаэля Шемеша", fix("Согласно сообщению Майкла Шемеша"))
        assertEquals("председатель партии «Яшар!» Гади Айзенкот", fix("председатель Яшар Гади Айзенкот"))
        assertEquals("главу Моссада Романа Гофмана", fix("главу Моссада Романа Гоффмана"))
        assertEquals("использует Зини и Гофмана", fix("использует зини и Гоффмана"))
        assertEquals("после формирования правительства", fix("после создания правительства"))
        assertEquals("в качестве козыря на переговорах", fix("в качестве карты на переговорах"))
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
            нет знака
            /([/ => x
            """.trimIndent()
        )
        assertEquals(3, rules.size)
        assertEquals(2, errors.size)
        assertTrue(rules[0].source)
        assertEquals("«Яшар!» и Гофман", Glossary.fixRussian("Яшар и Гоффман", rules))
    }

    @Test fun hebrewMarksKeepPrefixesAndQuotes() {
        val (rules, _) = Glossary.parse("שב\"כ => ШАБАК")
        val (marked, ru) = Glossary.mark("ראש השב״כ דוד זיני", rules)
        assertEquals("ראש 9301 דוד זיני", marked)
        assertEquals(listOf("ШАБАК"), ru)
        assertEquals("head of ШАБАК", Glossary.unmark("head of 9301", ru))
        assertNull(Glossary.unmark("head of the service", ru))
        assertNull(Glossary.unmark("9301 and 9301", ru))
    }

    @Test fun groupsAndDollars() {
        val (rules, _) = Glossary.parse("/Шин Бет(а)?/ => ШАБАК\$1\nцена => 5 \$")
        assertEquals("ШАБАКа", Glossary.fixRussian("Шин Бета", rules))
        assertEquals("ШАБАК", Glossary.fixRussian("Шин Бет", rules))
        assertEquals("5 \$", Glossary.fixRussian("цена", rules))
    }
}
