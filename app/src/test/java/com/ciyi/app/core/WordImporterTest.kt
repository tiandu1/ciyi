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

    @Test
    fun jsonWithoutSensesKeepsStructuredListEmpty() {
        val json = """[{"word":"abandon","meaning":"放弃","example":"He left.","example_zh":"他走了。"}]"""
        val r = WordImporter.parse(json, "a.json")
        assertEquals(1, r.words.size)
        assertTrue(r.words[0].senses.isEmpty())
        assertEquals("放弃", r.words[0].meaning)
    }

    @Test
    fun jsonWithStructuredSensesParsesDefinitionsAndExamples() {
        val json = """
            [{"word":"lag","meaning":"落后","senses":[
              {"pos":"v.","definition":"落后于","source":"牛津","examples":[
                {"text":"Rural schools lag behind.","translation":"农村学校落后。","source":""},
                {"translation":"无英文例句应被跳过"}
              ]},
              {"pos":"n.","definition":"滞后量"}
            ]}]
        """.trimIndent()
        val r = WordImporter.parse(json, "senses.json")
        val senses = r.words[0].senses
        assertEquals(2, senses.size)
        assertEquals("落后于", senses[0].definition)
        assertEquals("牛津", senses[0].source)
        // 无 text 的例句被跳过，仅保留一条。
        assertEquals(1, senses[0].examples.size)
        assertEquals("Rural schools lag behind.", senses[0].examples[0].text)
        assertEquals("农村学校落后。", senses[0].examples[0].translation)
        assertEquals("滞后量", senses[1].definition)
        assertTrue(senses[1].examples.isEmpty())
    }

    @Test
    fun jsonSenseWithoutDefinitionIsSkipped() {
        val json = """[{"word":"x","meaning":"m","senses":[{"pos":"n.","examples":[{"text":"e"}]}]}]"""
        val r = WordImporter.parse(json, "d.json")
        assertTrue(r.words[0].senses.isEmpty())
    }

    @Test
    fun csvImportNeverProducesStructuredSenses() {
        val r = WordImporter.parse("word,meaning\nabandon,放弃\n", "a.csv")
        assertTrue(r.words[0].senses.isEmpty())
    }

    private fun imp(word: String) =
        WordImporter.Imported(word, "", "", "义", "", "", "")

    @Test
    fun splitAgainstExistingCountsCaseInsensitiveMembership() {
        val words = listOf(imp("abandon"), imp("Ability"), imp("zebra"))
        val existing = setOf("abandon", "ability") // 小写键
        val (fresh, exist) = WordImporter.splitAgainstExisting(words, existing)
        assertEquals(1, fresh) // zebra
        assertEquals(2, exist) // abandon + Ability(忽略大小写)
    }

    @Test
    fun splitAgainstExistingEmptyInputs() {
        assertEquals(0 to 0, WordImporter.splitAgainstExisting(emptyList(), setOf("x")))
        val (fresh, exist) = WordImporter.splitAgainstExisting(listOf(imp("new")), emptySet())
        assertEquals(1, fresh); assertEquals(0, exist)
    }
}
