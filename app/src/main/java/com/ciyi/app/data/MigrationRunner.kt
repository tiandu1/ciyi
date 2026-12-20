package com.ciyi.app.data

/** T-03：把 DbHelper 的建库/升级分派挪成不依赖 Android 的纯分派单元，DbHelper 只做 exec 桥接。 */
internal object MigrationRunner {
    const val DATABASE_VERSION = 15

    fun statementsFor(version: Int): List<String> = when (version) {
        2 -> MigrationV2.CREATE_V2
        3 -> MigrationV3.CREATE_V3
        4 -> MigrationV4.CREATE_V4
        5 -> MigrationV5.CREATE_V5
        6 -> MigrationV6.CREATE_V6
        7 -> MigrationV7.CREATE_V7
        8 -> MigrationV8.CREATE_V8
        9 -> MigrationV9.CREATE_V9
        10 -> MigrationV10.CREATE_V10
        11 -> MigrationV11.CREATE_V11
        12 -> MigrationV12.CREATE_V12
        13 -> MigrationV13.CREATE_V13
        14 -> MigrationV14.CREATE_V14
        15 -> MigrationV15.CREATE_V15
        else -> emptyList()
    }

    /** 与 DbHelper.onCreate 同口径：按 V2..V15 顺序执行建表语句。 */
    fun createSchema(exec: (String) -> Unit) {
        (2..DATABASE_VERSION).forEach { version -> statementsFor(version).forEach(exec) }
    }

    /**
     * 与 DbHelper.onUpgrade 同口径：按 oldVersion < N 逐级分派；v1 起点先跑 FROM_V1。
     * beforeMigration 的异常与原先 runCatching 一样被吞掉，不阻塞升级。
     */
    @Suppress("UNUSED_PARAMETER")
    fun upgrade(
        oldVersion: Int,
        newVersion: Int = DATABASE_VERSION,
        exec: (String) -> Unit,
        beforeMigration: () -> Unit = {}
    ) {
        if (oldVersion < 2) {
            runCatching { beforeMigration() }
            MigrationV2.FROM_V1.forEach(exec)
        }
        for (version in 3..DATABASE_VERSION) {
            if (oldVersion < version) statementsFor(version).forEach(exec)
        }
    }

    fun downgrade(oldVersion: Int, newVersion: Int): Nothing =
        throw IllegalStateException("不支持数据库降级：$oldVersion -> $newVersion")
}
