@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.notifications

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.NotificationsRepository
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.NotificationItem
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.components.openInBrowser
import org.pianojockl.giteahub.ui.relativeTime

data class NotificationsState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val items: List<NotificationItem> = emptyList(),
    val error: String? = null,
    val message: String? = null,
)

class NotificationsViewModel(
    private val repositories: NotificationsRepository,
    accountsFlow: Flow<List<Account>>,
    favoritesFlow: Flow<List<Favorite>> = flowOf(emptyList()),
) : ViewModel() {
    val accounts: StateFlow<List<Account>> = accountsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favorites: StateFlow<List<Favorite>> = favoritesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _state = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = _state.asStateFlow()
    private var loadedAccountId: Long? = null

    fun load(accountId: Long) {
        loadedAccountId = accountId
        _state.value = NotificationsState(loading = true)
        viewModelScope.launch {
            repositories.listNotifications(accountId)
                .onSuccess { _state.value = NotificationsState(loading = false, items = it) }
                .onFailure { _state.value = NotificationsState(loading = false, error = friendlyMessage(it)) }
        }
    }

    fun refresh(accountId: Long) {
        if (_state.value.loading || _state.value.refreshing) return
        loadedAccountId = accountId
        val keep = _state.value
        _state.value = keep.copy(refreshing = true, error = null)
        viewModelScope.launch {
            repositories.listNotifications(accountId)
                .onSuccess { _state.value = NotificationsState(loading = false, items = it) }
                .onFailure { _state.value = _state.value.copy(refreshing = false, error = friendlyMessage(it)) }
        }
    }

    fun retry() {
        loadedAccountId?.let(::load)
    }

    fun markRead(accountId: Long, item: NotificationItem) {
        if (!item.unread) return
        viewModelScope.launch {
            repositories.markNotificationRead(accountId, item.id)
                .onSuccess {
                    _state.value = _state.value.copy(items = _state.value.items.map {
                        if (it.id == item.id) it.copy(unread = false) else it
                    })
                }
                .onFailure { _state.value = _state.value.copy(message = friendlyMessage(it)) }
        }
    }

    fun markAllRead(accountId: Long) {
        viewModelScope.launch {
            repositories.markAllNotificationsRead(accountId)
                .onSuccess {
                    _state.value = _state.value.copy(
                        items = _state.value.items.map { it.copy(unread = false) },
                        message = "All notifications marked read.",
                    )
                }
                .onFailure { _state.value = _state.value.copy(message = friendlyMessage(it)) }
        }
    }

    fun dismissMessage() {
        _state.value = _state.value.copy(message = null)
    }
}

@Composable
fun NotificationsScreen(
    viewModel: NotificationsViewModel,
    onOpenNotification: (Long, String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(accounts) {
        if (selectedAccountId == null || accounts.none { it.id == selectedAccountId }) {
            selectedAccountId = accounts.firstOrNull { it.hasToken }?.id ?: accounts.firstOrNull()?.id
        }
    }
    LaunchedEffect(selectedAccountId) {
        selectedAccountId?.let { viewModel.load(it) }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Notifications", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { selectedAccountId?.let(viewModel::refresh) },
                        enabled = selectedAccountId != null && !state.loading && !state.refreshing,
                    ) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh notifications") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (accounts.isEmpty()) {
                Column(Modifier.padding(16.dp)) {
                    InfoBanner("Add an account under Accounts to read its notifications.")
                }
                return@Column
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                accounts.forEach { account ->
                    FilterChip(
                        selected = selectedAccountId == account.id,
                        onClick = { selectedAccountId = account.id },
                        label = { Text("@${account.username} · ${account.kind.label}") },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = unreadOnly,
                    onClick = { unreadOnly = !unreadOnly },
                    label = { Text("Unread only") },
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${state.items.count { it.unread }} unread",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { selectedAccountId?.let(viewModel::markAllRead) },
                    enabled = state.items.any { it.unread },
                ) { Text("Mark all read") }
            }
            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = { selectedAccountId?.let(viewModel::refresh) },
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                val visible = if (unreadOnly) state.items.filter { it.unread } else state.items
                when {
                    state.loading -> LoadingBox(label = "Loading notifications…")
                    state.error != null && state.items.isEmpty() -> Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.error?.let { ErrorBanner(it) }
                        TextButton(onClick = viewModel::retry) { Text("Try again") }
                    }
                    visible.isEmpty() -> EmptyState(
                        title = if (unreadOnly) "No unread notifications" else "No notifications",
                        body = "You're all caught up.",
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.error?.let { err ->
                            item(key = "refresh-error") { ErrorBanner(err) }
                        }
                        items(visible, key = { it.id }) { item ->
                            val favorite = item.repository?.let { full ->
                                favorites.firstOrNull {
                                    "${it.owner}/${it.repo}".equals(full, ignoreCase = true) &&
                                        (selectedAccountId == null || it.accountId == selectedAccountId || it.accountId == null)
                                }
                            }
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (item.unread) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                ),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedAccountId?.let { viewModel.markRead(it, item) }
                                    if (favorite != null) onOpenNotification(favorite.id, item.htmlUrl)
                                    else if (item.htmlUrl.isNotBlank()) openInBrowser(context, item.htmlUrl)
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(13.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = notificationIcon(item.type),
                                        contentDescription = null,
                                        tint = if (item.unread) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (item.unread) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            buildString {
                                                item.repository?.let { append("$it · ") }
                                                append(item.type)
                                                item.reason?.let { append(" · $it") }
                                                append(" · ${relativeTime(item.updatedAt)}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (favorite != null) {
                                            Text(
                                                "Tap to open ${favorite.owner}/${favorite.repo} in GiteaHub",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    if (item.unread) {
                                        Text(
                                            "unread",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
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

private fun notificationIcon(type: String): ImageVector = when (type.lowercase()) {
    "issue" -> Icons.Filled.Description
    "pull", "pullrequest" -> Icons.Filled.CallSplit
    "commit" -> Icons.Filled.Code
    "release" -> Icons.Filled.Star
    else -> Icons.Filled.Notifications
}
