package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WS6/A：latest.json 解析/拒绝矩阵。 */
class UpdateManifestCodecTest {
    private val sha = "a".repeat(64)
    private val apkUrl = "https://github.com/tiandu1/ciyi/releases/download/v1.29.1-91/ciyi.apk"

    private fun json(override: Map<String, String> = emptyMap(), drop: Set<String> = emptySet(), extra: String = ""): String {
        val fields = linkedMapOf(
            "schema" to "1",
            "versionCode" to "91",
            "versionName" to "\"1.29.1\"",
            "apkUrl" to "\"$apkUrl\"",
            "sha256" to "\"$sha\"",
            "sizeBytes" to "11200000",
            "changelog" to "\"1. 应用内检查更新\\n2. 修复若干问题\"",
            "releasedAt" to "\"2026-01-09T12:00:00Z\"",
            "minSdk" to "26",
            "mirrors" to "[]",
        )
        fields.putAll(override)
        drop.forEach { fields.remove(it) }
        return "{" + fields.entries.joinToString(",") { (k, v) -> "\"$k\":$v" } + extra + "}"
    }

    @Test fun validManifestParsesAllFieldsAndTruncatesChangelog() {
        val r = UpdateManifestCodec.parse(json(override = mapOf("mirrors" to "[\"https://tiandu1.github.io/ciyi/app.apk\"]"), extra = ",\"unknown\":12"))
        assertTrue(r.ok)
        val m = r.manifest!!
        assertEquals(1, m.schema)
        assertEquals(91, m.versionCode)
        assertEquals("1.29.1", m.versionName)
        assertEquals(apkUrl, m.apkUrl)
        assertEquals(sha, m.sha256)
        assertEquals(11_200_000L, m.sizeBytes)
        assertEquals("1. 应用内检查更新\n2. 修复若干问题", m.changelog)
        assertEquals("2026-01-09T12:00:00Z", m.releasedAt)
        assertEquals(26, m.minSdk)
        assertEquals(listOf("https://tiandu1.github.io/ciyi/app.apk"), m.mirrors)

        val longLog = "字".repeat(4500)
        val longRes = UpdateManifestCodec.parse(json(override = mapOf("changelog" to "\"$longLog\"")))
        assertTrue(longRes.ok)
        assertEquals(UpdateManifestCodec.MAX_CHANGELOG_CHARS, longRes.manifest!!.changelog.length)
        // 空 changelog 允许（键必须存在）
        assertTrue(UpdateManifestCodec.parse(json(override = mapOf("changelog" to "\"\""))).ok)
        // mirrors 缺省视为空
        assertTrue(UpdateManifestCodec.parse(json(drop = setOf("mirrors"))).ok)
    }

    @Test fun invalidManifestsRejectedAsWhole() {
        assertFalse(UpdateManifestCodec.parse("not-json").ok)
        assertFalse(UpdateManifestCodec.parse("[]").ok)
        val bad = listOf(
            mapOf("schema" to "2"),
            mapOf("versionCode" to "0"),
            mapOf("versionCode" to "1.5"),
            mapOf("versionCode" to "\"91\""),
            mapOf("versionName" to "\"1.29\""),
            mapOf("versionName" to "\"v1.29.1\""),
            mapOf("apkUrl" to "\"http://github.com/a.apk\""),
            mapOf("apkUrl" to "\"https://evil.example.com/a.apk\""),
            mapOf("apkUrl" to "\"https://github.com:8443/a.apk\""),
            mapOf("sha256" to "\"${"A".repeat(64)}\""),
            mapOf("sha256" to "\"abc\""),
            mapOf("sizeBytes" to "0"),
            mapOf("sizeBytes" to "${UpdateManifestCodec.MAX_APK_BYTES + 1}"),
            mapOf("changelog" to "123"),
            mapOf("changelog" to "null"),
            mapOf("releasedAt" to "\"\""),
            mapOf("minSdk" to "0"),
            mapOf("mirrors" to "\"x\""),
            mapOf("mirrors" to (0 until 4).joinToString(",", "[", "]") { "\"https://github.com/$it.apk\"" }),
            mapOf("mirrors" to "[\"https://evil.example.com/a.apk\"]"),
            mapOf("mirrors" to "[1]"),
        )
        for (override in bad) {
            val r = UpdateManifestCodec.parse(json(override = override))
            assertFalse("应拒绝 $override", r.ok)
            assertEquals(UpdateManifestCodec.ERROR_MESSAGE, r.error)
            assertNull(r.manifest)
        }
        for (missing in listOf("schema", "versionCode", "versionName", "apkUrl", "sha256", "sizeBytes",
            "changelog", "releasedAt", "minSdk")) {
            assertFalse("缺 $missing 应拒绝", UpdateManifestCodec.parse(json(drop = setOf(missing))).ok)
        }
        assertNotNull(UpdateManifestCodec.parse(json()).manifest)
    }
}
