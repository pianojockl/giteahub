package org.pianojockl.giteahub.ui.commit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.CommitDetail

sealed interface CommitUiState {
    data object Loading : CommitUiState
    data class Error(val message: String) : CommitUiState
    data class Loaded(val detail: CommitDetail) : CommitUiState
}

class CommitViewModel(
    private val repositories: RepositoryStore,
    private val favoriteId: Long,
    private val sha: String,
) : ViewModel() {

    private val _state = MutableStateFlow<CommitUiState>(CommitUiState.Loading)
    val state: StateFlow<CommitUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = CommitUiState.Loading
        viewModelScope.launch {
            _state.value = runCatching { repositories.getCommitDetail(favoriteId, sha) }
                .fold(
                    onSuccess = { CommitUiState.Loaded(it) },
                    onFailure = { CommitUiState.Error(friendlyMessage(it)) },
                )
        }
    }
}
