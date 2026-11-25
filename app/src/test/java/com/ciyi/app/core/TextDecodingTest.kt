package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextDecodingTest {

    @Test
    fun decodesUtf8AndStripsBom() {
        val bytes = "\uFEFF单词,释义\nmemory,记忆".toByteArray(Charsets.UTF_8)
        val text = TextDecoding.decode(bytes)
        assertEquals("单词,释义\nmemory,记忆", text)
    }

    @Test
    fun fallsBackToGbkForExcelCsv() {
        val csv = "单词,释义\nmemory,记忆\nabandon,放弃"
        val text = TextDecoding.decode(csv.toByteArray(charset("GBK")))
        assertEquals(csv, text)
        val r = WordImporter.parse(text, "gbk.csv")
        assertEquals(2, r.words.size)
        assertEquals("记忆", r.words[0].meaning)
    }

    @Test
    fun binaryGarbageDoesNotThrowAndParsesToNothing() {
        val bytes = byteArrayOf(0x00, 0x7F, 0x40, -1, -2, 0x13, 0x0A)
        val text = TextDecoding.decode(bytes)
        assertFalse(text.isEmpty())
        assertEquals(0, WordImporter.parse(text, "junk.bin").words.size)
    }

    @Test
    fun plainAsciiIsUnchanged() {
        val csv = "word,meaning\nabandon,放弃"
        assertEquals(csv, TextDecoding.decode(csv.toByteArray(Charsets.UTF_8)))
        assertTrue(TextDecoding.decode(ByteArray(0)).isEmpty())
    }
}
