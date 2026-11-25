package com.ciyi.app.data

import org.json.JSONArray

data class SpellAttempt(val key: String, val wordId: Long, val bankId: Long, val correct: Boolean,
                        val revealed: Boolean, val elapsedMs: Long, val at: Long)

internal class SpellingStore(private val db: JournalDatabase) {
    fun save(scope: String, state: SpellingState, attempt: SpellAttempt? = null) {
        check(db.inTransaction)
        if (attempt != null) record(attempt)
        db.execute("INSERT OR REPLACE INTO study_resume(scope,state) VALUES(?,?)", listOf(scope, state.encode()))
    }

    private fun record(attempt: SpellAttempt) {
        require(attempt.key.isNotBlank() && attempt.wordId > 0 && attempt.elapsedMs >= 0 && attempt.at >= 0)
        require(!attempt.revealed || !attempt.correct)
        val values = linkedMapOf<String, Any?>(
            "attempt_key" to attempt.key, "lexicon_id" to attempt.wordId, "bank_id" to attempt.bankId,
            "correct" to if (attempt.correct) 1 else 0, "revealed" to if (attempt.revealed) 1 else 0,
            "elapsed_ms" to attempt.elapsedMs, "at" to attempt.at)
        val existing = db.query("SELECT * FROM spell_log WHERE attempt_key=?", listOf(attempt.key)).singleOrNull()
        if (existing == null) db.insert("spell_log", values)
        else check(values.all { (key, value) ->
            if (value is Number) (existing[key] as? Number)?.toLong() == value.toLong() else existing[key] == value
        }) { "同一拼写记录存在冲突，操作已取消" }
    }

    fun restore(rows: JSONArray, wordIds: Map<Long, Long>, bankIds: Map<Long, Long>) {
        check(db.inTransaction)
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val bank = row.getLong("bank_id")
            record(SpellAttempt(row.getString("attempt_key"), wordIds.getValue(row.getLong("lexicon_id")),
                if (bank < 0) -1 else bankIds.getValue(bank), row.getInt("correct") == 1,
                row.getInt("revealed") == 1, row.getLong("elapsed_ms"), row.getLong("at")))
        }
    }

    companion object {
        /**
         * 标志位一律 CAST：Android 的 rawQuery 把选择参数全部绑成文本，而 SQLite 的类型序是
         * TEXT > INTEGER，`'-1'<0`、`'1'=1` 这类比较会恒假，导致分支选择整体反转。
         */
        val CANDIDATES = """
            SELECT l.id,COALESCE(bw.bank_id,-1),l.headword,l.phonetic,l.pos,l.meaning,l.example,
                   l.example_zh,l.mnemonic,COALESCE(bw.ord,0)
            FROM lexicon l
            LEFT JOIN bank_words bw ON bw.lexicon_id=l.id AND bw.bank_id=(
                SELECT b.bank_id FROM bank_words b WHERE b.lexicon_id=l.id
                ORDER BY CASE WHEN b.bank_id=? THEN 0 ELSE 1 END,b.bank_id LIMIT 1)
            LEFT JOIN progress p ON p.lexicon_id=l.id
            LEFT JOIN personal_word_content pc ON pc.lexicon_id=l.id
            LEFT JOIN (SELECT lexicon_id,COUNT(*) AS attempts,SUM(correct) AS right_count,MAX(at) AS last_at
                       FROM spell_log GROUP BY lexicon_id) s ON s.lexicon_id=l.id
            WHERE trim(COALESCE(pc.meaning,l.meaning))<>'' AND (CAST(? AS INTEGER)=0 OR l.tier=1)
              AND ((CAST(? AS INTEGER)<0 AND bw.bank_id=? AND p.state>0)
                OR (CAST(? AS INTEGER) >= 0 AND EXISTS(SELECT 1 FROM folder_items f WHERE f.lexicon_id=l.id AND f.folder_id=?)
                    AND (CAST(? AS INTEGER)=1 OR bw.bank_id=?)))
            ORDER BY CASE WHEN s.attempts IS NULL THEN 0 ELSE 1 END,
                     1.0*s.right_count/s.attempts,s.last_at,bw.ord,l.id LIMIT ?
        """.trimIndent()
    }
}
