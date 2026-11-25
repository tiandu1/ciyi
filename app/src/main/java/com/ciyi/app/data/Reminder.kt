package com.ciyi.app.data

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import com.ciyi.app.MainActivity
import com.ciyi.app.R
import com.ciyi.app.core.ReminderPolicy
import com.ciyi.app.core.ReminderState
import java.util.TimeZone

/**
 * 每日本地提醒：系统 AlarmManager + 通知渠道，不联网、不引入额外依赖。
 *
 * 「要不要打扰用户」一律问 [ReminderPolicy]，这里只负责把它落到闹钟与渠道上。
 */
object Reminder {

    const val PREFS = "ciyi_prefs"
    const val KEY_MASTER = "reminder_master_enabled"
    const val KEY_ENABLED = "reminder_enabled"
    const val KEY_HOUR = "reminder_hour"
    const val KEY_MINUTE = "reminder_minute"
    const val KEY_SOUND = "reminder_sound"
    const val KEY_VIBRATE = "reminder_vibrate"
    const val KEY_POP = "reminder_pop"

    private const val CHANNEL_PREFIX = "ciyi_reminder"
    private const val ALARM_REQUEST = 7301
    private const val NOTIFY_ID = 7302
    private const val OPEN_REQUEST = 7303

    /** 闹钟、渠道与界面都只认这份读数；新增的总开关在老设备上首次按 [ReminderPolicy.migrateMaster] 继承。 */
    fun stateOf(context: Context): ReminderState {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val channel = prefs.getBoolean(KEY_ENABLED, false)
        return ReminderState(
            masterEnabled = ReminderPolicy.migrateMaster(
                hasMasterKey = prefs.contains(KEY_MASTER),
                master = prefs.getBoolean(KEY_MASTER, false),
                channelEnabled = channel,
            ),
            channelEnabled = channel,
            hour = prefs.getInt(KEY_HOUR, ReminderPolicy.DEFAULT_HOUR),
            minute = prefs.getInt(KEY_MINUTE, ReminderPolicy.DEFAULT_MINUTE),
            sound = prefs.getBoolean(KEY_SOUND, true),
            vibrate = prefs.getBoolean(KEY_VIBRATE, false),
            pop = prefs.getBoolean(KEY_POP, false),
        )
    }

    fun ensure(context: Context, state: ReminderState) {
        if (ReminderPolicy.shouldSchedule(state)) schedule(context, state) else cancel(context)
    }

    private fun schedule(context: Context, state: ReminderState) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val triggerAt = ReminderPolicy.nextTriggerAt(
            now, state.hour, state.minute, TimeZone.getDefault().getOffset(now).toLong()
        )
        ensureChannel(context, state)
        runCatching {
            alarm.setInexactRepeating(
                AlarmManager.RTC_WAKEUP, triggerAt, AlarmManager.INTERVAL_DAY, alarmIntent(context)
            )
        }
    }

    private fun cancel(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching { alarm.cancel(alarmIntent(context)) }
    }

    fun show(context: Context) {
        // 闹钟是按旧状态排下的，到点仍要重新判定，不能让旧闹钟替用户保留打扰。
        val state = stateOf(context)
        if (!ReminderPolicy.shouldNotify(state)) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val channel = ensureChannel(context, state)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val content = PendingIntent.getActivity(
            context, OPEN_REQUEST, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle("该复习了")
            .setContentText("花两分钟过一遍今天的单词")
            .setContentIntent(content)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(NOTIFY_ID, notification)
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, ALARM_REQUEST,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /**
     * 已建好的渠道改不了声音、震动与优先级，只能换一个 id 重建，因此把表现方式编进 id。
     * 换档时顺带清掉本命名空间下的旧渠道（含 1.11 之前那个不带后缀的），免得设置项在系统里越堆越多。
     */
    private fun ensureChannel(context: Context, state: ReminderState): String {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return CHANNEL_PREFIX
        val spec = ReminderPolicy.channelSpec(state.sound, state.vibrate, state.pop)
        val id = "$CHANNEL_PREFIX.${spec.importance}.${if (spec.sound) 1 else 0}.${if (spec.vibrate) 1 else 0}"
        val channel = NotificationChannel(id, "每日复习提醒", spec.importance).apply {
            description = "按设定时间提醒复习，完全离线"
            setShowBadge(spec.badge)
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            setSound(
                if (spec.sound) RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) else null,
                if (spec.sound) attributes else null,
            )
            enableVibration(spec.vibrate)
            vibrationPattern = if (spec.vibrate) longArrayOf(0, 250, 250, 250) else LongArray(0)
        }
        manager.createNotificationChannel(channel)
        manager.notificationChannels
            .filter { it.id != id && (it.id == CHANNEL_PREFIX || it.id.startsWith("$CHANNEL_PREFIX.")) }
            .forEach { manager.deleteNotificationChannel(it.id) }
        return id
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminder.show(context)
    }
}

/** 重启后 AlarmManager 的闹钟会被清空，这里按保存的偏好重排。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Reminder.ensure(context, Reminder.stateOf(context))
    }
}
