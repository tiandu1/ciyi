package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTextTest {

    @Test
    fun normalizeTrimsAndCollapsesWhitespace() {
        assertEquals("take off", SearchText.normalize("  take   off \n"))
        assertEquals("", SearchText.normalize("   "))
    }

    @Test
    fun escapeLikeNeutralizesWildcardsAndBackslash() {
        assertEquals("100\\%", SearchText.escapeLike("100%"))
        assertEquals("a\\_b", SearchText.escapeLike("a_b"))
        assertEquals("c\\\\d", SearchText.escapeLike("c\\d"))
        assertEquals("water", SearchText.escapeLike("water"))
    }
}
