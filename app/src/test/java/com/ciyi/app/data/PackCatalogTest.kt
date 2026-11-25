package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackCatalogTest {

    private val manifest = """
        {
          "format": 2,
          "generatedAt": "2026-11-14T00:00:00.000Z",
          "coreWords": 1500,
          "banks": [
            {"code":"cet4","name":"四级","version":2,"file":"cet4.tsv","total":3848,"tier1":1072},
            {"code":"cet6","name":"六级","version":2,"file":"cet6.tsv","total":5439,"tier1":1121}
          ]
        }
    """.trimIndent()

    @Test
    fun parsesManifest() {
        val packs = PackCatalog.parseManifest(manifest)
        assertNotNull(packs)
        assertEquals(2, packs!!.size)
        assertEquals("cet4", packs[0].code)
        assertEquals("四级", packs[0].name)
        assertEquals(2, packs[0].version)
        assertEquals("cet4.tsv", packs[0].file)
        assertEquals(3848, packs[0].total)
        assertEquals(1072, packs[0].tier1)
    }

    @Test
    fun rejectsBrokenManifest() {
        assertNull(PackCatalog.parseManifest("not json"))
        assertNull(PackCatalog.parseManifest("""{"banks":[]}"""))
        assertNull(PackCatalog.parseManifest("""{"banks":[{"code":"","file":""}]}"""))
    }

    @Test
    fun parsesFullRow() {
        val row = PackCatalog.parseRow(
            "abandon\t/əˈbændən/\tv.\t放弃；抛弃\tThey abandon the plan.\t他们放弃了计划\ta+band+on\t1\ttatoeba:1277"
        )
        assertNotNull(row)
        assertEquals("abandon", row!!.headword)
        assertEquals("/əˈbændən/", row.phonetic)
        assertEquals("v.", row.pos)
        assertEquals("放弃；抛弃", row.meaning)
        assertEquals("They abandon the plan.", row.example)
        assertEquals("他们放弃了计划", row.exampleZh)
        assertEquals(1, row.tier)
        assertEquals("tatoeba:1277", row.source)
    }

    @Test
    fun parsesRowWithEmptyOptionalFields() {
        val row = PackCatalog.parseRow("centre\t/ˈsentə/\tn.\t中心\t\t\t\t2\tecdict")
        assertNotNull(row)
        assertEquals("", row!!.example)
        assertEquals("", row.exampleZh)
        assertEquals("", row.mnemonic)
        assertEquals(2, row.tier)
    }

    @Test
    fun rejectsShortOrBlankLines() {
        assertNull(PackCatalog.parseRow(""))
        assertNull(PackCatalog.parseRow("abandon\t/əˈbændən/\tv.\t放弃"))
        assertNull(PackCatalog.parseRow("\t/x/\tn.\t释义\t\t\t\t1\tecdict"))
    }

    @Test
    fun unknownTierFallsBackToTwo() {
        val row = PackCatalog.parseRow("word\t/wɜːd/\tn.\t词\t\t\t\t9\tecdict")
        assertNotNull(row)
        assertEquals(2, row!!.tier)
        assertTrue(row.tier in 1..2)
    }
}
