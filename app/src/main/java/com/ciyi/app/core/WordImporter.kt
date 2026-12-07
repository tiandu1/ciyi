package com.ciyi.app.core

/**
 * 自定义词本解析器：支持 CSV / TSV / JSON / TXT。
 *
 * 统一字段：word(必填), phonetic, pos, meaning(必填), example, exampleZh, mnemonic
 * 中英文字段名均可识别（如 单词/音标/词性/释义/例句/例句翻译/助记）。
 */
object WordImporter {

    data class ImportedExample(
        val text: String,
        val translation: String,
        val source: String
    )

    data class ImportedSense(
        val pos: String,
        val definition: String,
        val source: String,
        val examples: List<ImportedExample>
    )

    data class Imported(
        val word: String,
        val phonetic: String,
        val pos: String,
        val meaning: String,
        val example: String,
        val exampleZh: String,
        val mnemonic: String,
        // 可选结构化语境；缺省时由扁平七字段派生单义项／单例句（与迁移回填口径一致）。
        val senses: List<ImportedSense> = emptyList()
    )

    data class Result(
        val words: List<Imported>,
        val skipped: Int,
        val detectedFormat: String
    )

    private val HEADER_ALIASES: Map<String, String> = buildMap {
        fun add(key: String, vararg names: String) {
            names.forEach { put(it.lowercase().trim(), key) }
        }
        add("word", "word", "headword", "单词", "词汇", "word_head")
        add("phonetic", "phonetic", "ipa", "音标", "发音")
        add("pos", "pos", "part_of_speech", "词性")
        add("meaning", "meaning", "translation", "definition", "释义", "中文释义", "翻译", "解释")
        add("example", "example", "sentence", "例句", "例句英文")
        add("exampleZh", "example_zh", "examplezh", "example_translation", "例句翻译", "例句中文")
        add("mnemonic", "mnemonic", "root", "memory", "助记", "词根", "词根助记")
    }

    fun parse(raw: String, fileName: String): Result {
        val text = raw.removePrefix("\uFEFF")
        val name = fileName.lowercase()
        return when {
            name.endsWith(".json") || text.trimStart().startsWith("{") || text.trimStart().startsWith("[") ->
                parseJson(text)
            name.endsWith(".tsv") -> parseDelimited(text, '\t', "TSV")
            name.endsWith(".csv") -> parseDelimited(text, ',', "CSV")
            else -> {
                val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: ""
                when {
                    firstLine.count { it == '\t' } >= 2 -> parseDelimited(text, '\t', "TSV")
                    firstLine.count { it == ',' } >= 2 -> parseDelimited(text, ',', "CSV")
                    else -> parsePlainText(text)
                }
            }
        }
    }

    // ---------------------------------------------------------------- CSV / TSV

    private fun parseDelimited(text: String, delimiter: Char, format: String): Result {
        val rows = readRows(text, delimiter)
        if (rows.isEmpty()) return Result(emptyList(), 0, format)

        val first = rows.first().map { it.trim().lowercase() }
        val hasHeader = first.any { HEADER_ALIASES.containsKey(it) }
        val mapping: Map<String, Int> = if (hasHeader) {
            first.mapIndexedNotNull { idx, cell -> HEADER_ALIASES[cell]?.let { it to idx } }.toMap()
        } else {
            defaultMapping(rows.first().size)
        }
        val body = if (hasHeader) rows.drop(1) else rows

        var skipped = 0
        val out = ArrayList<Imported>(body.size)
        for (row in body) {
            fun cell(key: String): String {
                val idx = mapping[key] ?: return ""
                return row.getOrNull(idx)?.trim().orEmpty()
            }
            val word = cell("word")
            if (word.isBlank() || !isPlausibleWord(word)) {
                skipped++
                continue
            }
            out += Imported(
                word = normalizeWord(word),
                phonetic = cell("phonetic"),
                pos = cell("pos"),
                meaning = cell("meaning").ifBlank { "（待补充释义）" },
                example = cell("example"),
                exampleZh = cell("exampleZh"),
                mnemonic = cell("mnemonic")
            )
        }
        val deduped = dedupe(out)
        return Result(deduped, skipped + (out.size - deduped.size), format)
    }

