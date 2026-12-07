package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceRecallControllerTest {

    @Test fun startsUndecidedIdleCannotRecord() {
        val c = VoiceRecallController()
        assertEquals(VoicePermission.UNDECIDED, c.permission)
        assertEquals(VoiceStage.IDLE, c.stage)
        assertFalse(c.canRecord)
        assertFalse(c.startRecording())
    }

    @Test fun grantedEnablesRecordingLifecycle() {
        val c = VoiceRecallController()
        c.onPermissionResult(true)
        assertTrue(c.canRecord)
        assertTrue(c.startRecording())
        assertEquals(VoiceStage.RECORDING, c.stage)
        c.stopRecording(1500)
        assertEquals(VoiceStage.RECORDED, c.stage)
        assertEquals(1500, c.lastDurationMs)
    }

    @Test fun deniedDisablesRecordingButStaysUsable() {
        val c = VoiceRecallController()
        c.onPermissionResult(false)
        assertEquals(VoicePermission.DENIED, c.permission)
        assertFalse(c.canRecord)
        assertFalse(c.startRecording())
        assertEquals(VoiceStage.IDLE, c.stage)
    }

    @Test fun cannotDoubleStartOrStopWhenIdle() {
        val c = VoiceRecallController()
        c.onPermissionResult(true)
        assertTrue(c.startRecording())
        assertFalse(c.startRecording()) // 已在录
        c.stopRecording(800)
        c.stopRecording(999) // 非 RECORDING，忽略，不改时长
        assertEquals(800, c.lastDurationMs)
    }

    @Test fun playOnlyFromRecordedThenBackOnEnd() {
        val idle = VoiceRecallController()
        idle.onPermissionResult(true)
        assertFalse(idle.play()) // IDLE 不能播放
        val c = VoiceRecallController()
        c.onPermissionResult(true); c.startRecording(); c.stopRecording(1000)
        assertTrue(c.play())
        assertEquals(VoiceStage.PLAYING, c.stage)
        c.onPlaybackEnded()
        assertEquals(VoiceStage.RECORDED, c.stage)
    }

    @Test fun discardClearsToIdle() {
        val c = VoiceRecallController()
        c.onPermissionResult(true); c.startRecording(); c.stopRecording(2000)
        c.discard()
        assertEquals(VoiceStage.IDLE, c.stage)
        assertEquals(0, c.lastDurationMs)
    }

    @Test fun negativeDurationClampsToZero() {
        val c = VoiceRecallController()
        c.onPermissionResult(true); c.startRecording(); c.stopRecording(-5)
        assertEquals(0, c.lastDurationMs)
    }
}
