@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.favorites

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.OfflineSnapshot
import org.pianojockl.giteahub.data.model.RepoSortField
import org.pianojockl.giteahub.data.model.SortDirection
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ForgeBadge
import org.pianojockl.giteahub.ui.components.SortMenuButton
import org.pianojockl.giteahub.ui.relativeTime

@Composable
fun FavoritesScreen(
    favorites: List<Favorite>,
    sortField: RepoSortField,
    sortDirection: SortDirection,
    refreshing: Boolean,
    message: String?,
    removed: String?,
    onSortFieldChange: (RepoSortField) -> Unit,
    onSortDirectionChange: (SortDirection) -> Unit,
    onRefreshStale: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (Favorite) -> Unit,
    onRemove: (Favorite) -> Unit,
    onUndoRemove: () -> Unit,
    snapshots: Map<Long, OfflineSnapshot>,
    onDownloadOffline: (Favorite) -> Unit,
    onCancelOffline: (Favorite) -> Unit,
    onRemoveOffline: (Favorite) -> Unit,
    onOpenOffline: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenExplore: () -> Unit,
    onMessageShown: () -> Unit,
    onRemovedShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var query by rememberSaveable { mutableStateOf("") }
    var forgeFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var ownerFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val owners = remember(favorites) {
        favorites.map { it.owner }.distinct().sortedBy { it.lowercase() }
    }
    val filtered = remember(favorites, query, forgeFilter, ownerFilter) {
        val q = query.trim()
        favorites.filter { favorite ->
            (forgeFilter == null || favorite.kind.name == forgeFilter) &&
                (ownerFilter == null || favorite.owner == ownerFilter) &&
                (q.isEmpty() ||
                    favorite.owner.contains(q, ignoreCase = true) ||
                    favorite.repo.contains(q, ignoreCase = true) ||
                    favorite.description.contains(q, ignoreCase = true) ||
                    favorite.lastCommitTitle.orEmpty().contains(q, ignoreCase = true))
        }
    }

    LaunchedEffect(Unit) { onRefreshStale() }
    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }
    LaunchedEffect(removed) {
        removed?.let {
            val result = snackbarHostState.showSnackbar(
                message = "Removed $it from favorites.",
                actionLabel = "Undo",
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) onUndoRemove()
            onRemovedShown()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("GiteaHub", fontWeight = FontWeight.SemiBold)
                        if (favorites.isNotEmpty()) {
                            Text(
                                if (filtered.size != favorites.size) {
                                    "${filtered.size} of ${favorites.size} repositories"
                                } else if (favorites.size == 1) {
                                    "1 repository"
                                } else {
                                    "${favorites.size} repositories"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onOpenDashboard) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Dashboard")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenExplore) {
                        Icon(Icons.Filled.Explore, contentDescription = "Explore repositories")
                    }
                    if (refreshing) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        }
                    } else {
                        IconButton(onClick = onRefresh, enabled = favorites.isNotEmpty()) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh favorites")
                        }
                    }
                    IconButton(onClick = onOpenAccounts) {
                        Icon(Icons.Filled.AccountCircle, contentDescription = "Accounts")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add repository") },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
        Column(Modifier.fillMaxSize()) {
            if (favorites.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SortMenuButton(
                        field = sortField,
                        direction = sortDirection,
                        options = RepoSortField.entries,
                        optionLabel = { it.label },
                        onFieldChange = onSortFieldChange,
                        onDirectionChange = onSortDirectionChange,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onOpenOffline) { Text("Offline copies") }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text("Search favorites") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = forgeFilter == null,
                            onClick = { forgeFilter = null },
                            label = { Text("All forges") },
                        )
                        ForgeKind.entries.forEach { kind ->
                            FilterChip(
                                selected = forgeFilter == kind.name,
                                onClick = { forgeFilter = kind.name },
                                label = { Text(kind.label) },
                            )
                        }
                    }
                    if (owners.size > 1 || ownerFilter != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = ownerFilter == null,
                                onClick = { ownerFilter = null },
                                label = { Text("All owners") },
                            )
                            owners.forEach { owner ->
                                FilterChip(
                                    selected = ownerFilter == owner,
                                    onClick = { ownerFilter = owner },
                                    label = { Text(owner) },
                                )
                            }
                        }
                    }
                }
            }
            if (refreshing) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            }
            if (favorites.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    EmptyState(
                        title = "Your reading list is empty",
                        body = "Add a Gitea or GitHub repository by URL, or import repositories " +
                            "you have starred. Downloaded favorites can be read offline without a connection.",
                        modifier = Modifier.padding(top = 36.dp),
                        icon = {
                            Icon(
                                Icons.Outlined.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(46.dp),
                            )
                        },
                    )
                }
            } else if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    EmptyState(
                        title = "No repositories match",
                        body = "Try a different search or clear the active filters.",
                        modifier = Modifier.padding(top = 24.dp),
                    )
                    TextButton(
                        onClick = {
                            query = ""
                            forgeFilter = null
                            ownerFilter = null
                        },
                    ) { Text("Clear filters") }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.id }) { favorite ->
                        FavoriteCard(
                            favorite = favorite,
                            snapshot = snapshots[favorite.id],
                            onClick = { onOpen(favorite) },
                            onRemove = { onRemove(favorite) },
                            onDownloadOffline = { onDownloadOffline(favorite) },
                            onCancelOffline = { onCancelOffline(favorite) },
                            onRemoveOffline = { onRemoveOffline(favorite) },
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun FavoriteCard(
    favorite: Favorite,
    snapshot: OfflineSnapshot?,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onDownloadOffline: () -> Unit,
    onCancelOffline: () -> Unit,
    onRemoveOffline: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(start = 15.dp, end = 6.dp, top = 12.dp, bottom = 13.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ForgeBadge(favorite.kind)
                        Text(
                            text = favorite.owner,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = favorite.repo,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Repository actions")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        when {
                            snapshot != null && snapshot.downloading -> {
                                DropdownMenuItem(
                                    text = { Text("Cancel offline download") },
                                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onCancelOffline()
                                    },
                                )
                            }
                            snapshot != null && snapshot.isReady -> {
                                DropdownMenuItem(
                                    text = { Text("Refresh offline copy") },
                                    leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onDownloadOffline()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove offline copy") },
                                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onRemoveOffline()
                                    },
                                )
                            }
                            else -> {
                                DropdownMenuItem(
                                    text = {
                                        Text(if (snapshot?.isFailed == true) "Retry offline download" else "Download offline copy")
                                    },
                                    leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onDownloadOffline()
                                    },
                                )
                                if (snapshot != null) {
                                    DropdownMenuItem(
                                        text = { Text("Clear failed download") },
                                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            onRemoveOffline()
                                        },
                                    )
                                }
                            }
                        }
                        DropdownMenuItem(
                            text = { Text("Remove from favorites") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onRemove()
                            },
                        )
                    }
                }
            }

            if (favorite.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = favorite.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }

            Spacer(Modifier.height(9.dp))
            if (favorite.lastCommitTitle != null) {
                Text(
                    text = favorite.lastCommitTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Spacer(Modifier.height(2.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = buildString {
                        append(if (favorite.isApproximate) "~ " else "")
                        append(relativeTime(favorite.sortTimestamp.takeIf { it > 0 }))
                        if (favorite.lastCommitAuthor != null) {
                            append(" · ")
                            append(favorite.lastCommitAuthor)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "★ ${favorite.stars} · Forks ${favorite.forks}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (snapshot != null) {
                Spacer(Modifier.height(5.dp))
                when {
                    snapshot.downloading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (snapshot.isReady) "Refreshing offline copy…" else "Downloading offline copy…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    snapshot.isReady -> Text(
                        text = "Offline · ${FileTypes.formatSize(snapshot.sizeBytes)} · ${snapshot.ref}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    snapshot.isFailed -> Text(
                        text = "Offline download failed: ${snapshot.error ?: "unknown error"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
                if (snapshot.isReady && snapshot.error != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Offline copy kept · refresh failed: ${snapshot.error}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }
            if (favorite.lastError != null) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "Cached info · refresh failed: ${favorite.lastError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )
            } else if (favorite.isApproximate) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "Approximate date from repository metadata; latest commit not fetched",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }
        }
    }
}
