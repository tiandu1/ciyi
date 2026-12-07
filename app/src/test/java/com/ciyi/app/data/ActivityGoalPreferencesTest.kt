package com.ciyi.app.data

import com.ciyi.app.core.ActivityCounts
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityGoalPreferencesTest {
    @Test fun defaultsKeepLegacyGoalAndExcludeSpelling() {
        val value = ActivityGoalPreferences()
        assertFalse(value.enabled)
        assertFalse(value.includeSpelling)
        assertEquals(listOf(1, 1, 1, 1), listOf(value.newWordWeight, value.reviewWeight, value.practiceWeight, value.spellingWeight))
        assertEquals(0, value.units(ActivityCounts(2, 3, 4, 5)))
    }

    @Test fun activityUnitsUseIndependentPositiveWeights() {
        val value = ActivityGoalPreferences(
            enabled = true,
            newWordWeight = 2,
            reviewWeight = 3,
            practiceWeight = 4,
            includeSpelling = true,
            spellingWeight = 5,
        )
        assertEquals(2 * 2 + 3 * 3 + 4 * 4 + 5 * 5, value.units(ActivityCounts(2, 3, 4, 5)))
        assertFalse(value.copy(includeSpelling = false).let { it.units(ActivityCounts(0, 0, 0, 5)) } > 0)
    }

    @Test fun weightsAreClampedAndNeverBecomePenalties() {
        val value = ActivityGoalPreferences(
            newWordWeight = -10,
            reviewWeight = 0,
            practiceWeight = 999,
            spellingWeight = Int.MIN_VALUE,
        ).normalized()
        assertEquals(1, value.newWordWeight)
        assertEquals(1, value.reviewWeight)
        assertEquals(ActivityGoalPreferences.MAX_WEIGHT, value.practiceWeight)
        assertEquals(1, value.spellingWeight)
    }

    @Test fun jsonRoundTripAndInvalidFieldsKeepSafeFallbacks() {
        val value = ActivityGoalPreferences(true, 2, 3, 4, true, 5)
        assertEquals(value, ActivityGoalPreferences.fromJson(value.toJson()))
        val missing = ActivityGoalPreferences.fromJson(null, value)
        assertEquals(value, missing)
        val unknown = ActivityGoalPreferences.fromJson(JSONObject().put("neverExistedWeight", 999), value)
        assertEquals(value, unknown)
        val invalid = ActivityGoalPreferences.fromJson(JSONObject().put("reviewWeight", "20"), value)
        assertEquals(3, invalid.reviewWeight)
        assertEquals(ActivityGoalPreferences(), ActivityGoalPreferences.decode("{"))
        assertEquals(ActivityGoalPreferences(), ActivityGoalPreferences.decode("{} trailing"))
    }

    @Test fun timelineKeepsEarlierRulesWhenWeightsChangeAgain() {
        val first = ActivityGoalPreferences(true, newWordWeight = 2, reviewWeight = 1, practiceWeight = 1)
        val second = first.copy(newWordWeight = 5, includeSpelling = true, spellingWeight = 3)
        val timeline = ActivityGoalTimeline()
            .with(first, 100)
            .with(second, 110)
        val activities = mapOf(
            99L to ActivityCounts(newWords = 2),
            100L to ActivityCounts(newWords = 2),
            109L to ActivityCounts(newWords = 2),
            110L to ActivityCounts(newWords = 2, spellings = 2),
        )
        val distinct = activities.mapValues { it.value.newWords }
        val units = timeline.unitsByDay(distinct, activities)
        assertEquals(2, units.getValue(99))
        assertEquals(4, units.getValue(100))
        assertEquals(4, units.getValue(109))
        assertEquals(16, units.getValue(110))
        assertEquals(first, timeline.preferencesFor(109))
        assertEquals(second, timeline.preferencesFor(110))
        assertNull(timeline.preferencesFor(99))
    }

    @Test fun disablingActivityModeOnlyAffectsItsEffectiveDayForward() {
        val enabled = ActivityGoalPreferences(true, newWordWeight = 4)
        val timeline = ActivityGoalTimeline().with(enabled, 100).with(ActivityGoalPreferences(), 110)
        val activities = mapOf(100L to ActivityCounts(newWords = 2), 109L to ActivityCounts(newWords = 2), 110L to ActivityCounts(newWords = 2))
        val distinct = activities.mapValues { it.value.newWords }
        assertEquals(mapOf(100L to 8, 109L to 8, 110L to 2), timeline.unitsByDay(distinct, activities))
    }

    @Test fun sameDayChangeReplacesRuleWithoutDroppingOlderDays() {
        val first = ActivityGoalPreferences(true, newWordWeight = 2)
        val second = first.copy(newWordWeight = 7)
        val timeline = ActivityGoalTimeline().with(first, 90).with(first, 100).with(second, 100)
        assertEquals(listOf(90L, 100L), timeline.rules.map { it.effectiveDay })
        assertEquals(second, timeline.preferencesFor(100))
    }

    @Test fun spellingOnlyDayStaysAtZeroUntilExplicitlyIncluded() {
        val activities = mapOf(100L to ActivityCounts(spellings = 3))
        val distinct = mapOf(100L to 0)
        val excluded = ActivityGoalTimeline().with(ActivityGoalPreferences(true), 100)
        val included = excluded.with(ActivityGoalPreferences(true, includeSpelling = true, spellingWeight = 2), 100)
        assertEquals(0, excluded.unitsByDay(distinct, activities).getValue(100))
        assertEquals(6, included.unitsByDay(distinct, activities).getValue(100))
    }

    @Test fun timelineRoundTripAndMalformedInputFailSafe() {
        val timeline = ActivityGoalTimeline()
            .with(ActivityGoalPreferences(true, 2, 3, 4, true, 5), 100)
            .with(ActivityGoalPreferences(), 110)
        assertEquals(timeline, ActivityGoalTimeline.decode(timeline.encode()))
        assertEquals(ActivityGoalTimeline(), ActivityGoalTimeline.decode("not-json"))
        assertEquals(ActivityGoalTimeline(), ActivityGoalTimeline.decode("[] trailing"))
        val unknown = ActivityGoalTimeline.decode("""[{"day":100,"preferences":{"enabled":true,"neverExistedWeight":99}}]""")
        assertTrue(unknown.preferencesFor(100)!!.enabled)
        assertEquals(1, unknown.preferencesFor(100)!!.newWordWeight)
    }
}
