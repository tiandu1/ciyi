package com.ciyi.app.core

/**
 * 1.28.3 批量编辑：一次作用于一组词的操作。每类操作都可被「单步撤销上次批量」整步回退，
 * 撤销快照在 [com.ciyi.app.data.BatchEditStore] 里按操作类型捕获受影响行的改前状态。
 */
enum class BatchKind {
    TAG_ADD,
    TAG_REMOVE,
    FOLDER_ADD,
    FOLDER_REMOVE,
    MARK_KNOWN,
    RESET_PROGRESS,
    UNLINK_BANK,
}

/** 一次批量请求：操作类型 + 目标词 id 列表 + 该类型所需参数（标签名 / 卡片夹 / 词库）。 */
data class BatchRequest(
    val kind: BatchKind,
    val lexiconIds: List<Long>,
    val tag: String? = null,
    val folderId: Long? = null,
    val bankId: Long? = null,
)

object BatchEdit {

    /** 标记已掌握的排期口径：间隔设为该天数、到期推后同等天数，保留 ease/reps。 */
    const val MARK_KNOWN_INTERVAL_DAYS = 30

    /** 中文操作名，用于确认与撤销提示。 */
    fun verb(kind: BatchKind): String = when (kind) {
        BatchKind.TAG_ADD -> "加标签"
        BatchKind.TAG_REMOVE -> "移标签"
        BatchKind.FOLDER_ADD -> "放入卡片夹"
        BatchKind.FOLDER_REMOVE -> "移出卡片夹"
        BatchKind.MARK_KNOWN -> "标记已掌握"
        BatchKind.RESET_PROGRESS -> "重置进度"
        BatchKind.UNLINK_BANK -> "从词库移出"
    }

    /** 参数校验：哪些类型必须带 tag / folderId / bankId。 */
    fun validate(request: BatchRequest): String? = when (request.kind) {
        BatchKind.TAG_ADD, BatchKind.TAG_REMOVE ->
            if (request.tag.isNullOrBlank()) "缺少标签名" else null
        BatchKind.FOLDER_ADD, BatchKind.FOLDER_REMOVE ->
            if (request.folderId == null || request.folderId <= 0) "缺少卡片夹" else null
        BatchKind.UNLINK_BANK ->
            if (request.bankId == null || request.bankId <= 0) "缺少词库" else null
        BatchKind.MARK_KNOWN, BatchKind.RESET_PROGRESS -> null
    }
}
