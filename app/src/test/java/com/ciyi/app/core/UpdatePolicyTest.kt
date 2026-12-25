package com.ciyi.app.core

import com.ciyi.app.data.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** WS6/A：24h 节流、开关、降级保护、minSdk 判定。 */
class UpdatePolicyTest {
    private val manifest = UpdateManifest(
        schema = 1, versionCode = 91, versionName = "1.29.1",
        apkUrl = "https://github.com/tiandu1/ciyi/releases/download/v1.29.1-91/ciyi.apk",
        sha256 = "a".repeat(64), sizeBytes = 11_200_000L,
        changelog = "notes", releasedAt = "2026-01-09T12:00:00Z", minSdk = 26, mirrors = emptyList()
    )

    @Test fun autoCheckRespectsSwitchFirstRunThrottleAndClockRollback() {
        val t = 1_700_000_000_000L
        assertFalse(UpdatePolicy.shouldAutoCheck(enabled = false, lastAttemptMs = 0L, nowMs = t))
        assertFalse(UpdatePolicy.shouldAutoCheck(enabled = false, lastAttemptMs = t - 100_000_000L, nowMs = t))
        assertTrue(UpdatePolicy.shouldAutoCheck(enabled = true, lastAttemptMs = 0L, nowMs = t))
        assertFalse(UpdatePolicy.shouldAutoCheck(enabled = true, lastAttemptMs = t, nowMs = t))
        assertFalse(UpdatePolicy.shouldAutoCheck(enabled = true, lastAttemptMs = t, nowMs = t + UpdatePolicy.AUTO_CHECK_THROTTLE_MS - 1))
        assertTrue(UpdatePolicy.shouldAutoCheck(enabled = true, lastAttemptMs = t, nowMs = t + UpdatePolicy.AUTO_CHECK_THROTTLE_MS))
        // 时钟回拨也允许一次，避免永远锁死
        assertTrue(UpdatePolicy.shouldAutoCheck(enabled = true, lastAttemptMs = t, nowMs = t - 5_000L))
        assertFalse(UpdatePolicy.shouldAutoCheck(enabled = true, lastAttemptMs = t, nowMs = t + 10L, throttleMs = 100L))
    }

    @Test fun evaluateProtectsAgainstDowngradeAndChecksMinSdk() {
        assertEquals(UpdateDecision.UpToDate, UpdatePolicy.evaluate(91, 37, manifest))
        assertEquals(UpdateDecision.UpToDate, UpdatePolicy.evaluate(92, 37, manifest))
        assertEquals(UpdateDecision.UpToDate, UpdatePolicy.evaluate(95, 37, manifest.copy(versionCode = 90)))
        assertEquals(UpdateDecision.Available(manifest), UpdatePolicy.evaluate(90, 37, manifest))
        assertEquals(UpdateDecision.Available(manifest), UpdatePolicy.evaluate(88, 37, manifest))
        val unsupported = UpdatePolicy.evaluate(90, 25, manifest.copy(minSdk = 26))
        assertEquals(UpdateDecision.Unsupported(26), unsupported)
        // 已是最新优先于 minSdk（不需要提示不支持）
        assertEquals(UpdateDecision.UpToDate, UpdatePolicy.evaluate(91, 25, manifest.copy(minSdk = 26)))
    }

    @Test fun installRouteFallsBackToManualDownloadWhenInstallCapabilityMissing() {
        // F-90-1：权限/provider 缺失（如 90 降级路径）绝不 LAUNCH，直接手动下载引导。
        assertEquals(InstallRoute.MANUAL_DOWNLOAD, UpdatePolicy.installRoute(false, false, false))
        assertEquals(InstallRoute.MANUAL_DOWNLOAD, UpdatePolicy.installRoute(false, false, true))
        assertEquals(InstallRoute.MANUAL_DOWNLOAD, UpdatePolicy.installRoute(true, false, true))
        assertEquals(InstallRoute.MANUAL_DOWNLOAD, UpdatePolicy.installRoute(true, true, false))
        assertEquals(InstallRoute.REQUEST_UNKNOWN_SOURCES, UpdatePolicy.installRoute(false, true, true))
        assertEquals(InstallRoute.LAUNCH, UpdatePolicy.installRoute(true, true, true))
    }

    @Test fun installAndFileChecksAreStrict() {
        assertTrue(UpdatePolicy.canInstall(90, 91))
        assertFalse(UpdatePolicy.canInstall(91, 91))
        assertFalse(UpdatePolicy.canInstall(92, 91))
        assertTrue(UpdatePolicy.manifestMatchesFile(manifest, manifest.sizeBytes, manifest.sha256))
        assertFalse(UpdatePolicy.manifestMatchesFile(manifest, manifest.sizeBytes - 1, manifest.sha256))
        assertFalse(UpdatePolicy.manifestMatchesFile(manifest, manifest.sizeBytes, "b".repeat(64)))
        assertFalse(UpdatePolicy.manifestMatchesFile(manifest, manifest.sizeBytes, "A".repeat(64)))
    }
}
