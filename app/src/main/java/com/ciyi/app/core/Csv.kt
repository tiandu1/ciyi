package com.ciyi.app.core

/** RFC 4180 风格的最小 CSV 写出：仅在必要时加引号，内部引号双写。 */
object Csv {

    fun escape(cell: String): String {
        val needsQuote = cell.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuote) "\"" + cell.replace("\"", "\"\"") + "\"" else cell
    }

    fun row(cells: List<String>): String = cells.joinToString(",") { escape(it) }
}
