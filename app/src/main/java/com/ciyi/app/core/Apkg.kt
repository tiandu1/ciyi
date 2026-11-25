package com.ciyi.app.core

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * Anki .apkg 离线解析（zip + SQLite）。
 * 核心层只做 zip 提取与字段映射；SQLite 读取经 [Db] 注入
 * （Android 用 SQLiteDatabase，JVM 单测用 JDBC）。
 * 兼容旧 schema（col.models JSON）与新 schema（notetypes/fields 表）。
 * 映射：第 1 字段=单词、第 2 字段=释义；其余字段按名称匹配音标/例句/例句翻译/助记；
 * 剥离 HTML、[sound:] 与 cloze 标记。不导入媒体。
 */
object Apkg {

    interface Db {
        fun tables(): Set<String>
        fun query(sql: String): List<List<String>>
    }

    private val FIELD_SEP = 0x1F.toChar()

    fun extractCollection(apkg: ByteArray): ByteArray? {
        ZipInputStream(apkg.inputStream()).use { z ->
            while (true) {
                val entry = z.nextEntry ?: return null
                if (entry.name == "collection.anki2" || entry.name == "collection.anki21") {
                    val out = ByteArrayOutputStream()
                    z.copyTo(out)
                    return out.toByteArray()
                }
            }
        }
    }

    fun parse(db: Db): WordImporter.Result {
        val tables = db.tables()
        val notes: List<Pair<List<String>, List<String>>> = when {
            "notetypes" in tables && "fields" in tables && "notes" in tables -> readNew(db)
            "col" in tables && "notes" in tables -> readOld(db)
            else -> throw IllegalArgumentException("不是有效的 Anki 数据库（缺少 notes 表）")
        }
        var skipped = 0
        val out = ArrayList<WordImporter.Imported>(notes.size)
        for ((names, values) in notes) {
            val word = WordImporter.normalizeWord(clean(values.getOrElse(0) { "" }))
            if (!WordImporter.isPlausibleWord(word)) {
                skipped++
                continue
            }
            var phonetic = ""
            var example = ""
            var exampleZh = ""
            var mnemonic = ""
            for (i in 2 until values.size) {
                val name = names.getOrElse(i) { "" }.lowercase()
                val v = clean(values[i])
                if (v.isEmpty()) continue
                when {
                    name.contains("phonetic") || name.contains("ipa") || name.contains("音标") ->
                        phonetic = phonetic.ifEmpty { v }
                    name.contains("example_zh") || name.contains("examplezh") ||
                        name.contains("例句翻译") || name.contains("例句中文") ->
                        exampleZh = exampleZh.ifEmpty { v }
                    name.contains("example") || name.contains("sentence") || name.contains("例句") ->
                        example = example.ifEmpty { v }
                    name.contains("mnemonic") || name.contains("助记") || name.contains("词根") ->
                        mnemonic = mnemonic.ifEmpty { v }
                }
            }
            out += WordImporter.Imported(
                word = word,
                phonetic = phonetic,
                pos = "",
                meaning = clean(values.getOrElse(1) { "" }).ifBlank { "（待补充释义）" },
                example = example,
                exampleZh = exampleZh,
                mnemonic = mnemonic
            )
        }
        val seen = LinkedHashMap<String, WordImporter.Imported>()
        out.forEach { seen.putIfAbsent(it.word.lowercase(), it) }
        skipped += out.size - seen.size
        return WordImporter.Result(seen.values.toList(), skipped, "APKG")
    }

    private fun readNew(db: Db): List<Pair<List<String>, List<String>>> {
        val fields = HashMap<String, MutableList<String>>()
        db.query("SELECT ntid, name FROM fields ORDER BY ntid, ord").forEach { row ->
            fields.getOrPut(row[0]) { ArrayList() }.add(row[1])
        }
        return db.query("SELECT mid, flds FROM notes").map { row ->
            (fields[row[0]] ?: emptyList()) to row[1].split(FIELD_SEP)
        }
    }

    private fun readOld(db: Db): List<Pair<List<String>, List<String>>> {
        val modelsJson = db.query("SELECT models FROM col").firstOrNull()?.firstOrNull()
            ?: throw IllegalArgumentException("Anki 数据库缺少 col.models")
        val models = JSONObject(modelsJson)
        val namesByMid = HashMap<String, List<String>>()
        models.keys().forEach { key ->
            val flds = models.getJSONObject(key).optJSONArray("flds")
            namesByMid[key] = if (flds == null) emptyList()
            else (0 until flds.length()).map { flds.getJSONObject(it).optString("name") }
        }
        return db.query("SELECT mid, flds FROM notes").map { row ->
            (namesByMid[row[0]] ?: emptyList()) to row[1].split(FIELD_SEP)
        }
    }

    private val CLOZE = Regex("\\{\\{c\\d+::(.*?)(?:::.*?)?\\}\\}", RegexOption.DOT_MATCHES_ALL)
    private val SOUND = Regex("\\[sound:[^\\]]*\\]")
    private val BLOCK_TAGS = Regex("(?i)<(br|/div|/p|/li|/tr)[^>]*>")
    private val TAGS = Regex("<[^>]+>")

    /** 去 cloze / 发音标记 / HTML 标签与实体，折叠空白。 */
    fun clean(raw: String): String {
        var s = raw
        s = CLOZE.replace(s) { it.groupValues[1] }
        s = SOUND.replace(s, "")
        s = BLOCK_TAGS.replace(s, " ")
        s = TAGS.replace(s, "")
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
        return s.replace(Regex("\\s+"), " ").trim()
    }
}