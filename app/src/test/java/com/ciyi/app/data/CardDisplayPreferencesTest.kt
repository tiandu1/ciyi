package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardDisplayPreferencesTest {
    @Test fun defaultsKeepExistingLayoutManualSpeechAndThreeSnapshots() {
        val display = CardDisplayPreferences()
        assertEquals(CardField.values().toList(), display.order)
        assertEquals(CardDensity.COMFORTABLE, display.density)
        assertFalse(display.autoSpeak)
        assertEquals(AutoBackupPreferences(true, 3), AutoBackupPreferences())
    }

    @Test fun orderNormalizationDeduplicatesAndAppendsMissingFields() {
        val value = CardDisplayPreferences(
            order = listOf(CardField.EXAMPLE, CardField.EXAMPLE, CardField.PHONETIC)
        ).normalized()
        assertEquals(
            listOf(CardField.EXAMPLE, CardField.PHONETIC, CardField.PART_OF_SPEECH,
                CardField.MEANING, CardField.MNEMONIC, CardField.PERSONAL_NOTE),
            value.order
        )
        assertEquals(CardField.values().toSet(), value.order.toSet())
    }

    @Test fun importedOrderDropsUnknownIdsAndKeepsEveryKnownFieldOnce() {
        val json = JSONObject().put("order", JSONArray()
            .put("EXAMPLE").put("__CIYI_CARD_FIELD_NEVER_EXISTS__")
            .put("EXAMPLE").put("PERSONAL_NOTE"))
        val value = CardDisplayPreferences.fromJson(json)
        assertEquals(
            listOf(CardField.EXAMPLE, CardField.PERSONAL_NOTE, CardField.PART_OF_SPEECH,
                CardField.PHONETIC, CardField.MEANING, CardField.MNEMONIC),
            value.order
        )
        assertFalse(value.order.any { it.name == "__CIYI_CARD_FIELD_NEVER_EXISTS__" })
    }

    @Test fun partialAndInvalidDisplayValuesFallBackWithoutLosingOtherChoices() {
        val fallback = CardDisplayPreferences(
            order = listOf(CardField.MNEMONIC, CardField.MEANING, CardField.PHONETIC,
                CardField.PART_OF_SPEECH, CardField.EXAMPLE, CardField.PERSONAL_NOTE),
            density = CardDensity.ROOMY,
            autoSpeak = true
        )
        val partial = CardDisplayPreferences.fromJson(JSONObject().put("density", "COMPACT"), fallback)
        assertEquals(CardDensity.COMPACT, partial.density)
        assertTrue(partial.autoSpeak)
        assertEquals(fallback.normalized().order, partial.order)
        val invalid = CardDisplayPreferences.fromJson(JSONObject()
            .put("density", "__CIYI_CARD_DENSITY_NEVER_EXISTS__")
            .put("autoSpeak", "true"), fallback)
        assertEquals(fallback, invalid)
    }

    @Test fun malformedStoredDisplayJsonReturnsSafeDefaults() {
        listOf("{", "[]", "{} trailing", "null").forEach { text ->
            assertEquals(CardDisplayPreferences(), CardDisplayPreferences.decode(text))
        }
        assertEquals(CardDisplayPreferences(), CardDisplayPreferences.decode(null))
    }

    @Test fun movingFieldsIsBoundedIdempotentAndRoundTrips() {
        val original = CardDisplayPreferences(autoSpeak = true, density = CardDensity.COMPACT)
        val moved = original.move(CardField.PHONETIC, 2)
        assertEquals(CardField.PART_OF_SPEECH, moved.order[0])
        assertEquals(CardField.MEANING, moved.order[1])
        assertEquals(CardField.EXAMPLE, moved.order[2])
        assertEquals(CardField.PHONETIC, moved.order[3])
        assertEquals(moved, CardDisplayPreferences.fromJson(moved.toJson()))
        assertEquals(original, original.move(CardField.PART_OF_SPEECH, -99))
        assertEquals(original, original.move(CardField.PERSONAL_NOTE, 99))
    }

    @Test fun backupPolicyClampsRetentionAndRoundTrips() {
        assertEquals(20, AutoBackupPreferences(keepCount = Int.MAX_VALUE).normalized().keepCount)
        assertEquals(20, AutoBackupPreferences.fromJson(JSONObject().put("keepCount", Long.MAX_VALUE)).keepCount)
        assertEquals(1, AutoBackupPreferences(keepCount = -5).normalized().keepCount)
        val value = AutoBackupPreferences(enabled = false, keepCount = 8)
        assertEquals(value, AutoBackupPreferences.fromJson(value.toJson()))
        assertEquals(value, AutoBackupPreferences.decode(value.encode()))
    }

    @Test fun partialBackupPolicyAndMalformedJsonKeepSafeFallbacks() {
        val fallback = AutoBackupPreferences(enabled = false, keepCount = 8)
        assertEquals(fallback, AutoBackupPreferences.fromJson(JSONObject(), fallback))
        assertEquals(
            fallback.copy(keepCount = 5),
            AutoBackupPreferences.fromJson(JSONObject().put("keepCount", 5), fallback)
        )
        listOf("{", "[]", "{} trailing", "null").forEach { text ->
            assertEquals(AutoBackupPreferences(), AutoBackupPreferences.decode(text))
        }
    }
}
