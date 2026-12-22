package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        // F-86-1：实际量测 1080×860/900/760（宽>高，走横屏分支）：topInset=顶栏 78.5+横幅 64=142.5，nav 48。
        assertEquals(true, AdaptiveBannerLayout.isTightFace(312.7f, 142.5f, 66f, 48f))
        assertEquals(true, AdaptiveBannerLayout.isTightFace(327.3f, 142.5f, 72f, 48f))
        assertEquals(true, AdaptiveBannerLayout.isTightFace(276.4f, 142.5f, 66f, 48f))
        // 正常横屏 2340×1080（393dp 高，nav 在侧边=0）不进入极矮态：132.3 >= 120。
        assertEquals(false, AdaptiveBannerLayout.isTightFace(392.7f, 188.4f, 72f, 0f))
        // 常规竖屏（850dp 高、完整横幅 168dp）不进入极矮态。
        assertEquals(false, AdaptiveBannerLayout.isTightFace(850f, 258f, 66f, 48f))
        // 860 去横幅（shortViewport=true，topGap=0，baseBottom=44）：142.2 >= 120 → 保持原布局且词头 113px 可读。
        assertEquals(false, AdaptiveBannerLayout.isTightFace(312.7f, 78.5f, 44f, 48f))
    }

    @Test fun removingBannerStillUsesTightFaceAt900And760ToKeepWordReadable() {
        // F-88-1：去横幅（bannerInset=0）时 900/760 可用高度落入临界区（112.8/105.9dp）：
        // 必须仍命中 tightFace（预算 120dp），否则落横屏非 tight 固定档位行把正文压成 46/27px。
        assertEquals(true, AdaptiveBannerLayout.isTightFace(327.3f, 78.5f + 16f, 72f, 48f)) // 900: 112.8 < 120
        assertEquals(true, AdaptiveBannerLayout.isTightFace(276.4f, 78.5f, 44f, 48f)) // 760: 105.9 < 120
        // 正常横屏 2340×1080 + 横幅可用约 132.4dp（实测 Row 199px + 档位 132 + 间距 33 = 364px=132.4dp）不误伤。
        assertEquals(false, AdaptiveBannerLayout.isTightFace(392.7f, 188.4f, 72f, 0f))
        // tight 命中后底栏按紧凑 32dp 记账，900/760 实际背面视口仍容得下紧凑词头（约 41dp）。
        val cases = listOf(Triple(327.3f, 94.5f, 72f), Triple(276.4f, 78.5f, 44f))
        for ((height, topInset, baseBottom) in cases) {
            assertEquals(true, AdaptiveBannerLayout.isTightFace(height, topInset, baseBottom, 48f))
            val actual = height - topInset - 32f - 48f
            assertTrue("$height dp 去横幅后背面视口不足：$actual", actual >= 48f)
        }
    }

    @Test fun compactChromeAndTightBackLeaveReadableViewport() {
        // F-86-1：视口高 <360dp 启用紧凑底栏（约 34dp）；tight 下取消横屏 44/72dp 保底。
        assertEquals(true, AdaptiveBannerLayout.shouldCompactChrome(276.4f))
        assertEquals(true, AdaptiveBannerLayout.shouldCompactChrome(312.7f))
        assertEquals(true, AdaptiveBannerLayout.shouldCompactChrome(327.3f))
        assertEquals(false, AdaptiveBannerLayout.shouldCompactChrome(392.7f))
        assertEquals(false, AdaptiveBannerLayout.shouldCompactChrome(850f))
        assertEquals(false, AdaptiveBannerLayout.shouldCompactChrome(0f))
        val compactBottom = 34f
        for (height in listOf(276.4f, 312.7f, 327.3f)) {
            val topInset = 78.5f + 64f
            val navInset = 48f
            // tight 判定用横屏保底底栏（860/760:66dp；900:72dp）计算，与 FeedScreen 真实调用一致。
            val baseBottom = if (height > 320f) 72f else 66f
            assertTrue(
                "极矮视口 $height dp 应命中 tightFace",
                AdaptiveBannerLayout.isTightFace(height, topInset, baseBottom, navInset)
            )
            val available = height - topInset - compactBottom - navInset
            // 背面紧凑词头约 41dp；可用高度必须容得下完整词头（首屏可见），且远大于 0（不再是 0/13px 细条）。
            assertTrue("极矮视口 $height dp 背面可用高度不足：$available", available >= 48f)
        }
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
