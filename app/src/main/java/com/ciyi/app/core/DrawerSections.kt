package com.ciyi.app.core

/**
 * 抽屉分组的展开状态：哪些段是开的、怎么编解码、怎么切换。
 *
 * 抽屉太长要滚动才够到下面的设置，所以每段都能单独收起；展开状态记在本机偏好里
 * （不进备份——它是界面习惯，不是学习数据），首次进入只展开「词库」，因为那是导航入口。
 */
object DrawerSections {

    val TITLES = listOf("词库", "学习工具", "外观", "卡片字段", "学习", "拼写",
        "每日目标", "个人挑战", "提醒", "发音")

    const val DEFAULT_OPEN = "词库"

    /** 存进偏好的字符串：按固定段序拼接，便于跨设备比对与 diff。 */
    fun encode(expanded: Set<String>): String = TITLES.filter { expanded.contains(it) }.joinToString(",")

    /**
     * 读偏好：没存过（null）才用默认；存过但为空串表示用户把所有段都收起了，
     * 这两种情况不能混为一谈。未知段名（改名或降级）直接丢掉，不让脏数据把抽屉搞坏。
     */
    fun decode(stored: String?): Set<String> {
        if (stored == null) return setOf(DEFAULT_OPEN)
        return stored.split(',').map { it.trim() }.filter { it.isNotEmpty() && TITLES.contains(it) }.toSet()
    }

    fun toggled(expanded: Set<String>, title: String): Set<String> =
        if (!TITLES.contains(title)) expanded
        else if (expanded.contains(title)) expanded - title else expanded + title
}
