package com.ciyi.app.data

import com.ciyi.app.core.CardFlow

/** 恢复备份会被放弃的易失会话读数，来自 SQLite 的 `study_resume`。 */
data class ResumeCounts(
    val sessions: Int,
    val feedCards: Int,
    val stagedGrades: Int,
    val spellWords: Int,
    val pendingInputs: Int,
    val millis: Long
) {
    val none: Boolean get() = sessions == 0

    companion object {
        val EMPTY = ResumeCounts(0, 0, 0, 0, 0, 0L)
    }
}

object ResumeSummary {

    const val SPELLING_SCOPE_PREFIX = "spell/"

    /** 无法解码或队列为空的行按「没有可放弃的东西」处理，不影响其它行。 */
    fun of(rows: List<Pair<String, String>>): ResumeCounts {
        var sessions = 0
        var feedCards = 0
        var stagedGrades = 0
        var spellWords = 0
        var pendingInputs = 0
        var millis = 0L
        for ((scope, state) in rows) {
            if (scope.startsWith(SPELLING_SCOPE_PREFIX)) {
                val s = runCatching { SpellingState.decode(state) }.getOrNull() ?: continue
                if (s.words.isEmpty()) continue
                sessions++
                spellWords += s.words.size
                if (s.input.isNotEmpty()) pendingInputs++
                millis += s.elapsedMs
            } else {
                val s = runCatching { StudySession.decode(state) }.getOrNull() ?: continue
                if (s.cards.isEmpty()) continue
                sessions++
                feedCards += s.cards.size
                stagedGrades += s.cards.count { it.draft.grade != CardFlow.NO_GRADE }
                millis += s.cards.sumOf { it.durationMs ?: 0L }
            }
        }
        return ResumeCounts(sessions, feedCards, stagedGrades, spellWords, pendingInputs, millis)
    }
}
