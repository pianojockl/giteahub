package org.pianojockl.giteahub.ui.browse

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
import org.pianojockl.giteahub.data.VisitStat
import org.pianojockl.giteahub.data.VisitStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.IssueSummary
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoListSource
import org.pianojockl.giteahub.data.model.UserSummary

data class RepoActionState(
    val starred: Boolean? = null,
    val watching: Boolean? = null,
)

enum class ExploreTab(val label: String) {
    REPOS("Repositories"),
    ISSUES("Issues"),
    USERS("Users"),
    ORGS("Organizations"),
}

class BrowseViewModel(
    private val repositories: RepositoryStore,
    accountsRepository: AccountRepository,
    visitsStore: VisitStore,
) : ViewModel() {

    val accounts: StateFlow<List<Account>> = accountsRepository.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favorites: StateFlow<List<Favorite>> = repositories.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val visits: StateFlow<Map<Long, VisitStat>> = visitsStore.visits

    private val _accountRepos = MutableStateFlow<List<RepoCandidate>>(emptyList())
    val accountRepos: StateFlow<List<RepoCandidate>> = _accountRepos.asStateFlow()
    private val _exploreRepos = MutableStateFlow<List<RepoCandidate>>(emptyList())
    val exploreRepos: StateFlow<List<RepoCandidate>> = _exploreRepos.asStateFlow()
    private val _exploreIssues = MutableStateFlow<List<IssueSummary>>(emptyList())
    val exploreIssues: StateFlow<List<IssueSummary>> = _exploreIssues.asStateFlow()
    private val _exploreUsers = MutableStateFlow<List<UserSummary>>(emptyList())
    val exploreUsers: StateFlow<List<UserSummary>> = _exploreUsers.asStateFlow()
    private val _unadopted = MutableStateFlow<List<String>>(emptyList())
    val unadopted: StateFlow<List<String>> = _unadopted.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _exploreSearched = MutableStateFlow(false)
    val exploreSearched: StateFlow<Boolean> = _exploreSearched.asStateFlow()
    private val _actionStates = MutableStateFlow<Map<String, RepoActionState>>(emptyMap())
    val actionStates: StateFlow<Map<String, RepoActionState>> = _actionStates.asStateFlow()
    private val probedStates = mutableSetOf<String>()

    private var lastAccountId: Long? = null
    private var lastSource: RepoListSource? = null

    fun loadAccount(accountId: Long, source: RepoListSource) {
        lastAccountId = accountId
        lastSource = source
        _loading.value = true
        _error.value = null
        _accountRepos.value = emptyList()
        viewModelScope.launch {
            repositories.accountRepos(accountId, source)
                .onSuccess { _accountRepos.value = it }
                .onFailure { _error.value = friendlyMessage(it) }
            _loading.value = false
        }
    }

    fun search(accountId: Long, query: String, tab: ExploreTab) {
        if (query.isBlank()) return
        _loading.value = true
        _error.value = null
        _exploreRepos.value = emptyList()
        _exploreIssues.value = emptyList()
        _exploreUsers.value = emptyList()
        viewModelScope.launch {
            when (tab) {
                ExploreTab.REPOS -> repositories.searchRepositories(accountId, query)
                    .onSuccess { _exploreRepos.value = it }
                    .onFailure { _error.value = friendlyMessage(it) }
                ExploreTab.ISSUES -> repositories.searchIssues(accountId, query)
                    .onSuccess { _exploreIssues.value = it }
                    .onFailure { _error.value = friendlyMessage(it) }
                ExploreTab.USERS -> repositories.searchUsers(accountId, query, organizations = false)
                    .onSuccess { _exploreUsers.value = it }
                    .onFailure { _error.value = friendlyMessage(it) }
                ExploreTab.ORGS -> repositories.searchUsers(accountId, query, organizations = true)
                    .onSuccess { _exploreUsers.value = it }
                    .onFailure { _error.value = friendlyMessage(it) }
            }
            _exploreSearched.value = true
            _loading.value = false
        }
    }

    fun loadState(accountId: Long, repo: RepoCandidate) {
        val key = "$accountId|${repo.owner}/${repo.repo}"
        if (!probedStates.add(key)) return
        viewModelScope.launch {
            val starred = repositories.isStarred(accountId, repo.owner, repo.repo)
            val watching = repositories.isWatching(accountId, repo.owner, repo.repo)
            val previous = _actionStates.value[key] ?: RepoActionState()
            _actionStates.value = _actionStates.value + (key to RepoActionState(
                starred = starred ?: previous.starred,
                watching = watching ?: previous.watching,
            ))
        }
    }

    private fun updateActionState(accountId: Long, repo: RepoCandidate, starred: Boolean? = null, watching: Boolean? = null) {
        val key = "$accountId|${repo.owner}/${repo.repo}"
        val previous = _actionStates.value[key] ?: RepoActionState()
        _actionStates.value = _actionStates.value + (key to RepoActionState(
            starred = starred ?: previous.starred,
            watching = watching ?: previous.watching,
        ))
    }

    fun addFavorite(repo: RepoCandidate, accountId: Long?) {
        viewModelScope.launch {
            repositories.addFavoriteFromRepo(repo, accountId)
                .onSuccess { _message.value = "Added ${repo.owner}/${repo.repo} to favorites." }
                .onFailure { _message.value = friendlyMessage(it) }
        }
    }

    fun star(accountId: Long, repo: RepoCandidate, starred: Boolean) {
        action("Star" ) {
            repositories.setStar(accountId, repo.owner, repo.repo, starred)
                .onSuccess {
                    updateActionState(accountId, repo, starred = starred)
                    _message.value = if (starred) "Starred ${repo.owner}/${repo.repo}." else "Unstarred ${repo.owner}/${repo.repo}."
                }
                .onFailure { _message.value = friendlyMessage(it) }
        }
    }

    fun watch(accountId: Long, repo: RepoCandidate, watching: Boolean) {
        action("Watch") {
            repositories.setWatch(accountId, repo.owner, repo.repo, watching)
                .onSuccess {
                    updateActionState(accountId, repo, watching = watching)
                    _message.value = if (watching) "Watching ${repo.owner}/${repo.repo}." else "Stopped watching ${repo.owner}/${repo.repo}."
                }
                .onFailure { _message.value = friendlyMessage(it) }
        }
    }

    fun fork(accountId: Long, repo: RepoCandidate) {
        action("Fork") {
            repositories.forkRepository(accountId, repo.owner, repo.repo)
                .onSuccess { _message.value = "Forked to $it." }
                .onFailure { _message.value = friendlyMessage(it) }
        }
    }

    private fun action(name: String, block: suspend () -> Unit) {
        _loading.value = true
        viewModelScope.launch {
            block()
            lastAccountId?.let { id -> lastSource?.let { source -> if (source != RepoListSource.MOST_VISITED) loadAccount(id, source) } }
            _loading.value = false
        }
    }

    fun createRepository(accountId: Long, owner: String?, name: String, description: String, private: Boolean) {
        viewModelScope.launch {
            _error.value = null
            repositories.createRepository(accountId, owner, name, description, private)
                .onSuccess { repo ->
                    _message.value = "Created ${repo.owner}/${repo.repo}. Add it to favorites to read it."
                    if (lastAccountId != null) loadAccount(accountId, lastSource ?: RepoListSource.MY)
                }
                .onFailure { _error.value = friendlyMessage(it) }
        }
    }

    fun loadUnadopted(accountId: Long) {
        _loading.value = true
        _error.value = null
        viewModelScope.launch {
            repositories.listUnadoptedRepos(accountId)
                .onSuccess { _unadopted.value = it }
                .onFailure {
                    _unadopted.value = emptyList()
                    _error.value = friendlyMessage(it)
                }
            _loading.value = false
        }
    }

    fun adopt(accountId: Long, fullName: String) {
        _loading.value = true
        viewModelScope.launch {
            repositories.adoptRepository(accountId, fullName)
                .onSuccess {
                    _message.value = "Adopted $fullName."
                    loadUnadopted(accountId)
                }
                .onFailure { _error.value = friendlyMessage(it) }
            _loading.value = false
        }
    }

    fun dismissMessage() { _message.value = null }
    fun dismissError() { _error.value = null }
}
