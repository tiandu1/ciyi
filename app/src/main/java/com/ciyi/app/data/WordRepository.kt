package com.ciyi.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ciyi.app.core.AchievementProgress
import com.ciyi.app.core.ActivityCounts
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.Csv
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.SearchText
import com.ciyi.app.core.ScheduleRows
import com.ciyi.app.core.Sm2
import java.io.BufferedReader
import java.io.InputStreamReader

/** 提醒判定所需的一次数据库快照；只暴露给同模块的只读入口。 */
internal data class ReminderDatabaseSnapshot(
    val dueCount: Int,
    val unlearnedWordCount: Int,
    val todayCounts: Pair<Int, Int>,
    val wordIdsByDay: Map<Long, Set<Long>>,
    val activityCountsByDay: Map<Long, ActivityCounts>,
    val activeSecondsByDay: Map<Long, Int>,
    val makeups: Set<Long>,
)

/**
 * 本地 SQLite 持久化（schema v11）。
 *
 * 一个单词在 lexicon 中全局只有一条；bank_words 只负责“这个词属于哪些词库、顺序如何”。
 * progress 与 review_log 都按 lexicon_id 记录，因此同一个词在不同词库共享学习进度。
 * progress 的活动列（state/interval_days/due_at）保存当前算法的值，sm2_* 与 fsrs_* 镜像列各自保留历史。
 */
class WordRepository(context: Context) {

    private val appContext = context.applicationContext
    private val helper = sharedHelper(appContext)
    private val assets = appContext.assets

    // ------------------------------------------------------------------ 建库与内置词库导入

