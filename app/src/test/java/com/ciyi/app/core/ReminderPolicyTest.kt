package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 提醒的判定全部是纯算术：两级开关、下一次触发的绝对毫秒、表现方式到渠道参数的映射。
 * 这里刻意不碰 Android 的 Calendar 与时区读取，偏移一律作为参数传入。
 */
class ReminderPolicyTest {

    private val east8 = 8L * 60 * 60 * 1000

    /** 2026-11-16 本地零点（东八区）对应的 epoch 毫秒。 */
    private val dayStart = 1_794_758_400_000L

    private fun local(hour: Int, minute: Int = 0) = dayStart + hour * 3_600_000L + minute * 60_000L

    private fun state(master: Boolean, channel: Boolean) =
        ReminderState(masterEnabled = master, channelEnabled = channel)

    @Test
    fun defaultsAreCompletelySilent() {
        val state = ReminderState()
        assertFalse(state.masterEnabled)
        assertFalse(state.channelEnabled)
        assertFalse(ReminderPolicy.shouldNotify(state))
        assertFalse(ReminderPolicy.shouldSchedule(state))
        assertFalse(state.notify)
    }

    @Test
    fun bothSwitchesMustBeOnToNotify() {
        assertFalse(ReminderPolicy.shouldNotify(state(false, false)))
        assertFalse(ReminderPolicy.shouldNotify(state(false, true)))
        assertFalse(ReminderPolicy.shouldNotify(state(true, false)))
        assertTrue(ReminderPolicy.shouldNotify(state(true, true)))
    }

    /** 关掉总开关就必须连闹钟一起撤掉；留着闹钟只会白唤醒一次进程。 */
    @Test
    fun schedulingUsesTheSameGateAsNotification() {
        for (master in listOf(false, true)) {
            for (channel in listOf(false, true)) {
                val s = state(master, channel)
                assertEquals(ReminderPolicy.shouldNotify(s), ReminderPolicy.shouldSchedule(s))
            }
        }
    }

    /** 唯一能让提醒出声的只有那两个开关：时刻与三种表现方式怎么组合都不改变结果。 */
    @Test
    fun nothingButTheTwoSwitchesGatesNotification() {
        for (minutes in ReminderPolicy.TIME_PRESETS + listOf(0, 1439)) {
            val (hour, minute) = ReminderPolicy.splitMinutes(minutes)
            for (sound in listOf(false, true)) {
                for (vibrate in listOf(false, true)) {
                    for (pop in listOf(false, true)) {
                        val off = ReminderState(
                            masterEnabled = false, channelEnabled = true,
                            hour = hour, minute = minute, sound = sound, vibrate = vibrate, pop = pop,
                        )
                        assertFalse(ReminderPolicy.shouldNotify(off))
                        val on = ReminderState(
                            masterEnabled = true, channelEnabled = true,
                            hour = hour, minute = minute, sound = sound, vibrate = vibrate, pop = pop,
                        )
                        assertTrue(ReminderPolicy.shouldNotify(on))
                    }
                }
            }
        }
    }

    @Test
    fun nextTriggerTakesTodayWhenTimeHasNotCome() {
        assertEquals(local(20), ReminderPolicy.nextTriggerAt(local(10), 20, 0, east8))
        assertEquals(local(20, 30), ReminderPolicy.nextTriggerAt(local(10), 20, 30, east8))
    }

    /** 正好走到设定时刻也算已过：不该在设定那一毫秒立刻推一条。 */
    @Test
    fun exactDueMomentRollsToNextDay() {
        assertEquals(local(20) + 86_400_000L, ReminderPolicy.nextTriggerAt(local(20), 20, 0, east8))
    }

    @Test
    fun nextTriggerRollsToNextDayAfterTheTime() {
        assertEquals(local(20) + 86_400_000L, ReminderPolicy.nextTriggerAt(local(22, 30), 20, 0, east8))
        assertEquals(local(0) + 86_400_000L, ReminderPolicy.nextTriggerAt(local(23, 59), 0, 0, east8))
    }

