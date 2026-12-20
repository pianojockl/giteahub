@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.edit

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.forge.AuthoringLimits
import org.pianojockl.giteahub.data.forge.EditLimits
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.LoadingBox
import java.io.ByteArrayOutputStream

/** Create a new text file or upload a binary file (up to 2 MB) on a chosen branch. */
@Composable
fun CreateFileScreen(
    viewModel: CreateFileViewModel,
    onBack: () -> Unit,
    onCommitted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val committed by viewModel.committed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(committed) {
        if (committed != null) onCommitted()
    }
    val committing = (state as? CreateFileUiState.Ready)?.committing == true
    BackHandler { if (!committing) onBack() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching { readPickedFile(context, uri, AuthoringLimits.MAX_UPLOAD_BYTES) }
                result
                    .onSuccess { (name, bytes) -> viewModel.setUploadFile(name, bytes) }
                    .onFailure { viewModel.setError(friendlyMessage(it)) }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = (state as? CreateFileUiState.Ready)?.mode?.let {
                            if (it == CreateMode.UPLOAD) "Upload file" else "New text file"
                        } ?: "New file",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !committing) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        when (val current = state) {
            CreateFileUiState.Loading -> LoadingBox(
                modifier = Modifier.padding(padding),
                label = "Loading branches…",
            )
            is CreateFileUiState.Error -> Column(
                modifier = Modifier.padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ErrorBanner(current.message)
                Button(onClick = viewModel::loadBranches) { Text("Try again") }
            }
            is CreateFileUiState.Ready -> Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = current.mode == CreateMode.NEW_TEXT,
                        onClick = { viewModel.setMode(CreateMode.NEW_TEXT) },
                        enabled = !current.committing,
                        label = { Text("New text file") },
                    )
                    FilterChip(
                        selected = current.mode == CreateMode.UPLOAD,
                        onClick = { viewModel.setMode(CreateMode.UPLOAD) },
                        enabled = !current.committing,
                        label = { Text("Upload file") },
                    )
                }
                Text(
                    "Target branch",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    current.branches.forEach { branch ->
                        FilterChip(
                            selected = branch == current.branch,
                            onClick = { viewModel.selectBranch(branch) },
                            enabled = !current.committing,
                            label = { Text(branch) },
                        )
                    }
                }
                OutlinedTextField(
                    value = current.path,
                    onValueChange = viewModel::setPath,
                    label = { Text("File path") },
                    placeholder = {
                        Text(if (current.mode == CreateMode.UPLOAD) "assets/image.png" else "docs/notes.md")
                    },
                    supportingText = { Text("Relative to the repository root, for example docs/notes.md.") },
                    singleLine = true,
                    enabled = !current.committing,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (current.mode == CreateMode.NEW_TEXT) {
                    OutlinedTextField(
                        value = current.text,
                        onValueChange = viewModel::setText,
                        label = { Text("File content") },
                        enabled = !current.committing,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp),
                        supportingText = { Text("UTF-8 text up to 512 KB. Empty files are allowed.") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 360.dp),
                    )
                } else {
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        enabled = !current.committing,
                    ) { Text(if (current.uploadName == null) "Choose file" else "Choose another file") }
                    Text(
                        text = current.uploadName?.let { name ->
                            val size = current.uploadBytes?.size ?: 0
                            "Selected: $name · ${FileTypes.formatSize(size.toLong())}"
                        } ?: "No file selected. Uploads are limited to ${AuthoringLimits.MAX_UPLOAD_BYTES / (1024 * 1024)} MB " +
                            "and are committed as-is (binary files stay read-only afterwards).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = current.commitMessage,
                    onValueChange = viewModel::setCommitMessage,
                    label = { Text("Commit message") },
                    placeholder = { Text("Describe this change") },
                    enabled = !current.committing,
                    minLines = 1,
                    maxLines = 4,
                    supportingText = { Text("Commits directly to branch “${current.branch}”.") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (current.error != null) {
                    ErrorBanner(current.error)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onBack, enabled = !current.committing) { Text("Cancel") }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = viewModel::commit,
                        enabled = !current.committing && current.path.isNotBlank() &&
                            current.commitMessage.isNotBlank() &&
                            (current.mode == CreateMode.NEW_TEXT || current.uploadBytes != null),
                    ) {
                        if (current.committing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (current.mode == CreateMode.UPLOAD) "Uploading…" else "Creating…")
                        } else {
                            Text(if (current.mode == CreateMode.UPLOAD) "Upload & commit" else "Create file")
                        }
                    }
                }
                Text(
                    text = "Existing files are never overwritten from this screen; the forge rejects the request " +
                        "if the path already exists. Edits to existing text files use the pencil action in the viewer " +
                        "and keep local drafts. Text content limit: ${EditLimits.MAX_EDIT_BYTES / 1024} KB.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private suspend fun readPickedFile(context: Context, uri: Uri, maxBytes: Int): Pair<String, ByteArray> {
    val displayName = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "upload.bin"
    val bytes = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open the selected file.")
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                if (output.size() > maxBytes) {
                    throw IllegalArgumentException(
                        "Files larger than ${maxBytes / (1024 * 1024)} MB cannot be uploaded.",
                    )
                }
            }
            output.toByteArray()
        }
    }
    if (bytes.isEmpty()) throw IllegalArgumentException("The selected file is empty.")
    return displayName to bytes
}
