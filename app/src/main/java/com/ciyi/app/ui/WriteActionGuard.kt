package com.ciyi.app.ui

import kotlinx.coroutines.CancellationException

/** TD-07（1.28.10(87)）：写/事务类协程失败时的用户可见文案（失败保留上次内存态，不提示成功）。 */
internal object WriteGuardMessages {
    const val RESTART_FAILED = "重置词库失败，已保留上次状态，可重试"
    const val MARK_SENSE_FAILED = "手动标记义项失败，已保留上次状态，可重试"
    const val DELETE_RECALL_FAILED = "删除手动回忆记录失败，已保留上次状态，可重试"
    const val ADD_TAG_FAILED = "添加标签失败，请重试"
    const val REMOVE_TAG_FAILED = "移除标签失败，请重试"
    const val CREATE_FOLDER_FAILED = "新建卡片夹失败，请重试"
    const val RENAME_FOLDER_FAILED = "重命名卡片夹失败，请重试"
    const val SET_DEFAULT_FOLDER_FAILED = "设置默认卡片夹失败，请重试"
    const val DELETE_FOLDER_FAILED = "删除卡片夹失败，请重试"
    const val ADD_TO_FOLDER_FAILED = "放入卡片夹失败，请重试"
    const val REMOVE_FROM_FOLDER_FAILED = "移出卡片夹失败，请重试"
    const val RENAME_BANK_FAILED = "重命名词库失败，请重试"
}

/**
 * TD-07：写/事务类协程的异常降级守门（与 DF-06 ProgressRefreshGuard 同口径）。
 * - 显式 try/catch（不使用会吞取消的容错包装）；CancellationException 原样重抛；
 * - 其它异常（SQLITE_BUSY / SQLiteDatabaseLockedException / 磁盘满 / IO 异常等）只回报失败并返回 null，
 *   调用方据此保留上次内存态，且不进入成功提示分支（写失败不得提示成功）；
 * - 成功时返回 action 结果，调用方再更新内存态并提示成功。
 */
internal suspend fun <T : Any> guardWriteAction(
    failureMessage: String,
    onFailure: (Exception, String) -> Unit,
    action: suspend () -> T
): T? = try {
    action()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    onFailure(e, failureMessage)
    null
}
