package org.pianojockl.giteahub.ui.pdf

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.BuildConfig
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import java.io.File

/**
 * Streams a repository PDF into the app's cache (using the offline snapshot when
 * offline) and returns a FileProvider URI suitable for handing to an external viewer.
 */
suspend fun preparePdfUri(
    context: Context,
    repositories: RepositoryStore,
    favoriteId: Long,
    ref: String,
    path: String,
): Uri {
    val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
    val safeName = FileTypes.name(path).replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80).ifBlank { "file.pdf" }
    val prefix = Integer.toHexString("$favoriteId|$ref|$path".hashCode())
    val file = File(dir, "$prefix-$safeName")
    try {
        repositories.streamFile(favoriteId, ref, path) { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
    } catch (e: Exception) {
        file.delete()
        throw e
    }
    return FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
}

/**
 * Opens the cached PDF with an installed viewer. If no activity handles ACTION_VIEW,
 * falls back to a share chooser so PDF-capable apps can still receive it.
 */
fun launchPdf(context: Context, uri: Uri): Result<Unit> {
    val view = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        clipData = ClipData.newRawUri("PDF", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val viewResult = runCatching { context.startActivity(view) }
    if (viewResult.isSuccess) return viewResult

    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("PDF", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, "Open PDF with").apply {
        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { context.startActivity(chooser) }
}

/** Returns an action that streams a PDF to cache and opens it in an external viewer. */
@Composable
fun rememberPdfOpener(
    repositories: RepositoryStore,
    favoriteId: Long,
    ref: String,
): (String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = remember { androidx.compose.runtime.mutableStateOf(false) }
    return remember(repositories, favoriteId, ref, context, scope) {
        { path ->
            if (!busy.value) {
                busy.value = true
                Toast.makeText(context, "Preparing PDF…", Toast.LENGTH_SHORT).show()
                scope.launch {
                    val result = runCatching {
                        preparePdfUri(context, repositories, favoriteId, ref, path)
                    }
                    result
                        .onSuccess { uri ->
                            launchPdf(context, uri).onFailure {
                                Toast.makeText(
                                    context,
                                    "No PDF viewer or sharing app is available",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                        .onFailure {
                            Toast.makeText(
                                context,
                                "Could not open PDF: ${friendlyMessage(it)}",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    busy.value = false
                }
            }
        }
    }
}
