package com.ciyi.app.core

enum class AchievementCategory {
    WORDS,
    STREAK,
    REVIEW,
    PRACTICE,
    SPELLING,
    MASTERY,
    CHALLENGE,
}

enum class AchievementSource {
    LEARNING_HISTORY,
    PERSONAL_CHALLENGE,
}

enum class AchievementMetric {
    LIFETIME_WORDS,
    LONGEST_LEARNING_STREAK,
    REVIEW_ATTEMPTS,
    PRACTICE_ATTEMPTS,
    SPELLING_CORRECT,
    MASTERED_WORDS,
    CHALLENGE_MET,
}

data class AchievementDefinition(
    val id: String,
    val category: AchievementCategory,
    val title: String,
    val description: String,
    val metric: AchievementMetric,
    val target: Int,
    val source: AchievementSource,
)

data class AchievementFacts(
    val lifetimeWords: Int = 0,
    val longestLearningStreak: Int = 0,
    val reviewAttempts: Int = 0,
    val practiceAttempts: Int = 0,
    val spellingCorrect: Int = 0,
    val masteredWords: Int = 0,
    val challengeMet: Boolean = false,
)

data class AchievementUnlock(
    val badgeId: String,
    val unlockedAt: Long,
    val source: AchievementSource,
)

data class AchievementProgress(
    val definition: AchievementDefinition,
    val current: Int,
    val unlock: AchievementUnlock?,
) {
    val target: Int get() = definition.target
    val unlocked: Boolean get() = unlock != null
    val remaining: Int get() = maxOf(0, target - current)
    val fraction: Float get() = (current.toFloat() / target).coerceIn(0f, 1f)
}

object AchievementCatalog {
    val all = listOf(
        AchievementDefinition("words.first", AchievementCategory.WORDS, "第一个词", "第一次留下学习记录", AchievementMetric.LIFETIME_WORDS, 1, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("words.10", AchievementCategory.WORDS, "十词足迹", "累计学习 10 个不同单词", AchievementMetric.LIFETIME_WORDS, 10, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("words.50", AchievementCategory.WORDS, "五十词足迹", "累计学习 50 个不同单词", AchievementMetric.LIFETIME_WORDS, 50, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("words.100", AchievementCategory.WORDS, "百词足迹", "累计学习 100 个不同单词", AchievementMetric.LIFETIME_WORDS, 100, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("words.500", AchievementCategory.WORDS, "五百词足迹", "累计学习 500 个不同单词", AchievementMetric.LIFETIME_WORDS, 500, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("words.1000", AchievementCategory.WORDS, "千词足迹", "累计学习 1,000 个不同单词", AchievementMetric.LIFETIME_WORDS, 1000, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("streak.3", AchievementCategory.STREAK, "三日不断", "任意连续 3 个业务日有学习记录", AchievementMetric.LONGEST_LEARNING_STREAK, 3, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("streak.7", AchievementCategory.STREAK, "一周不断", "任意连续 7 个业务日有学习记录", AchievementMetric.LONGEST_LEARNING_STREAK, 7, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("streak.30", AchievementCategory.STREAK, "一月不断", "任意连续 30 个业务日有学习记录", AchievementMetric.LONGEST_LEARNING_STREAK, 30, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("streak.100", AchievementCategory.STREAK, "百日不断", "任意连续 100 个业务日有学习记录", AchievementMetric.LONGEST_LEARNING_STREAK, 100, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("review.100", AchievementCategory.REVIEW, "复习起步", "累计完成 100 次复习评分", AchievementMetric.REVIEW_ATTEMPTS, 100, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("review.500", AchievementCategory.REVIEW, "复习常客", "累计完成 500 次复习评分", AchievementMetric.REVIEW_ATTEMPTS, 500, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("practice.50", AchievementCategory.PRACTICE, "专项练习", "累计完成 50 次专项练习", AchievementMetric.PRACTICE_ATTEMPTS, 50, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("spelling.first", AchievementCategory.SPELLING, "首次拼对", "首次正确拼出一个单词", AchievementMetric.SPELLING_CORRECT, 1, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("spelling.100", AchievementCategory.SPELLING, "拼写百次", "累计 100 次正确拼写", AchievementMetric.SPELLING_CORRECT, 100, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("mastery.10", AchievementCategory.MASTERY, "记忆扎根", "10 个单词进入长期记忆档", AchievementMetric.MASTERED_WORDS, 10, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("mastery.100", AchievementCategory.MASTERY, "记忆成林", "100 个单词进入长期记忆档", AchievementMetric.MASTERED_WORDS, 100, AchievementSource.LEARNING_HISTORY),
        AchievementDefinition("challenge.first", AchievementCategory.CHALLENGE, "挑战达成", "完成一份个人挑战", AchievementMetric.CHALLENGE_MET, 1, AchievementSource.PERSONAL_CHALLENGE),
    )

    fun byId(id: String): AchievementDefinition? = all.firstOrNull { it.id == id }
}

object AchievementRules {

    data class LearningSummary(val lifetimeWords: Int, val longestLearningStreak: Int)

    fun summarizeWordIdsByDay(wordIdsByDay: Map<Long, Set<Long>>): LearningSummary {
        val days = wordIdsByDay.asSequence()
            .filter { it.value.isNotEmpty() }
            .map { it.key }
            .distinct()
            .sorted()
            .toList()
        val lifetimeWords = wordIdsByDay.values.asSequence().flatten().distinct().count()
        var longest = 0
        var run = 0
        var previous: Long? = null
        for (day in days) {
            run = if (previous != null && day == previous + 1) run + 1 else 1
            if (run > longest) longest = run
            previous = day
        }
        return LearningSummary(lifetimeWords, longest)
    }

    fun evaluate(
        facts: AchievementFacts,
        now: Long,
        previous: Map<String, AchievementUnlock> = emptyMap(),
    ): List<AchievementProgress> = AchievementCatalog.all.map { definition ->
        val current = metricValue(definition.metric, facts).coerceAtLeast(0)
        val existing = previous[definition.id]?.takeIf {
            it.badgeId == definition.id && it.unlockedAt >= 0L
        }
        val unlock = existing ?: if (current >= definition.target) {
            AchievementUnlock(definition.id, now.coerceAtLeast(0L), definition.source)
        } else {
            null
        }
        AchievementProgress(definition, current, unlock)
    }

    private fun metricValue(metric: AchievementMetric, facts: AchievementFacts): Int = when (metric) {
        AchievementMetric.LIFETIME_WORDS -> facts.lifetimeWords
        AchievementMetric.LONGEST_LEARNING_STREAK -> facts.longestLearningStreak
        AchievementMetric.REVIEW_ATTEMPTS -> facts.reviewAttempts
        AchievementMetric.PRACTICE_ATTEMPTS -> facts.practiceAttempts
        AchievementMetric.SPELLING_CORRECT -> facts.spellingCorrect
        AchievementMetric.MASTERED_WORDS -> facts.masteredWords
        AchievementMetric.CHALLENGE_MET -> if (facts.challengeMet) 1 else 0
    }
}
