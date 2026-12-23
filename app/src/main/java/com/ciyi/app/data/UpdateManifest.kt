package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject

/** WS6/A：latest.json 清单（App 自动更新）。 */
data class UpdateManifest(
    val schema: Int,
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val changelog: String,
    val releasedAt: String,
    val minSdk: Int,
    val mirrors: List<String>,
)

object UpdateManifestCodec {
    const val MAX_APK_BYTES = 60L * 1024 * 1024
    const val MAX_CHANGELOG_CHARS = 4_000
    const val MAX_MIRRORS = 3
    const val ERROR_MESSAGE = "更新清单无效，请稍后重试"

    private val VERSION_NAME_RE = Regex("^\\d+\\.\\d+\\.\\d+$")
    private val SHA256_RE = Regex("^[0-9a-f]{64}$")

    /** 缺字段/类型错误/越界/非法 URL/非法 hash/versionName → 整体 Invalid；未知字段忽略。 */
    fun parse(text: String): UpdateManifestParse {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            return UpdateManifestParse(null, ERROR_MESSAGE)
        }
        val schema = root.requireInt("schema", 1, 1) ?: return invalid()
        val versionCode = root.requireInt("versionCode", 1, Int.MAX_VALUE) ?: return invalid()
        val versionName = (root.opt("versionName") as? String)?.trim()
            ?.takeIf { VERSION_NAME_RE.matches(it) } ?: return invalid()
        val apkUrl = (root.opt("apkUrl") as? String)?.trim()
            ?.takeIf { UpdateEndpoints.isAllowedUrl(it) } ?: return invalid()
        val sha256 = (root.opt("sha256") as? String)?.trim()
            ?.takeIf { SHA256_RE.matches(it) && it == it.lowercase() } ?: return invalid()
        val sizeBytes = root.requireLong("sizeBytes", 1L, MAX_APK_BYTES) ?: return invalid()
        if (!root.has("changelog") || root.isNull("changelog")) return invalid()
        val changelogRaw = root.opt("changelog") as? String ?: return invalid()
        val releasedAt = (root.opt("releasedAt") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return invalid()
        val minSdk = root.requireInt("minSdk", 1, Int.MAX_VALUE) ?: return invalid()
        val mirrors = ArrayList<String>()
        if (root.has("mirrors") && !root.isNull("mirrors")) {
            val arr = root.opt("mirrors") as? JSONArray ?: return invalid()
            if (arr.length() > MAX_MIRRORS) return invalid()
            for (i in 0 until arr.length()) {
                val m = (arr.opt(i) as? String)?.trim() ?: return invalid()
                if (!UpdateEndpoints.isAllowedUrl(m)) return invalid()
                mirrors += m
            }
        }
        return UpdateManifestParse(
            UpdateManifest(
                schema = schema,
                versionCode = versionCode,
                versionName = versionName,
                apkUrl = apkUrl,
                sha256 = sha256,
                sizeBytes = sizeBytes,
                changelog = changelogRaw.take(MAX_CHANGELOG_CHARS),
                releasedAt = releasedAt,
                minSdk = minSdk,
                mirrors = mirrors,
            ),
            null,
        )
    }

    private fun invalid() = UpdateManifestParse(null, ERROR_MESSAGE)

    private fun JSONObject.requireInt(key: String, min: Int, max: Int): Int? {
        val v = opt(key) ?: return null
        if (v !is Number) return null
        val d = v.toDouble()
        if (d != Math.floor(d) || d < min.toDouble() || d > max.toDouble()) return null
        return d.toInt()
    }

    private fun JSONObject.requireLong(key: String, min: Long, max: Long): Long? {
        val v = opt(key) ?: return null
        if (v !is Number) return null
        val d = v.toDouble()
        if (d != Math.floor(d) || d < min.toDouble() || d > max.toDouble()) return null
        return d.toLong()
    }
}

data class UpdateManifestParse(val manifest: UpdateManifest?, val error: String?) {
    val ok: Boolean get() = manifest != null
}
