package com.ciyi.app.data

import java.io.File

/** 词库包列表行：清单项（或本地独有）+ 本地已装状态 + 五态分类。 */
data class PackListRow(
    val entry: PackIndexEntry?,
    val local: LocalPackState?,
    val state: PackUiState,
)

/**
 * WS5/B 仓储门面骨架：packs.json 拉取→PackIndexCodec 校验→PackUiState 映射；下载委托 DownloadClient。
 * UI/VM 接入与 DB 安装（PackInstallStore/installPack）在 B 后续 commit 落地；这里保持无 Android 依赖，JVM 可测。
 */
class PackRepository(
    private val cacheDir: File,
    private val appVersionCode: Int,
    private val client: DownloadClient = DownloadClient(HttpUrlConnectionTransport()),
) {
    private val packsDir: File get() = File(cacheDir, "packs")

    /** 进入包管理页/启动兜底：清理 cacheDir/packs 孤儿临时包。 */
    fun cleanupCache(activeFiles: Set<String> = emptySet()): Int =
        PackCacheCleanup.cleanup(packsDir, activeFiles)

    suspend fun loadIndex(
        endpoints: List<String> = UpdateEndpoints.PACK_INDEX_ENDPOINTS,
        nowMs: Long = System.currentTimeMillis(),
    ): DownloadResult<PackIndex> {
        cleanupCache()
        return client.fetchManifest(endpoints, nowMs)
    }

    /** WS5/B3：安装调用点强制包裹事务+失败回滚（PackInstallStore.install 会 check inTransaction）。 */
    internal fun installPack(pack: PackExchange.Pack, db: JournalDatabase, now: () -> Long = { System.currentTimeMillis() }): PackInstallResult =
        db.runInTransaction { PackInstallStore(db, now).install(pack) }

    suspend fun download(pack: PackIndexEntry, onProgress: (Long) -> Unit = {}): DownloadResult<File> =
        client.downloadPackage(pack, cacheDir, onProgress)

    /** 清单包优先按清单顺序，本地独有库追加为 LOCAL_ONLY；同 id 本地库按状态机归入 INSTALLED/UPDATE_AVAILABLE/NEED_APP_UPGRADE。 */
    fun rows(index: PackIndex?, local: List<LocalPackState>): List<PackListRow> {
        val byCode = local.associateBy { it.code }
        val indexed = index?.packs?.map { it.id }?.toSet() ?: emptySet()
        val fromIndex = index?.packs?.map { entry ->
            val l = byCode[entry.id]
            PackListRow(entry, l, PackIndexCodec.stateFor(entry, l, appVersionCode))
        } ?: emptyList()
        val localOnly = local.filter { it.code !in indexed }.map { l ->
            PackListRow(null, l, PackIndexCodec.stateFor(null, l, appVersionCode))
        }
        return fromIndex + localOnly
    }
}
