package com.ciyi.app.data

import com.ciyi.app.core.ZipLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray = zipOfBytes(
        *entries.map { (name, text) -> name to text.toByteArray(Charsets.UTF_8) }.toTypedArray()
    )

    private fun zipOfBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, data) ->
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun rejects(part: String, block: () -> Unit) {
        try {
            block()
            fail("expected IllegalArgumentException")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message!!, error.message!!.contains(part))
        }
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
    fun manifestCannotBeUsedAsItsOwnTsv() {
        val manifest = """{"banks":[{"code":"x","name":"X","version":1,"file":"manifest.json"}]}""" +
            "\t\t\t\t\t\t\t\t"
        rejects("manifest.json") {
            PackExchange.read(zipOf("manifest.json" to manifest))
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

    @Test
    fun exactZipLimitsAreAccepted() {
        val manifest = """{"banks":[{"code":"x","name":"X","version":1,"file":"x.tsv"}]}"""
        val tsv = "alpha\t/x/\tn.\t释义\t\t\t\t1\tciyi"
        val manifestSize = manifest.toByteArray(Charsets.UTF_8).size
        val tsvSize = tsv.toByteArray(Charsets.UTF_8).size
        val bytes = zipOf("manifest.json" to manifest, "x.tsv" to tsv)
        val packs = PackExchange.read(bytes, ZipLimits(
            maxEntries = 2,
            maxEntryBytes = maxOf(manifestSize, tsvSize).toLong(),
            maxTotalBytes = (manifestSize + tsvSize).toLong(),
            maxManifestBytes = manifestSize.toLong()
        ))
        assertEquals("alpha", packs.single().rows.single().headword)
    }

    @Test
    fun readRejectsTooManyEntries() {
        val bytes = zipOf(
            "manifest.json" to """{"banks":[{"code":"x","name":"X","version":1,"file":"x.tsv"}]}""",
            "x.tsv" to "alpha\t/x/\tn.\t释义\t\t\t\t1\tciyi"
        )
        rejects("项目") { PackExchange.read(bytes, ZipLimits(maxEntries = 1)) }
    }

    @Test
    fun readRejectsSingleEntryAboveLimit() {
        val manifest = """{"banks":[{"code":"x","name":"X","version":1,"file":"x.tsv"}]}"""
        val tsv = "alpha\t/x/\tn.\t${"释".repeat(200)}\t\t\t\t1\tciyi"
        rejects("单个项目") {
            PackExchange.read(
                zipOf("manifest.json" to manifest, "x.tsv" to tsv),
                ZipLimits(maxEntryBytes = tsv.toByteArray(Charsets.UTF_8).size - 1L)
            )
        }
    }

    @Test
    fun readRejectsTotalAboveLimit() {
        val manifest = """{"banks":[{"code":"x","name":"X","version":1,"file":"x.tsv"}]}"""
        val tsv = "alpha\t/x/\tn.\t释义\t\t\t\t1\tciyi"
        val total = manifest.toByteArray(Charsets.UTF_8).size + tsv.toByteArray(Charsets.UTF_8).size
        rejects("总大小") {
            PackExchange.read(
                zipOf("manifest.json" to manifest, "x.tsv" to tsv),
                ZipLimits(maxEntryBytes = total.toLong(), maxTotalBytes = total - 1L)
            )
        }
    }

    @Test
    fun readRejectsManifestAboveLimit() {
        val manifest = """{"banks":[{"code":"x","name":"X","version":1,"file":"x.tsv"}]}"""
        rejects("manifest.json") {
            PackExchange.read(
                zipOf("manifest.json" to manifest, "x.tsv" to "alpha\t/x/\tn.\t释义\t\t\t\t1\tciyi"),
                ZipLimits(maxManifestBytes = manifest.toByteArray(Charsets.UTF_8).size - 1L)
            )
        }
    }
}