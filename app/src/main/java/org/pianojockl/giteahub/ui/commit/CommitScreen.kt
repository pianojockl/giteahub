@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.commit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitStatus
import org.pianojockl.giteahub.data.model.CommitFile
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.LinkMenuButton
import org.pianojockl.giteahub.ui.components.LinkMenuCopyItem
import org.pianojockl.giteahub.ui.components.openInBrowser
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.relativeTime

@Composable
fun CommitScreen(
    sha: String,
    state: CommitUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loadedDetail = (state as? CommitUiState.Loaded)?.detail
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = sha.take(8).ifBlank { "Commit" },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            text = "Commit and diff",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (loadedDetail != null) {
                        LinkMenuButton(
                            url = loadedDetail.htmlUrl.takeIf { it.isNotBlank() },
                            copyItems = buildList {
                                if (loadedDetail.htmlUrl.isNotBlank()) {
                                    add(LinkMenuCopyItem("Copy commit URL", loadedDetail.htmlUrl))
                                }
                                add(LinkMenuCopyItem("Copy SHA", loadedDetail.sha))
                            },
                        )
                    }
                },
            )
        },
    ) { padding ->
        when (state) {
            is CommitUiState.Loading -> LoadingBox(
                modifier = Modifier.padding(padding),
                label = "Loading commit and diff…",
            )
            is CommitUiState.Error -> Column(
                modifier = Modifier.padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ErrorBanner(state.message)
                Button(onClick = onRetry) { Text("Try again") }
            }
            is CommitUiState.Loaded -> CommitContent(
                detail = state.detail,
                status = state.status,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun CommitContent(detail: CommitDetail, status: CommitStatus?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val addedColor = if (dark) Color(0xFFA6E3A1) else Color(0xFF40A02B)
    val removedColor = if (dark) Color(0xFFF38BA8) else Color(0xFFD20F39)
    val hunkColor = if (dark) Color(0xFF89B4FA) else Color(0xFF1E66F5)
    val renamedColor = if (dark) Color(0xFFCBA6F7) else Color(0xFF8839EF)
    val contextColor = MaterialTheme.colorScheme.onSurface

    val totalAdditions = remember(detail.files) { detail.files.sumOf { it.additions } }
    val totalDeletions = remember(detail.files) { detail.files.sumOf { it.deletions } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "summary") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(15.dp)) {
                    Text(
                        text = detail.message.trim().ifBlank { detail.title },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = buildString {
                            if (detail.authorName.isNotBlank()) append(detail.authorName)
                            if (detail.authorName.isNotBlank()) append(" · ")
                            append(relativeTime(detail.date.takeIf { it > 0 }))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (detail.files.size == 1) "1 changed file" else "${detail.files.size} changed files",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "+$totalAdditions",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = addedColor,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "−$totalDeletions",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = removedColor,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = detail.sha,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (status != null) {
                        Spacer(Modifier.height(7.dp))
                        Text(
                            text = "Checks: ${status.state}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = when (status.state.lowercase()) {
                                "success" -> addedColor
                                "failure", "error" -> removedColor
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                        status.statuses.take(6).forEach { item ->
                            val url = item.targetUrl
                            Text(
                                text = "· ${item.context}: ${item.state}" + if (item.description.isNotBlank()) " — ${item.description}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (url != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = if (url != null) {
                                    Modifier.clickable { openInBrowser(context, url) }
                                } else Modifier,
                            )
                        }
                    }
                }
            }
        }
        if (detail.files.isEmpty()) {
            item(key = "no-files") {
                EmptyState(
                    title = "No file changes reported",
                    body = "This commit is empty or the forge did not return a diff for it.",
                )
            }
        }
        itemsIndexed(detail.files, key = { index, file -> "$index:${file.filename}" }) { _, file ->
            DiffFileCard(
                file = file,
                addedColor = addedColor,
                removedColor = removedColor,
                hunkColor = hunkColor,
                renamedColor = renamedColor,
                contextColor = contextColor,
            )
        }
    }
}

@Composable
private fun DiffFileCard(
    file: CommitFile,
    addedColor: Color,
    removedColor: Color,
    hunkColor: Color,
    renamedColor: Color,
    contextColor: Color,
) {
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.InsertDriveFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp).padding(top = 1.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = file.filename,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        file.previousFilename?.let { previous ->
                            Text(
                                text = "renamed from $previous",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(status = file.status, addedColor = addedColor, removedColor = removedColor, renamedColor = renamedColor)
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "+${file.additions}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = addedColor,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "−${file.deletions}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = removedColor,
                    )
                    if (file.binary) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "binary",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val patch = file.patch
            if (patch != null) {
                val annotated = remember(patch, addedColor, removedColor, hunkColor, contextColor) {
                    renderPatch(patch, addedColor, removedColor, hunkColor, contextColor)
                }
                val horizontal = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(surfaceHigh)
                        .horizontalScroll(horizontal),
                ) {
                    SelectionContainer {
                        Text(
                            text = annotated,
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
                    text = if (file.binary) {
                        "Binary file — there is no textual diff to display."
                    } else {
                        "No textual hunks for this file (for example an empty file, rename or mode change), " +
                            "or the forge omitted an oversized patch."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(
    status: String,
    addedColor: Color,
    removedColor: Color,
    renamedColor: Color,
) {
    val (label, color) = when (status.lowercase()) {
        "added" -> "added" to addedColor
        "removed", "deleted" -> "removed" to removedColor
        "renamed" -> "renamed" to renamedColor
        "copied" -> "copied" to renamedColor
        "modified", "changed" -> "modified" to MaterialTheme.colorScheme.primary
        else -> status to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        contentColor = color,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}

private fun renderPatch(
    patch: String,
    addedColor: Color,
    removedColor: Color,
    hunkColor: Color,
    contextColor: Color,
): AnnotatedString = buildAnnotatedString {
    val lines = patch.split('\n')
    lines.forEachIndexed { index, line ->
        val start = length
        append(line)
        val style = when {
            line.startsWith("@@") -> SpanStyle(color = hunkColor, fontWeight = FontWeight.Medium)
            line.startsWith("+") -> SpanStyle(color = addedColor, background = addedColor.copy(alpha = 0.10f))
            line.startsWith("-") -> SpanStyle(color = removedColor, background = removedColor.copy(alpha = 0.10f))
            line.startsWith("\\") -> SpanStyle(color = contextColor.copy(alpha = 0.65f))
            else -> SpanStyle(color = contextColor)
        }
        addStyle(style, start, length)
        if (index != lines.lastIndex) append('\n')
    }
}
