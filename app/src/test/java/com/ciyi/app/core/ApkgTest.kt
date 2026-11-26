package com.ciyi.app.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkgTest {

    private val sep = 0x1F.toChar()

    private fun buildApkg(schema: String, notes: List<Pair<String, String>>): ByteArray {
        val dbFile = File.createTempFile("apkg-fixture", ".db")
        dbFile.delete()
        DriverManager.getConnection("jdbc:sqlite:" + dbFile.absolutePath).use { conn ->
            conn.createStatement().use { st ->
                if (schema == "old") {
                    st.execute("CREATE TABLE col(id INTEGER PRIMARY KEY, models TEXT)")
                    st.execute("CREATE TABLE notes(id INTEGER PRIMARY KEY, mid TEXT, flds TEXT)")
                    st.execute(
                        "INSERT INTO col(id, models) VALUES(1, " +
                            "'{\"1\":{\"flds\":[{\"name\":\"Front\"},{\"name\":\"Back\"}," +
                            "{\"name\":\"Phonetic\"},{\"name\":\"Example\"}]}}')"
                    )
                } else {
                    st.execute("CREATE TABLE notetypes(id INTEGER PRIMARY KEY, name TEXT)")
                    st.execute("CREATE TABLE fields(ntid INTEGER, ord INTEGER, name TEXT)")
                    st.execute("CREATE TABLE notes(id INTEGER PRIMARY KEY, mid TEXT, flds TEXT)")
                    st.execute("INSERT INTO notetypes VALUES(1,'Basic')")
                    st.execute(
                        "INSERT INTO fields VALUES(1,0,'Front'),(1,1,'Back'),(1,2,'Phonetic'),(1,3,'Example')"
                    )
                }
                notes.forEachIndexed { i, (mid, flds) ->
                    st.execute(
                        "INSERT INTO notes(id, mid, flds) VALUES(${i + 1}, '$mid', '" +
                            flds.replace("'", "''") + "')"
                    )
                }
            }
        }
        val bytes = dbFile.readBytes()
        dbFile.delete()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("collection.anki2"))
            z.write(bytes)
            z.closeEntry()
        }
        return out.toByteArray()
    }

    private fun zipRaw(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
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

    private class JdbcDb(bytes: ByteArray) : Apkg.Db {
        private val file = File.createTempFile("apkg-read", ".db")
        private val conn: Connection

        init {
            file.writeBytes(bytes)
            conn = DriverManager.getConnection("jdbc:sqlite:" + file.absolutePath)
        }

        override fun tables(): Set<String> = runCatching {
            query("SELECT name FROM sqlite_master WHERE type='table'").map { it[0] }.toSet()
        }.getOrDefault(emptySet())

        override fun query(sql: String): List<List<String>> {
            val out = ArrayList<List<String>>()
            conn.createStatement().use { st ->
                st.executeQuery(sql).use { rs ->
                    val n = rs.metaData.columnCount
                    while (rs.next()) out += (1..n).map { rs.getString(it) ?: "" }
                }
            }
            return out
        }

        fun close() {
            conn.close()
            file.delete()
        }
    }

    private fun parse(bytes: ByteArray): WordImporter.Result {
        val col = Apkg.extractCollection(bytes)!!
        val db = JdbcDb(col)
        try {
            return Apkg.parse(db)
        } finally {
            db.close()
        }
    }

    @Test
    fun oldSchemaMapsFrontBack() {
        val r = parse(buildApkg("old", listOf("1" to "abandon${sep}放弃；抛弃")))
        assertEquals("APKG", r.detectedFormat)
        assertEquals(1, r.words.size)
        assertEquals("abandon", r.words[0].word)
        assertEquals("放弃；抛弃", r.words[0].meaning)
    }

    @Test
    fun newSchemaMapsFrontBack() {
        val r = parse(buildApkg("new", listOf("1" to "seek${sep}vt. 寻找")))
        assertEquals(1, r.words.size)
        assertEquals("seek", r.words[0].word)
        assertEquals("vt. 寻找", r.words[0].meaning)
    }

    @Test
    fun stripsHtmlSoundAndCloze() {
        val r = parse(
            buildApkg(
                "new",
                listOf("1" to "{{c1::seek}} [sound:x.mp3]${sep}<b>vt.</b> 寻找<br>探索")
            )
        )
        assertEquals("seek", r.words[0].word)
        assertEquals("vt. 寻找 探索", r.words[0].meaning)
    }

    @Test
    fun extraFieldsMappedByName() {
        val r = parse(
            buildApkg(
                "new",
                listOf("1" to "gentle${sep}温和的${sep}/ˈdʒentl/${sep}A gentle breeze.")
            )
        )
        val w = r.words[0]
        assertEquals("/ˈdʒentl/", w.phonetic)
        assertEquals("A gentle breeze.", w.example)
    }

    @Test
    fun dedupeAndSkipInvalid() {
        val r = parse(
            buildApkg(
                "new",
                listOf(
                    "1" to "Seek${sep}寻找",
                    "1" to "seek${sep}寻找",
                    "1" to "123${sep}数字",
                    "1" to "${sep}空词"
                )
            )
        )
        assertEquals(1, r.words.size)
        assertEquals(3, r.skipped)
    }

    @Test
    fun missingCollectionReturnsNull() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("media"))
            z.write(byteArrayOf(1))
            z.closeEntry()
        }
        assertNull(Apkg.extractCollection(out.toByteArray()))
    }

    @Test
    fun collectionRespectsExactLimitsAndStopsBeforeTail() {
        val bytes = zipRaw(
            "collection.anki2" to byteArrayOf(1, 2),
            "tail" to byteArrayOf(3)
        )
        assertArrayEquals(
            byteArrayOf(1, 2),
            Apkg.extractCollection(bytes, ZipLimits(maxEntries = 1, maxEntryBytes = 2, maxTotalBytes = 2))
        )
    }

    @Test
    fun collectionCountsEntriesBeforeIt() {
        val bytes = zipRaw("media/" to byteArrayOf(), "collection.anki2" to byteArrayOf(1))
        rejects("项目") {
            Apkg.extractCollection(bytes, ZipLimits(maxEntries = 1))
        }
    }

    @Test
    fun collectionRejectsSingleEntryAboveLimit() {
        val bytes = zipRaw("collection.anki2" to byteArrayOf(1, 2, 3))
        rejects("单个项目") {
            Apkg.extractCollection(bytes, ZipLimits(maxEntryBytes = 2))
        }
    }

    @Test
    fun collectionTotalIncludesSkippedMedia() {
        val bytes = zipRaw(
            "media" to byteArrayOf(1, 2, 3),
            "collection.anki2" to byteArrayOf(4, 5)
        )
        rejects("总大小") {
            Apkg.extractCollection(bytes, ZipLimits(maxTotalBytes = 4))
        }
    }

    @Test
    fun invalidDbThrows() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("collection.anki2"))
            z.write("not a sqlite database".toByteArray())
            z.closeEntry()
        }
        val col = Apkg.extractCollection(out.toByteArray())!!
        val db = JdbcDb(col)
        try {
            Apkg.parse(db)
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Anki"))
        } finally {
            db.close()
        }
    }

    @Test
    fun emptyNotesYieldEmpty() {
        val r = parse(buildApkg("new", emptyList()))
        assertEquals(0, r.words.size)
        assertEquals(0, r.skipped)
    }

    @Test
    fun meaningPlaceholderWhenBackEmpty() {
        val r = parse(buildApkg("new", listOf("1" to "offline$sep")))
        assertEquals("（待补充释义）", r.words[0].meaning)
    }

    @Test
    fun cleanDecodesEntities() {
        assertEquals("a & b < c", Apkg.clean("a &amp; b &lt; c"))
        assertEquals("don't", Apkg.clean("don&#39;t"))
    }
}