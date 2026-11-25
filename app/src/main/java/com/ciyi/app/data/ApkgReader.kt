package com.ciyi.app.data

import android.database.sqlite.SQLiteDatabase
import com.ciyi.app.core.Apkg
import com.ciyi.app.core.WordImporter
import java.io.File

/** .apkg → 词条列表：collection.anki2 解到临时文件，用系统 SQLite 只读打开。 */
object ApkgReader {

    fun parse(bytes: ByteArray): WordImporter.Result {
        val col = Apkg.extractCollection(bytes)
            ?: throw IllegalArgumentException("包内没有 collection.anki2，不是有效的 Anki 导出包")
        val tmp = File.createTempFile("ciyi-apkg", ".db")
        try {
            tmp.writeBytes(col)
            val db = SQLiteDatabase.openDatabase(tmp.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                return Apkg.parse(object : Apkg.Db {
                    override fun tables(): Set<String> = runCatching {
                        val out = HashSet<String>()
                        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                            while (c.moveToNext()) out.add(c.getString(0))
                        }
                        out
                    }.getOrDefault(emptySet())

                    override fun query(sql: String): List<List<String>> {
                        val out = ArrayList<List<String>>()
                        db.rawQuery(sql, null).use { c ->
                            while (c.moveToNext()) {
                                out += (0 until c.columnCount).map { c.getString(it) ?: "" }
                            }
                        }
                        return out
                    }
                })
            } finally {
                db.close()
            }
        } finally {
            tmp.delete()
        }
    }
}