    /** 越界值先夹回再算，不能因为一个 25 点就排到两天以后。 */
    @Test
    fun nextTriggerClampsOutOfRangeTime() {
        assertEquals(local(23, 59), ReminderPolicy.nextTriggerAt(local(1), 99, 99, east8))
        // 夹回 00:00 后，凌晨半点的当下已过点，顺延次日零点。
        assertEquals(local(0) + 86_400_000L, ReminderPolicy.nextTriggerAt(local(0, 30), -5, -5, east8))
    }

    /** 时区偏移由调用方给出：同一句「本地 20:00」在 UTC 与东八区落在不同毫秒。 */
    @Test
    fun nextTriggerHonoursZoneOffset() {
        val utcDayStart = dayStart + east8
        assertEquals(utcDayStart + 20 * 3_600_000L, ReminderPolicy.nextTriggerAt(utcDayStart + 10 * 3_600_000L, 20, 0, 0))
        assertEquals(dayStart + 20 * 3_600_000L, ReminderPolicy.nextTriggerAt(dayStart + 10 * 3_600_000L, 20, 0, east8))
    }

    /** 2024-02-29 的次日是 03-01，日历算术不能在这里出错。 */
    @Test
    fun nextTriggerCrossesMonthEndInLeapYear() {
        val feb29 = 1_709_164_800_000L
        val day = 86_400_000L
        // 2 月 29 日凌晨之后调 0 点：当天已过点，次日是真实存在的 3 月 1 日。
        assertEquals(feb29 + day, ReminderPolicy.nextTriggerAt(feb29 + 30 * 60_000L, 0, 0, 0))
        // 2 月 28 日 23 点调 0 点：顺延一天正好落在 2 月 29 日零点。
        assertEquals(feb29, ReminderPolicy.nextTriggerAt(feb29 - day + 23 * 3_600_000L, 0, 0, 0))
    }

    @Test
    fun labelIsZeroPaddedAndClamped() {
        assertEquals("08:00", ReminderPolicy.label(8, 0))
        assertEquals("20:05", ReminderPolicy.label(20, 5))
        assertEquals("23:59", ReminderPolicy.label(99, 99))
        assertEquals("00:00", ReminderPolicy.label(-1, -1))
    }

    /** 抽屉的四档预设与 README 写的时刻必须逐字一致，默认档也要在其中。 */
    @Test
    fun upgradeInheritsMasterOnlyUntilItIsWritten() {
        // 老设备只有渠道开关：首读让总开关跟随它，升级不该把已开的提醒静默停掉。
        assertTrue(ReminderPolicy.migrateMaster(hasMasterKey = false, master = false, channelEnabled = true))
        assertFalse(ReminderPolicy.migrateMaster(hasMasterKey = false, master = false, channelEnabled = false))
        // 总开关一旦被写过就以它为准，之后不再回头看渠道。
        assertFalse(ReminderPolicy.migrateMaster(hasMasterKey = true, master = false, channelEnabled = true))
        assertTrue(ReminderPolicy.migrateMaster(hasMasterKey = true, master = true, channelEnabled = false))
    }

    @Test
    fun presetsMatchTheDrawerLabels() {
        assertEquals(listOf("08:00", "12:30", "20:00", "22:00"), ReminderPolicy.TIME_PRESETS.map {
            val (h, m) = ReminderPolicy.splitMinutes(it)
            ReminderPolicy.label(h, m)
        })
        assertTrue(ReminderPolicy.TIME_PRESETS.contains(ReminderPolicy.minutesOf(
            ReminderPolicy.DEFAULT_HOUR, ReminderPolicy.DEFAULT_MINUTE)))
    }

