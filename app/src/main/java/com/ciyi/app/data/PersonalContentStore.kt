package com.ciyi.app.data

import org.json.JSONArray

internal class PersonalContentStore(private val db: JournalDatabase) {
    fun get(wordId: Long): PersonalWordContent? = getMany(listOf(wordId))[wordId]

    /** Bound well below SQLite's 999-parameter limit, including on older Android versions. */
    fun getMany(ids: Collection<Long>): Map<Long, PersonalWordContent> {
        require(ids.all { it > 0 }) { "单词 ID 必须为正数" }
        val result = LinkedHashMap<Long, PersonalWordContent>()
        ids.distinct().chunked(BIND_BATCH_SIZE).forEach { batch ->
            db.query("SELECT * FROM personal_word_content WHERE lexicon_id IN (${marks(batch.size)})", batch)
                .forEach { row -> result[(row.getValue("lexicon_id") as Number).toLong()] = content(row) }
        }
        return result
    }

    fun save(wordId: Long, content: PersonalWordContent, now: Long) {
        check(db.inTransaction) { "保存个人内容需要事务" }
        require(wordId > 0 && now >= 0) { "个人内容 ID 或时间无效" }
        content.validate()
        requireWordsExist(listOf(wordId))
        write(wordId, content, now)
    }

    fun conflicts(rows: JSONArray, lexicon: JSONArray): List<PersonalContentConflict> {
        val incoming = PersonalContentCodec.decodeRows(rows, PersonalContentCodec.lexiconIds(lexicon))
        val headwords = (0 until lexicon.length()).associate { index ->
            val row = lexicon.getJSONObject(index)
            val headword = row.get("headword")
            require(headword is String) { "headword 必须是字符串" }
            PersonalContentCodec.integer(row, "id") to headword
        }
        return incoming.mapNotNull { row ->
            val headword = headwords.getValue(row.wordId)
            // Match using the same SQLite collation as the lexicon's unique index/importer.
            val localRow = db.query(
                "SELECT p.* FROM lexicon l JOIN personal_word_content p ON p.lexicon_id=l.id " +
                    "WHERE l.headword=? COLLATE NOCASE", listOf(headword)
            ).singleOrNull() ?: return@mapNotNull null
            val local = content(localRow)
            if (local == row.content) null else PersonalContentConflict(row.wordId, headword, local, row.content)
        }
    }

    /** The caller owns the transaction and rolls it back if validation or any write fails. */
    fun restore(
        rows: JSONArray,
        lexMap: Map<Long, Long>,
        choices: Map<Long, PersonalContentChoice> = emptyMap()
    ) {
        check(db.inTransaction) { "恢复个人内容需要事务" }
        val incoming = PersonalContentCodec.decodeRows(rows, lexMap.keys)
        val targets = HashSet<Long>()
        val mapped = incoming.map { row ->
            val target = lexMap.getValue(row.wordId)
            require(target > 0 && targets.add(target)) { "个人内容单词映射无效或重复" }
            target to row
        }
        requireWordsExist(targets)
        val existing = getMany(targets)
        val bySourceId = incoming.associateBy { it.wordId }
        choices.forEach { (sourceId, choice) ->
            check(existing[lexMap[sourceId]] == choice.local && bySourceId[sourceId]?.content == choice.incoming) {
                "个人内容已变更，请重新确认（$sourceId）"
            }
        }
        val writes = mapped.filter { (target, row) ->
            val local = existing[target]
            when {
                local == null -> true
                local == row.content -> false
                else -> {
                    val choice = choices[row.wordId]
                    check(choice != null) { "个人内容冲突未选择，请重新确认（${row.wordId}）" }
                    choice.useIncoming
                }
            }
        }
        writes.forEach { (target, row) -> write(target, row.content, row.updatedAt) }
    }

    private fun requireWordsExist(ids: Collection<Long>) {
        ids.distinct().chunked(BIND_BATCH_SIZE).forEach { batch ->
            val found = db.query("SELECT id FROM lexicon WHERE id IN (${marks(batch.size)})", batch)
            require(found.size == batch.size) { "个人内容对应单词缺失" }
        }
    }

    private fun write(wordId: Long, content: PersonalWordContent, updatedAt: Long) {
        // An all-NULL/empty-note row is an explicit revert, not a deletion/tombstone omission.
        db.execute(
            "INSERT OR REPLACE INTO personal_word_content" +
                "(lexicon_id,meaning,example,example_zh,mnemonic,note,updated_at) VALUES(?,?,?,?,?,?,?)",
            listOf(wordId, content.meaning, content.example, content.exampleZh, content.mnemonic, content.note, updatedAt)
        )
    }

    private fun content(row: Map<String, Any?>): PersonalWordContent = PersonalWordContent(
        row["meaning"] as String?, row["example"] as String?, row["example_zh"] as String?,
        row["mnemonic"] as String?, row.getValue("note") as String
    ).also { it.validate() }

    private fun marks(count: Int): String = List(count) { "?" }.joinToString()

    private companion object {
        const val BIND_BATCH_SIZE = 500
    }
}
