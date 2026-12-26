package com.ciyi.app.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path

/** WS6/A：latest.json 拉取、APK 流式下载/校验/清理、updates 缓存清理、安装前复核与网络边界。 */
class UpdateDownloadTest {
    private class FakeTransport(var responder: (String) -> TransportResponse) : DownloadTransport {
        val calls = mutableListOf<String>()
        override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int, headers: Map<String, String>): TransportResponse {
            calls += url
            return responder(url)
        }
    }

    private val apkBytes = "ciyi-apk-payload-91".toByteArray()
    private val apkSha = sha256(apkBytes)
    private val apkUrl = "https://github.com/tiandu1/ciyi/releases/download/v1.29.1-91/ciyi.apk"
    private val mirrorUrl = "https://tiandu1.github.io/ciyi/ciyi.apk"

    private fun sha256(bytes: ByteArray): String =
        PackDigest.toHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes))

    private fun manifest(
        sha: String = apkSha,
        size: Long = apkBytes.size.toLong(),
        url: String = apkUrl,
        mirrors: List<String> = emptyList(),
        minSdk: Int = 26,
        versionCode: Int = 91,
    ) = UpdateManifest(1, versionCode, "1.29.1", url, sha, size, "changelog", "2026-01-09T12:00:00Z", minSdk, mirrors)

    private fun manifestJson() = """{"schema":1,"versionCode":91,"versionName":"1.29.1","apkUrl":"$apkUrl","sha256":"$apkSha","sizeBytes":${apkBytes.size},"changelog":"notes","releasedAt":"2026-01-09T12:00:00Z","minSdk":26,"mirrors":[]}"""
    private fun ok(bytes: ByteArray = apkBytes, len: Long? = bytes.size.toLong()) = TransportResponse(200, len, null, ByteArrayInputStream(bytes))
    private fun tempDir(): File = Files.createTempDirectory("ciyi-update-test").toFile()

    @Test fun fetchLatestParsesAndFallsBackOnFailures() = runBlocking {
        val t = 1_700_000_040_000L
        val minute = t / 60_000L
        // 92-a：gh-pages 镜像首选（tiandu1.github.io），失败后回退 github releases/latest。
        val transport = FakeTransport { url ->
            if (url.startsWith(UpdateEndpoints.LATEST_ENDPOINTS[0])) throw IOException("fail")
            ok(manifestJson().toByteArray())
        }
        val result = DownloadClient(transport, backoffMs = emptyList()).fetchLatest(nowMs = t)
        assertTrue(result is DownloadResult.Success)
        assertEquals(91, (result as DownloadResult.Success).value.versionCode)
        assertEquals(3, transport.calls.size)
        assertEquals("${UpdateEndpoints.LATEST_JSON_MIRROR}?t=$minute", transport.calls[0])
        assertEquals(transport.calls[0], transport.calls[1])
        assertEquals("${UpdateEndpoints.LATEST_JSON}?t=$minute", transport.calls[2])

        // 92-b：更新清单解析失败用独立文案「更新清单无效，请稍后重试」，不复用词库清单文案。
        val invalidTransport = FakeTransport { ok("{}".toByteArray()) }
        val invalid = DownloadClient(invalidTransport, backoffMs = emptyList()).fetchLatest()
        assertEquals(DownloadFailure.UPDATE_MANIFEST_INVALID, (invalid as DownloadResult.Failure).failure)
        assertEquals("更新清单无效，请稍后重试", invalid.userMessage)
        assertNotEquals(DownloadFailure.INVALID_MANIFEST.message, invalid.userMessage)
        assertEquals("词库清单无效或已过期，请稍后重试", DownloadFailure.INVALID_MANIFEST.message)
        // 无效清单不重试同一端点（每端点 1 次），但会尝试后续端点
        assertEquals(UpdateEndpoints.LATEST_ENDPOINTS.size, invalidTransport.calls.size)
        val http = DownloadClient(FakeTransport { TransportResponse(404, 0, null, null) }, backoffMs = emptyList()).fetchLatest()
        assertEquals(DownloadFailure.HTTP_STATUS, (http as DownloadResult.Failure).failure)
        assertEquals(404, http.httpStatus)
    }

    @Test fun invalidLatestMirrorFallsThroughToNextEndpointAndKeepsCacheBuster() = runBlocking {
        val t = 1_700_000_040_000L
        val minute = t / 60_000L
        val transport = FakeTransport { url ->
            // 模拟 gh-pages 镜像返回坏 JSON（如 404 兜底 HTML/部署中），应回退 github 主源成功。
            if (url.startsWith(UpdateEndpoints.LATEST_JSON_MIRROR)) ok("not-json".toByteArray())
            else ok(manifestJson().toByteArray())
        }
        val result = DownloadClient(transport, backoffMs = emptyList()).fetchLatest(nowMs = t)
        assertTrue("镜像坏清单应回退下一端点成功", result is DownloadResult.Success)
        assertEquals(2, transport.calls.size)
        assertEquals("${UpdateEndpoints.LATEST_JSON_MIRROR}?t=$minute", transport.calls[0])
        assertEquals("${UpdateEndpoints.LATEST_JSON}?t=$minute", transport.calls[1])
        // 端点顺序与白名单：gh-pages 首选 → github latest → 滚动 tag update-latest。
        assertEquals(
            listOf(
                UpdateEndpoints.LATEST_JSON_MIRROR,
                UpdateEndpoints.LATEST_JSON,
                "https://github.com/tiandu1/ciyi/releases/download/update-latest/latest.json",
            ),
            UpdateEndpoints.LATEST_ENDPOINTS,
        )
        assertEquals("tiandu1.github.io", java.net.URI(UpdateEndpoints.LATEST_JSON_MIRROR).host)
        assertTrue(UpdateEndpoints.LATEST_ENDPOINTS.all(UpdateEndpoints::isAllowedUrl))
    }

    @Test fun downloadApkSuccessProgressAndCleanupOldFiles() = runBlocking {
        val cache = tempDir()
        try {
            val dir = File(cache, "updates").apply { mkdirs() }
            File(dir, "update-80.apk").writeText("old")
            File(dir, "update-91.apk.part").writeText("orphan")
            val transport = FakeTransport { ok() }
            val progress = mutableListOf<Long>()
            val r = DownloadClient(transport, backoffMs = emptyList())
                .downloadApk(manifest(), cache, currentVersionCode = 88) { progress += it }
            assertTrue(r is DownloadResult.Success)
            val file = (r as DownloadResult.Success).value
            assertEquals("update-91.apk", file.name)
            assertArrayEquals(apkBytes, file.readBytes())
            assertEquals(apkBytes.size.toLong(), progress.last())
            assertEquals(progress.sorted(), progress)
            assertFalse(File(dir, "update-80.apk").exists())
            assertFalse(File(dir, "update-91.apk.part").exists())
        } finally { cache.deleteRecursively() }
    }

    @Test fun downloadApkHashMismatchFallsBackToMirrorAndFailureCleansPart() = runBlocking {
        val cache = tempDir()
        try {
            val bad = apkBytes.copyOf().also { it[0] = (it[0] + 1).toByte() }
            val transport = FakeTransport { url -> if (url == apkUrl) ok(bad) else ok(apkBytes) }
            val r = DownloadClient(transport, backoffMs = emptyList())
                .downloadApk(manifest(mirrors = listOf(mirrorUrl)), cache, currentVersionCode = 88)
            assertTrue(r is DownloadResult.Success)
            assertArrayEquals(apkBytes, (r as DownloadResult.Success).value.readBytes())
            assertEquals(listOf(apkUrl, mirrorUrl), transport.calls)

            val cache2 = tempDir()
            try {
                val wrong = DownloadClient(FakeTransport { ok(apkBytes, len = null) }, backoffMs = emptyList())
                    .downloadApk(manifest(sha = "0".repeat(64)), cache2, currentVersionCode = 88)
                assertEquals(DownloadFailure.HASH_MISMATCH, (wrong as DownloadResult.Failure).failure)
                assertTrue(File(cache2, "updates").listFiles().isNullOrEmpty())
            } finally { cache2.deleteRecursively() }
        } finally { cache.deleteRecursively() }
    }

    @Test fun downloadApkCancelCleansTempAndUntrustedRejected() = runBlocking {
        val cache = tempDir()
        try {
            val transport = FakeTransport {
                TransportResponse(200, apkBytes.size.toLong(), null, object : InputStream() {
                    override fun read(): Int = throw kotlinx.coroutines.CancellationException("cancel")
                })
            }
            try {
                DownloadClient(transport, backoffMs = emptyList()).downloadApk(manifest(), cache, currentVersionCode = 88)
                throw AssertionError("取消应重抛")
            } catch (e: kotlinx.coroutines.CancellationException) {
                assertEquals("cancel", e.message)
            }
            assertTrue(File(cache, "updates").listFiles().isNullOrEmpty())
            val untrusted = DownloadClient(FakeTransport { ok() }, backoffMs = emptyList())
                .downloadApk(manifest(url = "https://evil.example.com/a.apk"), cache, 88)
            assertEquals(DownloadFailure.UNTRUSTED_URL, (untrusted as DownloadResult.Failure).failure)
        } finally { cache.deleteRecursively() }
    }

    @Test fun updateCleanupRemovesPartsOldAndUnkeptApks() {
        val dir = Files.createTempDirectory("ciyi-updates-cleanup").toFile()
        try {
            File(dir, "update-88.apk").writeText("old")
            File(dir, "update-90.apk").writeText("pending")
            File(dir, "update-91.apk.part").writeText("part")
            File(dir, "other.txt").writeText("keep")
            assertEquals(2, UpdateCleanup.cleanup(dir, keepVersion = 90, currentVersionCode = 88))
            assertFalse(File(dir, "update-88.apk").exists())
            assertTrue(File(dir, "update-90.apk").exists())
            assertFalse(File(dir, "update-91.apk.part").exists())
            assertTrue(File(dir, "other.txt").exists())
            // 新版本首启 current=90：旧包（含已安装的 90）清理
            assertEquals(1, UpdateCleanup.cleanup(dir, keepVersion = 90, currentVersionCode = 90))
            assertFalse(File(dir, "update-90.apk").exists())
            assertEquals(0, UpdateCleanup.cleanup(dir, keepVersion = null, currentVersionCode = 90))
            assertEquals("update-91.apk", UpdateCleanup.apkFileName(91))
            assertEquals(91, UpdateCleanup.versionOf("update-91.apk"))
            assertEquals(91, UpdateCleanup.versionOf("update-91.apk.part"))
            assertEquals(null, UpdateCleanup.versionOf("update-x.apk"))
            assertEquals(null, UpdateCleanup.versionOf("notes.txt"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun installPolicyVerifiesPathSizeHashVersionAndSdk() {
        val cache = tempDir()
        try {
            val dir = File(cache, "updates").apply { mkdirs() }
            val file = File(dir, "update-91.apk").apply { writeBytes(apkBytes) }
            val ok = UpdateInstallPolicy.verify(file, dir, manifest(), currentVersionCode = 90, currentSdk = 37)
            assertTrue(ok is UpdateInstallVerdict.Ok)
            assertEquals(91, (ok as UpdateInstallVerdict.Ok).versionCode)
            // 目录外文件拒绝
            val outside = File(cache, "evil.apk").apply { writeBytes(apkBytes) }
            assertTrue(UpdateInstallPolicy.verify(outside, dir, manifest(), 90, 37) is UpdateInstallVerdict.Rejected)
            // 大小不符
            val small = File(dir, "update-90.apk").apply { writeBytes(apkBytes.copyOf(3)) }
            assertTrue(UpdateInstallPolicy.verify(small, dir, manifest(), 90, 37) is UpdateInstallVerdict.Rejected)
            // sha 不符
            File(dir, "update-92.apk").writeBytes(apkBytes.copyOf().also { it[0] = (it[0] + 1).toByte() })
            assertTrue(UpdateInstallPolicy.verify(File(dir, "update-92.apk"), dir, manifest(versionCode = 92), 90, 37) is UpdateInstallVerdict.Rejected)
            // 降级/同版本拒绝
            assertTrue(UpdateInstallPolicy.verify(file, dir, manifest(), currentVersionCode = 91, currentSdk = 37) is UpdateInstallVerdict.Rejected)
            assertTrue(UpdateInstallPolicy.verify(file, dir, manifest(), currentVersionCode = 92, currentSdk = 37) is UpdateInstallVerdict.Rejected)
            // minSdk 不满足
            assertTrue(UpdateInstallPolicy.verify(file, dir, manifest(minSdk = 38), 90, 37) is UpdateInstallVerdict.Rejected)
        } finally { cache.deleteRecursively() }
    }

    @Test fun latestEndpointsSeamAcceptsOnlyWhitelistedNonEmptyOverride() {
        val testTag = "https://raw.githubusercontent.com/tiandu1/ciyi/update-test/latest.json"
        assertEquals(listOf(testTag), UpdateEndpoints.latestEndpoints(listOf(" $testTag ")))
        assertEquals(UpdateEndpoints.LATEST_ENDPOINTS, UpdateEndpoints.latestEndpoints(null))
        assertEquals(UpdateEndpoints.LATEST_ENDPOINTS, UpdateEndpoints.latestEndpoints(emptyList()))
        assertEquals(UpdateEndpoints.LATEST_ENDPOINTS, UpdateEndpoints.latestEndpoints(listOf("https://evil.example.com/latest.json")))
        assertEquals(UpdateEndpoints.LATEST_ENDPOINTS, UpdateEndpoints.latestEndpoints(listOf("http://github.com/latest.json")))
    }

    @Test fun networkPolicySingleEntryWhitelistAndNoClearText() {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve("app/src/main/java/com/ciyi/app/data/DownloadClient.kt")) }
            ?: error("root")
        val mainSrc = root.resolve("app/src/main/java/com/ciyi/app")
        val networkHits = mutableListOf<String>()
        Files.walk(mainSrc).filter { it.toString().endsWith(".kt") }.forEach { p ->
            val text = Files.readString(p)
            if (text.contains("openConnection(") || text.contains("HttpURLConnection")) {
                networkHits += p.fileName.toString()
            }
        }
        assertEquals("仅 DownloadClient 发起 HTTP 连接", listOf("DownloadClient.kt"), networkHits.distinct().sorted())
        val client = Files.readString(mainSrc.resolve("data/DownloadClient.kt"))
        assertFalse(client.contains("http://"))
        assertTrue(client.contains("requestMethod = \"GET\""))
        assertTrue(client.contains("instanceFollowRedirects = false"))
        assertFalse(client.contains("setDoOutput(true)"))
        assertFalse(client.contains("Cookie"))
        assertEquals(setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com", "tiandu1.github.io", "raw.githubusercontent.com"),
            UpdateEndpoints.ALLOWED_HOSTS)
        assertTrue(UpdateEndpoints.LATEST_JSON.startsWith("https://github.com/tiandu1/ciyi/releases/latest/download/"))
        assertTrue(UpdateEndpoints.LATEST_ENDPOINTS.all(UpdateEndpoints::isAllowedUrl))
        // 权限分阶段红线：91 主清单 6 权限（含 INTERNET + REQUEST_INSTALL_PACKAGES）；门禁按阶段 90/91 白名单
        val manifestText = Files.readString(root.resolve("app/src/main/AndroidManifest.xml"))
        assertTrue("91 应声明 INTERNET（白名单 HTTPS GET）", manifestText.contains("android.permission.INTERNET"))
        assertTrue("91 应声明 REQUEST_INSTALL_PACKAGES（应用内更新安装）", manifestText.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue(manifestText.contains("POST_NOTIFICATIONS"))
        val gate = Files.readString(root.resolve("tools/release-gate.cjs"))
        val stage90 = gate.substringAfter("90: {").substringBefore("91: {")
        val stage91 = gate.substringAfter("91: {").substringBefore("function permissionStageFor")
        assertTrue("90 阶段白名单含 INTERNET", stage90.contains("android.permission.INTERNET"))
        assertFalse("90 阶段白名单不得含 REQUEST_INSTALL_PACKAGES", stage90.contains("REQUEST_INSTALL_PACKAGES"))
        assertTrue("91 阶段白名单含 INTERNET 与 REQUEST_INSTALL_PACKAGES",
            stage91.contains("android.permission.INTERNET") && stage91.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue("91 阶段必需集含 REQUEST_INSTALL_PACKAGES", stage91.substringAfter("required:").contains("REQUEST_INSTALL_PACKAGES"))
    }
}