    @Test
    fun minutesAndSplitRoundTrip() {
        for (minutes in 0..1439) {
            val (h, m) = ReminderPolicy.splitMinutes(minutes)
            assertEquals(minutes, ReminderPolicy.minutesOf(h, m))
        }
        assertEquals(1439, ReminderPolicy.minutesOf(99, 99))
        assertEquals(0 to 0, ReminderPolicy.splitMinutes(-10))
        assertEquals(23 to 59, ReminderPolicy.splitMinutes(9999))
    }

    @Test
    fun channelSpecMapsPopThenSoundThenSilent() {
        assertEquals(ReminderPolicy.IMPORTANCE_HIGH, ReminderPolicy.channelSpec(true, false, true).importance)
        assertEquals(ReminderPolicy.IMPORTANCE_DEFAULT, ReminderPolicy.channelSpec(true, false, false).importance)
        assertEquals(ReminderPolicy.IMPORTANCE_LOW, ReminderPolicy.channelSpec(false, false, false).importance)
        // 横幅 + 静音：仍走 HIGH，但声音关掉，弹出是无声的。
        val silentPop = ReminderPolicy.channelSpec(false, true, true)
        assertEquals(ReminderPolicy.IMPORTANCE_HIGH, silentPop.importance)
        assertFalse(silentPop.sound)
        assertTrue(silentPop.vibrate)
    }

    /** 只有横幅弹出才算打扰到屏幕上，静音与震动的组合不该把角标也点起来。 */
    @Test
    fun badgeFollowsPopOnly() {
        assertFalse(ReminderPolicy.channelSpec(true, true, false).badge)
        assertTrue(ReminderPolicy.channelSpec(false, false, true).badge)
    }

    /** 恢复备份带不回开关：换机后依旧默认零打扰，必须用户自己开。 */
    @Test
    fun mergeImportedNeverTurnsAnythingOn() {
        val off = ReminderState()
        val merged = ReminderPolicy.mergeImported(off, hour = 8, minute = 30, sound = false, vibrate = true, pop = true)
        assertFalse(merged.masterEnabled)
        assertFalse(merged.channelEnabled)
        assertFalse(ReminderPolicy.shouldNotify(merged))
        val alreadyOn = ReminderState(masterEnabled = true, channelEnabled = false, hour = 20)
        val kept = ReminderPolicy.mergeImported(alreadyOn, hour = 8, pop = true)
        assertTrue(kept.masterEnabled)
        assertFalse(kept.channelEnabled)
    }

    @Test
    fun mergeImportedAppliesParamsAndKeepsMissingOnes() {
        val current = ReminderState(masterEnabled = true, channelEnabled = true, hour = 20, minute = 0,
            sound = true, vibrate = false, pop = false)
        val merged = ReminderPolicy.mergeImported(current, hour = 8, minute = 30)
        assertEquals(8, merged.hour)
        assertEquals(30, merged.minute)
        assertTrue(merged.sound)
        assertFalse(merged.vibrate)
        assertFalse(merged.pop)
        val everything = ReminderPolicy.mergeImported(current, hour = 12, minute = 30, sound = false, vibrate = true, pop = true)
        assertEquals(12 to 30, everything.hour to everything.minute)
        assertFalse(everything.sound)
        assertTrue(everything.vibrate)
        assertTrue(everything.pop)
    }

    @Test
    fun mergeImportedClampsOutOfRangeParams() {
        val merged = ReminderPolicy.mergeImported(ReminderState(), hour = 25, minute = 70)
        assertEquals(23, merged.hour)
        assertEquals(59, merged.minute)
    }

    /** 旧备份根本没有这些键：全部按本机当前值处理，不回填默认。 */
    @Test
    fun mergeImportedWithNoFieldsIsIdentity() {
        val current = ReminderState(masterEnabled = true, channelEnabled = true, hour = 7, minute = 45,
            sound = false, vibrate = true, pop = true)
        assertEquals(current, ReminderPolicy.mergeImported(current))
    }
}
