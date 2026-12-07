package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

// 校验和覆盖完整载荷；旧备份的缺失扩展字段按所属版本解释。
object BackupCodec {

    const val SCHEMA_VERSION = 13
    const val MIN_SCHEMA_VERSION = 2
    private const val CHECKSUM_KEY = "sha256"

    class InvalidBackup(message: String) : Exception(message)

    data class Backup(
        val schemaVersion: Int,
        val exportedAt: Long,
        val banks: JSONArray,
        val lexicon: JSONArray,
        val bankWords: JSONArray,
        val progress: JSONArray,
        val reviewLog: JSONArray,
        val settings: JSONObject,
        val bookmarks: JSONArray = JSONArray(),
        val folders: JSONArray = JSONArray(),
        val folderItems: JSONArray = JSONArray(),
        val learningEvents: JSONArray = JSONArray(),
        val spellLog: JSONArray = JSONArray(),
        val makeups: JSONArray = JSONArray(),
        val personalContent: JSONArray = JSONArray(),
        val achievements: JSONArray = JSONArray(),
        val senses: JSONArray = JSONArray(),
        val examples: JSONArray = JSONArray(),
        val senseTags: JSONArray = JSONArray(),
        val senseRecalls: JSONArray = JSONArray(),
        val wordTags: JSONArray = JSONArray()
    ) {
        val wordCount: Int get() = lexicon.length()
        val linkCount: Int get() = bankWords.length()
        /** 旧备份的收藏数 + 新备份的卡片夹条目数 */
        val folderItemCount: Int get() = bookmarks.length() + folderItems.length()
    }

    fun build(
        banks: JSONArray,
        lexicon: JSONArray,
        bankWords: JSONArray,
        progress: JSONArray,
        reviewLog: JSONArray,
        settings: JSONObject,
        exportedAt: Long,
        kind: String = "export",
        folders: JSONArray = JSONArray(),
        folderItems: JSONArray = JSONArray(),
        learningEvents: JSONArray = JSONArray(),
        spellLog: JSONArray = JSONArray(),
        makeups: JSONArray = JSONArray(),
        personalContent: JSONArray = JSONArray(),
        achievements: JSONArray = JSONArray(),
        senses: JSONArray = JSONArray(),
        examples: JSONArray = JSONArray(),
        senseTags: JSONArray = JSONArray(),
        senseRecalls: JSONArray = JSONArray(),
        wordTags: JSONArray = JSONArray()
    ): String {
        validatePersonalContent(personalContent, lexicon)
        validateAchievements(achievements)
        val payload = JSONObject()
            .put("app", "ciyi")
            .put("schemaVersion", SCHEMA_VERSION)
            .put("kind", kind)
            .put("exportedAt", exportedAt)
            .put("banks", banks)
            .put("lexicon", lexicon)
            .put("bank_words", bankWords)
            .put("progress", progress)
            .put("review_log", reviewLog)
            .put("card_folders", folders)
            .put("folder_items", folderItems)
            .put("learning_events", learningEvents)
            .put("spell_log", spellLog)
            .put("streak_makeups", makeups)
            .put("personal_word_content", personalContent)
            .put("achievements", achievements)
            .put("word_senses", senses)
            .put("sense_examples", examples)
            .put("sense_tags", senseTags)
            .put("sense_recall_events", senseRecalls)
            .put("word_tags", wordTags)
            .put("settings", settings)
        val body = canonical(payload)
        payload.put(CHECKSUM_KEY, sha256(body))
        return payload.toString()
    }

    /**
     * 与键顺序无关的规范化序列化：对象键按字典序，数组保持顺序。
     * 校验和基于它计算，这样不同 JSON 实现（Android 的 LinkedHashMap / JVM 的 HashMap）得到同一个值。
     */
    fun canonical(value: Any?): String {
        val sb = StringBuilder()
        appendCanonical(sb, value)
        return sb.toString()
    }

