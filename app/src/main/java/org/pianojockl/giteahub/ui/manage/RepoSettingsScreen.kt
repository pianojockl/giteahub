@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.manage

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.RepositoryDetails
import org.pianojockl.giteahub.data.model.SocialEntry
import org.pianojockl.giteahub.data.model.SocialKind
import org.pianojockl.giteahub.data.model.UserSummary
import org.pianojockl.giteahub.ui.components.Avatar
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.components.openInBrowser

data class RepoSettingsState(
    val loading: Boolean = true,
    val error: String? = null,
    val message: String? = null,
    val details: RepositoryDetails? = null,
    val languages: Map<String, Long> = emptyMap(),
    val collaborators: List<UserSummary> = emptyList(),
    val socialKind: SocialKind? = null,
    val social: List<SocialEntry> = emptyList(),
    val socialLoading: Boolean = false,
    val busy: Boolean = false,
    val name: String = "",
    val description: String = "",
    val defaultBranch: String = "",
    val topicsText: String = "",
    val private: Boolean = false,
    val archived: Boolean = false,
    val hasIssues: Boolean = true,
    val hasWiki: Boolean = true,
    val hasPullRequests: Boolean = true,
)

class RepoSettingsViewModel(private val repositories: RepositoryStore, private val favoriteId: Long) : ViewModel() {
    private val _state = MutableStateFlow(RepoSettingsState())
    val state: StateFlow<RepoSettingsState> = _state.asStateFlow()
    private val _savedEvent = MutableStateFlow(0L)
    val savedEvent: StateFlow<Long> = _savedEvent.asStateFlow()
    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    init { load() }

    fun load() {
        _state.value = _state.value.copy(loading = true, error = null)
        viewModelScope.launch {
            runCatching {
                val details = repositories.getRepositoryDetails(favoriteId)
                val languages = runCatching { repositories.getLanguages(favoriteId) }.getOrDefault(emptyMap())
                val collab = runCatching { repositories.listCollaborators(favoriteId) }.getOrDefault(emptyList())
                Triple(details, languages, collab)
            }.onSuccess { (details, languages, collab) ->
                _state.value = RepoSettingsState(
                    loading = false, details = details, languages = languages, collaborators = collab,
                    name = details.repo, description = details.description, defaultBranch = details.defaultBranch,
                    topicsText = details.topics.joinToString(", "), private = details.isPrivate,
                    archived = details.isArchived, hasIssues = details.hasIssues, hasWiki = details.hasWiki,
                    hasPullRequests = details.hasPullRequests,
                )
            }.onFailure { _state.value = _state.value.copy(loading = false, error = friendlyMessage(it)) }
        }
    }

    fun update(transform: (RepoSettingsState) -> RepoSettingsState) {
        val current = _state.value
        if (!current.busy) _state.value = transform(current).copy(error = null, message = null)
    }

    fun save() {
        val s = _state.value
        if (s.busy) return
        val topics = s.topicsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { it.removePrefix("#") }
        _state.value = s.copy(busy = true, error = null, message = null)
        viewModelScope.launch {
            repositories.updateRepositoryAndTopics(
                favoriteId, s.name, s.description, s.private, s.archived, s.hasIssues, s.hasWiki,
                s.hasPullRequests, s.defaultBranch, topics,
            ).onSuccess { details ->
                _state.value = _state.value.copy(
                    busy = false, details = details, message = "Repository settings saved.",
                    name = details.repo, description = details.description, defaultBranch = details.defaultBranch,
                    topicsText = details.topics.joinToString(", "), private = details.isPrivate, archived = details.isArchived,
                    hasIssues = details.hasIssues, hasWiki = details.hasWiki, hasPullRequests = details.hasPullRequests,
                )
                _savedEvent.value = System.currentTimeMillis()
                runCatching { repositories.listCollaborators(favoriteId) }.onSuccess { _state.value = _state.value.copy(collaborators = it) }
            }.onFailure { _state.value = _state.value.copy(busy = false, error = friendlyMessage(it)) }
        }
    }

    fun addCollaborator(username: String) {
        if (username.isBlank() || _state.value.busy) return
        _state.value = _state.value.copy(busy = true, error = null, message = null)
        viewModelScope.launch {
            repositories.addCollaborator(favoriteId, username, "push")
                .onSuccess {
                    _state.value = _state.value.copy(busy = false, message = "Added collaborator ${username.trim()}.")
                    runCatching { repositories.listCollaborators(favoriteId) }.onSuccess { list ->
                        _state.value = _state.value.copy(collaborators = list)
                    }
                }
                .onFailure { _state.value = _state.value.copy(busy = false, error = friendlyMessage(it)) }
        }
    }

