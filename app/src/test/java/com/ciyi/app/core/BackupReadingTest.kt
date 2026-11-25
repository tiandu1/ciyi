package com.ciyi.app.core

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class BackupReadingTest {
    private fun gzip(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(bytes) }
        return out.toByteArray()
    }

    @Test fun plainTextKeepsBytesAndReportsSourceSize() {
        val payload = "{\"schemaVersion\":6}".toByteArray(Charsets.UTF_8)
        val read = BackupReading.read(ByteArrayInputStream(payload))
        assertFalse(read.gzipped)
        assertArrayEquals(payload, read.bytes)
        assertEquals(payload.size.toLong(), read.sourceBytes)
    }

    @Test fun gzipPayloadIsExpandedAndSourceSizeIsCompressed() {
        val text = """{"app":"ciyi","lexicon":[${(1..400).joinToString(",")}]}""".toByteArray(Charsets.UTF_8)
        val packed = gzip(text)
        val read = BackupReading.read(ByteArrayInputStream(packed))
        assertTrue(read.gzipped)
        assertArrayEquals(text, read.bytes)
        assertEquals(packed.size.toLong(), read.sourceBytes)
        assertTrue(read.sourceBytes < read.bytes.size)
    }

    @Test fun gzipBombStopsAtExpandedLimit() {
        val packed = gzip(ByteArray(400_000))
        val error = assertThrows(BackupReading.TooLarge::class.java) {
            BackupReading.read(ByteArrayInputStream(packed), maxExpanded = 40_000)
        }
        assertTrue(error.message!!.contains("内容超过"))
    }

    @Test fun oversizedCompressedSourceStopsBeforeExpanding() {
        val packed = gzip(ByteArray(200_000))
        val error = assertThrows(BackupReading.TooLarge::class.java) {
            BackupReading.read(ByteArrayInputStream(packed), maxSource = 50)
        }
        assertTrue(error.message!!.contains("文件超过"))
    }

    @Test fun truncatedGzipNeverReturnsPartialContent() {
        val packed = gzip(ByteArray(50_000))
        val error = assertThrows(java.io.IOException::class.java) {
            BackupReading.read(ByteArrayInputStream(packed.copyOf(packed.size / 2)))
        }
        assertEquals("压缩备份已损坏或不完整，请重新选择或导出备份", error.message)
        assertTrue(error.cause is java.io.EOFException)
    }

    @Test fun corruptGzipChecksumExplainsHowToRecover() {
        val packed = gzip("backup".toByteArray())
        packed[packed.size - 8] = (packed[packed.size - 8].toInt() xor 1).toByte()
        val error = assertThrows(java.io.IOException::class.java) {
            BackupReading.read(ByteArrayInputStream(packed))
        }
        assertEquals("压缩备份已损坏或不完整，请重新选择或导出备份", error.message)
        assertTrue(error.cause is java.util.zip.ZipException)
    }

    @Test fun corruptGzipLengthIsNotReturnedAsValidContent() {
        val packed = gzip("backup".toByteArray())
        packed[packed.size - 4] = (packed[packed.size - 4].toInt() xor 1).toByte()
        val error = assertThrows(java.io.IOException::class.java) {
            BackupReading.read(ByteArrayInputStream(packed))
        }
        assertEquals("压缩备份已损坏或不完整，请重新选择或导出备份", error.message)
        assertTrue(error.cause is java.util.zip.ZipException)
    }

    @Test fun truncatedGzipHeaderExplainsHowToRecover() {
        val error = assertThrows(java.io.IOException::class.java) {
            BackupReading.read(ByteArrayInputStream(byteArrayOf(0x1f, 0x8b.toByte())))
        }
        assertEquals("压缩备份已损坏或不完整，请重新选择或导出备份", error.message)
        assertTrue(error.cause is java.io.EOFException)
    }

    @Test fun invalidGzipMethodExplainsHowToRecover() {
        val packed = gzip("backup".toByteArray())
        packed[2] = 9
        val error = assertThrows(java.io.IOException::class.java) {
            BackupReading.read(ByteArrayInputStream(packed))
        }
        assertEquals("压缩备份已损坏或不完整，请重新选择或导出备份", error.message)
        assertTrue(error.cause is java.util.zip.ZipException)
    }

    @Test fun compressedInputReadFailureKeepsOriginalException() {
        val failure = java.io.IOException("provider read failed")
        val input = object : ByteArrayInputStream(gzip("backup".toByteArray())) {
            override fun read(): Int {
                if (pos >= 10) throw failure
                return super.read()
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= 10) throw failure
                return super.read(b, off, minOf(len, 10 - pos))
            }
        }
        assertSame(failure, assertThrows(java.io.IOException::class.java) { BackupReading.read(input) })
    }

    @Test fun plainInputReadFailureIsNotMislabelledAsGzip() {
        val failure = java.io.EOFException("provider read failed")
        val input = object : ByteArrayInputStream("{}".toByteArray()) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= 2) throw failure
                return super.read(b, off, len)
            }
        }
        assertSame(failure, assertThrows(java.io.EOFException::class.java) { BackupReading.read(input) })
    }

    @Test fun exactGzipLimitsRemainAccepted() {
        val payload = "backup".toByteArray()
        val packed = gzip(payload)
        val content = BackupReading.read(ByteArrayInputStream(packed), payload.size.toLong(), packed.size.toLong())
        assertArrayEquals(payload, content.bytes)
        assertEquals(packed.size.toLong(), content.sourceBytes)
        assertTrue(content.gzipped)
    }

    @Test fun emptyStreamIsNotTreatedAsGzip() {
        val read = BackupReading.read(ByteArrayInputStream(ByteArray(0)))
        assertFalse(read.gzipped)
        assertEquals(0, read.bytes.size)
        assertEquals(0L, read.sourceBytes)
    }
}
