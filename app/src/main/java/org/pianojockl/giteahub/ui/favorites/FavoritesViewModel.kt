package org.pianojockl.giteahub.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.OfflineSnapshot
import org.pianojockl.giteahub.data.model.RepoSortField
import org.pianojockl.giteahub.data.model.SortDirection
import org.pianojockl.giteahub.data.offline.OfflineStore
import org.pianojockl.giteahub.data.settings.SettingsRepository
import org.pianojockl.giteahub.data.sortFavorites

class FavoritesViewModel(
    private val repositories: RepositoryStore,
    private val settings: SettingsRepository,
    private val offline: OfflineStore,
) : ViewModel() {

    val sortField: StateFlow<RepoSortField> = settings.repoSortField
    val sortDirection: StateFlow<SortDirection> = settings.repoSortDirection

    val favorites: StateFlow<List<Favorite>> = combine(
        repositories.favorites,
        sortField,
        sortDirection,
    ) { list, field, direction ->
        sortFavorites(list, field, direction)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val snapshots: StateFlow<Map<Long, OfflineSnapshot>> = offline.snapshots
        .map { list -> list.associateBy { it.favoriteId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _removed = MutableStateFlow<String?>(null)
    val removed: StateFlow<String?> = _removed.asStateFlow()

    private var lastRemoved: Favorite? = null

    fun setSortField(field: RepoSortField) {
        settings.setRepoSortField(field)
        // Older favorites may not have size/stars/forks metadata yet; populate it on demand.
        val needsMetadata = when (field) {
            RepoSortField.SIZE -> favorites.value.any { it.sizeKb == 0L }
            RepoSortField.STARS, RepoSortField.FORKS ->
                favorites.value.any { it.stars == 0L && it.forks == 0L }
            else -> false
        }
        if (needsMetadata) refresh()
    }

    fun setSortDirection(direction: SortDirection) {
        settings.setRepoSortDirection(direction)
    }

    fun refreshIfStale() {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            runCatching { repositories.refresh(onlyStale = true) }
            _refreshing.value = false
        }
    }

    fun refresh() {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            val errors = runCatching { repositories.refresh() }.getOrElse { 1 }
            _refreshing.value = false
            if (errors > 0) {
                _message.value = if (errors == 1) {
                    "1 repository could not be refreshed. Cached info is shown."
                } else {
                    "$errors repositories could not be refreshed. Cached info is shown."
                }
            }
        }
    }

    fun downloadOffline(favorite: Favorite) {
        viewModelScope.launch {
            runCatching { offline.enqueueDownload(favorite) }
                .onFailure { _message.value = "Could not start offline download: ${it.message ?: "unknown error"}" }
        }
    }

    fun cancelOffline(favorite: Favorite) {
        viewModelScope.launch {
            runCatching { offline.cancelDownload(favorite.id) }
        }
    }

    fun removeOffline(favorite: Favorite) {
        viewModelScope.launch {
            runCatching { offline.removeSnapshot(favorite.id) }
                .onSuccess { _message.value = "Removed offline copy of ${favorite.owner}/${favorite.repo}." }
                .onFailure { _message.value = "Could not remove offline copy: ${it.message ?: "unknown error"}" }
        }
    }

    fun remove(favorite: Favorite) {
        lastRemoved = favorite
        viewModelScope.launch {
            repositories.removeFavorite(favorite.id)
            _removed.value = "${favorite.owner}/${favorite.repo}"
        }
    }

    fun undoRemove() {
        val favorite = lastRemoved ?: return
        lastRemoved = null
        viewModelScope.launch {
            repositories.restoreFavorite(favorite)
                .onSuccess { _message.value = "Restored ${favorite.owner}/${favorite.repo}." }
                .onFailure { _message.value = "Could not restore ${favorite.owner}/${favorite.repo}: ${it.message ?: "unknown error"}" }
        }
    }

    fun dismissMessage() {
        _message.value = null
    }

    fun dismissRemoved() {
        _removed.value = null
    }
}
