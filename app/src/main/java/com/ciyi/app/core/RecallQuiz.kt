package com.ciyi.app.core

data class QuizPrompt(
    val id: Long,
    val headword: String,
    val pos: String,
    val meaning: String
)

enum class QuizRecall { RECALLED, PRACTICE, SKIPPED }

data class QuizAnswer(val prompt: QuizPrompt, val recall: QuizRecall)

@ConsistentCopyVisibility
data class QuizRound private constructor(
    val prompts: List<QuizPrompt>,
    val answers: List<QuizAnswer>,
    val revealed: Boolean
) {
    val current: QuizPrompt?
        get() = prompts.getOrNull(answers.size)

    val finished: Boolean
        get() = answers.size >= prompts.size

    val practice: List<QuizPrompt>
        get() = answers.filter {
            it.recall == QuizRecall.PRACTICE || it.recall == QuizRecall.SKIPPED
        }.map { it.prompt }

    fun reveal(): QuizRound = if (finished || revealed) this else copy(revealed = true)

    fun respond(promptId: Long, recall: QuizRecall): QuizRound {
        val prompt = current ?: return this
        if (prompt.id != promptId || (recall != QuizRecall.SKIPPED && !revealed)) return this
        return copy(answers = answers + QuizAnswer(prompt, recall), revealed = false)
    }

    fun retry(): QuizRound? = if (finished) start(practice) else null

    companion object {
        const val MAX_WORDS = 20

        fun start(candidates: List<QuizPrompt>): QuizRound? {
            val prompts = candidates.asSequence()
                .filter { it.isValidQuizPrompt() }
                .distinctBy { it.id }
                .take(MAX_WORDS)
                .toList()
            return if (prompts.isEmpty()) null else QuizRound(prompts, emptyList(), false)
        }
    }
}

object QuizSelection {
    fun toggle(selected: List<QuizPrompt>, prompt: QuizPrompt): List<QuizPrompt> {
        if (selected.any { it.id == prompt.id }) return selected.filterNot { it.id == prompt.id }
        if (!prompt.isValidQuizPrompt() || selected.size >= QuizRound.MAX_WORDS) return selected
        return selected + prompt
    }
}

private fun QuizPrompt.isValidQuizPrompt(): Boolean =
    id > 0 && headword.isNotBlank() && meaning.isNotBlank()
