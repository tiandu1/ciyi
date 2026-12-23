package com.ciyi.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.nio.file.Files

/** WS5/B：DownloadClient（FakeTransport，离线）与 PackRepository 集成骨架。 */
class DownloadClientTest {

    private data class Call(val url: String, val headers: Map<String, String>, val connectTimeout: Int, val readTimeout: Int)

    private class FakeTransport(var responder: (String) -> TransportResponse) : DownloadTransport {
        val calls = mutableListOf<Call>()
        override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int, headers: Map<String, String>): TransportResponse {
            calls += Call(url, headers, connectTimeoutMs, readTimeoutMs)
            return responder(url)
        }
    }

    private val primaryZip = "https://github.com/tiandu1/ciyi/releases/download/pack-cet4-v3/pack-cet4-v3.zip"
    private val mirrorZip = "https://tiandu1.github.io/ciyi/pack-cet4-v3.zip"
    private val payload = "ciyi-pack-payload-v3".toByteArray()
    private val payloadSha = sha256(payload)

    private fun sha256(bytes: ByteArray): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return PackDigest.toHex(md.digest(bytes))
    }

    private fun entry(
        url: String = primaryZip,
        mirrors: List<String> = emptyList(),
        size: Long = payload.size.toLong(),
        sha: String = payloadSha,
        version: Int = 3,
    ) = PackIndexEntry(
        id = "cet4", name = "四级", description = "", version = version, wordCount = 10, tier1 = 1,
        sizeBytes = size, sha256 = sha, url = url, mirrors = mirrors, minAppVersion = 90, license = "",
    )

    private fun okResponse(bytes: ByteArray = payload, contentLength: Long? = bytes.size.toLong()) =
        TransportResponse(200, contentLength, null, ByteArrayInputStream(bytes))

    private fun manifestJson(): String {
        val p = """{"id":"cet4","name":"四级","version":3,"wordCount":10,"tier1":1,"sizeBytes":${payload.size},"sha256":"$payloadSha","url":"$primaryZip","minAppVersion":90}"""
        return """{"schema":1,"updatedAt":"2026-12-28T00:00:00Z","packs":[$p]}"""
    }

    private fun tempCache(): File = Files.createTempDirectory("ciyi-dl-test").toFile()

    private fun cleanup(dir: File) { dir.deleteRecursively() }

    @Test fun manifestFetchesWithCacheBusterRetriesThenEndpointFallback() = runBlocking {
        val t = 1_700_000_040_000L
        val minute = t / 60_000L
        val transport = FakeTransport { url ->
            if (url.startsWith(UpdateEndpoints.PACK_INDEX_PRIMARY)) throw IOException("boom")
            okResponse(manifestJson().toByteArray())
        }
        val client = DownloadClient(transport, backoffMs = emptyList())
        val result = client.fetchManifest(listOf(UpdateEndpoints.PACK_INDEX_PRIMARY, UpdateEndpoints.PACK_INDEX_ENDPOINTS[1]), nowMs = t)
        assertTrue(result is DownloadResult.Success)
        val index = (result as DownloadResult.Success).value
        assertEquals("cet4", index.packs.single().id)
        assertEquals(3, transport.calls.size)
        assertEquals("https://tiandu1.github.io/ciyi/packs.json?t=$minute", transport.calls[0].url)
        assertEquals(transport.calls[0].url, transport.calls[1].url)
        assertTrue(transport.calls[2].url.startsWith(UpdateEndpoints.PACK_INDEX_ENDPOINTS[1]) && transport.calls[2].url.endsWith("?t=$minute"))
        val headers = transport.calls[0].headers
        assertEquals("no-cache", headers["Cache-Control"])
        assertEquals("no-cache", headers["Pragma"])
        assertEquals(DownloadPolicy.INDEX_CONNECT_TIMEOUT_MS, transport.calls[0].connectTimeout)
        assertEquals(DownloadPolicy.INDEX_READ_TIMEOUT_MS, transport.calls[0].readTimeout)
    }

    @Test fun manifestInvalidJsonAndHttpStatusMapToFailures() = runBlocking {
        val invalid = FakeTransport { okResponse("not-json".toByteArray()) }
        val r1 = DownloadClient(invalid, backoffMs = emptyList()).fetchManifest(listOf(UpdateEndpoints.PACK_INDEX_PRIMARY))
        assertTrue(r1 is DownloadResult.Failure)
        assertEquals(DownloadFailure.INVALID_MANIFEST, (r1 as DownloadResult.Failure).failure)
        assertEquals(1, invalid.calls.size) // 无效清单不重试同端点

        val http = FakeTransport { TransportResponse(503, 0, null, null) }
        val r2 = DownloadClient(http, backoffMs = emptyList()).fetchManifest(listOf(UpdateEndpoints.PACK_INDEX_PRIMARY))
        assertTrue(r2 is DownloadResult.Failure)
        val f2 = r2 as DownloadResult.Failure
        assertEquals(DownloadFailure.HTTP_STATUS, f2.failure)
        assertEquals(503, f2.httpStatus)
        assertEquals("下载服务暂不可用（HTTP 503），请稍后重试", f2.userMessage)
        assertEquals(2, http.calls.size)

        val timeout = FakeTransport { throw SocketTimeoutException("timeout") }
        val r3 = DownloadClient(timeout, backoffMs = emptyList()).fetchManifest(listOf(UpdateEndpoints.PACK_INDEX_PRIMARY))
        assertEquals(DownloadFailure.OFFLINE_OR_TIMEOUT, (r3 as DownloadResult.Failure).failure)
        assertEquals("无法连接网络或连接超时，请检查网络后重试", r3.userMessage)
    }

    @Test fun manifestBodyOverLimitRejected() = runBlocking {
        val big = ByteArray((DownloadPolicy.MAX_INDEX_BYTES + 1).toInt()) { ' '.code.toByte() }
        val transport = FakeTransport { okResponse(big, contentLength = null) }
        val r = DownloadClient(transport, backoffMs = emptyList()).fetchManifest(listOf(UpdateEndpoints.PACK_INDEX_PRIMARY))
        assertEquals(DownloadFailure.INVALID_MANIFEST, (r as DownloadResult.Failure).failure)
    }

    @Test fun downloadSuccessStreamsProgressAndKeepsZip() = runBlocking {
        val cache = tempCache()
        try {
            val transport = FakeTransport { okResponse() }
            val client = DownloadClient(transport, backoffMs = emptyList())
            val progress = mutableListOf<Long>()
            val result = client.downloadPackage(entry(), cache) { progress += it }
            assertTrue(result is DownloadResult.Success)
            val zip = (result as DownloadResult.Success).value
            assertTrue(zip.exists())
            assertFalse(File(cache, "packs/cet4-v3.zip.part").exists())
            assertArrayEquals(payload, zip.readBytes())
            assertEquals(payload.size.toLong(), progress.last())
            assertEquals(progress.sorted(), progress)
            assertTrue(progress.zipWithNext().all { (a, b) -> b >= a })
            assertEquals(1, transport.calls.size)
            assertEquals(DownloadPolicy.BINARY_CONNECT_TIMEOUT_MS, transport.calls[0].connectTimeout)
            assertEquals(DownloadPolicy.BINARY_READ_TIMEOUT_MS, transport.calls[0].readTimeout)
        } finally { cleanup(cache) }
    }

    @Test fun hashMismatchDeletesTempAndFallsBackToMirror() = runBlocking {
        val cache = tempCache()
        try {
            val bad = payload.copyOf().also { it[0] = (it[0] + 1).toByte() }
            val transport = FakeTransport { url ->
                if (url == primaryZip) okResponse(bad) else okResponse(payload)
            }
            val result = DownloadClient(transport, backoffMs = emptyList())
                .downloadPackage(entry(mirrors = listOf(mirrorZip)), cache)
            assertTrue(result is DownloadResult.Success)
            val zip = (result as DownloadResult.Success).value
            assertEquals("cet4-v3.zip", zip.name)
            assertArrayEquals(payload, zip.readBytes())
            // 有 mirrors 时校验失败不重试同一 URL：主 1 次 + 镜像 1 次
            assertEquals(listOf(primaryZip, mirrorZip), transport.calls.map { it.url })
            assertFalse(File(cache, "packs/cet4-v3.zip.part").exists())
        } finally { cleanup(cache) }
    }

    @Test fun sizeAndHashFailuresCleanFilesAndMapMessages() = runBlocking {
        val cache = tempCache()
        try {
            val sizeTransport = FakeTransport { okResponse(payload, contentLength = payload.size + 1L) }
            val r1 = DownloadClient(sizeTransport, backoffMs = emptyList()).downloadPackage(entry(), cache)
            assertEquals(DownloadFailure.SIZE_MISMATCH, (r1 as DownloadResult.Failure).failure)
            assertEquals("下载文件大小不符，已删除临时文件，请重试", r1.userMessage)
            assertTrue(File(cache, "packs").listFiles().isNullOrEmpty())
            assertEquals(2, sizeTransport.calls.size) // 单候选允许 1 次重试

            val wrongHash = FakeTransport { okResponse(payload, contentLength = null) }
            val r2 = DownloadClient(wrongHash, backoffMs = emptyList())
                .downloadPackage(entry(sha = "0".repeat(64)), cache)
            assertEquals(DownloadFailure.HASH_MISMATCH, (r2 as DownloadResult.Failure).failure)
            assertEquals("下载校验失败，已删除临时文件，请重试", r2.userMessage)
            assertTrue(File(cache, "packs").listFiles().isNullOrEmpty())

            val tooBig = FakeTransport { okResponse(payload + "extra".toByteArray(), contentLength = null) }
            val r3 = DownloadClient(tooBig, backoffMs = emptyList()).downloadPackage(entry(), cache)
            assertEquals(DownloadFailure.SIZE_MISMATCH, (r3 as DownloadResult.Failure).failure)
            assertTrue(File(cache, "packs").listFiles().isNullOrEmpty())
        } finally { cleanup(cache) }
    }

    @Test fun httpRetryThenMirrorAndUntrustedUrlHandling() = runBlocking {
        val cache = tempCache()
        try {
            var primaryCalls = 0
            val transport = FakeTransport { url ->
                if (url == primaryZip) {
                    primaryCalls++
                    TransportResponse(503, 0, null, null)
                } else okResponse()
            }
            val r = DownloadClient(transport, backoffMs = emptyList())
                .downloadPackage(entry(mirrors = listOf(mirrorZip)), cache)
            assertTrue(r is DownloadResult.Success)
            assertEquals(2, primaryCalls)
            assertEquals(listOf(primaryZip, primaryZip, mirrorZip), transport.calls.map { it.url })

            val untrusted = DownloadClient(FakeTransport { okResponse() }, backoffMs = emptyList())
                .downloadPackage(entry(url = "https://evil.example.com/pack.zip"), cache)
            assertEquals(DownloadFailure.UNTRUSTED_URL, (untrusted as DownloadResult.Failure).failure)
            assertEquals("下载地址不受信任，已停止下载", untrusted.userMessage)
        } finally { cleanup(cache) }
    }

    @Test fun redirectsAllowedOnlyWithinWhitelistAndMaxFiveHops() = runBlocking {
        val cache = tempCache()
        try {
            val allowedRedirect = FakeTransport { url ->
                if (url == primaryZip) TransportResponse(302, 0, "https://raw.githubusercontent.com/tiandu1/ciyi/gh-pages/pack.zip", null)
                else okResponse()
            }
            val ok = DownloadClient(allowedRedirect, backoffMs = emptyList()).downloadPackage(entry(), cache)
            assertTrue(ok is DownloadResult.Success)
            assertEquals(2, allowedRedirect.calls.size)

            val evilRedirect = FakeTransport { TransportResponse(302, 0, "https://evil.example.com/x.zip", null) }
            val bad = DownloadClient(evilRedirect, backoffMs = emptyList()).downloadPackage(entry(), cache)
            assertEquals(DownloadFailure.UNTRUSTED_URL, (bad as DownloadResult.Failure).failure)
            assertEquals(1, evilRedirect.calls.size)

            val loop = FakeTransport { url ->
                val next = if (url == primaryZip) mirrorZip else primaryZip
                TransportResponse(302, 0, next, null)
            }
            val loopResult = DownloadClient(loop, backoffMs = emptyList()).downloadPackage(entry(), cache)
            assertEquals(DownloadFailure.UNTRUSTED_URL, (loopResult as DownloadResult.Failure).failure)
            assertEquals(DownloadPolicy.MAX_REDIRECTS + 1, loop.calls.size)

            val localPart = File(cache, "packs/cet4-v3.zip.part")
            assertFalse(localPart.exists())
        } finally { cleanup(cache) }
    }

    @Test fun cancellationDeletesPartAndZip() = runBlocking {
        val cache = tempCache()
        try {
            val transport = FakeTransport {
                val throwing = object : InputStream() {
                    override fun read(): Int = throw CancellationException("user cancelled")
                }
                TransportResponse(200, payload.size.toLong(), null, throwing)
            }
            try {
                DownloadClient(transport, backoffMs = emptyList()).downloadPackage(entry(), cache)
                fail("取消异常必须重抛")
            } catch (e: CancellationException) {
                assertEquals("user cancelled", e.message)
            }
            val dir = File(cache, "packs")
            assertTrue(dir.listFiles().isNullOrEmpty())
            assertFalse(File(dir, "cet4-v3.zip.part").exists())
            assertFalse(File(dir, "cet4-v3.zip").exists())
        } finally { cleanup(cache) }
    }

    @Test fun repositoryLoadsIndexCleansCacheMapsRowsAndDownloads() = runBlocking {
        val cache = tempCache()
        try {
            val dir = File(cache, "packs").apply { mkdirs() }
            val orphan = File(dir, "old-v1.zip.part").apply { writeText("orphan") }
            val transport = FakeTransport { url ->
                if (url.startsWith(UpdateEndpoints.PACK_INDEX_PRIMARY)) okResponse(manifestJson().toByteArray())
                else okResponse()
            }
            val repo = PackRepository(cacheDir = cache, appVersionCode = 90, client = DownloadClient(transport, backoffMs = emptyList()))
            val loaded = repo.loadIndex(listOf(UpdateEndpoints.PACK_INDEX_PRIMARY), nowMs = 1_700_000_040_000L)
            assertTrue(loaded is DownloadResult.Success)
            assertFalse(orphan.exists())
            val index = (loaded as DownloadResult.Success).value
            val rows = repo.rows(index, listOf(LocalPackState("cet4", 2, true), LocalPackState("legacy", 1, true)))
            assertEquals(2, rows.size)
            assertEquals(PackUiState.UPDATE_AVAILABLE, rows[0].state)
            assertEquals("cet4", rows[0].entry?.id)
            assertEquals(PackUiState.LOCAL_ONLY, rows[1].state)
            assertNotNull(rows[1].local)
            val older = repo.rows(index, emptyList())
            assertEquals(PackUiState.DOWNLOADABLE, older.single().state)
            val downloaded = repo.download(index.packs.single()) {}
            assertTrue(downloaded is DownloadResult.Success)
            val zip = (downloaded as DownloadResult.Success).value
            assertTrue(zip.exists())
            // 清理入口可删除残留
            File(dir, "stale.zip").writeText("x")
            assertTrue(repo.cleanupCache() >= 1)
            assertFalse(File(dir, "stale.zip").exists())
        } finally { cleanup(cache) }
    }
}
