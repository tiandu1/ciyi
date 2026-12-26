package com.ciyi.app.sync

/** 云同步 Provider 抽象骨架（v1 设计草案；只定义接口与数据模型，不接任何真实平台、不发网络请求）。 */
enum class SyncProviderId(val key: String) {
    ALIPAN("alipan"),
    BAIDU("baidu"),
    WEBDAV("webdav"),
}

enum class SyncBindingMode { OAUTH_PKCE, OAUTH_DEVICE_OR_CODE, APP_PASSWORD }

data class SyncProviderInfo(
    val id: SyncProviderId,
    val displayName: String,
    val bindingMode: SyncBindingMode,
    val admissionNote: String = "",
)

object SyncProviderCatalog {
    val alipan = SyncProviderInfo(SyncProviderId.ALIPAN, "阿里云盘", SyncBindingMode.OAUTH_PKCE, "个人可入驻；OAuth2+PKCE 无后端")
    val baidu = SyncProviderInfo(SyncProviderId.BAIDU, "百度网盘", SyncBindingMode.OAUTH_DEVICE_OR_CODE, "个人新建应用状态待控制台实测")
    val webdav = SyncProviderInfo(SyncProviderId.WEBDAV, "WebDAV（兜底）", SyncBindingMode.APP_PASSWORD, "应用密码；仅受信预设主机")

    fun all(): List<SyncProviderInfo> = listOf(alipan, baidu, webdav)

    fun of(id: SyncProviderId): SyncProviderInfo = when (id) {
        SyncProviderId.ALIPAN -> alipan
        SyncProviderId.BAIDU -> baidu
        SyncProviderId.WEBDAV -> webdav
    }
}

data class SyncRemoteFile(
    val path: String,
    val sizeBytes: Long,
    val modifiedAtMs: Long,
    val etag: String? = null,
)

data class SyncQuota(val usedBytes: Long, val totalBytes: Long) {
    val freeBytes: Long get() = (totalBytes - usedBytes).coerceAtLeast(0L)
}

sealed class SyncProviderError(val message: String, val cause: Throwable? = null) {
    data object NotBound : SyncProviderError("尚未绑定云盘")
    data object Unauthenticated : SyncProviderError("云盘授权已失效，请重新绑定")
    data object Network : SyncProviderError("无法连接云盘，请检查网络后重试")
    data object RateLimited : SyncProviderError("云盘服务限流，请稍后重试")
    data object NotFound : SyncProviderError("云盘文件不存在")
    data object Conflict : SyncProviderError("云盘文件版本冲突，请重试")
    data object Unsupported : SyncProviderError("当前云盘不支持此操作")
    data class Remote(val detail: String) : SyncProviderError("云盘返回错误：$detail")
    class Unknown(cause: Throwable? = null) : SyncProviderError("云盘操作失败，请重试", cause)
}

sealed class SyncResult<out T> {
    data class Success<T>(val value: T) : SyncResult<T>()
    data class Failure(val error: SyncProviderError) : SyncResult<Nothing>()
}

/**
 * Provider 统一契约（设计 v1）：
 * - 所有路径均为相对同步根目录的路径（如 `ciyi/sync/latest.bin`）；实现方负责路径规范化与拒绝 `..`。
 * - 所有上传内容均为端到端加密后的不透明字节（Provider 不得接触明文备份）。
 * - 实现只能访问各自平台白名单 HTTPS 域名；token/应用密码由实现内部从本机加密存储读取，不进备份。
 * - 超时/重试/限流映射为 SyncProviderError；CancellationException 原样重抛（协程红线）。
 */
interface SyncProvider {
    val info: SyncProviderInfo

    suspend fun checkConnection(): SyncResult<Unit>

    suspend fun ensureDirectory(remotePath: String): SyncResult<Unit>

    suspend fun list(remotePath: String): SyncResult<List<SyncRemoteFile>>

    suspend fun upload(remotePath: String, bytes: ByteArray, overwrite: Boolean = true): SyncResult<SyncRemoteFile>

    suspend fun download(remotePath: String): SyncResult<ByteArray>

    suspend fun delete(remotePath: String): SyncResult<Unit>

    suspend fun quota(): SyncResult<SyncQuota>
}

/** 本机独立的云同步设置 prefs（不进 Settings 快照/备份；账号 token 另存加密存储，见设计文档）。 */
object SyncPrefs {
    const val PREFS_NAME = "ciyi_sync"
    const val KEY_AUTO_SYNC_ENABLED = "auto_sync_enabled"
    const val KEY_PROVIDER_ID = "provider_id"
    const val KEY_NETWORK_POLICY = "network_policy"
    const val KEY_REMOTE_ROOT = "remote_root"
    const val KEY_LAST_SYNC_AT_MS = "last_sync_at_ms"
    const val KEY_LAST_SYNC_BYTES = "last_sync_bytes"
    const val TOKEN_PREFS_NAME = "ciyi_sync_token"
}
