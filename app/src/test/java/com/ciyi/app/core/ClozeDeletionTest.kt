package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClozeDeletionTest {

    @Test fun blanksTargetWordInExample() {
        val r = ClozeDeletion.sentence("They often abandon the plan.", "abandon")
        assertEquals("They often ____ the plan.", r)
    }

    @Test fun doesNotBlankInflectedForm() {
        // 整词匹配：目标 abandon 不应命中 abandoned。
        assertNull(ClozeDeletion.sentence("He abandoned the plan.", "abandon"))
    }

    @Test fun caseInsensitiveWholeWord() {
        // 例句里首字母大写也应命中（整词、忽略大小写）。
        val r = ClozeDeletion.sentence("Abandon all hope.", "abandon")
        assertEquals("____ all hope.", r)
    }

    @Test fun returnsNullWhenWordAbsent() {
        assertNull(ClozeDeletion.sentence("The system works.", "abandon"))
    }

    @Test fun returnsNullForBlankInputs() {
        assertNull(ClozeDeletion.sentence("", "abandon"))
        assertNull(ClozeDeletion.sentence("some example", ""))
    }

    @Test fun doesNotBlankSubstringOfLongerWord() {
        // "art" 只挖独立出现的词，不命中 "heart" 内部（整词边界）。
        val r = ClozeDeletion.sentence("Art imitates life, heart too.", "art")
        assertEquals("____ imitates life, heart too.", r)
    }

    @Test fun hyphenatedWordBlanked() {
        val r = ClozeDeletion.sentence("by-product is a thing", "by-product")
        assertEquals("____ is a thing", r)
    }
}
