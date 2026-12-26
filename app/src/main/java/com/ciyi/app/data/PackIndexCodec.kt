package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.security.MessageDigest

/** 词库包索引（packs.json）与下载链路的纯逻辑/骨架；不触碰 Android 上下文，JVM 可直测。 */
data class PackIndexEntry(
    val id: String,
    val name: String,
    val description: String,
    val version: Int,
    val wordCount: Int,
    val tier1: Int,
    val sizeBytes: Long,
    val sha256: String,
    val url: String,
    val mirrors: List<String>,
    val minAppVersion: Int,
    val license: String,
)

data class PackIndex(
    val schema: Int,
    val updatedAt: String,
    val packs: List<PackIndexEntry>,
)

enum class PackUiState { DOWNLOADABLE, INSTALLED, UPDATE_AVAILABLE, LOCAL_ONLY, NEED_APP_UPGRADE }

data class LocalPackState(val code: String, val version: Int, val builtin: Boolean)

data class PackIndexParseResult(val index: PackIndex?, val error: String?) {
    val ok: Boolean get() = index != null
}

object UpdateEndpoints {
    /** 词库包索引：主 Pages → 滚动 tag 资产 → gh-pages raw 兜底。 */
    const val PACK_INDEX_PRIMARY = "https://tiandu1.github.io/ciyi/packs.json"
    val PACK_INDEX_ENDPOINTS = listOf(
        PACK_INDEX_PRIMARY,
        "https://github.com/tiandu1/ciyi/releases/download/packs-index/packs.json",
        "https://raw.githubusercontent.com/tiandu1/ciyi/gh-pages/packs.json",
    )

    /** App 更新清单：gh-pages 镜像首选（tiandu1.github.io 国内可达，随每次 Release 同步发布）；github 主源与滚动 tag 兜底。 */
    const val LATEST_JSON_MIRROR = "https://tiandu1.github.io/ciyi/latest.json"
    const val LATEST_JSON = "https://github.com/tiandu1/ciyi/releases/latest/download/latest.json"
    val LATEST_ENDPOINTS = listOf(
        LATEST_JSON_MIRROR,
        LATEST_JSON,
        "https://github.com/tiandu1/ciyi/releases/download/update-latest/latest.json",
    )

    val ALLOWED_HOSTS: Set<String> = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "tiandu1.github.io",
        "raw.githubusercontent.com",
    )

    /** WS6/A 可测 latest seam：debug/benchmark 可传白名单内的测试端点；release 永远传 null 走生产端点。 */
    fun latestEndpoints(override: List<String>? = null): List<String> {
        if (override != null) {
            val clean = override.map { it.trim() }.filter { it.isNotEmpty() }
            if (clean.isNotEmpty() && clean.all(::isAllowedUrl)) return clean
        }
        return LATEST_ENDPOINTS
    }

    /** WS5/B 可测 packs 索引 seam：debug/benchmark 可传白名单内测试端点；release 恒走生产端点。 */
    fun packIndexEndpoints(override: List<String>? = null): List<String> {
        if (override != null) {
            val clean = override.map { it.trim() }.filter { it.isNotEmpty() }
            if (clean.isNotEmpty() && clean.all(::isAllowedUrl)) return clean
        }
        return PACK_INDEX_ENDPOINTS
    }

    fun isAllowedUrl(url: String): Boolean {
        return try {
            val uri = URI(url)
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.userInfo == null &&
                uri.host != null &&
                uri.host.lowercase() in ALLOWED_HOSTS &&
                (uri.port == -1 || uri.port == 443)
        } catch (e: Exception) {
            false
        }
    }

    /** D-B2 版本防缓存：附加 ?t=<分钟时间戳>（同分钟复用，跨分钟变化）。 */
    fun withCacheBuster(url: String, nowMs: Long): String {
        val minutes = nowMs / 60_000L
        val clean = url.substringBefore('#')
        val sep = if (clean.contains('?')) "&" else "?"
        return "$clean${sep}t=$minutes"
    }
}

object PackIndexCodec {
    const val MAX_PACKS = 64
    const val MAX_SIZE_BYTES = 8L * 1024 * 1024
    const val MAX_WORD_COUNT = 100_000
    const val MAX_MIRRORS = 3
    const val ERROR_MESSAGE = "词库清单无效或已过期，请稍后重试"

    private val ID_RE = Regex("^[a-z0-9_]{1,32}$")
    private val SHA256_RE = Regex("^[0-9a-f]{64}$")

