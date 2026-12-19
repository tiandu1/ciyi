package com.ciyi.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPOutputStream

/** 破坏性操作前的本机快照；V2 保留策略由设置决定。 */
object AutoBackup {

    private const val DIR = "backups"

    fun beforeMigration(context: Context, db: SQLiteDatabase) {
        val payload = JSONObject()
            .put("schemaVersion", 1)
            .put("kind", "pre-migration")
            .put("banks", dumpTable(db, "banks"))
            .put("words", dumpTable(db, "words"))
            .put("progress", dumpTable(db, "progress"))
            .put("review_log", dumpTable(db, "review_log"))
        write(context, payload, "auto", policyOf(context).keepCount)
    }

    internal fun policyOf(context: Context): AutoBackupPreferences {
        val prefs = context.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
        return LocalSettingsStore.read(prefs).autoBackup
    }

    fun snapshotV2(context: Context, db: SQLiteDatabase, kind: String = "manual") {
        val prefs = context.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
        val settings = LocalSettingsStore.read(prefs)
        val policy = settings.autoBackup
        if (!policy.enabled) return
        val algorithm = db.rawQuery("SELECT value FROM learning_meta WHERE key='algorithm'", null)
            .use { if (it.moveToFirst()) it.getString(0) else settings.algoMode.name }
            ?: settings.algoMode.name
        val text = v2Payload(
            dump = { table -> dumpTable(db, table) },
            settings = settings.backupSettingsJson(algorithm),
            exportedAt = System.currentTimeMillis(),
            kind = kind
        )
        write(context, JSONObject(text), "auto", policy.keepCount)
    }

    /** 自动快照与手动导出共用的 schema-13 全表载荷；`dump` 注入表转储，便于 JVM 验证字段保真。 */
    internal fun v2Payload(
        dump: (String) -> JSONArray,
        settings: JSONObject,
        exportedAt: Long,
        kind: String
    ): String = BackupCodec.build(
        banks = dump("banks"), lexicon = dump("lexicon"),
        bankWords = dump("bank_words"), progress = dump("progress"),
        reviewLog = dump("review_log"),
        settings = settings,
        exportedAt = exportedAt, kind = kind,
        folders = dump("card_folders"), folderItems = dump("folder_items"),
        learningEvents = dump("learning_events"),
        spellLog = dump("spell_log"),
        makeups = dump("streak_makeups"),
        personalContent = dump("personal_word_content"),
        achievements = dump("achievement_unlocks"),
        senses = dump("word_senses"),
        examples = dump("sense_examples"),
        senseTags = dump("sense_tags"),
        senseRecalls = dump("sense_recall_events"),
        wordTags = dump("word_tags")
    )

    fun listSnapshots(context: Context): List<File> {
        val dir = File(context.filesDir, DIR)
        return dir.listFiles { f -> f.name.startsWith("auto-") && f.name.endsWith(".json.gz") }
            ?.sortedByDescending { it.name } ?: emptyList()
    }

    internal fun dumpTable(db: SQLiteDatabase, table: String): JSONArray {
        val out = JSONArray()
        db.rawQuery("SELECT * FROM $table", null).use { c ->
            while (c.moveToNext()) {
                val row = JSONObject()
                c.columnNames.forEachIndexed { index, name ->
                    when (c.getType(index)) {
                        android.database.Cursor.FIELD_TYPE_NULL -> row.put(name, JSONObject.NULL)
                        android.database.Cursor.FIELD_TYPE_INTEGER -> row.put(name, c.getLong(index))
                        android.database.Cursor.FIELD_TYPE_FLOAT -> row.put(name, c.getDouble(index))
                        else -> row.put(name, c.getString(index))
                    }
                }
                out.put(row)
            }
        }
        return out
    }

    private fun write(
        context: Context,
        payload: JSONObject,
        prefix: String,
        keepCount: Int = AutoBackupPreferences().keepCount
    ) {
        val dir = File(context.filesDir, DIR).apply { check(isDirectory || mkdirs()) }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "$prefix-$stamp-${java.util.UUID.randomUUID()}.json.gz")
        val temporary = File(dir, "${file.name}.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                GZIPOutputStream(output).use { gzip ->
                    gzip.write(payload.toString().toByteArray(Charsets.UTF_8))
                    gzip.finish()
                    output.fd.sync()
                }
            }
            check(temporary.renameTo(file)) { "无法保存操作前备份" }
        } finally { temporary.delete() }
        dir.listFiles { f -> f.name.startsWith("auto-") && f.name.endsWith(".json.gz") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(keepCount.coerceIn(AutoBackupPreferences.MIN_KEEP, AutoBackupPreferences.MAX_KEEP))
            ?.forEach { it.delete() }
    }
}
