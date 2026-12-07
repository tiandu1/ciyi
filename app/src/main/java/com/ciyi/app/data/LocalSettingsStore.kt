package com.ciyi.app.data

import android.content.SharedPreferences

internal object LocalSettingsStore {
    fun read(prefs: SharedPreferences): Settings {
        migrate(prefs)
        return LocalSettingsSnapshot.decode(prefs.all)
    }

    fun migrate(prefs: SharedPreferences): Boolean {
        val migration = LocalSettingsSnapshot.migrate(prefs.all) ?: return false
        val editor = prefs.edit()
        migration.values.forEach { (key, value) -> editor.putValue(key, value) }
        return editor.commit()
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
