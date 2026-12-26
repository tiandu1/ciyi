package com.ciyi.app.data

/** WS5/B：网络超时、重试与失败提示的纯常量骨架（D-B2/§3.4）；实际下载客户端在 B 实现窗接入。 */
enum class DownloadFailure(val message: String) {
    OFFLINE_OR_TIMEOUT("无法连接网络或连接超时，请检查网络后重试"),
    HTTP_STATUS("下载服务暂不可用，请稍后重试"),
    UNTRUSTED_URL("下载地址不受信任，已停止下载"),
    INVALID_MANIFEST("词库清单无效或已过期，请稍后重试"),
    /** 92：更新清单独立失败文案（不与词库包清单混用）。 */
    UPDATE_MANIFEST_INVALID(UpdateManifestCodec.ERROR_MESSAGE),
    SIZE_MISMATCH("下载文件大小不符，已删除临时文件，请重试"),
    HASH_MISMATCH("下载校验失败，已删除临时文件，请重试"),
    PACK_INVALID("词库包内容校验失败，未安装，请重试"),
    CANCELLED("已取消");

    /** HTTP 状态失败按 §3.4 文案带状态码。 */
    fun userMessage(httpStatus: Int? = null): String =
        if (this == HTTP_STATUS && httpStatus != null) "下载服务暂不可用（HTTP $httpStatus），请稍后重试" else message
}

object DownloadPolicy {
    const val INDEX_CONNECT_TIMEOUT_MS = 8_000
    const val INDEX_READ_TIMEOUT_MS = 15_000
    const val INDEX_ATTEMPTS_PER_URL = 2
    const val INDEX_TOTAL_BUDGET_MS = 35_000L
    const val BINARY_CONNECT_TIMEOUT_MS = 8_000
    const val BINARY_READ_TIMEOUT_MS = 30_000
    const val BINARY_PRIMARY_ATTEMPTS = 2
    const val BINARY_MAX_TOTAL_ATTEMPTS = 4
    const val MAX_INDEX_BYTES = 64L * 1024
    const val MAX_REDIRECTS = 5
    val RETRY_BACKOFF_MS = listOf(500L, 1_000L)

    /** 下载临时文件名（cacheDir/packs 下）：<id>-v<N>.zip.part，校验后改名 .zip。 */
    fun partFileName(id: String, version: Int): String = "$id-v$version.zip.part"
    fun zipFileName(id: String, version: Int): String = "$id-v$version.zip"
}
