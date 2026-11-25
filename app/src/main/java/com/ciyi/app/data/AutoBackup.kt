package com.ciyi.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.ciyi.app.core.Backlog
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.ReminderPolicy
import com.ciyi.app.core.StudyMix
import com.ciyi.app.core.StudyTime
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPOutputStream

/**
 * 破坏性操作前的自动快照。
 * 文件保存为 files/backups/auto-YYYYMMDD-HHmmss.json.gz，只保留最近 3 份。
 */
object AutoBackup {

    private const val DIR = "backups"
    private const val KEEP = 3

    fun beforeMigration(context: Context, db: SQLiteDatabase) {
        val payload = JSONObject()
            .put("schemaVersion", 1)
            .put("kind", "pre-migration")
            .put("banks", dumpTable(db, "banks"))
            .put("words", dumpTable(db, "words"))
            .put("progress", dumpTable(db, "progress"))
            .put("review_log", dumpTable(db, "review_log"))
        write(context, payload, "auto")
    }

    fun snapshotV2(context: Context, db: SQLiteDatabase, kind: String = "manual") {
        val algorithm = db.rawQuery("SELECT value FROM learning_meta WHERE key='algorithm'", null)
            .use { if (it.moveToFirst()) it.getString(0) else context.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
                .getString("algo_mode", AlgoMode.SM2.name) }
        val prefs = context.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
        val text = BackupCodec.build(
            banks = dumpTable(db, "banks"), lexicon = dumpTable(db, "lexicon"),
            bankWords = dumpTable(db, "bank_words"), progress = dumpTable(db, "progress"),
            reviewLog = dumpTable(db, "review_log"),
            settings = JSONObject().put("algoMode", algorithm)
                .put("spellShowLength", prefs.getBoolean("spell_show_length", true))
                .put("spellShowFirst", prefs.getBoolean("spell_show_first", false))
                .put("spellAutoAdvance", prefs.getBoolean("spell_auto_advance", true))
                .put("spellRequireRetry", prefs.getBoolean("spell_require_retry", true))
                .put("spellUseSystemKeyboard", prefs.getBoolean("spell_use_system_keyboard", false))
                .put("spellAutoSpeak", prefs.getBoolean("spell_auto_speak", true))
                .put("showPersonalNote", prefs.getBoolean("show_personal_note", true))
                .put("dailyGoalWords", prefs.getInt("daily_goal_words", DailyGoal.DEFAULT_WORDS))
                .put("dailyGoalMinutes", prefs.getInt("daily_goal_minutes", StudyTime.DEFAULT_MINUTES))
                .put("dailyGoalMode", GoalMode.fromName(prefs.getString("daily_goal_mode", null)).name)
                .put("dayBoundaryHour", prefs.getInt("day_boundary_hour", DailyGoal.DEFAULT_BOUNDARY_HOUR))
                .put("makeupQuota", prefs.getInt("makeup_quota", DailyGoal.DEFAULT_MAKEUP_QUOTA))
                .put("backlogIntensity", prefs.getInt("backlog_intensity", Backlog.DEFAULT_INTENSITY))
                .put("strictMakeup", prefs.getBoolean("strict_makeup", false))
                .put("challengeEnabled", prefs.getBoolean("challenge_enabled", false))
                .put("challengeDays", prefs.getInt("challenge_days", Challenge.DEFAULT_DAYS))
                .put("challengeTargetWords", prefs.getInt("challenge_target_words", Challenge.DEFAULT_TARGET_WORDS))
                .put("newReviewMix", prefs.getString("study_mix", StudyMix.DEFAULT.name))
                .put("reminderHour", prefs.getInt("reminder_hour", ReminderPolicy.DEFAULT_HOUR))
                .put("reminderMinute", prefs.getInt("reminder_minute", ReminderPolicy.DEFAULT_MINUTE))
                .put("reminderSound", prefs.getBoolean("reminder_sound", true))
                .put("reminderVibrate", prefs.getBoolean("reminder_vibrate", false))
                .put("reminderPop", prefs.getBoolean("reminder_pop", false))
                .put("statistics", StatisticsPreferences.decode(prefs.getString("statistics", null)).toJson()),
            exportedAt = System.currentTimeMillis(), kind = kind,
            folders = dumpTable(db, "card_folders"), folderItems = dumpTable(db, "folder_items"),
            learningEvents = dumpTable(db, "learning_events"),
            spellLog = dumpTable(db, "spell_log"),
            makeups = dumpTable(db, "streak_makeups"),
            personalContent = dumpTable(db, "personal_word_content")
        )
        write(context, JSONObject(text), "auto")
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

    private fun write(context: Context, payload: JSONObject, prefix: String) {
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
            ?.drop(KEEP)
            ?.forEach { it.delete() }
    }
}
