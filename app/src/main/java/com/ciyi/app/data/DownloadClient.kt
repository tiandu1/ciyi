package com.ciyi.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL

/** WS5/B：网络结果与失败统一类型；失败文案见 DownloadFailure/DownloadPolicy。 */
sealed class DownloadResult<out T> {
    data class Success<T>(val value: T) : DownloadResult<T>()
    data class Failure(val failure: DownloadFailure, val httpStatus: Int? = null) : DownloadResult<Nothing>() {
        val userMessage: String get() = failure.userMessage(httpStatus)
    }
}

data class TransportResponse(
    val statusCode: Int,
    val contentLength: Long? = null,
    val location: String? = null,
    val body: InputStream? = null,
)

/** 可注入的网络层：测试用 FakeTransport，生产用 HttpURLConnectionTransport；仅 GET。 */
interface DownloadTransport {
    fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int, headers: Map<String, String>): TransportResponse
}

class HttpUrlConnectionTransport : DownloadTransport {
    override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int, headers: Map<String, String>): TransportResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            useCaches = false
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        val code = conn.responseCode
        val length = conn.contentLengthLong.takeIf { it >= 0L }
        val location = conn.getHeaderField("Location")
        val body = if (code == 200) conn.inputStream else null
        if (body == null) conn.disconnect()
        return TransportResponse(code, length, location, body)
    }
}

/**
 * WS5/B 下载客户端骨架：清单端点 fallback/重试/防缓存、词库包流式下载到 .part、
 * 流式 SHA-256/大小校验、失败/取消清理 .part/.zip；超时/重试常量见 DownloadPolicy。
 */
