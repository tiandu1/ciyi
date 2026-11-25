package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyMixTest {

    @Test
    fun default_isRecommendedOneToTwo() {
        assertEquals(MixStep.REVIEW_RECOMMENDED, StudyMix.DEFAULT)
        assertEquals(1, StudyMix.DEFAULT.newShare)
        assertEquals(2, StudyMix.DEFAULT.reviewShare)
        assertEquals(MixStep.REVIEW_RECOMMENDED, StudyMix.STEPS.single { it.recommended })
    }

    @Test
    fun fromName_fallsBackToRecommended() {
        assertEquals(MixStep.REVIEW_HEAVY, StudyMix.fromName("REVIEW_HEAVY"))
        assertEquals(StudyMix.DEFAULT, StudyMix.fromName(null))
        assertEquals(StudyMix.DEFAULT, StudyMix.fromName(""))
        assertEquals(StudyMix.DEFAULT, StudyMix.fromName("NEW_TO_ONE"))
    }

    @Test
    fun plan_defaultSplitsCapacityOneToTwo() {
        assertEquals(MixPlan(20, 40), StudyMix.plan(StudyMix.DEFAULT, 60, 500, 500))
    }

    @Test
    fun plan_remainderGoesToLargerShare() {
        // 1∶2：10 = 3 + 6 余 1，复习份额大 → 复习拿余数
        assertEquals(MixPlan(3, 7), StudyMix.plan(MixStep.REVIEW_RECOMMENDED, 10, 500, 500))
        // 3∶1：10 = 7 + 2 余 1，新词份额大 → 新词拿余数
        assertEquals(MixPlan(8, 2), StudyMix.plan(MixStep.NEW_HEAVY, 10, 500, 500))
        // 1∶1：份额相同给复习，避免同一容量下两边各算一次余数
        assertEquals(MixPlan(4, 5), StudyMix.plan(MixStep.BALANCED, 9, 500, 500))
    }

    @Test
    fun plan_extremeStepsTouchOnlyOneSide() {
        assertEquals(MixPlan(60, 0), StudyMix.plan(MixStep.NEW_ONLY, 60, 500, 500))
        assertEquals(MixPlan(0, 60), StudyMix.plan(MixStep.REVIEW_ONLY, 60, 500, 500))
    }

    @Test
    fun plan_extremeStepDoesNotBackfillFromTheOtherSide() {
        // 用户选了「只学新词」，新词只有 5 个时队列就是 5 张，不能偷偷塞复习进来。
        assertEquals(MixPlan(5, 0), StudyMix.plan(MixStep.NEW_ONLY, 60, 5, 500))
        assertEquals(MixPlan(0, 7), StudyMix.plan(MixStep.REVIEW_ONLY, 60, 500, 7))
    }

    @Test
    fun plan_shortSideIsBackfilledByTheOtherSide() {
        // 1∶2 想拿 40 张复习但只到期 5 张，剩余容量由新词补齐，总量不缩水。
        assertEquals(MixPlan(55, 5), StudyMix.plan(StudyMix.DEFAULT, 60, 500, 5))
        assertEquals(MixPlan(3, 57), StudyMix.plan(StudyMix.DEFAULT, 60, 3, 500))
    }

    @Test
    fun plan_bothSidesShortKeepsEveryAvailableCard() {
        assertEquals(MixPlan(3, 4), StudyMix.plan(StudyMix.DEFAULT, 60, 3, 4))
    }

    @Test
    fun plan_zeroOrNegativeInputsClampToZero() {
        assertEquals(MixPlan(0, 0), StudyMix.plan(StudyMix.DEFAULT, 0, 500, 500))
        assertEquals(MixPlan(0, 0), StudyMix.plan(StudyMix.DEFAULT, -5, 500, 500))
        assertEquals(MixPlan(0, 0), StudyMix.plan(StudyMix.DEFAULT, 10, -1, -1))
    }

    @Test
    fun plan_invariants_neverExceedCapacityOrAvailability() {
        for (mix in StudyMix.STEPS) {
            for (capacity in 0..40) {
                for (newAvailable in intArrayOf(0, 1, 7, 25, 1000)) {
                    for (reviewAvailable in intArrayOf(0, 2, 9, 31, 1000)) {
                        val p = StudyMix.plan(mix, capacity, newAvailable, reviewAvailable)
                        assertTrue("total ${p.total} > capacity $capacity ($mix)", p.total <= capacity)
                        assertTrue("new ${p.newCount} > available $newAvailable ($mix)", p.newCount <= newAvailable)
                        assertTrue(
                            "review ${p.reviewCount} > available $reviewAvailable ($mix)",
                            p.reviewCount <= reviewAvailable,
                        )
                        assertTrue("negative count ($mix)", p.newCount >= 0 && p.reviewCount >= 0)
                        if (mix.newShare == 0) assertEquals(0, p.newCount)
                        if (mix.reviewShare == 0) assertEquals(0, p.reviewCount)
                        // 两侧都有货且容量够时不许留空位
                        if (capacity > 0 && newAvailable >= capacity && reviewAvailable >= capacity) {
                            assertEquals(capacity, p.total)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun order_spreadsReviewsEvenly() {
        val order = StudyMix.order(MixPlan(20, 5))
        val reviewAt = order.mapIndexed { index, item -> if (item == MixItem.REVIEW) index else -1 }.filter { it >= 0 }
        assertEquals(listOf(4, 9, 14, 19, 24), reviewAt)
    }

    @Test
    fun order_keepsCountsAndStartsWithANewWord() {
        val order = StudyMix.order(MixPlan(20, 40))
        assertEquals(60, order.size)
        assertEquals(20, order.count { it == MixItem.NEW })
        assertEquals(40, order.count { it == MixItem.REVIEW })
        assertEquals(MixItem.NEW, order.first())
    }

    @Test
    fun order_singleSideOrEmpty() {
        assertEquals(listOf(MixItem.REVIEW, MixItem.REVIEW), StudyMix.order(MixPlan(0, 2)))
        assertEquals(listOf(MixItem.NEW, MixItem.NEW), StudyMix.order(MixPlan(2, 0)))
        assertEquals(emptyList<MixItem>(), StudyMix.order(MixPlan(0, 0)))
    }

    @Test
    fun order_gapBetweenReviewsNeverDiffersByMoreThanOne() {
        for (newCount in 0..30) {
            val order = StudyMix.order(MixPlan(newCount, 7))
            val reviewAt = order.mapIndexed { index, item -> if (item == MixItem.REVIEW) index else -1 }.filter { it >= 0 }
            assertEquals(7, reviewAt.size)
            val gaps = reviewAt.mapIndexed { i, index -> if (i == 0) index + 1 else index - reviewAt[i - 1] }
            assertTrue("gaps $gaps spread too wide (new=$newCount)", gaps.max() - gaps.min() <= 1)
        }
    }
}
