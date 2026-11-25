package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

class FolderQueriesTest {
    private lateinit var db: Connection

    @Before
    fun setup() {
        Class.forName("org.sqlite.JDBC")
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        db.createStatement().use { s ->
            (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV4.CREATE_V4 + MigrationV5.CREATE_V5)
                .forEach { s.execute(it) }
            s.execute("INSERT INTO banks(id,code,name,created_at) VALUES(1,'a','A',0),(2,'b','B',0)")
            s.execute("INSERT INTO lexicon(id,headword,tier) VALUES(1,'one',1),(2,'two',2),(3,'orphan',1)")
            s.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,1,2),(2,1,1),(2,2,2)")
            s.execute("INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(1,1,10),(1,2,20),(1,3,30)")
        }
    }

    @After fun close() { db.close() }

    private fun words(bank: Long = -1, preferred: Long = 1, core: Boolean = false): List<Pair<Long, Long>> =
        db.prepareStatement(FolderQueries.WORDS).use { q ->
            listOf(bank, bank, preferred, 1L, bank, bank, if (core) 1L else 0L)
                .forEachIndexed { i, v -> q.setLong(i + 1, v) }
            q.executeQuery().use { r -> buildList { while (r.next()) add(r.getLong(1) to r.getLong(2)) } }
        }

    @Test fun allBanksIncludesOrphansAndChoosesPreferredBankWithoutDuplicates() {
        assertEquals(listOf(3L to -1L, 2L to 2L, 1L to 1L), words())
        assertEquals(1L to 2L, words(preferred = 2).last())
    }

    @Test fun currentBankFilterExcludesOtherBanksAndOrphans() {
        assertEquals(listOf(1L to 1L), words(bank = 1))
        assertTrue(words(bank = 99).isEmpty())
    }

    @Test fun coreFilterPreservesOrphanCoreWords() {
        assertEquals(listOf(3L to -1L, 1L to 1L), words(core = true))
    }

    @Test fun missingDefaultTargetDoesNotClearExistingDefault() {
        db.prepareStatement(FolderQueries.SET_DEFAULT).use { q ->
            q.setLong(1, 999); q.setLong(2, 999); q.executeUpdate()
        }
        db.createStatement().use { s ->
            s.executeQuery("SELECT id FROM card_folders WHERE is_default=1").use { r ->
                assertTrue(r.next()); assertEquals(1L, r.getLong(1)); assertTrue(!r.next())
            }
            s.execute("INSERT INTO card_folders(id,name,created_at) VALUES(2,'第二夹',1)")
        }
        db.prepareStatement(FolderQueries.SET_DEFAULT).use { q ->
            q.setLong(1, 2); q.setLong(2, 2); q.executeUpdate()
        }
        db.createStatement().use { s ->
            s.executeQuery("SELECT id FROM card_folders WHERE is_default=1").use { r ->
                assertTrue(r.next()); assertEquals(2L, r.getLong(1)); assertTrue(!r.next())
            }
        }
    }

    @Test fun moreThanFiveHundredWordsAreNotSilentlyTruncated() {
        db.autoCommit = false
        db.createStatement().use { s ->
            for (id in 4..620) {
                s.execute("INSERT INTO lexicon(id,headword) VALUES($id,'word$id')")
                s.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,$id,$id),(2,$id,$id)")
                s.execute("INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(1,$id,$id)")
            }
        }
        db.commit()
        val legacyIds = db.createStatement().use { s ->
            s.executeQuery("""SELECT l.id FROM folder_items fi
                JOIN lexicon l ON l.id=fi.lexicon_id
                JOIN bank_words bw ON bw.lexicon_id=l.id
                WHERE fi.folder_id=1 ORDER BY fi.created_at DESC LIMIT 500""").use { r ->
                buildSet { while (r.next()) add(r.getLong(1)) }
            }
        }
        assertEquals(250, legacyIds.size)
        assertEquals(620, words().size)
        assertEquals(620, words().map { it.first }.toSet().size)
    }
}
