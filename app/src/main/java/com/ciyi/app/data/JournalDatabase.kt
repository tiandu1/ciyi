package com.ciyi.app.data

internal interface JournalDatabase {
    val inTransaction: Boolean
    fun query(sql: String, args: List<Any?> = emptyList()): List<Map<String, Any?>>
    fun execute(sql: String, args: List<Any?> = emptyList())

    /**
     * 把一组只读查询收进同一次快照，避免多条语句之间被别的写入插进来、拼出跨时刻的半份数据。
     * 默认实现不加锁（内存夹具够用）；Android 侧覆盖成 `beginTransactionNonExclusive`。
     */
    fun <T> readSnapshot(body: () -> T): T = body()

    /** 写事务：成功提交，失败回滚（Android=SQLite begin/endTransaction；JVM=connection tx）。 */
    fun <T> runInTransaction(body: () -> T): T = body()

    fun insert(table: String, values: Map<String, Any?>): Long {
        execute("INSERT INTO $table(${values.keys.joinToString()}) VALUES(${values.keys.joinToString { "?" }})", values.values.toList())
        return (query("SELECT last_insert_rowid() AS id").single().getValue("id") as Number).toLong()
    }

    fun update(table: String, values: Map<String, Any?>, id: Long) {
        execute("UPDATE $table SET ${values.keys.joinToString { "$it=?" }} WHERE id=?", values.values.toList() + id)
        check((query("SELECT changes() AS n").single().getValue("n") as Number).toInt() == 1)
    }
}
