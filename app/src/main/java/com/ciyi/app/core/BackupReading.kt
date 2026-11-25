package com.ciyi.app.core

import java.io.ByteArrayOutputStream
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.EOFException
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.ZipException

/** 备份与自动快照文件的读取：自动识别 gzip，并在超限处中止而不是无限装进内存。 */
object BackupReading {

    const val MAX_EXPANDED_BYTES = 128L * 1024 * 1024
    const val MAX_SOURCE_BYTES = 64L * 1024 * 1024

    class TooLarge(message: String) : Exception(message)

    data class Content(val bytes: ByteArray, val sourceBytes: Long, val gzipped: Boolean)

    fun read(
        input: InputStream,
        maxExpanded: Long = MAX_EXPANDED_BYTES,
        maxSource: Long = MAX_SOURCE_BYTES
    ): Content {
        val buffered = BufferedInputStream(input)
        buffered.mark(2)
        val first = buffered.read()
        val second = buffered.read()
        buffered.reset()
        val gzipped = first == 0x1F && second == 0x8B
        val counted = LimitedStream(buffered, if (gzipped) maxSource else Long.MAX_VALUE,
            { "备份文件超过 ${maxSource / 1024 / 1024} MB，已拒绝读取" })
        try {
            val source = if (gzipped) GZIPInputStream(counted) else counted
            val out = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var expanded = 0L
            while (true) {
                val read = source.read(chunk)
                if (read < 0) break
                expanded += read
                if (expanded > maxExpanded) {
                    throw TooLarge("备份内容超过 ${maxExpanded / 1024 / 1024} MB，已拒绝读取")
                }
                out.write(chunk, 0, read)
            }
            return Content(out.toByteArray(), counted.bytesRead, gzipped)
        } catch (e: IOException) {
            if (gzipped && (e is ZipException || e is EOFException)) {
                throw IOException("压缩备份已损坏或不完整，请重新选择或导出备份", e)
            }
            throw e
        }
    }

    private class LimitedStream(
        source: InputStream,
        private val max: Long,
        private val failure: () -> String
    ) : FilterInputStream(source) {
        var bytesRead: Long = 0L
            private set

        private fun account(count: Int) {
            bytesRead += count
            if (bytesRead > max) throw TooLarge(failure())
        }

        override fun read(): Int = super.read().also { if (it >= 0) account(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) account(it) }
    }
}
