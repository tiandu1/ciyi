package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackExchangeTest {

    private fun row(word: String, tier: Int = 1) = PackRow(
        headword = word,
        phonetic = "/x/",
        pos = "n.",
        meaning = "释义 $word",
        example = "An example.",
        exampleZh = "一个例子。",
        mnemonic = "助记",
        tier = tier,
        source = "ciyi"
    )

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, text) ->
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun roundTripPreservesRowsAndManifest() {
        val bytes = PackExchange.build("mybank", "我的词本", listOf(row("alpha"), row("beta", 2)))
        val packs = PackExchange.read(bytes)
        assertEquals(1, packs.size)
        val p = packs[0]
        assertEquals("mybank", p.info.code)
        assertEquals("我的词本", p.info.name)
        assertEquals(2, p.info.total)
        assertEquals(1, p.info.tier1)
        assertEquals(2, p.rows.size)
        assertEquals("alpha", p.rows[0].headword)
        assertEquals("/x/", p.rows[0].phonetic)
        assertEquals("释义 beta", p.rows[1].meaning)
        assertEquals(2, p.rows[1].tier)
    }

    @Test
    fun rowSanitizesTabsAndNewlines() {
        val dirty = row("gamma").copy(meaning = "a\tb\nc")
        val tsv = PackExchange.row(dirty)
        val parsed = PackCatalog.parseRow(tsv)!!
        assertEquals("a b c", parsed.meaning)
        assertEquals(9, tsv.split('\t').size)
    }

    @Test
    fun readRejectsMissingManifest() {
        val bytes = zipOf("mybank.tsv" to "alpha\t/x/\tn.\t释义")
        try {
            PackExchange.read(bytes)
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("manifest"))
        }
    }

    @Test
    fun readRejectsMissingTsv() {
        val bytes = zipOf(
            "manifest.json" to """{"banks":[{"code":"x","name":"X","version":1,"file":"x.tsv"}]}"""
        )
        try {
            PackExchange.read(bytes)
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("x.tsv"))
        }
    }

    @Test
    fun readRejectsEmptyRows() {
        val bytes = zipOf(
            "manifest.json" to """{"banks":[{"code":"x","name":"X","version":1,"file":"x.tsv"}]}""",
            "x.tsv" to "\n\n"
        )
        try {
            PackExchange.read(bytes)
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("有效单词"))
        }
    }

    @Test
    fun multiBankPackReadsAllBanks() {
        val bytes = zipOf(
            "manifest.json" to """{"banks":[
                {"code":"a","name":"A","version":1,"file":"a.tsv"},
                {"code":"b","name":"B","version":1,"file":"b.tsv"}]}""",
            "a.tsv" to "alpha\t/x/\tn.\t释义\t\t\t\t1\tciyi",
            "b.tsv" to "beta\t/x/\tn.\t释义\t\t\t\t1\tciyi"
        )
        val packs = PackExchange.read(bytes)
        assertEquals(2, packs.size)
        assertEquals("a", packs[0].info.code)
        assertEquals("b", packs[1].info.code)
    }

    @Test
    fun readDedupesHeadwords() {
        val bytes = zipOf(
            "manifest.json" to """{"banks":[{"code":"x","name":"X","version":1,"file":"x.tsv"}]}""",
            "x.tsv" to "Alpha\t/x/\tn.\t释义\t\t\t\t1\tciyi\nalpha\t/x/\tn.\t释义2\t\t\t\t1\tciyi"
        )
        assertEquals(1, PackExchange.read(bytes)[0].rows.size)
    }
}