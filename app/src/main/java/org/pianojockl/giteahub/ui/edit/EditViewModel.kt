package org.pianojockl.giteahub.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.edit.LocalDiff
import org.pianojockl.giteahub.data.edit.LocalDiffResult
import org.pianojockl.giteahub.data.forge.ForgeException
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.EditCommitResult

sealed interface EditUiState {
    data object Loading : EditUiState
    data class Error(val message: String) : EditUiState
    data class Ready(
        val branch: String,
        val branches: List<String>,
        val originalText: String,
        val text: String,
        val baseSha: String,
        val commitMessage: String = "",
        val preview: LocalDiffResult? = null,
        val committing: Boolean = false,
        val error: String? = null,
        val remoteChanged: Boolean = false,
        val prMode: Boolean = false,
        val newBranchName: String = "",
        val prTitle: String = "",
    ) : EditUiState {
        val hasChanges: Boolean get() = text != originalText || remoteChanged
    }
}

data class EditCommitted(
    val commitSha: String,
    val branch: String,
    val path: String,
    val prUrl: String? = null,
    val prError: String? = null,
)

class EditViewModel(
    private val repositories: RepositoryStore,
    private val favoriteId: Long,
    private val initialRef: String,
    private val path: String,
) : ViewModel() {

    private val _state = MutableStateFlow<EditUiState>(EditUiState.Loading)
    val state: StateFlow<EditUiState> = _state.asStateFlow()

    private val _committed = MutableStateFlow<EditCommitted?>(null)
    val committed: StateFlow<EditCommitted?> = _committed.asStateFlow()

    // Draft writes outlive this ViewModel so the last keystrokes survive leaving the editor.
    private val draftScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var draftJob: Job? = null

    init {
        loadInitial()
    }

    fun loadInitial() {
        _state.value = EditUiState.Loading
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
                loadBranch(branches, branch, fallback = null)
            }.onFailure {
                _state.value = EditUiState.Error(editErrorMessage(it))
            }
        }
    }

    private fun loadBranch(branches: List<String>, branch: String, fallback: EditUiState.Ready?) {
        _state.value = EditUiState.Loading
        viewModelScope.launch {
            runCatching {
                val file = repositories.getFileForEdit(favoriteId, branch, path)
                val draft = repositories.getDraft(favoriteId, branch, path)
                file to draft
            }.onSuccess { (file, draft) ->
                _state.value = EditUiState.Ready(
                    branch = branch,
                    branches = branches,
                    originalText = file.text,
                    text = draft?.text ?: file.text,
                    baseSha = draft?.baseSha ?: file.sha,
                    commitMessage = fallback?.commitMessage.orEmpty(),
                    remoteChanged = draft != null && draft.baseSha != file.sha,
                )
            }.onFailure { error ->
                val message = "Could not load $path on $branch: ${editErrorMessage(error)}"
                _state.value = fallback?.copy(error = message) ?: EditUiState.Error(message)
            }
        }
    }

    fun selectBranch(branch: String) {
        val current = _state.value as? EditUiState.Ready ?: return
        if (branch == current.branch || current.committing) return
        draftJob?.cancel()
        val hadDraft = current.hasChanges
        viewModelScope.launch {
            if (hadDraft) {
                runCatching {
                    repositories.saveDraft(favoriteId, current.branch, path, current.baseSha, current.text)
                }
            }
            loadBranch(current.branches, branch, fallback = current.copy(error = null))
        }
    }

    fun onTextChange(newText: String) {
        val current = _state.value as? EditUiState.Ready ?: return
        if (current.committing) return
        val preview = if (current.preview != null) LocalDiff.preview(current.originalText, newText) else null
        val updated = current.copy(text = newText, error = null, preview = preview)
        _state.value = updated
        scheduleDraftSave(updated)
    }

    fun setCommitMessage(message: String) {
        val current = _state.value as? EditUiState.Ready ?: return
        _state.value = current.copy(commitMessage = message, error = null)
    }

    fun togglePrMode() {
        val current = _state.value as? EditUiState.Ready ?: return
        if (current.committing) return
        _state.value = current.copy(prMode = !current.prMode, error = null)
    }

    fun setNewBranchName(name: String) {
        val current = _state.value as? EditUiState.Ready ?: return
        if (current.committing) return
        _state.value = current.copy(newBranchName = name, error = null)
    }

    fun setPrTitle(title: String) {
        val current = _state.value as? EditUiState.Ready ?: return
        if (current.committing) return
        _state.value = current.copy(prTitle = title, error = null)
    }

    fun togglePreview() {
        val current = _state.value as? EditUiState.Ready ?: return
        _state.value = if (current.preview != null) {
            current.copy(preview = null)
        } else {
            current.copy(preview = LocalDiff.preview(current.originalText, current.text))
        }
    }

    /** Discards the local draft and loads the current file content from the server. */
    fun reloadLatest() {
        val current = _state.value as? EditUiState.Ready ?: return
        if (current.committing) return
        draftJob?.cancel()
        _state.value = EditUiState.Loading
        viewModelScope.launch {
            runCatching {
                repositories.deleteDraft(favoriteId, current.branch, path)
                repositories.getFileForEdit(favoriteId, current.branch, path)
            }.onSuccess { file ->
                _state.value = EditUiState.Ready(
                    branch = current.branch,
                    branches = current.branches,
                    originalText = file.text,
                    text = file.text,
                    baseSha = file.sha,
                    commitMessage = current.commitMessage,
                )
            }.onFailure { error ->
                _state.value = current.copy(error = "Could not reload the latest file: ${editErrorMessage(error)}")
            }
        }
    }

    fun commit() {
        val current = _state.value as? EditUiState.Ready ?: return
        if (current.committing) return
        if (!current.hasChanges) {
            _state.value = current.copy(error = "There are no changes to commit.")
            return
        }
        if (current.commitMessage.isBlank()) {
            _state.value = current.copy(error = "Enter a commit message.")
            return
        }
        if (current.prMode) {
            val newBranch = current.newBranchName.trim()
            if (newBranch.isEmpty()) {
                _state.value = current.copy(error = "Enter a name for the new branch.")
                return
            }
            if (newBranch == current.branch) {
                _state.value = current.copy(error = "Choose a new branch name different from \"${current.branch}\".")
                return
            }
            if (current.remoteChanged) {
                _state.value = current.copy(error = "Reload the latest file before opening a pull request.")
                return
            }
        }
        draftJob?.cancel()
        _state.value = current.copy(committing = true, error = null)
        viewModelScope.launch {
            // Keep the draft until the commit succeeds, so a failed or rejected attempt loses nothing.
            runCatching {
                repositories.saveDraft(favoriteId, current.branch, path, current.baseSha, current.text)
            }
            val result = if (current.prMode) {
                repositories.commitEditViaPullRequest(
                    favoriteId = favoriteId,
                    baseBranch = current.branch,
                    newBranchName = current.newBranchName.trim(),
                    path = path,
                    baseSha = current.baseSha,
                    text = current.text,
                    message = current.commitMessage,
                    prTitle = current.prTitle,
                )
            } else {
                repositories.commitFileEdit(
                    favoriteId = favoriteId,
                    branch = current.branch,
                    path = path,
                    baseSha = current.baseSha,
                    text = current.text,
                    message = current.commitMessage,
                )
            }
            result.onSuccess { committed: EditCommitResult ->
                // Treat the committed text as the new clean baseline so disposal does not re-save a draft.
                _state.value = current.copy(
                    originalText = current.text,
                    committing = false,
                    error = null,
                    remoteChanged = false,
                    preview = null,
                )
                _committed.value = EditCommitted(
                    commitSha = committed.commitSha,
                    branch = if (current.prMode) current.newBranchName.trim() else current.branch,
                    path = path,
                    prUrl = committed.prUrl,
                    prError = committed.prError,
                )
            }.onFailure { error ->
                _state.value = current.copy(committing = false, error = editErrorMessage(error))
            }
        }
    }

    /** Schedules a debounced local draft write; drafts never touch the network. */
    private fun scheduleDraftSave(state: EditUiState.Ready) {
        draftJob?.cancel()
        draftJob = draftScope.launch {
            delay(250)
            saveDraftInternal(state)
        }
    }

    /** Persists the current draft immediately (for example when leaving the editor). */
    fun persistDraftNow() {
        val current = _state.value as? EditUiState.Ready ?: return
        if (current.committing) return
        draftJob?.cancel()
        draftJob = draftScope.launch { saveDraftInternal(current) }
    }

    private suspend fun saveDraftInternal(state: EditUiState.Ready) {
        runCatching {
            if (!state.hasChanges) {
                repositories.deleteDraft(favoriteId, state.branch, path)
            } else {
                repositories.saveDraft(favoriteId, state.branch, path, state.baseSha, state.text)
            }
        }
    }
}

/** Maps write failures to actionable messages, especially stale-SHA conflicts. */
internal fun editErrorMessage(error: Throwable): String {
    val forgeError = generateSequence(error) { it.cause }
        .filterIsInstance<ForgeException>()
        .firstOrNull()
    if (forgeError == null) return friendlyMessage(error)
    val message = forgeError.message.orEmpty()
    return when {
        forgeError.statusCode == 409 ||
            (message.contains("sha", ignoreCase = true) &&
                (message.contains("match", ignoreCase = true) || forgeError.statusCode == 422)) ->
            "Conflict: the file changed on the server since you loaded it. Nothing was overwritten. " +
                "Keep or copy your draft, then use Reload latest to continue."
        forgeError.statusCode == 401 -> "Authentication failed or the write token has expired."
        forgeError.statusCode == 403 ->
            "The write token was refused (HTTP 403). Check that it has write access to this repository and branch."
        forgeError.statusCode == 404 ->
            "Not found (HTTP 404). The branch or file may have changed, or the write token has no access."
        else -> message.ifBlank { "Request failed." }
    }
}
