package com.ciyi.app.data

import com.ciyi.app.core.Backlog
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.ReminderPolicy
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.StudyMix
import com.ciyi.app.core.StudyTime

internal object LocalSettingsSnapshot {
    const val VERSION_KEY = "settings_snapshot_version"
    const val VERSION = 1

    private const val LEGACY_MASTER = "reminder_master_enabled"
    private const val LEGACY_ENABLED = "reminder_enabled"
    private const val LEGACY_HOUR = "reminder_hour"
    private const val LEGACY_MINUTE = "reminder_minute"
    private const val LEGACY_SOUND = "reminder_sound"
    private const val LEGACY_VIBRATE = "reminder_vibrate"
    private const val LEGACY_POP = "reminder_pop"

    private val legacyReminderKeys = setOf(
        LEGACY_MASTER, LEGACY_ENABLED, LEGACY_HOUR, LEGACY_MINUTE,
        LEGACY_SOUND, LEGACY_VIBRATE, LEGACY_POP,
    )
    private val knownKeys = encode(Settings()).keys - VERSION_KEY + legacyReminderKeys

    data class Migration(val values: Map<String, Any>)

    fun decode(values: Map<String, Any?>): Settings {
        val defaults = Settings()
        return Settings(
            showPhonetic = values.boolean("show_phonetic", defaults.showPhonetic),
            showPos = values.boolean("show_pos", defaults.showPos),
            showMeaning = values.boolean("show_meaning", defaults.showMeaning),
            showExample = values.boolean("show_example", defaults.showExample),
            showMnemonic = values.boolean("show_mnemonic", defaults.showMnemonic),
            showSenses = values.boolean("show_senses", defaults.showSenses),
            showPersonalNote = values.boolean("show_personal_note", defaults.showPersonalNote),
            hideMeaningFirst = values.boolean("hide_meaning_first", defaults.hideMeaningFirst),
            autoInsertReview = values.boolean("auto_review", defaults.autoInsertReview),
            repeatMode = values.enum("repeat_mode", defaults.repeatMode),
            coreOnly = values.boolean("core_only", defaults.coreOnly),
            ttsRate = values.float("tts_rate", defaults.ttsRate),
            dailyNewLimit = values.int("daily_new_limit", defaults.dailyNewLimit),
            adaptiveSuggestionsEnabled = values.boolean("adaptive_suggestions_enabled", defaults.adaptiveSuggestionsEnabled),
            dailyReviewLimit = values.int("daily_review_limit", defaults.dailyReviewLimit),
            newReviewMix = StudyMix.fromName(values.string("study_mix")),
            dailyGoalWords = values.int("daily_goal_words", defaults.dailyGoalWords).coerceIn(0, 500),
            dailyGoalMinutes = values.int("daily_goal_minutes", defaults.dailyGoalMinutes).coerceIn(0, 600),
            dailyGoalMode = GoalMode.fromName(values.string("daily_goal_mode")),
            dayBoundaryHour = values.int("day_boundary_hour", defaults.dayBoundaryHour).coerceIn(0, 23),
            makeupQuota = values.int("makeup_quota", defaults.makeupQuota).coerceIn(0, 28),
            backlogIntensity = values.int("backlog_intensity", defaults.backlogIntensity)
                .coerceIn(0, Backlog.MAX_INTENSITY),
            strictMakeup = values.boolean("strict_makeup", defaults.strictMakeup),
            challengeEnabled = values.boolean("challenge_enabled", defaults.challengeEnabled),
            challengeDays = values.int("challenge_days", defaults.challengeDays).coerceIn(1, 365),
            challengeTargetWords = values.int("challenge_target_words", defaults.challengeTargetWords)
                .coerceIn(1, 100000),
            reminders = values.reminders(),
            themeMode = values.enum("theme_mode", defaults.themeMode),
            accentMode = values.enum("accent_mode", defaults.accentMode),
            algoMode = values.enum("algo_mode", defaults.algoMode),
            recallDirection = values.enum("recall_direction", defaults.recallDirection),
            spellShowLength = values.boolean("spell_show_length", defaults.spellShowLength),
            spellShowFirst = values.boolean("spell_show_first", defaults.spellShowFirst),
            spellAutoAdvance = values.boolean("spell_auto_advance", defaults.spellAutoAdvance),
            spellRequireRetry = values.boolean("spell_require_retry", defaults.spellRequireRetry),
            spellUseSystemKeyboard = values.boolean("spell_use_system_keyboard", defaults.spellUseSystemKeyboard),
            spellAutoSpeak = values.boolean("spell_auto_speak", defaults.spellAutoSpeak),
            statistics = StatisticsPreferences.decode(values.string("statistics")),
            cardDisplay = CardDisplayPreferences.decode(values.string("card_display")),
            autoBackup = AutoBackupPreferences.decode(values.string("auto_backup")),
            activityGoal = ActivityGoalPreferences.decode(values.string("activity_goal")),
        )
    }

