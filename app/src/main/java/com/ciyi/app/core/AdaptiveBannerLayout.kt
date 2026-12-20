package com.ciyi.app.core

/**
 * 1.28.7（T11）：刷卡页「自适应建议」横幅的占位换算。
 * 横幅不再是纯浮层：实测（或动画中的）高度加上上下间隙就是 WordPage 内容顶距的增量；
 * 隐藏且动画归零时返回 0，卡片回到原顶距。
 */
object AdaptiveBannerLayout {
    /** 横幅距顶栏的间隙，与横幅容器 padding(top) 同源。 */
    const val TOP_GAP_DP = 8f
    /** 横幅底与卡片正文之间的间隙。 */
    const val CONTENT_GAP_DP = 8f

    fun slotHeight(bannerHeightDp: Float, active: Boolean): Float =
        if (!active && bannerHeightDp <= 0f) 0f
        else bannerHeightDp.coerceAtLeast(0f) + TOP_GAP_DP + CONTENT_GAP_DP
}
