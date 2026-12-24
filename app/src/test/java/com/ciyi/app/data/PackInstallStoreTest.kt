package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/** WS5/B1：PackInstallStore 整包安装/重建/幂等/回滚/共享进度保留（JdbcJournalDatabase 真实 SQLite）。 */
class PackInstallStoreTest {
    private lateinit var conn: Connection
    private lateinit var db: JdbcJournalDatabase
    private lateinit var store: PackInstallStore

    @Before fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = JdbcJournalDatabase(conn)
        db.schema()
        store = PackInstallStore(db, now = { 1_000L })
    }

    @After fun tearDown() { conn.close() }

    private fun row(
        word: String,
        phonetic: String = "/$word/",
        pos: String = "n.",
        meaning: String = "释义$word",
        example: String = "Example $word.",
        zh: String = "例句$word",
        mnemonic: String = "",
        tier: Int = 2,
    ) = PackRow(word, phonetic, pos, meaning, example, zh, mnemonic, tier, "test")

    private fun pack(code: String = "cet6", name: String = "六级", version: Int = 1, rows: List<PackRow>) =
        PackExchange.Pack(PackInfo(code, name, version, "$code.tsv", rows.size, rows.count { it.tier == 1 }), rows)

    private fun count(table: String, where: String = "1=1", args: List<Any?> = emptyList()): Int =
        (db.query("SELECT COUNT(*) AS n FROM $table WHERE $where", args).single()["n"] as Number).toInt()

    @Test fun freshInstallCreatesNonBuiltinBankWithOrderedLinks() {
        val result = db.tx { store.install(pack(rows = listOf(row("alpha", tier = 1), row("beta"), row("alpha")))) }
        assertTrue(result.created)
        assertEquals("六级", result.bankName)
        assertEquals(2, result.added)
        assertEquals(0, result.enriched)
        assertEquals(2, result.linked) // 重复词头去重
        val bank = db.query("SELECT * FROM banks WHERE id=?", listOf(result.bankId)).single()
        assertEquals("cet6", bank["code"])
        assertEquals("六级", bank["name"])
        assertEquals(0, (bank["builtin"] as Number).toInt())
        assertEquals(1, (bank["version"] as Number).toInt())
        assertEquals(1000L, (bank["created_at"] as Number).toLong())
        val links = db.query("SELECT lexicon_id, ord FROM bank_words WHERE bank_id=? ORDER BY ord", listOf(result.bankId))
        assertEquals(listOf(1, 2), links.map { (it["ord"] as Number).toInt() })
        val alpha = db.query("SELECT * FROM lexicon WHERE headword='alpha'").single()
        assertEquals("/alpha/", alpha["phonetic"])
        assertEquals("n.", alpha["pos"])
        assertEquals("释义alpha", alpha["meaning"])
        assertEquals(1, (alpha["tier"] as Number).toInt())
        assertEquals(listOf(LocalPackState("cet6", 1, false)), store.installed())
    }

    @Test fun reinstallRebuildsOrderAndPreservesProgressTagsFoldersPersonalAndExistingName() {
        // 先装 v1：alpha, beta；建立共享进度/标签/卡片夹/个人内容
        val first = db.tx {
            store.install(pack(version = 1, rows = listOf(row("alpha"), row("beta"))))
        }
        val alphaId = (db.query("SELECT id FROM lexicon WHERE headword='alpha'").single()["id"] as Number).toLong()
        val betaId = (db.query("SELECT id FROM lexicon WHERE headword='beta'").single()["id"] as Number).toLong()
        db.execute("UPDATE banks SET builtin=1, name='四级（用户名）' WHERE id=?", listOf(first.bankId))
        db.execute(
            "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at) VALUES(?,2,2.5,4,3,0,9000)",
            listOf(alphaId)
        )
        db.execute("INSERT INTO word_tags(lexicon_id,tag) VALUES(?,?)", listOf(alphaId, "高频"))
        val folderId = db.query("SELECT id FROM card_folders ORDER BY id LIMIT 1").single()["id"] as Number
        db.execute("INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(?,?,500)", listOf(folderId, alphaId))
        db.execute("INSERT INTO personal_word_content(lexicon_id,note,updated_at) VALUES(?,?,500)", listOf(alphaId, "我的笔记"))

        // 更新 v2：顺序 beta, gamma, alpha；alpha 音标/释义变更不覆盖，空 mnemonic 补上；beta 已有字段保留；gamma 新增
        val updatedRows = listOf(
            row("beta", phonetic = "/NEW-beta/", meaning = "新释义", tier = 1),
            row("gamma", tier = 1),
            row("alpha", mnemonic = "助记alpha", meaning = "覆盖尝试"),
        )
        val second = db.tx { store.install(pack(version = 2, rows = updatedRows)) }
        assertFalse(second.created)
        assertEquals(first.bankId, second.bankId)
        assertEquals("四级（用户名）", second.bankName)
        assertEquals(1, second.added) // gamma
        assertEquals(1, second.enriched) // alpha mnemonic 补空；alpha phonetic 已存在不覆盖
        assertEquals(3, second.linked)
        val bank = db.query("SELECT * FROM banks WHERE id=?", listOf(first.bankId)).single()
        assertEquals("四级（用户名）", bank["name"])
        assertEquals(1, (bank["builtin"] as Number).toInt())
        assertEquals(2, (bank["version"] as Number).toInt())

        val links = db.query(
            "SELECT l.headword, bw.ord FROM bank_words bw JOIN lexicon l ON l.id=bw.lexicon_id WHERE bw.bank_id=? ORDER BY bw.ord",
            listOf(first.bankId)
        )
        assertEquals(listOf("beta", "gamma", "alpha"), links.map { it["headword"] as String })
        assertEquals(listOf(1, 2, 3), links.map { (it["ord"] as Number).toInt() })

        val alpha = db.query("SELECT * FROM lexicon WHERE id=?", listOf(alphaId)).single()
        assertEquals("/alpha/", alpha["phonetic"]) // 不覆盖已有
        assertEquals("释义alpha", alpha["meaning"])
        assertEquals("助记alpha", alpha["mnemonic"]) // 只补空字段
        val beta = db.query("SELECT * FROM lexicon WHERE id=?", listOf(betaId)).single()
        assertEquals("/beta/", beta["phonetic"])
        assertEquals("释义beta", beta["meaning"])
        val gamma = db.query("SELECT * FROM lexicon WHERE headword='gamma'").single()
        assertEquals(1, (gamma["tier"] as Number).toInt())

        // 共享进度/标签/卡片夹/个人内容按 lexicon_id 保留
        assertEquals(3, (db.query("SELECT reps FROM progress WHERE lexicon_id=?", listOf(alphaId)).single()["reps"] as Number).toInt())
        assertEquals(1, count("word_tags", "lexicon_id=? AND tag='高频'", listOf(alphaId)))
        assertEquals(1, count("folder_items", "lexicon_id=?", listOf(alphaId)))
        assertEquals("我的笔记", db.query("SELECT note FROM personal_word_content WHERE lexicon_id=?", listOf(alphaId)).single()["note"])

        // 重复安装同版本幂等：不重复建词/链接，ord 稳定
        val third = db.tx { store.install(pack(version = 2, rows = updatedRows)) }
        assertEquals(0, third.added)
        assertEquals(0, third.enriched)
        assertEquals(3, third.linked)
        assertEquals(3, count("bank_words", "bank_id=?", listOf(first.bankId)))
        assertEquals(3, count("lexicon"))
    }

    @Test fun failedInstallRollsBackWholeTransaction() {
        try {
            db.tx {
                store.install(pack(rows = listOf(row("alpha"), row("beta"))))
                error("simulated failure")
            }
            throw AssertionError("应当抛出异常")
        } catch (e: IllegalStateException) {
            assertEquals("simulated failure", e.message)
        }
        assertEquals(0, count("banks"))
        assertEquals(0, count("bank_words"))
        assertEquals(0, count("lexicon"))
    }

    @Test fun packRepositoryInstallWrapsTransactionAndCommits() {
        val dir = java.nio.file.Files.createTempDirectory("ciyi-pack-repo").toFile()
        try {
            val repo = PackRepository(cacheDir = dir, appVersionCode = 90)
            val result = repo.installPack(pack(rows = listOf(row("alpha"), row("beta"))), db)
            assertTrue(result.created)
            assertEquals(2, result.linked)
            assertEquals(1, count("banks", "code='cet6'"))
            assertEquals(2, count("bank_words"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun customBankNamePreservedOnDownloadedPackUpdate() {
        val first = db.tx { store.install(pack(code = "custom_1", name = "旧名", version = 1, rows = listOf(row("w1")))) }
        db.execute("UPDATE banks SET name='我的自定义名' WHERE id=?", listOf(first.bankId))
        val second = db.tx { store.install(pack(code = "custom_1", name = "清单名", version = 2, rows = listOf(row("w1"), row("w2")))) }
        assertEquals("我的自定义名", second.bankName)
        assertEquals(1, second.added)
        assertNotNull(db.query("SELECT 1 FROM banks WHERE id=? AND version=2", listOf(first.bankId)).firstOrNull())
    }
}
