package com.ciyi.app.data

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.ciyi.app.core.InstallRoute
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

/** WS6/A Android 侧薄壳：未知来源授权引导 + FileProvider ACTION_VIEW 安装。 */
class UpdateInstaller(private val context: Context) {
    /** F-90-1：权限未声明时系统 API 会抛 SecurityException，捕获为 false（不崩溃）。 */
    fun canRequestPackageInstalls(): Boolean = try {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()
    } catch (e: SecurityException) {
        Log.w(TAG, "查询安装未知来源权限被拒：${e.message}")
        false
    } catch (e: Exception) {
        Log.w(TAG, "查询安装未知来源权限失败：${e.message}")
        false
    }

    /** 当前已安装清单是否声明 REQUEST_INSTALL_PACKAGES（缺失 → 手动下载引导，不触发系统 API）。 */
    @Suppress("DEPRECATION")
    fun hasInstallPermissionDeclared(): Boolean = try {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        info.requestedPermissions?.contains(Manifest.permission.REQUEST_INSTALL_PACKAGES) == true
    } catch (e: Exception) {
        Log.w(TAG, "读取安装权限声明失败：${e.message}")
        false
    }

    /** 当前清单是否配置了 FileProvider（${applicationId}.fileprovider）。 */
    fun hasFileProvider(): Boolean = try {
        context.packageManager.resolveContentProvider("${context.packageName}$AUTHORITY_SUFFIX", 0) != null
    } catch (e: Exception) {
        Log.w(TAG, "查询 FileProvider 失败：${e.message}")
        false
    }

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
        val route = UpdatePolicy.installRoute(
            canRequestPackageInstalls = canRequestPackageInstalls(),
            inAppInstallDeclared = hasInstallPermissionDeclared(),
            fileProviderReady = hasFileProvider(),
        )
        return when (route) {
            InstallRoute.MANUAL_DOWNLOAD -> InstallLaunch.Failed(MANUAL_UPDATE_MESSAGE)
            InstallRoute.REQUEST_UNKNOWN_SOURCES -> InstallLaunch.NeedPermission
            InstallRoute.LAUNCH -> launchInstaller(file)
        }
    }

    private fun launchInstaller(file: File): InstallLaunch {
        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}$AUTHORITY_SUFFIX", file)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "FileProvider 不可用：${e.message}")
            return InstallLaunch.Failed(MANUAL_UPDATE_MESSAGE)
        } catch (e: SecurityException) {
            Log.w(TAG, "FileProvider 拒绝：${e.message}")
            return InstallLaunch.Failed(MANUAL_UPDATE_MESSAGE)
        } catch (e: Exception) {
            Log.w(TAG, "生成安装包 URI 失败：${e.message}")
            return InstallLaunch.Failed(MANUAL_UPDATE_MESSAGE)
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallLaunch.Launched
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "无法调起系统安装器：${e.message}")
            InstallLaunch.Failed("无法打开系统安装器")
        } catch (e: SecurityException) {
            Log.w(TAG, "调起系统安装器被拒：${e.message}")
            InstallLaunch.Failed(MANUAL_UPDATE_MESSAGE)
        } catch (e: Exception) {
            Log.w(TAG, "无法调起系统安装器：${e.message}")
            InstallLaunch.Failed("无法打开系统安装器")
        }
    }

    companion object {
        const val AUTHORITY_SUFFIX = ".fileprovider"
        const val MANUAL_UPDATE_MESSAGE = "请到 Release 页手动下载新版覆盖安装"
        private const val TAG = "UpdateInstaller"
    }
}
