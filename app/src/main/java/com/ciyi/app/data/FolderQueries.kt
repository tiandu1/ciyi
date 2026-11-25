package com.ciyi.app.data

object FolderQueries {
    /** 标志位需 CAST，原因同 SpellingStore.CANDIDATES：设备端绑定参数恒为文本。 */
    val WORDS = """
        SELECT l.id,COALESCE(bw.bank_id,-1),l.headword,l.phonetic,l.pos,l.meaning,l.example,
               l.example_zh,l.mnemonic,COALESCE(bw.ord,0),
               COALESCE(p.state,0),COALESCE(p.interval_days,0),
               COALESCE(p.due_at,0),COALESCE(p.lapses,0),COALESCE(b.name,'未归属词库')
        FROM folder_items fi
        JOIN lexicon l ON l.id=fi.lexicon_id
        LEFT JOIN bank_words bw ON bw.lexicon_id=l.id AND bw.bank_id=(
            SELECT candidate.bank_id FROM bank_words candidate
            WHERE candidate.lexicon_id=l.id AND (CAST(? AS INTEGER)<0 OR candidate.bank_id=?)
            ORDER BY CASE WHEN candidate.bank_id=? THEN 0 ELSE 1 END,
                     candidate.ord,candidate.bank_id LIMIT 1
        )
        LEFT JOIN banks b ON b.id=bw.bank_id
        LEFT JOIN progress p ON p.lexicon_id=l.id
        WHERE fi.folder_id=? AND (CAST(? AS INTEGER)<0 OR bw.bank_id=?) AND (CAST(? AS INTEGER)=0 OR l.tier=1)
        ORDER BY fi.created_at DESC,l.id
    """.trimIndent()

    const val SET_DEFAULT = "UPDATE card_folders SET is_default=CASE WHEN id=? THEN 1 ELSE 0 END " +
        "WHERE EXISTS(SELECT 1 FROM card_folders WHERE id=?)"

    const val MATCH_FOLDER = "SELECT id FROM card_folders WHERE name=? AND created_at=? ORDER BY id"
}
