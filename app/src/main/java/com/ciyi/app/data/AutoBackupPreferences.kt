package com.ciyi.app.data

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

data class AutoBackupPreferences(
    val enabled: Boolean = true,
    val keepCount: Int = 3
) {
    fun normalized(): AutoBackupPreferences = copy(keepCount = keepCount.coerceIn(MIN_KEEP, MAX_KEEP))

    fun toJson(): JSONObject = normalized().let { value ->
        JSONObject().put("enabled", value.enabled).put("keepCount", value.keepCount)
    }

    fun encode(): String = toJson().toString()

    companion object {
        const val MIN_KEEP = 1
        const val MAX_KEEP = 20

        fun fromJson(
            value: JSONObject?,
            fallback: AutoBackupPreferences = AutoBackupPreferences()
        ): AutoBackupPreferences {
            val base = fallback.normalized()
            if (value == null) return base
            val count = when (val raw = value.opt("keepCount")) {
                is Int -> raw
                is Long -> raw.coerceIn(MIN_KEEP.toLong(), MAX_KEEP.toLong()).toInt()
                else -> base.keepCount
            }
            return base.copy(
                enabled = (value.opt("enabled") as? Boolean) ?: base.enabled,
                keepCount = count
            ).normalized()
        }

        fun decode(text: String?): AutoBackupPreferences {
            if (text == null) return AutoBackupPreferences()
            return try {
                val tokens = JSONTokener(text)
                val value = tokens.nextValue()
                if (value !is JSONObject || tokens.nextClean() != '\u0000') AutoBackupPreferences()
                else fromJson(value)
            } catch (_: JSONException) {
                AutoBackupPreferences()
            }
        }
    }
}
