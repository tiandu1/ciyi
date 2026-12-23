package com.ciyi.app.core

import com.ciyi.app.data.UpdateManifest

/** WS6/A：更新检查节流与版本决策纯函数。 */
sealed class UpdateDecision {
    data class Available(val manifest: UpdateManifest) : UpdateDecision()
    data object UpToDate : UpdateDecision()
    data class Unsupported(val minSdk: Int) : UpdateDecision()
}

object UpdatePolicy {
    const val AUTO_CHECK_THROTTLE_MS = 24L * 60 * 60 * 1000
    const val DEFAULT_ENABLED = true

    /** 开关关=永不自动检查；开启时距上次尝试 ≥24h（时钟回拨也允许一次）才检查。 */
    fun shouldAutoCheck(
        enabled: Boolean,
        lastAttemptMs: Long,
        nowMs: Long,
        throttleMs: Long = AUTO_CHECK_THROTTLE_MS,
    ): Boolean {
        if (!enabled) return false
        if (lastAttemptMs <= 0L) return true
        if (nowMs < lastAttemptMs) return true
        return nowMs - lastAttemptMs >= throttleMs
    }

    /**
     * 降级保护：远端 versionCode <= 当前 → UpToDate；minSdk > 设备 → Unsupported(minSdk)；
     * 其余且 versionCode > 当前 → Available。
     */
    fun evaluate(currentVersionCode: Int, currentSdk: Int, manifest: UpdateManifest): UpdateDecision {
        if (manifest.versionCode <= currentVersionCode) return UpdateDecision.UpToDate
        if (manifest.minSdk > currentSdk) return UpdateDecision.Unsupported(manifest.minSdk)
        return UpdateDecision.Available(manifest)
    }

    /** 安装前复核：候选版本必须严格大于当前版本（防降级/重装旧包）。 */
    fun canInstall(currentVersionCode: Int, candidateVersionCode: Int): Boolean =
        candidateVersionCode > currentVersionCode

    /** 下载/安装前复核清单体积/哈希格式（复用 codec 拒绝口径）。 */
    fun manifestMatchesFile(manifest: UpdateManifest, sizeBytes: Long, sha256: String): Boolean =
        sizeBytes == manifest.sizeBytes && sha256.equals(manifest.sha256, ignoreCase = false)
}
