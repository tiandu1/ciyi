package com.ciyi.app.ui

import kotlinx.coroutines.CancellationException

/** DF-06：目标进度/补签刷新失败时经既有 message 通道展示的文案（保留上次结果，不丢用户可见数据）。 */
/** TD-07 读类 12 处：读取失败保留上次状态并经既有 message 通道提示。 */
internal object ReadRefreshMessages {
    const val STATS_FAILED = "统计读取失败，已保留上次结果，可重试"
    const val SUGGESTION_FAILED = "建议刷新失败，已保留上次结果，可重试"
    const val BANKS_FAILED = "词库列表读取失败，已保留上次结果，可重试"
    const val SEARCH_FAILED = "搜索失败，已保留上次结果，可重试"
    const val WORD_FAILED = "词条详情读取失败，已保留上次内容，可重试"
    const val LEECHES_FAILED = "难词读取失败，已保留上次结果，可重试"
    const val COLLECTIONS_FAILED = "智能集合读取失败，已保留上次结果，可重试"
    const val FOLDERS_FAILED = "卡片夹读取失败，已保留上次结果，可重试"
    const val RECENT_FAILED = "最近浏览读取失败，已保留上次结果，可重试"
}

internal object ProgressRefreshMessages {
    const val REFRESH_FAILED = "进度刷新失败，已保留上次结果，可重试"
    const val ADD_MAKEUP_FAILED = "补签未完成，已保留上次结果，可重试"
    const val REMOVE_MAKEUP_FAILED = "取消补签未完成，已保留上次结果，可重试"
}

/**
 * DF-06：目标进度/成就刷新协程的异常降级守门。
 * - 显式 try/catch（禁用 runCatching）；
 * - CancellationException 必须原样重抛（协程取消语义，不能吞）；
 * - 其它异常（如 DB 写锁 SQLITE_BUSY / SQLiteDatabaseLockedException）只回报失败、不应用任何新值，
 *   调用方借此保留上次 dailyProgress / compensation / challenge / achievements。
 */
internal suspend fun <T> guardProgressRefresh(
    failureMessage: String,
    onFailure: (Exception, String) -> Unit,
    compute: suspend () -> T?,
    apply: (T) -> Unit
): Boolean {
    val value = try {
        compute()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onFailure(e, failureMessage)
        return false
    }
    if (value != null) apply(value)
    return true
}
