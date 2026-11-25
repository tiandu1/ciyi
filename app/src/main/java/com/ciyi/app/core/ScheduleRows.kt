package com.ciyi.app.core

/**
 * 排期行的读法：`state>0` 就必须带着一个真实到期时刻。
 *
 * 「已学过但没有排期」这种行只能从畸形或更早版本的备份里来：刷词路径每次都写 `at + Δ`。
 * 它会让两处读数互相矛盾——刷词队列按 `due_at <= now` 取词，于是这种词立刻算待复习、徽标也数它，
 * 而 7 天到期预览只认 `due_at > 0`，于是这一行不进任何桶：同一屏能看到「待复习 9 · 未来 7 天合计 8」。
 * 导入时把它补成一个真实时刻，两个读数就都自洽；补的值只会让它「已经到期」，不会凭空推远排期。
 */
object ScheduleRows {

    /** 这种行是否缺排期：已学过（state>0）却带着非正数的到期时刻。 */
    fun isUnscheduledLearned(state: Int, dueAt: Long): Boolean = state > 0 && dueAt <= 0L

    /**
     * 导入落库前该用的到期时刻。缺排期时优先用「上次复习时刻」（它已经是过去，语义就是早该复习），
     * 连这个都没有就用本次导入的时刻——总之不再留下 `state>0 / due_at<=0` 的行。
     */
    fun repairedDueAt(state: Int, dueAt: Long, lastReviewAt: Long, now: Long): Long =
        if (!isUnscheduledLearned(state, dueAt)) dueAt
        else if (lastReviewAt > 0L) lastReviewAt else now
}
