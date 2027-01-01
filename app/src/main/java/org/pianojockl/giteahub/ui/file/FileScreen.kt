@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.file

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.BuildConfig
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.copyToClipboard
import org.pianojockl.giteahub.ui.components.openInBrowser
import org.pianojockl.giteahub.ui.edit.editErrorMessage
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.markdown.MarkdownView
import java.io.File
import java.io.InputStream

@Composable
fun FileScreen(
    ref: String,
    path: String,
    state: FileUiState,
    loadFile: suspend (String) -> FilePayload,
    streamFile: suspend ((InputStream) -> Unit) -> Unit,
    canEdit: Boolean,
    webUrl: String?,
    onEdit: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPdf: () -> Unit,
    onOpenFile: (String) -> Unit,
    onDeleteFile: suspend (String) -> Result<Unit>,
    onDeleted: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    var transferInProgress by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var deleteDialogOpen by remember { mutableStateOf(false) }
    var deleteBusy by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    val payload = state.payload()
    val tooLarge = state as? FileUiState.TooLarge
    val canTransfer = payload != null || tooLarge != null
    val mime = payload?.let { FileTypes.displayMime(it.first) } ?: tooLarge?.mime ?: "application/octet-stream"

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(mime),
    ) { uri ->
        if (uri == null || transferInProgress) return@rememberLauncherForActivityResult
        val data = payload
        val large = tooLarge
        if (data == null && large == null) return@rememberLauncherForActivityResult
        transferInProgress = true
        scope.launch {
            val result: Result<Unit> = if (data != null) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open the destination.")
                        output.use { it.write(data.second) }
                    }
                }
            } else {
                runCatching {
                    streamFile { input ->
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open the destination.")
                        output.use { out -> input.copyTo(out) }
                    }
                }
            }
            transferInProgress = false
            val savedName = data?.first ?: large?.name ?: "file"
            snackbarHostState.showSnackbar(
                if (result.isSuccess) {
                    "Saved $savedName"
                } else {
                    "Could not save: ${friendlyMessage(result.exceptionOrNull()!!)}"
                },
            )
        }
    }

    val displayName = state.displayName(path)
    val canDelete = canEdit && state !is FileUiState.Loading && state !is FileUiState.Error
    if (deleteDialogOpen) {
        AlertDialog(
            onDismissRequest = { if (!deleteBusy) deleteDialogOpen = false },
            title = { Text("Delete file?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Delete “$displayName” with a commit on the current branch? If you are viewing a tag, " +
                            "the delete is applied to the default branch instead. This cannot be undone.",
                    )
                    if (deleteError != null) ErrorBanner(deleteError!!)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!deleteBusy) {
                            deleteBusy = true
                            deleteError = null
                            scope.launch {
                                val result = onDeleteFile("Delete ${FileTypes.name(path)}")
                                deleteBusy = false
                                result
                                    .onSuccess {
                                        deleteDialogOpen = false
                                        onDeleted()
                                    }
                                    .onFailure { deleteError = editErrorMessage(it) }
                            }
                        }
                    },
                    enabled = !deleteBusy,
                ) { Text(if (deleteBusy) "Deleting…" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialogOpen = false }, enabled = !deleteBusy) { Text("Cancel") }
            },
        )
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            displayName,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "$ref · $path",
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
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val editable = state is FileUiState.Markdown || state is FileUiState.Code
                    if (canEdit && editable) {
                        IconButton(onClick = onEdit, enabled = !transferInProgress) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit file")
                        }
                    }
                    IconButton(
                        onClick = {
                            if (transferInProgress || !canTransfer) return@IconButton
                            val data = payload
                            val large = tooLarge
                            if (data != null) {
                                val uri = runCatching {
                                    writeShareCache(context, data.first, data.second)
                                }.getOrNull()
                                if (uri == null) {
                                    Toast.makeText(context, "Could not prepare the file for sharing", Toast.LENGTH_SHORT).show()
                                } else {
                                    launchShare(context, data.first, mime, uri).onFailure {
                                        Toast.makeText(context, "No app available to share this file", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else if (large != null) {
                                transferInProgress = true
                                scope.launch {
                                    val result = runCatching {
                                        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
                                        val file = File(dir, safeShareName(large.name))
                                        streamFile { input -> file.outputStream().use { out -> input.copyTo(out) } }
                                        FileProvider.getUriForFile(
                                            context,
                                            "${BuildConfig.APPLICATION_ID}.fileprovider",
                                            file,
                                        )
                                    }
                                    val uri = result.getOrNull()
                                    if (uri == null) {
                                        transferInProgress = false
                                        snackbarHostState.showSnackbar(
                                            "Could not share: ${friendlyMessage(result.exceptionOrNull()!!)}",
                                        )
                                    } else {
                                        transferInProgress = false
                                        launchShare(context, large.name, large.mime, uri).onFailure {
                                            Toast.makeText(context, "No app available to share this file", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        },
                        enabled = canTransfer && !transferInProgress,
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share file")
                    }
                    IconButton(
                        onClick = {
                            if (transferInProgress) return@IconButton
                            val name = payload?.first ?: tooLarge?.name ?: return@IconButton
                            saveLauncher.launch(name)
                        },
                        enabled = canTransfer && !transferInProgress,
                    ) {
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = if (tooLarge != null) "Download large file" else "Save a copy",
                        )
                    }
                    Box {
                        IconButton(onClick = { overflowOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More file actions")
                        }
                        DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("History for this file") },
                                leadingIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                                onClick = {
                                    overflowOpen = false
                                    onOpenHistory()
                                },
                            )
                            if (canDelete) {
                                DropdownMenuItem(
                                    text = { Text("Delete file…") },
                                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        deleteError = null
                                        deleteDialogOpen = true
                                    },
                                )
                            }
                            if (webUrl != null) {
                                DropdownMenuItem(
                                    text = { Text("Open in browser") },
                                    leadingIcon = { Icon(Icons.Filled.OpenInNew, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        openInBrowser(context, webUrl)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Copy URL") },
                                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        copyToClipboard(context, "File URL", webUrl)
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (transferInProgress) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
            when (state) {
                is FileUiState.Loading -> LoadingBox(label = "Loading file…")
                is FileUiState.Error -> Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ErrorBanner(state.message)
                    Button(onClick = onRetry) { Text("Try again") }
                }
                is FileUiState.Markdown -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    MarkdownView(
                        markdown = state.text,
                        currentPath = state.path,
                        loadImage = loadFile,
                        onOpenInternal = onOpenFile,
                        onScrollToOffset = { y ->
                            val topPadding = with(density) { 8.dp.roundToPx() }
                            scope.launch {
                                scrollState.animateScrollTo((topPadding + y).coerceAtLeast(0))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(28.dp))
                }
                is FileUiState.Code -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    CodeView(text = state.text, language = state.language, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(20.dp))
                }
                is FileUiState.Image -> ImageViewer(name = state.name, bytes = state.bytes)
                is FileUiState.Binary -> Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val isPdf = FileTypes.isPdf(path)
                    Text(
                        if (isPdf) "PDF document" else "Binary file",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (isPdf) {
                            "${state.name} · ${FileTypes.formatSize(state.size)}. Open it in an external PDF viewer " +
                                "without saving it first."
                        } else {
                            "${state.name} · ${FileTypes.formatSize(state.size)}. It cannot be displayed as text, " +
                                "but you can save or share the exact file."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (isPdf) {
                        Button(onClick = onOpenPdf, enabled = !transferInProgress) { Text("Open PDF") }
                    }
                }
                is FileUiState.TooLarge -> Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Large file", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        buildString {
                            append(state.name)
                            state.size?.let { append(" · "); append(FileTypes.formatSize(it)) }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "This file is larger than 8 MB, so it is not loaded into memory for preview. " +
                            "Use the share or download action to stream the original file to another app or a document.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (transferInProgress) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
                            Text("Streaming file…", modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                    if (FileTypes.isPdf(path)) {
                        Button(onClick = onOpenPdf, enabled = !transferInProgress) { Text("Open PDF") }
                    }
                    Button(
                        onClick = { if (!transferInProgress) saveLauncher.launch(state.name) },
                        enabled = !transferInProgress,
                    ) {
                        Text("Download file")
                    }
                }
            }
        }
    }
}

private fun safeShareName(name: String): String =
    name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "file" }

private fun writeShareCache(context: Context, name: String, bytes: ByteArray): Uri {
    val dir = File(context.cacheDir, "shares").apply { mkdirs() }
    val file = File(dir, safeShareName(name))
    file.writeBytes(bytes)
    return FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
}

private fun launchShare(context: Context, name: String, mime: String, uri: Uri): Result<Unit> = runCatching {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share $name"))
}

@Composable
private fun ImageViewer(name: String, bytes: ByteArray) {
    val decoded by produceState<DecodedImage>(initialValue = DecodedImage(), bytes) {
        val bitmap = withContext(Dispatchers.Default) {
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
        value = DecodedImage(done = true, bitmap = bitmap)
    }
    Box(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val image = decoded.bitmap
        if (image != null) {
            var scale by remember(name) { mutableStateOf(1f) }
            var offset by remember(name) { mutableStateOf(Offset.Zero) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .pointerInput(name) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            },
                        )
                    }
                    .pointerInput(name) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 6f)
                            scale = newScale
                            offset = if (newScale > 1f) {
                                val maxX = size.width * (newScale - 1) / 2f
                                val maxY = size.height * (newScale - 1) / 2f
                                Offset(
                                    (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    (offset.y + pan.y).coerceIn(-maxY, maxY),
                                )
                            } else {
                                Offset.Zero
                            }
                        }
                    },
            ) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
                if (scale > 1f) {
                    TextButton(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    ) { Text("Reset zoom") }
                }
            }
        } else if (!decoded.done) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                Spacer(Modifier.height(10.dp))
                Text("Decoding image…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Text(
                "This image format could not be decoded. You can still save or share the file.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class DecodedImage(val done: Boolean = false, val bitmap: Bitmap? = null)

private fun FileUiState.payload(): Pair<String, ByteArray>? = when (this) {
    is FileUiState.Markdown -> name to bytes
    is FileUiState.Code -> name to bytes
    is FileUiState.Image -> name to bytes
    is FileUiState.Binary -> name to bytes
    else -> null
}

private fun FileUiState.displayName(path: String): String = when (this) {
    is FileUiState.Markdown -> name
    is FileUiState.Code -> name
    is FileUiState.Image -> name
    is FileUiState.Binary -> name
    is FileUiState.TooLarge -> name
    else -> FileTypes.name(path)
}
