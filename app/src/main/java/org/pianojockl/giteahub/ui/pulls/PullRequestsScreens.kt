@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.pulls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.CommitFile
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.CommitStatus
import org.pianojockl.giteahub.data.model.IssueComment
import org.pianojockl.giteahub.data.model.PullRequestDetail
import org.pianojockl.giteahub.data.model.PullRequestSummary
import org.pianojockl.giteahub.ui.components.Avatar
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner
import org.pianojockl.giteahub.ui.components.LinkMenuButton
import org.pianojockl.giteahub.ui.components.LinkMenuCopyItem
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.components.openInBrowser
import org.pianojockl.giteahub.ui.markdown.MarkdownBody
import org.pianojockl.giteahub.ui.relativeTime

data class PullRequestListState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val pulls: List<PullRequestSummary> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val error: String? = null,
)

data class PullRequestDetailState(
    val loading: Boolean = true,
    val detail: PullRequestDetail? = null,
    val commits: List<CommitInfo> = emptyList(),
    val files: List<CommitFile> = emptyList(),
    val comments: List<IssueComment> = emptyList(),
    val status: CommitStatus? = null,
    val error: String? = null,
    val canWrite: Boolean = false,
    val submitting: Boolean = false,
    val notice: String? = null,
    val noticeIsError: Boolean = false,
)

class PullRequestsViewModel(private val repositories: RepositoryStore, private val favoriteId: Long) : ViewModel() {
    private val _state = MutableStateFlow(PullRequestListState())
    val state: StateFlow<PullRequestListState> = _state.asStateFlow()
    private var current = "open"

    init { load("open") }

    fun setFilter(filter: String) {
        if (filter == current) return
        current = filter
        load(filter)
    }

    fun retry() = load(current)

    fun refresh() {
        if (_state.value.loading || _state.value.refreshing) return
        load(current, refreshing = _state.value.pulls.isNotEmpty())
    }

