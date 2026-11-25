package com.ciyi.app.core

/**
 * 生词/模糊在本次刷词流内短期重现的纯决策逻辑。
 * 从 MainViewModel.syncRepeat 抽出，行为逐字保持；调用方负责「重现卡/关自动穿插时直接 return」的前置守卫。
 */
object RepeatPlan {
    /** 本次判坏且上次非坏 → 应插入一张重现卡。 */
    fun shouldInsert(prevGrade: Int?, grade: Int): Boolean =
        grade != Sm2.GRADE_GOOD && !(prevGrade != null && prevGrade != Sm2.GRADE_GOOD)

    /** 本次判好且上次判坏 → 应撤掉还没刷到的重现卡。 */
    fun shouldRemove(prevGrade: Int?, grade: Int): Boolean =
        grade == Sm2.GRADE_GOOD && prevGrade != null && prevGrade != Sm2.GRADE_GOOD

    /** 插入位置 = max(卡索引, 当前页) + 重现间隔，clamp 到队尾；卡不在队里(idx<0)返回 null。 */
    fun insertIndex(cardIndex: Int, currentPage: Int, queueSize: Int, grade: Int): Int? {
        if (cardIndex < 0) return null
        return (maxOf(cardIndex, currentPage) + Sm2.reinsertAfter(grade)).coerceAtMost(queueSize)
    }

    /** 待撤重现卡下标：当前页之后、uid 前缀匹配、且未提交。 */
    fun staleIndices(uids: List<String>, prefix: String, currentPage: Int, submitted: Set<String>): List<Int> =
        uids.withIndex()
            .filter { (i, u) -> i > currentPage && u.startsWith(prefix) && u !in submitted }
            .map { it.index }
}