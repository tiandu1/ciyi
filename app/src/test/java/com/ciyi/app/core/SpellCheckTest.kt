package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpellCheckTest {

    @Test
    fun normalize_trimLowerCollapse() {
        assertEquals("hello world", SpellCheck.normalize("  Hello   World  "))
        assertEquals("a b", SpellCheck.normalize("A\tB\n"))
        assertEquals("", SpellCheck.normalize("   "))
    }

    @Test
    fun isCorrect_ignoresCaseAndSpacing() {
        assertTrue(SpellCheck.isCorrect("  APPLE ", "apple"))
        assertTrue(SpellCheck.isCorrect("ice cream", "Ice   Cream"))
    }

    @Test
    fun isCorrect_wrongSpelling() {
        assertFalse(SpellCheck.isCorrect("aple", "apple"))
        assertFalse(SpellCheck.isCorrect("apple pie", "apple"))
    }

    @Test
    fun isCorrect_blankInputOrTarget() {
        assertFalse(SpellCheck.isCorrect("", "apple"))
        assertFalse(SpellCheck.isCorrect("   ", "apple"))
        assertFalse(SpellCheck.isCorrect("apple", ""))
        assertFalse(SpellCheck.isCorrect("apple", "   "))
    }
}