    fun parse(text: String): PackIndexParseResult {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            return PackIndexParseResult(null, ERROR_MESSAGE)
        }
        val schema = root.requireInt("schema", 1, 1)
            ?: return PackIndexParseResult(null, ERROR_MESSAGE)
        val updatedAt = (root.opt("updatedAt") as? String).orEmpty()
        val packsJson = root.opt("packs") as? JSONArray
            ?: return PackIndexParseResult(null, ERROR_MESSAGE)
        if (packsJson.length() < 1 || packsJson.length() > MAX_PACKS) {
            return PackIndexParseResult(null, ERROR_MESSAGE)
        }
        val out = ArrayList<PackIndexEntry>(packsJson.length())
        val seen = HashSet<String>()
        for (i in 0 until packsJson.length()) {
            val o = packsJson.opt(i) as? JSONObject
                ?: return PackIndexParseResult(null, ERROR_MESSAGE)
            val entry = parseEntry(o) ?: return PackIndexParseResult(null, ERROR_MESSAGE)
            if (!seen.add(entry.id)) return PackIndexParseResult(null, ERROR_MESSAGE)
            out += entry
        }
        return PackIndexParseResult(PackIndex(schema, updatedAt, out), null)
    }

    private fun parseEntry(o: JSONObject): PackIndexEntry? {
        val id = o.requireString("id", maxLen = 32) ?: return null
        if (!ID_RE.matches(id)) return null
        val name = o.requireString("name", maxLen = 24) ?: return null
        val description = o.optStringOrNull("description", 120) ?: return null
        val version = o.requireInt("version", 1, Int.MAX_VALUE) ?: return null
        val wordCount = o.requireInt("wordCount", 1, MAX_WORD_COUNT) ?: return null
        val tier1 = if (o.has("tier1") && !o.isNull("tier1")) {
            o.requireInt("tier1", 0, wordCount) ?: return null
        } else 0
        val sizeBytes = o.requireLong("sizeBytes", 1L, MAX_SIZE_BYTES) ?: return null
        val sha256 = o.requireString("sha256", maxLen = 64) ?: return null
        if (!SHA256_RE.matches(sha256)) return null
        val url = o.requireString("url", maxLen = 2048) ?: return null
        if (!UpdateEndpoints.isAllowedUrl(url)) return null
        val mirrors = ArrayList<String>()
        if (o.has("mirrors") && !o.isNull("mirrors")) {
            val arr = o.opt("mirrors") as? JSONArray ?: return null
            if (arr.length() > MAX_MIRRORS) return null
            for (i in 0 until arr.length()) {
                val m = arr.opt(i) as? String ?: return null
                if (!UpdateEndpoints.isAllowedUrl(m.trim())) return null
                mirrors += m.trim()
            }
        }
        val minAppVersion = o.requireInt("minAppVersion", 1, Int.MAX_VALUE) ?: return null
        val license = o.optStringOrNull("license", 120) ?: return null
        return PackIndexEntry(
            id = id, name = name, description = description, version = version,
            wordCount = wordCount, tier1 = tier1, sizeBytes = sizeBytes, sha256 = sha256,
            url = url, mirrors = mirrors, minAppVersion = minAppVersion, license = license,
        )
    }

    fun stateFor(entry: PackIndexEntry?, local: LocalPackState?, appVersionCode: Int): PackUiState {
        if (entry == null) return if (local == null) PackUiState.DOWNLOADABLE else PackUiState.LOCAL_ONLY
        if (entry.minAppVersion > appVersionCode) return PackUiState.NEED_APP_UPGRADE
        if (local == null) return PackUiState.DOWNLOADABLE
        return if (local.version < entry.version) PackUiState.UPDATE_AVAILABLE else PackUiState.INSTALLED
    }

    private fun JSONObject.requireString(key: String, maxLen: Int): String? {
        val v = opt(key) as? String ?: return null
        val t = v.trim()
        if (t.isEmpty() || t.length > maxLen) return null
        return t
    }

    private fun JSONObject.optStringOrNull(key: String, maxLen: Int): String? {
        if (!has(key) || isNull(key)) return ""
        val v = opt(key) as? String ?: return null
        if (v.length > maxLen) return null
        return v
    }

    private fun JSONObject.requireInt(key: String, min: Int, max: Int): Int? {
        val v = opt(key) ?: return null
        if (v !is Number) return null
        val d = v.toDouble()
        if (d != Math.floor(d)) return null
        if (d < min.toDouble() || d > max.toDouble()) return null
        return d.toInt()
    }

    private fun JSONObject.requireLong(key: String, min: Long, max: Long): Long? {
        val v = opt(key) ?: return null
        if (v !is Number) return null
        val d = v.toDouble()
        if (d != Math.floor(d)) return null
        if (d < min.toDouble() || d > max.toDouble()) return null
        return d.toLong()
    }
}

object PackCacheCleanup {
    /**
     * D-B5：清理 cacheDir/packs 下的 *.part 与不在活跃集合的 *.zip；目录清空后删除目录。
     * 其它文件不触碰；幂等；返回删除的文件数。
     */
    fun cleanup(dir: File, activeFiles: Set<String> = emptySet()): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        val files = dir.listFiles() ?: return 0
        var deleted = 0
        for (f in files) {
            if (!f.isFile) continue
            val name = f.name
            val managed = name.endsWith(".part") || name.endsWith(".zip")
            if (managed && name !in activeFiles && f.delete()) deleted++
        }
        if (dir.listFiles()?.isEmpty() == true) dir.delete()
        return deleted
    }
}

data class PackDigestResult(val bytes: Long, val sha256: String)

class PackSizeLimitException(val bytes: Long, val maxBytes: Long) :
    IOException("stream exceeds limit: $bytes > $maxBytes")

object PackDigest {
    const val BUFFER_SIZE = 16 * 1024

    /** 流式拷贝并计算 SHA-256；超过 maxBytes 立即抛 PackSizeLimitException（调用方负责删除临时文件）。 */
    fun copyAndHash(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long,
        onProgress: (Long) -> Unit = {},
    ): PackDigestResult {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw PackSizeLimitException(total, maxBytes)
            output.write(buf, 0, n)
            md.update(buf, 0, n)
            onProgress(total)
        }
        val hex = toHex(md.digest())
        return PackDigestResult(total, hex)
    }

    fun matches(result: PackDigestResult, expectedSize: Long, expectedSha256: String): Boolean =
        result.bytes == expectedSize && result.sha256.equals(expectedSha256, ignoreCase = false)

    fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
