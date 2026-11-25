package com.ciyi.app.data

import com.ciyi.app.core.CardFlow
import org.json.JSONArray
import org.json.JSONObject

data class StudySession(
    val key: String,
    val page: Int,
    val lastOrd: Int,
    val repeatSeq: Int,
    val hasMore: Boolean,
    val cards: List<Card>
) {
    data class Card(val uid: String, val wordId: Long, val bankId: Long, val review: Boolean,
                    val dueAt: Long, val repeat: Boolean, val draft: CardFlow.Draft,
                    val durationMs: Long? = null)

    fun encode(): String = JSONObject().put("key", key).put("page", page).put("lastOrd", lastOrd)
        .put("repeatSeq", repeatSeq).put("hasMore", hasMore).put("cards", JSONArray().apply {
            cards.forEach { card -> put(JSONObject().put("uid", card.uid).put("word", card.wordId)
                .put("bank", card.bankId).put("review", card.review).put("due", card.dueAt)
                .put("repeat", card.repeat).put("back", card.draft.back).put("grade", card.draft.grade)
                .put("durationMs", card.durationMs ?: JSONObject.NULL)) }
        }).toString()

    companion object {
        fun decode(text: String): StudySession {
            val o = JSONObject(text)
            val rows = o.getJSONArray("cards")
            val cards = (0 until rows.length()).map { i ->
                val r = rows.getJSONObject(i)
                val durationMs = if (r.isNull("durationMs")) null else r.getLong("durationMs")
                require(durationMs == null || durationMs >= 0)
                Card(r.getString("uid"), r.getLong("word"), r.getLong("bank"), r.getBoolean("review"),
                    r.getLong("due"), r.getBoolean("repeat"),
                    CardFlow.Draft(r.getBoolean("back"), r.getInt("grade")), durationMs)
            }
            val page = o.getInt("page")
            require(page in 0..cards.size)
            require(cards.map { it.uid }.distinct().size == cards.size)
            return StudySession(o.getString("key"), page, o.getInt("lastOrd"), o.getInt("repeatSeq"),
                o.getBoolean("hasMore"), cards)
        }
    }
}