    private fun appendCanonical(sb: StringBuilder, value: Any?) {
        when (value) {
            null, JSONObject.NULL -> sb.append("null")
            is JSONObject -> {
                sb.append('{')
                val keys = value.keys().asSequence().toList().sorted()
                keys.forEachIndexed { i, k ->
                    if (i > 0) sb.append(',')
                    sb.append(JSONObject.quote(k)).append(':')
                    appendCanonical(sb, value.opt(k))
                }
                sb.append('}')
            }
            is JSONArray -> {
                sb.append('[')
                for (i in 0 until value.length()) {
                    if (i > 0) sb.append(',')
                    appendCanonical(sb, value.opt(i))
                }
                sb.append(']')
            }
            is String -> sb.append(JSONObject.quote(value))
            is Boolean -> sb.append(value)
            is Number -> sb.append(JSONObject.numberToString(value))
            else -> sb.append(JSONObject.quote(value.toString()))
        }
    }

    fun parse(text: String): Backup {
        val root = runCatching { JSONObject(text) }
            .getOrElse { throw InvalidBackup("备份文件不是合法 JSON") }

        if (root.has("words") && !root.has("lexicon")) {
            throw InvalidBackup("这是 1.0 版本的自动快照，不能直接恢复到 1.1")
        }

        val version = root.optInt("schemaVersion", -1)
        if (version < 0) {
            throw InvalidBackup("缺少 schemaVersion，无法确认备份格式")
        }
        if (version > SCHEMA_VERSION) {
            throw InvalidBackup("备份来自更高版本（schemaVersion=$version），请升级 App 后再恢复")
        }
        if (version < MIN_SCHEMA_VERSION) {
            throw InvalidBackup(
                "备份版本过旧（schemaVersion=$version），仅支持 $MIN_SCHEMA_VERSION~$SCHEMA_VERSION"
            )
        }

        val claimed = root.optString(CHECKSUM_KEY, "")
        if (claimed.isBlank()) throw InvalidBackup("备份缺少 sha256 校验值")
        root.remove(CHECKSUM_KEY)
        // 1.7 起按规范化文本校验；更早版本按序列化原文校验，两者任一匹配即可
        if (sha256(canonical(root)) != claimed && sha256(root.toString()) != claimed) {
            throw InvalidBackup("sha256 校验不通过，文件可能已损坏或被修改")
        }

        val banks = requireArray(root, "banks")
        val lexicon = requireArray(root, "lexicon")
        val bankWords = requireArray(root, "bank_words")
        val progress = requireArray(root, "progress")
        val reviewLog = requireArray(root, "review_log")
        val settings = root.optJSONObject("settings") ?: JSONObject()
        val bookmarks = root.optJSONArray("bookmarks") ?: JSONArray()
        val folders = if (version >= 5) requireArray(root, "card_folders") else JSONArray()
        val folderItems = if (version >= 5) requireArray(root, "folder_items") else JSONArray()
        val learningEvents = if (version >= 6) requireArray(root, "learning_events") else JSONArray()
        val spellLog = if (version >= 6) requireArray(root, "spell_log") else JSONArray()
        val makeups = if (version >= 7) requireArray(root, "streak_makeups") else JSONArray()
        val personalContent = if (version >= 9) requireArray(root, "personal_word_content") else JSONArray()
        if (version >= 9) validatePersonalContent(personalContent, lexicon)
        val achievements = if (version >= 10) requireArray(root, "achievements") else JSONArray()
        if (version >= 10) validateAchievements(achievements)
        val senses = if (version >= 11) requireArray(root, "word_senses") else JSONArray()
        val examples = if (version >= 11) requireArray(root, "sense_examples") else JSONArray()
        val senseTags = if (version >= 11) requireArray(root, "sense_tags") else JSONArray()
        if (version >= 11) validateContexts(senses, examples, senseTags, lexicon)
        val senseRecalls = if (version >= 12) requireArray(root, "sense_recall_events") else JSONArray()
        if (version >= 12) validateRecalls(senseRecalls, senses, lexicon)
        val wordTags = if (version >= 13) requireArray(root, "word_tags") else JSONArray()
        if (version >= 13) validateWordTags(wordTags, lexicon)
        // id 必须为正整数且唯一：否则 WordRepository 用 optLong 建 map 时重复 id 会静默折叠，
        // 把后一个词的 progress/事件错挂到前一个词，引用被丢弃 id 的行被静默 continue —— 数据错乱而非拒绝。
        val bankIdSet = HashSet<Long>()
        val bankCodeSet = HashSet<String>()
        for (i in 0 until banks.length()) {
            try {
                val row = banks.getJSONObject(i)
                val id = row.getLong("id")
                val code = row.optString("code").ifBlank { "bank_$id" }
                require(id > 0 && bankIdSet.add(id))
                require(bankCodeSet.add(code))
            } catch (e: Exception) { throw InvalidBackup("词库记录 ${i + 1} 无效：id 缺失、非正或重复，或 code 重复") }
        }
        val wordIdSet = HashSet<Long>()
        val headwordSet = HashSet<String>()
        for (i in 0 until lexicon.length()) {
            try {
                val row = lexicon.getJSONObject(i)
                val id = row.getLong("id")
                val headword = row.optString("headword").trim()
                require(id > 0 && wordIdSet.add(id))
                require(headword.isNotBlank() && headwordSet.add(headword.lowercase(Locale.ROOT)))
            } catch (e: Exception) { throw InvalidBackup("词条记录 ${i + 1} 无效：id 缺失/非正/重复，headword 为空或重复") }
        }
        val wordIds = wordIdSet
        val bankIds = bankIdSet
        val folderIds = HashSet<Long>()
        for (i in 0 until folders.length()) {
            try {
                val id = folders.getJSONObject(i).getLong("id")
                require(id > 0 && folderIds.add(id))
            } catch (e: Exception) { throw InvalidBackup("卡片夹记录 ${i + 1} 无效：id 缺失、非正或重复") }
        }
        val linkKeys = HashSet<String>()
        for (i in 0 until bankWords.length()) {
            try {
                val row = bankWords.getJSONObject(i)
                val bank = row.getLong("bank_id")
                val word = row.getLong("lexicon_id")
                require(bank in bankIds && word in wordIds && linkKeys.add("$bank:$word"))
            } catch (e: Exception) { throw InvalidBackup("词库词条 ${i + 1} 无效：引用缺失或重复") }
        }
        val progressWords = HashSet<Long>()
        for (i in 0 until progress.length()) {
            try {
                val word = progress.getJSONObject(i).getLong("lexicon_id")
                require(word in wordIds && progressWords.add(word))
            } catch (e: Exception) { throw InvalidBackup("学习进度 ${i + 1} 无效：引用缺失或重复") }
        }
        val logIds = HashSet<Long>()
        val logsById = HashMap<Long, JSONObject>()
        for (i in 0 until reviewLog.length()) {
            try {
                val row = reviewLog.getJSONObject(i)
                val word = row.getLong("lexicon_id")
                val bank = row.getLong("bank_id")
                require(word in wordIds && (bank == -1L || bank in bankIds))
                val id = row.optLong("id", -1L)
                if (id > 0) {
                    require(logIds.add(id))
                    logsById[id] = row
                }
            } catch (e: Exception) { throw InvalidBackup("复习记录 ${i + 1} 无效：引用缺失或 id 重复") }
        }
        val folderItemKeys = HashSet<String>()
        for (i in 0 until folderItems.length()) {
            try {
                val row = folderItems.getJSONObject(i)
                val folder = row.getLong("folder_id")
                val word = row.getLong("lexicon_id")
                require(folder in folderIds && word in wordIds && folderItemKeys.add("$folder:$word"))
            } catch (e: Exception) { throw InvalidBackup("卡片夹词条 ${i + 1} 无效：引用缺失或重复") }
        }
        val bookmarkWords = HashSet<Long>()
        for (i in 0 until bookmarks.length()) {
            try {
                val word = bookmarks.getJSONObject(i).getLong("lexicon_id")
                require(word in wordIds && bookmarkWords.add(word))
            } catch (e: Exception) { throw InvalidBackup("旧版收藏 ${i + 1} 无效：引用缺失或重复") }
        }
        val makeupDays = HashSet<Long>()
        for (i in 0 until makeups.length()) {
            try {
                val row = makeups.getJSONObject(i)
                require(row.getLong("day") > 0 && makeupDays.add(row.getLong("day")))
                require(row.getLong("created_at") >= 0)
            } catch (e: Exception) { throw InvalidBackup("补签记录 ${i + 1} 无效：${e.message}") }
        }
        val spellKeys = HashSet<String>()
        for (i in 0 until spellLog.length()) {
            try {
                val row = spellLog.getJSONObject(i)
                require(row.getString("attempt_key").isNotBlank() && spellKeys.add(row.getString("attempt_key")))
                require(row.getLong("lexicon_id") in wordIds)
                require(row.getLong("bank_id") == -1L || row.getLong("bank_id") in bankIds)
                require(row.getInt("correct") in 0..1 && row.getInt("revealed") in 0..1)
                require(row.getInt("revealed") == 0 || row.getInt("correct") == 0)
                require(row.getLong("elapsed_ms") >= 0 && row.getLong("at") >= 0)
            } catch (e: Exception) { throw InvalidBackup("拼写记录 ${i + 1} 无效：${e.message}") }
        }
        val eventKeys = HashSet<String>()
        val eventIds = HashSet<Long>()
        val eventLogs = HashSet<Long>()
        for (i in 0 until learningEvents.length()) {
            try {
                val row = learningEvents.getJSONObject(i)
                require(row.getString("event_key").isNotBlank() && eventKeys.add(row.getString("event_key")))
                require(row.getLong("id") > 0 && eventIds.add(row.getLong("id")))
                require(row.getLong("lexicon_id") in wordIds)
                require(row.getLong("bank_id") == -1L || row.getLong("bank_id") in bankIds)
                val kind = ReviewHistory.Kind.valueOf(row.getString("kind"))
                require(row.getLong("lexicon_id") > 0 && row.getLong("at") >= 0)
                require(row.getInt("revoked") in 0..1 && row.getInt("use_fsrs") in 0..1)
                // 1.13 之前的事件没有这一列；缺键与 NULL 都表示「未记录」，不是零秒。
                require(row.isNull("duration_ms") || row.getLong("duration_ms") >= 0)
                if (kind == ReviewHistory.Kind.REVIEW || kind == ReviewHistory.Kind.PRACTICE) {
                    require(row.getInt("grade") in listOf(1, 3, 5))
                }
                val activeReview = kind == ReviewHistory.Kind.REVIEW && row.getInt("revoked") == 0
                require(activeReview == !row.isNull("log_id"))
                if (activeReview) {
                    val logId = row.getLong("log_id")
                    require(logId > 0 && eventLogs.add(logId))
                    val log = logsById[logId] ?: error("评分记录缺失")
                    require(log.getLong("lexicon_id") == row.getLong("lexicon_id") &&
                        log.getLong("bank_id") == row.getLong("bank_id") &&
                        log.getLong("at") == row.getLong("at") && log.getInt("grade") == row.getInt("grade"))
                }
                ReviewHistory.decode(row.getString("before_json"))
                ReviewHistory.decode(row.getString("after_json"))
                JSONArray(row.getString("audit"))
            } catch (e: Exception) { throw InvalidBackup("学习事件 ${i + 1} 无效：${e.message}") }
        }

        if (lexicon.length() == 0) throw InvalidBackup("备份中没有单词数据")
        if (banks.length() == 0) throw InvalidBackup("备份中没有词库数据")
        return Backup(
            schemaVersion = version,
            exportedAt = root.optLong("exportedAt", 0L),
            banks = banks,
            lexicon = lexicon,
            bankWords = bankWords,
            progress = progress,
            reviewLog = reviewLog,
            settings = settings,
            bookmarks = bookmarks,
            folders = folders,
            folderItems = folderItems,
            learningEvents = learningEvents,
            spellLog = spellLog,
            makeups = makeups,
            personalContent = personalContent,
            achievements = achievements,
            senses = senses,
            examples = examples,
            senseTags = senseTags,
            senseRecalls = senseRecalls,
            wordTags = wordTags
        )
    }

