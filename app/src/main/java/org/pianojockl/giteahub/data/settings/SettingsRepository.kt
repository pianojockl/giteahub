package org.pianojockl.giteahub.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.pianojockl.giteahub.data.model.FileSortField
import org.pianojockl.giteahub.data.model.RepoSortField
import org.pianojockl.giteahub.data.model.SortDirection

/** Small preference store for appearance and file-list sorting settings. */
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("giteahub_settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(AppThemeMode.fromStorage(prefs.getString(KEY_THEME, null)))
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _accent = MutableStateFlow(AppAccent.fromStorage(prefs.getString(KEY_ACCENT, null)))
    val accent: StateFlow<AppAccent> = _accent.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getString(KEY_DYNAMIC_COLOR, null) == "true")
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _cacheLimitMb = MutableStateFlow(
        prefs.getString(KEY_CACHE_LIMIT_MB, null)?.toIntOrNull()
            ?.coerceIn(CACHE_LIMIT_MIN_MB, CACHE_LIMIT_MAX_MB) ?: DEFAULT_CACHE_LIMIT_MB,
    )
    val cacheLimitMb: StateFlow<Int> = _cacheLimitMb.asStateFlow()

    private val _fileSortField = MutableStateFlow(
        FileSortField.fromStorage(prefs.getString(KEY_SORT_FIELD, null)),
    )
    val fileSortField: StateFlow<FileSortField> = _fileSortField.asStateFlow()

    private val _sortDirection = MutableStateFlow(
        SortDirection.fromStorage(prefs.getString(KEY_SORT_DIRECTION, null)),
    )
    val sortDirection: StateFlow<SortDirection> = _sortDirection.asStateFlow()

    private val _repoSortField = MutableStateFlow(
        RepoSortField.fromStorage(prefs.getString(KEY_REPO_SORT_FIELD, null)),
    )
    val repoSortField: StateFlow<RepoSortField> = _repoSortField.asStateFlow()

    private val _repoSortDirection = MutableStateFlow(
        SortDirection.fromStorage(prefs.getString(KEY_REPO_SORT_DIRECTION, null), SortDirection.DESCENDING),
    )
    val repoSortDirection: StateFlow<SortDirection> = _repoSortDirection.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun setAccent(accent: AppAccent) {
        prefs.edit().putString(KEY_ACCENT, accent.name).apply()
        _accent.value = accent
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putString(KEY_DYNAMIC_COLOR, enabled.toString()).apply()
        _dynamicColor.value = enabled
    }

    fun setCacheLimitMb(mb: Int) {
        val clamped = mb.coerceIn(CACHE_LIMIT_MIN_MB, CACHE_LIMIT_MAX_MB)
        prefs.edit().putString(KEY_CACHE_LIMIT_MB, clamped.toString()).apply()
        _cacheLimitMb.value = clamped
    }

    fun setFileSortField(field: FileSortField) {
        prefs.edit().putString(KEY_SORT_FIELD, field.name).apply()
        _fileSortField.value = field
    }

    fun setSortDirection(direction: SortDirection) {
        prefs.edit().putString(KEY_SORT_DIRECTION, direction.name).apply()
        _sortDirection.value = direction
    }

    fun setRepoSortField(field: RepoSortField) {
        prefs.edit().putString(KEY_REPO_SORT_FIELD, field.name).apply()
        _repoSortField.value = field
    }

    fun setRepoSortDirection(direction: SortDirection) {
        prefs.edit().putString(KEY_REPO_SORT_DIRECTION, direction.name).apply()
        _repoSortDirection.value = direction
    }

    /** Snapshot of all appearance and sorting preferences (all values are strings). */
    fun snapshot(): Map<String, String> = prefs.all.mapNotNull { (key, value) ->
        (value as? String)?.let { key to it }
    }.toMap()

    /** Replaces preferences from a backup and refreshes the observable settings. */
    fun restore(values: Map<String, String>) {
        val editor = prefs.edit().clear()
        values.forEach { (key, value) ->
            if (key in ALLOWED_KEYS) editor.putString(key, value)
        }
        editor.apply()
        _themeMode.value = AppThemeMode.fromStorage(prefs.getString(KEY_THEME, null))
        _accent.value = AppAccent.fromStorage(prefs.getString(KEY_ACCENT, null))
        _dynamicColor.value = prefs.getString(KEY_DYNAMIC_COLOR, null) == "true"
        _cacheLimitMb.value = prefs.getString(KEY_CACHE_LIMIT_MB, null)?.toIntOrNull()
            ?.coerceIn(CACHE_LIMIT_MIN_MB, CACHE_LIMIT_MAX_MB) ?: DEFAULT_CACHE_LIMIT_MB
        _fileSortField.value = FileSortField.fromStorage(prefs.getString(KEY_SORT_FIELD, null))
        _sortDirection.value = SortDirection.fromStorage(prefs.getString(KEY_SORT_DIRECTION, null))
        _repoSortField.value = RepoSortField.fromStorage(prefs.getString(KEY_REPO_SORT_FIELD, null))
        _repoSortDirection.value = SortDirection.fromStorage(
            prefs.getString(KEY_REPO_SORT_DIRECTION, null),
            SortDirection.DESCENDING,
        )
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_ACCENT = "accent"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_CACHE_LIMIT_MB = "cache_limit_mb"
        const val DEFAULT_CACHE_LIMIT_MB = 64
        const val CACHE_LIMIT_MIN_MB = 16
        const val CACHE_LIMIT_MAX_MB = 512
        const val KEY_SORT_FIELD = "file_sort_field"
        const val KEY_SORT_DIRECTION = "file_sort_direction"
        const val KEY_REPO_SORT_FIELD = "repo_sort_field"
        const val KEY_REPO_SORT_DIRECTION = "repo_sort_direction"
        val ALLOWED_KEYS = setOf(
            KEY_THEME,
            KEY_ACCENT,
            KEY_DYNAMIC_COLOR,
            KEY_CACHE_LIMIT_MB,
            KEY_SORT_FIELD,
            KEY_SORT_DIRECTION,
            KEY_REPO_SORT_FIELD,
            KEY_REPO_SORT_DIRECTION,
        )
    }
}
