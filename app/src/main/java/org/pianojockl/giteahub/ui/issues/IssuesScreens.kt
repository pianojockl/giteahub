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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import org.pianojockl.giteahub.data.IssuesRepository
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.IssueComment
import org.pianojockl.giteahub.data.model.IssueDetail
import org.pianojockl.giteahub.data.model.IssueSummary
import org.pianojockl.giteahub.ui.components.Avatar
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner
import org.pianojockl.giteahub.ui.components.LinkMenuButton
import org.pianojockl.giteahub.ui.components.LinkMenuCopyItem
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.markdown.MarkdownBody
import org.pianojockl.giteahub.ui.relativeTime

data class IssueListState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val issues: List<IssueSummary> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val error: String? = null,
    val canWrite: Boolean = false,
    val creating: Boolean = false,
    val notice: String? = null,
    val noticeIsError: Boolean = false,
)

data class IssueDetailState(
    val loading: Boolean = true,
    val detail: IssueDetail? = null,
    val comments: List<IssueComment> = emptyList(),
    val commentsPage: Int = 1,
    val commentsHasMore: Boolean = false,
    val commentsLoadingMore: Boolean = false,
    val error: String? = null,
    val canWrite: Boolean = false,
    val submitting: Boolean = false,
    val notice: String? = null,
    val noticeIsError: Boolean = false,
)

class IssuesViewModel(private val repositories: IssuesRepository, private val favoriteId: Long) : ViewModel() {
    private val _state = MutableStateFlow(IssueListState())
    val state: StateFlow<IssueListState> = _state.asStateFlow()
    private var current = "open"

