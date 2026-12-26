package com.ciyi.app.sync

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 云同步骨架：SyncProvider 契约与「latest.bin + 保留 3 份归档」流程（内存假 Provider，无网络）。 */
class SyncProviderContractTest {

    private class InMemoryProvider(private val providerInfo: SyncProviderInfo) : SyncProvider {
        val files = linkedMapOf<String, ByteArray>()
        var bound = true
        var quotaBytes = 5_000_000L
        var clock = 1_000L
        var calls = 0

        override val info: SyncProviderInfo get() = providerInfo
        private fun check(): SyncProviderError? = if (bound) null else SyncProviderError.NotBound

        override suspend fun checkConnection(): SyncResult<Unit> {
            calls++
            check()?.let { return SyncResult.Failure(it) }
            return SyncResult.Success(Unit)
        }

        override suspend fun ensureDirectory(remotePath: String): SyncResult<Unit> {
            calls++
            check()?.let { return SyncResult.Failure(it) }
            return SyncResult.Success(Unit)
        }

        override suspend fun list(remotePath: String): SyncResult<List<SyncRemoteFile>> {
            calls++
            check()?.let { return SyncResult.Failure(it) }
            val prefix = SyncLayout.normalizeRoot(remotePath) + "/"
            return SyncResult.Success(files.filterKeys { it.startsWith(prefix) }.map { (path, bytes) ->
                SyncRemoteFile(path, bytes.size.toLong(), clock, etag = SyncCrypto.sha256Hex(bytes).take(12))
            })
        }

        override suspend fun upload(remotePath: String, bytes: ByteArray, overwrite: Boolean): SyncResult<SyncRemoteFile> {
            calls++
            check()?.let { return SyncResult.Failure(it) }
            if (!overwrite && files.containsKey(remotePath)) return SyncResult.Failure(SyncProviderError.Conflict)
            files[remotePath] = bytes.copyOf()
            clock += 1000L
            return SyncResult.Success(SyncRemoteFile(remotePath, bytes.size.toLong(), clock))
        }

        override suspend fun download(remotePath: String): SyncResult<ByteArray> {
            calls++
            check()?.let { return SyncResult.Failure(it) }
            val bytes = files[remotePath] ?: return SyncResult.Failure(SyncProviderError.NotFound)
            return SyncResult.Success(bytes.copyOf())
        }

        override suspend fun delete(remotePath: String): SyncResult<Unit> {
            calls++
            check()?.let { return SyncResult.Failure(it) }
            if (files.remove(remotePath) == null) return SyncResult.Failure(SyncProviderError.NotFound)
            return SyncResult.Success(Unit)
        }

        override suspend fun quota(): SyncResult<SyncQuota> {
            calls++
            check()?.let { return SyncResult.Failure(it) }
            return SyncResult.Success(SyncQuota(files.values.sumOf { it.size.toLong() }, quotaBytes))
        }
    }

    @Test fun providerContractUploadListDownloadDeleteQuotaAndConflict() = runBlocking {
        val provider = InMemoryProvider(SyncProviderCatalog.alipan)
        assertEquals(SyncProviderId.ALIPAN, provider.info.id)
        assertTrue(provider.checkConnection() is SyncResult.Success)
        assertTrue(provider.ensureDirectory("ciyi/sync") is SyncResult.Success)
        val latest = SyncLayout.latestPath("ciyi/sync")
        val first = provider.upload(latest, byteArrayOf(1, 2, 3), overwrite = false)
        assertTrue(first is SyncResult.Success)
        assertEquals(3L, (first as SyncResult.Success).value.sizeBytes)
        val conflict = provider.upload(latest, byteArrayOf(9), overwrite = false)
        assertEquals(SyncProviderError.Conflict, (conflict as SyncResult.Failure).error)
        val overwritten = provider.upload(latest, byteArrayOf(4, 5, 6, 7))
        assertTrue(overwritten is SyncResult.Success)
        val loaded = provider.download(latest)
        assertTrue(loaded is SyncResult.Success)
        assertEquals(listOf<Byte>(4, 5, 6, 7), (loaded as SyncResult.Success).value.toList())
        val listed = provider.list("ciyi/sync")
        assertEquals(listOf(latest), (listed as SyncResult.Success).value.map { it.path })
        val quota = provider.quota() as SyncResult.Success
        assertEquals(4L, quota.value.usedBytes)
        assertEquals(5_000_000L, quota.value.totalBytes)
        assertEquals(4_999_996L, quota.value.freeBytes)
        assertTrue(provider.download(SyncLayout.archivePath("ciyi/sync", 1L)) is SyncResult.Failure)
        assertTrue(provider.delete(latest) is SyncResult.Success)
        assertTrue(provider.delete(latest) is SyncResult.Failure)
    }

    @Test fun unboundProviderRefusesAllOperationsWithoutNetwork() = runBlocking {
        val provider = InMemoryProvider(SyncProviderCatalog.alipan).apply { bound = false }
        val errors = listOf(
            provider.checkConnection(),
            provider.ensureDirectory("ciyi/sync"),
            provider.list("ciyi/sync"),
            provider.upload("ciyi/sync/latest.bin", byteArrayOf(1)),
            provider.download("ciyi/sync/latest.bin"),
            provider.delete("ciyi/sync/latest.bin"),
            provider.quota(),
        ).map { (it as SyncResult.Failure).error }
        assertTrue(errors.all { it == SyncProviderError.NotBound })
        assertTrue(provider.files.isEmpty())
    }

    @Test fun latestPlusThreeArchiveRetentionOnFakeProvider() = runBlocking {
        val provider = InMemoryProvider(SyncProviderCatalog.alipan)
        val root = "ciyi/sync"
        val latestPath = SyncLayout.latestPath(root)
        val archiveDir = SyncLayout.archiveDir(root)
        var now = 1_700_000_000_000L
        // 5 轮同步：每轮把旧 latest 归档，再上传新 latest，再清理旧归档保留 3 份。
        for (round in 1..5) {
            val old = provider.download(latestPath)
            if (old is SyncResult.Success) {
                provider.upload(SyncLayout.archivePath(root, now), (old as SyncResult.Success).value)
            }
            provider.upload(latestPath, ByteArray(10) { round.toByte() })
            val archives = provider.list(archiveDir)
            assertTrue(archives is SyncResult.Success)
            val names = (archives as SyncResult.Success).value.map { it.path.substringAfterLast('/') }
            for (name in SyncLayout.archivesToDelete(names)) {
                provider.delete("$archiveDir/$name")
            }
            now += 60_000L
        }
        val latest = provider.download(latestPath) as SyncResult.Success
        assertEquals(5.toByte(), latest.value.first())
        val archives = provider.list(archiveDir) as SyncResult.Success
        val names = archives.value.map { it.path.substringAfterLast('/') }.sorted()
        assertEquals(3, names.size)
        assertEquals(listOf("backup-1700000120000.bin", "backup-1700000180000.bin", "backup-1700000240000.bin"), names)
        assertTrue(provider.files.keys.all { it == latestPath || it.startsWith("$archiveDir/") })
        assertFalse(provider.files.keys.any { it.contains("ciyi/other") })
    }
}
