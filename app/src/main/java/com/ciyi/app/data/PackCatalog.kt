package com.ciyi.app.data

import org.json.JSONObject

/** 词库包清单中的一项，对应 assets/packs/manifest.json 的 banks[i]。 */
data class PackInfo(
    val code: String,
    val name: String,
    val version: Int,
    val file: String,
    val total: Int,
    val tier1: Int
)

/** 词库包中的一行（制表符分隔，9 列）。 */
data class PackRow(
    val headword: String,
    val phonetic: String,
    val pos: String,
    val meaning: String,
    val example: String,
    val exampleZh: String,
    val mnemonic: String,
    val tier: Int,
    val source: String
)

object PackCatalog {
    const val MANIFEST_PATH = "packs/manifest.json"
    const val DIR = "packs"

    fun parseManifest(text: String): List<PackInfo>? = runCatching {
        val banks = JSONObject(text).getJSONArray("banks")
        val out = ArrayList<PackInfo>(banks.length())
        for (i in 0 until banks.length()) {
            val o = banks.getJSONObject(i)
            val code = o.getString("code").trim()
            val file = o.getString("file").trim()
            if (code.isEmpty() || file.isEmpty()) error("empty pack code/file")
            out += PackInfo(
                code = code,
                name = o.optString("name", code),
                version = o.optInt("version", 1),
                file = file,
                total = o.optInt("total", 0),
                tier1 = o.optInt("tier1", 0)
            )
        }
        if (out.isEmpty()) error("no banks in manifest")
        out
    }.getOrNull()

    fun parseRow(line: String): PackRow? {
        if (line.isBlank()) return null
        val p = line.split('\t')
        if (p.size < 8) return null
        val word = p[0].trim()
        if (word.isEmpty()) return null
        return PackRow(
            headword = word,
            phonetic = p[1].trim(),
            pos = p[2].trim(),
            meaning = p[3].trim(),
            example = p.getOrNull(4)?.trim().orEmpty(),
            exampleZh = p.getOrNull(5)?.trim().orEmpty(),
            mnemonic = p.getOrNull(6)?.trim().orEmpty(),
            tier = if (p[7].trim() == "1") 1 else 2,
            source = p.getOrNull(8)?.trim().orEmpty()
        )
    }
}
