package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveEngineTest {

    private fun metrics(
        accuracy: Double = 0.85, lapse: Double = 0.1, backlog: Int = 10,
        avgDone: Int = 20, signal: Boolean = true, newLimit: Int = 20, reviewLimit: Int = 50,
        leech: Int = 0, learned: Int = 0
    ) = LearningMetrics(accuracy, lapse, backlog, avgDone, signal, newLimit, reviewLimit, leech, learned)

    @Test fun highLeechRatioPausesNewWords() {
        // 已学 200、难词 60（30% > 25%）、正确率尚可、积压很轻 → 触发弱词规则，建议暂停新词。
        val s = AdaptiveEngine.suggest(metrics(accuracy = 0.85, backlog = 5, newLimit = 20, leech = 60, learned = 200))
        assertNotNull(s)
        assertEquals(0, s!!.proposedNewLimit)
        assertNull(s.proposedReviewLimit)
        assertTrue(s.reason.contains("难词"))
    }

    @Test fun leechRuleSkippedWhenLearnedTooFew() {
        // 难词占比高但已学词不足 50 → 不触发弱词规则（样本太少）。
        val s = AdaptiveEngine.suggest(metrics(accuracy = 0.85, backlog = 5, newLimit = 20, leech = 20, learned = 40))
        assertNull(s)
    }

    @Test fun leechRuleSkippedWhenRatioBelowThreshold() {
        // 已学 200、难词 40（20% < 25%）→ 不触发。
        assertNull(AdaptiveEngine.suggest(metrics(accuracy = 0.85, backlog = 5, newLimit = 20, leech = 40, learned = 200)))
    }

    @Test fun leechRuleSkippedWhenNewAlreadyZero() {
        // 新词已暂停（0）→ 弱词规则不产出（无法再降）。
        assertNull(AdaptiveEngine.suggest(metrics(accuracy = 0.85, backlog = 5, newLimit = 0, leech = 60, learned = 200)))
    }

    @Test fun backlogRuleTakesPrecedenceOverLeech() {
        // 同时满足积压与弱词：积压规则先返回（提复习）。
        val s = AdaptiveEngine.suggest(metrics(backlog = 1000, newLimit = 20, reviewLimit = 50, leech = 60, learned = 200))
        assertNotNull(s)
        assertEquals(ceilDiv(1000, 7), s!!.proposedReviewLimit) // 走积压规则
    }

    @Test fun noSignalReturnsNull() {
        assertNull(AdaptiveEngine.suggest(metrics(signal = false, backlog = 9999, accuracy = 0.1)))
    }

    @Test fun balancedReturnsNoSuggestion() {
        // 正确率 0.85、积压 10、复习上限 50 → 积压 <1 天，不触发任何规则。
        assertNull(AdaptiveEngine.suggest(metrics()))
    }

    @Test fun zeroBacklogNeverTriggersBacklogRuleEvenWithUnlimitedReview() {
        // 积压 0 且复习不限、日均完成 0：不得误报「要几十亿天清完」，应走正确率规则。
        val s = AdaptiveEngine.suggest(metrics(accuracy = 0.6, backlog = 0, avgDone = 0, newLimit = 20, reviewLimit = 0))
        assertNotNull(s)
        assertEquals(10, s!!.proposedNewLimit) // 低正确率降新词
        assertTrue(!s.reason.contains("积压"))
    }

    @Test fun highBacklogLowersNewAndRaisesReview() {
        // 积压 1000、复习上限 50 → 20 天 > 7 → 触发积压规则。
        val s = AdaptiveEngine.suggest(metrics(backlog = 1000, newLimit = 20, reviewLimit = 50))
        assertNotNull(s)
        assertEquals(10, s!!.proposedNewLimit)              // 新词减半
        assertEquals(ceilDiv(1000, 7), s.proposedReviewLimit) // 复习提到 ~7 天清完
        assertTrue(s.reason.contains("积压"))
    }

    @Test fun highBacklogWithUnlimitedReviewKeepsReviewUnlimited() {
        // reviewLimit=0（不限）时不擅自设上限：该项无变化 → null。
        val s = AdaptiveEngine.suggest(metrics(backlog = 1000, newLimit = 20, reviewLimit = 0))
        assertNotNull(s)
        assertNull(s!!.proposedReviewLimit) // 保持不限，不擅自设值
        assertEquals(10, s.proposedNewLimit)
    }

    @Test fun lowAccuracyLowersNew() {
        // 正确率 0.6、积压很轻 → 触发降新词。
        val s = AdaptiveEngine.suggest(metrics(accuracy = 0.6, backlog = 5, newLimit = 20, reviewLimit = 100))
        assertNotNull(s)
        assertEquals(10, s!!.proposedNewLimit)
        assertNull(s.proposedReviewLimit)
        assertTrue(s.reason.contains("正确率"))
    }

    @Test fun highLapseLowersNew() {
        val s = AdaptiveEngine.suggest(metrics(accuracy = 0.85, lapse = 0.4, backlog = 5, newLimit = 20, reviewLimit = 100))
        assertNotNull(s)
        assertEquals(10, s!!.proposedNewLimit)
    }

    @Test fun lowAccuracyWithUnlimitedNewReturnsNull() {
        // 新词已不限（0），无法再降，且不触发积压 → 无建议。
        assertNull(AdaptiveEngine.suggest(metrics(accuracy = 0.5, backlog = 5, newLimit = 0, reviewLimit = 100)))
    }

    @Test fun easyAndConsistentRaisesNewSmallStep() {
        // 正确率 0.95、积压很轻、日均完成 >= 新词上限 → 小幅加新词。
        val s = AdaptiveEngine.suggest(metrics(accuracy = 0.95, lapse = 0.05, backlog = 5, avgDone = 20, newLimit = 20, reviewLimit = 100))
        assertNotNull(s)
        assertEquals(25, s!!.proposedNewLimit) // 20 + max(2, 5) = 25
        assertEquals(SuggestionConfidence.LOW, s.confidence)
    }

    @Test fun raiseNewCappedAt200() {
        val s = AdaptiveEngine.suggest(metrics(accuracy = 0.95, lapse = 0.05, backlog = 5, avgDone = 200, newLimit = 200, reviewLimit = 1000))
        // 已在 200 上限，newLimit 不变 → 返回 null（无变化）
        assertNull(s)
    }

    @Test fun suggestionIsNoOpWhenProposedEqualsCurrent() {
        val s = QueueSuggestion(proposedNewLimit = 20, proposedReviewLimit = null, reason = "x", confidence = SuggestionConfidence.LOW)
        assertTrue(s.isNoOp(currentNew = 20, currentReview = 50))
        assertTrue(!s.isNoOp(currentNew = 10, currentReview = 50))
    }

    private fun ceilDiv(a: Int, b: Int) = kotlin.math.ceil(a.toDouble() / b).toInt()
}
