package com.ciyi.app.data

import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.RepeatMode

data class LearningPreferences(
    val dailyGoalMode: GoalMode,
    val dailyGoalWords: Int,
    val dailyGoalMinutes: Int,
    val dailyNewLimit: Int,
    val dailyReviewLimit: Int,
    val newReviewMix: MixStep,
    val hideMeaningFirst: Boolean,
    val autoInsertReview: Boolean,
    val repeatMode: RepeatMode,
    val spellShowLength: Boolean,
    val spellShowFirst: Boolean,
    val spellAutoAdvance: Boolean,
    val spellRequireRetry: Boolean,
    val backlogIntensity: Int,
) {
    companion object {
        fun from(settings: Settings) = LearningPreferences(
            dailyGoalMode = settings.dailyGoalMode,
            dailyGoalWords = settings.dailyGoalWords,
            dailyGoalMinutes = settings.dailyGoalMinutes,
            dailyNewLimit = settings.dailyNewLimit,
            dailyReviewLimit = settings.dailyReviewLimit,
            newReviewMix = settings.newReviewMix,
            hideMeaningFirst = settings.hideMeaningFirst,
            autoInsertReview = settings.autoInsertReview,
            repeatMode = settings.repeatMode,
            spellShowLength = settings.spellShowLength,
            spellShowFirst = settings.spellShowFirst,
            spellAutoAdvance = settings.spellAutoAdvance,
            spellRequireRetry = settings.spellRequireRetry,
            backlogIntensity = settings.backlogIntensity,
        )
    }

    fun applyTo(settings: Settings): Settings = settings.copy(
        dailyGoalMode = dailyGoalMode,
        dailyGoalWords = dailyGoalWords,
        dailyGoalMinutes = dailyGoalMinutes,
        dailyNewLimit = dailyNewLimit,
        dailyReviewLimit = dailyReviewLimit,
        newReviewMix = newReviewMix,
        hideMeaningFirst = hideMeaningFirst,
        autoInsertReview = autoInsertReview,
        repeatMode = repeatMode,
        spellShowLength = spellShowLength,
        spellShowFirst = spellShowFirst,
        spellAutoAdvance = spellAutoAdvance,
        spellRequireRetry = spellRequireRetry,
        backlogIntensity = backlogIntensity,
    )
}

data class SettingsPreset(
    val id: String,
    val title: String,
    val summary: String,
    val preferences: LearningPreferences,
)

object SettingsPresets {
    private val defaults = Settings()
    private val balanced = LearningPreferences.from(defaults)

    val ALL = listOf(
        SettingsPreset(
            id = "light",
            title = "轻量",
            summary = "先建立每天学习的习惯，任务量与拼写压力更小",
            preferences = balanced.copy(
                dailyGoalWords = 5,
                dailyNewLimit = 10,
                dailyReviewLimit = 50,
                newReviewMix = MixStep.NEW_HEAVY,
                spellShowFirst = true,
                spellRequireRetry = false,
                backlogIntensity = 0,
            ),
        ),
        SettingsPreset(
            id = "balanced",
            title = "均衡",
            summary = "沿用推荐学习节奏，适合大多数日常使用",
            preferences = balanced,
        ),
        SettingsPreset(
            id = "focus",
            title = "专注",
            summary = "更明确的每日目标与更强的主动回忆，适合集中提升",
            preferences = balanced.copy(
                dailyGoalWords = 20,
                dailyGoalMinutes = 30,
                dailyNewLimit = 20,
                dailyReviewLimit = 100,
                newReviewMix = MixStep.REVIEW_RECOMMENDED,
                spellShowLength = false,
                spellRequireRetry = true,
                backlogIntensity = 2,
            ),
        ),
    )

    fun find(id: String): SettingsPreset? = ALL.firstOrNull { it.id == id }

    fun current(settings: Settings): SettingsPreset? {
        val preferences = LearningPreferences.from(settings)
        return ALL.firstOrNull { it.preferences == preferences }
    }

    fun apply(id: String, settings: Settings): Settings =
        find(id)?.preferences?.applyTo(settings) ?: settings
}

object SetupGuidePolicy {
    const val SEEN_KEY = "setup_guide_seen"

    fun shouldShow(seen: Boolean, hasUserData: Boolean, settings: Settings): Boolean =
        !seen && !hasUserData && settings == Settings()
}
