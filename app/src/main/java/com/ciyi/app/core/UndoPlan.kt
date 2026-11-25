package com.ciyi.app.core

/**
 * 撤销该做什么：栈顶凭据指向的那条记录，最近一次动作是「改判」就只回到改判前的档位，
 * 只有首次评分才被整条撤销。
 *
 * 判据只看审计痕迹的尾条目，不额外存状态：尾条目是一次改判（有 from→to 且没有 action）就说明
 * 那条记录还欠着一次「撤回更正」；尾巴是撤销/回档动作或根本没有痕迹，才把整条记录撤掉。
 * 这样「撤销」始终对应最近一次写入，改判之后点撤销不会把原来的学习历史一起抹掉。
 */
object UndoPlan {

    /** 审计尾条目里那次改判：回到哪一档、当时这条记录是否已撤销。 */
    data class Correction(val grade: Int, val wasRevoked: Boolean)

    /**
     * restoredGrade 为 null 表示整条撤销（记录变成已撤销）；
     * 非 null 表示只回档到那一档，revokedAfter 沿用改判前的撤销位。
     */
    data class Step(val restoredGrade: Int?, val revokedAfter: Boolean)

    fun step(last: Correction?): Step =
        if (last == null) Step(null, true) else Step(last.grade, last.wasRevoked)
}
