package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatisticsPreferencesTest {
    private val standardOrder = listOf(
        StatisticsModule.TODAY,
        StatisticsModule.STREAK,
        StatisticsModule.CALENDAR,
        StatisticsModule.COVERAGE,
        StatisticsModule.QUALITY,
        StatisticsModule.MILESTONES
    )
    private val booleanKeys = listOf(
        "todayNew", "todayReview", "todaySpelling", "todayTime", "todayCompensation",
        "todayForecast", "streakBest", "streakQuota", "weekStartsMonday",
        "coverageAllBanks", "qualitySpelling", "qualityExpanded"
    )
    private val customized = StatisticsPreferences(
        order = standardOrder.reversed(),
        hidden = linkedSetOf(StatisticsModule.QUALITY, StatisticsModule.TODAY),
        todayNew = false,
        todayReview = false,
        todaySpelling = false,
        todayTime = false,
        todayCompensation = false,
        todayForecast = false,
        streakBest = false,
        streakQuota = false,
        calendarWeeks = 26,
        calendarMetric = CalendarMetric.TIME,
        weekStartsMonday = false,
        coverageAllBanks = true,
        coveragePreset = CoveragePreset.LONG_TERM,
        qualityDays = 90,
        qualitySpelling = false,
        qualityExpanded = true
    )

    @Test fun defaultsMatchThePublicContract() {
        val defaults = StatisticsPreferences()
        assertEquals(standardOrder, defaults.order)
        assertEquals(setOf(StatisticsModule.MILESTONES), defaults.hidden)
        assertEquals(standardOrder.dropLast(1), defaults.order.filterNot { it in defaults.hidden })
        val json = defaults.toJson()
        booleanKeys.forEach { key ->
            assertEquals(key, key !in setOf("coverageAllBanks", "qualityExpanded"), json.get(key))
        }
        assertEquals(12, defaults.calendarWeeks)
        assertEquals(CalendarMetric.WORDS, defaults.calendarMetric)
        assertEquals(CoveragePreset.STANDARD, defaults.coveragePreset)
        assertEquals(30, defaults.qualityDays)
        assertEquals(listOf(21, 30, 60), CoveragePreset.values().map { it.days })
        assertEquals(defaults, StatisticsPreferences.decode(defaults.encode()))
    }

    @Test fun oldFiveModuleSettingsKeepMilestonesHiddenWithoutChangingExistingLayout() {
        val oldOrder = standardOrder.dropLast(1).reversed()
        for (hidden in listOf(emptySet(), oldOrder.toSet(), setOf(StatisticsModule.STREAK))) {
            val old = JSONObject().put("order", JSONArray(oldOrder.map { it.name }))
                .put("hidden", JSONArray(hidden.map { it.name }))
            val restored = StatisticsPreferences.fromJson(old, customized)
            assertEquals(oldOrder + StatisticsModule.MILESTONES, restored.order)
            assertEquals(hidden + StatisticsModule.MILESTONES, restored.hidden)
            assertEquals(oldOrder.filterNot { it in hidden }, restored.order.filterNot { it in restored.hidden })
        }
    }

    @Test fun partialHiddenListsPreserveMilestoneChoiceUntilOrderExplicitlyIncludesIt() {
        val partial = JSONObject().put("hidden", JSONArray())
        assertEquals(setOf(StatisticsModule.MILESTONES), StatisticsPreferences.fromJson(partial).hidden)
        assertEquals(emptySet<StatisticsModule>(), StatisticsPreferences.fromJson(partial, customized).hidden)
        partial.put("order", JSONArray(standardOrder.map { it.name }))
        assertEquals(emptySet<StatisticsModule>(), StatisticsPreferences.fromJson(partial).hidden)
    }

    @Test fun milestoneVisibilityAndPositionRoundTripWithoutChangingOtherOptions() {
        val enabled = StatisticsPreferences(order = listOf(StatisticsModule.MILESTONES) + standardOrder.dropLast(1), hidden = emptySet())
        assertEquals(enabled, StatisticsPreferences.decode(enabled.encode()))
        val disabled = enabled.copy(hidden = setOf(StatisticsModule.MILESTONES))
        assertEquals(disabled, StatisticsPreferences.decode(disabled.encode()))
        assertEquals(StatisticsModule.MILESTONES, disabled.order.first())
        assertEquals(StatisticsPreferences().hidden, disabled.hidden)
    }

    @Test fun allFieldsChangedRoundTripWithStableNamesAndEveryKey() {
        val expected = JSONObject("""
            {
                "order": ["MILESTONES", "QUALITY", "COVERAGE", "CALENDAR", "STREAK", "TODAY"],
                "hidden": ["TODAY", "QUALITY"],
                "todayNew": false,
                "todayReview": false,
                "todaySpelling": false,
                "todayTime": false,
                "todayCompensation": false,
                "todayForecast": false,
                "streakBest": false,
                "streakQuota": false,
                "calendarWeeks": 26,
                "calendarMetric": "TIME",
                "weekStartsMonday": false,
                "coverageAllBanks": true,
                "coveragePreset": "LONG_TERM",
                "qualityDays": 90,
                "qualitySpelling": false,
                "qualityExpanded": true
            }
        """.trimIndent())
        val actual = customized.toJson()
        assertEquals(expected.keys().asSequence().toSet(), actual.keys().asSequence().toSet())
        expected.keys().forEach { key ->
            if (expected.get(key) is JSONArray) {
                assertEquals(key, expected.getJSONArray(key).toString(), actual.getJSONArray(key).toString())
            } else {
                assertEquals(key, expected.get(key), actual.get(key))
            }
        }
        assertEquals(customized, StatisticsPreferences.fromJson(actual))
        assertEquals(customized, StatisticsPreferences.decode(customized.encode()))
        assertEquals(customized.encode(), StatisticsPreferences.decode(customized.encode()).encode())
    }

    @Test fun missingAndPartialBackupsPreserveFallbackFields() {
        assertEquals(customized, StatisticsPreferences.fromJson(null, customized))
        assertEquals(customized, StatisticsPreferences.fromJson(JSONObject(), customized))
        val partial = JSONObject()
            .put("todayNew", true)
            .put("calendarWeeks", 8)
            .put("calendarMetric", "ATTEMPTS")
            .put("qualityExpanded", false)
            .put("futureSetting", JSONObject().put("enabled", true))
        assertEquals(
            customized.copy(todayNew = true, calendarWeeks = 8,
                calendarMetric = CalendarMetric.ATTEMPTS, qualityExpanded = false),
            StatisticsPreferences.fromJson(partial, customized)
        )
        assertEquals(
            StatisticsPreferences(todayNew = false),
            StatisticsPreferences.decode("""{"todayNew":false}""")
        )
    }

    @Test fun nullMalformedAndNonObjectTextReturnWholeDefaults() {
        val defaults = StatisticsPreferences()
        assertEquals(defaults, StatisticsPreferences.fromJson(null))
        listOf(
            null, "", "   ", "not json", "null", "[]", "true", "42", "\"text\"", "{",
            """{"todayNew":false,"calendarWeeks":}""",
            """{"todayNew":false""",
            """{"todayNew":false} trailing""",
            """{"todayNew":false} {}"""
        ).forEach { text ->
            assertEquals(text, defaults, StatisticsPreferences.decode(text))
        }
        assertEquals(customized, StatisticsPreferences.decode(" \n${customized.encode()}\t "))
    }

    @Test fun booleansRequireActualBooleanValuesForEveryField() {
        val invalid = listOf("true", "false", "TRUE", "yes", "", 0, 1, JSONObject.NULL, JSONArray(), JSONObject())
        listOf(StatisticsPreferences(), customized).forEach { fallback ->
            booleanKeys.forEach { key ->
                invalid.forEach { value ->
                    assertEquals("$key: $value", fallback,
                        StatisticsPreferences.fromJson(JSONObject().put(key, value), fallback))
                }
                val opposite = !(fallback.toJson().get(key) as Boolean)
                val parsed = StatisticsPreferences.fromJson(JSONObject().put(key, opposite), fallback)
                assertEquals(key, opposite, parsed.toJson().get(key))
            }
        }
    }

    @Test fun unknownEnumsAndWrongTypesPreserveOnlyTheirOwnFallback() {
        val invalid = listOf("FUTURE", "", "words", "standard", 0, 2, true, JSONObject.NULL, JSONArray(), JSONObject())
        listOf("calendarMetric", "coveragePreset").forEach { key ->
            invalid.forEach { value ->
                val json = JSONObject().put(key, value).put("todayTime", true)
                assertEquals("$key: $value", customized.copy(todayTime = true),
                    StatisticsPreferences.fromJson(json, customized))
            }
        }
        CalendarMetric.values().forEach { metric ->
            val value = customized.copy(calendarMetric = metric)
            assertEquals(metric.name, value.toJson().get("calendarMetric"))
            assertEquals(value, StatisticsPreferences.decode(value.encode()))
        }
        CoveragePreset.values().forEach { preset ->
            val value = customized.copy(coveragePreset = preset)
            assertEquals(preset.name, value.toJson().get("coveragePreset"))
            assertEquals(value, StatisticsPreferences.decode(value.encode()))
        }
    }

    @Test fun listFieldsRequireArraysRatherThanCoercingOtherTypes() {
        val invalid = listOf("[\"TODAY\"]", "TODAY", 0, true, JSONObject.NULL, JSONObject())
        listOf("order", "hidden").forEach { key ->
            invalid.forEach { value ->
                assertEquals("$key: $value", customized,
                    StatisticsPreferences.fromJson(JSONObject().put(key, value), customized))
            }
        }
    }

    @Test fun duplicatePartialOrderAndBadArrayElementsAreNormalized() {
        val value = JSONObject("""
            {
                "order": ["QUALITY", "FUTURE", null, 0, true, {}, [], "QUALITY", "CALENDAR", "today"],
                "hidden": ["STREAK", "FUTURE", null, 4, false, {}, [], "STREAK", "TODAY"]
            }
        """.trimIndent())
        val expected = customized.copy(
            order = listOf(StatisticsModule.QUALITY, StatisticsModule.CALENDAR, StatisticsModule.TODAY,
                StatisticsModule.STREAK, StatisticsModule.COVERAGE, StatisticsModule.MILESTONES),
            hidden = setOf(StatisticsModule.STREAK, StatisticsModule.TODAY, StatisticsModule.MILESTONES)
        )
        assertEquals(expected, StatisticsPreferences.fromJson(value, customized))
        assertEquals(expected.order,
            customized.copy(order = listOf(StatisticsModule.QUALITY, StatisticsModule.CALENDAR,
                StatisticsModule.QUALITY)).normalized().order)
    }

    @Test fun emptyOrEntirelyUnknownArraysReplaceRatherThanPreserveFallback() {
        listOf(JSONArray(), JSONArray("""["FUTURE", null, 0, true, {}, []]""")).forEach { array ->
            val value = JSONObject().put("order", array).put("hidden", array)
            assertEquals(customized.copy(order = standardOrder, hidden = setOf(StatisticsModule.MILESTONES)),
                StatisticsPreferences.fromJson(value, customized))
        }
    }

    @Test fun allModulesMayBeHiddenAndHiddenSerializationIsDeterministic() {
        val allHidden = customized.copy(hidden = standardOrder.reversed().toSet())
        val sameHidden = allHidden.copy(hidden = standardOrder.toSet())
        assertEquals(standardOrder.toSet(), allHidden.normalized().hidden)
        assertEquals(JSONArray(standardOrder.map { it.name }).toString(),
            allHidden.toJson().getJSONArray("hidden").toString())
        assertEquals(sameHidden.encode(), allHidden.encode())
        assertEquals(allHidden, StatisticsPreferences.decode(allHidden.encode()))
        assertEquals(allHidden, StatisticsPreferences.fromJson(allHidden.toJson()))
    }

    @Test fun allAllowedRangesSurviveBothJsonAndCopyNormalization() {
        listOf(8, 12, 26).forEach { weeks ->
            listOf(7, 30, 90).forEach { days ->
                val expected = customized.copy(calendarWeeks = weeks, qualityDays = days)
                assertEquals(expected, expected.normalized())
                assertEquals(expected, StatisticsPreferences.decode(expected.encode()))
                val longs = JSONObject().put("calendarWeeks", weeks.toLong()).put("qualityDays", days.toLong())
                assertEquals(expected, StatisticsPreferences.fromJson(longs, customized))
            }
        }
    }

    @Test fun unsupportedRangesFallBackPerFieldButInvalidCopiesNormalizeToDefaults() {
        listOf(Int.MIN_VALUE, -1, 0, 7, 9, 11, 13, 25, 27, Int.MAX_VALUE).forEach { weeks ->
            val json = JSONObject().put("calendarWeeks", weeks).put("todayNew", true)
            assertEquals(customized.copy(todayNew = true), StatisticsPreferences.fromJson(json, customized))
            assertEquals(12, StatisticsPreferences.fromJson(json).calendarWeeks)
            assertEquals(customized.copy(calendarWeeks = 12), customized.copy(calendarWeeks = weeks).normalized())
        }
        listOf(Int.MIN_VALUE, -1, 0, 6, 8, 29, 31, 89, 91, Int.MAX_VALUE).forEach { days ->
            val json = JSONObject().put("qualityDays", days).put("todayReview", true)
            assertEquals(customized.copy(todayReview = true), StatisticsPreferences.fromJson(json, customized))
            assertEquals(30, StatisticsPreferences.fromJson(json).qualityDays)
            assertEquals(customized.copy(qualityDays = 30), customized.copy(qualityDays = days).normalized())
        }
    }

    @Test fun numericFieldsRejectStringsFractionsNullAndOverflowWithoutCoercion() {
        val invalid = listOf("8", "7", "26", "90", true, false, 8.5, 7.5, 26.0, 90.0,
            4294967304L, 4294967303L, Long.MAX_VALUE, JSONObject.NULL, JSONArray(), JSONObject())
        listOf("calendarWeeks", "qualityDays").forEach { key ->
            invalid.forEach { value ->
                assertEquals("$key: $value", customized,
                    StatisticsPreferences.fromJson(JSONObject().put(key, value), customized))
            }
        }
    }

    @Test fun normalizationIsIdempotentAndAppliedAtBothJsonBoundaries() {
        val raw = customized.copy(
            order = listOf(StatisticsModule.COVERAGE, StatisticsModule.COVERAGE),
            calendarWeeks = -8,
            qualityDays = 365
        )
        val expected = customized.copy(
            order = listOf(StatisticsModule.COVERAGE, StatisticsModule.TODAY, StatisticsModule.STREAK,
                StatisticsModule.CALENDAR, StatisticsModule.QUALITY, StatisticsModule.MILESTONES),
            hidden = customized.hidden + StatisticsModule.MILESTONES,
            calendarWeeks = 12,
            qualityDays = 30
        )
        val normalized = raw.normalized()
        assertEquals(expected, normalized)
        assertEquals(normalized, normalized.normalized())
        assertEquals(expected, StatisticsPreferences.fromJson(null, raw))
        assertEquals(expected, StatisticsPreferences.fromJson(JSONObject(), raw))
        assertEquals(expected, StatisticsPreferences.fromJson(
            JSONObject().put("calendarWeeks", 0).put("qualityDays", 0), raw))
        assertEquals(expected, StatisticsPreferences.fromJson(raw.toJson()))
        assertEquals(expected, StatisticsPreferences.decode(raw.encode()))
        assertEquals(listOf(StatisticsModule.COVERAGE, StatisticsModule.COVERAGE), raw.order)
        assertEquals(-8, raw.calendarWeeks)
        assertEquals(365, raw.qualityDays)
        assertEquals(standardOrder, customized.copy(order = emptyList()).normalized().order)
    }
}
