package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class ReminderScheduleWriteGuardTest {
    @Test fun scheduleAtChecksCommitResultAndReturnsBeforeSettingWindow() {
        val body = scheduleAt(reminder)
        assertTrue(commitIsChecked(body))
        val unguarded = body.replaceFirst(Regex("""if \(!persisted\) \{[^}]*return\s*\}"""), "")
        assertFalse(commitIsChecked(unguarded))
        val legacy = reminder.replaceFirst("val persisted = prefs.edit()", "prefs.edit()")
        assertFalse(commitIsChecked(scheduleAt(legacy)))
    }

    @Test fun scheduleAtKeepsPersistenceBeforeSchedulingForBothNormalAndSnooze() {
        val body = scheduleAt(reminder)
        assertEquals(1, Regex("""\.commit\(\)""").findAll(body).count())
        assertTrue(body.contains("putLong(SCHEDULED_AT_KEY, triggerAt)"))
        assertTrue(body.contains("if (snooze == null) remove(PENDING_SNOOZE_KEY)"))
        assertTrue(body.contains("else putString(PENDING_SNOOZE_KEY, encodeSnooze(snooze))"))
        assertTrue(body.contains("runCatching { alarm.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, INEXACT_WINDOW_MILLIS, alarmIntent(context)) }"))
        val commitAt = body.indexOf(".commit()")
        val setWindowAt = body.indexOf("alarm.setWindow(")
        assertTrue(commitAt in 0 until setWindowAt)
        val inverted = reminder.replaceFirst("if (!persisted) {", "if (persisted) {")
        assertFalse(commitIsChecked(scheduleAt(inverted)))
    }

    private fun commitIsChecked(body: String): Boolean {
        val assigned = Regex("""val (\w+) = prefs\.edit\(\)[\s\S]*?\.commit\(\)""").find(body) ?: return false
        val resultName = assigned.groupValues[1]
        val guard = Regex("""if \(!$resultName\) \{[\s\S]*?return\s*\}""").find(body) ?: return false
        val setWindowAt = body.indexOf("alarm.setWindow(")
        return guard.range.first > assigned.range.last &&
            setWindowAt > guard.range.last &&
            body.contains("runCatching { alarm.setWindow(")
    }

    private fun scheduleAt(source: String): String =
        source.substringAfter("private fun scheduleAt(").substringBefore("private fun cancel(")

    private val reminder: String by lazy { source("src/main/java/com/ciyi/app/data/Reminder.kt") }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
