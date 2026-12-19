package org.pianojockl.giteahub.ui.offline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.OfflineSnapshot
import org.pianojockl.giteahub.data.offline.OfflineStore

class OfflineViewModel(
    private val repositories: RepositoryStore,
    private val offline: OfflineStore,
) : ViewModel() {

    val favorites: StateFlow<List<Favorite>> = repositories.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val snapshots: StateFlow<Map<Long, OfflineSnapshot>> = offline.snapshots
        .map { list -> list.associateBy { it.favoriteId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun download(favorite: Favorite) {
        viewModelScope.launch {
            runCatching { offline.enqueueDownload(favorite) }
                .onFailure { _message.value = "Could not start download: ${it.message ?: "unknown error"}" }
        }
    }

    fun cancel(favorite: Favorite) {
        viewModelScope.launch {
            runCatching { offline.cancelDownload(favorite.id) }
                .onFailure { _message.value = "Could not cancel download: ${it.message ?: "unknown error"}" }
        }
    }

    fun remove(favorite: Favorite) {
        viewModelScope.launch {
            runCatching { offline.removeSnapshot(favorite.id) }
                .onSuccess { _message.value = "Removed offline copy of ${favorite.owner}/${favorite.repo}." }
                .onFailure { _message.value = "Could not remove offline copy: ${it.message ?: "unknown error"}" }
        }
    }

    fun dismissMessage() {
        _message.value = null
    }
}
