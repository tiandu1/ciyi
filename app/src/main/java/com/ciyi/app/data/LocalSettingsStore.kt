package com.ciyi.app.data

import android.content.SharedPreferences
import android.util.Log

internal object LocalSettingsStore {
    private const val TAG = "LocalSettingsStore"

    fun read(prefs: SharedPreferences): Settings {
        if (!migrate(prefs)) Log.w(TAG, "本地设置迁移未写入（无迁移项或写入失败），继续读取当前快照")
        return LocalSettingsSnapshot.decode(prefs.all)
    }

    fun migrate(prefs: SharedPreferences): Boolean {
        val migration = LocalSettingsSnapshot.migrate(prefs.all) ?: return true
        val editor = prefs.edit()
        migration.values.forEach { (key, value) -> editor.putValue(key, value) }
        val saved = editor.commit()
        if (!saved) Log.w(TAG, "本地设置迁移 commit 失败，下次读取将重试")
        return saved
    }

    fun editor(prefs: SharedPreferences, settings: Settings): SharedPreferences.Editor {
        val editor = prefs.edit()
        LocalSettingsSnapshot.encode(settings).forEach { (key, value) -> editor.putValue(key, value) }
        return editor
    }

    private fun SharedPreferences.Editor.putValue(key: String, value: Any): SharedPreferences.Editor = when (value) {
        is Boolean -> putBoolean(key, value)
        is Int -> putInt(key, value)
        is Float -> putFloat(key, value)
        is String -> putString(key, value)
        else -> error("Unsupported local setting value: ${value::class}")
    }
}
