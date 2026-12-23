@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.releases

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.ReleaseAsset
import org.pianojockl.giteahub.data.model.ReleaseInfo
import org.pianojockl.giteahub.ui.components.Avatar
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.markdown.MarkdownBody
import org.pianojockl.giteahub.ui.components.openInBrowser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.ui.relativeTime
import java.io.OutputStream

data class ReleasesUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val releases: List<ReleaseInfo> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val error: String? = null,
)

class ReleasesViewModel(private val repositories: RepositoryStore, private val favoriteId: Long) : ViewModel() {
    private val _state = MutableStateFlow(ReleasesUiState())
    val state: StateFlow<ReleasesUiState> = _state.asStateFlow()
    init { load() }
    fun refresh() {
        if (_state.value.loading || _state.value.refreshing) return
        load(refreshing = _state.value.releases.isNotEmpty())
    }
    fun loadMore() {
        val current = _state.value
        if (current.loading || current.refreshing || current.loadingMore || !current.hasMore) return
        val nextPage = current.page + 1
        _state.value = current.copy(loadingMore = true)
        viewModelScope.launch {
            runCatching { repositories.listReleases(favoriteId, nextPage) }
                .onSuccess { more ->
                    val previous = _state.value
                    _state.value = previous.copy(
                        loadingMore = false,
                        releases = previous.releases + more,
                        page = nextPage,
                        hasMore = more.size >= PAGE_SIZE,
                    )
                }
                .onFailure { _state.value = _state.value.copy(loadingMore = false, error = friendlyMessage(it)) }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }

    fun load(refreshing: Boolean = false) {
        if (refreshing) {
            _state.value = _state.value.copy(refreshing = true, error = null)
        } else {
            _state.value = ReleasesUiState(loading = true)
        }
        viewModelScope.launch {
            runCatching { repositories.listReleases(favoriteId) }
                .onSuccess {
                    _state.value = ReleasesUiState(
                        loading = false,
                        releases = it,
                        page = 1,
                        hasMore = it.size >= PAGE_SIZE,
                    )
                }
                .onFailure {
                    _state.value = _state.value.copy(loading = false, refreshing = false, error = friendlyMessage(it))
                }
        }
    }
}

@Composable
fun ReleasesScreen(
    viewModel: ReleasesViewModel,
    saveAsset: suspend (ReleaseAsset, OutputStream) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingAsset by remember { mutableStateOf<ReleaseAsset?>(null) }
    val saveAssetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val asset = pendingAsset
        pendingAsset = null
        if (uri != null && asset != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val out = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open the chosen file.")
                        out.use { saveAsset(asset, it) }
                    }
                }
                snackbarHostState.showSnackbar(
                    result.fold(
                        { "Saved ${asset.name}." },
                        { "Could not save ${asset.name}: ${it.message ?: "unknown error"}" },
                    ),
                )
            }
        }
    }
    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.releases.size, state.hasMore) {
        if (shouldLoadMore && state.hasMore && !state.loadingMore && !state.loading && !state.refreshing) viewModel.loadMore()
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Releases", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
        when {
            state.loading -> LoadingBox(Modifier.padding(padding), "Loading releases…")
            state.error != null && state.releases.isEmpty() -> Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.error?.let { ErrorBanner(it) }
                TextButton(onClick = viewModel::load) { Text("Try again") }
            }
            state.releases.isEmpty() -> EmptyState(
                title = "No releases found",
                body = "This repository has no published releases (or the forge API returned none).",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.error?.let { err ->
                    item(key = "refresh-error") { ErrorBanner(err) }
                }
                items(state.releases, key = { it.id }) { release ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    release.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                if (release.isDraft) Text("draft", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                if (release.isPrerelease) Text("pre-release", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (release.author.isNotBlank()) {
                                    Avatar(release.authorAvatarUrl, release.author, size = 18.dp)
                                }
                                Text(
                                    buildString {
                                        append(release.tagName)
                                        if (release.author.isNotBlank()) append(" · ${release.author}")
                                        release.publishedAt?.let { append(" · ${relativeTime(it)}") }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (release.body.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                MarkdownBody(release.body, modifier = Modifier.fillMaxWidth())
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                                release.htmlUrl.takeIf { it.isNotBlank() }?.let { url ->
                                    TextButton(onClick = { openInBrowser(context, url) }) { Text("Release page") }
                                }
                                release.sourceZipUrl?.let { url ->
                                    TextButton(onClick = { openInBrowser(context, url) }) { Text("Source ZIP") }
                                }
                                release.sourceTarUrl?.let { url ->
                                    TextButton(onClick = { openInBrowser(context, url) }) { Text("Source TAR.GZ") }
                                }
                            }
                            release.assets.forEach { asset ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(asset.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    Text(FileTypes.formatSize(asset.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (asset.apiUrl != null || asset.downloadUrl != null) {
                                        TextButton(onClick = {
                                            pendingAsset = asset
                                            saveAssetLauncher.launch(asset.name.ifBlank { "asset-${asset.id}" })
                                        }) { Text("Save") }
                                    }
                                }
                            }
                        }
                    }
                }
                if (state.hasMore || state.loadingMore) {
                    item(key = "load-more") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (state.loadingMore) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Loading more releases…", style = MaterialTheme.typography.labelSmall)
                            } else {
                                TextButton(onClick = viewModel::loadMore) { Text("Load more releases") }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
