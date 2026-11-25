package com.ciyi.app.core

import org.json.JSONObject

/**
 * 刷词流的卡片规则：翻面只查看，选择只暂存，上滑才提交；默认熟词，主动选择优先。
 * 纯逻辑，不依赖 Android。
 */
object CardFlow {

    const val NO_GRADE = -1

    /** 一张卡片未提交前的状态：当前是否在背面、暂存的评分。 */
    data class Draft(val back: Boolean = false, val grade: Int = NO_GRADE)

    sealed class Action {
        object None : Action()
        data class Mark(val grade: Int) : Action()
        data class Amend(val previousLogId: Long, val grade: Int) : Action()
    }

    fun effectiveGrade(draft: Draft?): Int =
        draft?.grade?.takeIf { it != NO_GRADE } ?: Sm2.GRADE_GOOD

    fun pageCount(cardCount: Int): Int = if (cardCount == 0) 0 else cardCount + 1

    fun isValidPage(page: Int, cardCount: Int): Boolean = page in 0 until pageCount(cardCount)

    /** 翻页落定后要提交的下标：只有向前越过的卡片才提交，回看不提交。 */
    fun indicesToSubmit(settledPage: Int, newPage: Int): IntRange =
        if (newPage > settledPage) settledPage until newPage else IntRange.EMPTY

    /**
     * 上滑越过一张卡时的处理：
     * 未提交 → 按暂存评分（默认熟词）记一次；
     * 已提交且评分未变 → 不重复记分；
     * 已提交但改选了 → 更正原记录，不新增学习次数。
     */
    fun decide(draft: Draft?, submittedGrade: Int?, submittedLogId: Long?): Action {
        val grade = effectiveGrade(draft)
        if (submittedGrade == null) return Action.Mark(grade)
        if (submittedGrade == grade) return Action.None
        return Action.Amend(submittedLogId ?: 0L, grade)
    }

    /** 退出时保存的续读位置：单词、是否复习卡、正反面、暂存评分。 */
    data class Resume(
        val wordId: Long,
        val review: Boolean,
        val back: Boolean,
        val grade: Int
    ) {
        fun encode(): String = JSONObject()
            .put("word", wordId)
            .put("review", review)
            .put("back", back)
            .put("grade", grade)
            .toString()

        companion object {
            fun decode(raw: String?): Resume? {
                if (raw.isNullOrBlank()) return null
                return runCatching {
                    val o = JSONObject(raw)
                    Resume(
                        wordId = o.getLong("word"),
                        review = o.optBoolean("review", false),
                        back = o.optBoolean("back", false),
                        grade = o.optInt("grade", NO_GRADE)
                    )
                }.getOrNull()?.takeIf { it.wordId > 0 }
            }
        }
    }
}