    private fun validatePersonalContent(rows: JSONArray, lexicon: JSONArray) {
        try {
            PersonalContentCodec.decodeRows(rows, PersonalContentCodec.lexiconIds(lexicon))
        } catch (e: Exception) {
            throw InvalidBackup("个人内容无效：${e.message}")
        }
    }

    private fun validateAchievements(rows: JSONArray) {
        try {
            AchievementCodec.decodeRows(rows)
        } catch (e: Exception) {
            throw InvalidBackup("徽章记录无效：${e.message}")
        }
    }

    private fun validateContexts(senses: JSONArray, examples: JSONArray, senseTags: JSONArray, lexicon: JSONArray) {
        val lexIds = HashSet<Long>()
        for (i in 0 until lexicon.length()) lexIds.add(lexicon.getJSONObject(i).optLong("id", -1))
        val senseIds = HashSet<String>()
        for (i in 0 until senses.length()) {
            val s = senses.getJSONObject(i)
            val id = s.optString("id", "")
            if (id.length != 36) throw InvalidBackup("语境义项 id 非 UUID：$id")
            if (!lexIds.contains(s.optLong("lexicon_id", -1))) throw InvalidBackup("义项悬空引用 lexicon_id=${s.optLong("lexicon_id")}")
            if (!senseIds.add(id)) throw InvalidBackup("义项 id 重复：$id")
        }
        for (i in 0 until examples.length()) {
            val e = examples.getJSONObject(i)
            if (e.optString("id", "").length != 36) throw InvalidBackup("例句 id 非 UUID")
            if (!senseIds.contains(e.optString("sense_id", ""))) throw InvalidBackup("例句悬空引用 sense_id=${e.optString("sense_id")}")
        }
        for (i in 0 until senseTags.length()) {
            val t = senseTags.getJSONObject(i)
            if (!senseIds.contains(t.optString("sense_id", ""))) throw InvalidBackup("标签悬空引用 sense_id=${t.optString("sense_id")}")
            if (t.optString("tag", "").isBlank()) throw InvalidBackup("标签为空")
        }
    }

