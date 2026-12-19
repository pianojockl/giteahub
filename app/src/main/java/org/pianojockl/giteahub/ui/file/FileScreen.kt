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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.markdown.MarkdownView
import java.io.File

@Composable
fun FileScreen(
    ref: String,
    path: String,
    state: FileUiState,
    loadFile: suspend (String) -> FilePayload,
    onOpenFile: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val payload = state.payload()
    val mime = payload?.let { FileTypes.displayMime(it.first) } ?: "application/octet-stream"

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(mime),
    ) { uri ->
        val data = payload ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open the destination.")
                        output.use { it.write(data.second) }
                    }
                }
                snackbarHostState.showSnackbar(
                    if (result.isSuccess) "Saved ${data.first}" else "Could not save: ${friendlyMessage(result.exceptionOrNull()!!)}",
                )
            }
        }
    }

    val displayName = state.displayName(path)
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
                    IconButton(
                        onClick = {
                            val data = payload ?: return@IconButton
                            val saved = runCatching {
                                val dir = File(context.cacheDir, "shares").apply { mkdirs() }
                                val safeName = data.first.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "file" }
                                val file = File(dir, safeName)
                                file.writeBytes(data.second)
                                FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
                            }.getOrNull()
                            if (saved == null) {
                                Toast.makeText(context, "Could not prepare the file for sharing", Toast.LENGTH_SHORT).show()
                            } else {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = mime
                                    putExtra(Intent.EXTRA_STREAM, saved)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, "Share ${data.first}"))
                                }.onFailure {
                                    Toast.makeText(context, "No app available to share this file", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = payload != null,
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share file")
                    }
                    IconButton(
                        onClick = {
                            val data = payload ?: return@IconButton
                            saveLauncher.launch(data.first)
                        },
                        enabled = payload != null,
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = "Save a copy")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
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
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    MarkdownView(
                        markdown = state.text,
                        currentPath = state.path,
                        loadImage = loadFile,
                        onOpenInternal = onOpenFile,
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
                    Text("Binary file", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${state.name} · ${FileTypes.formatSize(state.size)}. It cannot be displayed as text, " +
                            "but you can save or share the exact file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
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
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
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
    else -> FileTypes.name(path)
}
