package com.ciyi.app.core

import java.util.Locale

/** 拼写练习的本地判定：只比较归一化后的字符串，不联网、不做模糊匹配。 */
object SpellCheck {

    /**
     * 归一化口径：去首尾空白、转小写、空白折叠为单个空格；
     * 弯引号 U+2019（’）与 U+2018（‘）折叠为 ASCII 单引号（词库内置数据无撇号，自定义/导入词可能带弯引号）。
     */
    fun normalize(input: String): String =
        input.trim().lowercase(Locale.US)
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .replace(Regex("\\s+"), " ")

    fun isCorrect(input: String, target: String): Boolean =
        target.isNotBlank() && normalize(input) == normalize(target)
}
