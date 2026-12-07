package com.ciyi.app.core

/**
 * 统一顶栏的两条数据：进度分数与「点进度轨」弹出的详情文案。
 *
 * 两种模式共用同一条栏，但进度语义不同：刷卡看的是词库完成度，拼写看的是本轮十词组的推进。
 * 分数一律夹进 0f..1f——学习数超过总数（导入后总数变小等）不该让进度条画出界。
 */
object TopBarInfo {

    fun feedFraction(learned: Int, total: Int): Float =
        if (total <= 0) 0f else (learned.toFloat() / total).coerceIn(0f, 1f)

    /** 拼写分数：整轮完成算满；否则按当前十词组内的位置。 */
    fun spellFraction(index: Int, totalWords: Int, summary: Boolean): Float = when {
        totalWords <= 0 -> 0f
        summary -> 1f
        else -> ((index % 10).toFloat() / 10f).coerceIn(0f, 1f)
    }

    fun feedLines(bankName: String, learned: Int, total: Int, due: Int,
                  goal: DailyProgress?): List<String> {
        val lines = mutableListOf("词库进度：已学 $learned / $total 词")
        if (goal == null) return lines + "今日目标读数尚未载入"
        lines += if (goal.activityGoalEnabled) {
            if (goal.goalOff) "每日目标已关闭 · 原始 ${goal.todayDistinct} 词 · 活动 ${goal.todayActivity.total} 次"
            else "${goal.goalTitle} · 加权 ${goal.todayGoalUnits} 单位 · 原始 ${goal.todayDistinct} 词"
        } else if (goal.goalOff) "每日目标已关闭 · 今天已学 ${goal.todayDistinct} 个"
        else "${goal.goalTitle} · 今天已学 ${goal.todayDistinct} 个"
        lines += "连续打卡 ${goal.streak} 天 · 最长 ${goal.bestStreak} 天"
        lines += "待复习 $due 词"
        return lines
    }

    fun spellLines(
        index: Int,
        totalWords: Int,
        blockCorrect: Int,
        blockWords: Int,
        spellingCountsTowardGoal: Boolean = false,
    ): List<String> {
        if (totalWords <= 0) return listOf("这个词库没有可拼写的单词")
        return listOf(
            "本轮第 ${index + 1} / $totalWords 词 · 十词一组",
            "本组首次拼对 $blockCorrect / $blockWords · 重拼不覆盖第一次结果",
            if (spellingCountsTowardGoal) "拼写按当天不同单词计入每日目标加权 · 不计入有效学习时长"
            else "拼写不计入每日目标与连续天数"
        )
    }
}
