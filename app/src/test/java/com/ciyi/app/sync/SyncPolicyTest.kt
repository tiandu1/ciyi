package com.ciyi.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** 云同步骨架：路径/归档保留/网络策略门控/冲突决策/设置隔离（纯函数 + 只读源码 wiring）。 */
class SyncPolicyTest {

    @Test fun layoutNormalizesRootAndBuildsLatestAndArchivePaths() {
        assertEquals("ciyi/sync", SyncLayout.normalizeRoot(""))
        assertEquals("ciyi/sync", SyncLayout.normalizeRoot("  ///  "))
        assertEquals("ciyi/sync", SyncLayout.normalizeRoot("/ciyi//sync/"))
        assertEquals("apps/ciyi/sync", SyncLayout.normalizeRoot("apps\\ciyi\\sync\\"))
        assertThrows(IllegalArgumentException::class.java) { SyncLayout.normalizeRoot("ciyi/../etc") }
        assertEquals("ciyi/sync/latest.bin", SyncLayout.latestPath(" "))
        assertEquals("apps/ciyi/sync/latest.bin", SyncLayout.latestPath("/apps/ciyi/sync/"))
        assertEquals("ciyi/sync/archive/backup-1700000000000.bin", SyncLayout.archivePath("ciyi/sync", 1_700_000_000_000L))
        assertEquals(1_700_000_000_000L, SyncLayout.archiveTimestampMs("backup-1700000000000.bin"))
        assertEquals(null, SyncLayout.archiveTimestampMs("latest.bin"))
        assertEquals(null, SyncLayout.archiveTimestampMs("backup-abc.bin"))
    }

