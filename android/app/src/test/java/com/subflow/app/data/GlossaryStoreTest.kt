package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryStoreTest {

    @Test
    fun roundTripsTermsAndSkipsBlanks() {
        val terms = listOf(
            GlossaryTerm("Kubera", "库贝拉"),
            GlossaryTerm("", "空"),
            GlossaryTerm("空白", "  "),
        )
        val restored = GlossaryStore.decode(GlossaryStore.encode(terms))
        assertEquals(1, restored.size)
        assertEquals("Kubera", restored[0].source)
        assertEquals("库贝拉", restored[0].target)
    }

    @Test
    fun keepsOnlyOneTermPerSource() {
        val restored = GlossaryStore.decode(
            GlossaryStore.encode(
                listOf(
                    GlossaryTerm("Kubera", "库贝拉"),
                    GlossaryTerm("kubera", "库贝拉2"),
                ),
            ),
        )
        assertEquals(1, restored.size)
    }

    @Test
    fun brokenJsonBecomesEmptyList() {
        assertTrue(GlossaryStore.decode("not json").isEmpty())
        assertTrue(GlossaryStore.decode(null).isEmpty())
    }
}
