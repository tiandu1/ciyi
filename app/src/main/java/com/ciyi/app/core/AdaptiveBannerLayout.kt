package com.ciyi.app.core

/**
 * 1.28.7（T11）：刷卡页「自适应建议」横幅的占位换算。
 * 横幅不再是纯浮层：实测（或动画中的）高度加上上下间隙就是 WordPage 内容顶距的增量；
 * 隐藏且动画归零时返回 0，卡片回到原顶距。
 *
 * R1-b 86（R1-UI-01/02）：矮视口/横屏改用紧凑单行横幅，并给占位高度设上限，
 * 保证卡片内容至少留 [MIN_CARD_CONTENT_DP]，不再被横幅压成细条或零高度。
 */
object AdaptiveBannerLayout {
    /** 横幅距顶栏的间隙，与横幅容器 padding(top) 同源。 */
    const val TOP_GAP_DP = 8f
    /** 横幅底与卡片正文之间的间隙。 */
    const val CONTENT_GAP_DP = 8f
    /** 低于该视口高度（dp）或横屏（宽 > 高）时使用紧凑单行横幅。 */
    const val COMPACT_VIEWPORT_HEIGHT_DP = 480f
    /** 横幅占位后卡片正文至少保留的预算高度（dp）。 */
    const val MIN_CARD_CONTENT_DP = 96f
    /**
     * 极矮视口判定：扣除顶/底/系统栏占位后可用卡片高度低于该值（dp）时，背面内容与档位收进同一滚动列。
     * F-88-1：120dp 覆盖 900/760 去横幅后的临界可用高度（112.8/105.9dp），同时不误伤 860 去横幅（142.2dp）
     * 与正常横屏 2340×1080 带横幅（实测可用约 132.4dp）。
     */
    const val TIGHT_FACE_BUDGET_DP = 120f
    /** 极矮视口判定时保守预留的底部系统栏高度（dp），调用方未传实测 nav inset 时使用。 */
    const val NAV_INSET_CONSERVATIVE_DP = 48f
    /** 视口高度低于该值（dp）时底栏用紧凑内边距，为卡片释放纵向空间（F-86-1）。 */
    const val COMPACT_CHROME_HEIGHT_DP = 360f

    fun shouldUseCompact(viewportWidthDp: Float, viewportHeightDp: Float): Boolean =
        viewportWidthDp > viewportHeightDp || viewportHeightDp < COMPACT_VIEWPORT_HEIGHT_DP

    /** F-86-1：矮视口（含 wm size 1080×860/900/760 的横屏分支）+ 横幅时，背面固定档位行会把正文区压成 0。 */
    fun shouldCompactChrome(viewportHeightDp: Float): Boolean =
        viewportHeightDp > 0f && viewportHeightDp < COMPACT_CHROME_HEIGHT_DP

    /** 极矮判定：viewportHeight - (顶栏+横幅+顶留白) - 底栏占位 - 实际/保守 nav inset < 120dp。 */
    fun isTightFace(
        viewportHeightDp: Float,
        topInsetDp: Float,
        bottomInsetDp: Float,
        navInsetDp: Float = NAV_INSET_CONSERVATIVE_DP
    ): Boolean =
        (viewportHeightDp - topInsetDp - bottomInsetDp - navInsetDp) < TIGHT_FACE_BUDGET_DP

    /** 占位上限：视口高 - 顶栏 - 底栏 - 卡片正文保底高度，钳到 ≥0。 */
    fun maxSlotHeight(viewportHeightDp: Float, headerHeightDp: Float, bottomBarHeightDp: Float): Float =
        (viewportHeightDp - headerHeightDp - bottomBarHeightDp - MIN_CARD_CONTENT_DP).coerceAtLeast(0f)

    fun slotHeight(
        bannerHeightDp: Float,
        active: Boolean,
        maxSlotDp: Float = Float.POSITIVE_INFINITY
    ): Float {
        if (!active && bannerHeightDp <= 0f) return 0f
        val raw = bannerHeightDp.coerceAtLeast(0f) + TOP_GAP_DP + CONTENT_GAP_DP
        return raw.coerceAtMost(maxSlotDp.coerceAtLeast(0f))
    }
}