    fun loadMore() {
        val currentState = _state.value
        if (currentState.loading || currentState.refreshing || currentState.loadingMore || !currentState.hasMore) return
        val nextPage = currentState.page + 1
        val filter = current
        _state.value = currentState.copy(loadingMore = true)
        viewModelScope.launch {
            runCatching { repositories.listPullRequests(favoriteId, filter, nextPage) }
                .onSuccess { more ->
                    val previous = _state.value
                    _state.value = previous.copy(
                        loadingMore = false,
                        pulls = previous.pulls + more,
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

    private fun load(filter: String, refreshing: Boolean = false) {
        if (refreshing) {
            _state.value = _state.value.copy(refreshing = true, error = null)
        } else {
            _state.value = PullRequestListState(loading = true)
        }
        viewModelScope.launch {
            runCatching { repositories.listPullRequests(favoriteId, filter) }
                .onSuccess {
                    _state.value = PullRequestListState(
                        loading = false,
                        pulls = it,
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

class PullRequestDetailViewModel(
    private val repositories: RepositoryStore,
    private val favoriteId: Long,
    private val number: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(PullRequestDetailState())
    val state: StateFlow<PullRequestDetailState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { _state.value = _state.value.copy(canWrite = repositories.canEdit(favoriteId)) }
    }

    fun load() = fetch(keepNotice = false)

    private fun fetch(keepNotice: Boolean) {
        val previous = _state.value
        _state.value = PullRequestDetailState(
            loading = true,
            detail = if (keepNotice) previous.detail else null,
            commits = if (keepNotice) previous.commits else emptyList(),
            files = if (keepNotice) previous.files else emptyList(),
            comments = if (keepNotice) previous.comments else emptyList(),
            status = if (keepNotice) previous.status else null,
            canWrite = previous.canWrite,
            notice = if (keepNotice) previous.notice else null,
            noticeIsError = if (keepNotice) previous.noticeIsError else false,
        )
        viewModelScope.launch {
            runCatching {
                val detail = repositories.getPullRequest(favoriteId, number)
                val commits = runCatching { repositories.listPullRequestCommits(favoriteId, number) }.getOrDefault(emptyList())
                val files = runCatching { repositories.getPullRequestDiff(favoriteId, number) }.getOrDefault(emptyList())
                val comments = runCatching { repositories.listIssueComments(favoriteId, number) }.getOrDefault(emptyList())
                val status = runCatching {
                    detail.headSha.takeIf { it.isNotBlank() }?.let { repositories.getCommitStatus(favoriteId, it) }
                }.getOrNull()
                detail to Triple(commits, files, comments) to status
            }.onSuccess { (bundle, status) ->
                val (detail, extras) = bundle
                val (commits, files, comments) = extras
                val current = _state.value
                _state.value = PullRequestDetailState(
                    loading = false,
                    detail = detail,
                    commits = commits,
                    files = files,
                    comments = comments,
                    status = status,
                    canWrite = current.canWrite,
                    notice = current.notice,
                    noticeIsError = current.noticeIsError,
                )
            }.onFailure {
                _state.value = _state.value.copy(loading = false, error = friendlyMessage(it))
            }
        }
    }

    fun addComment(body: String) {
        if (_state.value.submitting || body.isBlank()) return
        _state.value = _state.value.copy(submitting = true, notice = null)
        viewModelScope.launch {
            repositories.addIssueComment(favoriteId, number, body)
                .onSuccess {
                    _state.value = _state.value.copy(
                        submitting = false,
                        notice = "Comment posted.",
                        noticeIsError = false,
                    )
                    fetch(keepNotice = true)
                }
                .onFailure {
                    _state.value = _state.value.copy(
                        submitting = false,
                        notice = friendlyMessage(it),
                        noticeIsError = true,
                    )
                }
        }
    }

    fun setState(newState: String) {
        if (_state.value.submitting) return
        _state.value = _state.value.copy(submitting = true, notice = null)
        viewModelScope.launch {
            repositories.setPullRequestState(favoriteId, number, newState)
                .onSuccess {
                    _state.value = _state.value.copy(
                        submitting = false,
                        notice = if (newState == "closed") "Closed pull request #$number." else "Reopened pull request #$number.",
                        noticeIsError = false,
                    )
                    fetch(keepNotice = true)
                }
                .onFailure {
                    _state.value = _state.value.copy(
                        submitting = false,
                        notice = friendlyMessage(it),
                        noticeIsError = true,
                    )
                }
        }
    }

    fun merge(method: String, message: String) {
        if (_state.value.submitting) return
        _state.value = _state.value.copy(submitting = true, notice = null)
        viewModelScope.launch {
            repositories.mergePullRequest(favoriteId, number, method, message)
                .onSuccess {
                    _state.value = _state.value.copy(
                        submitting = false,
                        notice = "Merged pull request #$number ($method).",
                        noticeIsError = false,
                    )
                    fetch(keepNotice = true)
                }
                .onFailure {
                    _state.value = _state.value.copy(
                        submitting = false,
                        notice = friendlyMessage(it),
                        noticeIsError = true,
                    )
                }
        }
    }

    fun dismissNotice() {
        _state.value = _state.value.copy(notice = null)
    }
}

@Composable
fun PullRequestsScreen(viewModel: PullRequestsViewModel, onOpenPull: (Long) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("open") }
    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.pulls.size, state.hasMore) {
        if (shouldLoadMore && state.hasMore && !state.loadingMore && !state.loading && !state.refreshing) viewModel.loadMore()
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Pull requests", fontWeight = FontWeight.SemiBold) },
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
                    state.loading -> LoadingBox(label = "Loading pull requests…")
                    state.error != null -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.error?.let { ErrorBanner(it) }
                        TextButton(onClick = viewModel::retry) { Text("Try again") }
                    }
                    state.pulls.isEmpty() -> EmptyState(title = "No $filter pull requests", body = "No pull requests were returned for this repository.")
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.pulls, key = { it.number }) { pull ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth().clickable { onOpenPull(pull.number) },
                            ) {
                                Column(Modifier.padding(13.dp)) {
                                    Text(
                                        "#${pull.number} ${pull.title}" + if (pull.isDraft) " (draft)" else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Avatar(pull.authorAvatarUrl, pull.author, size = 18.dp)
                                        Text(
                                            buildString {
                                                append(pull.state)
                                                if (pull.headRef.isNotBlank() && pull.baseRef.isNotBlank()) append(" · ${pull.headRef} → ${pull.baseRef}")
                                                append(" · ${pull.author}")
                                                append(" · ${relativeTime(pull.updatedAt)}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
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
                                        Spacer(Modifier.size(8.dp))
                                        Text("Loading more pull requests…", style = MaterialTheme.typography.labelSmall)
                                    } else {
                                        TextButton(onClick = viewModel::loadMore) { Text("Load more pull requests") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PullRequestDetailScreen(
    viewModel: PullRequestDetailViewModel,
    onOpenCommit: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail = state.detail
    var comment by remember(detail?.summary?.number) { mutableStateOf("") }
    var showMerge by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val added = if (dark) Color(0xFFA6E3A1) else Color(0xFF40A02B)
    val removed = if (dark) Color(0xFFF38BA8) else Color(0xFFD20F39)
    val hunk = if (dark) Color(0xFF89B4FA) else Color(0xFF1E66F5)
    val context = MaterialTheme.colorScheme.onSurface

    if (showMerge && detail != null) {
        MergeDialog(
            number = detail.summary.number,
            onDismiss = { showMerge = false },
            onMerge = { method, message ->
                showMerge = false
                viewModel.merge(method, message)
            },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(detail?.let { "PR #${it.summary.number}" } ?: "Pull request", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                actions = {
                    detail?.let {
                        LinkMenuButton(
                            url = it.summary.htmlUrl.takeIf { u -> u.isNotBlank() },
                            copyItems = if (it.summary.htmlUrl.isNotBlank()) listOf(LinkMenuCopyItem("Copy PR URL", it.summary.htmlUrl)) else emptyList(),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading && detail == null -> LoadingBox(Modifier.padding(padding), "Loading pull request…")
            state.error != null && detail == null -> Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.error?.let { ErrorBanner(it) }
                TextButton(onClick = viewModel::load) { Text("Try again") }
            }
            detail == null -> EmptyState(title = "Pull request unavailable", body = "No pull request details were returned.")
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.notice?.let { notice ->
                    item(key = "notice") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.noticeIsError) {
                                ErrorBanner(notice, modifier = Modifier.weight(1f))
                            } else {
                                InfoBanner(notice, modifier = Modifier.weight(1f))
                            }
                            TextButton(onClick = viewModel::dismissNotice) { Text("Dismiss") }
                        }
                    }
                }
                item(key = "summary") {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(15.dp)) {
                            Text(detail.summary.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Avatar(detail.summary.authorAvatarUrl, detail.summary.author, size = 24.dp)
                                Text(
                                    buildString {
                                        append(if (detail.merged) "merged" else detail.summary.state)
                                        if (detail.summary.isDraft) append(" · draft")
                                        detail.mergeable?.let { append(if (it) " · mergeable" else " · not mergeable") }
                                        append(" · ${detail.summary.author}")
                                        append(" · ${detail.summary.headRef} → ${detail.summary.baseRef}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Commits ${detail.commitsCount} · Files ${detail.changedFiles} · +${detail.additions} −${detail.deletions}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (detail.body.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                MarkdownBody(detail.body, modifier = Modifier.fillMaxWidth())
                            }
                            state.status?.let { status ->
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Checks: ${status.state}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = when (status.state.lowercase()) {
                                        "success" -> added
                                        "failure", "error" -> removed
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                )
                                status.statuses.take(6).forEach { item ->
                                    val url = item.targetUrl
                                    Text(
                                        "· ${item.context}: ${item.state}" + if (item.description.isNotBlank()) " — ${item.description}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (url != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = if (url != null) Modifier.clickable { openInBrowser(context, url) } else Modifier,
                                    )
                                }
                            }
                            if (state.canWrite) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val isOpen = detail.summary.state.equals("open", true)
                                    OutlinedButton(
                                        onClick = { viewModel.setState(if (isOpen) "closed" else "open") },
                                        enabled = !state.submitting,
                                    ) {
                                        Text(if (isOpen) "Close pull request" else "Reopen pull request")
                                    }
                                    if (isOpen && !detail.merged) {
                                        Button(
                                            onClick = { showMerge = true },
                                            enabled = !state.submitting && detail.mergeable != false,
                                        ) { Text("Merge…") }
                                    }
                                    if (state.submitting) {
                                        Text("Updating…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else if (isOpen && detail.mergeable == false) {
                                        Text("Not mergeable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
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
                items(state.comments) { commentItem ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(13.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Avatar(commentItem.authorAvatarUrl, commentItem.author, size = 22.dp)
                                Text(
                                    "${commentItem.author}" + (commentItem.createdAt?.let { " · ${relativeTime(it)}" } ?: ""),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            MarkdownBody(commentItem.body, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                item(key = "comment-composer") {
                    if (state.canWrite) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = comment,
                                    onValueChange = { comment = it },
                                    label = { Text("Write a comment (Markdown supported)") },
                                    enabled = !state.submitting,
                                    minLines = 2,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (state.submitting) "Posting…" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            val text = comment
                                            comment = ""
                                            viewModel.addComment(text)
                                        },
                                        enabled = !state.submitting && comment.isNotBlank(),
                                    ) { Text("Post comment") }
                                }
                            }
                        }
                    } else {
                        Text(
                            "Add a write token for this account under Accounts to comment, close, reopen or merge pull requests.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item(key = "commits-header") {
                    Text("Commits (${state.commits.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                items(state.commits, key = { "pc-${it.sha}" }) { commit ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth().clickable { onOpenCommit(commit.sha) },
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(commit.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${commit.authorName} · ${relativeTime(commit.date)} · ${commit.sha.take(8)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item(key = "files-header") {
                    Text("Files changed (${state.files.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (state.files.isEmpty()) {
                    item(key = "no-diff") { Text("No diff was returned for this pull request.", style = MaterialTheme.typography.bodySmall) }
                }
                items(state.files, key = { "pf-${it.filename}" }) { file ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(file.filename, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                file.previousFilename?.let { Text("renamed from $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Text("${file.status} · +${file.additions} −${file.deletions}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val patch = file.patch
                            if (patch != null) {
                                val lines = remember(patch) { patch.split('\n') }
                                val annotated = remember(lines, added, removed, hunk, context) {
                                    buildAnnotatedString {
                                        lines.forEachIndexed { index, line ->
                                            val start = length
                                            append(line)
                                            val style = when {
                                                line.startsWith("@@") -> SpanStyle(color = hunk, fontWeight = FontWeight.Medium)
                                                line.startsWith("+") -> SpanStyle(color = added, background = added.copy(alpha = 0.10f))
                                                line.startsWith("-") -> SpanStyle(color = removed, background = removed.copy(alpha = 0.10f))
                                                else -> SpanStyle(color = context)
                                            }
                                            addStyle(style, start, length)
                                            if (index != lines.lastIndex) append('\n')
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).horizontalScroll(rememberScrollState())) {
                                    SelectionContainer {
                                        Text(
                                            annotated,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            lineHeight = 19.sp,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    if (file.binary) "Binary file — no textual diff." else "No textual diff available (rename/mode-only or oversized patch).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp),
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
private fun MergeDialog(
    number: Long,
    onDismiss: () -> Unit,
    onMerge: (String, String) -> Unit,
) {
    var method by remember { mutableStateOf("merge") }
    var message by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge pull request #$number?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Choose a merge method:", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("merge" to "Merge", "squash" to "Squash", "rebase" to "Rebase").forEach { (value, label) ->
                        FilterChip(
                            selected = method == value,
                            onClick = { method = value },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Optional merge message") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onMerge(method, message) }) { Text("Merge $method") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
