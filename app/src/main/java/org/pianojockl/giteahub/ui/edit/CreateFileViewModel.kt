package org.pianojockl.giteahub.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.forge.AuthoringLimits
import org.pianojockl.giteahub.data.forge.EditLimits
import org.pianojockl.giteahub.data.forge.ForgeException
import org.pianojockl.giteahub.data.friendlyMessage

enum class CreateMode { NEW_TEXT, UPLOAD }

sealed interface CreateFileUiState {
    data object Loading : CreateFileUiState
    data class Error(val message: String) : CreateFileUiState
    data class Ready(
        val branch: String,
        val branches: List<String>,
        val mode: CreateMode = CreateMode.NEW_TEXT,
        val path: String = "",
        val text: String = "",
        val uploadName: String? = null,
        val uploadBytes: ByteArray? = null,
        val commitMessage: String = "",
        val committing: Boolean = false,
        val error: String? = null,
    ) : CreateFileUiState
}

data class CreateFileCommitted(
    val commitSha: String,
    val branch: String,
    val path: String,
)

class CreateFileViewModel(
    private val repositories: RepositoryStore,
    private val favoriteId: Long,
    private val initialRef: String,
) : ViewModel() {

    private val _state = MutableStateFlow<CreateFileUiState>(CreateFileUiState.Loading)
    val state: StateFlow<CreateFileUiState> = _state.asStateFlow()

    private val _committed = MutableStateFlow<CreateFileCommitted?>(null)
    val committed: StateFlow<CreateFileCommitted?> = _committed.asStateFlow()

    init {
        loadBranches()
    }

    fun loadBranches() {
        _state.value = CreateFileUiState.Loading
        viewModelScope.launch {
            runCatching {
                val favorite = repositories.favorite(favoriteId)
                    ?: throw IllegalStateException("This favorite no longer exists.")
                val refs = repositories.listRefs(favoriteId)
                val branches = refs.branches.map { it.name }.ifEmpty { listOf(favorite.defaultBranch) }
                val branch = when {
                    initialRef in branches -> initialRef
                    favorite.defaultBranch in branches -> favorite.defaultBranch
                    else -> branches.first()
                }
                branches to branch
            }.onSuccess { (branches, branch) ->
                _state.value = CreateFileUiState.Ready(branch = branch, branches = branches)
            }.onFailure {
                _state.value = CreateFileUiState.Error(friendlyMessage(it))
            }
        }
    }

    fun selectBranch(branch: String) {
        val current = _state.value as? CreateFileUiState.Ready ?: return
        if (current.committing || branch == current.branch) return
        _state.value = current.copy(branch = branch, error = null)
    }

    fun setMode(mode: CreateMode) {
        val current = _state.value as? CreateFileUiState.Ready ?: return
        if (current.committing || current.mode == mode) return
        _state.value = current.copy(mode = mode, error = null)
    }

    fun setPath(path: String) {
        val current = _state.value as? CreateFileUiState.Ready ?: return
        if (current.committing) return
        _state.value = current.copy(path = path, error = null)
    }

    fun setText(text: String) {
        val current = _state.value as? CreateFileUiState.Ready ?: return
        if (current.committing) return
        _state.value = current.copy(text = text, error = null)
    }

    fun setCommitMessage(message: String) {
        val current = _state.value as? CreateFileUiState.Ready ?: return
        _state.value = current.copy(commitMessage = message, error = null)
    }

    fun setUploadFile(name: String, bytes: ByteArray) {
        val current = _state.value as? CreateFileUiState.Ready ?: return
        if (current.committing) return
        _state.value = current.copy(
            uploadName = name,
            uploadBytes = bytes,
            path = if (current.path.isBlank()) name else current.path,
            error = null,
        )
    }

    fun setError(message: String?) {
        val current = _state.value as? CreateFileUiState.Ready ?: return
        _state.value = current.copy(error = message)
    }

    fun commit() {
        val current = _state.value as? CreateFileUiState.Ready ?: return
        if (current.committing) return
        val path = current.path.trim()
        val message = current.commitMessage.trim()
        val validation = when {
            path.isEmpty() -> "Enter a file path."
            message.isEmpty() -> "Enter a commit message."
            current.mode == CreateMode.NEW_TEXT && current.text.toByteArray(Charsets.UTF_8).size > EditLimits.MAX_EDIT_BYTES ->
                "Files larger than 512 KB cannot be created from GiteaHub."
            current.mode == CreateMode.UPLOAD && current.uploadBytes == null -> "Choose a file to upload."
            current.mode == CreateMode.UPLOAD && (current.uploadBytes?.size ?: 0) > AuthoringLimits.MAX_UPLOAD_BYTES ->
                "Uploads are limited to 2 MB."
            else -> null
        }
        if (validation != null) {
            _state.value = current.copy(error = validation)
            return
        }
        _state.value = current.copy(committing = true, error = null)
        viewModelScope.launch {
            val result = if (current.mode == CreateMode.NEW_TEXT) {
                repositories.createTextFile(favoriteId, current.branch, path, current.text, message)
            } else {
                repositories.createBinaryFile(
                    favoriteId = favoriteId,
                    branch = current.branch,
                    path = path,
                    bytes = current.uploadBytes!!,
                    message = message,
                )
            }
            result
                .onSuccess { commit ->
                    _state.value = current.copy(committing = false, error = null)
                    _committed.value = CreateFileCommitted(commit.commitSha, current.branch, path)
                }
                .onFailure { error ->
                    _state.value = current.copy(committing = false, error = createErrorMessage(error))
                }
        }
    }
}

/** Maps create/upload failures; a 409/422 mentioning SHA usually means the path already exists. */
private fun createErrorMessage(error: Throwable): String {
    val forgeError = generateSequence(error) { it.cause }.filterIsInstance<ForgeException>().firstOrNull()
    val message = forgeError?.message.orEmpty()
    if (forgeError != null && (forgeError.statusCode == 409 || forgeError.statusCode == 422) &&
        (message.contains("sha", ignoreCase = true) || message.contains("exist", ignoreCase = true))
    ) {
        return "A file already exists at this path, or the forge rejected the request. Choose another path or edit the existing file."
    }
    return editErrorMessage(error)
}
