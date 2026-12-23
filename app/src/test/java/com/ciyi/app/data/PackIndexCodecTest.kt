package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

/** WS5/B：packs.json 纯函数校验、状态机、端点防缓存、临时包清理与流式 SHA-256 骨架（全离线 JVM）。 */
class PackIndexCodecTest {

    private val shaA = "a".repeat(64)
    private val shaB = "b".repeat(64)

    private fun packJson(
        id: String = "cet4",
        extra: String = "",
        override: Map<String, String> = emptyMap(),
    ): String {
        val fields = linkedMapOf(
            "id" to "\"$id\"",
            "name" to "\"四级\"",
            "description" to "\"CET-4 核心词库\"",
            "version" to "3",
            "wordCount" to "3846",
            "tier1" to "1072",
            "sizeBytes" to "629187",
            "sha256" to "\"$shaA\"",
            "url" to "\"https://github.com/tiandu1/ciyi/releases/download/pack-cet4-v3/pack-cet4-v3.zip\"",
            "mirrors" to "[]",
            "minAppVersion" to "90",
            "license" to "\"ECDICT (MIT) / Tatoeba (CC-BY 2.0 FR)\"",
        )
        fields.putAll(override)
        return "{" + fields.entries.joinToString(",") { (k, v) -> "\"$k\":$v" } + extra + "}"
    }

    private fun indexJson(vararg packs: String, schema: String = "1", extra: String = ""): String =
        """{"schema":$schema,"updatedAt":"2026-12-28T00:00:00Z","packs":[${packs.joinToString(",")}]$extra}"""

    @Test fun validIndexParsesAllFieldsAndIgnoresUnknown() {
        val json = indexJson(packJson(extra = ",\"unknownField\":{\"a\":1}"), extra = ",\"extraTop\":true")
        val result = PackIndexCodec.parse(json)
        assertTrue(result.ok)
        val idx = result.index!!
        assertEquals(1, idx.schema)
        assertEquals("2026-12-28T00:00:00Z", idx.updatedAt)
        val p = idx.packs.single()
        assertEquals("cet4", p.id)
        assertEquals("四级", p.name)
        assertEquals("CET-4 核心词库", p.description)
        assertEquals(3, p.version)
        assertEquals(3846, p.wordCount)
        assertEquals(1072, p.tier1)
        assertEquals(629187L, p.sizeBytes)
        assertEquals(shaA, p.sha256)
        assertTrue(UpdateEndpoints.isAllowedUrl(p.url))
        assertTrue(p.mirrors.isEmpty())
        assertEquals(90, p.minAppVersion)
        assertEquals("ECDICT (MIT) / Tatoeba (CC-BY 2.0 FR)", p.license)
    }

    @Test fun optionalFieldsFallbackAndUpdatedAtInvalidDoesNotReject() {
        val minimal = """{"id":"cet6","name":" 六级 ","version":1,"wordCount":10,"sizeBytes":1,"sha256":"$shaB","url":"https://raw.githubusercontent.com/tiandu1/ciyi/gh-pages/x.zip","minAppVersion":1}"""
        val json = """{"schema":1,"updatedAt":"not-a-date","packs":[$minimal]}"""
        val r = PackIndexCodec.parse(json)
        assertTrue(r.ok)
        val p = r.index!!.packs.single()
        assertEquals("六级", p.name)
        assertEquals("", p.description)
        assertEquals(0, p.tier1)
        assertTrue(p.mirrors.isEmpty())
        assertEquals("", p.license)
        assertEquals("not-a-date", r.index.updatedAt)
        // 缺 updatedAt 也不拒绝（仅审计字段）
        val noTime = """{"schema":1,"packs":[$minimal]}"""
        assertTrue(PackIndexCodec.parse(noTime).ok)
    }

    @Test fun invalidRootOrSchemaRejected() {
        assertNull(PackIndexCodec.parse("not json").index)
        assertNull(PackIndexCodec.parse("[]").index)
        assertNull(PackIndexCodec.parse(indexJson(packJson(), schema = "2")).index)
        assertNull(PackIndexCodec.parse(indexJson(packJson(), schema = "\"1\"")).index)
        assertNull(PackIndexCodec.parse("""{"schema":1,"packs":[]}""").index)
        assertNull(PackIndexCodec.parse("""{"schema":1,"packs":{}}""").index)
        assertNotNull(PackIndexCodec.parse(indexJson(packJson())).index)
    }

    @Test fun packsOverLimitAndDuplicateIdRejected() {
        val many = (0 until 65).map { packJson(id = "p$it") }.toTypedArray()
        assertNull(PackIndexCodec.parse(indexJson(*many)).index)
        val okMany = (0 until 64).map { packJson(id = "p$it") }.toTypedArray()
        assertTrue(PackIndexCodec.parse(indexJson(*okMany)).ok)
        assertNull(PackIndexCodec.parse(indexJson(packJson(id = "cet4"), packJson(id = "cet4"))).index)
    }

