package org.pianojockl.giteahub.ui.settings

import androidx.lifecycle.ViewModel
import org.pianojockl.giteahub.data.settings.AppAccent
import org.pianojockl.giteahub.data.settings.AppThemeMode
import org.pianojockl.giteahub.data.settings.SettingsRepository
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    val themeMode: StateFlow<AppThemeMode> = settings.themeMode
    val accent: StateFlow<AppAccent> = settings.accent

    fun setThemeMode(mode: AppThemeMode) = settings.setThemeMode(mode)
    fun setAccent(accent: AppAccent) = settings.setAccent(accent)
}
