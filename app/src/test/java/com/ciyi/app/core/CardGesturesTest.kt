package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 卡片横向手势的语义与翻转累计（左滑跟手翻面、右滑退一层）。 */
class CardGesturesTest {

    @Test fun leftSwipeAlwaysFlipsInItsOwnDirection() {
        assertEquals(CardGestures.Action.FLIP_FORWARD, CardGestures.swipe(-120f, isBack = false))
        assertEquals(CardGestures.Action.FLIP_FORWARD, CardGestures.swipe(-120f, isBack = true))
    }

    @Test fun rightSwipeStepsBackOneLayer() {
        // 背面右滑＝退回正面；正面右滑＝打开抽屉（卡片不翻）。
        assertEquals(CardGestures.Action.FLIP_BACK, CardGestures.swipe(120f, isBack = true))
        assertEquals(CardGestures.Action.OPEN_DRAWER, CardGestures.swipe(120f, isBack = false))
    }

    @Test fun turnsOnlyChangeOnActualFlips() {
        assertEquals(1, CardGestures.turnsAfter(0, CardGestures.Action.FLIP_FORWARD))
        assertEquals(-1, CardGestures.turnsAfter(0, CardGestures.Action.FLIP_BACK))
        assertEquals(4, CardGestures.turnsAfter(4, CardGestures.Action.OPEN_DRAWER))
        assertEquals(4, CardGestures.turnsAfter(4, CardGestures.Action.NONE))
    }

    @Test fun parityDrivesWhichFaceAndSurvivesNegativeTurns() {
        assertFalse(CardGestures.showsBack(0))
        assertTrue(CardGestures.showsBack(1))
        assertFalse(CardGestures.showsBack(2))
        // 右滑退回正面会走负数圈，奇偶判断不能翻车。
        assertTrue(CardGestures.showsBack(-1))
        assertFalse(CardGestures.showsBack(-2))
    }

    @Test fun repeatedGesturesReturnToTheSameFace() {
        var turns = 0
        repeat(6) {
            turns = CardGestures.turnsAfter(turns, CardGestures.swipe(-120f, CardGestures.showsBack(turns)))
        }
        assertFalse(CardGestures.showsBack(turns))
        assertEquals(0, turns % 2)
    }

    @Test fun realignOnlyTurnsWhenParityDisagrees() {
        assertEquals(0, CardGestures.realign(0, back = false))
        assertEquals(1, CardGestures.realign(1, back = true))
        assertEquals(1, CardGestures.realign(0, back = true))
        assertEquals(2, CardGestures.realign(1, back = false))
    }
}
