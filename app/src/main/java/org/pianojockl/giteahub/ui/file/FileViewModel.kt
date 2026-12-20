package org.pianojockl.giteahub.ui.file

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.snipme.highlights.model.SyntaxLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.forge.FileTooLargeException
import org.pianojockl.giteahub.data.friendlyMessage

sealed interface FileUiState {
    data object Loading : FileUiState
    data class Error(val message: String) : FileUiState
    data class Markdown(val path: String, val name: String, val text: String, val bytes: ByteArray) : FileUiState
    data class Code(
        val path: String,
        val name: String,
        val text: String,
        val language: SyntaxLanguage,
        val bytes: ByteArray,
    ) : FileUiState
    data class Image(val path: String, val name: String, val bytes: ByteArray, val mime: String) : FileUiState
    data class Binary(val path: String, val name: String, val bytes: ByteArray, val size: Long) : FileUiState

    /** Above the in-memory preview cap; the original can still be streamed to disk. */
    data class TooLarge(
        val path: String,
        val name: String,
        val size: Long?,
        val mime: String,
    ) : FileUiState
}

class FileViewModel(
    private val repositories: RepositoryStore,
    private val favoriteId: Long,
    private val ref: String,
    private val path: String,
) : ViewModel() {

    private val _state = MutableStateFlow<FileUiState>(FileUiState.Loading)
    val state: StateFlow<FileUiState> = _state.asStateFlow()

    private val _canEdit = MutableStateFlow(false)
    val canEdit: StateFlow<Boolean> = _canEdit.asStateFlow()

    private val _webUrl = MutableStateFlow<String?>(null)
    val webUrl: StateFlow<String?> = _webUrl.asStateFlow()

    init {
        load()
        viewModelScope.launch { _canEdit.value = repositories.canEdit(favoriteId) }
        viewModelScope.launch {
            _webUrl.value = runCatching { repositories.fileWebUrl(favoriteId, ref, path) }.getOrNull()
        }
    }

    /** Loads from the preview cache when possible; [force] bypasses cache freshness. */
    fun load(force: Boolean = false) {
        _state.value = FileUiState.Loading
        viewModelScope.launch {
            val result = runCatching {
                val payload = repositories.readFile(favoriteId, path, ref, forceRefresh = force)
                withContext(Dispatchers.Default) { classify(payload.path, payload.bytes) }
            }
            _state.value = result.getOrElse { error ->
                val tooLarge = generateSequence(error) { it.cause }
                    .filterIsInstance<FileTooLargeException>()
                    .firstOrNull()
                if (tooLarge != null) {
                    FileUiState.TooLarge(
                        path = path,
                        name = FileTypes.name(path),
                        size = tooLarge.fileSize,
                        mime = FileTypes.displayMime(path),
                    )
                } else {
                    FileUiState.Error(friendlyMessage(error))
                }
            }
        }
    }

    private fun classify(filePath: String, bytes: ByteArray): FileUiState {
        val name = FileTypes.name(filePath)
        if (FileTypes.isMarkdown(filePath)) {
            val text = FileTypes.decodeUtf8(bytes)
                ?: return FileUiState.Binary(filePath, name, bytes, bytes.size.toLong())
            return FileUiState.Markdown(filePath, name, text, bytes)
        }
        if (FileTypes.isImage(filePath)) {
            return FileUiState.Image(filePath, name, bytes, FileTypes.displayMime(filePath))
        }
        val text = if (FileTypes.isKnownBinary(filePath)) null else FileTypes.decodeUtf8(bytes)
        if (text == null) {
            return FileUiState.Binary(filePath, name, bytes, bytes.size.toLong())
        }
        return FileUiState.Code(
            path = filePath,
            name = name,
            text = text,
            language = FileTypes.syntaxLanguage(filePath),
            bytes = bytes,
        )
    }
}
