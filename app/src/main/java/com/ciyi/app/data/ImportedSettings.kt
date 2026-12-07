package com.ciyi.app.data

import com.ciyi.app.core.Backlog
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.StudyMix
import org.json.JSONObject

internal object ImportedSettings {
    fun merge(current: Settings, value: JSONObject): Settings {
        if (value.length() == 0) return current
        val reminders = if (value.has("reminders")) {
            ReminderPreferences.fromJson(
                value.optJSONObject("reminders"),
                current.reminders,
                preserveSwitches = true,
            )
        } else {
            ReminderPreferences.mergeLegacyBackup(
                current = current.reminders,
                hour = value.optIntValue("reminderHour"),
                minute = value.optIntValue("reminderMinute"),
                sound = value.optBoolValue("reminderSound"),
                vibrate = value.optBoolValue("reminderVibrate"),
                pop = value.optBoolValue("reminderPop"),
            )
        }
        return current.copy(
            showPhonetic = value.optBoolean("showPhonetic", current.showPhonetic),
            showPos = value.optBoolean("showPos", current.showPos),
            showMeaning = value.optBoolean("showMeaning", current.showMeaning),
            showExample = value.optBoolean("showExample", current.showExample),
            showMnemonic = value.optBoolean("showMnemonic", current.showMnemonic),
            showSenses = value.optBoolean("showSenses", current.showSenses),
            showPersonalNote = value.optBoolean("showPersonalNote", current.showPersonalNote),
            hideMeaningFirst = value.optBoolean("hideMeaningFirst", current.hideMeaningFirst),
            autoInsertReview = value.optBoolean("autoInsertReview", current.autoInsertReview),
            repeatMode = runCatching {
                RepeatMode.valueOf(value.optString("repeatMode", current.repeatMode.name))
            }.getOrDefault(current.repeatMode),
            coreOnly = value.optBoolean("coreOnly", current.coreOnly),
            ttsRate = value.optDouble("ttsRate", current.ttsRate.toDouble()).toFloat().coerceIn(0.7f, 1.2f),
            dailyNewLimit = value.optInt("dailyNewLimit", current.dailyNewLimit),
            adaptiveSuggestionsEnabled = value.optBoolean("adaptiveSuggestionsEnabled", current.adaptiveSuggestionsEnabled),
            dailyReviewLimit = value.optInt("dailyReviewLimit", current.dailyReviewLimit),
            newReviewMix = StudyMix.fromName(value.optString("newReviewMix", current.newReviewMix.name)),
            dailyGoalWords = value.optInt("dailyGoalWords", current.dailyGoalWords).coerceIn(0, 500),
            dailyGoalMinutes = value.optInt("dailyGoalMinutes", current.dailyGoalMinutes).coerceIn(0, 600),
            dailyGoalMode = GoalMode.fromName(value.optString("dailyGoalMode", current.dailyGoalMode.name)),
            dayBoundaryHour = value.optInt("dayBoundaryHour", current.dayBoundaryHour).coerceIn(0, 23),
            makeupQuota = value.optInt("makeupQuota", current.makeupQuota).coerceIn(0, 28),
            backlogIntensity = value.optInt("backlogIntensity", current.backlogIntensity)
                .coerceIn(0, Backlog.MAX_INTENSITY),
            strictMakeup = value.optBoolean("strictMakeup", current.strictMakeup),
            challengeEnabled = value.optBoolean("challengeEnabled", current.challengeEnabled),
            challengeDays = value.optInt("challengeDays", current.challengeDays).coerceIn(1, 365),
            challengeTargetWords = value.optInt("challengeTargetWords", current.challengeTargetWords)
                .coerceIn(1, 100000),
            reminders = reminders,
            themeMode = current.themeMode,
            accentMode = current.accentMode,
            algoMode = algorithm(value, current.algoMode),
            recallDirection = RecallDirection.fromName(value.optString("recallDirection", current.recallDirection.name)),
            spellShowLength = value.optBoolean("spellShowLength", current.spellShowLength),
            spellShowFirst = value.optBoolean("spellShowFirst", current.spellShowFirst),
            spellAutoAdvance = value.optBoolean("spellAutoAdvance", current.spellAutoAdvance),
            spellRequireRetry = value.optBoolean("spellRequireRetry", current.spellRequireRetry),
            spellUseSystemKeyboard = value.optBoolean("spellUseSystemKeyboard", current.spellUseSystemKeyboard),
            spellAutoSpeak = value.optBoolean("spellAutoSpeak", current.spellAutoSpeak),
            statistics = StatisticsPreferences.fromJson(value.optJSONObject("statistics"), current.statistics),
            cardDisplay = CardDisplayPreferences.fromJson(value.optJSONObject("cardDisplay"), current.cardDisplay),
            autoBackup = AutoBackupPreferences.fromJson(value.optJSONObject("autoBackup"), current.autoBackup),
            activityGoal = ActivityGoalPreferences.fromJson(value.optJSONObject("activityGoal"), current.activityGoal)
        )
    }

    fun algorithm(value: JSONObject, fallback: AlgoMode): AlgoMode = runCatching {
        AlgoMode.valueOf(value.optString("algoMode", fallback.name))
    }.getOrDefault(fallback)

    fun mergeRecovery(current: Settings, value: JSONObject): Settings =
        merge(current, value).copy(algoMode = current.algoMode)

    fun challengeStartDay(
        current: Settings,
        imported: Settings,
        todayForBoundary: (Int) -> Long
    ): Long = if (!current.challengeEnabled && imported.challengeEnabled) {
        todayForBoundary(imported.dayBoundaryHour)
    } else {
        -1L
    }

    private fun JSONObject.optIntValue(name: String): Int? = if (has(name)) optInt(name) else null
    private fun JSONObject.optBoolValue(name: String): Boolean? = if (has(name)) optBoolean(name) else null
}
