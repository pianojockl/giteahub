package org.pianojockl.giteahub.ui.dashboard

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
import org.pianojockl.giteahub.data.VisitStat
import org.pianojockl.giteahub.data.VisitStore
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.OfflineSnapshot
import org.pianojockl.giteahub.data.offline.OfflineStore

class DashboardViewModel(
    private val repositories: RepositoryStore,
    offline: OfflineStore,
    visits: VisitStore,
) : ViewModel() {
    val favorites: StateFlow<List<Favorite>> = repositories.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val snapshots: StateFlow<Map<Long, OfflineSnapshot>> = offline.snapshots
        .map { list -> list.associateBy { it.favoriteId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val visitStats: StateFlow<Map<Long, VisitStat>> = visits.visits

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    fun refresh() {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            runCatching { repositories.refresh(onlyStale = true) }
            _refreshing.value = false
        }
    }
}
