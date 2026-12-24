package com.ciyi.app.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase

internal class AndroidJournalDatabase(private val db: SQLiteDatabase) : JournalDatabase {
    override val inTransaction get() = db.inTransaction()

    override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> =
        db.rawQuery(sql, args.map { it?.toString() }.toTypedArray()).use { c ->
            buildList {
                while (c.moveToNext()) add(c.columnNames.mapIndexed { index, name ->
                    name to when (c.getType(index)) {
                        Cursor.FIELD_TYPE_NULL -> null
                        Cursor.FIELD_TYPE_INTEGER -> c.getLong(index)
                        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(index)
                        else -> c.getString(index)
                    }
                }.toMap())
            }
        }

    override fun execute(sql: String, args: List<Any?>) { db.execSQL(sql, args.toTypedArray()) }

    override fun <T> runInTransaction(body: () -> T): T {
        db.beginTransaction()
        try {
            val result = body()
            db.setTransactionSuccessful()
            return result
        } finally { db.endTransaction() }
    }

    /** 只读快照用 NonExclusive 事务：与导出备份同一套办法，读之间不互相阻塞写入。 */
    override fun <T> readSnapshot(body: () -> T): T {
        db.beginTransactionNonExclusive()
        try {
            val result = body()
            db.setTransactionSuccessful()
            return result
        } finally { db.endTransaction() }
    }
}