    /**
     * 首次安装导入内置词库；词库包版本（manifest）高于库内版本时整包重建，
     * lexicon 与 progress 按词保留，因此升级不会丢学习进度。
     * @return 是否发生了词库升级（调用方据此清理旧的书签位置）
     */
    fun seedBuiltinIfNeeded(onProgress: (Float) -> Unit = {}): Boolean {
        val db = helper.writableDatabase
        // D-B5：启动兜底清理 cacheDir/packs 孤儿 .part/.zip（进程被杀/断电残留）；目录空则删。
        PackCacheCleanup.cleanup(java.io.File(appContext.cacheDir, "packs"))
        val packs = runCatching {
            assets.open(PackCatalog.MANIFEST_PATH).use { stream ->
                PackCatalog.parseManifest(String(stream.readBytes(), Charsets.UTF_8))
            }
        }.getOrNull()
        if (packs != null) return seedPacks(db, packs, onProgress)

        // 极端兜底（manifest 不可读 && 账本为空 && 0 库）：沿用旧内置导入 + demo；用户删光后不复活。
        val prefs = appContext.getSharedPreferences(PackSeedPolicy.PREFS_NAME, Context.MODE_PRIVATE)
        val fallback = PackSeedPolicy.fallbackDemoAllowed(
            manifestReadable = false,
            ledgerEmpty = PackSeedPolicy.ledgersFromPrefs(prefs.all).isEmpty(),
            bankCount = countBanks(db).toInt(),
        )
        if (!fallback) {
            onProgress(1f)
            return false
        }
        val builtin = listOf(
            BuiltinBank("cet4", "四级"),
            BuiltinBank("cet6", "六级"),
            BuiltinBank("kaoyan", "考研"),
            BuiltinBank("ielts", "雅思")
        )
        val existing = HashSet<String>().apply {
            db.rawQuery("SELECT code FROM banks WHERE builtin=1", null).use { c ->
                while (c.moveToNext()) add(c.getString(0))
            }
        }
        val missing = builtin.filter { it.code !in existing }
        val total = missing.size.coerceAtLeast(1)
        missing.forEachIndexed { index, bank ->
            val rows = readAsset(bank.code)
            if (rows.isNotEmpty()) {
                db.beginTransaction()
                try {
                    val bankId = upsertBank(db, bank.code, bank.name, builtin = true, version = 1)
                    insertWords(db, bankId, rows)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            onProgress((index + 1).toFloat() / total)
        }
        ensureDemoBank(db)
        return false
    }

    /**
     * WS5/B §4.1：按 ciyi_packs 账本决策（PackSeedPolicy）；用户删除后不复活，老用户同版本只记账本不重导。
     * 仅当发生了库版本升级（IMPORT 且 upgrade）返回 true，触发既有书签清理。
     */
    private fun seedPacks(
        db: SQLiteDatabase,
        packs: List<PackInfo>,
        onProgress: (Float) -> Unit
    ): Boolean {
        val prefs = appContext.getSharedPreferences(PackSeedPolicy.PREFS_NAME, Context.MODE_PRIVATE)
        val ledgers = PackSeedPolicy.ledgersFromPrefs(prefs.all)
        val local = db.rawQuery("SELECT code, version, builtin FROM banks", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(LocalPackState(c.getString(0), c.getInt(1), c.getInt(2) == 1))
                }
            }
        }
        val plan = PackSeedPolicy.plan(packs, local, ledgers)
        val byCode = packs.associateBy { it.code }
        val loaded = HashMap<String, List<PackRow>>()
        plan.filter { it.action == SeedAction.IMPORT }.forEach { decision ->
            val pack = byCode[decision.code] ?: return@forEach
            val rows = readPack(pack.file)
            if (rows.isNotEmpty()) loaded[decision.code] = rows
        }
        if (loaded.isEmpty()) {
            advanceLedgers(prefs, plan.filter { it.action != SeedAction.IMPORT })
            onProgress(1f)
            return false
        }
        val started = System.currentTimeMillis()
        val known = HashMap<String, Long>()
        db.rawQuery("SELECT id, headword FROM lexicon", null).use { c ->
            while (c.moveToNext()) known[c.getString(1).lowercase()] = c.getLong(0)
        }
        db.beginTransaction()
        try {
            loaded.entries.forEachIndexed { index, (code, rows) ->
                val pack = byCode.getValue(code)
                val bankId = upsertBank(db, pack.code, pack.name, builtin = true, version = pack.version)
                importRows(db, bankId, rows, known)
                onProgress((index + 1).toFloat() / loaded.size)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        // 仅对本次实际导入成功或无需导入的决策推进账本；读取资产失败的不推进，下次启动可重试。
        advanceLedgers(prefs, plan.filter { it.action != SeedAction.IMPORT || loaded.containsKey(it.code) })
        android.util.Log.i("ciyi", "builtin packs imported in ${System.currentTimeMillis() - started} ms")
        return plan.any { it.action == SeedAction.IMPORT && it.upgrade && loaded.containsKey(it.code) }
    }

    private fun advanceLedgers(
        prefs: android.content.SharedPreferences,
        decisions: List<SeedDecision>,
    ) {
        if (decisions.isEmpty()) return
        val editor = prefs.edit()
        decisions.forEach { editor.putInt(PackSeedPolicy.ledgerKey(it.code), it.nextLedger) }
        editor.apply()
    }

    private fun ensureDemoBank(db: SQLiteDatabase) {
        if (countBanks(db) != 0L) return
        // 极端兜底：资源缺失时也保证 App 可用
        db.beginTransaction()
        try {
            val id = upsertBank(db, "demo", "示例词库", builtin = true, version = 1)
            insertWords(db, id, fallbackWords())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun readPack(file: String): List<PackRow> = runCatching {
        assets.open("${PackCatalog.DIR}/$file").use { raw ->
            raw.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.mapNotNull { PackCatalog.parseRow(it) }
                    .distinctBy { it.headword.lowercase() }
                    .toList()
            }
        }
    }.getOrDefault(emptyList())

    /** 整包重建：解除旧关联后按新顺序重新挂载，lexicon/进度按词保留。 */
    private fun importRows(
        db: SQLiteDatabase,
        bankId: Long,
        rows: List<PackRow>,
        known: MutableMap<String, Long>
    ) {
        db.delete("bank_words", "bank_id=?", arrayOf(bankId.toString()))
        val insLex = db.compileStatement(
            "INSERT INTO lexicon(headword,phonetic,pos,meaning,example,example_zh,mnemonic,tier) " +
                "VALUES(?,?,?,?,?,?,?,?)"
        )
        val updLex = db.compileStatement(
            """UPDATE lexicon SET
                 phonetic = CASE WHEN trim(phonetic)='' THEN ?1 ELSE phonetic END,
                 pos = CASE WHEN trim(pos)='' THEN ?2 ELSE pos END,
                 meaning = CASE WHEN trim(meaning)='' THEN ?3 ELSE meaning END,
                 example = CASE WHEN trim(example)='' THEN ?4 ELSE example END,
                 example_zh = CASE WHEN trim(example_zh)='' THEN ?5 ELSE example_zh END,
                 mnemonic = CASE WHEN trim(mnemonic)='' THEN ?6 ELSE mnemonic END,
                 tier = CASE WHEN tier > ?7 THEN ?7 ELSE tier END
               WHERE id=?8""".trimIndent()
        )
        val insLink = db.compileStatement(
            "INSERT OR REPLACE INTO bank_words(bank_id,lexicon_id,ord) VALUES(?,?,?)"
        )
        insLex.use { ins ->
            updLex.use { upd ->
                insLink.use { link ->
                    rows.forEachIndexed { index, r ->
                        val key = r.headword.lowercase()
                        val existing = known[key]
                        val lexiconId = if (existing != null) {
                            upd.clearBindings()
                            upd.bindString(1, r.phonetic)
                            upd.bindString(2, r.pos)
                            upd.bindString(3, r.meaning)
                            upd.bindString(4, r.example)
                            upd.bindString(5, r.exampleZh)
                            upd.bindString(6, r.mnemonic)
                            upd.bindLong(7, r.tier.toLong())
                            upd.bindLong(8, existing)
                            upd.executeUpdateDelete()
                            existing
                        } else {
                            ins.clearBindings()
                            ins.bindString(1, r.headword)
                            ins.bindString(2, r.phonetic)
                            ins.bindString(3, r.pos)
                            ins.bindString(4, r.meaning)
                            ins.bindString(5, r.example)
                            ins.bindString(6, r.exampleZh)
                            ins.bindString(7, r.mnemonic)
                            ins.bindLong(8, r.tier.toLong())
                            val id = ins.executeInsert()
                            known[key] = id
                            id
                        }
                        link.clearBindings()
                        link.bindLong(1, bankId)
                        link.bindLong(2, lexiconId)
                        link.bindLong(3, index + 1L)
                        link.executeInsert()
                    }
                }
            }
        }
    }

    private data class BuiltinBank(val code: String, val name: String)

    private data class SeedWord(
        val word: String, val phonetic: String, val pos: String, val meaning: String,
        val example: String, val exampleZh: String, val mnemonic: String,
        /** 词库包显式给出的分层；为空时按字段完整度推断（自定义导入/恢复） */
        val tier: Int? = null
    )

    private fun readAsset(code: String): List<SeedWord> {
        val text = runCatching {
            assets.open("banks/$code.tsv").use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            }
        }.getOrNull() ?: return emptyList()

        return text.removePrefix("\uFEFF").lineSequence().mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val p = line.split('\t')
            if (p.size < 4) return@mapNotNull null
            val word = p[0].trim()
            if (word.isEmpty()) return@mapNotNull null
            SeedWord(
                word = word,
                phonetic = p.getOrNull(1)?.trim().orEmpty(),
                pos = p.getOrNull(2)?.trim().orEmpty(),
                meaning = p[3].trim(),
                example = p.getOrNull(4)?.trim().orEmpty(),
                exampleZh = p.getOrNull(5)?.trim().orEmpty(),
                mnemonic = p.getOrNull(6)?.trim().orEmpty()
            )
        }.distinctBy { it.word.lowercase() }.toList()
    }

    private fun fallbackWords(): List<SeedWord> = listOf(
        SeedWord("memory", "/ˈmeməri/", "n.", "记忆；记忆力", "She has a good memory for names.", "她很擅长记住名字。", "memor=记忆 + -y 名词后缀"),
        SeedWord("review", "/rɪˈvjuː/", "v./n.", "复习；回顾；评论", "I review new words before going to bed.", "我睡前复习新单词。", "re 再次 + view 看 → 再看一遍"),
        SeedWord("offline", "/ˌɒfˈlaɪn/", "adj./adv.", "离线的；离线地", "The app works offline without a network.", "这个应用没有网络也能离线使用。", "off 离开 + line 线路 → 离线"),
        SeedWord("interval", "/ˈɪntəvl/", "n.", "间隔；间歇", "Review the word after a short interval.", "隔一小段时间后再复习这个单词。", "inter 之间 + val 间隔"),
        SeedWord("gentle", "/ˈdʒentl/", "adj.", "温和的；轻柔的", "A gentle breeze passed through the room.", "一阵微风穿过房间。", "gen 出生 → 天生的温和")
    )

    private fun upsertBank(
        db: SQLiteDatabase,
        code: String,
        name: String,
        builtin: Boolean,
        version: Int = 1
    ): Long {
        db.rawQuery("SELECT id FROM banks WHERE code=?", arrayOf(code)).use { c ->
            if (c.moveToFirst()) {
                val id = c.getLong(0)
                db.update(
                    "banks",
                    ContentValues().apply {
                        put("name", name)
                        put("version", version)
                    },
                    "id=?",
                    arrayOf(id.toString())
                )
                return id
            }
        }
        val values = ContentValues().apply {
            put("code", code)
            put("name", name)
            put("builtin", if (builtin) 1 else 0)
            put("version", version)
            put("created_at", System.currentTimeMillis())
        }
        return db.insert("banks", null, values)
    }

    private fun insertWords(db: SQLiteDatabase, bankId: Long, rows: List<SeedWord>) {
        rows.distinctBy { it.word.lowercase() }.forEachIndexed { index, w ->
            val lexiconId = upsertLexicon(db, w)
            val link = ContentValues().apply {
                put("bank_id", bankId)
                put("lexicon_id", lexiconId)
                put("ord", index + 1)
            }
            db.insertWithOnConflict("bank_words", null, link, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    private fun upsertLexicon(
        db: SQLiteDatabase,
        w: SeedWord,
        known: MutableMap<String, Long>? = null
    ): Long {
        val key = w.word.lowercase()
        val existing = if (known != null) known[key] else lexiconId(db, w.word)
        val tier = w.tier ?: if (w.phonetic.isNotBlank() && w.meaning.isNotBlank() &&
            w.example.isNotBlank() && w.exampleZh.isNotBlank()
        ) 1 else 2
        if (existing != null) {
            // 只在原字段为空时补充，避免低质量导入覆盖已有完整内容
            db.execSQL(
                """UPDATE lexicon SET
                     phonetic = CASE WHEN trim(phonetic)='' THEN ? ELSE phonetic END,
                     pos = CASE WHEN trim(pos)='' THEN ? ELSE pos END,
                     meaning = CASE WHEN trim(meaning)='' THEN ? ELSE meaning END,
                     example = CASE WHEN trim(example)='' THEN ? ELSE example END,
                     example_zh = CASE WHEN trim(example_zh)='' THEN ? ELSE example_zh END,
                     mnemonic = CASE WHEN trim(mnemonic)='' THEN ? ELSE mnemonic END,
                     tier = CASE WHEN tier > ? THEN ? ELSE tier END
                   WHERE id=?""".trimIndent(),
                arrayOf<Any>(w.phonetic, w.pos, w.meaning, w.example, w.exampleZh, w.mnemonic,
                    tier, tier, existing.toString())
            )
            return existing
        }
        val values = ContentValues().apply {
            put("headword", w.word)
            put("phonetic", w.phonetic)
            put("pos", w.pos)
            put("meaning", w.meaning)
            put("example", w.example)
            put("example_zh", w.exampleZh)
            put("mnemonic", w.mnemonic)
            put("tier", tier)
        }
        val id = db.insertOrThrow("lexicon", null, values)
        known?.put(key, id)
        return id
    }

    private fun lexiconId(db: SQLiteDatabase, headword: String): Long? {
        db.rawQuery(
            "SELECT id FROM lexicon WHERE headword=? COLLATE NOCASE",
            arrayOf(headword)
        ).use { c -> if (c.moveToFirst()) return c.getLong(0) }
        return null
    }

    /** 1.28.4：返回待导入词中"库里已存在同名（忽略大小写）"的那批词头（小写键）。分块查询避 SQLite 变量上限。 */
    fun headwordKeysPresent(headwords: List<String>): Set<String> {
        val keys = headwords.map { it.lowercase().trim() }.filter { it.isNotEmpty() }.distinct()
        if (keys.isEmpty()) return emptySet()
        val found = HashSet<String>()
        val db = helper.readableDatabase
        keys.chunked(400).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            // 走 headword 列的 COLLATE NOCASE（命中 idx_lexicon_head），不在列上套 lower() 触发全表扫。
            db.rawQuery(
                "SELECT headword FROM lexicon WHERE headword IN ($placeholders)",
                chunk.toTypedArray()
            ).use { c -> while (c.moveToNext()) found += c.getString(0).lowercase() }
        }
        return found
    }

    /**
     * 结构化语境导入：仅当该词当前无语义项时写入，避免覆盖迁移回填或用户已有语境。
     * 义项／例句用随机 UUID 作稳定身份，position 从 0 递增。
     */
    private fun writeStructuredSenses(
        db: SQLiteDatabase,
        lexiconId: Long,
        senses: List<com.ciyi.app.core.WordImporter.ImportedSense>
    ) {
        val hasSenses = db.rawQuery(
            "SELECT 1 FROM word_senses WHERE lexicon_id=? LIMIT 1", arrayOf(lexiconId.toString())
        ).use { it.moveToFirst() }
        if (hasSenses) return
        senses.forEachIndexed { position, s ->
            val senseId = java.util.UUID.randomUUID().toString()
            db.execSQL(
                "INSERT INTO word_senses(id,lexicon_id,position,pos,definition,source,created_at) VALUES(?,?,?,?,?,?,?)",
                arrayOf<Any?>(senseId, lexiconId, position, s.pos, s.definition, s.source,
                    System.currentTimeMillis() / 1000)
            )
            s.examples.forEachIndexed { exPos, e ->
                db.execSQL(
                    "INSERT INTO sense_examples(id,sense_id,position,text,translation,source) VALUES(?,?,?,?,?,?)",
                    arrayOf<Any?>(java.util.UUID.randomUUID().toString(), senseId, exPos, e.text, e.translation, e.source)
                )
            }
        }
    }

    private fun countBanks(db: SQLiteDatabase): Long =
        db.rawQuery("SELECT COUNT(*) FROM banks", null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    // ------------------------------------------------------------------ 词库

    fun banks(): List<BankInfo> {
        val db = helper.readableDatabase
        val now = System.currentTimeMillis()
        val sql = """
            SELECT b.id,b.code,b.name,b.builtin,
              (SELECT COUNT(*) FROM bank_words bw WHERE bw.bank_id=b.id) AS total,
              (SELECT COUNT(*) FROM bank_words bw JOIN progress p ON p.lexicon_id=bw.lexicon_id
                 WHERE bw.bank_id=b.id AND p.state>0) AS learned,
              (SELECT COUNT(*) FROM bank_words bw JOIN progress p ON p.lexicon_id=bw.lexicon_id
                 WHERE bw.bank_id=b.id AND p.state>0 AND p.due_at<=?) AS due,
              (SELECT COUNT(*) FROM bank_words bw JOIN lexicon l ON l.id=bw.lexicon_id
                 WHERE bw.bank_id=b.id AND l.tier=1) AS core_total,
              (SELECT COUNT(*) FROM bank_words bw JOIN lexicon l ON l.id=bw.lexicon_id
                 JOIN progress p ON p.lexicon_id=bw.lexicon_id
                 WHERE bw.bank_id=b.id AND l.tier=1 AND p.state>0) AS core_learned,
              b.version AS version
            FROM banks b ORDER BY b.builtin DESC, b.id ASC
        """.trimIndent()
        val out = ArrayList<BankInfo>()
        db.rawQuery(sql, arrayOf(now.toString())).use { c ->
            while (c.moveToNext()) {
                out += BankInfo(
                    id = c.getLong(0),
                    code = c.getString(1),
                    name = c.getString(2),
                    builtin = c.getInt(3) == 1,
                    total = c.getInt(4),
                    learned = c.getInt(5),
                    due = c.getInt(6),
                    coreTotal = c.getInt(7),
                    coreLearned = c.getInt(8),
                    version = if (c.isNull(9)) 1 else c.getInt(9)
                )
            }
        }
        return out
    }

    /** 词库概览读数。`boundaryHour` 必须与每日目标的分界档一致，否则挂件「今日已复习」会与抽屉不同日切。 */
    fun stats(bankId: Long, coreOnly: Boolean, boundaryHour: Int): Stats {
        val db = helper.readableDatabase
        val now = System.currentTimeMillis()
        val startOfDay = DailyGoal.todayStart(now, boundaryHour)
        val core = if (coreOnly) " AND l.tier=1" else ""
        var total = 0; var learned = 0; var due = 0; var mastered = 0
        db.rawQuery(
            "SELECT COUNT(*) FROM bank_words bw JOIN lexicon l ON l.id=bw.lexicon_id " +
                "WHERE bw.bank_id=?$core",
            arrayOf(bankId.toString())
        ).use { c -> if (c.moveToFirst()) total = c.getInt(0) }
        db.rawQuery(
            "SELECT COUNT(*), " +
                "SUM(CASE WHEN p.due_at<=? THEN 1 ELSE 0 END), " +
                "SUM(CASE WHEN p.interval_days>=21 THEN 1 ELSE 0 END) " +
                "FROM bank_words bw JOIN lexicon l ON l.id=bw.lexicon_id " +
                "JOIN progress p ON p.lexicon_id=bw.lexicon_id " +
                "WHERE bw.bank_id=? AND p.state>0$core",
            arrayOf(now.toString(), bankId.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                learned = c.getInt(0)
                due = c.getInt(1)
                mastered = c.getInt(2)
            }
        }
        var today = 0
        val todaySql = if (coreOnly) {
            "SELECT COUNT(*) FROM review_log r JOIN lexicon l ON l.id=r.lexicon_id " +
                "WHERE r.bank_id=? AND r.at>=? AND l.tier=1"
        } else {
            "SELECT COUNT(*) FROM review_log WHERE bank_id=? AND at>=?"
        }
        db.rawQuery(todaySql, arrayOf(bankId.toString(), startOfDay.toString()))
            .use { c -> if (c.moveToFirst()) today = c.getInt(0) }
        return Stats(total, learned, due, today, mastered)
    }

    // ------------------------------------------------------------------ 刷词流

    fun newWords(bankId: Long, afterOrd: Int, limit: Int, coreOnly: Boolean = false): List<Word> {
        val db = helper.readableDatabase
        val core = if (coreOnly) " AND l.tier=1" else ""
        val sql = """
            SELECT l.id,bw.bank_id,l.headword,l.phonetic,l.pos,l.meaning,l.example,
                   l.example_zh,l.mnemonic,bw.ord
            FROM bank_words bw
            JOIN lexicon l ON l.id=bw.lexicon_id
            LEFT JOIN progress p ON p.lexicon_id=l.id
            WHERE bw.bank_id=? AND bw.ord>? AND (p.lexicon_id IS NULL OR p.state=0)$core
            ORDER BY bw.ord LIMIT ?
        """.trimIndent()
        return queryWords(db, sql, arrayOf(bankId.toString(), afterOrd.toString(), limit.toString()))
    }

    fun dueWords(bankId: Long, now: Long, limit: Int, coreOnly: Boolean = false): List<Pair<Word, Long>> {
        val db = helper.readableDatabase
        val core = if (coreOnly) " AND l.tier=1" else ""
        val sql = """
            SELECT l.id,bw.bank_id,l.headword,l.phonetic,l.pos,l.meaning,l.example,
                   l.example_zh,l.mnemonic,bw.ord,p.due_at
            FROM bank_words bw
            JOIN lexicon l ON l.id=bw.lexicon_id
            JOIN progress p ON p.lexicon_id=l.id
            WHERE bw.bank_id=? AND p.state>0 AND p.due_at<=?$core
            ORDER BY p.due_at ASC LIMIT ?
        """.trimIndent()
        val out = ArrayList<Pair<Word, Long>>()
        db.rawQuery(sql, arrayOf(bankId.toString(), now.toString(), limit.toString())).use { c ->
            while (c.moveToNext()) out += readWord(c) to c.getLong(10)
        }
        val withPersonal = attachPersonalContent(db, out, { it.first }) { row, word -> word to row.second }
        return attachSenses(db, withPersonal, { it.first }) { row, word -> word to row.second }
    }

    fun dueCount(bankId: Long, now: Long, coreOnly: Boolean = false): Int {
        val core = if (coreOnly) " AND l.tier=1" else ""
        return helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM bank_words bw JOIN progress p ON p.lexicon_id=bw.lexicon_id " +
                "JOIN lexicon l ON l.id=bw.lexicon_id " +
                "WHERE bw.bank_id=? AND p.state>0 AND p.due_at<=?$core",
            arrayOf(bankId.toString(), now.toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** 1.28.2 智能集合：按当前学习状态实时算出的动态视图（只读、不入库、不进备份）。 */
    fun smartCollections(bankId: Long, coreOnly: Boolean, now: Long): List<com.ciyi.app.core.SmartCollectionView> =
        smartCollection(helper.readableDatabase).views(bankId, coreOnly, now)

    /** 某智能集合命中的词 id（供点开列表）。 */
    fun smartCollectionWordIds(kind: com.ciyi.app.core.SmartCollectionKind, bankId: Long, coreOnly: Boolean, now: Long): List<Long> =
        smartCollection(helper.readableDatabase).wordIds(kind, bankId, coreOnly, now)

    /** 1.28.5：按 id 批量取词（分块 IN + 复用批量 personal/sense attach），替掉逐词 wordById 的 N+1。 */
    fun wordsByIds(ids: List<Long>, bankId: Long): List<Word> {
        if (ids.isEmpty()) return emptyList()
        val db = helper.readableDatabase
        val out = ArrayList<Word>(ids.size)
        ids.chunked(500).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val sql = "SELECT l.id,?,l.headword,l.phonetic,l.pos,l.meaning,l.example,l.example_zh,l.mnemonic,0 " +
                "FROM lexicon l WHERE l.id IN ($placeholders)"
            out += queryWords(db, sql, (listOf(bankId.toString()) + chunk.map { it.toString() }).toTypedArray())
        }
        val byId = out.associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    // ------------------------------------------------------------------ 批量编辑（1.28.3）

    /** 执行一次批量编辑（单事务），返回实际改动词数；同时落一份单步撤销快照。 */
    fun batchApply(request: com.ciyi.app.core.BatchRequest): Int {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val changed = batchEdit(db).apply(request)
            db.setTransactionSuccessful()
            return changed
        } finally { db.endTransaction() }
    }

    /** 是否存在可撤销的上一次批量操作。 */
    fun batchHasPendingUndo(): Boolean = batchEdit(helper.readableDatabase).hasPendingUndo()

    /** 整步撤销上一次批量操作，返回回退词数；无则 null。 */
    fun batchUndoLast(): Int? {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val reverted = batchEdit(db).undoLast()
            db.setTransactionSuccessful()
            return reverted
        } finally { db.endTransaction() }
    }

    /**
     * 1.26.2 自适应指标聚合：近 ADAPTIVE_WINDOW_DAYS 天本词库的 review_log grade 分布 → 正确率/遗忘率/日均完成/信号充足，
     * 叠加当前到期积压。当前新词/复习上限由调用方（ViewModel）从设置传入，便于引擎产出对照建议。
     */
    fun adaptiveMetrics(
        bankId: Long, coreOnly: Boolean, now: Long, currentNewLimit: Int, currentReviewLimit: Int
    ): com.ciyi.app.core.LearningMetrics {
        val since = now - ADAPTIVE_WINDOW_DAYS * 86_400_000L
        val core = if (coreOnly) " AND l.tier=1" else ""
        var again = 0; var hard = 0; var good = 0
        helper.readableDatabase.rawQuery(
            "SELECT CASE WHEN r.grade<=2 THEN 'a' WHEN r.grade<=4 THEN 'h' ELSE 'g' END AS bucket, COUNT(*) AS n " +
                "FROM review_log r JOIN lexicon l ON l.id=r.lexicon_id " +
                "WHERE r.bank_id=? AND r.at>=?$core GROUP BY bucket",
            arrayOf(bankId.toString(), since.toString())
        ).use { c ->
            while (c.moveToNext()) when (c.getString(0)) {
                "a" -> again = c.getInt(1); "h" -> hard = c.getInt(1); "g" -> good = c.getInt(1)
            }
        }
        val total = again + hard + good
        val accuracy = if (total > 0) (hard + good).toDouble() / total else 1.0
        val lapseRate = if (total > 0) again.toDouble() / total else 0.0
        val distinctCompleted = helper.readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT r.lexicon_id) FROM review_log r JOIN lexicon l ON l.id=r.lexicon_id " +
                "WHERE r.bank_id=? AND r.at>=?$core",
            arrayOf(bankId.toString(), since.toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        val avgDailyCompleted = distinctCompleted / ADAPTIVE_WINDOW_DAYS
        // 弱词信号：本词库内已学(state>0)词数与其中 lapses 达阈值的难词数。
        val learnedCount = helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM bank_words bw JOIN progress p ON p.lexicon_id=bw.lexicon_id " +
                "JOIN lexicon l ON l.id=bw.lexicon_id WHERE bw.bank_id=? AND p.state>0$core",
            arrayOf(bankId.toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        val leechCount = helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM bank_words bw JOIN progress p ON p.lexicon_id=bw.lexicon_id " +
                "JOIN lexicon l ON l.id=bw.lexicon_id WHERE bw.bank_id=? AND p.state>0 AND p.lapses>=? $core",
            arrayOf(bankId.toString(), ADAPTIVE_LEECH_MIN_LAPSES.toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        return com.ciyi.app.core.LearningMetrics(
            recentAccuracy = accuracy,
            lapseRate = lapseRate,
            overdueBacklog = dueCount(bankId, now, coreOnly),
            avgDailyCompleted = avgDailyCompleted,
            hasEnoughSignal = total >= ADAPTIVE_MIN_SIGNAL,
            currentNewLimit = currentNewLimit,
            currentReviewLimit = currentReviewLimit,
            leechCount = leechCount,
            learnedCount = learnedCount,
        )
    }

    fun wordById(lexiconId: Long, bankId: Long): Word? {
        val db = helper.readableDatabase
        return queryWords(
            db,
            """SELECT l.id,COALESCE(bw.bank_id,-1),l.headword,l.phonetic,l.pos,l.meaning,l.example,
                      l.example_zh,l.mnemonic,COALESCE(bw.ord,0)
               FROM lexicon l LEFT JOIN bank_words bw ON bw.lexicon_id=l.id AND bw.bank_id=?
               WHERE l.id=? AND (CAST(? AS INTEGER)<0 OR bw.bank_id IS NOT NULL)""",
            arrayOf(bankId.toString(), lexiconId.toString(), bankId.toString())
        ).firstOrNull()
    }

    private fun queryWords(db: SQLiteDatabase, sql: String, args: Array<String>): List<Word> {
        val out = ArrayList<Word>()
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out += readWord(c)
        }
        val withPersonal = attachPersonalContent(db, out, { it }) { _, word -> word }
        return attachSenses(db, withPersonal, { it }) { _, word -> word }
    }

    private fun personalContentStore(db: SQLiteDatabase) = PersonalContentStore(AndroidJournalDatabase(db))

    private fun <T> attachPersonalContent(
        db: SQLiteDatabase,
        rows: List<T>,
        wordOf: (T) -> Word,
        withWord: (T, Word) -> T
    ): List<T> {
        if (rows.isEmpty()) return rows
        val personal = personalContentStore(db).getMany(rows.map { wordOf(it).id })
        return rows.map { row ->
            val word = wordOf(row)
            withWord(row, word.copy(personal = personal[word.id]))
        }
    }

    fun personalContent(wordId: Long): PersonalWordContent? =
        personalContentStore(helper.readableDatabase).get(wordId)

    fun savePersonalContent(wordId: Long, content: PersonalWordContent) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val exists = db.rawQuery("SELECT 1 FROM lexicon WHERE id=?", arrayOf(wordId.toString()))
                .use { it.moveToFirst() }
            check(exists) { "单词不存在，无法保存个人内容" }
            personalContentStore(db).save(wordId, content, System.currentTimeMillis())
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    private fun readWord(c: android.database.Cursor) = Word(
        id = c.getLong(0),
        bankId = c.getLong(1),
        headword = c.getString(2),
        phonetic = c.getString(3),
        pos = c.getString(4),
        meaning = c.getString(5),
        example = c.getString(6),
        exampleZh = c.getString(7),
        mnemonic = c.getString(8),
        ord = c.getInt(9)
    )

    /** 按 lexicon_id 读取语境义项（含例句、标签），position 升序；无语境时返回空表。 */
    fun sensesOf(lexiconId: Long): List<Sense> =
        sensesForMany(helper.readableDatabase, listOf(lexiconId))[lexiconId].orEmpty()

    /**
     * 批量读取多词的语境义项，固定 3 条查询（义项/例句/标签），避免逐词 N+1。
     * 返回 lexicon_id → 义项列表（position 升序，例句/标签已挂载）。
     */
    private fun sensesForMany(db: SQLiteDatabase, lexiconIds: List<Long>): Map<Long, List<Sense>> {
        if (lexiconIds.isEmpty()) return emptyMap()
        val placeholders = lexiconIds.joinToString(",") { "?" }
        val byWord = LinkedHashMap<Long, MutableList<Sense>>()
        db.rawQuery(
            "SELECT id,lexicon_id,pos,definition,source,position FROM word_senses " +
                "WHERE lexicon_id IN ($placeholders) ORDER BY lexicon_id,position",
            lexiconIds.map { it.toString() }.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                val word = c.getLong(1)
                byWord.getOrPut(word) { ArrayList() } += Sense(
                    id = c.getString(0), pos = c.getString(2), definition = c.getString(3),
                    source = c.getString(4), position = c.getInt(5)
                )
            }
        }
        if (byWord.isEmpty()) return emptyMap()
        val allSenseIds = byWord.values.flatten().map { it.id }
        val sensePlaceholders = allSenseIds.joinToString(",") { "?" }
        val examples = HashMap<String, MutableList<SenseExample>>()
        val tags = HashMap<String, MutableList<String>>()
        db.rawQuery(
            "SELECT id,sense_id,text,translation,source,position FROM sense_examples " +
                "WHERE sense_id IN ($sensePlaceholders) ORDER BY position",
            allSenseIds.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                examples.getOrPut(c.getString(1)) { ArrayList() } += SenseExample(
                    id = c.getString(0), text = c.getString(2), translation = c.getString(3),
                    source = c.getString(4), position = c.getInt(5)
                )
            }
        }
        db.rawQuery(
            "SELECT sense_id,tag FROM sense_tags WHERE sense_id IN ($sensePlaceholders) ORDER BY tag",
            allSenseIds.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) tags.getOrPut(c.getString(0)) { ArrayList() } += c.getString(1)
        }
        return byWord.mapValues { (_, list) ->
            list.map { it.copy(examples = examples[it.id].orEmpty(), tags = tags[it.id].orEmpty()) }
        }
    }

    /** 批量把语境挂到 Word 列表上（与 attachPersonalContent 同构，固定 3 条查询）。 */
    private fun <T> attachSenses(db: SQLiteDatabase, rows: List<T>, wordOf: (T) -> Word, withWord: (T, Word) -> T): List<T> {
        if (rows.isEmpty()) return rows
        val senses = sensesForMany(db, rows.map { wordOf(it).id })
        return rows.map { row -> withWord(row, wordOf(row).copy(senses = senses[wordOf(row).id].orEmpty())) }
    }

    // ------------------------------------------------------------------ 记忆进度

    private fun readMemory(c: android.database.Cursor): Sm2.Memory =
        Sm2.Memory(c.getInt(0), c.getDouble(1), c.getInt(2), c.getInt(3), c.getInt(4))

    private fun snapshotOf(db: SQLiteDatabase, lexiconId: Long): ProgressSnapshot? {
        db.rawQuery(
            """SELECT state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade,
                      fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,
                      sm2_state,sm2_interval_days
               FROM progress WHERE lexicon_id=?""",
            arrayOf(lexiconId.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                return ProgressSnapshot(
                    c.getInt(0), c.getDouble(1), c.getInt(2), c.getInt(3), c.getInt(4),
                    c.getLong(5), c.getLong(6), c.getInt(7),
                    c.getInt(8), c.getDouble(9), c.getDouble(10), c.getInt(11), c.getLong(12),
                    c.getInt(13), c.getInt(14)
                )
            }
        }
        return null
    }

    fun memoryOf(lexiconId: Long): Sm2.Memory {
        helper.readableDatabase.rawQuery(
            "SELECT state,ease,interval_days,reps,lapses FROM progress WHERE lexicon_id=?",
            arrayOf(lexiconId.toString())
        ).use { c ->
            if (c.moveToFirst()) return readMemory(c)
        }
        return Sm2.Memory()
    }

    data class CardMark(val key: String, val wordId: Long, val bankId: Long, val grade: Int,
                        val at: Long, val practice: Boolean, val durationMs: Long? = null)

    private fun journal(db: SQLiteDatabase) = LearningJournal(AndroidJournalDatabase(db),
        snapshot = { snapshotOf(db, it) }, write = { id, state ->
            if (state == null) db.delete("progress", "lexicon_id=?", arrayOf(id.toString()))
            else writeProgress(db, id, state)
        })

    private fun undo(db: SQLiteDatabase) = UndoStack(AndroidJournalDatabase(db))

    private fun senseRecall(db: SQLiteDatabase) = SenseRecallStore(AndroidJournalDatabase(db))

    private fun smartCollection(db: SQLiteDatabase) = SmartCollectionStore(AndroidJournalDatabase(db))

    private fun batchEdit(db: SQLiteDatabase) = BatchEditStore(AndroidJournalDatabase(db))

    /** 记录一次对某义项的独立回忆；与整词排期无关，eventKey 幂等。 */
    fun recordSenseRecall(recall: SenseRecall) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            senseRecall(db).record(recall)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** 批量记录义项回忆（独立事务；与整词排期解耦，eventKey 幂等）。 */
    fun recordSenseRecalls(recalls: List<SenseRecall>) {
        if (recalls.isEmpty()) return
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            senseRecall(db).recordAll(recalls)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** 手动标记某义项回忆过：source=MANUAL，eventKey 由调用方生成（每次一条，可独立删除）。 */
    fun recordManualSenseRecall(senseId: String, lexiconId: Long, grade: Int, eventKey: String) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            senseRecall(db).record(SenseRecall(eventKey, senseId, lexiconId, grade,
                System.currentTimeMillis(), 0, RecallSource.MANUAL))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** 删除一条手动回忆记录（仅 MANUAL 可删）。返回删除行数。 */
    fun deleteManualSenseRecall(eventKey: String): Int {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val n = senseRecall(db).deleteManual(eventKey)
            db.setTransactionSuccessful()
            return n
        } finally { db.endTransaction() }
    }

    /** 按会话+卡前缀撤销义项回忆（独立事务）。 */
    fun revokeSenseRecalls(keyPrefix: String) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            senseRecall(db).revokePrefix(keyPrefix)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun revokeSenseRecall(eventKey: String) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            senseRecall(db).revoke(eventKey)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun senseRecalls(senseId: String, lexiconId: Long): List<SenseRecall> =
        senseRecall(helper.readableDatabase).recallsForSense(senseId, lexiconId)

    /** 撤销凭据与评分提交同事务落库；栈顶容量由 UndoStack 控制。同档重复提交没写库，不再另发凭据。 */
    fun saveStudy(scope: String, state: String, marks: List<CardMark> = emptyList()): List<ReviewHistory.Event> {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val events = MarkStudyStore(AndroidJournalDatabase(db)).saveStudy(scope, state, marks)
            db.setTransactionSuccessful()
            return events
        } finally { db.endTransaction() }
    }

    fun undoCount(): Int = undo(helper.readableDatabase).count()

    /** 1.7 及以前栈存在 Preferences 里，升级后第一次读取时搬进表，之后该键不再写入。 */
    fun importLegacyUndoStack(json: String?): Int {
        val entries = UndoStack.decodeLegacy(json)
        if (entries.isEmpty()) return 0
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val count = MarkStudyStore(AndroidJournalDatabase(db)).importLegacyUndoStack(json)
            db.setTransactionSuccessful()
            return count
        } finally { db.endTransaction() }
    }

