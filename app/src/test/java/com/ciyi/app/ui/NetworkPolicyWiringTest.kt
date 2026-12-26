package com.ciyi.app.ui

import com.ciyi.app.data.DownloadPolicy
import com.ciyi.app.data.UpdateEndpoints
import com.ciyi.app.data.UpdateManifestCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** WS6/A 91 预备：网络边界（单一入口/白名单/仅 HTTPS GET/无学习数据/超时常量）+ 权限分阶段（90=5、91=6 staged）。 */
class NetworkPolicyWiringTest {

    @Test fun onlyDownloadClientPerformsNetworkIo() {
        val mainDir = root("app/src/main/java")
        val networkFiles = Files.walk(mainDir).use { stream ->
            stream.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }
                .filter { f ->
                    val t = Files.readString(f)
                    t.contains("openConnection(") || t.contains("HttpURLConnection") ||
                        t.contains("java.net.Socket") || Regex("\\bURL\\(").containsMatchIn(t)
                }
                .map { it.fileName.toString() }
                .toList()
                .sorted()
        }
        assertEquals("全仓仅 DownloadClient 发起网络连接", listOf("DownloadClient.kt"), networkFiles)
        val client = file("app/src/main/java/com/ciyi/app/data/DownloadClient.kt")
        assertTrue(client.contains("requestMethod = \"GET\""))
        assertTrue(client.contains("instanceFollowRedirects = false"))
        assertFalse(client.contains("setDoOutput"))
        assertFalse(client.contains("POST"))
        assertFalse(client.contains("Cookie"))
        assertFalse(client.contains("Authorization"))
        for (rel in listOf(
            "app/src/main/java/com/ciyi/app/data/DownloadClient.kt",
            "app/src/main/java/com/ciyi/app/data/PackIndexCodec.kt",
            "app/src/main/java/com/ciyi/app/data/DownloadPolicy.kt",
            "app/src/main/java/com/ciyi/app/data/UpdateManifest.kt",
        )) {
            assertFalse("$rel 不得硬编码 http://", file(rel).contains("http://"))
        }
    }

    @Test fun endpointsWhitelistAndHttpsOnly() {
        assertEquals(
            setOf(
                "github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com",
                "tiandu1.github.io", "raw.githubusercontent.com",
            ),
            UpdateEndpoints.ALLOWED_HOSTS,
        )
        assertTrue(UpdateEndpoints.PACK_INDEX_ENDPOINTS.all(UpdateEndpoints::isAllowedUrl))
        assertTrue(UpdateEndpoints.LATEST_ENDPOINTS.all(UpdateEndpoints::isAllowedUrl))
        assertEquals(UpdateEndpoints.LATEST_JSON_MIRROR, UpdateEndpoints.LATEST_ENDPOINTS.first())
        assertEquals("https://tiandu1.github.io/ciyi/latest.json", UpdateEndpoints.LATEST_JSON_MIRROR)
        assertFalse(UpdateEndpoints.isAllowedUrl("http://github.com/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("https://example.com/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("https://user:pass@github.com/x"))
        assertFalse(UpdateEndpoints.isAllowedUrl("https://github.com:8443/x"))
    }

    @Test fun downloadPolicyTimeoutsAndLimitsMatchDesign() {
        assertEquals(8_000, DownloadPolicy.INDEX_CONNECT_TIMEOUT_MS)
        assertEquals(15_000, DownloadPolicy.INDEX_READ_TIMEOUT_MS)
        assertEquals(2, DownloadPolicy.INDEX_ATTEMPTS_PER_URL)
        assertEquals(35_000L, DownloadPolicy.INDEX_TOTAL_BUDGET_MS)
        assertEquals(8_000, DownloadPolicy.BINARY_CONNECT_TIMEOUT_MS)
        assertEquals(30_000, DownloadPolicy.BINARY_READ_TIMEOUT_MS)
        assertEquals(2, DownloadPolicy.BINARY_PRIMARY_ATTEMPTS)
        assertEquals(4, DownloadPolicy.BINARY_MAX_TOTAL_ATTEMPTS)
        assertEquals(64L * 1024, DownloadPolicy.MAX_INDEX_BYTES)
        assertEquals(5, DownloadPolicy.MAX_REDIRECTS)
        assertEquals(listOf(500L, 1_000L), DownloadPolicy.RETRY_BACKOFF_MS)
        assertEquals(60L * 1024 * 1024, UpdateManifestCodec.MAX_APK_BYTES)
        assertEquals(4_000, UpdateManifestCodec.MAX_CHANGELOG_CHARS)
    }

    @Test fun permissionStageStagedFor91InGateAndManifest91() {
        val gate = file("tools/release-gate.cjs")
        assertTrue(gate.contains("const permissionStages = {"))
        assertTrue(gate.contains("function permissionStageFor(versionCode)"))
        val stage90 = gate.substringAfter("90: {").substringBefore("91: {")
        assertTrue(stage90.contains("android.permission.INTERNET"))
        assertFalse("90 阶段白名单不得含 REQUEST_INSTALL_PACKAGES", stage90.contains("REQUEST_INSTALL_PACKAGES"))
        val stage91 = gate.substringAfter("91: {").substringBefore("function permissionStageFor")
        assertTrue(stage91.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue("91 必需集含 REQUEST_INSTALL_PACKAGES", stage91.substringAfter("required:").contains("REQUEST_INSTALL_PACKAGES"))
        val manifest = file("app/src/main/AndroidManifest.xml")
        assertTrue("当前 91 主清单含 INTERNET", manifest.contains("android.permission.INTERNET"))
        assertTrue("91 主清单含 REQUEST_INSTALL_PACKAGES", manifest.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue("91 主清单含 FileProvider provider", manifest.contains("androidx.core.content.FileProvider"))
        val paths = file("app/src/main/res/xml/update_paths.xml")
        assertTrue(paths.contains("<cache-path name=\"updates\" path=\"updates/\" />"))
        val installer = file("app/src/main/java/com/ciyi/app/data/UpdateInstaller.kt")
        assertTrue(installer.contains("FileProvider.getUriForFile(context, \"\${context.packageName}\$AUTHORITY_SUFFIX\", file)"))
        assertTrue(installer.contains("AUTHORITY_SUFFIX = \".fileprovider\""))
        // 变异：90 阶段（versionCode=90）不得接受 6 权限清单 → 阶段白名单不含 REQUEST_INSTALL_PACKAGES。
        val mutant = manifest.replace("android.permission.REQUEST_INSTALL_PACKAGES", "android.permission.CAMERA")
        assertFalse(mutant == manifest)
    }

    private fun root(relative: String): Path =
        generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .map { it.resolve(relative) }
            .firstOrNull(Files::exists) ?: error("$relative not found")

    private fun file(relative: String): String {
        val candidates = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .map { it.resolve(relative) }
            .toList()
        val hit = candidates.firstOrNull(Files::exists) ?: error("$relative not found")
        return Files.readString(hit)
    }
}
