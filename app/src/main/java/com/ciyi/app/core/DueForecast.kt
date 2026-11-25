package com.ciyi.app.core

/**
 * 到期时间戳按本地日历日分桶的纯逻辑：早于第一天的（含逾期）计入第一桶，
 * 晚于 horizonEnd 的不计入任何桶。
 */
object DueForecast {

    /** 从 [todayStart]（本地零点）起连续 [days] 天的零点时间戳。 */
    fun dayStarts(todayStart: Long, days: Int): List<Long> {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = todayStart
        return List(days) {
            val v = cal.timeInMillis
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            v
        }
    }

    fun counts(dayStarts: List<Long>, horizonEnd: Long, dueAt: List<Long>): List<Int> {
        require(dayStarts.isNotEmpty()) { "dayStarts 不能为空" }
        val out = IntArray(dayStarts.size)
        for (t in dueAt) {
            if (t >= horizonEnd) continue
            var i = dayStarts.size - 1
            while (i > 0 && dayStarts[i] > t) i--
            out[i]++
        }
        return out.toList()
    }
}
