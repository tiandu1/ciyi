package com.ciyi.app.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BoundedZipTest {
    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun rejects(part: String, block: () -> Unit) {
        try {
            block()
            fail("expected IllegalArgumentException")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message!!, error.message!!.contains(part))
        }
    }

    @Test fun exactEntryLimitIncludesDirectories() {
        val bytes = zipOf("dir/" to byteArrayOf(), "x" to byteArrayOf(1))
        val names = mutableListOf<String>()
        BoundedZip.forEach(bytes, ZipLimits(maxEntries = 2), { true }) { name, _ -> names += name }
        assertEquals(listOf("dir/", "x"), names)
        rejects("项目") {
            BoundedZip.forEach(bytes, ZipLimits(maxEntries = 1), { true }) { _, _ -> }
        }
    }

    @Test fun exactSingleEntryLimitUsesActualBytes() {
        val bytes = zipOf("x" to byteArrayOf(1, 2, 3))
        BoundedZip.forEach(bytes, ZipLimits(maxEntryBytes = 3), { true }) { _, data ->
            assertArrayEquals(byteArrayOf(1, 2, 3), data)
        }
        rejects("单个项目") {
            BoundedZip.forEach(bytes, ZipLimits(maxEntryBytes = 2), { true }) { _, _ -> }
        }
    }

    @Test fun exactTotalLimitAcrossEntries() {
        val bytes = zipOf("a" to byteArrayOf(1, 2), "b" to byteArrayOf(3, 4))
        var count = 0
        BoundedZip.forEach(bytes, ZipLimits(maxTotalBytes = 4), { true }) { _, data -> count += data.size }
        assertEquals(4, count)
        rejects("总大小") {
            BoundedZip.forEach(bytes, ZipLimits(maxTotalBytes = 3), { true }) { _, _ -> }
        }
    }

    @Test fun skippedEntriesStillCountTowardTotal() {
        val bytes = zipOf("media" to byteArrayOf(1, 2, 3), "collection" to byteArrayOf(4, 5))
        rejects("总大小") {
            BoundedZip.forEach(bytes, ZipLimits(maxTotalBytes = 4), { it == "collection" }) { _, _ -> }
        }
    }

    @Test fun skippedEntriesStillRespectSingleEntryLimit() {
        val bytes = zipOf("media" to byteArrayOf(1, 2, 3), "collection" to byteArrayOf(4))
        rejects("单个项目") {
            BoundedZip.forEach(bytes, ZipLimits(maxEntryBytes = 2), { it == "collection" }) { _, _ -> }
        }
    }

    @Test fun manifestUsesItsOwnLimit() {
        val bytes = zipOf("manifest.json" to byteArrayOf(1, 2, 3, 4))
        BoundedZip.forEach(bytes, ZipLimits(maxManifestBytes = 4), { true }) { _, data ->
            assertEquals(4, data.size)
        }
        rejects("manifest.json") {
            BoundedZip.forEach(bytes, ZipLimits(maxManifestBytes = 3), { true }) { _, _ -> }
        }
    }

    @Test fun firstStopsBeforeTailEntries() {
        val bytes = zipOf("collection" to byteArrayOf(1), "tail" to byteArrayOf(2))
        assertArrayEquals(
            byteArrayOf(1),
            BoundedZip.first(bytes, ZipLimits(maxEntries = 1)) { it == "collection" }
        )
    }
}
