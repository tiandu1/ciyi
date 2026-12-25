package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** WS5/B4：包下载校验（code/version/词数）、展示文案/size 格式、packs 索引 debug 端点 seam。 */
class PackManagerPolicyTest {

    private fun row(word: String, tier: Int = 1) =
        PackRow(word, "/$word/", "n.", "释义", "Ex.", "例", "", tier, "src")

    private fun pack(code: String, version: Int, rows: List<PackRow>) =
        PackExchange.Pack(PackInfo(code, "名", version, "$code.tsv", rows.size, rows.count { it.tier == 1 }), rows)

    private fun entry(id: String = "cet6", version: Int = 3, wordCount: Int = 2) = PackIndexEntry(
        id = id, name = "六级", description = "", version = version, wordCount = wordCount, tier1 = 1,
        sizeBytes = 2048, sha256 = "a".repeat(64),
        url = "https://github.com/tiandu1/ciyi/releases/download/pack-cet6-v3/pack-cet6-v3.zip",
        mirrors = emptyList(), minAppVersion = 90, license = "",
    )

    @Test fun verifyAcceptsMatchingPack() {
        val verified = PackDownloadVerifier.verify(entry(), listOf(pack("cet6", 3, listOf(row("alpha"), row("beta")))))
        assertEquals("cet6", verified.info.code)
        assertEquals(2, verified.rows.size)
    }

    @Test fun verifyRejectsWrongCodeVersionRowCountOrMultiplePacks() {
        val rows = listOf(row("alpha"), row("beta"))
        assertThrows(IllegalArgumentException::class.java) {
            PackDownloadVerifier.verify(entry(), listOf(pack("cet4", 3, rows)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PackDownloadVerifier.verify(entry(), listOf(pack("cet6", 2, rows)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PackDownloadVerifier.verify(entry(wordCount = 3), listOf(pack("cet6", 3, rows)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PackDownloadVerifier.verify(entry(), listOf(pack("cet6", 3, rows), pack("cet6", 3, rows)))
        }
        // 变异：丢掉行数校验则 wordCount=99 的错包会被接受 → 上行断言转红。
        assertEquals(PackDownloadVerifier.INVALID_MESSAGE, "词库包内容校验失败，未安装，请重试")
    }

    @Test fun displayLabelsAndSizeFormatting() {
        assertEquals("可下载", PackDisplay.stateLabel(PackUiState.DOWNLOADABLE))
        assertEquals("已下载", PackDisplay.stateLabel(PackUiState.INSTALLED))
        assertEquals("可更新", PackDisplay.stateLabel(PackUiState.UPDATE_AVAILABLE))
        assertEquals("本地", PackDisplay.stateLabel(PackUiState.LOCAL_ONLY))
        assertEquals("需升级 App", PackDisplay.stateLabel(PackUiState.NEED_APP_UPGRADE))
        assertEquals("—", PackDisplay.formatSize(0))
        assertEquals("1 KB", PackDisplay.formatSize(512))
        assertEquals("2 KB", PackDisplay.formatSize(2048))
        assertEquals("301 KB", PackDisplay.formatSize(308212))
        assertEquals("1.5 MB", PackDisplay.formatSize(1572864))
        assertEquals("3846 词 · 301 KB (可下载)", PackDisplay.metaLine(PackUiState.DOWNLOADABLE, 3846, 308212))
        assertEquals("— · — (本地)", PackDisplay.metaLine(PackUiState.LOCAL_ONLY, 0, null))
    }

    @Test fun packIndexEndpointsAllowOnlyWhitelistedDebugOverride() {
        assertEquals(UpdateEndpoints.PACK_INDEX_ENDPOINTS, UpdateEndpoints.packIndexEndpoints(null))
        val testUrl = "https://github.com/tiandu1/ciyi/releases/download/test/packs.json"
        assertEquals(listOf(testUrl), UpdateEndpoints.packIndexEndpoints(listOf(" $testUrl ")))
        val evil = listOf("http://example.com/packs.json")
        assertEquals(UpdateEndpoints.PACK_INDEX_ENDPOINTS, UpdateEndpoints.packIndexEndpoints(evil))
        assertEquals(UpdateEndpoints.PACK_INDEX_ENDPOINTS, UpdateEndpoints.packIndexEndpoints(emptyList()))
    }
}
