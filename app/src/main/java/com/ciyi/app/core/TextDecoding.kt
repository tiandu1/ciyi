package com.ciyi.app.core

object TextDecoding {

    /**
     * UTF-8 优先；出现替换符时回退 GBK（兼容 Excel 导出的中文 CSV）。
     * 两种编码都去掉开头的 BOM。
     */
    fun decode(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        if (!utf8.contains('\uFFFD')) return utf8.removePrefix("\uFEFF")
        return runCatching { String(bytes, charset("GBK")) }
            .getOrDefault(utf8)
            .removePrefix("\uFEFF")
    }
}
