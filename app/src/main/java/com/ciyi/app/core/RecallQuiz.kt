package com.ciyi.app.core

data class QuizPrompt(
    val id: Long,
    val headword: String,
    val pos: String,
    val meaning: String,
    /** 1.27.4 挖空用例句；缺省空表示该词无可用例句、不做挖空。 */
    val example: String = ""
)

enum class QuizRecall { RECALLED, PRACTICE, SKIPPED }

/**
 * 1.27.2 出题模态：VISUAL=看词回忆；LISTEN=听音回忆（提示阶段隐藏词头/释义，仅播放朗读）；
 * CLOZE=例句挖空（提示阶段显示把目标词挖空的例句）；SPEAK=口语回忆（看词口头回忆，可录音回放自评）。
 * 默认 VISUAL 与历史一致。
 */
enum class QuizMode { VISUAL, LISTEN, CLOZE, SPEAK }

/**
 * 1.27.4 挖空：把例句中目标词（整词、忽略大小写）替换为下划线。
 * 例句为空、目标词为空、或例句中找不到目标词时返回 null（调用方回退 VISUAL）。
 */
object ClozeDeletion {
    const val BLANK = "____"
    fun sentence(example: String, headword: String): String? {
        if (example.isBlank() || headword.isBlank()) return null
        val regex = Regex("\\b" + Regex.escape(headword.trim()) + "\\b", RegexOption.IGNORE_CASE)
        val match = regex.find(example) ?: return null
        return example.replaceRange(match.range, BLANK)
    }
}

data class QuizAnswer(val prompt: QuizPrompt, val recall: QuizRecall)

@ConsistentCopyVisibility
data class QuizRound private constructor(
    val prompts: List<QuizPrompt>,
    val answers: List<QuizAnswer>,
    val revealed: Boolean,
    val mode: QuizMode = QuizMode.VISUAL
) {
    val current: QuizPrompt?
        get() = prompts.getOrNull(answers.size)

    val finished: Boolean
        get() = answers.size >= prompts.size

    /** 当前提示是否可显示答案内容：LISTEN 模式下揭示前隐藏词头/释义。 */
    fun showsAnswer(): Boolean = revealed || mode == QuizMode.VISUAL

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

    fun retry(): QuizRound? = if (finished) start(practice, mode) else null

    companion object {
        const val MAX_WORDS = 20

        fun start(candidates: List<QuizPrompt>, mode: QuizMode = QuizMode.VISUAL): QuizRound? {
            val prompts = candidates.asSequence()
                .filter { it.isValidQuizPrompt() }
                .distinctBy { it.id }
                .take(MAX_WORDS)
                .toList()
            return if (prompts.isEmpty()) null else QuizRound(prompts, emptyList(), false, mode)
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
