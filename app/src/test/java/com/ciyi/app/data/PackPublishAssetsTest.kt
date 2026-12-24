package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/** WS5/B3：资产裁剪（仅内置 CET4）、packs-src 源与 release/packs.json 清单合法；已打包 zip 可被 PackExchange 读取且一致。 */
class PackPublishAssetsTest {

    private val expectedIds = setOf("cet4", "cet6", "kaoyan", "ielts")

    @Test fun assetsKeepOnlyCet4AndRemovedSourcesStayInPacksSrc() {
        val manifestText = file("app/src/main/assets/packs/manifest.json")
        val packs = PackCatalog.parseManifest(manifestText)
        assertTrue("manifest 应可解析", packs != null)
        assertEquals(listOf("cet4"), packs!!.map { it.code })
        assertEquals(3, packs.single().version)
        val assetDir = root().resolve("app/src/main/assets/packs").let { if (Files.exists(it)) it else root().resolve("src/main/assets/packs") }
        assertTrue(Files.exists(assetDir.resolve("cet4.tsv")))
        for (code in listOf("cet6", "ielts", "kaoyan")) {
            assertFalse("资产已裁剪：$code.tsv 不得再进 APK", Files.exists(assetDir.resolve("$code.tsv")))
            val src = root().resolve("packs-src/$code.tsv")
            assertTrue("发布源应保留 packs-src/$code.tsv", Files.exists(src))
            assertTrue(Files.size(src) > 100_000)
        }
        assertTrue(Files.exists(root().resolve("tools/build-pack.cjs")))
    }

    @Test fun releasePacksJsonIsValidAndMatchesBuiltZipsWhenPresent() {
        val parsed = PackIndexCodec.parse(file("release/packs.json"))
        assertTrue(parsed.error ?: "", parsed.ok)
        val index = parsed.index!!
        assertEquals(expectedIds, index.packs.map { it.id }.toSet())
        assertEquals(4, index.packs.size)
        for (p in index.packs) {
            assertEquals(3, p.version)
            assertEquals(90, p.minAppVersion)
            assertTrue(UpdateEndpoints.isAllowedUrl(p.url))
            assertTrue(p.url.contains("pack-${p.id}-v${p.version}/pack-${p.id}-v${p.version}.zip"))
            assertTrue(p.wordCount > 1000)
            assertTrue(p.sizeBytes in 1..PackIndexCodec.MAX_SIZE_BYTES)
            val zip = root().resolve("dist/packs/pack-${p.id}-v${p.version}.zip").toFile()
            if (zip.isFile) {
                val bytes = zip.readBytes()
                assertEquals("sizeBytes", p.sizeBytes, bytes.size.toLong())
                assertEquals("sha256", p.sha256, PackDigest.toHex(MessageDigest.getInstance("SHA-256").digest(bytes)))
                val packs = PackExchange.read(bytes)
                assertEquals("单库包", 1, packs.size)
                assertEquals(p.id, packs[0].info.code)
                assertEquals(p.version, packs[0].info.version)
                assertEquals(p.wordCount, packs[0].rows.size)
                assertEquals(p.tier1, packs[0].rows.count { it.tier == 1 })
            }
        }
    }

    private fun root(): Path =
        generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve("release/packs.json")) || Files.exists(it.resolve("app/release/packs.json")) }
            ?.let { if (Files.exists(it.resolve("release/packs.json"))) it else it.resolve("..").normalize() }
            ?: error("project root not found")

    private fun file(relative: String): String {
        val candidates = listOf(root().resolve(relative), root().resolve("app/$relative"))
        val hit = candidates.firstOrNull(Files::exists) ?: error("$relative not found")
        return Files.readString(hit)
    }
}
