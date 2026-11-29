package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoGlossaryTest {

    @Test
    fun findsKatakanaAndLatinNamesButNotStopWords() {
        val terms = AutoGlossary.candidates(
            listOf("リリーとクベラが来た", "The enemy Kubera appears"),
        )
        assertTrue(terms.contains("リリー"))
        assertTrue(terms.contains("クベラ"))
        assertTrue(terms.contains("Kubera"))
        assertTrue(!terms.contains("The"))
    }

    @Test
    fun parsesTermJsonAndDropsBlanks() {
        val terms = AutoGlossary.parseTerms(
            """{"terms":[{"source":"リリー","target":"莉莉"},{"source":"","target":"x"}]}""",
        )
        assertEquals(1, terms.size)
        assertEquals("莉莉", terms[0].target)
    }
}
