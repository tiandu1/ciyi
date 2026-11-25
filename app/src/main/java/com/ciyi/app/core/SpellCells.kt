package com.ciyi.app.core

/**
 * 拼写字母格的排布：每行几个、怎么分行、行尾要不要连字符。
 *
 * 以前用 FlowRow 自然换行——长单词只是被硬挤到下一行，看不出「这是同一个词的续写」。
 * 现在按可用宽度算出每行格数，整行水平居中，并在非末行的行尾画一个连字符表示词还没写完。
 */
object SpellCells {

    const val CELL_DP = 34f
    const val GAP_DP = 6f

    /** 一行放几个格子：按容器宽度（dp）算，至少 1 个。 */
    fun perRow(widthDp: Float): Int =
        ((widthDp + GAP_DP) / (CELL_DP + GAP_DP)).toInt().coerceAtLeast(1)

    /**
     * 各行的格数。末行允许不满；`count` 为 0 时给一行（让用户看到一个空位可输入）。
     * 行数 = 结果的长度；某行等于每行容量且后面还有行 ⇒ 该行末尾要画连字符。
     */
    fun plan(count: Int, perRow: Int): List<Int> {
        val capacity = perRow.coerceAtLeast(1)
        if (count <= 0) return listOf(1)
        val full = (count + capacity - 1) / capacity
        return List(full) { index ->
            if (index == full - 1) count - index * capacity else capacity
        }
    }

    /** 该行末尾是否需要连字符：行被填满且后面还有内容。 */
    fun needsHyphen(rowSize: Int, perRow: Int, isLastRow: Boolean): Boolean =
        !isLastRow && rowSize == perRow.coerceAtLeast(1)

    /**
     * 一共要显示多少个格子位：显示长度时按目标词长，否则按已输入长度留一个空位。
     * 与旧实现一致，只是搬进可测函数里。
     */
    fun slots(targetLength: Int, typedLength: Int, showLength: Boolean, checked: Boolean): Int =
        if (showLength || checked) maxOf(targetLength, typedLength)
        else maxOf(8, typedLength + 1)
}
