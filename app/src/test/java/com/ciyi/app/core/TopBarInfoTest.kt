package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 统一顶栏的进度分数与详情文案。 */
class TopBarInfoTest {

    private fun progress(distinct: Int = 6, target: Int = 10, streak: Int = 5, best: Int = 12,
                         goalWords: Int = 10) = DailyProgress(
        goalWords = goalWords, policySinceDay = 1, todayDistinct = distinct, todayMet = distinct >= target,
        todayChecked = distinct >= target, streak = streak, bestStreak = best, makeupQuota = 2,
        makeupsUsedThisMonth = 0, makeupsLeft = 2, cells = emptyList(), today = 20000)

    @Test fun feedFractionClampsAndGuardsEmptyBank() {
        assertEquals(0.5f, TopBarInfo.feedFraction(50, 100), 0.0001f)
        assertEquals(1f, TopBarInfo.feedFraction(150, 100), 0.0001f)
        assertEquals(0f, TopBarInfo.feedFraction(10, 0), 0.0001f)
    }

    @Test fun spellFractionFollowsTheTenWordBlock() {
        assertEquals(0.3f, TopBarInfo.spellFraction(3, 40, false), 0.0001f)
        assertEquals(0f, TopBarInfo.spellFraction(10, 40, false), 0.0001f)
        assertEquals(1f, TopBarInfo.spellFraction(40, 40, true), 0.0001f)
        assertEquals(0f, TopBarInfo.spellFraction(0, 0, false), 0.0001f)
    }

    @Test fun feedLinesCarryBankGoalStreakAndDue() {
        val lines = TopBarInfo.feedLines("四级", 120, 3846, 90, progress())
        assertEquals(4, lines.size)
        assertTrue(lines[0].contains("120 / 3846"))
        assertTrue(lines[1].contains("今天已学 6 个"))
        assertTrue(lines[2].contains("连续打卡 5 天"))
        assertTrue(lines[3].contains("待复习 90"))
    }

    @Test fun feedLinesTolerateMissingGoalAndClosedGoal() {
        assertEquals(2, TopBarInfo.feedLines("四级", 1, 2, 0, null).size)
        val off = TopBarInfo.feedLines("四级", 1, 2, 0, progress(goalWords = 0))
        assertTrue(off[1].contains("每日目标已关闭"))
    }

    @Test fun spellLinesSayBlockProgressAndNoGoalCredit() {
        val lines = TopBarInfo.spellLines(12, 40, 3, 4)
        assertEquals(3, lines.size)
        assertTrue(lines[0].contains("第 13 / 40 词"))
        assertTrue(lines[1].contains("首次拼对 3 / 4"))
        assertTrue(lines[2].contains("不计入每日目标"))
        assertEquals(listOf("这个词库没有可拼写的单词"), TopBarInfo.spellLines(0, 0, 0, 0))
    }

    @Test fun feedLinesShowRawAndWeightedReadingsInActivityMode() {
        val goal = progress().copy(
            todayDistinct = 3,
            todayGoalUnits = 12,
            todayActivity = ActivityCounts(newWords = 1, reviews = 1, practices = 1),
            activityGoalEnabled = true,
        )
        val lines = TopBarInfo.feedLines("四级", 120, 3846, 90, goal)
        assertTrue(lines[1].contains("加权 12 单位"))
        assertTrue(lines[1].contains("原始 3 词"))
    }

    @Test fun spellLinesExplainOptInGoalCreditWithoutClaimingTimeCredit() {
        val lines = TopBarInfo.spellLines(0, 10, 0, 1, spellingCountsTowardGoal = true)
        assertTrue(lines[2].contains("计入每日目标加权"))
        assertTrue(lines[2].contains("不计入有效学习时长"))
    }
}
