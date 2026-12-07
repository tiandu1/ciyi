package com.ciyi.app.core

enum class AutomaticSpeechOutcome { COMPLETED, FAILED, INTERRUPTED }

data class AutomaticSpeechState(
    private val attempts: Map<String, Int> = emptyMap(),
    private val pending: Map<String, String> = emptyMap(),
    private val completed: Set<String> = emptySet(),
    private val interrupted: Set<String> = emptySet()
) {
    fun canSpeak(uid: String): Boolean = uid !in completed && uid !in interrupted &&
        uid !in pending && attempts.getOrDefault(uid, 0) < MAX_ATTEMPTS

    fun enqueued(uid: String, utteranceId: String): AutomaticSpeechState {
        if (!canSpeak(uid)) return this
        return copy(
            attempts = attempts + (uid to attempts.getOrDefault(uid, 0) + 1),
            pending = pending + (uid to utteranceId)
        )
    }

    fun rejected(uid: String): AutomaticSpeechState {
        if (!canSpeak(uid)) return this
        return copy(attempts = attempts + (uid to attempts.getOrDefault(uid, 0) + 1))
    }

    fun finished(utteranceId: String, outcome: AutomaticSpeechOutcome): AutomaticSpeechState {
        val uid = pending.entries.firstOrNull { it.value == utteranceId }?.key ?: return this
        return copy(
            pending = pending - uid,
            completed = if (outcome == AutomaticSpeechOutcome.COMPLETED) completed + uid else completed,
            interrupted = if (outcome == AutomaticSpeechOutcome.INTERRUPTED) interrupted + uid else interrupted
        )
    }

    fun clear(): AutomaticSpeechState = AutomaticSpeechState()

    companion object {
        const val MAX_ATTEMPTS = 2
    }
}
