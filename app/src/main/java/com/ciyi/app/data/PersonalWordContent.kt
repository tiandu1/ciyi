package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger

/** NULL uses the original lexicon field; an empty string deliberately hides it. */
data class PersonalWordContent(
    val meaning: String? = null,
    val example: String? = null,
    val exampleZh: String? = null,
    val mnemonic: String? = null,
    val note: String = ""
) {
    /** Shared UI/store/backup boundary check. Never truncate personal content. */
    fun validate() {
        listOf(meaning, example, exampleZh, mnemonic, note).forEach {
            require(it == null || it.length <= MAX_TEXT_LENGTH) { "个人内容每项不能超过 $MAX_TEXT_LENGTH 字" }
        }
    }

    companion object {
        const val MAX_TEXT_LENGTH = 20_000
    }
}

data class PersonalContentConflict(
    val sourceWordId: Long,
    val headword: String,
    val local: PersonalWordContent,
    val incoming: PersonalWordContent
)

/** Choices are keyed by the incoming backup's sourceWordId, not the remapped local ID. */
data class PersonalContentChoice(
    val local: PersonalWordContent,
    val incoming: PersonalWordContent,
    val useIncoming: Boolean
)

/** Pure JSON codec, shared by backup validation and transactional restoration. */
internal object PersonalContentCodec {
    data class Row(val wordId: Long, val content: PersonalWordContent, val updatedAt: Long)

    fun encode(wordId: Long, content: PersonalWordContent, updatedAt: Long): JSONObject {
        require(wordId > 0 && updatedAt >= 0) { "个人内容 ID 或时间无效" }
        content.validate()
        return JSONObject()
            .put("lexicon_id", wordId)
            .put("meaning", content.meaning ?: JSONObject.NULL)
            .put("example", content.example ?: JSONObject.NULL)
            .put("example_zh", content.exampleZh ?: JSONObject.NULL)
            .put("mnemonic", content.mnemonic ?: JSONObject.NULL)
            .put("note", content.note)
            .put("updated_at", updatedAt)
    }

    fun decode(row: JSONObject): Row {
        val wordId = integer(row, "lexicon_id")
        val updatedAt = integer(row, "updated_at")
        require(wordId > 0 && updatedAt >= 0) { "个人内容 ID 或时间无效" }
        val note = row.get("note")
        require(note is String) { "note 必须是字符串，不能为 NULL" }
        val content = PersonalWordContent(
            nullableText(row, "meaning"), nullableText(row, "example"),
            nullableText(row, "example_zh"), nullableText(row, "mnemonic"), note
        )
        content.validate()
        return Row(wordId, content, updatedAt)
    }

    fun decodeRows(rows: JSONArray, wordIds: Set<Long>): List<Row> {
        val seen = HashSet<Long>()
        return (0 until rows.length()).map { index ->
            val row = decode(rows.getJSONObject(index))
            require(seen.add(row.wordId)) { "个人内容存在重复单词 ID：${row.wordId}" }
            require(row.wordId in wordIds) { "个人内容对应单词缺失：${row.wordId}" }
            row
        }
    }

    fun lexiconIds(lexicon: JSONArray): Set<Long> {
        val ids = HashSet<Long>()
        for (i in 0 until lexicon.length()) {
            val id = integer(lexicon.getJSONObject(i), "id")
            require(id > 0 && ids.add(id)) { "词表存在无效或重复 ID" }
        }
        return ids
    }

    fun integer(row: JSONObject, key: String): Long = when (val value = row.get(key)) {
        is Byte, is Short, is Int, is Long -> (value as Number).toLong()
        is BigInteger -> value.toString().toLong()
        else -> throw IllegalArgumentException("$key 必须是整数")
    }

    private fun nullableText(row: JSONObject, key: String): String? {
        val value = row.get(key)
        if (value === JSONObject.NULL) return null
        require(value is String) { "$key 必须是字符串或 NULL" }
        return value
    }
}