    fun removeCollaborator(username: String) {
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            repositories.removeCollaborator(favoriteId, username)
                .onSuccess {
                    _state.value = _state.value.copy(
                        busy = false,
                        collaborators = _state.value.collaborators.filter { it.login != username },
                        message = "Removed collaborator $username.",
                    )
                }
                .onFailure { _state.value = _state.value.copy(busy = false, error = friendlyMessage(it)) }
        }
    }

    fun loadSocial(kind: SocialKind) {
        _state.value = _state.value.copy(socialKind = kind, socialLoading = true, social = emptyList(), error = null)
        viewModelScope.launch {
            runCatching { repositories.getSocialList(favoriteId, kind) }
                .onSuccess { _state.value = _state.value.copy(social = it, socialLoading = false) }
                .onFailure { _state.value = _state.value.copy(socialLoading = false, error = friendlyMessage(it)) }
        }
    }

    fun transfer(newOwner: String) {
        if (newOwner.isBlank() || _state.value.busy) return
        _state.value = _state.value.copy(busy = true, error = null, message = null)
        viewModelScope.launch {
            repositories.transferRepository(favoriteId, newOwner).onSuccess {
                _state.value = _state.value.copy(busy = false, message = "Transfer requested to ${newOwner.trim()} (the forge may require acceptance).")
            }.onFailure { _state.value = _state.value.copy(busy = false, error = friendlyMessage(it)) }
        }
    }

    fun deleteRepository() {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            repositories.deleteRepository(favoriteId).onSuccess { _deleted.value = true }
                .onFailure { _state.value = _state.value.copy(busy = false, error = friendlyMessage(it)) }
        }
    }
}