    fun encode(settings: Settings): Map<String, Any> {
        val normalized = settings.copy(
            ttsRate = settings.ttsRate.takeIf { it.isFinite() } ?: Settings().ttsRate,
            dailyGoalWords = settings.dailyGoalWords.coerceIn(0, 500),
            dailyGoalMinutes = settings.dailyGoalMinutes.coerceIn(0, 600),
            dayBoundaryHour = settings.dayBoundaryHour.coerceIn(0, 23),
            makeupQuota = settings.makeupQuota.coerceIn(0, 28),
            backlogIntensity = settings.backlogIntensity.coerceIn(0, Backlog.MAX_INTENSITY),
            challengeDays = settings.challengeDays.coerceIn(1, 365),
            challengeTargetWords = settings.challengeTargetWords.coerceIn(1, 100000),
            statistics = settings.statistics.normalized(),
            cardDisplay = settings.cardDisplay.normalized(),
            autoBackup = settings.autoBackup.normalized(),
            activityGoal = settings.activityGoal.normalized(),
        )
        return mapOf(
            VERSION_KEY to VERSION,
            "show_phonetic" to normalized.showPhonetic,
            "show_pos" to normalized.showPos,
            "show_meaning" to normalized.showMeaning,
            "show_example" to normalized.showExample,
            "show_mnemonic" to normalized.showMnemonic,
            "show_senses" to normalized.showSenses,
            "show_personal_note" to normalized.showPersonalNote,
            "hide_meaning_first" to normalized.hideMeaningFirst,
            "auto_review" to normalized.autoInsertReview,
            "repeat_mode" to normalized.repeatMode.name,
            "core_only" to normalized.coreOnly,
            "tts_rate" to normalized.ttsRate,
            "daily_new_limit" to normalized.dailyNewLimit,
            "adaptive_suggestions_enabled" to normalized.adaptiveSuggestionsEnabled,
            "daily_review_limit" to normalized.dailyReviewLimit,
            "study_mix" to normalized.newReviewMix.name,
            "daily_goal_words" to normalized.dailyGoalWords,
            "daily_goal_minutes" to normalized.dailyGoalMinutes,
            "daily_goal_mode" to normalized.dailyGoalMode.name,
            "day_boundary_hour" to normalized.dayBoundaryHour,
            "makeup_quota" to normalized.makeupQuota,
            "backlog_intensity" to normalized.backlogIntensity,
            "strict_makeup" to normalized.strictMakeup,
            "challenge_enabled" to normalized.challengeEnabled,
            "challenge_days" to normalized.challengeDays,
            "challenge_target_words" to normalized.challengeTargetWords,
            ReminderPreferences.PREFS_KEY to ReminderPreferences.encode(normalized.reminders),
            "theme_mode" to normalized.themeMode.name,
            "accent_mode" to normalized.accentMode.name,
            "algo_mode" to normalized.algoMode.name,
            "recall_direction" to normalized.recallDirection.name,
            "spell_show_length" to normalized.spellShowLength,
            "spell_show_first" to normalized.spellShowFirst,
            "spell_auto_advance" to normalized.spellAutoAdvance,
            "spell_require_retry" to normalized.spellRequireRetry,
            "spell_use_system_keyboard" to normalized.spellUseSystemKeyboard,
            "spell_auto_speak" to normalized.spellAutoSpeak,
            "statistics" to normalized.statistics.encode(),
            "card_display" to normalized.cardDisplay.encode(),
            "auto_backup" to normalized.autoBackup.encode(),
            "activity_goal" to normalized.activityGoal.encode(),
        )
    }

    fun migrate(values: Map<String, Any?>): Migration? {
        if (values.keys.none { it in knownKeys }) return null
        val version = when (val raw = values[VERSION_KEY]) {
            is Int -> raw.toLong()
            is Long -> raw
            else -> null
        }
        if (version != null && version >= VERSION) return null
        return Migration(encode(decode(values)))
    }

    private fun Map<String, Any?>.reminders(): ReminderPlan {
        val structured = this[ReminderPreferences.PREFS_KEY]
        if (structured is String) return ReminderPreferences.decode(structured)
        val channelEnabled = boolean(LEGACY_ENABLED, false)
        val masterEnabled = ReminderPolicy.migrateMaster(
            hasMasterKey = containsKey(LEGACY_MASTER),
            master = boolean(LEGACY_MASTER, false),
            channelEnabled = channelEnabled,
        )
        return ReminderPreferences.fromLegacy(
            masterEnabled = masterEnabled,
            channelEnabled = channelEnabled,
            hour = int(LEGACY_HOUR, ReminderPolicy.DEFAULT_HOUR),
            minute = int(LEGACY_MINUTE, ReminderPolicy.DEFAULT_MINUTE),
            sound = boolean(LEGACY_SOUND, true),
            vibrate = boolean(LEGACY_VIBRATE, false),
            pop = boolean(LEGACY_POP, false),
        )
    }

    private fun Map<String, Any?>.boolean(key: String, fallback: Boolean): Boolean =
        this[key] as? Boolean ?: fallback

    private fun Map<String, Any?>.int(key: String, fallback: Int): Int =
        (this[key] as? Number)?.toInt() ?: fallback

    private fun Map<String, Any?>.float(key: String, fallback: Float): Float =
        (this[key] as? Number)?.toFloat()?.takeIf { it.isFinite() } ?: fallback

    private fun Map<String, Any?>.string(key: String): String? = this[key] as? String

    private inline fun <reified E : Enum<E>> Map<String, Any?>.enum(key: String, fallback: E): E =
        string(key)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: fallback
}
