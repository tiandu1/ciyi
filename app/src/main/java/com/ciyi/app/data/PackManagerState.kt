package com.ciyi.app.data

import java.util.Locale

/** WS5/B：包管理页 UI 状态（VM 驱动 PackManagerScreen；清单不持久化）。 */
data class PackManagerUiState(
    val rows: List<PackListRow> = emptyList(),
    val loadingIndex: Boolean = false,
    val indexError: String? = null,
    val downloadingId: String? = null,
    val downloadBytes: Long = 0L,
    val downloadTotal: Long = 0L,
    val message: String? = null,
)

/** WS5/B §3.2：下载 zip 解包后与清单项逐项核对（code/version/行数），不通过即拒绝且不落库。 */
object PackDownloadVerifier {
    const val INVALID_MESSAGE = "词库包内容校验失败，未安装，请重试"

    fun verify(entry: PackIndexEntry, packs: List<PackExchange.Pack>): PackExchange.Pack {
        require(packs.size == 1) { "包内应仅含一个词库" }
        val pack = packs.single()
        require(pack.info.code == entry.id) { "词库标识不符" }
        require(pack.info.version == entry.version) { "词库包版本不符" }
        require(pack.rows.size == entry.wordCount) { "词库词数不符" }
        return pack
    }
}

object PackDisplay {
    fun stateLabel(state: PackUiState): String = when (state) {
        PackUiState.DOWNLOADABLE -> "可下载"
        PackUiState.INSTALLED -> "已下载"
        PackUiState.UPDATE_AVAILABLE -> "可更新"
        PackUiState.LOCAL_ONLY -> "本地"
        PackUiState.NEED_APP_UPGRADE -> "需升级 App"
    }

    /** 词库包大小展示：≥1 MiB 用 MB（1 位小数），否则 KB 取整。 */
    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "—"
        val mib = 1024.0 * 1024.0
        if (bytes >= mib) return String.format(Locale.US, "%.1f MB", bytes / mib)
        val kb = (bytes + 1023L) / 1024L
        return "${kb.coerceAtLeast(1L)} KB"
    }

    fun metaLine(state: PackUiState, wordCount: Int, sizeBytes: Long?): String {
        val size = sizeBytes?.let { formatSize(it) } ?: "—"
        return if (wordCount > 0) "${wordCount} 词 · $size (${stateLabel(state)})" else "— · $size (${stateLabel(state)})"
    }
}
