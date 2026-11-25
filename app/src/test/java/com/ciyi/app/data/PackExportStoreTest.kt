package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 词库包导出：两次读必须落在同一次快照里，且 NULL 列不再炸导出。 */
class PackExportStoreTest {

    private class FakeDb(
        private val banks: List<Map<String, Any?>>,
        private val words: List<Map<String, Any?>>
    ) : JournalDatabase {
        private var depth = 0
        val insideSnapshot = mutableListOf<Boolean>()
        override val inTransaction get() = depth > 0
        override fun <T> readSnapshot(body: () -> T): T {
            depth++
            try { return body() } finally { depth-- }
        }
        override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> {
            insideSnapshot += depth > 0
            return if (sql.contains("FROM banks")) banks else words
        }
        override fun execute(sql: String, args: List<Any?>) { error("导出不该写库") }
    }

    private fun word(headword: String, ord: Long, tier: Any? = 1, phonetic: Any? = "/x/") = mapOf(
        "headword" to headword, "phonetic" to phonetic, "pos" to "n.", "meaning" to "意思",
        "example" to null, "example_zh" to null, "mnemonic" to null, "tier" to tier)

    @Test fun bothReadsHappenInsideOneSnapshot() {
        val db = FakeDb(listOf(mapOf("code" to "cet4", "name" to "四级")), listOf(word("apple", 1)))
        PackExportStore(db).pack(7L)
        assertEquals("库信息与词行各一次读", 2, db.insideSnapshot.size)
        assertTrue("两次读必须在同一个快照内", db.insideSnapshot.all { it })
    }

    @Test fun packRoundTripsBankInfoAndWordOrder() {
        val words = listOf(word("banana", 2), word("apple", 1), word("cherry", 3))
        val bytes = PackExportStore(FakeDb(listOf(mapOf("code" to "cet4", "name" to "四级")), words)).pack(7L)
        val pack = PackExchange.read(bytes).single()
        assertEquals("cet4", pack.info.code)
        assertEquals("四级", pack.info.name)
        // 词序由 SQL 的 ORDER BY ord 决定，这里按夹具给定的行序原样导出。
        assertEquals(listOf("banana", "apple", "cherry"), pack.rows.map { it.headword })
        assertEquals(listOf(1, 1, 1), pack.rows.map { it.tier })
    }

    @Test fun nullColumnsExportAsEmptyInsteadOfCrashing() {
        // 旧写法把 cursor 的 null 直接塞进非空字段，PackExchange.row 一 replace 就抛，
        // 用户只看到「导出失败，请重试」。
        val words = listOf(word("apple", 1, tier = null, phonetic = null))
        val bytes = PackExportStore(FakeDb(listOf(mapOf("code" to "cet4", "name" to "四级")), words)).pack(7L)
        val row = PackExchange.read(bytes).single().rows.single()
        assertEquals("", row.phonetic)
        assertEquals("", row.example)
        assertEquals(2, row.tier)
    }

    @Test fun missingBankFallsBackToDefaults() {
        val bytes = PackExportStore(FakeDb(emptyList(), listOf(word("apple", 1)))).pack(99L)
        val pack = PackExchange.read(bytes).single()
        assertEquals("bank", pack.info.code)
        assertEquals("词库", pack.info.name)
    }
}
