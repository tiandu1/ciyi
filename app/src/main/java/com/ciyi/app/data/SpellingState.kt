package com.ciyi.app.data

import com.ciyi.app.core.SpellCheck
import org.json.JSONArray
import org.json.JSONObject

data class SpellingState(
    val key: String,
    val words: List<Pair<Long, Long>>,
    val index: Int = 0,
    val input: String = "",
    val checked: Boolean = false,
    val correct: Boolean = false,
    val revealed: Boolean = false,
    val attempt: Int = 0,
    val errors: Set<Long> = emptySet(),
    val elapsedMs: Long = 0,
    val summary: Boolean = false
) {
    val attemptKey get() = "$key/$index/$attempt"
    val blockStart get() = if (index == 0) 0 else (index - 1) / 10 * 10
    val blockWords get() = words.subList(blockStart, index.coerceAtMost(words.size))
    val blockCorrect get() = blockWords.count { it.first !in errors }

    fun editInput(raw: String): SpellingState = copy(input = raw.take(120), checked = false,
        correct = false, revealed = !checked && revealed, elapsedMs = if (checked) 0 else elapsedMs)

    fun previewAnswer(): SpellingState = if (checked || summary || index >= words.size) this else copy(revealed = true)

    fun answer(target: String, reveal: Boolean, elapsed: Long): SpellingState {
        check(!checked && index < words.size && !summary)
        val answerSeen = reveal || revealed
        val right = !answerSeen && SpellCheck.isCorrect(input, target)
        return copy(checked = true, correct = right, revealed = answerSeen, attempt = attempt + 1,
            errors = if (right) errors else errors + words[index].first, elapsedMs = elapsed)
    }

    fun advance(requireRetry: Boolean): SpellingState {
        check(checked && (correct || !requireRetry) && !summary)
        val next = index + 1
        return copy(index = next, input = "", checked = false, correct = false, revealed = false,
            attempt = 0, elapsedMs = 0, summary = next % 10 == 0 || next == words.size)
    }

    fun encode(): String = JSONObject().put("key", key)
        .put("words", JSONArray(words.map { JSONArray(listOf(it.first, it.second)) }))
        .put("index", index).put("input", input).put("checked", checked).put("correct", correct)
        .put("revealed", revealed).put("attempt", attempt).put("errors", JSONArray(errors.toList()))
        .put("elapsedMs", elapsedMs).put("summary", summary).toString()

    companion object {
        fun decode(text: String): SpellingState {
            val o = JSONObject(text)
            val words = o.getJSONArray("words").let { a -> (0 until a.length()).map { i ->
                a.getJSONArray(i).let { it.getLong(0) to it.getLong(1) }
            } }
            val errors = o.getJSONArray("errors").let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() }
            val index = o.getInt("index")
            require(index in 0..words.size && words.map { it.first }.distinct().size == words.size)
            return SpellingState(o.getString("key"), words, index, o.getString("input"), o.getBoolean("checked"),
                o.getBoolean("correct"), o.getBoolean("revealed"), o.getInt("attempt"), errors,
                o.getLong("elapsedMs"), o.getBoolean("summary"))
        }
    }
}
