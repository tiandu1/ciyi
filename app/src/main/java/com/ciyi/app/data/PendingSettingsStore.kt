package com.ciyi.app.data

import org.json.JSONObject
import org.json.JSONTokener

data class PendingImportedSettings(
    val id: String,
    val settings: JSONObject,
    val challengeStartDay: Long,
    val raw: String
) {
    companion object {
        fun create(id: String, settings: JSONObject, challengeStartDay: Long): PendingImportedSettings {
            require(id.isNotBlank())
            require(challengeStartDay >= -1L)
            val copy = JSONObject(BackupCodec.canonical(settings))
            val root = JSONObject()
                .put("id", id)
                .put("settings", copy)
                .put("challengeStartDay", challengeStartDay)
            return PendingImportedSettings(id, copy, challengeStartDay, BackupCodec.canonical(root))
        }

        fun decode(raw: String): PendingImportedSettings? {
            return try {
                val tokens = JSONTokener(raw)
                val root = tokens.nextValue() as? JSONObject ?: return null
                if (tokens.nextClean() != '\u0000') return null
                val id = root.optString("id", "")
                val settings = root.optJSONObject("settings") ?: return null
                val day = root.opt("challengeStartDay") as? Number ?: return null
                val dayLong = day.toLong()
                if (id.isBlank() || dayLong < -1L || day.toDouble() != dayLong.toDouble()) return null
                PendingImportedSettings(id, JSONObject(BackupCodec.canonical(settings)), dayLong, raw)
            } catch (_: Exception) {
                null
            }
        }
    }
}

internal object PendingSettingsCommit {
    data class Snapshot(
        val settings: Settings,
        val appliedId: String?,
        val challengeStartDay: Long,
        val activityGoalTimeline: String? = null
    )

    fun apply(previous: Snapshot, commit: () -> Boolean, rollback: (Snapshot) -> Unit): Boolean {
        if (commit()) return true
        rollback(previous)
        return false
    }
}

internal class PendingSettingsStore(private val db: JournalDatabase) {
    sealed class Recovery {
        object None : Recovery()
        data class Apply(val pending: PendingImportedSettings) : Recovery()
        data class Acknowledge(val pending: PendingImportedSettings) : Recovery()
    }

    fun stage(pending: PendingImportedSettings) {
        check(db.inTransaction)
        db.execute(
            "INSERT OR REPLACE INTO learning_meta(key,value) VALUES(?,?)",
            listOf(DB_KEY, pending.raw)
        )
    }

    fun recovery(appliedId: String?): Recovery {
        val raw = db.query(
            "SELECT value FROM learning_meta WHERE key=?",
            listOf(DB_KEY)
        ).singleOrNull()?.get("value") as? String ?: return Recovery.None
        val pending = PendingImportedSettings.decode(raw) ?: return Recovery.None
        return if (appliedId == pending.id) Recovery.Acknowledge(pending) else Recovery.Apply(pending)
    }

    fun acknowledge(pending: PendingImportedSettings): Boolean {
        db.execute(
            "DELETE FROM learning_meta WHERE key=? AND value=?",
            listOf(DB_KEY, pending.raw)
        )
        return (db.query("SELECT changes() AS n").single()["n"] as Number).toInt() == 1
    }

    internal companion object {
        const val DB_KEY = "pending_imported_settings_v1"
        const val APPLIED_KEY = "pending_imported_settings_applied_v1"
    }
}