    private fun defaultMapping(columnCount: Int): Map<String, Int> = when {
        columnCount >= 7 -> mapOf(
            "word" to 0, "phonetic" to 1, "pos" to 2, "meaning" to 3,
            "example" to 4, "exampleZh" to 5, "mnemonic" to 6
        )
        columnCount == 6 -> mapOf(
            "word" to 0, "phonetic" to 1, "meaning" to 2,
            "example" to 3, "exampleZh" to 4, "mnemonic" to 5
        )
        columnCount >= 3 -> mapOf("word" to 0, "meaning" to 1, "example" to 2)
        else -> mapOf("word" to 0, "meaning" to 1)
    }

    /** RFC4180 风格的按需解析：支持双引号包裹、引号转义与字段内换行。 */
    private fun readRows(text: String, delimiter: Char): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes -> when {
                    c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                        cell.append('"'); i++
                    }
                    c == '"' -> inQuotes = false
                    else -> cell.append(c)
                }
                c == '"' && cell.isEmpty() -> inQuotes = true
                c == delimiter -> {
                    row.add(cell.toString()); cell.setLength(0)
                }
                c == '\r' -> { /* 忽略，等待 \n */ }
                c == '\n' -> {
                    row.add(cell.toString()); cell.setLength(0)
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = ArrayList()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }

    // ---------------------------------------------------------------- JSON

    private fun parseJson(text: String): Result {
        val root = runCatching { org.json.JSONTokener(text).nextValue() }.getOrNull()
            ?: return Result(emptyList(), 0, "JSON")

        val array: List<Any?> = when (root) {
            is org.json.JSONArray -> (0 until root.length()).map { root.opt(it) }
            is org.json.JSONObject -> {
                // 兼容 {"words":[...]} 以及 {"word": "释义", ...} 两种结构
                val inner = root.optJSONArray("words") ?: root.optJSONArray("list")
                if (inner != null) (0 until inner.length()).map { inner.opt(it) }
                else root.keys().asSequence().map { key ->
                    val v = root.opt(key)
                    if (v is org.json.JSONObject) v.put("word", if (v.has("word")) v.optString("word") else key) else
                        org.json.JSONObject().put("word", key).put("meaning", v?.toString().orEmpty())
                }.toList()
            }
            else -> emptyList()
        }

        var skipped = 0
        val out = ArrayList<Imported>(array.size)
        for (item in array) {
            if (item !is org.json.JSONObject) { skipped++; continue }
            val word = item.stringOf("word", "headword", "单词", "term")
            if (word.isBlank() || !isPlausibleWord(word)) { skipped++; continue }
            out += Imported(
                word = normalizeWord(word),
                phonetic = item.stringOf("phonetic", "ipa", "音标"),
                pos = item.stringOf("pos", "part_of_speech", "词性"),
                meaning = item.stringOf("meaning", "translation", "definition", "释义", "中文释义", "翻译")
                    .ifBlank { "（待补充释义）" },
                example = item.stringOf("example", "sentence", "例句"),
                exampleZh = item.stringOf("example_zh", "exampleZh", "example_translation", "例句翻译"),
                mnemonic = item.stringOf("mnemonic", "root", "助记", "词根"),
                senses = parseSenses(item)
            )
        }
        val deduped = dedupe(out)
        return Result(deduped, skipped + (out.size - deduped.size), "JSON")
    }

    /**
     * 可选结构化语境：仅当 JSON 对象含非空 "senses" 数组时解析；否则返回空表，
     * 由调用方按扁平七字段派生单义项，保持旧导入行为不变。
     */
    private fun parseSenses(item: org.json.JSONObject): List<ImportedSense> {
        val arr = item.optJSONArray("senses") ?: return emptyList()
        val senses = ArrayList<ImportedSense>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.opt(i) as? org.json.JSONObject ?: continue
            val definition = s.stringOf("definition", "meaning", "释义")
            if (definition.isBlank()) continue
            val examples = s.optJSONArray("examples")
            val parsedExamples = ArrayList<ImportedExample>()
            if (examples != null) {
                for (j in 0 until examples.length()) {
                    val e = examples.opt(j) as? org.json.JSONObject ?: continue
                    val text = e.stringOf("text", "example", "例句")
                    if (text.isBlank()) continue
                    parsedExamples += ImportedExample(
                        text = text,
                        translation = e.stringOf("translation", "example_zh", "例句翻译"),
                        source = e.stringOf("source", "来源")
                    )
                }
            }
            senses += ImportedSense(
                pos = s.stringOf("pos", "词性"),
                definition = definition,
                source = s.stringOf("source", "来源"),
                examples = parsedExamples
            )
        }
        return senses
    }

    private fun org.json.JSONObject.stringOf(vararg keys: String): String {
        for (k in keys) {
            val v = opt(k)
            if (v != null && v != org.json.JSONObject.NULL) {
                val s = v.toString().trim()
                if (s.isNotEmpty()) return s
            }
        }
        return ""
    }

    // ---------------------------------------------------------------- TXT

    private fun parsePlainText(text: String): Result {
        var skipped = 0
        val out = ArrayList<Imported>()
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@forEach
            val parts = line.split('\t')
            if (parts.size >= 3) {
                val w = parts[0].trim()
                if (!isPlausibleWord(w)) { skipped++; return@forEach }
                out += Imported(
                    word = normalizeWord(w),
                    phonetic = parts.getOrNull(1)?.trim().orEmpty(),
                    pos = "",
                    meaning = parts.getOrNull(2)?.trim().orEmpty().ifBlank { "（待补充释义）" },
                    example = parts.getOrNull(3)?.trim().orEmpty(),
                    exampleZh = parts.getOrNull(4)?.trim().orEmpty(),
                    mnemonic = ""
                )
                return@forEach
            }
            val comma = line.indexOf(',')
            val space = line.indexOfFirst { it == ' ' || it == '\u3000' }
            when {
                comma in 1 until line.length - 1 -> {
                    val w = line.substring(0, comma).trim()
                    if (!isPlausibleWord(w)) { skipped++; return@forEach }
                    out += Imported(
                        word = normalizeWord(w), phonetic = "", pos = "",
                        meaning = line.substring(comma + 1).trim().ifBlank { "（待补充释义）" },
                        example = "", exampleZh = "", mnemonic = ""
                    )
                }
                space > 0 -> {
                    val w = line.substring(0, space).trim()
                    if (!isPlausibleWord(w)) { skipped++; return@forEach }
                    out += Imported(
                        word = normalizeWord(w), phonetic = "", pos = "",
                        meaning = line.substring(space + 1).trim().ifBlank { "（待补充释义）" },
                        example = "", exampleZh = "", mnemonic = ""
                    )
                }
                else -> {
                    if (!isPlausibleWord(line)) { skipped++; return@forEach }
                    out += Imported(
                        word = normalizeWord(line), phonetic = "", pos = "",
                        meaning = "（待补充释义）", example = "", exampleZh = "", mnemonic = ""
                    )
                }
            }
        }
        val deduped = dedupe(out)
        return Result(deduped, skipped + (out.size - deduped.size), "TXT")
    }

    // ---------------------------------------------------------------- 工具

    fun isPlausibleWord(s: String): Boolean {
        val t = s.trim()
        if (t.isEmpty() || t.length > 62) return false
        if (!t.first().isLetter()) return false
        return t.all { it.isLetter() || it == '-' || it == '\'' || it == ' ' || it == '.' }
    }

    fun normalizeWord(s: String): String =
        s.trim().replace('\u00A0', ' ').replace(Regex("\\s+"), " ")

    private fun dedupe(list: List<Imported>): List<Imported> {
        val seen = LinkedHashMap<String, Imported>()
        list.forEach { seen.putIfAbsent(it.word.lowercase(), it) }
        return seen.values.toList()
    }

    /**
     * 1.28.4 冲突透明度：把待导入词按"库内是否已有同名（忽略大小写）"分成
     * (全新词数, 已存在词数)。已存在者走保守合并（仅补空字段），不覆盖既有内容。
     */
    fun splitAgainstExisting(words: List<Imported>, existingKeys: Set<String>): Pair<Int, Int> {
        var fresh = 0
        var existing = 0
        words.forEach { if (it.word.lowercase() in existingKeys) existing++ else fresh++ }
        return fresh to existing
    }
}