    @Test fun retentionKeepsNewestThreeArchivesAndIgnoresForeignNames() {
        val files = listOf(
            "backup-100.bin", "backup-300.bin", "latest.bin", "backup-200.bin",
            "backup-500.bin", "notes.txt", "backup-400.bin",
        )
        val toDelete = SyncLayout.archivesToDelete(files)
        assertEquals(listOf("backup-200.bin", "backup-100.bin"), toDelete)
        assertTrue(SyncLayout.archivesToDelete(files, keep = 3).none { it in setOf("backup-500.bin", "backup-400.bin", "backup-300.bin", "latest.bin", "notes.txt") })
        assertEquals("keep=0 删除全部归档（不删非归档）", 5, SyncLayout.archivesToDelete(files, keep = 0).size)
        assertTrue(SyncLayout.archivesToDelete(emptyList()).isEmpty())
        assertTrue(SyncLayout.archivesToDelete(listOf("backup-100.bin", "backup-200.bin")).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { SyncLayout.archivesToDelete(files, keep = -1) }
    }

    @Test fun networkPolicyAndAutoSyncGatingAreStrictAndZeroNetworkWhenOff() {
        val bound = SyncSettings(autoSyncEnabled = true, providerId = SyncProviderId.ALIPAN)
        assertTrue(SyncPolicy.networkAllowed(SyncNetworkPolicy.WIFI_ONLY, SyncNetworkState.WIFI))
        assertFalse(SyncPolicy.networkAllowed(SyncNetworkPolicy.WIFI_ONLY, SyncNetworkState.CELLULAR))
        assertFalse(SyncPolicy.networkAllowed(SyncNetworkPolicy.WIFI_ONLY, SyncNetworkState.NONE))
        assertTrue(SyncPolicy.networkAllowed(SyncNetworkPolicy.ANY_NETWORK, SyncNetworkState.CELLULAR))
        assertFalse(SyncPolicy.networkAllowed(SyncNetworkPolicy.ANY_NETWORK, SyncNetworkState.NONE))

        // 默认设置：关闭 + 仅 Wi-Fi + 默认路径 + 未绑定 → 任何触发都零网络
        val defaults = SyncSettings()
        assertFalse(defaults.autoSyncEnabled)
        assertEquals(SyncNetworkPolicy.WIFI_ONLY, defaults.networkPolicy)
        assertEquals("ciyi/sync", defaults.remoteRoot)
        assertEquals(null, defaults.providerId)
        assertFalse(SyncPolicy.canSync(defaults, bound = true, appInForeground = true, network = SyncNetworkState.WIFI))
        assertFalse(SyncPolicy.shouldAutoSync(defaults, bound = true, appInForeground = true, network = SyncNetworkState.WIFI, nowMs = 1_000_000L))

        // 开关开但未绑定/非前台/网络不符 → 禁止
        assertFalse(SyncPolicy.canSync(bound, bound = false, appInForeground = true, network = SyncNetworkState.WIFI))
        assertFalse(SyncPolicy.canSync(bound, bound = true, appInForeground = false, network = SyncNetworkState.WIFI))
        assertFalse(SyncPolicy.canSync(bound, bound = true, appInForeground = true, network = SyncNetworkState.CELLULAR))
        assertFalse(SyncPolicy.shouldAutoSync(bound, bound = true, appInForeground = true, network = SyncNetworkState.NONE, nowMs = 1_000_000L))
        assertTrue(SyncPolicy.canSync(bound, bound = true, appInForeground = true, network = SyncNetworkState.WIFI))
        assertTrue(SyncPolicy.shouldAutoSync(bound, bound = true, appInForeground = true, network = SyncNetworkState.WIFI, nowMs = 1_000_000L))

        // 任何网络策略下蜂窝可同步；节流 5 分钟；时钟回拨允许一次
        val anyNet = bound.copy(networkPolicy = SyncNetworkPolicy.ANY_NETWORK)
        assertTrue(SyncPolicy.canSync(anyNet, bound = true, appInForeground = true, network = SyncNetworkState.CELLULAR))
        val now = 2_000_000_000L
        val last = now - 60_000L
        assertFalse(SyncPolicy.shouldAutoSync(bound, bound = true, appInForeground = true, network = SyncNetworkState.WIFI, nowMs = now, lastAttemptMs = last))
        assertTrue(SyncPolicy.shouldAutoSync(bound, bound = true, appInForeground = true, network = SyncNetworkState.WIFI, nowMs = now, lastAttemptMs = now - SyncPolicy.AUTO_SYNC_MIN_INTERVAL_MS))
        assertTrue(SyncPolicy.shouldAutoSync(bound, bound = true, appInForeground = true, network = SyncNetworkState.WIFI, nowMs = now, lastAttemptMs = now + 5_000L))
    }

    @Test fun decisionPolicyAutoMergesAndEscalatesConflictsOrHigherSchema() {
        val local = SyncSnapshotSummary(sha256 = "a".repeat(64), exportedAtMs = 2000L, schemaVersion = 13, itemCount = 4)
        assertEquals(SyncPlan.UPLOAD_LOCAL_ONLY, SyncDecisionPolicy.plan(local, remote = null, remoteRequiresUserChoice = false))
        assertEquals(SyncPlan.ALREADY_IN_SYNC, SyncDecisionPolicy.plan(local, local.copy(exportedAtMs = 1000L), remoteRequiresUserChoice = false))
        val different = local.copy(sha256 = "b".repeat(64), schemaVersion = 13)
        assertEquals(SyncPlan.DOWNLOAD_AND_MERGE, SyncDecisionPolicy.plan(local, different, remoteRequiresUserChoice = false))
        assertEquals(SyncPlan.NEED_USER_CONFLICT_CHOICE, SyncDecisionPolicy.plan(local, different, remoteRequiresUserChoice = true))
        val higher = different.copy(schemaVersion = 14)
        assertEquals(SyncPlan.REMOTE_NEWER_SCHEMA_UNSUPPORTED, SyncDecisionPolicy.plan(local, higher, remoteRequiresUserChoice = true))
        // 高 schema 优先于冲突选择
        assertEquals(SyncPlan.REMOTE_NEWER_SCHEMA_UNSUPPORTED, SyncDecisionPolicy.plan(local, higher, remoteRequiresUserChoice = false))
        // 未知 schema 0 仍按普通远端处理（不拒绝）
        assertEquals(SyncPlan.DOWNLOAD_AND_MERGE, SyncDecisionPolicy.plan(local, different.copy(schemaVersion = 0), false))
    }

    @Test fun syncPrefsStayOutOfSettingsSnapshotBackupAndManifestAddsNoPermission() {
        assertEquals("ciyi_sync", SyncPrefs.PREFS_NAME)
        assertEquals("ciyi_sync_token", SyncPrefs.TOKEN_PREFS_NAME)
        for (rel in listOf(
            "app/src/main/java/com/ciyi/app/data/LocalSettingsSnapshot.kt",
            "app/src/main/java/com/ciyi/app/data/BackupCodec.kt",
            "app/src/main/java/com/ciyi/app/data/LocalSettingsStore.kt",
        )) {
            val text = file(rel)
            assertFalse("$rel 不得包含 ciyi_sync", text.contains("ciyi_sync"))
            assertFalse("$rel 不得包含 sync 同步凭证", text.contains("ciyi_sync_token"))
        }
        val manifest = file("app/src/main/AndroidManifest.xml")
        // 骨架阶段不新增任何权限：仍为 91 的 6 项（INTERNET + REQUEST_INSTALL_PACKAGES + 4 旧权限）
        assertFalse(manifest.contains("ACCESS_NETWORK_STATE"))
        assertFalse(manifest.contains("WRITE_EXTERNAL_STORAGE"))
        assertFalse(manifest.contains("GET_ACCOUNTS"))
        assertTrue(manifest.contains("android.permission.INTERNET"))
        assertEquals(listOf(SyncProviderId.ALIPAN, SyncProviderId.BAIDU, SyncProviderId.WEBDAV), SyncProviderCatalog.all().map { it.id })
        assertEquals(SyncBindingMode.OAUTH_PKCE, SyncProviderCatalog.of(SyncProviderId.ALIPAN).bindingMode)
    }

    private fun file(relative: String): String {
        val hit = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .map { it.resolve(relative) }
            .firstOrNull(Files::exists) ?: error("$relative not found")
        return Files.readString(hit)
    }
}
