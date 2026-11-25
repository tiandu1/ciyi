package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordImporterTest {

    @Test
    fun csvWithHeaderAndQuotedComma() {
        val csv = """
            word,phonetic,pos,meaning,example,example_zh,mnemonic
            abandon,/əˈbændən/,v.,"放弃；抛弃，遗弃",He abandoned the plan.,他放弃了计划。,band 乐队
            gentle,/ˈdʒentl/,adj.,温和的,A gentle breeze came in.,一阵微风进来。,gen 出生
        """.trimIndent()
        val r = WordImporter.parse(csv, "my.csv")
        assertEquals("CSV", r.detectedFormat)
        assertEquals(2, r.words.size)
        assertEquals("放弃；抛弃，遗弃", r.words[0].meaning)
        assertEquals("abandon", r.words[0].word)
        assertEquals(0, r.skipped)
    }

    @Test
    fun duplicateWordsCountedInSkipped() {
        val csv = "word,meaning\nabandon,放弃\nability,能力\nABANDON,再放弃\n"
        val r = WordImporter.parse(csv, "d.csv")
        assertEquals(2, r.words.size)
        assertEquals(1, r.skipped)
    }

    @Test
    fun csvChineseHeader() {
        val csv = "单词,音标,词性,释义,例句,例句翻译,助记\nmemory,/ˈmeməri/,n.,记忆,She has a good memory.,她记性很好。,memor 记忆"
        val r = WordImporter.parse(csv, "中文.csv")
        assertEquals(1, r.words.size)
        assertEquals("memory", r.words[0].word)
        assertEquals("记忆", r.words[0].meaning)
    }

    @Test
    fun tsvSevenColumns() {
        val tsv = "abandon\t/əˈbændən/\tv.\t放弃\tHe abandoned it.\t他放弃了。\tband"
        val r = WordImporter.parse(tsv, "a.tsv")
        assertEquals(1, r.words.size)
        assertEquals("/əˈbændən/", r.words[0].phonetic)
    }

    @Test
    fun jsonArrayAndObjectForms() {
        val json = """[{"word":"abandon","phonetic":"/əˈbændən/","meaning":"放弃","example":"He abandoned it."},
            {"headword":"gentle","translation":"温和的"}]"""
        val r = WordImporter.parse(json, "x.json")
        assertEquals(2, r.words.size)
        assertEquals("gentle", r.words[1].word)
        assertEquals("温和的", r.words[1].meaning)
    }

    @Test
    fun jsonMapForm() {
        val json = """{"abandon":"放弃","gentle":"温和的"}"""
        val r = WordImporter.parse(json, "map.json")
        assertEquals(2, r.words.size)
        assertTrue(r.words.any { it.word == "abandon" && it.meaning == "放弃" })
    }

    @Test
    fun plainTextVariants() {
        val txt = """
            # 注释
            abandon 放弃；抛弃
            gentle,温和的
            memory
        """.trimIndent()
        val r = WordImporter.parse(txt, "notes.txt")
        assertEquals(3, r.words.size)
        assertEquals("放弃；抛弃", r.words[0].meaning)
        assertEquals("温和的", r.words[1].meaning)
        assertEquals("（待补充释义）", r.words[2].meaning)
    }

    @Test
    fun dedupeAndSkipInvalidRows() {
        val csv = """
            word,meaning
            Abandon,放弃
            abandon,抛弃
            123,非法
            ,空行
            gentle,温和的
        """.trimIndent()
        val r = WordImporter.parse(csv, "d.csv")
        assertEquals(2, r.words.size)
        assertEquals("放弃", r.words[0].meaning) // 保留首条
        assertTrue(r.skipped >= 2)
    }

    @Test
    fun bomIsStripped() {
        val csv = "\uFEFFword,meaning\nabandon,放弃"
        val r = WordImporter.parse(csv, "bom.csv")
        assertEquals(1, r.words.size)
        assertEquals("abandon", r.words[0].word)
    }

    @Test
    fun emptyInputYieldsNothing() {
        val r = WordImporter.parse("", "empty.csv")
        assertEquals(0, r.words.size)
    }
}
