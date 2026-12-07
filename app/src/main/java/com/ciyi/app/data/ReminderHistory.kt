package com.ciyi.app.data

import com.ciyi.app.core.ReminderDelivery
import com.ciyi.app.core.ReminderKind
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

internal object ReminderHistory {
    const val PREFS_KEY = "reminder_delivery_history"

    fun encode(history: List<ReminderDelivery>): String = JSONArray(
        history.sortedBy { it.deliveredAtMillis }.map { delivery ->
            JSONObject()
                .put("kind", delivery.kind.name)
                .put("occurrenceAt", delivery.occurrenceAtMillis)
                .put("deliveredAt", delivery.deliveredAtMillis)
                .put("snoozed", delivery.snoozed)
        }
    ).toString()

    fun decode(raw: String?): List<ReminderDelivery> {
        if (raw.isNullOrBlank()) return emptyList()
        val value = runCatching {
            val tokens = JSONTokener(raw)
            val parsed = tokens.nextValue()
            if (parsed !is JSONArray || tokens.nextClean() != '\u0000') null else parsed
        }.getOrNull() ?: return emptyList()
        return (0 until value.length()).mapNotNull { index ->
            val row = value.optJSONObject(index) ?: return@mapNotNull null
            val kind = runCatching { ReminderKind.valueOf(row.getString("kind")) }.getOrNull()
                ?: return@mapNotNull null
            val occurrence = row.opt("occurrenceAt") as? Number ?: return@mapNotNull null
            val delivered = row.opt("deliveredAt") as? Number ?: return@mapNotNull null
            if (occurrence.toLong() < 0L || delivered.toLong() < 0L) return@mapNotNull null
            ReminderDelivery(kind, occurrence.toLong(), delivered.toLong(), row.optBoolean("snoozed", false))
        }.sortedBy { it.deliveredAtMillis }
    }
}
