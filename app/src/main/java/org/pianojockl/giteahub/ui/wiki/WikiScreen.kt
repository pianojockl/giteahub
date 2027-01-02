@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.wiki

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.WikiPage
import org.pianojockl.giteahub.data.model.WikiPageInfo
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.LinkMenuButton
import org.pianojockl.giteahub.ui.components.LinkMenuCopyItem
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.markdown.MarkdownBody

data class WikiUiState(
    val loading: Boolean = true,
    val pages: List<WikiPageInfo> = emptyList(),
    val error: String? = null,
    val page: WikiPage? = null,
    val pageLoading: Boolean = false,
    val pageError: String? = null,
)

class WikiViewModel(
    private val repositories: RepositoryStore,
    private val favoriteId: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(WikiUiState())
    val state: StateFlow<WikiUiState> = _state.asStateFlow()
    private var currentTitle: String? = null

    init { loadPages() }

    fun loadPages() {
        _state.value = _state.value.copy(loading = true, error = null)
        viewModelScope.launch {
            runCatching { repositories.listWikiPages(favoriteId) }
                .onSuccess { pages ->
                    _state.value = WikiUiState(loading = false, pages = pages)
                }
                .onFailure {
                    _state.value = WikiUiState(loading = false, error = friendlyMessage(it))
                }
        }
    }

    fun openPage(title: String) {
        currentTitle = title
        _state.value = _state.value.copy(pageLoading = true, pageError = null, page = null)
        viewModelScope.launch {
            runCatching { repositories.getWikiPage(favoriteId, title) }
                .onSuccess { _state.value = _state.value.copy(pageLoading = false, page = it) }
                .onFailure { _state.value = _state.value.copy(pageLoading = false, pageError = friendlyMessage(it)) }
        }
    }

    fun retryPage() {
        currentTitle?.let(::openPage)
    }

    fun closePage() {
        currentTitle = null
        _state.value = _state.value.copy(page = null, pageLoading = false, pageError = null)
    }
}

@Composable
fun WikiScreen(
    viewModel: WikiViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val page = state.page
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        page?.title ?: "Wiki",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = { if (page != null) viewModel.closePage() else onBack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (page != null) "Back to wiki pages" else "Back",
                        )
                    }
                },
                actions = {
                    page?.htmlUrl?.takeIf { it.isNotBlank() }?.let { url ->
                        LinkMenuButton(
                            url = url,
                            copyItems = listOf(LinkMenuCopyItem("Copy wiki page URL", url)),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            page != null -> Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.pageError != null) {
                    ErrorBanner(message = state.pageError!!, onRetry = viewModel::retryPage)
                }
                if (page.markdown.isBlank()) {
                    EmptyState(title = "Empty wiki page", body = "This wiki page has no content.")
                } else {
                    MarkdownBody(page.markdown, modifier = Modifier.fillMaxWidth())
                }
            }
            state.pageLoading -> LoadingBox(modifier = Modifier.padding(padding), label = "Loading wiki page…")
            state.pageError != null -> Column(
                modifier = Modifier.padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ErrorBanner(message = state.pageError!!, onRetry = viewModel::retryPage)
                TextButton(onClick = viewModel::closePage) { Text("Back to pages") }
            }
            state.loading -> LoadingBox(modifier = Modifier.padding(padding), label = "Loading wiki pages…")
            state.error != null -> Column(
                modifier = Modifier.padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ErrorBanner(message = state.error!!, onRetry = viewModel::loadPages)
                TextButton(onClick = viewModel::loadPages) { Text("Try again") }
            }
            state.pages.isEmpty() -> EmptyState(
                title = "No wiki pages",
                body = "This Gitea/Forgejo repository has no wiki pages, or the wiki is disabled.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.pages, key = { it.title }) { info ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.openPage(info.title) },
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Filled.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    info.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "Read wiki page",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item(key = "wiki-footer") { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}
