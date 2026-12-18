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
import org.pianojockl.giteahub.data.model.StarredRepo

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

    private val _stars = MutableStateFlow<List<StarredRepo>>(emptyList())
    val stars: StateFlow<List<StarredRepo>> = _stars.asStateFlow()

    private val _starsLoading = MutableStateFlow(false)
    val starsLoading: StateFlow<Boolean> = _starsLoading.asStateFlow()

    private val _starsError = MutableStateFlow<String?>(null)
    val starsError: StateFlow<String?> = _starsError.asStateFlow()

    private val _addedStars = MutableStateFlow<Set<String>>(emptySet())
    val addedStars: StateFlow<Set<String>> = _addedStars.asStateFlow()

    private val _starBusy = MutableStateFlow<String?>(null)
    val starBusy: StateFlow<String?> = _starBusy.asStateFlow()

    private val _starMessage = MutableStateFlow<String?>(null)
    val starMessage: StateFlow<String?> = _starMessage.asStateFlow()

    private var starsRequest = 0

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

    fun loadStars(accountId: Long) {
        // Ignore completions from earlier requests if the account changes while loading.
        val request = ++starsRequest
        _stars.value = emptyList()
        _addedStars.value = emptySet()
        _starsError.value = null
        _starMessage.value = null
        _starsLoading.value = true
        viewModelScope.launch {
            val result = repositories.importStars(accountId)
            if (request != starsRequest) return@launch
            result
                .onSuccess { _stars.value = it }
                .onFailure {
                    _stars.value = emptyList()
                    _starsError.value = friendlyMessage(it)
                }
            _starsLoading.value = false
        }
    }

    fun addStar(star: StarredRepo, accountId: Long) {
        val key = starKey(star)
        if (_starBusy.value != null || key in _addedStars.value) return
        viewModelScope.launch {
            _starBusy.value = key
            _starMessage.value = null
            repositories.addFavorite(star.htmlUrl, accountId)
                .onSuccess {
                    _addedStars.value = _addedStars.value + key
                    _starMessage.value = "Added ${star.owner}/${star.repo}."
                }
                .onFailure {
                    val message = friendlyMessage(it)
                    if (message.contains("already in your favorites", ignoreCase = true)) {
                        _addedStars.value = _addedStars.value + key
                    }
                    _starMessage.value = message
                }
            _starBusy.value = null
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun clearStarMessage() {
        _starMessage.value = null
    }

    companion object {
        fun starKey(star: StarredRepo): String =
            "${star.owner.lowercase()}/${star.repo.lowercase()}"
    }
}
