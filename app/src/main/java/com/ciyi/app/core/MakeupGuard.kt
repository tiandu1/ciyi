package com.ciyi.app.core

/**
 * 补签的准入判定：名额、这一天是否已达标、是否已补过、是否还在今天之内。
 *
 * 判定必须喂「现读的那份视图」，不能喂点按钮那一刻的内存快照：名额是按月计数的共享状态，
 * 拿旧视图连点两次会各自看到「还剩 1 次」，于是花超额度。消息文案在此一处定义，VM 只负责显示。
 */
object MakeupGuard {

    /** message 为 null 表示「静默不接受」：这一天不在视图窗口里，没什么可告知用户的。 */
    data class Decision(val allowed: Boolean, val message: String?)

    fun add(progress: DailyProgress, day: Long, today: Long): Decision {
        val cell = progress.cells.firstOrNull { it.epochDay == day } ?: return Decision(false, null)
        return when {
            progress.makeupQuota <= 0 -> Decision(false, "补签已关闭，可在抽屉「每月补签次数」里开启")
            progress.makeupsLeft <= 0 -> Decision(false, "本月 ${progress.makeupQuota} 次补签已经用完，下月重置")
            cell.mark == DayMark.MET ->
                Decision(false, "这一天已经学过 ${cell.distinctWords} 个词，算达标了")
            cell.mark == DayMark.MAKEUP -> Decision(false, "这一天已经补过签了")
            day >= today -> Decision(false, "今天还没过完，先刷词再决定要不要补")
            else -> Decision(true, null)
        }
    }
}
