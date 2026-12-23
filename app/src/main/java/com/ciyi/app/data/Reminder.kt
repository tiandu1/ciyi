package com.ciyi.app.data

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import com.ciyi.app.MainActivity
import com.ciyi.app.R
import com.ciyi.app.core.Backlog
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderOccurrence
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.ReminderPolicy
import com.ciyi.app.core.ReminderSchedule
import com.ciyi.app.core.StudyTime
import org.json.JSONObject
import java.util.TimeZone

/** 本地提醒只负责排程与投递；是否打扰由 ReminderPlan/ReminderSchedule 决定。 */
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
    private const val INEXACT_WINDOW_MILLIS = 10 * 60 * 1000L
    private const val NOTIFY_ID_BASE = 7302
    private const val OPEN_REQUEST = 7303
    private const val SNOOZE_REQUEST_BASE = 7400
    private const val SCHEDULED_AT_KEY = "reminder_scheduled_at"
    private const val PENDING_SNOOZE_KEY = "reminder_pending_snooze"
    private const val ACTION_ALARM = "com.ciyi.app.action.REMINDER_ALARM"
    private const val ACTION_SNOOZE = "com.ciyi.app.action.REMINDER_SNOOZE"
    private const val EXTRA_KIND = "kind"
    private const val EXTRA_OCCURRENCE_AT = "occurrenceAt"
    private const val EXTRA_TRIGGER_AT = "triggerAt"
    private val lock = Any()

    fun planOf(context: Context): ReminderPlan {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return LocalSettingsStore.read(prefs).reminders
    }

    fun ensure(context: Context, plan: ReminderPlan, preserveSnooze: Boolean = true) = synchronized(lock) {
        val normalized = plan.normalized()
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        val offsetAt: (Long) -> Long = { at -> zone.getOffset(at).toLong() }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val scheduledAt = prefs.getLong(SCHEDULED_AT_KEY, -1L)
        if (normalized.enabled && ReminderSchedule.inDeliveryWindow(scheduledAt, now)) {
            try {
                consumeScheduled(context, normalized, scheduledAt, now)
            } catch (e: Exception) {
                Log.e(TAG, "补投到期提醒失败", e)
            }
        }
        val pending = if (preserveSnooze) {
            decodeSnooze(prefs.getString(PENDING_SNOOZE_KEY, null))
        } else {
            null
        }
        val snoozeTrigger = pending
            ?.takeIf {
                normalized.enabled && normalized.ruleFor(it.kind).enabled &&
                    now <= it.triggerAtMillis + ReminderSchedule.DELIVERY_WINDOW_MILLIS
            }
            ?.triggerAtMillis
            ?.coerceAtLeast(now)
        val normalTrigger = ReminderSchedule.nextTriggerAt(normalized, now, zoneOffsetAt = offsetAt)
        val triggerAt = listOfNotNull(normalTrigger, snoozeTrigger).minOrNull()
        if (triggerAt == null) {
            cancel(context)
            return@synchronized
        }
        ensureChannel(context, normalized)
        context.getSystemService(AlarmManager::class.java)?.let { alarm ->
            runCatching { alarm.cancel(legacyAlarmIntent(context)) }
        }
        scheduleAt(context, triggerAt, if (snoozeTrigger != null) pending else null)
    }

    private fun scheduleAt(context: Context, triggerAt: Long, snooze: PendingSnooze?) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val persisted = prefs.edit()
            .putLong(SCHEDULED_AT_KEY, triggerAt)
            .apply {
                if (snooze == null) remove(PENDING_SNOOZE_KEY)
                else putString(PENDING_SNOOZE_KEY, encodeSnooze(snooze))
            }
            .commit()
        // T8-3：持久化失败不设置闹钟，内存态与磁盘保持一致，由下次 ensure 自愈。
        if (!persisted) {
            Log.w(TAG, "提醒排程写入失败，跳过本次闹钟设置")
            return
        }
        runCatching { alarm.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, INEXACT_WINDOW_MILLIS, alarmIntent(context)) }
    }

    private fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.let { alarm ->
            runCatching { alarm.cancel(alarmIntent(context)) }
            runCatching { alarm.cancel(legacyAlarmIntent(context)) }
        }
        val cleared = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(SCHEDULED_AT_KEY)
            .remove(PENDING_SNOOZE_KEY)
            .commit()
        if (!cleared) Log.w(TAG, "提醒取消写入失败，排程记录可能残留")
    }

    internal fun handleAlarm(context: Context) = synchronized(lock) {
        val plan = planOf(context)
        try {
            if (!plan.enabled) return@synchronized
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val scheduledAt = prefs.getLong(SCHEDULED_AT_KEY, now).coerceAtMost(now)
            consumeScheduled(context, plan, scheduledAt, now)
        } catch (e: Exception) {
            Log.e(TAG, "提醒投递失败", e)
        } finally {
            ensure(context, plan)
        }
    }

    private fun consumeScheduled(context: Context, plan: ReminderPlan, scheduledAt: Long, now: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pending = decodeSnooze(prefs.getString(PENDING_SNOOZE_KEY, null))
        if (pending != null && scheduledAt >= pending.triggerAtMillis) {
            if (scheduledAt == pending.triggerAtMillis) {
                deliverScheduled(context, plan, scheduledAt, now)
            }
            val snoozeCleared = prefs.edit().remove(PENDING_SNOOZE_KEY).commit()
            if (!snoozeCleared) Log.w(TAG, "贪睡标记清除失败，可能重复投递") 
            if (ReminderSchedule.inDeliveryWindow(pending.triggerAtMillis, now)) {
                deliverSnoozed(context, plan, pending, now)
            }
        } else {
            deliverScheduled(context, plan, scheduledAt, now)
        }
        val scheduledCleared = prefs.edit().remove(SCHEDULED_AT_KEY).commit()
        if (!scheduledCleared) Log.w(TAG, "已排程提醒清除失败，可能残留旧触发时间")
    }

    internal fun snooze(context: Context, kind: ReminderKind, occurrenceAtMillis: Long) = synchronized(lock) {
        val plan = planOf(context).normalized()
        if (!plan.enabled || !plan.ruleFor(kind).enabled || !canPost(context)) return@synchronized
        val now = System.currentTimeMillis()
        val history = ReminderHistory.decode(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ReminderHistory.PREFS_KEY, null)
        )
        if (!ReminderSchedule.canSnooze(history, kind, occurrenceAtMillis, now)) return@synchronized
        val zone = TimeZone.getDefault()
        val triggerAt = ReminderSchedule.snoozeAt(plan, now) { at -> zone.getOffset(at).toLong() }
        ensureChannel(context, plan)
        scheduleAt(context, triggerAt, PendingSnooze(kind, occurrenceAtMillis, triggerAt))
        ensure(context, plan)
    }

    private fun deliverScheduled(context: Context, plan: ReminderPlan, scheduledAt: Long, now: Long) {
        if (!canPost(context)) return
        val zone = TimeZone.getDefault()
        val offsetAt: (Long) -> Long = { at -> zone.getOffset(at).toLong() }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val settings = learningSettings(context, plan)
        val snapshot = if (plan.activeRules.any { it.kind != ReminderKind.CUSTOM }) {
            ReminderSnapshotReader.read(context, prefs.getLong("current_bank", -1L), settings, now)
        } else {
            ReminderSnapshot(0, false, 0)
        }
        val conditions = mapOf(
            ReminderKind.DUE to ReminderPlan.condition(ReminderKind.DUE, dueCount = snapshot.dueCount),
            ReminderKind.DAILY_GOAL to ReminderPlan.condition(ReminderKind.DAILY_GOAL, goalPending = snapshot.goalPending),
            ReminderKind.NEW_WORDS to ReminderPlan.condition(ReminderKind.NEW_WORDS, newWordCount = snapshot.newWordCount),
            ReminderKind.CUSTOM to ReminderPlan.condition(ReminderKind.CUSTOM),
        )
        val history = ReminderHistory.decode(prefs.getString(ReminderHistory.PREFS_KEY, null))
        val occurrence = ReminderSchedule.deliverableOccurrences(
            plan, history, scheduledAt, now, zoneOffsetAt = offsetAt, conditions = conditions
        ).firstOrNull() ?: return
        post(context, plan, occurrence, snapshot, snoozed = false)
    }

    private fun deliverSnoozed(context: Context, plan: ReminderPlan, pending: PendingSnooze, now: Long) {
        if (!canPost(context) || !plan.ruleFor(pending.kind).enabled) return
        val offset = TimeZone.getDefault().getOffset(now).toLong()
        val settings = learningSettings(context, plan)
        val snapshot = if (pending.kind == ReminderKind.CUSTOM) {
            ReminderSnapshot(0, false, 0)
        } else {
            ReminderSnapshotReader.read(
                context,
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("current_bank", -1L),
                settings,
                now,
            )
        }
        val condition = when (pending.kind) {
            ReminderKind.DUE -> ReminderPlan.condition(ReminderKind.DUE, dueCount = snapshot.dueCount)
            ReminderKind.DAILY_GOAL -> ReminderPlan.condition(ReminderKind.DAILY_GOAL, goalPending = snapshot.goalPending)
            ReminderKind.NEW_WORDS -> ReminderPlan.condition(ReminderKind.NEW_WORDS, newWordCount = snapshot.newWordCount)
            ReminderKind.CUSTOM -> ReminderPlan.condition(ReminderKind.CUSTOM)
        }
        if (!condition.available) return
        val occurrence = ReminderOccurrence(plan.ruleFor(pending.kind), pending.occurrenceAtMillis)
        val history = ReminderHistory.decode(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ReminderHistory.PREFS_KEY, null)
        )
        if (!ReminderSchedule.canDeliver(plan, history, occurrence, now, offset, snoozed = true)) return
        post(context, plan, occurrence, snapshot, snoozed = true)
    }

    private fun post(
        context: Context,
        plan: ReminderPlan,
        occurrence: ReminderOccurrence,
        snapshot: ReminderSnapshot,
        snoozed: Boolean,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = ensureChannel(context, plan)
        if (manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val history = ReminderSchedule.recordDelivery(
            ReminderHistory.decode(prefs.getString(ReminderHistory.PREFS_KEY, null)),
            occurrence,
            now,
            snoozed,
        )
        val historySaved = prefs.edit().putString(ReminderHistory.PREFS_KEY, ReminderHistory.encode(history)).commit()
        if (!historySaved) Log.w(TAG, "提醒投递历史写入失败，同日去重可能受影响")
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_KIND, occurrence.rule.kind.name)
        }
        val content = PendingIntent.getActivity(
            context, OPEN_REQUEST, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_BASE + occurrence.rule.kind.ordinal,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_SNOOZE)
                .putExtra(EXTRA_KIND, occurrence.rule.kind.name)
                .putExtra(EXTRA_OCCURRENCE_AT, occurrence.atMillis),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val (title, text) = notificationText(occurrence.rule.kind, snapshot)
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(content)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_reminder),
                    "稍后提醒 ${plan.snoozeMinutes} 分钟",
                    snoozeIntent,
                ).build()
            )
            .build()
        manager.notify(NOTIFY_ID_BASE + occurrence.rule.kind.ordinal, notification)
    }

    private fun notificationText(kind: ReminderKind, snapshot: ReminderSnapshot): Pair<String, String> = when (kind) {
        ReminderKind.DUE -> "到期复习提醒" to "有 ${snapshot.dueCount} 个单词到期，花两分钟过一遍"
        ReminderKind.DAILY_GOAL -> "今日目标还未完成" to "完成后今日打卡，进度可在统计页查看"
        ReminderKind.NEW_WORDS -> "新词计划" to "今天还有 ${snapshot.newWordCount} 个新词可学"
        ReminderKind.CUSTOM -> "词忆提醒" to "来看看今天的学习计划"
    }

    private fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return false
        return context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true
    }

    private fun learningSettings(context: Context, plan: ReminderPlan): Settings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Settings(
            coreOnly = prefs.getBoolean("core_only", false),
            dailyNewLimit = prefs.getInt("daily_new_limit", 0),
            dailyGoalWords = prefs.getInt("daily_goal_words", DailyGoal.DEFAULT_WORDS).coerceIn(0, 500),
            dailyGoalMinutes = prefs.getInt("daily_goal_minutes", StudyTime.DEFAULT_MINUTES).coerceIn(0, 600),
            dailyGoalMode = GoalMode.fromName(prefs.getString("daily_goal_mode", null)),
            dayBoundaryHour = prefs.getInt("day_boundary_hour", DailyGoal.DEFAULT_BOUNDARY_HOUR).coerceIn(0, 23),
            makeupQuota = prefs.getInt("makeup_quota", DailyGoal.DEFAULT_MAKEUP_QUOTA).coerceIn(0, 28),
            backlogIntensity = prefs.getInt("backlog_intensity", Backlog.DEFAULT_INTENSITY)
                .coerceIn(0, Backlog.MAX_INTENSITY),
            strictMakeup = prefs.getBoolean("strict_makeup", false),
            reminders = plan,
            activityGoal = ActivityGoalPreferences.decode(prefs.getString("activity_goal", null)),
        )
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, ALARM_REQUEST,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun legacyAlarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, ALARM_REQUEST,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun ensureChannel(context: Context, plan: ReminderPlan): String {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return CHANNEL_PREFIX
        val normalized = plan.normalized()
        val spec = ReminderPolicy.channelSpec(normalized.sound, normalized.vibrate, normalized.pop)
        val id = "$CHANNEL_PREFIX.${spec.importance}.${if (spec.sound) 1 else 0}.${if (spec.vibrate) 1 else 0}"
        val channel = NotificationChannel(id, "学习提醒", spec.importance).apply {
            description = "按设定时间提醒到期复习、每日目标、新词计划或自定义事项，完全离线"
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

    private data class PendingSnooze(
        val kind: ReminderKind,
        val occurrenceAtMillis: Long,
        val triggerAtMillis: Long,
    )

    private fun encodeSnooze(value: PendingSnooze): String = JSONObject()
        .put(EXTRA_KIND, value.kind.name)
        .put(EXTRA_OCCURRENCE_AT, value.occurrenceAtMillis)
        .put(EXTRA_TRIGGER_AT, value.triggerAtMillis)
        .toString()

    private fun decodeSnooze(raw: String?): PendingSnooze? {
        if (raw.isNullOrBlank()) return null
        val value = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val kind = runCatching { ReminderKind.valueOf(value.getString(EXTRA_KIND)) }.getOrNull()
            ?: return null
        val occurrence = (value.opt(EXTRA_OCCURRENCE_AT) as? Number)?.toLong()?.takeIf { it >= 0L }
            ?: return null
        val triggerAt = (value.opt(EXTRA_TRIGGER_AT) as? Number)?.toLong()?.takeIf { it >= 0L }
            ?: return null
        return PendingSnooze(kind, occurrence, triggerAt)
    }

    private const val TAG = "Reminder"
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_ALARM && action != ACTION_SNOOZE) return
        val pending = goAsync()
        Thread {
            try {
                when (action) {
                    ACTION_ALARM -> Reminder.handleAlarm(context)
                    ACTION_SNOOZE -> {
                        val kind = runCatching {
                            ReminderKind.valueOf(intent.getStringExtra(EXTRA_KIND).orEmpty())
                        }.getOrNull()
                        val occurrence = intent.getLongExtra(EXTRA_OCCURRENCE_AT, -1L)
                        if (kind != null && occurrence >= 0L) Reminder.snooze(context, kind, occurrence)
                    }
                }
            } catch (e: Exception) {
                Log.e("Reminder", "提醒广播处理失败", e)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private companion object {
        const val ACTION_ALARM = "com.ciyi.app.action.REMINDER_ALARM"
        const val ACTION_SNOOZE = "com.ciyi.app.action.REMINDER_SNOOZE"
        const val EXTRA_KIND = "kind"
        const val EXTRA_OCCURRENCE_AT = "occurrenceAt"
    }
}

/** 重启、修改系统时间或时区后，按当前本地规则重排唯一的下一次闹钟。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED
            )
        ) return
        Reminder.ensure(
            context,
            Reminder.planOf(context),
            preserveSnooze = intent.action == Intent.ACTION_BOOT_COMPLETED,
        )
    }
}
