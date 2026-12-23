package com.ciyi.app.data

import android.content.SharedPreferences
import android.util.Log
import java.io.File

/** WS6/A：cacheDir/updates 缓存清理（启动/下载前/取消/安装后复用；不动其他目录）。 */
object UpdateCleanup {
    private const val PREFIX = "update-"
    private const val APK_SUFFIX = ".apk"
    private const val PART_SUFFIX = ".apk.part"
    private const val TAG = "UpdateCleanup"

    fun apkFileName(versionCode: Int): String = "$PREFIX$versionCode$APK_SUFFIX"
    fun partFileName(versionCode: Int): String = "$PREFIX$versionCode$PART_SUFFIX"

    fun versionOf(name: String): Int? {
        if (!name.startsWith(PREFIX)) return null
        val rest = when {
            name.endsWith(PART_SUFFIX) -> name.removePrefix(PREFIX).removeSuffix(PART_SUFFIX)
            name.endsWith(APK_SUFFIX) -> name.removePrefix(PREFIX).removeSuffix(APK_SUFFIX)
            else -> return null
        }
        return rest.toIntOrNull()?.takeIf { it > 0 }
    }

    /**
     * 清理 updates 目录：
     * - 所有 `.apk.part`（调用时无活跃下载；下载中的清理由 finally 负责）；
     * - `.apk`：仅保留版本 == keepVersion 的待安装包；其余删除（含 versionCode <= current 的旧包）；
     * - 目录空则删除目录；返回删除文件数。
     */
    fun cleanup(dir: File, keepVersion: Int? = null, currentVersionCode: Int = 0): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        var deleted = 0
        dir.listFiles()?.forEach { f ->
            if (!f.isFile) return@forEach
            val name = f.name
            val remove = when {
                name.endsWith(PART_SUFFIX) && name.startsWith(PREFIX) -> true
                name.endsWith(APK_SUFFIX) && name.startsWith(PREFIX) -> {
                    val v = versionOf(name)
                    v == null || v <= currentVersionCode || v != keepVersion
                }
                else -> false
            }
            if (remove && f.delete()) deleted++
        }
        if (dir.listFiles()?.isEmpty() == true) dir.delete()
        return deleted
    }
}

/** 独立 prefs 文件 ciyi_updates（不进 Settings/备份），记录开关/节流/待安装版本。 */
class UpdateStateStore(private val prefs: SharedPreferences) {
    val enabled: Boolean get() = prefs.getBoolean(KEY_ENABLED, UpdatePolicyDefaults.DEFAULT_ENABLED)
    val lastAttemptMs: Long get() = prefs.getLong(KEY_LAST_ATTEMPT_MS, 0L)
    val pendingApkVersion: Int get() = prefs.getInt(KEY_PENDING_VERSION, 0)

    fun setEnabled(value: Boolean): Boolean {
        val saved = prefs.edit().putBoolean(KEY_ENABLED, value).commit()
        if (!saved) Log.w(TAG, "保存自动更新开关失败")
        return saved
    }

    fun markAttempt(nowMs: Long) {
        if (!prefs.edit().putLong(KEY_LAST_ATTEMPT_MS, nowMs).commit()) {
            Log.w(TAG, "保存检查更新时间失败，24h 节流可能重复触发")
        }
    }

    fun setPending(versionCode: Int) {
        if (!prefs.edit().putInt(KEY_PENDING_VERSION, versionCode).commit()) {
            Log.w(TAG, "保存待安装版本失败")
        }
    }

    fun clearPending() {
        if (!prefs.edit().remove(KEY_PENDING_VERSION).commit()) {
            Log.w(TAG, "清除待安装版本失败")
        }
    }

    private object UpdatePolicyDefaults {
        const val DEFAULT_ENABLED = true
    }

    companion object {
        const val PREFS_NAME = "ciyi_updates"
        const val KEY_ENABLED = "enabled"
        const val KEY_LAST_ATTEMPT_MS = "last_attempt_ms"
        const val KEY_PENDING_VERSION = "pending_apk_version"
        private const val TAG = "UpdateStateStore"
    }
}
