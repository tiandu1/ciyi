package com.ciyi.app.core

/** 搜索词处理：转义 LIKE 通配符，避免用户输入 % / _ 时误匹配全表。 */
object SearchText {

    fun normalize(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    fun escapeLike(raw: String): String =
        raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}
