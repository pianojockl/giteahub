package org.pianojockl.giteahub.ui.repo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RefStore
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.VisitStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.DataOrigin
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.FileSort
import org.pianojockl.giteahub.data.model.FileSortField
import org.pianojockl.giteahub.data.model.RefSet
import org.pianojockl.giteahub.data.model.RepositoryDetails
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.SortDirection
import org.pianojockl.giteahub.data.model.sortRepoEntries
import org.pianojockl.giteahub.data.settings.SettingsRepository

data class ReadmeState(
    val loading: Boolean = false,
    val content: String? = null,
    val error: String? = null,
)

class RepoViewModel(
    private val repositories: RepositoryStore,
    private val settings: SettingsRepository,
    private val favoriteId: Long,
    private val visits: VisitStore,
    private val refStore: RefStore,
) : ViewModel() {

    val favorite: StateFlow<Favorite?> = repositories.observeFavorite(favoriteId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sortField: StateFlow<FileSortField> = settings.fileSortField
    val sortDirection: StateFlow<SortDirection> = settings.sortDirection

    private val _currentRef = MutableStateFlow("")
    val currentRef: StateFlow<String> = _currentRef.asStateFlow()

    private val _path = MutableStateFlow("")
    val path: StateFlow<String> = _path.asStateFlow()

    private val _entries = MutableStateFlow<List<RepoEntry>>(emptyList())
    val entries: StateFlow<List<RepoEntry>> = _entries.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _datesLoading = MutableStateFlow(false)
    val datesLoading: StateFlow<Boolean> = _datesLoading.asStateFlow()

    private val _datesError = MutableStateFlow<String?>(null)
    val datesError: StateFlow<String?> = _datesError.asStateFlow()

    private val _tab = MutableStateFlow(0)
    val tab: StateFlow<Int> = _tab.asStateFlow()

    private val _readme = MutableStateFlow(ReadmeState())
    val readme: StateFlow<ReadmeState> = _readme.asStateFlow()

    private val _refs = MutableStateFlow<RefSet?>(null)
    val refs: StateFlow<RefSet?> = _refs.asStateFlow()

    private val _refsLoading = MutableStateFlow(false)
    val refsLoading: StateFlow<Boolean> = _refsLoading.asStateFlow()

    private val _refsError = MutableStateFlow<String?>(null)
    val refsError: StateFlow<String?> = _refsError.asStateFlow()

    private val _commits = MutableStateFlow<List<CommitInfo>>(emptyList())
    val commits: StateFlow<List<CommitInfo>> = _commits.asStateFlow()

    private val _commitsLoading = MutableStateFlow(false)
    val commitsLoading: StateFlow<Boolean> = _commitsLoading.asStateFlow()

    private val _commitsLoadingMore = MutableStateFlow(false)
    val commitsLoadingMore: StateFlow<Boolean> = _commitsLoadingMore.asStateFlow()

    private val _commitsError = MutableStateFlow<String?>(null)
    val commitsError: StateFlow<String?> = _commitsError.asStateFlow()

    private val _hasMoreCommits = MutableStateFlow(false)
    val hasMoreCommits: StateFlow<Boolean> = _hasMoreCommits.asStateFlow()

    private val _treeEntries = MutableStateFlow<List<RepoEntry>>(emptyList())
    val treeEntries: StateFlow<List<RepoEntry>> = _treeEntries.asStateFlow()

    private val _treeLoading = MutableStateFlow(false)
    val treeLoading: StateFlow<Boolean> = _treeLoading.asStateFlow()

    private val _treeError = MutableStateFlow<String?>(null)
    val treeError: StateFlow<String?> = _treeError.asStateFlow()

    private val _treeTruncated = MutableStateFlow(false)
    val treeTruncated: StateFlow<Boolean> = _treeTruncated.asStateFlow()

    private val _canWrite = MutableStateFlow(false)
    val canWrite: StateFlow<Boolean> = _canWrite.asStateFlow()

    private val _repositoryDetails = MutableStateFlow<RepositoryDetails?>(null)
    val repositoryDetails: StateFlow<RepositoryDetails?> = _repositoryDetails.asStateFlow()

    private val _languages = MutableStateFlow<Map<String, Long>>(emptyMap())
    val languages: StateFlow<Map<String, Long>> = _languages.asStateFlow()

    private val _dataOrigin = MutableStateFlow<DataOrigin?>(null)
    val dataOrigin: StateFlow<DataOrigin?> = _dataOrigin.asStateFlow()

    private val _branchBusy = MutableStateFlow(false)
    val branchBusy: StateFlow<Boolean> = _branchBusy.asStateFlow()

    private val _branchError = MutableStateFlow<String?>(null)
    val branchError: StateFlow<String?> = _branchError.asStateFlow()

    private val _branchMessage = MutableStateFlow<String?>(null)
    val branchMessage: StateFlow<String?> = _branchMessage.asStateFlow()

    private var treeRequest = 0
    private var treeLoadedRef: String? = null

    private var dirRequest = 0
    private var readmeRequest = 0
    private var datesRequest = 0
    private var refsRequest = 0
    private var commitsRequest = 0

    private var rawEntries: List<RepoEntry> = emptyList()
    private var entryDates: Map<String, Long> = emptyMap()
    private val dateCache = mutableMapOf<String, Map<String, Long>>()
    private var historyRef: String? = null
    private var commitsPage = 0

    init {
        visits.record(favoriteId)
        viewModelScope.launch { _canWrite.value = repositories.canEdit(favoriteId) }
        viewModelScope.launch {
            runCatching { repositories.getRepositoryDetails(favoriteId) }.onSuccess { _repositoryDetails.value = it }
            runCatching { repositories.getLanguages(favoriteId) }.onSuccess { _languages.value = it }
        }
        viewModelScope.launch {
            val favorite = repositories.favorite(favoriteId)
            if (favorite == null) {
                _error.value = "This favorite no longer exists."
                return@launch
            }
            _currentRef.value = refStore.refFor(favoriteId) ?: favorite.defaultBranch
            loadDirectory("")
            loadReadme()
            if (_tab.value == 2) loadCommits(reset = true)
        }
    }

    fun selectTab(index: Int) {
        _tab.value = index
        if (index == 2 && _currentRef.value.isNotBlank() && historyRef != _currentRef.value) {
            loadCommits(reset = true)
        }
    }

    fun setSortField(field: FileSortField) {
        settings.setFileSortField(field)
        publishEntries()
        if (field == FileSortField.LAST_MODIFIED) ensureDates()
    }

    fun setSortDirection(direction: SortDirection) {
        settings.setSortDirection(direction)
        publishEntries()
    }

    private fun publishEntries() {
        val sort = FileSort(sortField.value, sortDirection.value)
        val dated = rawEntries.map { it.copy(lastModifiedAt = entryDates[it.path]) }
        val dates = if (sort.field == FileSortField.LAST_MODIFIED) entryDates else emptyMap()
        _entries.value = sortRepoEntries(dated, sort, dates)
    }

    fun loadDirectory(path: String, force: Boolean = false, keepCurrent: Boolean = false) {
        val ref = _currentRef.value
        if (ref.isBlank()) return
        // Request counters prevent a slow earlier response from overwriting a newer directory.
        val request = ++dirRequest
        ++datesRequest
        _path.value = path
        if (!keepCurrent) {
            rawEntries = emptyList()
            entryDates = emptyMap()
            _entries.value = emptyList()
        }
        _loading.value = true
        _error.value = null
        _datesLoading.value = false
        _datesError.value = null
        viewModelScope.launch {
            val result = runCatching {
                repositories.listDirectory(favoriteId, path, ref, forceRefresh = force)
            }
            if (request != dirRequest || ref != _currentRef.value) return@launch
            result
                .onSuccess {
                    rawEntries = it
                    _dataOrigin.value = repositories.directoryOrigin(favoriteId, ref, path)
                    _loading.value = false
                    // Keep existing dates sorted while replacement dates are fetched.
                    publishEntries()
                    if (sortField.value == FileSortField.LAST_MODIFIED) ensureDates(force = force)
                }
                .onFailure {
                    _loading.value = false
                    _dataOrigin.value = null
                    _error.value = friendlyMessage(it)
                }
        }
    }

    private fun ensureDates(force: Boolean = false) {
        val ref = _currentRef.value
        val path = _path.value
        if (ref.isBlank() || rawEntries.isEmpty()) return
        val key = "$ref|$path"
        val cached = dateCache[key]
        if (!force && cached != null) {
            entryDates = cached
            _datesLoading.value = false
            _datesError.value = null
            publishEntries()
            return
        }
        val request = ++datesRequest
        val entriesSnapshot = rawEntries
        _datesLoading.value = true
        _datesError.value = null
        // Do not clear entryDates here: the previous sort order and date labels remain
        // visible until the replacement dates have actually been loaded.
        viewModelScope.launch {
            val result = runCatching {
                repositories.entryDates(favoriteId, ref, entriesSnapshot, forceRefresh = force)
            }
            if (request != datesRequest || key != "${_currentRef.value}|${_path.value}") return@launch
            result
                .onSuccess {
                    dateCache[key] = it.dates
                    entryDates = it.dates
                    _datesError.value = it.error
                }
                .onFailure { _datesError.value = friendlyMessage(it) }
            _datesLoading.value = false
            publishEntries()
        }
    }

    /** Returns true if the back press was consumed by moving up one directory. */
    fun goUp(): Boolean {
        val current = _path.value
        if (current.isBlank()) return false
        loadDirectory(current.substringBeforeLast('/', ""))
        return true
    }

    /** Called after a commit made elsewhere (the editor) so directory, README and History are reloaded. */
    fun onRepositoryChanged() {
        dateCache.clear()
        historyRef = null
        treeLoadedRef = null
        // Keep the current list, order and dates visible until replacements arrive.
        loadDirectory(_path.value, force = true, keepCurrent = true)
        loadReadme(force = true)
        loadInfo()
        if (_tab.value == 2) loadCommits(reset = true)
    }

    fun refresh() {
        dateCache.clear()
        historyRef = null
        treeLoadedRef = null
        // Keep the current list, order and dates visible until replacements arrive.
        loadDirectory(_path.value, force = true, keepCurrent = true)
        loadReadme(force = true)
        loadInfo()
        if (_tab.value == 2) loadCommits(reset = true)
    }

    private fun loadInfo() {
        viewModelScope.launch {
            runCatching { repositories.getRepositoryDetails(favoriteId) }.onSuccess { _repositoryDetails.value = it }
        }
        viewModelScope.launch {
            runCatching { repositories.getLanguages(favoriteId) }.onSuccess { _languages.value = it }
        }
    }

    fun loadReadme(force: Boolean = false) {
        val ref = _currentRef.value
        if (ref.isBlank()) return
        val request = ++readmeRequest
        _readme.value = ReadmeState(loading = true)
        viewModelScope.launch {
            val result = runCatching { repositories.findReadme(favoriteId, ref, forceRefresh = force) }
            if (request != readmeRequest || ref != _currentRef.value) return@launch
            result
                .onSuccess { readme ->
                    _readme.value = if (readme == null) {
                        ReadmeState()
                    } else {
                        ReadmeState(content = String(readme.second, Charsets.UTF_8))
                    }
                }
                .onFailure { _readme.value = ReadmeState(error = friendlyMessage(it)) }
        }
    }

    fun loadRefs() {
        if (_currentRef.value.isBlank()) return
        val request = ++refsRequest
        _refsLoading.value = true
        _refsError.value = null
        viewModelScope.launch {
            val result = runCatching { repositories.listRefs(favoriteId) }
            if (request != refsRequest) return@launch
            result
                .onSuccess { _refs.value = it }
                .onFailure { _refsError.value = friendlyMessage(it) }
            _refsLoading.value = false
        }
    }

    fun selectRef(refName: String) {
        if (refName.isBlank() || refName == _currentRef.value) return
        _currentRef.value = refName
        refStore.setRef(favoriteId, refName)
        dateCache.clear()
        entryDates = emptyMap()
        _datesLoading.value = false
        _datesError.value = null
        ++datesRequest
        historyRef = null
        ++treeRequest
        treeLoadedRef = null
        _treeEntries.value = emptyList()
        _treeLoading.value = false
        _treeError.value = null
        _treeTruncated.value = false
        ++commitsRequest
        _commits.value = emptyList()
        _commitsLoading.value = false
        _commitsLoadingMore.value = false
        _hasMoreCommits.value = false
        _commitsError.value = null
        commitsPage = 0
        loadDirectory("")
        loadReadme()
        if (_tab.value == 2) loadCommits(reset = true)
    }

    /** Creates a branch from the favorite's default branch and refreshes the ref picker data. */
    fun createBranch(branchName: String) {
        if (_branchBusy.value) return
        val fromBranch = favorite.value?.defaultBranch ?: return
        viewModelScope.launch {
            _branchBusy.value = true
            _branchError.value = null
            _branchMessage.value = null
            repositories.createBranch(favoriteId, branchName, fromBranch)
                .onSuccess {
                    _branchMessage.value = "Created branch “${branchName.trim()}” from “$fromBranch”."
                    loadRefs()
                }
                .onFailure { _branchError.value = friendlyMessage(it) }
            _branchBusy.value = false
        }
    }

    /** Deletes a branch. If it is the currently viewed revision, switches back to the default branch. */
    fun deleteBranch(branchName: String) {
        if (_branchBusy.value) return
        val defaultBranch = favorite.value?.defaultBranch ?: return
        if (branchName == defaultBranch) {
            _branchError.value = "The default branch cannot be deleted."
            return
        }
        viewModelScope.launch {
            _branchBusy.value = true
            _branchError.value = null
            _branchMessage.value = null
            repositories.deleteBranch(favoriteId, branchName)
                .onSuccess {
                    _branchMessage.value = "Deleted branch “$branchName”."
                    if (_currentRef.value == branchName) {
                        selectRef(defaultBranch)
                    }
                    loadRefs()
                }
                .onFailure { _branchError.value = friendlyMessage(it) }
            _branchBusy.value = false
        }
    }

    fun clearBranchMessage() {
        _branchError.value = null
        _branchMessage.value = null
    }

    /** Loads the recursive file tree for the file finder, cached for 10 minutes. */
    fun loadTree(force: Boolean = false) {
        val ref = _currentRef.value
        if (ref.isBlank()) return
        if (!force && treeLoadedRef == ref && _treeError.value == null) return
        if (_treeLoading.value && !force) return
        val request = ++treeRequest
        _treeLoading.value = true
        _treeError.value = null
        viewModelScope.launch {
            val result = runCatching { repositories.listTree(favoriteId, ref, forceRefresh = force) }
            if (request != treeRequest || ref != _currentRef.value) return@launch
            result
                .onSuccess { listing ->
                    _treeEntries.value = listing.entries.sortedWith(
                        compareBy<RepoEntry> { it.path.count { ch -> ch == '/' } }
                            .thenBy { it.path.lowercase() },
                    )
                    _treeTruncated.value = listing.truncated
                    treeLoadedRef = ref
                }
                .onFailure { _treeError.value = friendlyMessage(it) }
            _treeLoading.value = false
        }
    }

    fun loadCommits(reset: Boolean) {
        val ref = _currentRef.value
        if (ref.isBlank()) return
        if (!reset) return loadMoreCommits()
        val request = ++commitsRequest
        historyRef = null
        commitsPage = 0
        _commits.value = emptyList()
        _commitsLoading.value = true
        _commitsLoadingMore.value = false
        _commitsError.value = null
        _hasMoreCommits.value = false
        viewModelScope.launch {
            val result = runCatching {
                repositories.listCommits(favoriteId, ref, 1, COMMITS_PAGE_SIZE)
            }
            if (request != commitsRequest || ref != _currentRef.value) return@launch
            result
                .onSuccess {
                    _commits.value = it
                    historyRef = ref
                    commitsPage = 1
                    _hasMoreCommits.value = it.size >= COMMITS_PAGE_SIZE
                }
                .onFailure { _commitsError.value = friendlyMessage(it) }
            _commitsLoading.value = false
        }
    }

    private fun loadMoreCommits() {
        val ref = _currentRef.value
        if (ref.isBlank() || _commitsLoading.value || _commitsLoadingMore.value || !_hasMoreCommits.value) return
        val request = commitsRequest
        val nextPage = commitsPage + 1
        _commitsLoadingMore.value = true
        _commitsError.value = null
        viewModelScope.launch {
            val result = runCatching {
                repositories.listCommits(favoriteId, ref, nextPage, COMMITS_PAGE_SIZE)
            }
            if (request != commitsRequest || ref != _currentRef.value) return@launch
            result
                .onSuccess {
                    commitsPage = nextPage
                    _commits.value = _commits.value + it
                    _hasMoreCommits.value = it.size >= COMMITS_PAGE_SIZE
                }
                .onFailure { _commitsError.value = friendlyMessage(it) }
            _commitsLoadingMore.value = false
        }
    }

    companion object {
        const val COMMITS_PAGE_SIZE = 30
    }
}
