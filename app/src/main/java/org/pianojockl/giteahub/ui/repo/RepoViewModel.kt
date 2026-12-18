package org.pianojockl.giteahub.ui.repo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.RepoEntry

data class ReadmeState(
    val loading: Boolean = false,
    val content: String? = null,
    val error: String? = null,
)

class RepoViewModel(
    private val repositories: RepositoryStore,
    private val favoriteId: Long,
) : ViewModel() {

    val favorite: StateFlow<Favorite?> = repositories.observeFavorite(favoriteId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _path = MutableStateFlow("")
    val path: StateFlow<String> = _path.asStateFlow()

    private val _entries = MutableStateFlow<List<RepoEntry>>(emptyList())
    val entries: StateFlow<List<RepoEntry>> = _entries.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _tab = MutableStateFlow(0)
    val tab: StateFlow<Int> = _tab.asStateFlow()

    private val _readme = MutableStateFlow(ReadmeState())
    val readme: StateFlow<ReadmeState> = _readme.asStateFlow()

    private var dirJob: Job? = null
    private var readmeJob: Job? = null

    init {
        loadDirectory("")
        loadReadme()
    }

    fun selectTab(index: Int) {
        _tab.value = index
    }

    fun loadDirectory(path: String) {
        dirJob?.cancel()
        _path.value = path
        _loading.value = true
        _error.value = null
        dirJob = viewModelScope.launch {
            runCatching { repositories.listDirectory(favoriteId, path) }
                .onSuccess {
                    _entries.value = it
                    _error.value = null
                }
                .onFailure {
                    _entries.value = emptyList()
                    _error.value = friendlyMessage(it)
                }
            _loading.value = false
        }
    }

    /** Returns true if the back press was consumed by moving up one directory. */
    fun goUp(): Boolean {
        val current = _path.value
        if (current.isBlank()) return false
        loadDirectory(current.substringBeforeLast('/', ""))
        return true
    }

    fun openEntry(entry: RepoEntry) {
        if (entry.isDirectory) {
            loadDirectory(entry.path)
        } else if (entry.isSubmodule) {
            _error.value = "Submodules cannot be browsed directly in GiteaHub."
        }
    }

    fun refresh() {
        loadDirectory(_path.value)
        loadReadme()
    }

    fun loadReadme() {
        readmeJob?.cancel()
        _readme.value = ReadmeState(loading = true)
        readmeJob = viewModelScope.launch {
            runCatching { repositories.findReadme(favoriteId) }
                .onSuccess { result ->
                    _readme.value = if (result == null) {
                        ReadmeState()
                    } else {
                        ReadmeState(content = String(result.second, Charsets.UTF_8))
                    }
                }
                .onFailure { _readme.value = ReadmeState(error = friendlyMessage(it)) }
        }
    }
}
