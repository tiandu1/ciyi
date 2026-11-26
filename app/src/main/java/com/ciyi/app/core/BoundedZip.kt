package com.ciyi.app.core

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

internal data class ZipLimits(
    val maxEntries: Int = 1024,
    val maxEntryBytes: Long = 16L * 1024 * 1024,
    val maxTotalBytes: Long = 64L * 1024 * 1024,
    val maxManifestBytes: Long = 1024L * 1024
) {
    init {
        require(maxEntries > 0)
        require(maxEntryBytes > 0)
        require(maxTotalBytes > 0)
        require(maxManifestBytes > 0)
    }
}

internal object BoundedZip {
    fun first(bytes: ByteArray, limits: ZipLimits, matches: (String) -> Boolean): ByteArray? {
        var found: ByteArray? = null
        Reader(bytes, limits).use { reader ->
            while (true) {
                val entry = reader.next() ?: break
                if (matches(entry.name)) {
                    found = reader.read(entry)
                    break
                }
                reader.drain(entry)
            }
        }
        return found
    }

    fun forEach(
        bytes: ByteArray,
        limits: ZipLimits,
        keep: (String) -> Boolean,
        consume: (String, ByteArray) -> Unit
    ) {
        Reader(bytes, limits).use { reader ->
            while (true) {
                val entry = reader.next() ?: return
                if (keep(entry.name)) consume(entry.name, reader.read(entry))
                else reader.drain(entry)
            }
        }
    }

    private class Reader(bytes: ByteArray, private val limits: ZipLimits) : Closeable {
        private val zip = ZipInputStream(bytes.inputStream())
        private var entries = 0
        private var total = 0L

        fun next(): ZipEntry? {
            val entry = zip.nextEntry ?: return null
            entries++
            if (entries > limits.maxEntries) {
                throw IllegalArgumentException("压缩包项目超过 ${limits.maxEntries} 个，已拒绝读取")
            }
            return entry
        }

        fun read(entry: ZipEntry): ByteArray {
            val out = ByteArrayOutputStream()
            copy(entry, out)
            return out.toByteArray()
        }

        fun drain(entry: ZipEntry) = copy(entry, null)

        private fun copy(entry: ZipEntry, out: ByteArrayOutputStream?) {
            val manifest = entry.name == "manifest.json"
            val entryLimit = if (manifest) {
                limits.maxEntryBytes.coerceAtMost(limits.maxManifestBytes)
            } else {
                limits.maxEntryBytes
            }
            var used = 0L
            val chunk = ByteArray(16 * 1024)
            while (true) {
                val count = zip.read(chunk)
                if (count < 0) return
                if (count == 0) continue
                // ZIP 头声明大小不可信，限额必须按实际解压字节计数。
                if (count > entryLimit - used) {
                    throw IllegalArgumentException(limitMessage(manifest, entryLimit))
                }
                if (count > limits.maxTotalBytes - total) {
                    throw IllegalArgumentException(
                        "压缩包展开总大小超过 ${label(limits.maxTotalBytes)}，已拒绝读取"
                    )
                }
                used += count
                total += count
                out?.write(chunk, 0, count)
            }
        }

        private fun limitMessage(manifest: Boolean, limit: Long): String =
            if (manifest) "manifest.json 超过 ${label(limit)}，已拒绝读取"
            else "压缩包单个项目超过 ${label(limit)}，已拒绝读取"

        override fun close() = zip.close()
    }

    private fun label(bytes: Long): String =
        if (bytes % (1024 * 1024) == 0L) "${bytes / 1024 / 1024} MB" else "$bytes 字节"
}
