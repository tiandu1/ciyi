package com.ciyi.app.core

enum class ActivityKind { NEW_WORD, REVIEW, PRACTICE, SPELLING }

/** 每个业务日、每类活动的不同单词数；同一单词跨词库去重，同类重复练习不重复计次。 */
data class ActivityCounts(
    val newWords: Int = 0,
    val reviews: Int = 0,
    val practices: Int = 0,
    val spellings: Int = 0,
) {
    val total: Int get() = newWords + reviews + practices + spellings
}
