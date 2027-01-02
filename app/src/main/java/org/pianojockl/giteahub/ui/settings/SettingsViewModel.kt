package org.pianojockl.giteahub.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.backup.BackupManager
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.settings.AppAccent
import org.pianojockl.giteahub.data.settings.AppThemeMode
import org.pianojockl.giteahub.data.settings.SettingsRepository

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val backup: BackupManager,
) : ViewModel() {
    val themeMode: StateFlow<AppThemeMode> = settings.themeMode
    val accent: StateFlow<AppAccent> = settings.accent
    val dynamicColor: StateFlow<Boolean> = settings.dynamicColor
    val cacheLimitMb: StateFlow<Int> = settings.cacheLimitMb

    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = _backupMessage.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) = settings.setThemeMode(mode)
    fun setAccent(accent: AppAccent) = settings.setAccent(accent)
    fun setDynamicColor(enabled: Boolean) = settings.setDynamicColor(enabled)
    fun setCacheLimitMb(mb: Int) = settings.setCacheLimitMb(mb)

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            backup.exportTo(uri)
                .onSuccess { _backupMessage.value = "Backup exported. Tokens and offline copies are not included." }
                .onFailure { _backupMessage.value = "Could not export backup: ${friendlyMessage(it)}" }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            backup.restoreFrom(uri)
                .onSuccess { _backupMessage.value = it }
                .onFailure { _backupMessage.value = "Could not restore backup: ${friendlyMessage(it)}" }
        }
    }

    fun dismissBackupMessage() {
        _backupMessage.value = null
    }
}
