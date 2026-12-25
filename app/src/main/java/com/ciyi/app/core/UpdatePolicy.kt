package com.ciyi.app.core

import com.ciyi.app.data.UpdateManifest

/** WS6/A：更新检查节流与版本决策纯函数。 */
sealed class UpdateDecision {
    data class Available(val manifest: UpdateManifest) : UpdateDecision()
    data object UpToDate : UpdateDecision()
    data class Unsupported(val minSdk: Int) : UpdateDecision()
}

/** F-90-1：安装路由——缺安装权限/provider 时绝不调用系统 API，直接引导手动下载覆盖安装。 */
enum class InstallRoute { LAUNCH, REQUEST_UNKNOWN_SOURCES, MANUAL_DOWNLOAD }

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

    /**
     * F-90-1：安装能力缺失（清单未声明 REQUEST_INSTALL_PACKAGES 或 FileProvider 未配置，例如 90 降级路径）
     * → MANUAL_DOWNLOAD（免崩引导手动覆盖安装）；已声明但未授权未知来源 → REQUEST_UNKNOWN_SOURCES；否则 LAUNCH。
     */
    fun installRoute(
        canRequestPackageInstalls: Boolean,
        inAppInstallDeclared: Boolean,
        fileProviderReady: Boolean,
    ): InstallRoute = when {
        !inAppInstallDeclared || !fileProviderReady -> InstallRoute.MANUAL_DOWNLOAD
        canRequestPackageInstalls -> InstallRoute.LAUNCH
        else -> InstallRoute.REQUEST_UNKNOWN_SOURCES
    }
}
