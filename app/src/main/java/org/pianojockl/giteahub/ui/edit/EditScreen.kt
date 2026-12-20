@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.edit

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.edit.DiffLineType
import org.pianojockl.giteahub.data.edit.LocalDiffResult
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.LoadingBox

@Composable
fun EditScreen(
    viewModel: EditViewModel,
    path: String,
    onBack: () -> Unit,
    onCommitted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val committed by viewModel.committed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showBranchDialog by remember { mutableStateOf(false) }

    LaunchedEffect(committed) {
        committed?.let { done ->
            if (done.prError != null) {
                Toast.makeText(
                    context,
                    "Committed to ${done.branch}, but the pull request failed: ${done.prError}",
                    Toast.LENGTH_LONG,
                ).show()
            } else if (done.prUrl != null) {
                Toast.makeText(context, "Pull request created: ${done.prUrl}", Toast.LENGTH_LONG).show()
            }
            onCommitted()
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.persistDraftNow() }
    }
    val leave: () -> Unit = {
        viewModel.persistDraftNow()
        onBack()
    }
    val committing = (state as? EditUiState.Ready)?.committing == true
    BackHandler {
        // Do not cancel an in-flight commit by leaving the screen.
        if (!committing) leave()
    }

    val readyForDialog = state as? EditUiState.Ready
    if (showBranchDialog && readyForDialog != null) {
        val ready = readyForDialog
        AlertDialog(
                onDismissRequest = { showBranchDialog = false },
                title = { Text("Choose branch") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Editing uses the latest file from the selected branch. Each branch has its own local draft; " +
                                "other branches and tags are not modified.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(ready.branches, key = { it }) { branch ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !ready.committing) {
                                            showBranchDialog = false
                                            viewModel.selectBranch(branch)
                                        }
                                        .padding(horizontal = 4.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = branch,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (branch == ready.branch) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (branch == ready.branch) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Current branch",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showBranchDialog = false }) { Text("Close") }
                },
            )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Edit ${FileTypes.name(path)}",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = path,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = leave, enabled = !committing) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back without committing")
                    }
                },
            )
        },
    ) { padding ->
        when (val current = state) {
            EditUiState.Loading -> LoadingBox(
                modifier = Modifier.padding(padding),
                label = "Loading file and branches…",
            )
            is EditUiState.Error -> Column(
                modifier = Modifier.padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ErrorBanner(current.message)
                Button(onClick = viewModel::loadInitial) { Text("Try again") }
            }
            is EditUiState.Ready -> Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { showBranchDialog = true },
                        enabled = !current.committing,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Branch: ${current.branch}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose branch")
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = viewModel::togglePreview,
                        enabled = !current.committing,
                    ) {
                        Text(if (current.preview == null) "Preview diff" else "Hide diff")
                    }
                }

                if (current.remoteChanged) {
                    ErrorBanner(
                        "This file changed on the server since your draft was started. " +
                            "A commit based on the old version will be rejected as a conflict. Review or copy your draft, " +
                            "then tap “Reload latest” to start from the current version.",
                    )
                }
                if (current.error != null) {
                    ErrorBanner(current.error)
                }

                OutlinedTextField(
                    value = current.text,
                    onValueChange = viewModel::onTextChange,
                    label = { Text("File content") },
                    enabled = !current.committing,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 420.dp),
                )

                current.preview?.let { preview -> LocalDiffPreview(preview) }

                OutlinedTextField(
                    value = current.commitMessage,
                    onValueChange = viewModel::setCommitMessage,
                    label = { Text("Commit message") },
                    placeholder = { Text("Describe this change") },
                    enabled = !current.committing,
                    minLines = 1,
                    maxLines = 4,
                    supportingText = {
                        Text(
                            if (current.prMode) {
                                "Used as the commit message on the new branch."
                            } else {
                                "Commits directly to branch “${current.branch}”. Branch protection rules still apply."
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                FilterChip(
                    selected = current.prMode,
                    onClick = viewModel::togglePrMode,
                    enabled = !current.committing,
                    label = { Text("Commit to a new branch and open a pull request") },
                )
                if (current.prMode) {
                    Text(
                        "A new branch is created from “${current.branch}”, the edit is committed there, and a pull " +
                            "request is opened into “${current.branch}”. The base branch is not modified directly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = current.newBranchName,
                        onValueChange = viewModel::setNewBranchName,
                        label = { Text("New branch name") },
                        placeholder = { Text("e.g. giteahub/update-readme") },
                        singleLine = true,
                        enabled = !current.committing,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = current.prTitle,
                        onValueChange = viewModel::setPrTitle,
                        label = { Text("Pull request title (optional)") },
                        placeholder = { Text("Defaults to the commit message") },
                        singleLine = true,
                        enabled = !current.committing,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text(
                    text = "Your changes are saved as a local draft on this device until you commit. " +
                        "Only text/UTF-8 files up to 512 KB can be edited; binary files stay read-only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = viewModel::reloadLatest,
                        enabled = !current.committing && current.hasChanges,
                    ) { Text("Reload latest") }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = viewModel::commit,
                        enabled = !current.committing && current.hasChanges &&
                            current.commitMessage.isNotBlank() && !current.remoteChanged &&
                            (!current.prMode || (current.newBranchName.isNotBlank() &&
                                current.newBranchName.trim() != current.branch)),
                    ) {
                        if (current.committing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (current.prMode) "Opening PR…" else "Committing…")
                        } else {
                            Text(if (current.prMode) "Commit & open PR" else "Commit changes")
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun LocalDiffPreview(diff: LocalDiffResult) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val added = if (dark) Color(0xFFA6E3A1) else Color(0xFF40A02B)
    val removed = if (dark) Color(0xFFF38BA8) else Color(0xFFD20F39)
    val context = MaterialTheme.colorScheme.onSurface
    val annotated: AnnotatedString = remember(diff, added, removed, context) {
        buildAnnotatedString {
            diff.lines.forEachIndexed { index, line ->
                val start = length
                val prefix = when (line.type) {
                    DiffLineType.CONTEXT -> " "
                    DiffLineType.ADDED -> "+"
                    DiffLineType.REMOVED -> "-"
                }
                append(prefix + line.text)
                val style = when (line.type) {
                    DiffLineType.CONTEXT -> SpanStyle(color = context)
                    DiffLineType.ADDED -> SpanStyle(color = added, background = added.copy(alpha = 0.10f))
                    DiffLineType.REMOVED -> SpanStyle(color = removed, background = removed.copy(alpha = 0.10f))
                }
                addStyle(style, start, length)
                if (index != diff.lines.lastIndex) append('\n')
            }
        }
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Local preview",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "+${diff.additions}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = added,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "−${diff.deletions}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = removed,
                )
            }
            Spacer(Modifier.height(6.dp))
            if (diff.lines.isEmpty()) {
                Text(
                    "No changes yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(
                            text = annotated,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Preview shows the changed region with nearest unchanged lines; the committed diff comes from the forge.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