@Composable
fun RepoSettingsScreen(
    viewModel: RepoSettingsViewModel,
    onBack: () -> Unit,
    onRepoChanged: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val savedEvent by viewModel.savedEvent.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var collaborator by remember { mutableStateOf("") }
    var transferOwner by remember { mutableStateOf("") }
    var confirmTransfer by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(savedEvent) { if (savedEvent > 0L) onRepoChanged() }
    LaunchedEffect(deleted) { if (deleted) onDeleted() }

    if (confirmTransfer) {
        AlertDialog(
            onDismissRequest = { confirmTransfer = false },
            title = { Text("Transfer repository?") },
            text = { Text("Request transfer of this repository to “${transferOwner.trim()}”? Ownership and access can change immediately or after the new owner accepts.") },
            confirmButton = { TextButton(onClick = { confirmTransfer = false; viewModel.transfer(transferOwner) }) { Text("Transfer") } },
            dismissButton = { TextButton(onClick = { confirmTransfer = false }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete repository?") },
            text = { Text("This permanently deletes the repository on the forge, not only in GiteaHub. Offline copies and local favorites for it are removed too. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; viewModel.deleteRepository() }) { Text("Delete permanently") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Repository settings", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        val details = state.details
        if (state.loading && details == null) {
            LoadingBox(Modifier.padding(padding), "Loading repository settings…")
        } else if (state.error != null && details == null) {
            Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ErrorBanner(state.error!!)
                TextButton(onClick = viewModel::load) { Text("Try again") }
            }
        } else if (details == null) {
            LoadingBox(Modifier.padding(padding), "Repository unavailable")
        } else {
            val canEdit = details.canAdmin
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "info") {
                    SectionCard("Repository info") {
                        Text("${details.owner}/${details.repo} · default branch ${details.defaultBranch}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            buildString {
                                append("★ ${details.stars} · Forks ${details.forks} · Watchers ${details.watchers} · Open issues ${details.openIssues}")
                                if (details.isArchived) append(" · archived")
                                if (details.isFork) append(" · fork")
                                if (details.isPrivate) append(" · private")
                                if (details.isTemplate) append(" · template")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        details.parent?.let { Text("Fork of $it", style = MaterialTheme.typography.bodySmall) }
                        if (state.languages.isNotEmpty()) {
                            val total = state.languages.values.sum().coerceAtLeast(1L)
                            Text(
                                "Languages: " + state.languages.entries.sortedByDescending { it.value }.take(5).joinToString(" · ") {
                                    "${it.key} ${(it.value * 100 / total)}%"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text("Editing requires a write token for an account with admin/write access. The forge still enforces its permissions.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item(key = "messages") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!canEdit) {
                            InfoBanner("You may not have admin rights on this repository. Settings are shown read-only.")
                        }
                        state.error?.let { ErrorBanner(it) }
                        state.message?.let { InfoBanner(it) }
                    }
                }
                item(key = "edit") {
                    SectionCard("Edit properties & topics") {
                        OutlinedTextField(value = state.name, onValueChange = { v -> viewModel.update { it.copy(name = v) } }, label = { Text("Name") }, singleLine = true, enabled = !state.busy && canEdit, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = state.description, onValueChange = { v -> viewModel.update { it.copy(description = v) } }, label = { Text("Description") }, maxLines = 3, enabled = !state.busy && canEdit, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = state.defaultBranch, onValueChange = { v -> viewModel.update { it.copy(defaultBranch = v) } }, label = { Text("Default branch") }, singleLine = true, enabled = !state.busy && canEdit, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = state.topicsText, onValueChange = { v -> viewModel.update { it.copy(topicsText = v) } }, label = { Text("Topics (comma separated)") }, enabled = !state.busy && canEdit, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = state.private, onClick = { viewModel.update { it.copy(private = !it.private) } }, enabled = !state.busy && canEdit, label = { Text("Private") })
                            FilterChip(selected = state.archived, onClick = { viewModel.update { it.copy(archived = !it.archived) } }, enabled = !state.busy && canEdit, label = { Text("Archived") })
                            FilterChip(selected = state.hasIssues, onClick = { viewModel.update { it.copy(hasIssues = !it.hasIssues) } }, enabled = !state.busy && canEdit, label = { Text("Issues") })
                            FilterChip(selected = state.hasWiki, onClick = { viewModel.update { it.copy(hasWiki = !it.hasWiki) } }, enabled = !state.busy && canEdit, label = { Text("Wiki") })
                            FilterChip(selected = state.hasPullRequests, onClick = { viewModel.update { it.copy(hasPullRequests = !it.hasPullRequests) } }, enabled = !state.busy && canEdit, label = { Text("Pull requests") })
                        }
                        Button(onClick = viewModel::save, enabled = !state.busy && canEdit) { Text(if (state.busy) "Saving…" else "Save changes") }
                    }
                }
                item(key = "collaborators") {
                    SectionCard("Collaborators") {
                        state.collaborators.forEach { user ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Avatar(user.avatarUrl, user.login, size = 26.dp)
                                Text(user.login, modifier = Modifier.weight(1f))
                                TextButton(onClick = { viewModel.removeCollaborator(user.login) }, enabled = !state.busy && canEdit) { Text("Remove") }
                            }
                        }
                        if (state.collaborators.isEmpty()) Text("No collaborators returned (or you lack permission to list them).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = collaborator, onValueChange = { collaborator = it }, label = { Text("Add collaborator username") }, singleLine = true, enabled = !state.busy && canEdit, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = { viewModel.addCollaborator(collaborator); collaborator = "" }, enabled = !state.busy && canEdit && collaborator.isNotBlank()) { Text("Add (write)") }
                        }
                    }
                }
                item(key = "social") {
                    SectionCard("Social lists") {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SocialKind.entries.forEach { kind ->
                                FilterChip(selected = state.socialKind == kind, onClick = { viewModel.loadSocial(kind) }, label = { Text(kind.label) })
                            }
                        }
                        if (state.socialLoading) Text("Loading…")
                        state.social.forEach { entry ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Avatar(entry.avatarUrl, entry.title, size = 26.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(entry.title, style = MaterialTheme.typography.bodyMedium)
                                    entry.subtitle?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                TextButton(onClick = { openInBrowser(context, entry.htmlUrl) }) { Text("Open") }
                            }
                        }
                    }
                }
                item(key = "transfer") {
                    SectionCard("Transfer ownership") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = transferOwner, onValueChange = { transferOwner = it }, label = { Text("New owner username or organization") }, singleLine = true, enabled = !state.busy && canEdit, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = { confirmTransfer = true }, enabled = !state.busy && canEdit && transferOwner.isNotBlank()) { Text("Transfer") }
                        }
                    }
                }
                item(key = "delete") {
                    SectionCard("Danger zone") {
                        Text("Deleting removes the repository on the forge. This cannot be undone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { confirmDelete = true }, enabled = !state.busy && canEdit) { Text("Delete repository…") }
                    }
                }
                item(key = "space") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}
