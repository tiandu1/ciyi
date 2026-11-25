package com.ciyi.app.core

import java.util.Locale

/** 拼写练习的本地判定：只比较归一化后的字符串，不联网、不做模糊匹配。 */
object SpellCheck {

    fun normalize(input: String): String =
        input.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

    fun isCorrect(input: String, target: String): Boolean =
        target.isNotBlank() && normalize(input) == normalize(target)
}
