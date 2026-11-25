package com.ciyi.app.core

/**
 * 卡片横向手势的决策与翻转累计：左滑永远往一个方向转半圈，右滑往另一个方向。
 *
 * 语义（用户裁定）：左滑＝顺滑动方向翻到另一面；右滑在背面是「退回正面」，在正面是「打开抽屉」，
 * 也就是右滑一律等于「退一层」。以前左右滑都调 `flip(!isBack)`，动画也只在 0↔180 之间来回，
 * 所以左滑看起来像在往右翻——手感上像反着走。
 */
object CardGestures {

    enum class Action { NONE, FLIP_FORWARD, FLIP_BACK, OPEN_DRAWER }

    /** 手势方向 + 当前面 → 该做什么。`dx` 为横向位移（负=从右往左划）。 */
    fun swipe(dx: Float, isBack: Boolean): Action = when {
        dx == 0f -> Action.NONE
        dx < 0f -> Action.FLIP_FORWARD
        isBack -> Action.FLIP_BACK
        else -> Action.OPEN_DRAWER
    }

    /** 累计半圈数：只有真的翻面才变，开抽屉不动卡片。 */
    fun turnsAfter(turns: Int, action: Action): Int = when (action) {
        Action.FLIP_FORWARD -> turns + 1
        Action.FLIP_BACK -> turns - 1
        else -> turns
    }

    /** 该显示哪一面：半圈数的奇偶。 */
    fun showsBack(turns: Int): Boolean = Math.floorMod(turns, 2) == 1

    /**
     * 外部（轻点选档位）改了背面状态时的对齐：奇偶不符就往前补半圈，
     * 已经相符则原样——保证手势改过的圈数不会被抹平。
     */
    fun realign(turns: Int, back: Boolean): Int = if (showsBack(turns) == back) turns else turns + 1
}
