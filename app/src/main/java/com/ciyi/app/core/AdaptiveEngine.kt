package com.ciyi.app.core

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 1.26.1 自适应引擎：根据近期学习表现，给出「每日新词/复习上限」的调整建议。
 *
 * 纯函数、可测、不碰数据库、不改单卡评分/排期口径——只产出建议，是否生效由 1.26.2 的用户确认决定。
 * 建议遵循保守原则：积压过高或正确率过低时降新词/提复习，长期轻松达标时小幅升新词，否则不建议。
 */

/** 引擎输入：由调用方（1.26.2）从历史聚合得到。 */
data class LearningMetrics(
    /** 近窗口内复习/识词的整体正确率 0..1（GOOD+EASY 占比）。 */
    val recentAccuracy: Double,
    /** 近窗口内遗忘(lapse)占复习的比例 0..1。 */
    val lapseRate: Double,
    /** 当前已到期但还没清的积压词数。 */
    val overdueBacklog: Int,
    /** 近窗口日均实际完成的不同词数。 */
    val avgDailyCompleted: Int,
    /** 样本是否足够（近窗口有足够活动），不足时引擎应拒绝给建议。 */
    val hasEnoughSignal: Boolean,
    val currentNewLimit: Int,
    val currentReviewLimit: Int,
    /** 1.26.3 弱词信号：lapses 达阈值的难词数。 */
    val leechCount: Int = 0,
    /** 已学词总数（state>0），用于算弱词占比。 */
    val learnedCount: Int = 0,
)

enum class SuggestionConfidence { LOW, NORMAL }

/** 引擎输出：建议的新词/复习上限（null 表示该项保持不变）+ 理由 + 置信度。 */
data class QueueSuggestion(
    val proposedNewLimit: Int?,
    val proposedReviewLimit: Int?,
    val reason: String,
    val confidence: SuggestionConfidence,
) {
    /** 与当前值完全一致则视为无需调整。 */
    fun isNoOp(currentNew: Int, currentReview: Int): Boolean =
        proposedNewLimit == null || proposedNewLimit == currentNew
}

object AdaptiveEngine {

    /** 弱词规则触发阈值：已学词至少这么多、且难词占比超过该比例，才建议暂停新词。 */
    const val LEECH_MIN_LEARNED = 50
    const val LEECH_RATIO_THRESHOLD = 0.25

    /** 积压按当前复习上限能在多少天内清完；无积压恒为 0；上限为 0（不限）时用日均完成估算。 */
    private fun backlogDays(m: LearningMetrics): Double {
        if (m.overdueBacklog <= 0) return 0.0
        val perDay = when {
            m.currentReviewLimit > 0 -> m.currentReviewLimit.toDouble()
            m.avgDailyCompleted > 0 -> m.avgDailyCompleted.toDouble()
            else -> return Double.POSITIVE_INFINITY
        }
        return m.overdueBacklog / perDay
    }

    /**
     * 生成建议；返回 null 表示信号不足或当前已平衡、不建议改动。
     */
    fun suggest(m: LearningMetrics): QueueSuggestion? {
        if (!m.hasEnoughSignal) return null
        val days = backlogDays(m)

        // 1) 积压过高：清不完一周的量 → 降新词、提复习。
        if (days > 7.0) {
            val newLimit = if (m.currentNewLimit == 0) 0 else max(0, (m.currentNewLimit * 0.5).roundToInt())
            val reviewLimit = if (m.currentReviewLimit == 0) 0
                else max(m.currentReviewLimit, ceil(m.overdueBacklog / 7.0).toInt())
            return QueueSuggestion(
                proposedNewLimit = if (newLimit == m.currentNewLimit) null else newLimit,
                proposedReviewLimit = if (reviewLimit == m.currentReviewLimit) null else reviewLimit,
                reason = "积压约 ${m.overdueBacklog} 词、按当前节奏要 ${days.roundToInt()} 天才清得完；" +
                    "建议先少学或不学新词，把复习量提上来。",
                confidence = SuggestionConfidence.NORMAL,
            )
        }

        // 2) 1.26.3 弱词积压：难词占比过高且样本足够 → 建议暂停新词，先巩固弱词。
        if (m.learnedCount >= LEECH_MIN_LEARNED && m.currentNewLimit > 0 &&
            m.leechCount.toDouble() / m.learnedCount >= LEECH_RATIO_THRESHOLD) {
            return QueueSuggestion(
                proposedNewLimit = 0,
                proposedReviewLimit = null,
                reason = "已学 ${m.learnedCount} 词里有 ${m.leechCount} 个是反复遗忘的难词" +
                    "（约 ${((m.leechCount.toDouble() / m.learnedCount) * 100).roundToInt()}%）；" +
                    "建议先暂停新词，集中巩固弱词。",
                confidence = SuggestionConfidence.NORMAL,
            )
        }

        // 3) 正确率偏低或遗忘率高：消化不动 → 降新词。
        if (m.recentAccuracy < 0.7 || m.lapseRate > 0.3) {
            if (m.currentNewLimit == 0) return null // 已不限，无法再降，交给积压规则
            val newLimit = max(1, (m.currentNewLimit * 0.5).roundToInt())
            if (newLimit == m.currentNewLimit) return null
            return QueueSuggestion(
                proposedNewLimit = newLimit,
                proposedReviewLimit = null,
                reason = "近期正确率 ${(m.recentAccuracy * 100).roundToInt()}%、遗忘 ${(m.lapseRate * 100).roundToInt()}%，" +
                    "新词偏快；建议把每日新词降到约 $newLimit 个，先巩固。",
                confidence = SuggestionConfidence.NORMAL,
            )
        }

        // 3) 轻松达标且积压很轻：可小幅加新词。
        if (m.recentAccuracy >= 0.9 && days <= 2.0 &&
            m.currentNewLimit > 0 && m.avgDailyCompleted >= m.currentNewLimit) {
            val newLimit = min(200, m.currentNewLimit + max(2, (m.currentNewLimit * 0.25).roundToInt()))
            if (newLimit == m.currentNewLimit) return null
            return QueueSuggestion(
                proposedNewLimit = newLimit,
                proposedReviewLimit = null,
                reason = "近期正确率 ${(m.recentAccuracy * 100).roundToInt()}%、积压很轻、每日都能完成；" +
                    "可以把每日新词小幅提到约 $newLimit 个。",
                confidence = SuggestionConfidence.LOW,
            )
        }

        // 平衡态：不建议。
        return null
    }
}
