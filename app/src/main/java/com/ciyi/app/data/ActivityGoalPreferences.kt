package com.ciyi.app.data

import com.ciyi.app.core.ActivityCounts
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

data class ActivityGoalPreferences(
    val enabled: Boolean = false,
    val newWordWeight: Int = 1,
    val reviewWeight: Int = 1,
    val practiceWeight: Int = 1,
    val includeSpelling: Boolean = false,
    val spellingWeight: Int = 1,
) {
    fun normalized(): ActivityGoalPreferences = copy(
        newWordWeight = newWordWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT),
        reviewWeight = reviewWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT),
        practiceWeight = practiceWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT),
        spellingWeight = spellingWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT),
    )

    fun units(counts: ActivityCounts): Int {
        if (!enabled) return 0
        val value = normalized()
        return value.newWordWeight * counts.newWords +
            value.reviewWeight * counts.reviews +
            value.practiceWeight * counts.practices +
            if (value.includeSpelling) value.spellingWeight * counts.spellings else 0
    }

    fun toJson(): JSONObject = normalized().let { value ->
        JSONObject()
            .put("enabled", value.enabled)
            .put("newWordWeight", value.newWordWeight)
            .put("reviewWeight", value.reviewWeight)
            .put("practiceWeight", value.practiceWeight)
            .put("includeSpelling", value.includeSpelling)
            .put("spellingWeight", value.spellingWeight)
    }

    fun encode(): String = toJson().toString()

    companion object {
        const val MIN_WEIGHT = 1
        const val MAX_WEIGHT = 20

        fun fromJson(value: JSONObject?, fallback: ActivityGoalPreferences = ActivityGoalPreferences()): ActivityGoalPreferences {
            val base = fallback.normalized()
            if (value == null) return base
            return base.copy(
                enabled = (value.opt("enabled") as? Boolean) ?: base.enabled,
                newWordWeight = weight(value.opt("newWordWeight"), base.newWordWeight),
                reviewWeight = weight(value.opt("reviewWeight"), base.reviewWeight),
                practiceWeight = weight(value.opt("practiceWeight"), base.practiceWeight),
                includeSpelling = (value.opt("includeSpelling") as? Boolean) ?: base.includeSpelling,
                spellingWeight = weight(value.opt("spellingWeight"), base.spellingWeight),
            ).normalized()
        }

        fun decode(text: String?): ActivityGoalPreferences {
            if (text == null) return ActivityGoalPreferences()
            return try {
                val tokens = JSONTokener(text)
                val value = tokens.nextValue()
                if (value !is JSONObject || tokens.nextClean() != '\u0000') ActivityGoalPreferences()
                else fromJson(value)
            } catch (_: JSONException) {
                ActivityGoalPreferences()
            }
        }

        private fun weight(raw: Any?, fallback: Int): Int = when (raw) {
            is Int -> raw
            is Long -> raw.coerceIn(MIN_WEIGHT.toLong(), MAX_WEIGHT.toLong()).toInt()
            else -> fallback
        }
    }
}

data class ActivityGoalRule(val effectiveDay: Long, val preferences: ActivityGoalPreferences)

/** 权重按业务日分段；没有规则的历史日由调用方回退到旧去重词数。时间线只存本机。 */
data class ActivityGoalTimeline(val rules: List<ActivityGoalRule> = emptyList()) {
    fun preferencesFor(day: Long): ActivityGoalPreferences? =
        rules.lastOrNull { it.effectiveDay <= day }?.preferences?.normalized()

    fun with(preferences: ActivityGoalPreferences, effectiveDay: Long): ActivityGoalTimeline {
        val day = effectiveDay.coerceAtLeast(0L)
        val retained = rules.filter { it.effectiveDay < day }
        return ActivityGoalTimeline((retained + ActivityGoalRule(day, preferences.normalized())).sortedBy { it.effectiveDay })
    }

    fun unitsByDay(
        distinctWordsByDay: Map<Long, Int>,
        activitiesByDay: Map<Long, ActivityCounts>,
    ): Map<Long, Int> {
        val days = distinctWordsByDay.keys + activitiesByDay.keys
        return days.associateWith { day ->
            val preferences = preferencesFor(day)
            if (preferences == null || !preferences.enabled) distinctWordsByDay[day] ?: 0
            else preferences.units(activitiesByDay[day] ?: ActivityCounts())
        }
    }

    fun encode(): String = JSONArray(rules.sortedBy { it.effectiveDay }.map { rule ->
        JSONObject()
            .put("day", rule.effectiveDay)
            .put("preferences", rule.preferences.normalized().toJson())
    }).toString()

    companion object {
        const val PREFS_KEY = "activity_goal_timeline"

        fun decode(text: String?): ActivityGoalTimeline {
            if (text.isNullOrBlank()) return ActivityGoalTimeline()
            return try {
                val tokens = JSONTokener(text)
                val value = tokens.nextValue()
                if (value !is JSONArray || tokens.nextClean() != '\u0000') return ActivityGoalTimeline()
                val rules = (0 until value.length()).mapNotNull { index ->
                    val row = value.optJSONObject(index) ?: return@mapNotNull null
                    val rawDay = row.opt("day") as? Number ?: return@mapNotNull null
                    val day = rawDay.toLong()
                    if (day < 0L || rawDay.toDouble() != day.toDouble()) return@mapNotNull null
                    ActivityGoalRule(
                        day,
                        ActivityGoalPreferences.fromJson(row.optJSONObject("preferences")),
                    )
                }
                ActivityGoalTimeline(rules.sortedBy { it.effectiveDay }.distinctBy { it.effectiveDay })
            } catch (_: JSONException) {
                ActivityGoalTimeline()
            }
        }
    }
}
