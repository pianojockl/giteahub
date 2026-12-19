package org.pianojockl.giteahub.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.AccountRepository
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.RepoCandidate

enum class AccountListSource(val label: String) {
    ACCOUNT("My repositories"),
    STARRED("Starred"),
}

class AddFavoriteViewModel(
    private val repositories: RepositoryStore,
    accountsRepository: AccountRepository,
) : ViewModel() {

    val accounts: StateFlow<List<Account>> = accountsRepository.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _adding = MutableStateFlow(false)
    val adding: StateFlow<Boolean> = _adding.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _added = MutableStateFlow(false)
    val added: StateFlow<Boolean> = _added.asStateFlow()

    private val _candidates = MutableStateFlow<List<RepoCandidate>>(emptyList())
    val candidates: StateFlow<List<RepoCandidate>> = _candidates.asStateFlow()

    private val _candidatesLoading = MutableStateFlow(false)
    val candidatesLoading: StateFlow<Boolean> = _candidatesLoading.asStateFlow()

    private val _candidatesError = MutableStateFlow<String?>(null)
    val candidatesError: StateFlow<String?> = _candidatesError.asStateFlow()

    private val _addedCandidates = MutableStateFlow<Set<String>>(emptySet())
    val addedCandidates: StateFlow<Set<String>> = _addedCandidates.asStateFlow()

    private val _candidateBusy = MutableStateFlow<String?>(null)
    val candidateBusy: StateFlow<String?> = _candidateBusy.asStateFlow()

    private val _candidateMessage = MutableStateFlow<String?>(null)
    val candidateMessage: StateFlow<String?> = _candidateMessage.asStateFlow()

    private var candidatesRequest = 0

    fun addFromUrl(url: String, accountId: Long?) {
        if (_adding.value) return
        if (url.isBlank()) {
            _error.value = "Enter a repository URL."
            return
        }
        viewModelScope.launch {
            _adding.value = true
            _error.value = null
            repositories.addFavorite(url, accountId)
                .onSuccess { _added.value = true }
                .onFailure { _error.value = friendlyMessage(it) }
            _adding.value = false
        }
    }

    fun loadCandidates(accountId: Long, source: AccountListSource) {
        // Ignore completions from earlier requests if the account or source changes while loading.
        val request = ++candidatesRequest
        _candidates.value = emptyList()
        _addedCandidates.value = emptySet()
        _candidatesError.value = null
        _candidateMessage.value = null
        _candidatesLoading.value = true
        viewModelScope.launch {
            val result = when (source) {
                AccountListSource.ACCOUNT -> repositories.importAccountRepos(accountId)
                AccountListSource.STARRED -> repositories.importStars(accountId)
            }
            if (request != candidatesRequest) return@launch
            result
                .onSuccess { _candidates.value = it }
                .onFailure {
                    _candidates.value = emptyList()
                    _candidatesError.value = friendlyMessage(it)
                }
            _candidatesLoading.value = false
        }
    }

    fun addCandidate(candidate: RepoCandidate, accountId: Long) {
        val key = candidateKey(candidate)
        if (_candidateBusy.value != null || key in _addedCandidates.value) return
        viewModelScope.launch {
            _candidateBusy.value = key
            _candidateMessage.value = null
            repositories.addFavorite(candidate.htmlUrl, accountId)
                .onSuccess {
                    _addedCandidates.value = _addedCandidates.value + key
                    _candidateMessage.value = "Added ${candidate.owner}/${candidate.repo}."
                }
                .onFailure {
                    val message = friendlyMessage(it)
                    if (message.contains("already in your favorites", ignoreCase = true)) {
                        _addedCandidates.value = _addedCandidates.value + key
                    }
                    _candidateMessage.value = message
                }
            _candidateBusy.value = null
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun clearCandidateMessage() {
        _candidateMessage.value = null
    }

    companion object {
        fun candidateKey(candidate: RepoCandidate): String =
            "${candidate.owner.lowercase()}/${candidate.repo.lowercase()}"
    }
}
