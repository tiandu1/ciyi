package com.ciyi.app.core

/**
 * 1.27.5 口语回忆状态机（纯逻辑，不碰 Android API，便于 JVM 测试）。
 *
 * 隐私取向：录音仅本地、写 cacheDir、回放后即弃、不写学习记录、不进备份、不上传、不转文字。
 * 权限被拒时降级：不录音，但用户仍可做「不依赖录音的口头自评」。
 */

enum class VoicePermission { UNDECIDED, GRANTED, DENIED }

enum class VoiceStage { IDLE, RECORDING, RECORDED, PLAYING }

class VoiceRecallController {
    var permission: VoicePermission = VoicePermission.UNDECIDED; private set
    var stage: VoiceStage = VoiceStage.IDLE; private set
    /** 最近一次录音时长（毫秒）；未录过为 0。 */
    var lastDurationMs: Long = 0; private set

    /** 是否可开始录音：仅授权后。 */
    val canRecord: Boolean get() = permission == VoicePermission.GRANTED

    fun onPermissionResult(granted: Boolean) {
        permission = if (granted) VoicePermission.GRANTED else VoicePermission.DENIED
        if (!granted) resetToIdle()
    }

    /** 开始录音；未授权或已在录/播放则忽略。 */
    fun startRecording(): Boolean {
        if (!canRecord || stage == VoiceStage.RECORDING || stage == VoiceStage.PLAYING) return false
        stage = VoiceStage.RECORDING
        return true
    }

    /** 停止录音，记录时长并进入已录态。 */
    fun stopRecording(durationMs: Long) {
        if (stage != VoiceStage.RECORDING) return
        lastDurationMs = durationMs.coerceAtLeast(0)
        stage = VoiceStage.RECORDED
    }

    fun play(): Boolean {
        if (stage != VoiceStage.RECORDED) return false
        stage = VoiceStage.PLAYING
        return true
    }

    /** 播放结束回到已录态（可重播或丢弃）。 */
    fun onPlaybackEnded() {
        if (stage == VoiceStage.PLAYING) stage = VoiceStage.RECORDED
    }

    /** 丢弃录音（回放后即弃），回到空闲。 */
    fun discard() = resetToIdle()

    private fun resetToIdle() {
        stage = VoiceStage.IDLE
        lastDurationMs = 0
    }
}
