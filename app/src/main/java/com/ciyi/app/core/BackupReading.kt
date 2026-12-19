package com.ciyi.app.core

import java.io.BufferedInputStream
import java.io.EOFException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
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
        maxSource: Long = MAX_SOURCE_BYTES,
        declaredSize: Long? = null
    ): Content {
        val buffered = BufferedInputStream(input)
        buffered.mark(2)
        val first = buffered.read()
        val second = buffered.read()
        buffered.reset()
        val gzipped = first == 0x1F && second == 0x8B
        val fileLimitMessage = { "备份文件超过 ${maxSource / 1024 / 1024} MB，已拒绝读取" }
        val contentLimitMessage = { "备份内容超过 ${maxExpanded / 1024 / 1024} MB，已拒绝读取" }
        if (declaredSize != null && declaredSize > (if (gzipped) maxSource else maxExpanded)) {
            throw TooLarge(if (gzipped) fileLimitMessage() else contentLimitMessage())
        }
        val counted = LimitedStream(
            buffered,
            if (gzipped) maxSource else maxExpanded,
            if (gzipped) fileLimitMessage else contentLimitMessage
        )
        try {
            val source = if (gzipped) GZIPInputStream(counted) else counted
            val out = BoundedOutput(maxExpanded, contentLimitMessage)
            val chunk = ByteArray(16 * 1024)
            while (true) {
                val read = source.read(chunk)
                if (read < 0) break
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

    /** 分块累加器：写入前判限，按需增长为固定 1 MiB 块，避免 ByteArrayOutputStream 容量翻倍造成的瞬时双倍占用。 */
    private class BoundedOutput(
        private val limit: Long,
        private val failure: () -> String
    ) {
        private val chunks = ArrayList<ByteArray>()
        private var filled = 0
        private var size = 0L

        fun write(b: ByteArray, off: Int, len: Int) {
            if (size + len > limit) throw TooLarge(failure())
            var offset = off
            var remaining = len
            while (remaining > 0) {
                var last = chunks.lastOrNull()
                if (last == null || filled == last.size) {
                    last = ByteArray(minOf(CHUNK_SIZE.toLong(), limit - size).toInt())
                    chunks.add(last)
                    filled = 0
                }
                val take = minOf(last.size - filled, remaining)
                System.arraycopy(b, offset, last, filled, take)
                filled += take
                size += take
                offset += take
                remaining -= take
            }
        }

        fun toByteArray(): ByteArray {
            val out = ByteArray(size.toInt())
            var pos = 0
            for (chunk in chunks) {
                val len = minOf(chunk.size, out.size - pos)
                if (len <= 0) break
                System.arraycopy(chunk, 0, out, pos, len)
                pos += len
            }
            return out
        }

        private companion object {
            const val CHUNK_SIZE = 1024 * 1024
        }
    }
}
