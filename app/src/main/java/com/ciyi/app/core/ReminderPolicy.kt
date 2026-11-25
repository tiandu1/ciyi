package com.ciyi.app.core

/**
 * 主动提醒的唯一判定处：这个应用会不会在没有打开界面的情况下打扰用户，只看这里。
 *
 * 两级开关（[ReminderState.masterEnabled] 总开关与 [ReminderState.channelEnabled] 渠道开关）
 * 任意一级关闭，都既不排闹钟也不发通知。默认两级都是关——零主动打扰是产品口径，
 * 提高补偿强度、开启严格模式、修改每日目标都不在这里改变提醒状态。
 *
 * 开关状态有意不跨设备携带：[mergeImported] 只接受参数，不接受开关，换机后仍然默认零打扰。
 */
object ReminderPolicy {

    const val DEFAULT_HOUR = 20
    const val DEFAULT_MINUTE = 0

    /** 与 android.app.NotificationManager.IMPORTANCE_* 的取值对齐，本模块不依赖 Android。 */
    const val IMPORTANCE_LOW = 2
    const val IMPORTANCE_DEFAULT = 3
    const val IMPORTANCE_HIGH = 4

    private const val DAY_MILLIS = 24L * 60 * 60 * 1000
    private const val HOUR_MILLIS = 60L * 60 * 1000
    private const val MINUTE_MILLIS = 60L * 1000

    /** 抽屉只给这几档时刻（分钟数），用户不必面对一个空着的时间输入框。 */
    val TIME_PRESETS = listOf(480, 750, 1200, 1320)

    fun clampHour(value: Int): Int = value.coerceIn(0, 23)

    fun clampMinute(value: Int): Int = value.coerceIn(0, 59)

    fun minutesOf(hour: Int, minute: Int): Int = clampHour(hour) * 60 + clampMinute(minute)

    /** 把分钟数还原成越界已夹回的时与分。 */
    fun splitMinutes(totalMinutes: Int): Pair<Int, Int> {
        val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
        return clamped / 60 to clamped % 60
    }

    /** 是否该打扰用户：两级开关都开着才算。 */
    fun shouldNotify(state: ReminderState): Boolean = state.masterEnabled && state.channelEnabled

    /**
     * 升级迁移：总开关是 1.12 才新增的，老设备偏好里只有渠道开关。
     * 首次遇到「渠道开着、总开关还没写过」时让总开关跟随渠道，免得升级把已开的提醒静默停掉。
     * 只要总开关被写过一次，之后一律以它为准，不再回头看渠道。
     */
    fun migrateMaster(hasMasterKey: Boolean, master: Boolean, channelEnabled: Boolean): Boolean =
        if (hasMasterKey) master else channelEnabled

    /**
     * 是否该登记每日闹钟。渠道关掉却留着闹钟没有任何意义——到点只会白唤醒一次进程。
     */
    fun shouldSchedule(state: ReminderState): Boolean = shouldNotify(state)

    /**
     * 下一次触发的绝对时间（epoch 毫秒）。当天还没到点就取当天，已过点顺延到次日同一时刻。
     *
     * 时区偏移由调用方给出（本机当前偏移），不在这里读系统时区，否则无法测试跨午夜与夏令时。
     */
    fun nextTriggerAt(nowMillis: Long, hour: Int, minute: Int, zoneOffsetMillis: Long): Long {
        val localDayStart = Math.floorDiv(nowMillis + zoneOffsetMillis, DAY_MILLIS) * DAY_MILLIS
        val target = localDayStart + clampHour(hour) * HOUR_MILLIS + clampMinute(minute) * MINUTE_MILLIS - zoneOffsetMillis
        return if (target > nowMillis) target else target + DAY_MILLIS
    }

    /** 抽屉与说明文字共用的时刻显示。 */
    fun label(hour: Int, minute: Int): String =
        "${clampHour(hour).toString().padStart(2, '0')}:${clampMinute(minute).toString().padStart(2, '0')}"

    /** 表现设置到通知渠道参数的映射；渠道本身由 data 层落地，这里只定口径。 */
    fun channelSpec(sound: Boolean, vibrate: Boolean, pop: Boolean): ChannelSpec {
        val importance = when {
            pop -> IMPORTANCE_HIGH
            sound -> IMPORTANCE_DEFAULT
            else -> IMPORTANCE_LOW
        }
        return ChannelSpec(importance = importance, sound = sound, vibrate = vibrate, badge = pop)
    }

    /**
     * 恢复备份时的合并口径：时间、声音、震动、横幅这些参数跟着备份走，
     * 两级开关一律保留本机当前值——换到另一台设备后仍要用户自己把提醒打开。
     *
     * 传 null 表示备份里没有该字段，同样保留本机当前值。
     */
    fun mergeImported(
        current: ReminderState,
        hour: Int? = null,
        minute: Int? = null,
        sound: Boolean? = null,
        vibrate: Boolean? = null,
        pop: Boolean? = null,
    ): ReminderState = current.copy(
        hour = hour?.let(::clampHour) ?: current.hour,
        minute = minute?.let(::clampMinute) ?: current.minute,
        sound = sound ?: current.sound,
        vibrate = vibrate ?: current.vibrate,
        pop = pop ?: current.pop,
    )
}

/** 提醒的一次完整读数：两级开关、时刻与三种表现方式。 */
data class ReminderState(
    /** 总开关；关闭时任何主动提醒都不得发出。 */
    val masterEnabled: Boolean = false,
    /** 「每日复习提醒」这一条渠道自己的开关。 */
    val channelEnabled: Boolean = false,
    val hour: Int = ReminderPolicy.DEFAULT_HOUR,
    val minute: Int = ReminderPolicy.DEFAULT_MINUTE,
    /** 通知是否带声音。 */
    val sound: Boolean = true,
    /** 通知是否震动。 */
    val vibrate: Boolean = false,
    /** 是否在屏幕顶部弹出横幅。 */
    val pop: Boolean = false,
) {
    val notify: Boolean get() = ReminderPolicy.shouldNotify(this)
    val timeLabel: String get() = ReminderPolicy.label(hour, minute)
}

/** 表现方式落到通知渠道上的结果。 */
data class ChannelSpec(
    val importance: Int,
    val sound: Boolean,
    val vibrate: Boolean,
    val badge: Boolean,
)
