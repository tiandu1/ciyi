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

    @Test fun shortOrLandscapeViewportsUseCompactBanner() {
        // 横屏 2340×1080（约 851×393dp）与短屏 1080×860（约 393×313dp）都要紧凑。
        assertEquals(true, AdaptiveBannerLayout.shouldUseCompact(851f, 393f))
        assertEquals(true, AdaptiveBannerLayout.shouldUseCompact(393f, 313f))
        assertEquals(true, AdaptiveBannerLayout.shouldUseCompact(393f, 479f))
        // 常规竖屏保持完整横幅。
        assertEquals(false, AdaptiveBannerLayout.shouldUseCompact(393f, 850f))
        assertEquals(false, AdaptiveBannerLayout.shouldUseCompact(393f, 480f))
    }

    @Test fun capLeavesCardContentMinimumBudget() {
        // 横屏 393dp 高、顶栏 124dp、底栏 72dp → 上限 101dp（仍有 96dp 卡片预算）。
        assertEquals(101f, AdaptiveBannerLayout.maxSlotHeight(393f, 124f, 72f), 0.001f)
        // 短屏 313dp 高、顶栏 78dp、底栏 48dp → 上限 91dp。
        assertEquals(91f, AdaptiveBannerLayout.maxSlotHeight(313f, 78f, 48f), 0.001f)
        // 极端挤压时钳到 0，不产出负占位。
        assertEquals(0f, AdaptiveBannerLayout.maxSlotHeight(150f, 100f, 80f), 0.001f)
    }

    @Test fun slotHeightIsCappedByMaxSlot() {
        // 完整横幅 152dp + 间隙 16dp = 168dp，在横屏上限 96dp 下被钳到 96dp。
        assertEquals(96f, AdaptiveBannerLayout.slotHeight(152f, active = true, maxSlotDp = 96f), 0.001f)
        assertEquals(0f, AdaptiveBannerLayout.slotHeight(60f, active = true, maxSlotDp = -5f), 0.001f)
        // 低于上限时不受影响。
        assertEquals(76f, AdaptiveBannerLayout.slotHeight(60f, active = true, maxSlotDp = 96f), 0.001f)
        // 未激活且高度归零时仍返回 0。
        assertEquals(0f, AdaptiveBannerLayout.slotHeight(0f, active = false, maxSlotDp = 96f), 0.001f)
    }

    @Test fun tightFaceDetectsShortViewportWithCompactBanner() {
        // F-86-1：短屏 313dp 高 + 顶栏 78.5 + 底栏 66 + 紧凑横幅 64 - 保守 48 = 56.5 < 160 → 极矮态。
        assertEquals(true, AdaptiveBannerLayout.isTightFace(313f, 78.5f, 66f, 64f))
        assertEquals(true, AdaptiveBannerLayout.isTightFace(313f, 78.5f, 66f, 0f))
        // 常规竖屏（850dp 高，带完整横幅）不进入极矮态。
        assertEquals(false, AdaptiveBannerLayout.isTightFace(850f, 90f, 66f, 168f))
        assertEquals(false, AdaptiveBannerLayout.isTightFace(640f, 90f, 66f, 76f))
    }

    @Test fun compactSingleLineBannerFitsShortScreenCapWithoutClipping() {
        // F-86-2：短屏上限 72.5dp；紧凑单行无垂直内边距 + 48dp 按钮 = 高 48dp、slot 64dp ≤ 上限，不再裁半行。
        val cap = AdaptiveBannerLayout.maxSlotHeight(313f, 78.5f, 66f)
        assertEquals(72.5f, cap, 0.001f)
        assertEquals(64f, AdaptiveBannerLayout.slotHeight(48f, active = true, maxSlotDp = cap), 0.001f)
        // 旧的“两行说明 + 6dp 上下内边距”自然高约 60dp（slot 76dp）超过上限，会被裁切——测试固化修复动因。
        assertEquals(72.5f, AdaptiveBannerLayout.slotHeight(60f, active = true, maxSlotDp = cap), 0.001f)
    }
}
