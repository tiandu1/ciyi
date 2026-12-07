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
        val text = BackupCodec.build(
            banks = dumpTable(db, "banks"), lexicon = dumpTable(db, "lexicon"),
            bankWords = dumpTable(db, "bank_words"), progress = dumpTable(db, "progress"),
            reviewLog = dumpTable(db, "review_log"),
            settings = settings.backupSettingsJson(algorithm),
            exportedAt = System.currentTimeMillis(), kind = kind,
            folders = dumpTable(db, "card_folders"), folderItems = dumpTable(db, "folder_items"),
            learningEvents = dumpTable(db, "learning_events"),
            spellLog = dumpTable(db, "spell_log"),
            makeups = dumpTable(db, "streak_makeups"),
            personalContent = dumpTable(db, "personal_word_content"),
            achievements = dumpTable(db, "achievement_unlocks"),
            senses = dumpTable(db, "word_senses"),
            examples = dumpTable(db, "sense_examples"),
            senseTags = dumpTable(db, "sense_tags"),
            senseRecalls = dumpTable(db, "sense_recall_events")
        )
        write(context, JSONObject(text), "auto", policy.keepCount)
    }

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
