package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 词库包本地交换：.zip = manifest.json + 每库一个 9 列 TSV。
 * manifest 复用 PackCatalog 格式；导入走差量合并（只补新增词与空字段，不覆盖已有内容）。
 */
object PackExchange {

    data class Pack(val info: PackInfo, val rows: List<PackRow>)

    fun build(code: String, name: String, rows: List<PackRow>): ByteArray {
        val manifest = JSONObject().put(
            "banks", JSONArray().put(
                JSONObject()
                    .put("code", code)
                    .put("name", name)
                    .put("version", 1)
                    .put("file", "$code.tsv")
                    .put("total", rows.size)
                    .put("tier1", rows.count { it.tier == 1 })
            )
        )
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("manifest.json"))
            z.write(manifest.toString().toByteArray(Charsets.UTF_8))
            z.closeEntry()
            z.putNextEntry(ZipEntry("$code.tsv"))
            z.write(rows.joinToString("\n") { row(it) }.toByteArray(Charsets.UTF_8))
            z.closeEntry()
        }
        return out.toByteArray()
    }

    fun read(bytes: ByteArray): List<Pack> {
        var manifest: String? = null
        val files = HashMap<String, String>()
        ZipInputStream(bytes.inputStream()).use { z ->
            while (true) {
                val entry = z.nextEntry ?: break
                if (entry.isDirectory) continue
                val text = z.readBytes().toString(Charsets.UTF_8)
                if (entry.name == "manifest.json") manifest = text else files[entry.name] = text
            }
        }
        val infos = PackCatalog.parseManifest(
            manifest ?: throw IllegalArgumentException("包内缺少 manifest.json")
        ) ?: throw IllegalArgumentException("manifest.json 格式无效")
        return infos.map { info ->
            val tsv = files[info.file]
                ?: throw IllegalArgumentException("包内缺少词库文件 ${info.file}")
            val rows = tsv.lineSequence()
                .mapNotNull { PackCatalog.parseRow(it) }
                .distinctBy { it.headword.lowercase() }
                .toList()
            if (rows.isEmpty()) throw IllegalArgumentException("词库 ${info.name} 没有有效单词")
            Pack(info, rows)
        }
    }

    /** 9 列 TSV；字段内的制表符/换行折叠为空格，保证行结构。 */
    fun row(r: PackRow): String = listOf(
        r.headword, r.phonetic, r.pos, r.meaning, r.example, r.exampleZh, r.mnemonic,
        r.tier.toString(), r.source
    ).joinToString("\t") { it.replace(Regex("[\\t\\r\\n]+"), " ") }
}