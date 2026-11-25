package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

enum class StatisticsModule { TODAY, STREAK, CALENDAR, COVERAGE, QUALITY, MILESTONES }

enum class CalendarMetric { WORDS, ATTEMPTS, TIME }

enum class CoveragePreset(val days: Int) { STANDARD(21), SOLID(30), LONG_TERM(60) }

data class StatisticsPreferences(
    val order: List<StatisticsModule> = StatisticsModule.values().toList(),
    val hidden: Set<StatisticsModule> = setOf(StatisticsModule.MILESTONES),
    val todayNew: Boolean = true,
    val todayReview: Boolean = true,
    val todaySpelling: Boolean = true,
    val todayTime: Boolean = true,
    val todayCompensation: Boolean = true,
    val todayForecast: Boolean = true,
    val streakBest: Boolean = true,
    val streakQuota: Boolean = true,
    val calendarWeeks: Int = 12,
    val calendarMetric: CalendarMetric = CalendarMetric.WORDS,
    val weekStartsMonday: Boolean = true,
    val coverageAllBanks: Boolean = false,
    val coveragePreset: CoveragePreset = CoveragePreset.STANDARD,
    val qualityDays: Int = 30,
    val qualitySpelling: Boolean = true,
    val qualityExpanded: Boolean = false
) {
    fun toJson(): JSONObject {
        val value = normalized()
        return JSONObject()
            .put("order", JSONArray(value.order.map { it.name }))
            .put("hidden", JSONArray(StatisticsModule.values().filter { it in value.hidden }.map { it.name }))
            .put("todayNew", value.todayNew)
            .put("todayReview", value.todayReview)
            .put("todaySpelling", value.todaySpelling)
            .put("todayTime", value.todayTime)
            .put("todayCompensation", value.todayCompensation)
            .put("todayForecast", value.todayForecast)
            .put("streakBest", value.streakBest)
            .put("streakQuota", value.streakQuota)
            .put("calendarWeeks", value.calendarWeeks)
            .put("calendarMetric", value.calendarMetric.name)
            .put("weekStartsMonday", value.weekStartsMonday)
            .put("coverageAllBanks", value.coverageAllBanks)
            .put("coveragePreset", value.coveragePreset.name)
            .put("qualityDays", value.qualityDays)
            .put("qualitySpelling", value.qualitySpelling)
            .put("qualityExpanded", value.qualityExpanded)
    }

    fun encode(): String = toJson().toString()

    fun normalized(): StatisticsPreferences = copy(
        order = (order + StatisticsModule.values().toList()).distinct(),
        hidden = if (StatisticsModule.MILESTONES in order) hidden else hidden + StatisticsModule.MILESTONES,
        calendarWeeks = calendarWeeks.takeIf { it in CALENDAR_WEEKS } ?: 12,
        qualityDays = qualityDays.takeIf { it in QUALITY_DAYS } ?: 30
    )

    companion object {
        private val CALENDAR_WEEKS = setOf(8, 12, 26)
        private val QUALITY_DAYS = setOf(7, 30, 90)

        fun fromJson(
            value: JSONObject?,
            fallback: StatisticsPreferences = StatisticsPreferences()
        ): StatisticsPreferences {
            val base = fallback.normalized()
            if (value == null) return base
            val hidden = value.modules("hidden", base.hidden.toList()).toSet()
            val milestone = StatisticsModule.MILESTONES
            return base.copy(
                order = value.modules("order", base.order),
                // Without module order, a partial legacy hidden list cannot opt into the new module.
                hidden = if (value.opt("order") is JSONArray) hidden
                    else (hidden - milestone) + base.hidden.filter { it == milestone },
                todayNew = value.boolean("todayNew", base.todayNew),
                todayReview = value.boolean("todayReview", base.todayReview),
                todaySpelling = value.boolean("todaySpelling", base.todaySpelling),
                todayTime = value.boolean("todayTime", base.todayTime),
                todayCompensation = value.boolean("todayCompensation", base.todayCompensation),
                todayForecast = value.boolean("todayForecast", base.todayForecast),
                streakBest = value.boolean("streakBest", base.streakBest),
                streakQuota = value.boolean("streakQuota", base.streakQuota),
                calendarWeeks = value.allowedInt("calendarWeeks", CALENDAR_WEEKS, base.calendarWeeks),
                calendarMetric = value.enumValue("calendarMetric", base.calendarMetric),
                weekStartsMonday = value.boolean("weekStartsMonday", base.weekStartsMonday),
                coverageAllBanks = value.boolean("coverageAllBanks", base.coverageAllBanks),
                coveragePreset = value.enumValue("coveragePreset", base.coveragePreset),
                qualityDays = value.allowedInt("qualityDays", QUALITY_DAYS, base.qualityDays),
                qualitySpelling = value.boolean("qualitySpelling", base.qualitySpelling),
                qualityExpanded = value.boolean("qualityExpanded", base.qualityExpanded)
            ).normalized()
        }

        fun decode(text: String?): StatisticsPreferences {
            if (text == null) return StatisticsPreferences()
            return try {
                val tokens = JSONTokener(text)
                val value = tokens.nextValue()
                if (value !is JSONObject || tokens.nextClean() != '\u0000') {
                    StatisticsPreferences()
                } else {
                    fromJson(value)
                }
            } catch (_: JSONException) {
                StatisticsPreferences()
            }
        }

        private fun JSONObject.boolean(key: String, fallback: Boolean): Boolean =
            opt(key) as? Boolean ?: fallback

        private fun JSONObject.allowedInt(key: String, allowed: Set<Int>, fallback: Int): Int =
            when (val value = opt(key)) {
                is Int -> value.takeIf { it in allowed } ?: fallback
                is Long -> allowed.firstOrNull { it.toLong() == value } ?: fallback
                else -> fallback
            }

        private inline fun <reified E : Enum<E>> JSONObject.enumValue(key: String, fallback: E): E {
            val name = opt(key) as? String ?: return fallback
            return enumValues<E>().firstOrNull { it.name == name } ?: fallback
        }

        private fun JSONObject.modules(key: String, fallback: List<StatisticsModule>): List<StatisticsModule> {
            val array = opt(key) as? JSONArray ?: return fallback
            return (0 until array.length()).mapNotNull { index ->
                val name = array.opt(index) as? String
                StatisticsModule.values().firstOrNull { it.name == name }
            }
        }
    }
}