    /** 独立回忆事件：event_key 唯一、sense_id 必须引用已存在的义项、lexicon_id 必须存在。 */
    private fun validateRecalls(recalls: JSONArray, senses: JSONArray, lexicon: JSONArray) {
        val senseIds = HashSet<String>()
        for (i in 0 until senses.length()) senseIds.add(senses.getJSONObject(i).optString("id", ""))
        val lexIds = HashSet<Long>()
        for (i in 0 until lexicon.length()) lexIds.add(lexicon.getJSONObject(i).optLong("id", -1))
        val keys = HashSet<String>()
        for (i in 0 until recalls.length()) {
            val r = recalls.getJSONObject(i)
            val key = r.optString("event_key", "")
            if (key.isBlank()) throw InvalidBackup("回忆事件缺少 event_key")
            if (!keys.add(key)) throw InvalidBackup("回忆事件 event_key 重复：$key")
            if (!senseIds.contains(r.optString("sense_id", ""))) throw InvalidBackup("回忆悬空引用 sense_id=${r.optString("sense_id")}")
            if (!lexIds.contains(r.optLong("lexicon_id", -1))) throw InvalidBackup("回忆悬空引用 lexicon_id=${r.optLong("lexicon_id")}")
            val src = r.optString("source", RecallSource.AUTO)
            if (src !in RecallSource.ALL) throw InvalidBackup("回忆来源非法：$src")
        }
    }

    /** 词级标签：lexicon_id 必须存在、tag 非空、(lexicon_id,tag) 组合唯一。 */
    private fun validateWordTags(rows: JSONArray, lexicon: JSONArray) {
        val lexIds = HashSet<Long>()
        for (i in 0 until lexicon.length()) lexIds.add(lexicon.getJSONObject(i).optLong("id", -1))
        val keys = HashSet<String>()
        for (i in 0 until rows.length()) {
            val t = rows.getJSONObject(i)
            val lex = t.optLong("lexicon_id", -1)
            val tag = t.optString("tag", "").trim()
            if (!lexIds.contains(lex)) throw InvalidBackup("词级标签悬空引用 lexicon_id=$lex")
            if (tag.isBlank()) throw InvalidBackup("词级标签为空")
            if (!keys.add("$lex:$tag")) throw InvalidBackup("词级标签重复：lexicon_id=$lex tag=$tag")
        }
    }

    private fun requireArray(root: JSONObject, key: String): JSONArray =
        root.optJSONArray(key) ?: throw InvalidBackup("备份缺少字段 $key")

    fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(text.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
