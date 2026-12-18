@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.repo

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.ForgeBadge
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.markdown.MarkdownView
import org.pianojockl.giteahub.ui.relativeTime

@Composable
fun RepoScreen(
    favorite: Favorite?,
    path: String,
    entries: List<RepoEntry>,
    loading: Boolean,
    error: String?,
    tab: Int,
    readme: ReadmeState,
    loadImage: suspend (String) -> FilePayload,
    onLoadDirectory: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
    onOpenFile: (String) -> Unit,
    onGoUp: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = tab == 0 && path.isNotBlank()) { onGoUp() }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = favorite?.let { "${it.owner}/${it.repo}" } ?: "Repository",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (favorite != null) {
                            Text(
                                text = "${favorite.kind.label} · ${favorite.defaultBranch}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = { if (tab == 0 && path.isNotBlank()) onGoUp() else onBack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (tab == 0 && path.isNotBlank()) "Up one directory" else "Back",
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh repository")
                    }
                },
            )
        },
    ) { padding ->
        if (favorite == null) {
            LoadingBox(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "header") {
                RepoHeader(favorite)
            }
            item(key = "tabs") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = tab == 0,
                        onClick = { onSelectTab(0) },
                        label = { Text("Files") },
                    )
                    FilterChip(
                        selected = tab == 1,
                        onClick = { onSelectTab(1) },
                        label = { Text("README") },
                    )
                }
            }
            if (tab == 0) {
                if (path.isNotBlank()) {
                    item(key = "breadcrumb") {
                        Breadcrumbs(favorite, path, onLoadDirectory)
                    }
                }
                if (loading) {
                    item(key = "loading") {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    }
                }
                if (error != null) {
                    item(key = "error") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ErrorBanner(error)
                            TextButton(onClick = onRefresh) { Text("Try again") }
                        }
                    }
                } else if (!loading && entries.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            title = if (path.isBlank()) "This repository is empty" else "This directory is empty",
                            body = "There are no files to show here.",
                        )
                    }
                }
                items(entries, key = { it.path }) { entry ->
                    EntryRow(
                        entry = entry,
                        onClick = {
                            if (entry.isDirectory) onLoadDirectory(entry.path) else onOpenFile(entry.path)
                        },
                    )
                }
            } else {
                item(key = "readme") {
                    ReadmePane(
                        readme = readme,
                        loadImage = loadImage,
                        onOpenFile = onOpenFile,
                        onRetry = onRefresh,
                    )
                }
            }
        }
    }
}

@Composable
private fun RepoHeader(favorite: Favorite) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeBadge(favorite.kind)
                Text(
                    text = favorite.serverUrl.removePrefix("https://").removePrefix("http://"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (favorite.description.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                Text(
                    text = favorite.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(9.dp))
            if (favorite.lastCommitTitle != null) {
                Text(
                    text = favorite.lastCommitTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
            }
            Text(
                text = buildString {
                    if (favorite.isApproximate) append("~ ")
                    append(relativeTime(favorite.sortTimestamp.takeIf { it > 0 }))
                    if (favorite.lastCommitAuthor != null) {
                        append(" · ")
                        append(favorite.lastCommitAuthor)
                    }
                    append(" · branch ")
                    append(favorite.defaultBranch)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (favorite.lastError != null) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "Refresh failed: ${favorite.lastError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun Breadcrumbs(
    favorite: Favorite,
    path: String,
    onLoadDirectory: (String) -> Unit,
) {
    val segments = path.split('/').filter { it.isNotBlank() }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { onLoadDirectory("") }) {
            Text("${favorite.owner}/${favorite.repo}", maxLines = 1)
        }
        var prefix = ""
        segments.forEach { segment ->
            prefix = if (prefix.isEmpty()) segment else "$prefix/$segment"
            val target = prefix
            Text("/", color = MaterialTheme.colorScheme.outline)
            TextButton(onClick = { onLoadDirectory(target) }) {
                Text(segment, maxLines = 1)
            }
        }
    }
}

@Composable
private fun EntryRow(entry: RepoEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = entryIcon(entry),
            contentDescription = null,
            tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.isSubmodule) {
                Text(
                    "Submodule",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!entry.isDirectory && entry.size != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = FileTypes.formatSize(entry.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun entryIcon(entry: RepoEntry): ImageVector = when {
    entry.isDirectory -> Icons.Filled.Folder
    entry.isSubmodule -> Icons.Filled.InsertDriveFile
    FileTypes.isMarkdown(entry.path) -> Icons.Filled.Description
    FileTypes.isImage(entry.path) -> Icons.Filled.Image
    FileTypes.isKnownBinary(entry.path) -> Icons.Filled.InsertDriveFile
    else -> Icons.Filled.Code
}

@Composable
private fun ReadmePane(
    readme: ReadmeState,
    loadImage: suspend (String) -> FilePayload,
    onOpenFile: (String) -> Unit,
    onRetry: () -> Unit,
) {
    when {
        readme.loading -> Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            Spacer(Modifier.width(12.dp))
            Text("Loading README…")
        }
        readme.error != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ErrorBanner(readme.error)
            TextButton(onClick = onRetry) { Text("Try again") }
        }
        readme.content == null -> EmptyState(
            title = "No README found",
            body = "This repository has no README at its root, or it could not be read.",
        )
        else -> Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            MarkdownView(
                markdown = readme.content,
                currentPath = "README.md",
                loadImage = loadImage,
                onOpenInternal = onOpenFile,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
