package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvTest {

    @Test
    fun plainCellsNeedNoQuotes() {
        assertEquals("word,meaning", Csv.row(listOf("word", "meaning")))
        assertEquals("", Csv.escape(""))
    }

    @Test
    fun quotesCommasAndNewlinesAreEscaped() {
        assertEquals("\"a,b\"", Csv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.escape("say \"hi\""))
        assertEquals("\"line1\nline2\"", Csv.escape("line1\nline2"))
    }

    @Test
    fun exportedCsvRoundTripsThroughImporter() {
        val csv = buildString {
            append(Csv.row(listOf("word", "phonetic", "pos", "meaning", "example", "example_zh", "mnemonic")))
            append('\n')
            append(Csv.row(listOf("abandon", "/əˈbændən/", "v.", "放弃, 抛弃", "He said \"no\".", "他说“不”。", "band")))
            append('\n')
        }
        val result = WordImporter.parse(csv, "export.csv")
        assertEquals("CSV", result.detectedFormat)
        assertEquals(1, result.words.size)
        val w = result.words.first()
        assertEquals("abandon", w.word)
        assertEquals("放弃, 抛弃", w.meaning)
        assertEquals("He said \"no\".", w.example)
    }
}
