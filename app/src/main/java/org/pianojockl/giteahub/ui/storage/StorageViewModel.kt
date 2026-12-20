package org.pianojockl.giteahub.ui.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.CacheCategory
import org.pianojockl.giteahub.data.CacheManager
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.OfflineSnapshot
import org.pianojockl.giteahub.data.offline.OfflineStore

class StorageViewModel(
    private val cacheManager: CacheManager,
    offline: OfflineStore,
) : ViewModel() {

    val snapshots: StateFlow<Map<Long, OfflineSnapshot>> = offline.snapshots
        .map { list -> list.associateBy { it.favoriteId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _stats = MutableStateFlow<List<CacheCategory>>(emptyList())
    val stats: StateFlow<List<CacheCategory>> = _stats.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            runCatching { cacheManager.stats() }
                .onSuccess { _stats.value = it }
                .onFailure { _message.value = "Could not read cache sizes: ${friendlyMessage(it)}" }
            _loading.value = false
        }
    }

    fun clear(id: String, title: String) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { cacheManager.clear(id) }
                .onSuccess {
                    _message.value = "Cleared $title."
                    _stats.value = cacheManager.stats()
                }
                .onFailure { _message.value = "Could not clear $title: ${friendlyMessage(it)}" }
            _busy.value = false
        }
    }

    fun clearAll() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { cacheManager.clearAllCaches() }
                .onSuccess {
                    _message.value = "Cleared all regenerable caches. Offline copies and drafts were kept."
                    _stats.value = cacheManager.stats()
                }
                .onFailure { _message.value = "Could not clear caches: ${friendlyMessage(it)}" }
            _busy.value = false
        }
    }

    fun dismissMessage() {
        _message.value = null
    }
}
