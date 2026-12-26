package com.ciyi.app.sync

/** 同步路径布局与版本保留（远端 `ciyi/sync/latest.bin` + `archive/backup-<epochMs>.bin` 保留最近 3 份）。 */
object SyncLayout {
    const val DEFAULT_ROOT = "ciyi/sync"
    const val LATEST_FILE = "latest.bin"
    const val ARCHIVE_DIR = "archive"
    const val ARCHIVE_PREFIX = "backup-"
    const val ARCHIVE_SUFFIX = ".bin"
    const val KEEP_ARCHIVES = 3
    private val ARCHIVE_RE = Regex("^backup-(\\d+)\\.bin$")

    /** 规范化用户可配置的同步路径：去首尾空白/斜杠、折叠重复斜杠；空则回退默认；拒绝 `..` 与反斜杠。 */
    fun normalizeRoot(root: String): String {
        val cleaned = root.trim().replace('\\', '/')
        val parts = cleaned.split('/').filter { it.isNotBlank() && it != "." }
        require(parts.none { it == ".." }) { "同步路径不能包含 .." }
        val joined = parts.joinToString("/")
        return joined.ifEmpty { DEFAULT_ROOT }
    }

    fun latestPath(root: String): String = "${normalizeRoot(root)}/$LATEST_FILE"

    fun archiveDir(root: String): String = "${normalizeRoot(root)}/$ARCHIVE_DIR"

    fun archiveFileName(timestampMs: Long): String = "$ARCHIVE_PREFIX$timestampMs$ARCHIVE_SUFFIX"

    fun archivePath(root: String, timestampMs: Long): String = "${archiveDir(root)}/${archiveFileName(timestampMs)}"

    fun archiveTimestampMs(fileName: String): Long? = ARCHIVE_RE.matchEntire(fileName)?.groupValues?.get(1)?.toLongOrNull()

    /** 返回应删除的旧归档文件名（按文件名时间戳保留最新 keep 个；非归档命名忽略、不删）。 */
    fun archivesToDelete(existingFileNames: List<String>, keep: Int = KEEP_ARCHIVES): List<String> {
        require(keep >= 0) { "keep 不能为负" }
        val stamped = existingFileNames.mapNotNull { name ->
            archiveTimestampMs(name)?.let { ts -> ts to name }
        }.sortedByDescending { it.first }
        return stamped.drop(keep).map { it.second }
    }
}

enum class SyncNetworkPolicy { WIFI_ONLY, ANY_NETWORK }

enum class SyncNetworkState { NONE, WIFI, CELLULAR }

enum class SyncTrigger { STARTUP, AFTER_STUDY, MANUAL }

/**
 * 云同步设置（独立 prefs `ciyi_sync`，不进 Settings 快照/备份）。
 * 默认：关闭（未绑定/关闭 = 零网络）、仅 Wi-Fi、远端路径 `ciyi/sync`；端到端加密 v1 强制开启（无明文上传路径）。
 */
data class SyncSettings(
    val autoSyncEnabled: Boolean = false,
    val providerId: SyncProviderId? = null,
    val networkPolicy: SyncNetworkPolicy = SyncNetworkPolicy.WIFI_ONLY,
    val remoteRoot: String = SyncLayout.DEFAULT_ROOT,
    val lastSyncAtMs: Long = 0L,
    val lastSyncBytes: Long = 0L,
)

/** 同步门控（纯策略）：开关关/未绑定/非前台/网络策略不符 → 零网络；自动触发另有最小间隔节流。 */
object SyncPolicy {
    const val AUTO_SYNC_MIN_INTERVAL_MS = 5L * 60 * 1000

    fun networkAllowed(policy: SyncNetworkPolicy, state: SyncNetworkState): Boolean = when (policy) {
        SyncNetworkPolicy.WIFI_ONLY -> state == SyncNetworkState.WIFI
        SyncNetworkPolicy.ANY_NETWORK -> state == SyncNetworkState.WIFI || state == SyncNetworkState.CELLULAR
    }

    fun canSync(settings: SyncSettings, bound: Boolean, appInForeground: Boolean, network: SyncNetworkState): Boolean =
        settings.autoSyncEnabled && bound && appInForeground && networkAllowed(settings.networkPolicy, network)

    fun shouldAutoSync(
        settings: SyncSettings,
        bound: Boolean,
        appInForeground: Boolean,
        network: SyncNetworkState,
        nowMs: Long,
        lastAttemptMs: Long = settings.lastSyncAtMs,
        minIntervalMs: Long = AUTO_SYNC_MIN_INTERVAL_MS,
    ): Boolean {
        if (!canSync(settings, bound, appInForeground, network)) return false
        if (lastAttemptMs <= 0L) return true
        if (nowMs < lastAttemptMs) return true
        return nowMs - lastAttemptMs >= minIntervalMs
    }
}

/** 本机摘要（由现有 BackupCodec 导出 JSON 计算，不引入新格式）。 */
data class SyncSnapshotSummary(
    val sha256: String,
    val exportedAtMs: Long,
    val schemaVersion: Int,
    val itemCount: Int = 0,
)

enum class SyncPlan {
    /** 云端无备份：直接上传本地加密备份。 */
    UPLOAD_LOCAL_ONLY,
    /** 云端有备份且与本地不同：下载→解密→MERGE 合并→再上传。 */
    DOWNLOAD_AND_MERGE,
    /** 两端内容一致：无操作（仅更新上次同步状态）。 */
    ALREADY_IN_SYNC,
    /** 合并遇到个人内容冲突（同词本机与云端均改）：弹窗让用户选择。 */
    NEED_USER_CONFLICT_CHOICE,
    /** 云端备份来自更高 schema：拒绝合并并提示升级 App。 */
    REMOTE_NEWER_SCHEMA_UNSUPPORTED,
}

/** 冲突策略（纯决策）：自动合并为主；个人内容冲突弹窗；更高 schema 拒绝。 */
object SyncDecisionPolicy {
    const val APP_BACKUP_SCHEMA_VERSION = 13

    fun plan(
        local: SyncSnapshotSummary,
        remote: SyncSnapshotSummary?,
        remoteRequiresUserChoice: Boolean,
        appSchemaVersion: Int = APP_BACKUP_SCHEMA_VERSION,
    ): SyncPlan = when {
        remote == null -> SyncPlan.UPLOAD_LOCAL_ONLY
        remote.schemaVersion > appSchemaVersion -> SyncPlan.REMOTE_NEWER_SCHEMA_UNSUPPORTED
        remote.sha256 == local.sha256 -> SyncPlan.ALREADY_IN_SYNC
        remoteRequiresUserChoice -> SyncPlan.NEED_USER_CONFLICT_CHOICE
        else -> SyncPlan.DOWNLOAD_AND_MERGE
    }
}
