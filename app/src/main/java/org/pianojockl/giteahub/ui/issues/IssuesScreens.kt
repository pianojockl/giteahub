@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.issues

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import org.pianojockl.giteahub.data.model.IssueComment
import org.pianojockl.giteahub.data.model.IssueDetail
import org.pianojockl.giteahub.data.model.IssueSummary
import org.pianojockl.giteahub.ui.components.Avatar
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.LinkMenuButton
import org.pianojockl.giteahub.ui.components.LinkMenuCopyItem
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.markdown.MarkdownBody
import org.pianojockl.giteahub.ui.relativeTime

data class IssueListState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val issues: List<IssueSummary> = emptyList(),
    val error: String? = null,
)
data class IssueDetailState(
    val loading: Boolean = true,
    val detail: IssueDetail? = null,
    val comments: List<IssueComment> = emptyList(),
    val error: String? = null,
)

class IssuesViewModel(private val repositories: RepositoryStore, private val favoriteId: Long) : ViewModel() {
    private val _state = MutableStateFlow(IssueListState())
    val state: StateFlow<IssueListState> = _state.asStateFlow()
    private var current = "open"
    init { load("open") }
    fun setFilter(stateName: String) {
        if (stateName == current) return
        current = stateName
        load(stateName)
    }
    fun retry() = load(current)
    fun refresh() {
        if (_state.value.loading || _state.value.refreshing) return
        load(current, refreshing = _state.value.issues.isNotEmpty())
    }
    private fun load(filter: String, refreshing: Boolean = false) {
        if (refreshing) {
            _state.value = _state.value.copy(refreshing = true, error = null)
        } else {
            _state.value = IssueListState(loading = true)
        }
        viewModelScope.launch {
            runCatching { repositories.listIssues(favoriteId, filter) }
                .onSuccess { _state.value = IssueListState(loading = false, issues = it) }
                .onFailure {
                    _state.value = _state.value.copy(loading = false, refreshing = false, error = friendlyMessage(it))
                }
        }
    }
}

class IssueDetailViewModel(
    private val repositories: RepositoryStore, private val favoriteId: Long, private val number: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(IssueDetailState())
    val state: StateFlow<IssueDetailState> = _state.asStateFlow()
    init { load() }
    fun load() {
        _state.value = IssueDetailState(loading = true)
        viewModelScope.launch {
            runCatching {
                val detail = repositories.getIssue(favoriteId, number)
                val comments = runCatching { repositories.listIssueComments(favoriteId, number) }.getOrDefault(emptyList())
                detail to comments
            }.onSuccess { (detail, comments) ->
                _state.value = IssueDetailState(loading = false, detail = detail, comments = comments)
            }.onFailure { _state.value = IssueDetailState(loading = false, error = friendlyMessage(it)) }
        }
    }
}

@Composable
fun IssuesScreen(viewModel: IssuesViewModel, onOpenIssue: (Long) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("open") }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Issues", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("open", "closed", "all").forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option; viewModel.setFilter(option) },
                        label = { Text(option.replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
            when {
                state.loading -> LoadingBox(label = "Loading issues…")
                state.error != null -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.error?.let { ErrorBanner(it) }
                    TextButton(onClick = viewModel::retry) { Text("Try again") }
                }
                state.issues.isEmpty() -> EmptyState(title = "No ${filter} issues", body = "No issues were returned for this repository.")
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.issues, key = { it.number }) { issue ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth().clickable { onOpenIssue(issue.number) },
                        ) {
                            Column(Modifier.padding(13.dp)) {
                                Text(
                                    "#${issue.number} ${issue.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${issue.state} · ${issue.author} · ${relativeTime(issue.updatedAt.takeIf { it != null && it > 0 })}" +
                                        if (issue.commentCount > 0) " · ${issue.commentCount} comments" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (state.issues.size >= 30) {
                        item(key = "truncated") {
                            Text(
                                "Showing the first ${state.issues.size} issues — more may exist. Open the forge for the complete list.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
fun IssueDetailScreen(viewModel: IssueDetailViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail = state.detail
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(detail?.let { "#${it.summary.number}" } ?: "Issue", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                actions = {
                    detail?.let {
                        LinkMenuButton(
                            url = it.summary.htmlUrl.takeIf { u -> u.isNotBlank() },
                            copyItems = if (it.summary.htmlUrl.isNotBlank()) listOf(LinkMenuCopyItem("Copy issue URL", it.summary.htmlUrl)) else emptyList(),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> LoadingBox(Modifier.padding(padding), "Loading issue…")
            state.error != null -> Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.error?.let { ErrorBanner(it) }
                TextButton(onClick = viewModel::load) { Text("Try again") }
            }
            detail == null -> EmptyState(title = "Issue unavailable", body = "No issue details were returned.")
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "issue") {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(15.dp)) {
                            Text(detail.summary.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Avatar(detail.summary.authorAvatarUrl, detail.summary.author, size = 24.dp)
                                Text(
                                    "${detail.summary.state} · ${detail.summary.author}" +
                                        (detail.createdAt?.let { " · opened ${relativeTime(it)}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (detail.labels.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text("Labels: ${detail.labels.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (detail.body.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                MarkdownBody(detail.body, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                item(key = "comments-header") {
                    Text("Comments (${state.comments.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (state.comments.isEmpty()) {
                    item(key = "no-comments") { Text("No comments.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                items(state.comments) { comment ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(13.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Avatar(comment.authorAvatarUrl, comment.author, size = 22.dp)
                                Text(
                                    "${comment.author}" + (comment.createdAt?.let { " · ${relativeTime(it)}" } ?: ""),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            MarkdownBody(comment.body, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}