    @Test fun invalidRequiredFieldsRejected() {
        val bad = listOf(
            mapOf("id" to "\"CET4\""),
            mapOf("id" to "\"a-b\""),
            mapOf("id" to "\"\""),
            mapOf("name" to "\"\""),
            mapOf("name" to "\"  \""),
            mapOf("name" to "\"${"x".repeat(25)}\""),
            mapOf("description" to "\"${"x".repeat(121)}\""),
            mapOf("version" to "0"),
            mapOf("version" to "1.5"),
            mapOf("version" to "\"3\""),
            mapOf("wordCount" to "0"),
            mapOf("wordCount" to "100001"),
            mapOf("tier1" to "-1"),
            mapOf("tier1" to "3847"),
            mapOf("sizeBytes" to "0"),
            mapOf("sizeBytes" to "${8L * 1024 * 1024 + 1}"),
            mapOf("sha256" to "\"${"A".repeat(64)}\""),
            mapOf("sha256" to "\"abc\""),
            mapOf("url" to "\"http://github.com/x.zip\""),
            mapOf("url" to "\"https://evil.example.com/x.zip\""),
            mapOf("url" to "\"https://user:pass@github.com/x.zip\""),
            mapOf("url" to "\"https://github.com:8443/x.zip\""),
            mapOf("url" to "\"https://github.com.evil.com/x.zip\""),
            mapOf("minAppVersion" to "0"),
            mapOf("license" to "\"${"x".repeat(121)}\""),
            mapOf("mirrors" to "\"not-array\""),
        )
        for (override in bad) {
            val r = PackIndexCodec.parse(indexJson(packJson(override = override)))
            assertFalse("应拒绝：$override", r.ok)
            assertEquals(PackIndexCodec.ERROR_MESSAGE, r.error)
        }
    }

    @Test fun mirrorsValidatedSameWhitelistAndLimit() {
        val good = packJson(override = mapOf(
            "mirrors" to "[\"https://tiandu1.github.io/ciyi/pack.zip\",\"https://objects.githubusercontent.com/x.zip\"]"
        ))
        assertTrue(PackIndexCodec.parse(indexJson(good)).ok)
        val tooMany = packJson(override = mapOf("mirrors" to (0 until 4).joinToString(",", "[", "]") { "\"https://github.com/$it.zip\"" }))
        assertNull(PackIndexCodec.parse(indexJson(tooMany)).index)
        val badHost = packJson(override = mapOf("mirrors" to "[\"https://example.com/x.zip\"]"))
        assertNull(PackIndexCodec.parse(indexJson(badHost)).index)
        val nonString = packJson(override = mapOf("mirrors" to "[1]"))
        assertNull(PackIndexCodec.parse(indexJson(nonString)).index)
    }

    @Test fun uiStatePrecedenceCoversAllFiveStates() {
        val entry = PackIndexCodec.parse(indexJson(packJson())).index!!.packs.single()
        assertEquals(PackUiState.DOWNLOADABLE, PackIndexCodec.stateFor(entry, null, appVersionCode = 90))
        assertEquals(PackUiState.INSTALLED, PackIndexCodec.stateFor(entry, LocalPackState("cet4", 3, true), 90))
        assertEquals(PackUiState.INSTALLED, PackIndexCodec.stateFor(entry, LocalPackState("cet4", 4, false), 90))
        assertEquals(PackUiState.UPDATE_AVAILABLE, PackIndexCodec.stateFor(entry, LocalPackState("cet4", 2, true), 90))
        assertEquals(PackUiState.NEED_APP_UPGRADE, PackIndexCodec.stateFor(entry, null, appVersionCode = 89))
        assertEquals(PackUiState.NEED_APP_UPGRADE, PackIndexCodec.stateFor(entry, LocalPackState("cet4", 3, true), 80))
        assertEquals(PackUiState.LOCAL_ONLY, PackIndexCodec.stateFor(null, LocalPackState("old", 1, true), 89))
        assertEquals(PackUiState.LOCAL_ONLY, PackIndexCodec.stateFor(null, LocalPackState("custom", 1, false), 89))
        assertEquals(PackUiState.DOWNLOADABLE, PackIndexCodec.stateFor(null, null, 89))
    }

