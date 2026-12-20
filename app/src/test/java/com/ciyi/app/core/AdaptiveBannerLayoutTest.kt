package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveBannerLayoutTest {
    @Test fun hiddenBannerWithZeroHeightReservesNoSlot() {
        assertEquals(0f, AdaptiveBannerLayout.slotHeight(0f, active = false), 0.001f)
        assertEquals(0f, AdaptiveBannerLayout.slotHeight(-12f, active = false), 0.001f)
    }

    @Test fun appearingBannerReservesItsGapsBeforeTheFirstMeasure() {
        assertEquals(
            AdaptiveBannerLayout.TOP_GAP_DP + AdaptiveBannerLayout.CONTENT_GAP_DP,
            AdaptiveBannerLayout.slotHeight(0f, active = true),
            0.001f
        )
    }

    @Test fun slotTracksMeasuredAndAnimatingHeightWithBothGaps() {
        assertEquals(85f + 8f + 8f, AdaptiveBannerLayout.slotHeight(85f, active = true), 0.001f)
        assertEquals(40f + 8f + 8f, AdaptiveBannerLayout.slotHeight(40f, active = false), 0.001f)
        assertEquals(
            AdaptiveBannerLayout.TOP_GAP_DP + AdaptiveBannerLayout.CONTENT_GAP_DP,
            AdaptiveBannerLayout.slotHeight(-16f, active = true),
            0.001f
        )
    }

    @Test fun slotGrowsAndShrinksInLockstepWithTheBannerHeight() {
        val gaps = AdaptiveBannerLayout.TOP_GAP_DP + AdaptiveBannerLayout.CONTENT_GAP_DP
        assertEquals(16f, gaps, 0f)
        for (height in listOf(0f, 4f, 16f, 60f, 96f)) {
            assertEquals(height, AdaptiveBannerLayout.slotHeight(height, active = true) - gaps, 0.001f)
        }
    }
}
