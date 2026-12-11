package com.markin.tirgum

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The dictionary shared with Hebrew Live and Chrome (assets/tirgum-core), next to the old rules. */
class SharedTermsTest {
    @Before fun load() = SharedTerms.load(File("src/main/assets/tirgum-core/terms.tsv").readText())

    private fun he(text: String) = Glossary.mark(text, Glossary.BUILT_IN, Stage.HE)

    @Test fun termAfterAPrefixKeepsThePrefixApart() {
        val (marked, ru) = he("קיבלתי מכתב ממס הכנסה אתמול")
        assertEquals("קיבלתי מכתב מ 9301 אתמול", marked)
        assertEquals(1, ru.size)
    }

    @Test fun theArticleGoesWithTheTerm() {
        val (marked, _) = he("אני צריך את המרשם היום")
        assertEquals("אני צריך את 9301 היום", marked)
    }

    @Test fun caseFollowsThePrepositionOfTheTranslation() {
        val (_, ru) = he("קיבלתי מכתב ממס הכנסה אתמול")
        assertEquals("Вчера я получил письмо от налоговой.", Glossary.unmark("Вчера я получил письмо от 9301.", ru))
        val (_, ru2) = he("אני מתקשר למס הכנסה כל יום")
        assertEquals("Я звоню налоговой каждый день.", Glossary.unmark("Я звоню 9301 каждый день.", ru2))
        val (_, ru3) = he("הלכתי לחיפה אתמול")
        assertEquals("Вчера я ходил в Хайфу.", Glossary.unmark("Вчера я ходил в 9301.", ru3))
        assertEquals("Я живу в Хайфе.", Glossary.unmark("Я живу в 9301.", ru3))
    }

    @Test fun marksOfTheOldRulesComeFirstAndKeepTheirNumbers() {
        val (marked, ru) = he("האדמו\"ר מגור נפגש עם נציג מס הכנסה")
        assertEquals("9301 נפגש עם נציג 9302", marked)
        assertEquals("Гурский ребе", ru[0])
        assertEquals("Гурский ребе и налоговая", Glossary.unmark("9301 и 9302", ru))
        assertTrue(Glossary.keeps("9301 и 9302", ru))
    }

    @Test fun aTermAtTheStartOfASentenceGoesInQuotes() {
        val (marked, ru) = he("מס הכנסה שלח הודעה אתמול")
        assertEquals("\"9301\" שלח הודעה אתמול", marked)
        assertEquals("Вчера налоговая отправила письмо.", Glossary.unmark("Вчера \"9301\" отправила письмо.", ru))
        assertEquals("налоговая отправила письмо.", Glossary.unmark("«9301» отправила письмо.", ru))
        assertEquals("налоговая отправила письмо.", Glossary.unmark("9301 отправила письмо.", ru))
    }

    @Test fun lostMarkIsStillNoticed() {
        val (_, ru) = he("ממס הכנסה")
        assertEquals(null, Glossary.unmark("письмо от налоговой", ru))
    }

    @Test fun englishTermIsReplacedInPlace() {
        val (marked, ru) = he("ראיתי את הר המכוש אתמול")
        assertEquals("ראיתי את Mount Pickaxe אתמול", marked)
        assertTrue(ru.isEmpty())
        // the shared reader alone: the prefix stays apart as its own word (the old rule glues it, «בMount»)
        assertEquals("טיילנו ב Mount Pickaxe", SharedTerms.mark("טיילנו בהר המכוש", mutableListOf(), 0))
    }

    @Test fun textWithHebrewPointsIsLeftAlone() {
        val text = "ממס הכנסה וגם אָזוֹר"
        assertEquals(text, SharedTerms.mark(text, mutableListOf(), 0))
    }

    @Test fun anEmptyDictionaryChangesNothing() {
        SharedTerms.load("he\tru\ten\tscope\tregister\ttopic\tsource\tprefix\tforms\n")
        val (marked, ru) = he("קיבלתי מכתב ממס הכנסה אתמול")
        assertEquals("קיבלתי מכתב ממס הכנסה אתמול", marked)
        assertTrue(ru.isEmpty())
    }
}