    @Test fun endpointsAndCacheBuster() {
        assertTrue(UpdateEndpoints.isAllowedUrl("https://github.com/a/b.zip"))
        assertTrue(UpdateEndpoints.isAllowedUrl("https://tiandu1.github.io/ciyi/packs.json"))
        assertTrue(UpdateEndpoints.isAllowedUrl("https://raw.githubusercontent.com/tiandu1/ciyi/gh-pages/packs.json"))
        assertTrue(UpdateEndpoints.isAllowedUrl("https://objects.githubusercontent.com/x"))
        assertTrue(UpdateEndpoints.isAllowedUrl("https://release-assets.githubusercontent.com/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("https://gist.githubusercontent.com/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("http://github.com/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("https://github.com:444/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("https://user@github.com/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("ftp://github.com/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("not a url"))
        val t = 1_700_000_040_000L
        val minute = t / 60_000L
        assertEquals("https://tiandu1.github.io/ciyi/packs.json?t=$minute", UpdateEndpoints.withCacheBuster(UpdateEndpoints.PACK_INDEX_PRIMARY, t))
        assertEquals("https://github.com/x.json?a=1&t=$minute", UpdateEndpoints.withCacheBuster("https://github.com/x.json?a=1#frag", t))
        assertEquals(
            UpdateEndpoints.withCacheBuster(UpdateEndpoints.PACK_INDEX_PRIMARY, t),
            UpdateEndpoints.withCacheBuster(UpdateEndpoints.PACK_INDEX_PRIMARY, t + 59_999)
        )
        assertFalse(
            UpdateEndpoints.withCacheBuster(UpdateEndpoints.PACK_INDEX_PRIMARY, t) ==
                UpdateEndpoints.withCacheBuster(UpdateEndpoints.PACK_INDEX_PRIMARY, t + 60_000)
        )
        assertEquals(3, UpdateEndpoints.PACK_INDEX_ENDPOINTS.size)
        assertTrue(UpdateEndpoints.PACK_INDEX_ENDPOINTS.all(UpdateEndpoints::isAllowedUrl))
    }

    @Test fun cacheCleanupRemovesOrphansKeepsActiveAndOtherFilesAndDirHandling() {
        val dir = Files.createTempDirectory("ciyi-pack-cache").toFile()
        try {
            File(dir, "cet4-v3.zip.part").writeText("part")
            File(dir, "cet4-v2.zip").writeText("zip")
            File(dir, "cet6-v1.zip").writeText("active")
            File(dir, "notes.txt").writeText("keep")
            val deleted = PackCacheCleanup.cleanup(dir, activeFiles = setOf("cet6-v1.zip"))
            assertEquals(2, deleted)
            assertFalse(File(dir, "cet4-v3.zip.part").exists())
            assertFalse(File(dir, "cet4-v2.zip").exists())
            assertTrue(File(dir, "cet6-v1.zip").exists())
            assertTrue(File(dir, "notes.txt").exists())
            assertTrue(dir.exists())
            // 幂等
            assertEquals(0, PackCacheCleanup.cleanup(dir, activeFiles = setOf("cet6-v1.zip")))
            // 删除剩余托管文件后目录仍含 notes.txt → 不删目录
            File(dir, "cet6-v1.zip").delete()
            assertEquals(0, PackCacheCleanup.cleanup(dir))
            assertTrue(dir.exists())
            File(dir, "notes.txt").delete()
            assertEquals(0, PackCacheCleanup.cleanup(dir))
            assertFalse("空目录应清理", dir.exists())
            // 目录不存在/非目录安全返回
            assertEquals(0, PackCacheCleanup.cleanup(dir))
            val file = File(dir.parentFile, "ciyi-not-dir-${System.nanoTime()}")
            file.writeText("x")
            assertEquals(0, PackCacheCleanup.cleanup(file))
            file.delete()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun downloadPolicyConstantsAndMessagesMatchSpec() {
        assertEquals(8_000, DownloadPolicy.INDEX_CONNECT_TIMEOUT_MS)
        assertEquals(15_000, DownloadPolicy.INDEX_READ_TIMEOUT_MS)
        assertEquals(35_000L, DownloadPolicy.INDEX_TOTAL_BUDGET_MS)
        assertEquals(64L * 1024, DownloadPolicy.MAX_INDEX_BYTES)
        assertEquals(listOf(500L, 1_000L), DownloadPolicy.RETRY_BACKOFF_MS)
        assertEquals("下载服务暂不可用（HTTP 503），请稍后重试", DownloadFailure.HTTP_STATUS.userMessage(503))
        assertEquals("下载服务暂不可用，请稍后重试", DownloadFailure.HTTP_STATUS.userMessage())
        assertEquals("词库清单无效或已过期，请稍后重试", DownloadFailure.INVALID_MANIFEST.message)
        assertEquals("cet4-v3.zip.part", DownloadPolicy.partFileName("cet4", 3))
        assertEquals("cet4-v3.zip", DownloadPolicy.zipFileName("cet4", 3))
    }

    @Test fun digestCopyHashesAndEnforcesMaxBytes() {
        val data = "hello".toByteArray()
        val out = ByteArrayOutputStream()
        val progress = ArrayList<Long>()
        val res = PackDigest.copyAndHash(ByteArrayInputStream(data), out, maxBytes = 100, onProgress = { progress += it })
        assertEquals(5L, res.bytes)
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", res.sha256)
        assertEquals("hello", out.toString(Charsets.UTF_8))
        assertEquals(listOf(5L), progress)
        assertTrue(PackDigest.matches(res, 5L, res.sha256))
        assertFalse(PackDigest.matches(res, 4L, res.sha256))
        assertFalse(PackDigest.matches(res, 5L, "0".repeat(64)))
        try {
            PackDigest.copyAndHash(ByteArrayInputStream(ByteArray(10)), ByteArrayOutputStream(), maxBytes = 9)
            throw AssertionError("应抛大小超限")
        } catch (e: PackSizeLimitException) {
            assertEquals(10L, e.bytes)
        }
    }
}
