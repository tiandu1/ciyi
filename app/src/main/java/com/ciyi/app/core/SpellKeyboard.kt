package com.ciyi.app.core

/**
 * 应用内拼写键盘：固定标准 QWERTY 三行 10/9/7（26 键），只出小写字母、空格、连字符、单引号与句点。
 *
 * 存在的理由：系统输入法会弹英文候选条，把答案（正确拼写）直接提示给用户，练习就废了；
 * 这一点在输入法设置里关自动纠错也压不住（各家输入法行为不同）。所以拼写页默认用自己的键盘，
 * 需要的人可以在「拼写」段切回系统键盘。
 */
object SpellKeyboard {

    val ROWS = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m")
    )

    /** 26 个键，顺序固定、不重复。 */
    val KEYS: List<String> = ROWS.flatten()

    /**
     * 按键是否合法：单个小写字母、空格（词组类）、连字符（by-product、CD-ROM 等）、
     * 单引号 / 弯引号 U+2019（o'clock、o’clock）或句点（Mr.）。
     * 弯引号由 [SpellCheck.normalize] 归一到 ASCII 单引号后参与判定。
     */
    fun accepts(key: String): Boolean =
        key.length == 1 && (
            key[0] in 'a'..'z' || key[0] == ' ' || key[0] == '-' ||
                key[0] == '\'' || key[0] == '\u2019' || key[0] == '.'
            )

    /**
     * 在已有输入后追加一个键。非法输入原样返回；
     * 显示长度时按目标词长封顶，隐藏长度时不设上限（与格子位口径一致）。
     */
    fun append(input: String, key: String, maxLength: Int): String =
        if (!accepts(key) || input.length >= maxLength.coerceAtLeast(0)) input else input + key

    /** 传给 append 的上限：只有「显示单词长度」才按词长封顶。 */
    fun cap(showLength: Boolean, targetLength: Int): Int =
        if (showLength) targetLength else Int.MAX_VALUE

    /** 退格：空串不退。 */
    fun backspace(input: String): String = if (input.isEmpty()) input else input.dropLast(1)
}