    fun activeAlgorithm(): AlgoMode? =
        AlgorithmState.of(AndroidJournalDatabase(helper.readableDatabase))

    fun studyState(scope: String): String? = helper.readableDatabase.rawQuery(
        "SELECT state FROM study_resume WHERE scope=?", arrayOf(scope)
    ).use { if (it.moveToFirst()) it.getString(0) else null }

    fun clearStudy(scope: String) {
        helper.writableDatabase.delete("study_resume", "scope=?", arrayOf(scope))
    }

    /** 全部易失会话原文，按 scope 排序保证读数可复现；恢复确认前的实况提示用它。 */
    fun resumeRows(): List<Pair<String, String>> =
        helper.readableDatabase.rawQuery(
            "SELECT scope, state FROM study_resume ORDER BY scope", null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(0) to cursor.getString(1))
            }
        }

    fun studyEvents(sessionKey: String): List<ReviewHistory.Event> =
        journal(helper.readableDatabase).events("event_key LIKE ?", arrayOf("$sessionKey/%"))

    /**
     * 切换调度算法：活动列改由目标算法的状态重算 due。
     * 目标算法从未记录过时从另一算法播种（稳定度≈间隔、难度↔ease 线性映射），不重置进度。
     */
    fun switchAlgorithm(toFsrs: Boolean) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val rows = ArrayList<Pair<Long, ProgressSnapshot>>()
            db.rawQuery(
                """SELECT lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade,
                          fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,
                          sm2_state,sm2_interval_days FROM progress""",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    rows += c.getLong(0) to ProgressSnapshot(
                        c.getInt(1), c.getDouble(2), c.getInt(3), c.getInt(4), c.getInt(5),
                        c.getLong(6), c.getLong(7), c.getInt(8),
                        c.getInt(9), c.getDouble(10), c.getDouble(11), c.getInt(12), c.getLong(13),
                        c.getInt(14), c.getInt(15)
                    )
                }
            }
            rows.forEach { (id, _) ->
                journal(db).append(id, -1L, ReviewHistory.Kind.SWITCH, useFsrs = toFsrs)
            }
            db.execSQL("INSERT OR REPLACE INTO learning_meta(key,value) VALUES('algorithm',?)",
                arrayOf(if (toFsrs) AlgoMode.FSRS.name else AlgoMode.SM2.name))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 撤销栈顶记录：凭据出栈、改判重算与（回档时）补回凭据在同一事务内，失败则一起回滚。
     * 撤回一次改判后，原来那次评分仍欠一次撤销，所以把同一份凭据放回栈顶。
     */
    fun undoLatestMark(): UndoResult? {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val result = MarkStudyStore(AndroidJournalDatabase(db)).undoLatestMark()
            db.setTransactionSuccessful()
            return result
        } finally { db.endTransaction() }
    }

    /**
     * 放弃栈顶凭据：只把这条凭据移出栈，事件、评分与进度一行都不动。
     * 撤销守卫拒绝后又不留丢弃入口时，用户唯一的出路是重置或恢复备份清栈。
     */
    fun discardLatestMark(): UndoEntry? {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val entry = MarkStudyStore(AndroidJournalDatabase(db)).discardLatestMark()
            db.setTransactionSuccessful()
            return entry
        } finally { db.endTransaction() }
    }

    private fun history(db: SQLiteDatabase) =
        HistoryStore(AndroidJournalDatabase(db), journal(db), undo(db))

    /** 学习记录列表：筛选与分页见 [HistoryStore.rows]。 */
    fun history(
        bankId: Long? = null,
        query: String = "",
        sinceAt: Long? = null,
        onlyCorrected: Boolean = false,
        includeSystem: Boolean = false,
        limit: Int = HistoryStore.DEFAULT_LIMIT,
        offset: Int = 0,
        untilAt: Long? = null,
        coreOnly: Boolean = false
    ): List<HistoryRow> = history(helper.readableDatabase)
        .rows(bankId, query, sinceAt, onlyCorrected, includeSystem, limit, offset, untilAt, coreOnly)

    /** 纠正当时的误标：改档位、保留原时间、不新增学习次数，见 [HistoryStore.amend]。 */
    fun amendStoredMark(eventKey: String, grade: Int, now: Long = System.currentTimeMillis()): Boolean {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val amended = history(db).amend(eventKey, grade, now)
            if (amended) db.setTransactionSuccessful()
            return amended
        } finally { db.endTransaction() }
    }

    /** 现在重新复习：追加一条新复习事件并重算排期，见 [HistoryStore.reviewNow]。 */
    fun reviewWordNow(lexiconId: Long, bankId: Long, grade: Int,
                      at: Long = System.currentTimeMillis()): ReviewHistory.Event {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val useFsrs = AlgorithmState.useFsrs(AndroidJournalDatabase(db))
            val event = history(db).reviewNow(lexiconId, bankId, grade, useFsrs, at)
            db.setTransactionSuccessful()
            return event
        } finally { db.endTransaction() }
    }

    fun resetBankProgress(bankId: Long) {
        val db = helper.writableDatabase
        // R1-PERF-04：快照在写事务外完成，避免事务持锁期间同步 dump 17 表 + gzip 写盘。
        AutoBackup.snapshotV2(appContext, db, "before-reset")
        db.beginTransaction()
        try {
            val where = "lexicon_id IN (SELECT lexicon_id FROM bank_words WHERE bank_id=?)"
            val args = arrayOf(bankId.toString())
            db.delete("progress", where, args)
            db.delete("review_log", where, args)
            db.delete("learning_events", where, args)
            db.delete("study_resume", null, null)
            clearUndoHistory(AndroidJournalDatabase(db))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ------------------------------------------------------------------ 统计明细

    /** 今日 [新学, 复习] 次数；按首次评分估算，重复卡可能计入复习。日切与每日目标同用 `boundaryHour`。 */
    fun todayCounts(bankId: Long, coreOnly: Boolean, boundaryHour: Int): Pair<Int, Int> =
        todayCountsAt(helper.readableDatabase, bankId, coreOnly, boundaryHour, System.currentTimeMillis())

    private fun todayCountsAt(
        db: SQLiteDatabase,
        bankId: Long,
        coreOnly: Boolean,
        boundaryHour: Int,
        now: Long,
    ): Pair<Int, Int> {
        return db.rawQuery(
            TodayCountsQuery.sql(coreOnly),
            TodayCountsQuery.args(bankId, boundaryHour, now),
        ).use { c ->
            if (c.moveToFirst()) c.getInt(0) to c.getInt(1) else 0 to 0
        }
    }

    fun statisticsReport(bankId: Long, coreOnly: Boolean, boundaryHour: Int, masteryDays: Int): StatisticsReport =
        StatisticsStore(AndroidJournalDatabase(helper.readableDatabase))
            .report(bankId, coreOnly, boundaryHour, days = 188, masteryDays = masteryDays)

    fun statisticsCoverage(bankId: Long?, coreOnly: Boolean, masteryDays: Int): List<StatisticsCoverage> =
        StatisticsStore(AndroidJournalDatabase(helper.readableDatabase)).coverage(bankId, coreOnly, masteryDays)

    // ------------------------------------------------------------------ 每日目标

    /**
     * 跨词库去重的日学习词 id 集合，按业务日（分界小时可设）分桶；只统计未撤销的复习与专项练习事件。
     * 词数视图与挑战的跨天并集都由调用方从这一份派生，两处必然读到同一批事件；`untilAt` 之后（含未来时刻）的记录不计入。
     */
    fun wordIdsByDay(boundaryHour: Int, sinceAt: Long, untilAt: Long): Map<Long, Set<Long>> =
        DailyGoalStore(AndroidJournalDatabase(helper.readableDatabase)).wordIdsByDay(boundaryHour, sinceAt, untilAt)

    /** 原始活动分类读数；是否计入目标由本机权重策略决定，不改变挑战使用的词 id 并集。 */
    fun activityCountsByDay(boundaryHour: Int, sinceAt: Long, untilAt: Long): Map<Long, ActivityCounts> =
        DailyGoalStore(AndroidJournalDatabase(helper.readableDatabase)).activityCountsByDay(boundaryHour, sinceAt, untilAt)

    /** 每日有效学习秒数（逐条封顶后求和）；只返回至少记到一条时长的日子，拼写时长不参与。 */
    fun activeSecondsByDay(boundaryHour: Int, sinceAt: Long, untilAt: Long): Map<Long, Int> =
        DailyGoalStore(AndroidJournalDatabase(helper.readableDatabase)).activeSecondsByDay(boundaryHour, sinceAt, untilAt)

    /** 已补签的业务日集合。 */
    fun makeups(): Set<Long> = DailyGoalStore(AndroidJournalDatabase(helper.readableDatabase)).makeups()

    /** 提醒到点判定的一次只读快照；词库读数与全局目标读数共享同一个 SQLite 事务。 */
    internal fun reminderSnapshot(
        bankId: Long,
        coreOnly: Boolean,
        boundaryHour: Int,
        now: Long,
    ): ReminderDatabaseSnapshot {
        val db = helper.readableDatabase
        val journal = AndroidJournalDatabase(db)
        return journal.readSnapshot {
            val goals = DailyGoalStore(journal)
            val bankCounts = if (bankId >= 0L) {
                reminderBankCounts(db, bankId, coreOnly, now)
            } else {
                0 to 0
            }
            ReminderDatabaseSnapshot(
                dueCount = bankCounts.first,
                unlearnedWordCount = bankCounts.second,
                todayCounts = if (bankId >= 0L) {
                    todayCountsAt(db, bankId, coreOnly, boundaryHour, now)
                } else {
                    0 to 0
                },
                wordIdsByDay = goals.wordIdsByDay(boundaryHour, sinceAt = 0L, untilAt = now),
                activityCountsByDay = goals.activityCountsByDay(boundaryHour, sinceAt = 0L, untilAt = now),
                activeSecondsByDay = goals.activeSecondsByDay(boundaryHour, sinceAt = 0L, untilAt = now),
                makeups = goals.makeups(),
            )
        }
    }

    private fun reminderBankCounts(
        db: SQLiteDatabase,
        bankId: Long,
        coreOnly: Boolean,
        now: Long,
    ): Pair<Int, Int> {
        val core = if (coreOnly) " AND l.tier=1" else ""
        val sql = """
            SELECT
              (SELECT COUNT(*)
                 FROM bank_words bw
                 JOIN progress p ON p.lexicon_id=bw.lexicon_id
                 JOIN lexicon l ON l.id=bw.lexicon_id
                WHERE bw.bank_id=? AND p.state>0 AND p.due_at<=?$core) AS due_count,
              (SELECT COUNT(*)
                 FROM bank_words bw
                 JOIN lexicon l ON l.id=bw.lexicon_id
                 LEFT JOIN progress p ON p.lexicon_id=l.id
                WHERE bw.bank_id=? AND (p.lexicon_id IS NULL OR p.state=0)$core) AS unlearned_count
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(bankId.toString(), now.toString(), bankId.toString())).use { c ->
            if (c.moveToFirst()) c.getInt(0) to c.getInt(1) else 0 to 0
        }
    }

    /** 给某天补一次打卡展示；该日已有打卡记录或补过则返回 false，不写任何学习记录。 */
    fun addMakeup(day: Long): Boolean {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val ok = DailyGoalStore(AndroidJournalDatabase(db)).addMakeup(day)
            db.setTransactionSuccessful()
            return ok
        } finally { db.endTransaction() }
    }

    fun removeMakeup(day: Long): Boolean {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val ok = DailyGoalStore(AndroidJournalDatabase(db)).removeMakeup(day)
            db.setTransactionSuccessful()
            return ok
        } finally { db.endTransaction() }
    }

    /** 拼写练习候选：当前词库中有释义的词，随机取 [limit] 个。 */
    fun spellCandidates(bankId: Long, coreOnly: Boolean = false, limit: Int = 60,
                        folderId: Long = -1, allBanks: Boolean = true): List<Word> =
        queryWords(helper.readableDatabase, SpellingStore.CANDIDATES,
            arrayOf(bankId, if (coreOnly) 1L else 0L, folderId, bankId, folderId, folderId,
                if (allBanks) 1L else 0L, bankId, limit.toLong())
                .map { it.toString() }.toTypedArray())

    fun saveSpelling(scope: String, state: SpellingState, attempt: SpellAttempt? = null) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            SpellingStore(AndroidJournalDatabase(db)).save(scope, state, attempt)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** 按 id 列表取搜索行，顺序与 [ids] 一致；用于「最近查看」。 */
    fun hitsForIds(ids: List<Long>, preferredBankId: Long): List<SearchHit> {
        if (ids.isEmpty()) return emptyList()
        val placeholders = ids.joinToString(",") { "?" }
        val args = ArrayList<String>(ids.size + 1)
        ids.forEach { args += it.toString() }
        args += preferredBankId.toString()
        val sql = """
            SELECT l.id,bw.bank_id,l.headword,l.phonetic,l.pos,l.meaning,l.example,
                   l.example_zh,l.mnemonic,bw.ord,
                   COALESCE(p.state,0),COALESCE(p.interval_days,0),
                   COALESCE(p.due_at,0),COALESCE(p.lapses,0),b.name
            FROM lexicon l
            JOIN bank_words bw ON bw.lexicon_id=l.id
            JOIN banks b ON b.id=bw.bank_id
            LEFT JOIN progress p ON p.lexicon_id=l.id
            WHERE l.id IN ($placeholders)
            ORDER BY CASE WHEN bw.bank_id=? THEN 0 ELSE 1 END, bw.ord
        """.trimIndent()
        val byId = LinkedHashMap<Long, SearchHit>()
        val db = helper.readableDatabase
        db.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                if (byId.containsKey(id)) continue
                byId[id] = SearchHit(
                    word = readWord(c),
                    bankName = c.getString(14),
                    state = c.getInt(10),
                    intervalDays = c.getInt(11),
                    dueAt = c.getLong(12),
                    lapses = c.getInt(13)
                )
            }
        }
        return attachPersonalContent(db, ids.mapNotNull { byId[it] }, { it.word }) { row, word ->
            row.copy(word = word)
        }
    }

    // ------------------------------------------------------------------ 搜索

    fun search(rawQuery: String, bankId: Long, limit: Int = 60): List<SearchHit> {
        val q = SearchText.normalize(rawQuery)
        if (q.isEmpty()) return emptyList()
        val escaped = SearchText.escapeLike(q)
        val prefix = "$escaped%"
        val contains = "%$escaped%"
        val sql = """
            SELECT l.id,bw.bank_id,l.headword,l.phonetic,l.pos,l.meaning,l.example,
                   l.example_zh,l.mnemonic,bw.ord,
                   COALESCE(p.state,0),COALESCE(p.interval_days,0),
                   COALESCE(p.due_at,0),COALESCE(p.lapses,0),b.name
            FROM lexicon l
            JOIN bank_words bw ON bw.lexicon_id=l.id
            JOIN banks b ON b.id=bw.bank_id
            LEFT JOIN progress p ON p.lexicon_id=l.id
            LEFT JOIN personal_word_content pc ON pc.lexicon_id=l.id
            WHERE l.headword LIKE ? ESCAPE '\' OR COALESCE(pc.meaning,l.meaning) LIKE ? ESCAPE '\'
            ORDER BY CASE
                       WHEN l.headword = ? COLLATE NOCASE THEN 0
                       WHEN l.headword LIKE ? ESCAPE '\' THEN 1
                       WHEN l.headword LIKE ? ESCAPE '\' THEN 2
                       ELSE 3 END,
                     CASE WHEN bw.bank_id=? THEN 0 ELSE 1 END,
                     length(l.headword), l.headword COLLATE NOCASE
            LIMIT ?
        """.trimIndent()
        val args = arrayOf(
            contains, contains, q, prefix, contains, bankId.toString(), (limit * 3).toString()
        )
        val out = ArrayList<SearchHit>(limit)
        val seen = HashSet<Long>()
        val db = helper.readableDatabase
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext() && out.size < limit) {
                if (!seen.add(c.getLong(0))) continue
                out += SearchHit(
                    word = readWord(c),
                    bankName = c.getString(14),
                    state = c.getInt(10),
                    intervalDays = c.getInt(11),
                    dueAt = c.getLong(12),
                    lapses = c.getInt(13)
                )
            }
        }
        return attachPersonalContent(db, out, { it.word }) { row, word -> row.copy(word = word) }
    }

    fun wordDetail(lexiconId: Long, preferredBankId: Long): WordDetail? {
        val db = helper.readableDatabase
        val word = wordById(lexiconId, preferredBankId) ?: queryWords(
            db,
            """SELECT l.id,COALESCE(bw.bank_id,-1),l.headword,l.phonetic,l.pos,l.meaning,l.example,
                      l.example_zh,l.mnemonic,COALESCE(bw.ord,0)
               FROM lexicon l LEFT JOIN bank_words bw ON bw.lexicon_id=l.id
               WHERE l.id=? ORDER BY bw.ord,bw.bank_id LIMIT 1""",
            arrayOf(lexiconId.toString())
        ).firstOrNull() ?: return null

        var state = 0; var interval = 0; var reps = 0; var lapses = 0
        var ease = 2.5; var dueAt = 0L; var lastReviewAt = 0L; var lastGrade = -1
        db.rawQuery(
            "SELECT state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade " +
                "FROM progress WHERE lexicon_id=?",
            arrayOf(lexiconId.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                state = c.getInt(0)
                ease = c.getDouble(1)
                interval = c.getInt(2)
                reps = c.getInt(3)
                lapses = c.getInt(4)
                dueAt = c.getLong(5)
                lastReviewAt = c.getLong(6)
                lastGrade = c.getInt(7)
            }
        }
        val banks = ArrayList<Pair<Long, String>>()
        db.rawQuery(
            "SELECT b.id,b.name FROM bank_words bw JOIN banks b ON b.id=bw.bank_id " +
                "WHERE bw.lexicon_id=? ORDER BY b.builtin DESC, b.id",
            arrayOf(lexiconId.toString())
        ).use { c ->
            while (c.moveToNext()) banks += c.getLong(0) to c.getString(1)
        }
        val logs = ArrayList<WordLog>()
        db.rawQuery(
            "SELECT grade,at FROM review_log WHERE lexicon_id=? ORDER BY at DESC LIMIT 8",
            arrayOf(lexiconId.toString())
        ).use { c ->
            while (c.moveToNext()) logs += WordLog(c.getInt(0), c.getLong(1))
        }
        val senseRecalls = senseRecall(db).statsForWord(lexiconId)
        val tags = ArrayList<String>()
        db.rawQuery(
            "SELECT tag FROM word_tags WHERE lexicon_id=? ORDER BY tag", arrayOf(lexiconId.toString())
        ).use { c -> while (c.moveToNext()) tags += c.getString(0) }
        return WordDetail(
            word = word, state = state, intervalDays = interval, reps = reps, lapses = lapses,
            ease = ease, dueAt = dueAt, lastReviewAt = lastReviewAt, lastGrade = lastGrade,
            banks = banks, logs = logs, folderIds = foldersOf(lexiconId), senseRecalls = senseRecalls,
            manualRecalls = senseRecall(db).manualEventsForWord(lexiconId),
            tags = tags
        )
    }

    // ------------------------------------------------------------------ 卡片夹

    fun folders(): List<CardFolder> {
        val out = ArrayList<CardFolder>()
        helper.readableDatabase.rawQuery(
            """SELECT f.id,f.name,f.is_default,f.created_at,
                      (SELECT COUNT(*) FROM folder_items fi WHERE fi.folder_id=f.id)
               FROM card_folders f ORDER BY f.is_default DESC, f.sort, f.id""",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += CardFolder(c.getLong(0), c.getString(1), c.getInt(2) == 1, c.getLong(3), c.getInt(4))
            }
        }
        return out
    }

    fun defaultFolderId(): Long {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val id = defaultFolderIdIn(db)
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun createFolder(name: String, now: Long = System.currentTimeMillis()): Long {
        return helper.writableDatabase.insertOrThrow(
            "card_folders", null,
            ContentValues().apply {
                put("name", name.trim().take(24).ifBlank { MigrationV5.DEFAULT_FOLDER_NAME })
                put("is_default", 0)
                put("created_at", now)
                put("sort", now / 1000)
            }
        )
    }

    fun renameFolder(folderId: Long, name: String) {
        val clean = name.trim().take(24)
        if (clean.isEmpty()) return
        helper.writableDatabase.update(
            "card_folders", ContentValues().apply { put("name", clean) },
            "id=?", arrayOf(folderId.toString())
        )
    }

    fun setDefaultFolder(folderId: Long) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.execSQL(FolderQueries.SET_DEFAULT, arrayOf(folderId, folderId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** 默认夹不能删；删除只移除归属关系，不动单词与进度。 */
    fun deleteFolder(folderId: Long): Boolean {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.rawQuery("SELECT is_default FROM card_folders WHERE id=?", arrayOf(folderId.toString())).use { c ->
                if (!c.moveToFirst() || c.getInt(0) == 1) return false
            }
            db.delete("folder_items", "folder_id=?", arrayOf(folderId.toString()))
            db.delete("card_folders", "id=?", arrayOf(folderId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return true
    }

    fun foldersOf(lexiconId: Long): Set<Long> {
        val out = LinkedHashSet<Long>()
        helper.readableDatabase.rawQuery(
            "SELECT folder_id FROM folder_items WHERE lexicon_id=?", arrayOf(lexiconId.toString())
        ).use { c -> while (c.moveToNext()) out += c.getLong(0) }
        return out
    }

    // ------------------------------------------------------------------ 词级标签（1.28.1）

    /** @return true 新增标签；false 该词已有此标签。空/纯空白标签拒绝。 */
    fun addWordTag(lexiconId: Long, tag: String): Boolean {
        val t = tag.trim()
        require(t.isNotEmpty()) { "标签不能为空" }
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val inserted = db.insertWithOnConflict(
                "word_tags", null,
                android.content.ContentValues().apply { put("lexicon_id", lexiconId); put("tag", t) },
                SQLiteDatabase.CONFLICT_IGNORE
            ) != -1L
            db.setTransactionSuccessful()
            return inserted
        } finally { db.endTransaction() }
    }

    fun removeWordTag(lexiconId: Long, tag: String) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("word_tags", "lexicon_id=? AND tag=?", arrayOf(lexiconId.toString(), tag.trim()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun tagsForWord(lexiconId: Long): List<String> {
        val out = ArrayList<String>()
        helper.readableDatabase.rawQuery(
            "SELECT tag FROM word_tags WHERE lexicon_id=? ORDER BY tag", arrayOf(lexiconId.toString())
        ).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /** 全部去重标签（按使用频次降序、再按字母）。供筛选与智能集合候选。 */
    fun allTags(): List<String> {
        val out = ArrayList<String>()
        helper.readableDatabase.rawQuery(
            "SELECT tag FROM word_tags GROUP BY tag ORDER BY COUNT(*) DESC, tag", null
        ).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /** 某标签下的词 id（按词头序）。 */
    fun lexiconIdsByTag(tag: String): List<Long> {
        val out = ArrayList<Long>()
        helper.readableDatabase.rawQuery(
            "SELECT wt.lexicon_id FROM word_tags wt JOIN lexicon l ON l.id=wt.lexicon_id " +
                "WHERE wt.tag=? ORDER BY l.headword", arrayOf(tag.trim())
        ).use { c -> while (c.moveToNext()) out += c.getLong(0) }
        return out
    }

    /** 给一批词批量加同一标签（1.28.3 批量编辑底座），返回新增数。 */
    fun addTagToWords(lexiconIds: List<Long>, tag: String): Int {
        val t = tag.trim()
        if (t.isEmpty() || lexiconIds.isEmpty()) return 0
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            var added = 0
            for (id in lexiconIds) {
                val r = db.insertWithOnConflict(
                    "word_tags", null,
                    android.content.ContentValues().apply { put("lexicon_id", id); put("tag", t) },
                    SQLiteDatabase.CONFLICT_IGNORE
                )
                if (r != -1L) added++
            }
            db.setTransactionSuccessful()
            return added
        } finally { db.endTransaction() }
    }

    /** @return true 新放入；false 之前就在这个夹里。 */
    fun addToFolder(folderId: Long, lexiconId: Long, now: Long = System.currentTimeMillis()): Boolean {
        val inserted = helper.writableDatabase.insertWithOnConflict(
            "folder_items", null,
            ContentValues().apply {
                put("folder_id", folderId)
                put("lexicon_id", lexiconId)
                put("created_at", now)
            },
            SQLiteDatabase.CONFLICT_IGNORE
        )
        return inserted != -1L
    }

    fun addToDefaultFolder(wordIds: List<Long>) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val folder = defaultFolderIdIn(db)
            val now = System.currentTimeMillis()
            wordIds.forEach { word ->
                db.execSQL("INSERT OR IGNORE INTO folder_items(folder_id,lexicon_id,created_at) VALUES(?,?,?)",
                    arrayOf(folder, word, now))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun removeFromFolder(folderId: Long, lexiconId: Long) {
        helper.writableDatabase.delete(
            "folder_items", "folder_id=? AND lexicon_id=?",
            arrayOf(folderId.toString(), lexiconId.toString())
        )
    }

    fun folderItemCount(): Int {
        helper.readableDatabase.rawQuery("SELECT COUNT(DISTINCT lexicon_id) FROM folder_items", null)
            .use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun folderWords(
        folderId: Long,
        bankId: Long,
        preferredBankId: Long,
        coreOnly: Boolean = false
    ): List<SearchHit> {
        val args = arrayOf(bankId, bankId, preferredBankId, folderId, bankId, bankId,
            if (coreOnly) 1L else 0L).map { it.toString() }.toTypedArray()
        val out = ArrayList<SearchHit>()
        val db = helper.readableDatabase
        db.rawQuery(FolderQueries.WORDS, args).use { c ->
            while (c.moveToNext()) {
                out += SearchHit(
                    word = readWord(c), bankName = c.getString(14),
                    state = c.getInt(10), intervalDays = c.getInt(11),
                    dueAt = c.getLong(12), lapses = c.getInt(13)
                )
            }
        }
        return attachPersonalContent(db, out, { it.word }) { row, word -> row.copy(word = word) }
    }

    // ------------------------------------------------------------------ 难词（leech）

    fun leechWords(
        bankId: Long,
        minLapses: Int,
        coreOnly: Boolean,
        ignored: Set<Long>
    ): List<LeechWord> {
        val core = if (coreOnly) " AND l.tier=1" else ""
        val sql = """
            SELECT l.id,bw.bank_id,l.headword,l.phonetic,l.pos,l.meaning,l.example,
                   l.example_zh,l.mnemonic,bw.ord,p.lapses,p.ease,p.interval_days,p.due_at
            FROM bank_words bw
            JOIN lexicon l ON l.id=bw.lexicon_id
            JOIN progress p ON p.lexicon_id=l.id
            WHERE bw.bank_id=? AND p.state>0 AND p.lapses>=?$core
            ORDER BY p.lapses DESC, p.due_at ASC, l.headword COLLATE NOCASE
            LIMIT 400
        """.trimIndent()
        val out = ArrayList<LeechWord>()
        val db = helper.readableDatabase
        db.rawQuery(
            sql, arrayOf(bankId.toString(), minLapses.toString())
        ).use { c ->
            while (c.moveToNext() && out.size < 200) {
                val word = readWord(c)
                if (word.id in ignored) continue
                out += LeechWord(word, c.getInt(10), c.getDouble(11), c.getInt(12), c.getLong(13))
            }
        }
        return attachPersonalContent(db, out, { it.word }) { row, word -> row.copy(word = word) }
    }

    /** 降低难度：ease -0.25、间隔改为 1 天并立即到期，同时清零 lapses 使其退出难词列表。 */
    fun softenLeech(lexiconId: Long, now: Long) = changeMemory(lexiconId, ReviewHistory.Kind.SOFTEN, now)

    fun resetWordProgress(lexiconId: Long) = changeMemory(lexiconId, ReviewHistory.Kind.RESET)

    private fun changeMemory(lexiconId: Long, kind: ReviewHistory.Kind, now: Long = System.currentTimeMillis()) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            journal(db).append(lexiconId, -1L, kind, at = now)
            if (kind == ReviewHistory.Kind.RESET) db.delete("study_resume", null, null)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // ------------------------------------------------------------------ CSV 导出

    fun exportCsv(bankId: Long): String {
        val out = StringBuilder()
        out.append(
            Csv.row(
                listOf(
                    "word", "phonetic", "pos", "meaning", "example", "example_zh", "mnemonic",
                    "state", "interval_days", "reps", "lapses", "due_at"
                )
            )
        ).append('\n')
        val sql = """
            SELECT l.headword,l.phonetic,l.pos,l.meaning,l.example,l.example_zh,l.mnemonic,
                   COALESCE(p.state,0),COALESCE(p.interval_days,0),COALESCE(p.reps,0),
                   COALESCE(p.lapses,0),COALESCE(p.due_at,0)
            FROM bank_words bw
            JOIN lexicon l ON l.id=bw.lexicon_id
            LEFT JOIN progress p ON p.lexicon_id=l.id
            WHERE bw.bank_id=? ORDER BY bw.ord
        """.trimIndent()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
        helper.readableDatabase.rawQuery(sql, arrayOf(bankId.toString())).use { c ->
            while (c.moveToNext()) {
                val due = c.getLong(11)
                out.append(
                    Csv.row(
                        listOf(
                            c.getString(0), c.getString(1), c.getString(2), c.getString(3),
                            c.getString(4), c.getString(5), c.getString(6),
                            c.getInt(7).toString(), c.getInt(8).toString(),
                            c.getInt(9).toString(), c.getInt(10).toString(),
                            if (due <= 0L) "" else fmt.format(java.util.Date(due))
                        )
                    )
                ).append('\n')
            }
        }
        return out.toString()
    }

    // ------------------------------------------------------------------ 词库包交换

    /** 词库包导出：库信息与词行必须来自同一次只读快照，取数细节见 [PackExportStore]。 */
    fun exportPack(bankId: Long): ByteArray =
        PackExportStore(AndroidJournalDatabase(helper.readableDatabase)).pack(bankId)

    data class PackImportResult(
        val bankId: Long,
        val bankName: String,
        val added: Int,
        val enriched: Int,
        val linked: Int
    )

    /** 差量合并：新词插入并挂载；同词只补空字段，不覆盖已有内容、不重排已有顺序。 */
    fun importPack(pack: PackExchange.Pack): PackImportResult {
        val db = helper.writableDatabase
        var added = 0
        var enriched = 0
        var linked = 0
        var bankId: Long
        var bankName = pack.info.name
        db.beginTransaction()
        try {
            bankId = bankIdByCode(db, pack.info.code)
                ?: upsertBank(db, pack.info.code, pack.info.name, builtin = false, version = pack.info.version)
            db.rawQuery("SELECT name FROM banks WHERE id=?", arrayOf(bankId.toString())).use { c ->
                if (c.moveToFirst()) bankName = c.getString(0)
            }
            var maxOrd = 0
            db.rawQuery(
                "SELECT MAX(ord) FROM bank_words WHERE bank_id=?",
                arrayOf(bankId.toString())
            ).use { c -> if (c.moveToFirst()) maxOrd = c.getInt(0) }
            val known = HashMap<String, Long>()
            db.rawQuery("SELECT id, headword FROM lexicon", null).use { c ->
                while (c.moveToNext()) known[c.getString(1).lowercase()] = c.getLong(0)
            }
            pack.rows.forEach { r ->
                val key = r.headword.lowercase()
                val seed = SeedWord(
                    r.headword, r.phonetic, r.pos, r.meaning, r.example, r.exampleZh, r.mnemonic, r.tier
                )
                if (known[key] != null) {
                    if (hasEmptyField(db, known[key]!!, r)) enriched++
                } else {
                    added++
                }
                upsertLexicon(db, seed, known)
                val lexId = known[key]!!
                val present = db.rawQuery(
                    "SELECT 1 FROM bank_words WHERE bank_id=? AND lexicon_id=?",
                    arrayOf(bankId.toString(), lexId.toString())
                ).use { it.moveToFirst() }
                if (!present) {
                    maxOrd++
                    db.insertWithOnConflict(
                        "bank_words", null,
                        ContentValues().apply {
                            put("bank_id", bankId)
                            put("lexicon_id", lexId)
                            put("ord", maxOrd)
                        },
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                    linked++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return PackImportResult(bankId, bankName, added, enriched, linked)
    }

    /**
     * WS5/B §4.2：应用内下载包安装/更新（整包重建 bank_words 新顺序，lexicon/progress 按词保留；
     * 新装 builtin=0，更新保留原 builtin 与名称）。既有 SAF 差量合并 [importPack] 不变。
     */
    fun installPack(pack: PackExchange.Pack): PackImportResult {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val result = PackInstallStore(AndroidJournalDatabase(db)).install(pack)
            db.setTransactionSuccessful()
            return PackImportResult(
                bankId = result.bankId,
                bankName = result.bankName,
                added = result.added,
                enriched = result.enriched,
                linked = result.linked,
            )
        } finally {
            db.endTransaction()
        }
    }

    private fun hasEmptyField(db: SQLiteDatabase, lexiconId: Long, r: PackRow): Boolean {
        db.rawQuery(
            "SELECT phonetic,pos,meaning,example,example_zh,mnemonic FROM lexicon WHERE id=?",
            arrayOf(lexiconId.toString())
        ).use { c ->
            if (!c.moveToFirst()) return false
            val cur = listOf(
                c.getString(0), c.getString(1), c.getString(2),
                c.getString(3), c.getString(4), c.getString(5)
            )
            val inc = listOf(r.phonetic, r.pos, r.meaning, r.example, r.exampleZh, r.mnemonic)
            return cur.zip(inc).any { (a, b) -> a.isBlank() && b.isNotBlank() }
        }
    }

    // ------------------------------------------------------------------ 自定义词库

    fun createCustomBank(name: String, words: List<com.ciyi.app.core.WordImporter.Imported>): Long {
        val db = helper.writableDatabase
        var bankId = -1L
        db.beginTransaction()
        try {
            val code = "custom_" + System.currentTimeMillis()
            bankId = upsertBank(db, code, name.ifBlank { "自定义词本" }, builtin = false, version = 1)
            words.distinctBy { it.word.lowercase() }.forEachIndexed { index, w ->
                val seed = SeedWord(
                    w.word, w.phonetic, w.pos, w.meaning, w.example, w.exampleZh, w.mnemonic
                )
                val lexiconId = upsertLexicon(db, seed)
                if (w.senses.isNotEmpty()) writeStructuredSenses(db, lexiconId, w.senses)
                val link = ContentValues().apply {
                    put("bank_id", bankId)
                    put("lexicon_id", lexiconId)
                    put("ord", index + 1)
                }
                db.insertWithOnConflict("bank_words", null, link, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return bankId
    }

    /**
     * WS5/B §4.3：全部词库（内置/下载/本地/自定义）均可删。DB 清理走 [PackDeleteStore]（logs 置 -1、
     * 清 study_resume/bank_words/banks、清撤销凭据，lexicon/progress 等共享数据保留）；
     * 另清 ciyi_prefs 会话/挂件绑定与 cacheDir/packs 该包临时文件。ciyi_packs 账本键保留（防内置复活）。
     */
    fun deleteBank(bankId: Long) {
        val db = helper.writableDatabase
        val code = db.rawQuery("SELECT code FROM banks WHERE id=?", arrayOf(bankId.toString())).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
        check(code != null) { "词库不存在：$bankId" }
        // R1-PERF-04：快照先于写事务完成，校验失败不产生快照。
        AutoBackup.snapshotV2(appContext, db, "before-delete")
        db.beginTransaction()
        try {
            PackDeleteStore(AndroidJournalDatabase(db)).delete(bankId)
            clearUndoHistory(AndroidJournalDatabase(db))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        val prefs = appContext.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
        val keys = PackDeleteCleanup.prefsKeysToClear(prefs.all, bankId)
        if (keys.isNotEmpty()) {
            prefs.edit().apply { keys.forEach { remove(it) } }.apply()
        }
        PackDeleteCleanup.cleanupPackFiles(java.io.File(appContext.cacheDir, "packs"), code!!)
    }

    fun renameBank(bankId: Long, newName: String) {
        helper.writableDatabase.update(
            "banks",
            ContentValues().apply { put("name", newName) },
            "id=? AND builtin=0",
            arrayOf(bankId.toString())
        )
    }

    fun isEmpty(): Boolean = countBanks(helper.readableDatabase) == 0L

    fun hasUserData(): Boolean {
        val db = helper.readableDatabase
        return db.rawQuery(USER_DATA_EXISTS_SQL, null).use { it.moveToFirst() && it.getInt(0) != 0 }
    }

    // ------------------------------------------------------------------ 导出与恢复

    enum class RestoreMode { MERGE, REPLACE }

    data class RestoreResult(
        val banks: Int, val words: Int, val links: Int, val progress: Int, val logs: Int,
        val bookmarks: Int = 0
    )

    fun refreshAchievements(
        boundaryHour: Int,
        challengeMet: Boolean,
        now: Long = System.currentTimeMillis()
    ): List<AchievementProgress> {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val result = AchievementStore(AndroidJournalDatabase(db)).project(boundaryHour, now, challengeMet)
            db.setTransactionSuccessful()
            return result
        } finally { db.endTransaction() }
    }

    fun exportJson(settings: Settings): String {
        val db = helper.readableDatabase
        val settingsJson = settings.backupSettingsJson()
        db.beginTransactionNonExclusive()
        try {
        val result = BackupCodec.build(
            banks = AutoBackup.dumpTable(db, "banks"),
            lexicon = AutoBackup.dumpTable(db, "lexicon"),
            bankWords = AutoBackup.dumpTable(db, "bank_words"),
            progress = AutoBackup.dumpTable(db, "progress"),
            reviewLog = AutoBackup.dumpTable(db, "review_log"),
            settings = settingsJson,
            exportedAt = System.currentTimeMillis(),
            folders = AutoBackup.dumpTable(db, "card_folders"),
            folderItems = AutoBackup.dumpTable(db, "folder_items"),
            learningEvents = AutoBackup.dumpTable(db, "learning_events"),
            spellLog = AutoBackup.dumpTable(db, "spell_log"),
            makeups = AutoBackup.dumpTable(db, "streak_makeups"),
            personalContent = AutoBackup.dumpTable(db, "personal_word_content"),
            achievements = AutoBackup.dumpTable(db, "achievement_unlocks"),
            senses = AutoBackup.dumpTable(db, "word_senses"),
            examples = AutoBackup.dumpTable(db, "sense_examples"),
            senseTags = AutoBackup.dumpTable(db, "sense_tags"),
            senseRecalls = AutoBackup.dumpTable(db, "sense_recall_events"),
            wordTags = AutoBackup.dumpTable(db, "word_tags")
        )
        db.setTransactionSuccessful()
        return result
        } finally { db.endTransaction() }
    }

    fun personalContentConflicts(backup: BackupCodec.Backup): List<PersonalContentConflict> =
        personalContentStore(helper.readableDatabase).conflicts(backup.personalContent, backup.lexicon)

    /**
     * 恢复合并规则与迁移一致：同词补齐空字段、进度取 reps 更大者（平局取更晚 due_at），
     * 日志仅在合并模式下按 (词, 库, 时间, 评级) 去重。整个过程单事务，失败整体回滚。
     * 事务编排本体见 [RestoreRunner]（T9 seam，便于 JVM 行为测试）。
     */
    fun restore(
        backup: BackupCodec.Backup,
        mode: RestoreMode,
        choices: Map<Long, PersonalContentChoice> = emptyMap(),
        pending: PendingImportedSettings
    ): RestoreResult {
        val db = helper.writableDatabase
        val prefs = appContext.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
        val currentAlgorithm = AlgorithmState.of(AndroidJournalDatabase(db)) ?: AlgoMode.valueOf(
            prefs.getString("algo_mode", AlgoMode.SM2.name)!!
        )
        val importedAlgorithm = ImportedSettings.algorithm(backup.settings, currentAlgorithm)
        if (mode == RestoreMode.MERGE) {
            check(importedAlgorithm == currentAlgorithm) {
                "备份与当前调度算法不同，请先切换为 ${importedAlgorithm.name} 再合并，或使用替换恢复"
            }
        }
        // R1-PERF-04：恢复前快照在写事务外完成；RestoreRunner 内 hook 保留为测试 seam（生产传空实现）。
        AutoBackup.snapshotV2(appContext, db, if (mode == RestoreMode.REPLACE) "before-replace" else "before-merge")
        db.beginTransaction()
        try {
            val asJournal = AndroidJournalDatabase(db)
            val result = RestoreRunner(
                db = asJournal,
                backup = backup,
                mode = mode,
                choices = choices,
                pending = pending,
                currentAlgorithm = currentAlgorithm,
                plainSettings = { LocalSettingsStore.read(prefs) },
                challengeStartDayPref = { prefs.getLong("challenge_start_day", -1L) },
                beforeRestore = { }
            ).execute()
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    internal fun pendingSettingsRecovery(appliedId: String?): PendingSettingsStore.Recovery =
        PendingSettingsStore(AndroidJournalDatabase(helper.readableDatabase)).recovery(appliedId)

    internal fun acknowledgeImportedSettings(pending: PendingImportedSettings): Boolean =
        PendingSettingsStore(AndroidJournalDatabase(helper.writableDatabase)).acknowledge(pending)

    private fun defaultFolderIdIn(db: SQLiteDatabase): Long {
        db.rawQuery("SELECT id,is_default FROM card_folders ORDER BY is_default DESC, id LIMIT 1", null).use { c ->
            if (c.moveToFirst()) {
                val id = c.getLong(0)
                if (c.getInt(1) != 1) db.execSQL(FolderQueries.SET_DEFAULT, arrayOf(id, id))
                return id
            }
        }
        return db.insertOrThrow("card_folders", null, ContentValues().apply {
            put("name", MigrationV5.DEFAULT_FOLDER_NAME)
            put("is_default", 1)
            put("created_at", System.currentTimeMillis())
            put("sort", 0)
        })
    }

    private fun bankIdByCode(db: SQLiteDatabase, code: String): Long? {
        db.rawQuery("SELECT id FROM banks WHERE code=?", arrayOf(code)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return null
    }

    private fun writeProgress(db: SQLiteDatabase, lexiconId: Long, s: ProgressSnapshot) {
        val inserted = db.insertWithOnConflict(
            "progress", null,
            ContentValues().apply {
                put("lexicon_id", lexiconId)
                put("state", s.state)
                put("ease", s.ease)
                put("interval_days", s.intervalDays)
                put("reps", s.reps)
                put("lapses", s.lapses)
                put("due_at", s.dueAt)
                put("last_review_at", s.lastReviewAt)
                put("last_grade", s.lastGrade)
                put("fsrs_state", s.fsrsState)
                put("fsrs_stability", s.fsrsStability)
                put("fsrs_difficulty", s.fsrsDifficulty)
                put("fsrs_interval_days", s.fsrsIntervalDays)
                put("fsrs_last_review_at", s.fsrsLastReviewAt)
                put("sm2_state", s.sm2State)
                put("sm2_interval_days", s.sm2IntervalDays)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
        check(inserted != -1L) { "无法保存学习进度" }
    }

    // ------------------------------------------------------------------ SQLiteOpenHelper

    private class DbHelper(private val appContext: Context) :
        SQLiteOpenHelper(appContext, "ciyi.db", null, DATABASE_VERSION) {

        init {
            // 1.19.13 起开 WAL：读不再被写事务阻塞（挂件/统计页不再等长事务）。
            // 代价有二，均已处理：① 多条查询的一致性改靠 readSnapshot（1.19.11/1.19.12 已铺好）；
            // ② 出现 -wal/-shm 旁文件，任何「按文件覆盖主库」的还原都必须先清旁文件（设备工装已改）。
            setWriteAheadLoggingEnabled(true)
        }

        override fun onCreate(db: SQLiteDatabase) {
            MigrationRunner.createSchema { db.execSQL(it) }
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // 迁移前自动快照，失败不阻塞升级（快照失败时仍继续，旧表也会保留）
            MigrationRunner.upgrade(oldVersion, newVersion, { db.execSQL(it) }) {
                AutoBackup.beforeMigration(appContext, db)
            }
        }

        override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            MigrationRunner.downgrade(oldVersion, newVersion)
        }
    }

    companion object {
        private const val DATABASE_VERSION = 15
        private const val ADAPTIVE_WINDOW_DAYS = 30
        private const val ADAPTIVE_MIN_SIGNAL = 20
        private const val ADAPTIVE_LEECH_MIN_LAPSES = 8

        @Volatile
        private var sharedDbHelper: DbHelper? = null

        /**
         * 进程内共用一个 SQLiteOpenHelper。小组件刷新与配置页各自 new 出 helper 时，
         * 会在同一个 ciyi.db 上开多个句柄，产生连接泄漏并放大锁竞争。
         */
        private fun sharedHelper(context: Context): DbHelper =
            sharedDbHelper ?: synchronized(this) {
                sharedDbHelper ?: DbHelper(context).also { sharedDbHelper = it }
            }
    }
}

internal val USER_DATA_EXISTS_SQL = """
    SELECT
      EXISTS(SELECT 1 FROM banks WHERE builtin=0) OR
      EXISTS(SELECT 1 FROM progress) OR
      EXISTS(SELECT 1 FROM review_log) OR
      EXISTS(SELECT 1 FROM learning_events) OR
      EXISTS(SELECT 1 FROM spell_log) OR
      EXISTS(SELECT 1 FROM folder_items) OR
      EXISTS(SELECT 1 FROM personal_word_content) OR
      EXISTS(SELECT 1 FROM achievement_unlocks) OR
      EXISTS(SELECT 1 FROM streak_makeups) OR
      EXISTS(SELECT 1 FROM undo_stack) OR
      EXISTS(SELECT 1 FROM card_folders WHERE is_default=0 OR name != '${MigrationV5.DEFAULT_FOLDER_NAME}')
"""
