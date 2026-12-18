package org.pianojockl.giteahub.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small preference store for appearance settings. */
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("giteahub_settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(AppThemeMode.fromStorage(prefs.getString(KEY_THEME, null)))
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _accent = MutableStateFlow(AppAccent.fromStorage(prefs.getString(KEY_ACCENT, null)))
    val accent: StateFlow<AppAccent> = _accent.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun setAccent(accent: AppAccent) {
        prefs.edit().putString(KEY_ACCENT, accent.name).apply()
        _accent.value = accent
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_ACCENT = "accent"
    }
}
