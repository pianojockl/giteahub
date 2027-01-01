@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.offline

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.OfflineSnapshot
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.relativeTime

@Composable
fun OfflineScreen(
    viewModel: OfflineViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    val offlineCount = snapshots.values.count { it.isReady }
    val totalBytes = snapshots.values.filter { it.isReady }.sumOf { it.sizeBytes }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Offline copies", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "summary") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(15.dp)) {
                        Text(
                            text = if (offlineCount == 1) "1 offline copy" else "$offlineCount offline copies",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${FileTypes.formatSize(totalBytes)} used in app-private storage",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "A snapshot downloads the repository's default branch as an archive " +
                                "(up to 200 MB) and extracts it safely (up to 350 MB and 20,000 files). While offline, " +
                                "file browsing, README, Markdown images, source, image previews and cached History work " +
                                "from the snapshot; anything not cached is clearly reported. Refreshing replaces a snapshot " +
                                "only after the new copy has been fully downloaded and extracted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (favorites.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = "No favorites yet",
                        body = "Add a repository first, then download it here for offline reading.",
                    )
                }
            }
            items(favorites, key = { it.id }) { favorite ->
                val snapshot = snapshots[favorite.id]
                OfflineFavoriteCard(
                    favorite = favorite,
                    snapshot = snapshot,
                    onDownload = { viewModel.download(favorite) },
                    onCancel = { viewModel.cancel(favorite) },
                    onRemove = { viewModel.remove(favorite) },
                )
            }
        }
    }
}

@Composable
private fun OfflineFavoriteCard(
    favorite: Favorite,
    snapshot: OfflineSnapshot?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 15.dp, end = 10.dp, top = 12.dp, bottom = 6.dp)) {
            Text(
                text = favorite.owner,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = favorite.repo,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            when {
                snapshot == null -> Text(
                    text = "Not downloaded. Default branch: ${favorite.defaultBranch} · ${FileTypes.formatSize(favorite.sizeKb * 1024)} repository",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                snapshot.downloading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (snapshot.isReady) {
                            "Refreshing offline copy of ${snapshot.ref}…"
                        } else {
                            "Downloading offline copy of ${snapshot.ref}…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                snapshot.isReady -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Offline · ${FileTypes.formatSize(snapshot.sizeBytes)} · ${snapshot.fileCount} files",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = buildString {
                            append("Branch/tag ")
                            append(snapshot.ref)
                            snapshot.commitSha?.takeIf { it.isNotBlank() }?.let { append(" · ${it.take(8)}") }
                            snapshot.commitAt?.let { append(" · committed ${relativeTime(it)}") }
                            snapshot.downloadedAt?.let { append(" · downloaded ${relativeTime(it)}") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (snapshot.error != null) {
                        Text(
                            text = "Refresh failed (previous snapshot kept): ${snapshot.error}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                snapshot.isFailed -> Text(
                    text = "Download failed: ${snapshot.error ?: "unknown error"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                else -> Text(
                    text = "Offline copy pending",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                when {
                    snapshot != null && snapshot.downloading -> {
                        TextButton(onClick = onCancel) { Text("Cancel download") }
                    }
                    snapshot != null && snapshot.isReady -> {
                        TextButton(onClick = onDownload) { Text("Refresh") }
                        TextButton(onClick = onRemove) { Text("Remove") }
                    }
                    else -> {
                        TextButton(onClick = onDownload) {
                            Text(if (snapshot != null) "Retry download" else "Download")
                        }
                        if (snapshot != null) {
                            TextButton(onClick = onRemove) { Text("Clear") }
                        }
                    }
                }
            }
        }
    }
}