class DownloadClient(
    private val transport: DownloadTransport,
    private val backoffMs: List<Long> = DownloadPolicy.RETRY_BACKOFF_MS,
    private val userAgent: String = "ciyi",
) {
    suspend fun fetchManifest(
        endpoints: List<String> = UpdateEndpoints.PACK_INDEX_ENDPOINTS,
        nowMs: Long = System.currentTimeMillis(),
    ): DownloadResult<PackIndex> {
        var last: DownloadResult.Failure = DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        val deadline = System.currentTimeMillis() + DownloadPolicy.INDEX_TOTAL_BUDGET_MS
        val headers = mapOf(
            "Cache-Control" to "no-cache",
            "Pragma" to "no-cache",
            "Accept" to "application/json",
            "User-Agent" to userAgent,
        )
        for (base in endpoints) {
            val url = UpdateEndpoints.withCacheBuster(base, nowMs)
            if (!UpdateEndpoints.isAllowedUrl(url)) return DownloadResult.Failure(DownloadFailure.UNTRUSTED_URL)
            for (attempt in 0 until DownloadPolicy.INDEX_ATTEMPTS_PER_URL) {
                if (System.currentTimeMillis() > deadline) return last
                val result = fetchManifestOnce(url, headers)
                when (result) {
                    is DownloadResult.Success -> return result
                    is DownloadResult.Failure -> {
                        last = result
                        if (result.failure == DownloadFailure.UNTRUSTED_URL ||
                            result.failure == DownloadFailure.INVALID_MANIFEST
                        ) return result
                        if (attempt + 1 < DownloadPolicy.INDEX_ATTEMPTS_PER_URL) sleepBackoff(attempt)
                    }
                }
            }
        }
        return last
    }

    /** WS6/A：拉取 latest.json（端点 fallback/重试/防缓存/上限；校验失败 UPDATE_MANIFEST_INVALID「更新清单无效，请稍后重试」）。 */
    suspend fun fetchLatest(
        endpoints: List<String> = UpdateEndpoints.LATEST_ENDPOINTS,
        nowMs: Long = System.currentTimeMillis(),
    ): DownloadResult<UpdateManifest> {
        var last: DownloadResult.Failure = DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        val deadline = System.currentTimeMillis() + DownloadPolicy.INDEX_TOTAL_BUDGET_MS
        val headers = mapOf(
            "Cache-Control" to "no-cache",
            "Pragma" to "no-cache",
            "Accept" to "application/json",
            "User-Agent" to userAgent,
        )
        for (base in endpoints) {
            val url = UpdateEndpoints.withCacheBuster(base, nowMs)
            if (!UpdateEndpoints.isAllowedUrl(url)) return DownloadResult.Failure(DownloadFailure.UNTRUSTED_URL)
            for (attempt in 0 until DownloadPolicy.INDEX_ATTEMPTS_PER_URL) {
                if (System.currentTimeMillis() > deadline) return last
                val result = fetchLatestOnce(url, headers)
                when (result) {
                    is DownloadResult.Success -> return result
                    is DownloadResult.Failure -> {
                        last = result
                        if (result.failure == DownloadFailure.UNTRUSTED_URL) return result
                        // 更新清单端点无效：不重试同一端点，换下一候选端点（gh-pages 镜像异常时回退 github）。
                        if (result.failure == DownloadFailure.UPDATE_MANIFEST_INVALID) break
                        if (attempt + 1 < DownloadPolicy.INDEX_ATTEMPTS_PER_URL) sleepBackoff(attempt)
                    }
                }
            }
        }
        return last
    }

    private suspend fun fetchLatestOnce(url: String, headers: Map<String, String>): DownloadResult<UpdateManifest> {
        val opened = openChecked(
            url, DownloadPolicy.INDEX_CONNECT_TIMEOUT_MS, DownloadPolicy.INDEX_READ_TIMEOUT_MS, headers
        )
        val response = when (opened) {
            is DownloadResult.Failure -> return opened
            is DownloadResult.Success -> opened.value
        }
        try {
            val body = response.body ?: return DownloadResult.Failure(DownloadFailure.UPDATE_MANIFEST_INVALID)
            val bytes = readLimited(body, DownloadPolicy.MAX_INDEX_BYTES)
                ?: return DownloadResult.Failure(DownloadFailure.UPDATE_MANIFEST_INVALID)
            val parsed = UpdateManifestCodec.parse(bytes.toString(Charsets.UTF_8))
            return if (parsed.ok) DownloadResult.Success(parsed.manifest!!)
            else DownloadResult.Failure(DownloadFailure.UPDATE_MANIFEST_INVALID)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return DownloadResult.Failure(
                if (e is SocketTimeoutException || e is IOException) DownloadFailure.OFFLINE_OR_TIMEOUT
                else DownloadFailure.UPDATE_MANIFEST_INVALID
            )
        } finally {
            closeQuietly(response.body)
        }
    }

    private suspend fun fetchManifestOnce(url: String, headers: Map<String, String>): DownloadResult<PackIndex> {
        val opened = openChecked(
            url, DownloadPolicy.INDEX_CONNECT_TIMEOUT_MS, DownloadPolicy.INDEX_READ_TIMEOUT_MS, headers
        )
        val response = when (opened) {
            is DownloadResult.Failure -> return opened
            is DownloadResult.Success -> opened.value
        }
        try {
            val body = response.body ?: return DownloadResult.Failure(DownloadFailure.INVALID_MANIFEST)
            val bytes = readLimited(body, DownloadPolicy.MAX_INDEX_BYTES)
                ?: return DownloadResult.Failure(DownloadFailure.INVALID_MANIFEST)
            val parsed = PackIndexCodec.parse(bytes.toString(Charsets.UTF_8))
            return if (parsed.ok) DownloadResult.Success(parsed.index!!)
            else DownloadResult.Failure(DownloadFailure.INVALID_MANIFEST)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return DownloadResult.Failure(
                if (e is SocketTimeoutException || e is IOException) DownloadFailure.OFFLINE_OR_TIMEOUT
                else DownloadFailure.INVALID_MANIFEST
            )
        } finally {
            closeQuietly(response.body)
        }
    }

    /**
     * 下载词库包：先清孤儿缓存 → 主 URL 2 次、mirrors 各 1 次（总尝试 ≤4）；
     * 校验失败换下一候选；失败/取消 finally 删 .part 与 .zip；成功后保留 .zip 供导入，导入完由调用方删除。
     */
    suspend fun downloadPackage(
        pack: PackIndexEntry,
        cacheDir: File,
        onProgress: (Long) -> Unit = {},
    ): DownloadResult<File> {
        if (!UpdateEndpoints.isAllowedUrl(pack.url) || pack.mirrors.any { !UpdateEndpoints.isAllowedUrl(it) }) {
            return DownloadResult.Failure(DownloadFailure.UNTRUSTED_URL)
        }
        val dir = File(cacheDir, "packs")
        if (!dir.exists() && !dir.mkdirs()) return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        val part = File(dir, DownloadPolicy.partFileName(pack.id, pack.version))
        val zip = File(dir, DownloadPolicy.zipFileName(pack.id, pack.version))
        PackCacheCleanup.cleanup(dir, activeFiles = emptySet())
        if (!dir.exists() && !dir.mkdirs()) return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        val candidates = listOf(pack.url) + pack.mirrors
        val plan = buildList {
            add(pack.url)
            add(pack.url)
            pack.mirrors.forEach { add(it) }
        }.take(DownloadPolicy.BINARY_MAX_TOTAL_ATTEMPTS)
        var last: DownloadResult.Failure = DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        val attemptsByUrl = HashMap<String, Int>()
        var index = 0
        while (index < plan.size) {
            val url = plan[index]
            val attemptNo = attemptsByUrl.getOrDefault(url, 0)
            attemptsByUrl[url] = attemptNo + 1
            val result = downloadOnce(pack.sizeBytes, pack.sha256, url, part, zip, onProgress)
            if (result is DownloadResult.Success) return result
            val failure = result as DownloadResult.Failure
            last = failure
            if (failure.failure == DownloadFailure.UNTRUSTED_URL) return failure
            if (failure.failure == DownloadFailure.SIZE_MISMATCH ||
                failure.failure == DownloadFailure.HASH_MISMATCH ||
                failure.failure == DownloadFailure.PACK_INVALID
            ) {
                if (candidates.size > 1) {
                    while (index + 1 < plan.size && plan[index + 1] == url) index++
                }
            }
            index++
            if (index < plan.size && plan[index] == url) sleepBackoff(attemptNo)
        }
        return last
    }

    private suspend fun downloadOnce(
        sizeBytes: Long,
        sha256: String,
        url: String,
        part: File,
        zip: File,
        onProgress: (Long) -> Unit,
    ): DownloadResult<File> {
        var success = false
        try {
            part.delete()
            zip.delete()
            val opened = openChecked(
                url, DownloadPolicy.BINARY_CONNECT_TIMEOUT_MS, DownloadPolicy.BINARY_READ_TIMEOUT_MS, emptyMap()
            )
            val response = when (opened) {
                is DownloadResult.Failure -> return opened
                is DownloadResult.Success -> opened.value
            }
            try {
                if (response.contentLength != null && response.contentLength != sizeBytes) {
                    return DownloadResult.Failure(DownloadFailure.SIZE_MISMATCH)
                }
                val body = response.body ?: return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
                val job = currentCoroutineContext()[Job]
                val digest = FileOutputStream(part).use { out ->
                    val result = PackDigest.copyAndHash(body, out, sizeBytes) { bytes ->
                        job?.ensureActive()
                        onProgress(bytes)
                    }
                    out.flush()
                    result
                }
                if (digest.bytes != sizeBytes) return DownloadResult.Failure(DownloadFailure.SIZE_MISMATCH)
                if (!PackDigest.matches(digest, sizeBytes, sha256)) {
                    return DownloadResult.Failure(DownloadFailure.HASH_MISMATCH)
                }
                if (!part.renameTo(zip)) return DownloadResult.Failure(DownloadFailure.PACK_INVALID)
                success = true
                return DownloadResult.Success(zip)
            } finally {
                closeQuietly(response.body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PackSizeLimitException) {
            return DownloadResult.Failure(DownloadFailure.SIZE_MISMATCH)
        } catch (e: SocketTimeoutException) {
            return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        } catch (e: IOException) {
            return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        } catch (e: Exception) {
            return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        } finally {
            if (!success) {
                part.delete()
                zip.delete()
            }
        }
    }

    /** WS6/A：下载 APK 到 cacheDir/updates/update-<version>.apk.part→.apk；与词库包同规则（主2+mirrors1≤4、校验/取消清理）。 */
    suspend fun downloadApk(
        manifest: UpdateManifest,
        cacheDir: File,
        currentVersionCode: Int,
        onProgress: (Long) -> Unit = {},
    ): DownloadResult<File> {
        if (!UpdateEndpoints.isAllowedUrl(manifest.apkUrl) ||
            manifest.mirrors.any { !UpdateEndpoints.isAllowedUrl(it) }
        ) return DownloadResult.Failure(DownloadFailure.UNTRUSTED_URL)
        if (manifest.sizeBytes > UpdateManifestCodec.MAX_APK_BYTES) {
            return DownloadResult.Failure(DownloadFailure.SIZE_MISMATCH)
        }
        val dir = File(cacheDir, "updates")
        UpdateCleanup.cleanup(dir, keepVersion = manifest.versionCode, currentVersionCode = currentVersionCode)
        if (!dir.exists() && !dir.mkdirs()) return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        val part = File(dir, UpdateCleanup.partFileName(manifest.versionCode))
        val zip = File(dir, UpdateCleanup.apkFileName(manifest.versionCode))
        val candidates = listOf(manifest.apkUrl) + manifest.mirrors
        val plan = buildList {
            add(manifest.apkUrl)
            add(manifest.apkUrl)
            manifest.mirrors.forEach { add(it) }
        }.take(DownloadPolicy.BINARY_MAX_TOTAL_ATTEMPTS)
        var last: DownloadResult.Failure = DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
        val attemptsByUrl = HashMap<String, Int>()
        var index = 0
        while (index < plan.size) {
            val url = plan[index]
            val attemptNo = attemptsByUrl.getOrDefault(url, 0)
            attemptsByUrl[url] = attemptNo + 1
            val result = downloadOnce(manifest.sizeBytes, manifest.sha256, url, part, zip, onProgress)
            if (result is DownloadResult.Success) return result
            val failure = result as DownloadResult.Failure
            last = failure
            if (failure.failure == DownloadFailure.UNTRUSTED_URL) return failure
            if (failure.failure == DownloadFailure.SIZE_MISMATCH ||
                failure.failure == DownloadFailure.HASH_MISMATCH ||
                failure.failure == DownloadFailure.PACK_INVALID
            ) {
                if (candidates.size > 1) {
                    while (index + 1 < plan.size && plan[index + 1] == url) index++
                }
            }
            index++
            if (index < plan.size && plan[index] == url) sleepBackoff(attemptNo)
        }
        return last
    }

    private suspend fun openChecked(
        url: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        headers: Map<String, String>,
    ): DownloadResult<TransportResponse> {
        var current = url
        var redirects = 0
        while (true) {
            if (!UpdateEndpoints.isAllowedUrl(current)) {
                return DownloadResult.Failure(DownloadFailure.UNTRUSTED_URL)
            }
            val response = try {
                transport.open(current, connectTimeoutMs, readTimeoutMs, headers)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
            } catch (e: IOException) {
                return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
            } catch (e: Exception) {
                return DownloadResult.Failure(DownloadFailure.OFFLINE_OR_TIMEOUT)
            }
            val code = response.statusCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                closeQuietly(response.body)
                redirects++
                if (redirects > DownloadPolicy.MAX_REDIRECTS) {
                    return DownloadResult.Failure(DownloadFailure.UNTRUSTED_URL)
                }
                val location = response.location
                    ?: return DownloadResult.Failure(DownloadFailure.HTTP_STATUS, code)
                val next = try {
                    URI(current).resolve(location.trim()).toString()
                } catch (e: Exception) {
                    return DownloadResult.Failure(DownloadFailure.UNTRUSTED_URL)
                }
                if (!UpdateEndpoints.isAllowedUrl(next)) {
                    return DownloadResult.Failure(DownloadFailure.UNTRUSTED_URL)
                }
                current = next
                continue
            }
            if (code != 200) {
                closeQuietly(response.body)
                return DownloadResult.Failure(DownloadFailure.HTTP_STATUS, code)
            }
            return DownloadResult.Success(response)
        }
    }

    private suspend fun sleepBackoff(attemptIndex: Int) {
        val ms = backoffMs.getOrNull(attemptIndex) ?: return
        if (ms > 0L) delay(ms)
    }

    private fun readLimited(input: InputStream, maxBytes: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun closeQuietly(stream: InputStream?) {
        try {
            stream?.close()
        } catch (e: Exception) {
            // 关闭失败不影响结果判定
        }
    }
}
