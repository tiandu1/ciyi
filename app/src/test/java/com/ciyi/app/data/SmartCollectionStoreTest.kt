package com.ciyi.app.data

import com.ciyi.app.core.SmartCollectionKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * 1.28.2 智能集合谓词：每个集合精确命中、词头序、core 过滤、集合间可重叠不互斥。
 */
class SmartCollectionStoreTest {

    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: SmartCollectionStore
    private val now = 1_700_000_000_000L
    private val day = 86_400_000L

    @Before fun setup() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = object : JournalDatabase {
            override val inTransaction get() = !connection.autoCommit
            override fun execute(sql: String, args: List<Any?>) {
                connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, v -> s.setObject(i + 1, v) }
                    s.executeUpdate()
                }
            }
            override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> =
                connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, v -> s.setString(i + 1, v?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate {
                            r.metaData.getColumnName(it) to r.getObject(it)
                        })
                    } }
                }
        }
        (MigrationV2.CREATE_V2 + MigrationV12.CREATE_V12).forEach { db.execute(it) }
        db.execute("INSERT INTO banks(id,code,name,builtin,created_at) VALUES(1,'cet4','四级',1,?)", listOf(now))
        db.execute("INSERT INTO banks(id,code,name,builtin,created_at) VALUES(2,'ext','扩展',0,?)", listOf(now))

        // word(id, headword, tier)
        word(10, "abandon", 1)
        word(11, "zebra", 1)
        word(12, "apple", 1)
        word(13, "bannana", 1)
        word(14, "mango", 1)
        word(16, "lemon", 1)
        word(17, "kiwi", 1)
        word(18, "fig", 1)
        word(19, "olive", 2)   // 非核心：仅 coreOnly=false 计入
        word(20, "pear", 2)    // 非核心到期
        store = SmartCollectionStore(db)

        // progress(state, interval_days, lapses, due_at)
        progress(10, state = 2, interval = 6, lapses = 0, due = now - day)          // DUE
        progress(11, state = 2, interval = 6, lapses = 8, due = now + 100 * day)     // WEAK
        progress(12, state = 2, interval = 6, lapses = 1, due = now + 50 * day)      // 已学（仅因答错进 RECENT_ERRORS）
        progress(14, state = 2, interval = 30, lapses = 0, due = now - day)          // REFORGE + DUE
        progress(18, state = 2, interval = 6, lapses = 3, due = now + 50 * day)      // MULTI（已学但 lapses≥2）
        progress(20, state = 2, interval = 6, lapses = 0, due = now - day)           // 非核心 DUE

        // review_log：apple 两天前答错一次
        db.execute("INSERT INTO review_log(lexicon_id,bank_id,grade,at) VALUES(12,1,1,?)", listOf(now - 2 * day))

        // senses：lemon(16) 两个、fig(18) 两个、kiwi(17) 一个
        sense(16, 0); sense(16, 1)
        sense(18, 0); sense(18, 1)
        sense(17, 0)
    }

    @After fun tearDown() { connection.close() }

    private fun word(id: Int, headword: String, tier: Int) {
        db.execute("INSERT INTO lexicon(id,headword,meaning,tier) VALUES(?,?,?,?)", listOf(id, headword, "义", tier))
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,?,?)", listOf(id, id))
    }

    private fun progress(id: Int, state: Int, interval: Int, lapses: Int, due: Long) {
        db.execute(
            "INSERT INTO progress(lexicon_id,state,interval_days,lapses,due_at) VALUES(?,?,?,?,?)",
            listOf(id, state, interval, lapses, due)
        )
    }

    private fun sense(lex: Int, pos: Int) {
        val id = "%08x-0000-4000-8000-%06x%06x".format(lex, pos, lex) // 36 字符，满足 CHECK(length(id)=36)
        db.execute(
            "INSERT INTO word_senses(id,lexicon_id,position,definition) VALUES(?,?,?,?)",
            listOf(id, lex, pos, "义")
        )
    }

    private fun ids(kind: SmartCollectionKind, coreOnly: Boolean = true) =
        store.wordIds(kind, bankId = 1, coreOnly = coreOnly, now = now)

    @Test fun duePicksLearnedAndOverdueInCore() {
        assertEquals(listOf(10L, 14L), ids(SmartCollectionKind.DUE))
        // 关闭核心过滤后非核心 pear(20) 也进入，仍按词头序
        assertEquals(listOf(10L, 14L, 20L), ids(SmartCollectionKind.DUE, coreOnly = false))
    }

    @Test fun weakIsLapseThreshold() {
        assertEquals(listOf(11L), ids(SmartCollectionKind.WEAK))
    }

    @Test fun recentErrorsWithinWindow() {
        assertEquals(listOf(12L), ids(SmartCollectionKind.RECENT_ERRORS))
        // 一周前的错不计入
        db.execute("INSERT INTO review_log(lexicon_id,bank_id,grade,at) VALUES(13,1,1,?)", listOf(now - 30 * day))
        assertEquals(listOf(12L), ids(SmartCollectionKind.RECENT_ERRORS))
    }

    @Test fun newImportsAreUnlearned() {
        // 13 bannana、17 kiwi 无 progress；16 lemon 有 2 义项但也无 progress
        assertEquals(listOf(13L, 17L, 16L), ids(SmartCollectionKind.NEW_IMPORTS))
    }

    @Test fun readingReforgeMaturedAndDue() {
        assertEquals(listOf(14L), ids(SmartCollectionKind.READING_REFORGE))
    }

    @Test fun multiSenseUnmasteredNeedsTwoSensesAndNotSolid() {
        // 18 fig（2 义项、lapses≥2）、16 lemon（2 义项、未学）；17 kiwi 只 1 义项不算
        assertEquals(listOf(18L, 16L), ids(SmartCollectionKind.MULTI_SENSE_UNMASTERED))
    }

    @Test fun collectionsOrderFollowsViews() {
        val views = store.views(bankId = 1, coreOnly = true, now = now)
        assertEquals(SmartCollectionKind.ORDER, views.map { it.kind })
        assertEquals(
            mapOf(
                SmartCollectionKind.DUE to 2,
                SmartCollectionKind.WEAK to 1,
                SmartCollectionKind.RECENT_ERRORS to 1,
                SmartCollectionKind.NEW_IMPORTS to 3,
                SmartCollectionKind.READING_REFORGE to 1,
                SmartCollectionKind.MULTI_SENSE_UNMASTERED to 2,
            ),
            views.associate { it.kind to it.count }
        )
    }

    @Test fun coreOnlyExcludesNonCoreFromNewImports() {
        // olive(19) tier=2 无 progress：只在非核心视图出现
        assertEquals(false, ids(SmartCollectionKind.NEW_IMPORTS, coreOnly = true).contains(19L))
        assertEquals(true, ids(SmartCollectionKind.NEW_IMPORTS, coreOnly = false).contains(19L))
    }
}
