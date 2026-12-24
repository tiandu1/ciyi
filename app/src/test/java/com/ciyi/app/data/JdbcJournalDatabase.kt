package com.ciyi.app.data

import java.sql.Connection

/**
 * T9：JVM 行为测试夹具。
 * - execute 保留参数原生类型（与 Android `execSQL(sql, Object[])` 一致）；
 * - query 全部参数转文本绑定（与设备 `AndroidJournalDatabase.query` 的 `toString()` 一致），
 *   这样漏写 `CAST(? AS INTEGER)` 的 SQL 在夹具上会像设备一样暴露问题。
 */
internal class JdbcJournalDatabase(val connection: Connection) : JournalDatabase {
    override val inTransaction: Boolean get() = !connection.autoCommit

    override fun execute(sql: String, args: List<Any?>) {
        connection.prepareStatement(sql).use { s ->
            args.forEachIndexed { i, v -> s.setObject(i + 1, v) }
            s.executeUpdate()
        }
    }

    override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> =
        connection.prepareStatement(sql).use { s ->
            args.forEachIndexed { i, v -> s.setString(i + 1, v?.toString()) }
            s.executeQuery().use { r ->
                buildList {
                    while (r.next()) {
                        add((1..r.metaData.columnCount).associate {
                            r.metaData.getColumnName(it) to r.getObject(it)
                        })
                    }
                }
            }
        }

    override fun <T> runInTransaction(body: () -> T): T = tx(body)

    /** 事务内执行 block 并提交；异常回滚后重新抛出。 */
    fun <T> tx(block: () -> T): T {
        connection.autoCommit = false
        try {
            val result = block()
            connection.commit()
            return result
        } catch (e: Throwable) {
            runCatching { connection.rollback() }
            throw e
        } finally {
            connection.autoCommit = true
        }
    }

    /** 事务内执行 block，无论成功失败都回滚（用于模拟外层事务失败）。 */
    fun rollbackAlways(block: () -> Unit) {
        connection.autoCommit = false
        try {
            block()
        } finally {
            runCatching { connection.rollback() }
            connection.autoCommit = true
        }
    }

    fun int(sql: String, vararg args: Any?): Int =
        (query(sql, args.toList()).singleOrNull()?.values?.firstOrNull() as? Number)?.toInt() ?: 0

    fun schema() = MigrationRunner.createSchema { execute(it) }
}
