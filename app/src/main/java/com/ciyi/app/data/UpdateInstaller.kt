package com.ciyi.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.ciyi.app.core.UpdatePolicy
import java.io.File
import java.security.MessageDigest

sealed class UpdateInstallVerdict {
    data class Ok(val versionCode: Int) : UpdateInstallVerdict()
    data class Rejected(val reason: String) : UpdateInstallVerdict()
}

/** WS6/A：安装前复核（纯 JVM 可测）：路径必须位于 cacheDir/updates、大小/sha256 与清单一致且版本更高。 */
object UpdateInstallPolicy {
    fun verify(
        file: File,
        updatesDir: File,
        manifest: UpdateManifest,
        currentVersionCode: Int,
        currentSdk: Int,
    ): UpdateInstallVerdict {
        val parent = try {
            file.canonicalFile.parentFile
        } catch (e: Exception) {
            null
        }
        val expectedDir = try {
            updatesDir.canonicalFile
        } catch (e: Exception) {
            return UpdateInstallVerdict.Rejected("更新目录不可用")
        }
        if (parent == null || parent != expectedDir) return UpdateInstallVerdict.Rejected("安装包位置不受信任")
        if (!file.isFile || file.length() <= 0L) return UpdateInstallVerdict.Rejected("安装包不存在")
        if (file.length() != manifest.sizeBytes) return UpdateInstallVerdict.Rejected("安装包大小不符，请重新下载")
        if (!UpdatePolicy.canInstall(currentVersionCode, manifest.versionCode)) {
            return UpdateInstallVerdict.Rejected("新版本版本号不高于当前版本，已拒绝安装")
        }
        if (manifest.minSdk > currentSdk) return UpdateInstallVerdict.Rejected("当前系统版本不满足新版本要求")
        val actual = sha256File(file) ?: return UpdateInstallVerdict.Rejected("安装包读取失败")
        if (!UpdatePolicy.manifestMatchesFile(manifest, file.length(), actual)) {
            return UpdateInstallVerdict.Rejected("安装包内容校验失败，请重新下载")
        }
        return UpdateInstallVerdict.Ok(manifest.versionCode)
    }

    internal fun sha256File(file: File): String? = try {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        PackDigest.toHex(md.digest())
    } catch (e: Exception) {
        null
    }
}

sealed class InstallLaunch {
    data object Launched : InstallLaunch()
    data object NeedPermission : InstallLaunch()
    data class Failed(val message: String) : InstallLaunch()
}

/** WS6/A Android 侧薄壳：未知来源授权引导 + FileProvider ACTION_VIEW 安装。Manifest provider/权限随 91 出件 staged。 */
class UpdateInstaller(private val context: Context) {
    fun canRequestPackageInstalls(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openUnknownSourcesSettings(): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "无法打开未知来源设置：${e.message}")
            false
        }
    }

    fun install(file: File): InstallLaunch {
        if (!canRequestPackageInstalls()) return InstallLaunch.NeedPermission
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallLaunch.Launched
        } catch (e: Exception) {
            Log.w(TAG, "无法调起系统安装器：${e.message}")
            InstallLaunch.Failed("无法打开系统安装器")
        }
    }

    companion object {
        const val AUTHORITY_SUFFIX = ".fileprovider"
        private const val TAG = "UpdateInstaller"
    }
}
