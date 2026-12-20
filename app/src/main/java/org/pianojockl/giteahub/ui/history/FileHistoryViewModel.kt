package org.pianojockl.giteahub.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.CommitInfo

data class FileHistoryUiState(
    val commits: List<CommitInfo> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val hasMore: Boolean = false,
)

class FileHistoryViewModel(
    private val repositories: RepositoryStore,
    private val favoriteId: Long,
    private val ref: String,
    private val path: String,
) : ViewModel() {

    private val _state = MutableStateFlow(FileHistoryUiState())
    val state: StateFlow<FileHistoryUiState> = _state.asStateFlow()

    private var request = 0
    private var page = 0

    init {
        loadFirst()
    }

    fun retry() = loadFirst()

    private fun loadFirst() {
        val currentRequest = ++request
        page = 0
        _state.value = FileHistoryUiState(loading = true)
        viewModelScope.launch {
            val result = runCatching {
                repositories.listCommitsForPath(favoriteId, ref, path, 1, PAGE_SIZE)
            }
            if (currentRequest != request) return@launch
            result
                .onSuccess { commits ->
                    page = 1
                    _state.value = FileHistoryUiState(
                        commits = commits,
                        loading = false,
                        hasMore = commits.size >= PAGE_SIZE,
                    )
                }
                .onFailure { error ->
                    _state.value = FileHistoryUiState(loading = false, error = friendlyMessage(error))
                }
        }
    }

    fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || !current.hasMore) return
        val currentRequest = request
        val nextPage = page + 1
        _state.value = current.copy(loadingMore = true, error = null)
        viewModelScope.launch {
            val result = runCatching {
                repositories.listCommitsForPath(favoriteId, ref, path, nextPage, PAGE_SIZE)
            }
            if (currentRequest != request) return@launch
            result
                .onSuccess { commits ->
                    page = nextPage
                    _state.value = _state.value.copy(
                        commits = _state.value.commits + commits,
                        loadingMore = false,
                        error = null,
                        hasMore = commits.size >= PAGE_SIZE,
                    )
                }
                .onFailure { error ->
                    _state.value = _state.value.copy(loadingMore = false, error = friendlyMessage(error))
                }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