    init {
        load("open")
        viewModelScope.launch { _state.value = _state.value.copy(canWrite = repositories.canEdit(favoriteId)) }
    }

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
            val previous = _state.value
            _state.value = IssueListState(loading = true, canWrite = previous.canWrite, notice = previous.notice, noticeIsError = previous.noticeIsError)
        }
        viewModelScope.launch {
            runCatching { repositories.listIssues(favoriteId, filter) }
                .onSuccess {
                    val previous = _state.value
                    _state.value = IssueListState(
                        loading = false,
                        issues = it,
                        page = 1,
                        hasMore = it.size >= PAGE_SIZE,
                        canWrite = previous.canWrite,
                        notice = previous.notice,
                        noticeIsError = previous.noticeIsError,
                    )
                }
                .onFailure {
                    _state.value = _state.value.copy(loading = false, refreshing = false, error = friendlyMessage(it))
                }
        }
    }

    fun loadMore() {
        val currentState = _state.value
        if (currentState.loading || currentState.refreshing || currentState.loadingMore || !currentState.hasMore) return
        val nextPage = currentState.page + 1
        _state.value = currentState.copy(loadingMore = true)
        viewModelScope.launch {
            runCatching { repositories.listIssues(favoriteId, current, nextPage) }
                .onSuccess { more ->
                    val previous = _state.value
                    _state.value = previous.copy(
                        loadingMore = false,
                        issues = previous.issues + more,
                        page = nextPage,
                        hasMore = more.size >= PAGE_SIZE,
                    )
                }
                .onFailure {
                    _state.value = _state.value.copy(loadingMore = false, notice = friendlyMessage(it), noticeIsError = true)
                }
        }
    }

    fun createIssue(title: String, body: String) {
        if (_state.value.creating) return
        _state.value = _state.value.copy(creating = true, notice = null)
        viewModelScope.launch {
            repositories.createIssue(favoriteId, title, body)
                .onSuccess { issue ->
                    _state.value = _state.value.copy(
                        creating = false,
                        notice = "Created issue #${issue.number}.",
                        noticeIsError = false,
                    )
                    load(current)
                }
                .onFailure {
                    _state.value = _state.value.copy(
                        creating = false,
                        notice = friendlyMessage(it),
                        noticeIsError = true,
                    )
                }
        }
    }

    fun dismissNotice() {
        _state.value = _state.value.copy(notice = null)
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

class IssueDetailViewModel(
    private val repositories: IssuesRepository,
    private val favoriteId: Long,
    private val number: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(IssueDetailState())
    val state: StateFlow<IssueDetailState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { _state.value = _state.value.copy(canWrite = repositories.canEdit(favoriteId)) }
    }

    fun load() = fetch(keepNotice = false)

    private fun fetch(keepNotice: Boolean) {
        val previous = _state.value
        _state.value = IssueDetailState(
            loading = true,
            detail = if (keepNotice) previous.detail else null,
            comments = if (keepNotice) previous.comments else emptyList(),
            commentsPage = if (keepNotice) previous.commentsPage else 1,
            commentsHasMore = if (keepNotice) previous.commentsHasMore else false,
            canWrite = previous.canWrite,
            notice = if (keepNotice) previous.notice else null,
            noticeIsError = if (keepNotice) previous.noticeIsError else false,
        )
        viewModelScope.launch {
            runCatching {
                val detail = repositories.getIssue(favoriteId, number)
                val comments = runCatching { repositories.listIssueComments(favoriteId, number, 1) }.getOrDefault(emptyList())
                detail to comments
            }.onSuccess { (detail, comments) ->
                val current = _state.value
                _state.value = IssueDetailState(
                    loading = false,
                    detail = detail,
                    comments = comments,
                    commentsPage = 1,
                    commentsHasMore = comments.size >= COMMENT_PAGE_SIZE,
                    canWrite = current.canWrite,
                    notice = current.notice,
                    noticeIsError = current.noticeIsError,
                )
            }.onFailure {
                _state.value = _state.value.copy(loading = false, error = friendlyMessage(it))
            }
        }
    }

    fun loadMoreComments() {
        val current = _state.value
        if (current.loading || current.commentsLoadingMore || !current.commentsHasMore) return
        val nextPage = current.commentsPage + 1
        _state.value = current.copy(commentsLoadingMore = true)
        viewModelScope.launch {
            runCatching { repositories.listIssueComments(favoriteId, number, nextPage) }
                .onSuccess { more ->
                    val previous = _state.value
                    _state.value = previous.copy(
                        commentsLoadingMore = false,
                        comments = previous.comments + more,
                        commentsPage = nextPage,
                        commentsHasMore = more.size >= COMMENT_PAGE_SIZE,
                    )
                }
                .onFailure {
                    _state.value = _state.value.copy(
                        commentsLoadingMore = false,
                        notice = friendlyMessage(it),
                        noticeIsError = true,
                    )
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
            repositories.setIssueState(favoriteId, number, newState)
                .onSuccess {
                    _state.value = _state.value.copy(
                        submitting = false,
                        notice = if (newState == "closed") "Closed issue #$number." else "Reopened issue #$number.",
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

    private companion object {
        const val COMMENT_PAGE_SIZE = 50
    }
}

@Composable
fun IssuesScreen(viewModel: IssuesViewModel, onOpenIssue: (Long) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("open") }
    var showCreate by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.issues.size, state.hasMore) {
        if (shouldLoadMore && state.hasMore && !state.loadingMore && !state.loading && !state.refreshing) viewModel.loadMore()
    }

    if (showCreate) {
        CreateIssueDialog(
            onDismiss = { showCreate = false },
            onCreate = { title, body ->
                showCreate = false
                viewModel.createIssue(title, body)
            },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (state.canWrite) {
                FloatingActionButton(onClick = { showCreate = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "New issue")
                }
            }
        },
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
            state.notice?.let { notice ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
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
            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                when {
                    state.loading -> LoadingBox(label = "Loading issues…")
                    state.error != null && state.issues.isEmpty() -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.error?.let { ErrorBanner(it) }
                        TextButton(onClick = viewModel::retry) { Text("Try again") }
                    }
                    state.issues.isEmpty() -> EmptyState(title = "No $filter issues", body = "No issues were returned for this repository.")
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.error?.let { err ->
                            item(key = "refresh-error") { ErrorBanner(err) }
                        }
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
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Avatar(issue.authorAvatarUrl, issue.author, size = 18.dp)
                                        Text(
                                            "${issue.state} · ${issue.author} · ${relativeTime(issue.updatedAt.takeIf { it != null && it > 0 })}" +
                                                if (issue.commentCount > 0) " · ${issue.commentCount} comments" else "",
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
                                        Spacer(Modifier.width(8.dp))
                                        Text("Loading more issues…", style = MaterialTheme.typography.labelSmall)
                                    } else {
                                        TextButton(onClick = viewModel::loadMore) { Text("Load more issues") }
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
fun IssueDetailScreen(viewModel: IssueDetailViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail = state.detail
    var comment by remember(detail?.summary?.number) { mutableStateOf("") }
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
            state.loading && detail == null -> LoadingBox(Modifier.padding(padding), "Loading issue…")
            state.error != null && detail == null -> Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.error?.let { ErrorBanner(it) }
                TextButton(onClick = viewModel::load) { Text("Try again") }
            }
            detail == null -> EmptyState(title = "Issue unavailable", body = "No issue details were returned.")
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
                            if (state.canWrite) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        viewModel.setState(if (detail.summary.state.equals("open", true)) "closed" else "open")
                                    },
                                    enabled = !state.submitting,
                                ) {
                                    Text(
                                        when {
                                            state.submitting -> "Updating…"
                                            detail.summary.state.equals("open", true) -> "Close issue"
                                            else -> "Reopen issue"
                                        },
                                    )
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
                if (state.commentsHasMore || state.commentsLoadingMore) {
                    item(key = "more-comments") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (state.commentsLoadingMore) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Loading more comments…", style = MaterialTheme.typography.labelSmall)
                            } else {
                                TextButton(onClick = viewModel::loadMoreComments) { Text("Load more comments") }
                            }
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
                            "Add a write token for this account under Accounts to comment or close/reopen issues.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateIssueDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New issue") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Description (Markdown supported)") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(title.trim(), body.trim()) }, enabled = title.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
