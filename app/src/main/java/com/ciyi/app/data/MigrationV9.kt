package com.ciyi.app.data

/**
 * v9：给学习事件补一列活跃时长。可空且无默认值——1.13 之前的事件一律是 NULL（未记录），
 * 不填 0，免得把「以前没测过」显示成「以前没花时间」。
 */
object MigrationV9 {
    val CREATE_V9 = listOf(
        "ALTER TABLE learning_events ADD COLUMN duration_ms INTEGER"
    )
}