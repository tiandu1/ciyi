package com.ciyi.app.ui

import com.ciyi.app.core.AchievementCategory
import com.ciyi.app.core.AchievementMetric
import com.ciyi.app.core.AchievementProgress
import com.ciyi.app.core.AchievementSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal enum class AchievementWallFilter { ALL, UNLOCKED, LOCKED }

internal data class AchievementWallSummary(
    val total: Int,
    val unlocked: Int,
    val inProgress: Int,
    val untouched: Int,
)

internal data class AchievementWallSection(
    val category: AchievementCategory,
    val items: List<AchievementProgress>,
)

internal data class AchievementWallPresentation(
    val summary: AchievementWallSummary,
    val sections: List<AchievementWallSection>,
)

internal object AchievementPresentation {
    fun present(
        achievements: List<AchievementProgress>,
        filter: AchievementWallFilter = AchievementWallFilter.ALL,
    ): AchievementWallPresentation {
        val unlocked = achievements.count { it.unlocked }
        val inProgress = achievements.count { !it.unlocked && it.current > 0 }
        val visible = when (filter) {
            AchievementWallFilter.ALL -> achievements
            AchievementWallFilter.UNLOCKED -> achievements.filter { it.unlocked }
            AchievementWallFilter.LOCKED -> achievements.filterNot { it.unlocked }
        }
        val sections = AchievementCategory.values().mapNotNull { category ->
            val items = visible.filter { it.definition.category == category }
            if (items.isEmpty()) null else AchievementWallSection(category, items)
        }
        return AchievementWallPresentation(
            summary = AchievementWallSummary(
                total = achievements.size,
                unlocked = unlocked,
                inProgress = inProgress,
                untouched = achievements.count { !it.unlocked && it.current == 0 },
            ),
            sections = sections,
        )
    }

    fun categoryLabel(category: AchievementCategory): String = when (category) {
        AchievementCategory.WORDS -> "词汇积累"
        AchievementCategory.STREAK -> "连续学习"
        AchievementCategory.REVIEW -> "复习"
        AchievementCategory.PRACTICE -> "专项练习"
        AchievementCategory.SPELLING -> "拼写"
        AchievementCategory.MASTERY -> "长期记忆"
        AchievementCategory.CHALLENGE -> "个人挑战"
    }

    fun sourceLabel(source: AchievementSource): String = when (source) {
        AchievementSource.LEARNING_HISTORY -> "学习记录"
        AchievementSource.PERSONAL_CHALLENGE -> "个人挑战"
    }

    fun filterLabel(filter: AchievementWallFilter, summary: AchievementWallSummary): String = when (filter) {
        AchievementWallFilter.ALL -> "全部 ${summary.total}"
        AchievementWallFilter.UNLOCKED -> "已解锁 ${summary.unlocked}"
        AchievementWallFilter.LOCKED -> "未解锁 ${summary.total - summary.unlocked}"
    }

    fun statusLabel(progress: AchievementProgress): String = when {
        progress.unlocked -> "已解锁"
        progress.current > 0 -> "进行中"
        else -> "未开始"
    }

    fun progressLabel(progress: AchievementProgress): String =
        if (progress.definition.metric == AchievementMetric.CHALLENGE_MET) {
            if (progress.current > 0) "已达成" else "未达成"
        } else {
            "${progress.current} / ${progress.target}"
        }

    fun remainingLabel(progress: AchievementProgress): String {
        if (progress.unlocked) return "已解锁"
        if (progress.definition.metric == AchievementMetric.CHALLENGE_MET) return "完成一份个人挑战"
        val unit = when (progress.definition.metric) {
            AchievementMetric.LIFETIME_WORDS, AchievementMetric.MASTERED_WORDS -> "个词"
            AchievementMetric.LONGEST_LEARNING_STREAK -> "天"
            AchievementMetric.REVIEW_ATTEMPTS -> "次复习"
            AchievementMetric.PRACTICE_ATTEMPTS -> "次练习"
            AchievementMetric.SPELLING_CORRECT -> "次拼对"
            AchievementMetric.CHALLENGE_MET -> "份挑战"
        }
        return "还差 ${progress.remaining} $unit"
    }

    fun unlockLabel(progress: AchievementProgress): String? = progress.unlock?.let {
        "解锁于 ${dateLabel(it.unlockedAt)} · ${sourceLabel(it.source)}"
    }

    fun accessibleDescription(progress: AchievementProgress): String = buildList {
        add(progress.definition.title)
        add(categoryLabel(progress.definition.category))
        add(progress.definition.description)
        add(statusLabel(progress))
        add(progressLabel(progress))
        add(unlockLabel(progress) ?: remainingLabel(progress))
    }.joinToString("，")

    private fun dateLabel(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(timestamp))
}
