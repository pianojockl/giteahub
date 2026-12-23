@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.add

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner

@Composable
fun AddFavoriteScreen(
    accounts: List<Account>,
    adding: Boolean,
    error: String?,
    added: Boolean,
    candidates: List<RepoCandidate>,
    candidatesLoading: Boolean,
    candidatesError: String?,
    addedCandidates: Set<String>,
    candidateBusy: String?,
    candidateMessage: String?,
    onAddUrl: (String, Long?) -> Unit,
    onLoadCandidates: (Long, AccountListSource) -> Unit,
    onAddCandidate: (RepoCandidate, Long) -> Unit,
    onClearError: () -> Unit,
    onClearCandidateMessage: () -> Unit,
    onAdded: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialUrl: String = "",
) {
    var tab by remember { mutableIntStateOf(0) }
    var accountId by remember { mutableStateOf<Long?>(null) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var listSource by remember { mutableStateOf(AccountListSource.ACCOUNT) }
    var loadedKey by remember { mutableStateOf<Pair<Long, AccountListSource>?>(null) }

    LaunchedEffect(added) { if (added) onAdded() }
    LaunchedEffect(tab, accounts) {
        if (tab == 1 && accounts.isNotEmpty() && accounts.none { it.id == accountId }) {
            accountId = accounts.first().id
        }
    }
    LaunchedEffect(tab, accountId, listSource) {
        val id = accountId
        if (tab == 1 && id != null) {
            val key = id to listSource
            if (loadedKey != key) {
                loadedKey = key
                onLoadCandidates(id, listSource)
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Add repository", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = tab == 0,
                        onClick = { tab = 0; onClearError() },
                        label = { Text("From URL") },
                    )
                    FilterChip(
                        selected = tab == 1,
                        onClick = { tab = 1; onClearCandidateMessage() },
                        label = { Text("From account") },
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (tab == 0) "Which account should be used?" else "Account to browse",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (tab == 0) {
                            FilterChip(
                                selected = accountId == null,
                                onClick = { accountId = null; onClearError() },
                                label = { Text("Public / no account") },
                            )
                        }
                        accounts.forEach { account ->
                            FilterChip(
                                selected = accountId == account.id,
                                onClick = {
                                    accountId = account.id
                                    onClearError()
                                    onClearCandidateMessage()
                                },
                                label = { Text("@${account.username} · ${account.kind.label}") },
                            )
                        }
                    }
                    Text(
                        text = if (tab == 0) {
                            "Public repositories work without an account. Pick an account for private repositories, " +
                                "for higher GitHub rate limits, or for Gitea servers hosted under a sub-path. " +
                                "Public favorites automatically use a matching account for the same server when one exists."
                        } else {
                            "My repositories lists repositories visible to the account: on GitHub those you own, " +
                                "collaborate on or access through organizations; on Gitea those the account owns. " +
                                "Starred lists repositories the account has starred."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (tab == 0) {
                item {
                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            if (error != null) onClearError()
                        },
                        label = { Text("Repository URL") },
                        placeholder = { Text("https://github.com/owner/repo") },
                        supportingText = {
                            Text("GitHub: https://github.com/owner/repo · Gitea: https://your-server/owner/repo")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (error != null) {
                    item { ErrorBanner(error) }
                }
                item {
                    Button(
                        onClick = { onAddUrl(url, accountId) },
                        enabled = !adding && url.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (adding) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Checking repository…")
                        } else {
                            Text("Add to favorites")
                        }
                    }
                }
                item {
                    InfoBanner(
                        "GiteaHub fetches the latest commit on the default branch to sort your list. " +
                            "A file is downloaded to the phone only when you open or save it.",
                    )
                }
            } else {
                if (accounts.isEmpty()) {
                    item {
                        InfoBanner(
                            "Add an account first (GitHub or Gitea token) to browse its repositories and stars. " +
                                "Tokens are stored encrypted on this device.",
                        )
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AccountListSource.entries.forEach { source ->
                                FilterChip(
                                    selected = listSource == source,
                                    onClick = {
                                        listSource = source
                                        onClearCandidateMessage()
                                    },
                                    label = { Text(source.label) },
                                )
                            }
                        }
                    }
                    item {
                        InfoBanner(
                            "Import is one-way: pick the repositories you want and they become local favorites. " +
                                "Star import falls back to the stars visible to your GitHub token if /user/starred is not permitted.",
                        )
                    }
                    if (candidatesError != null) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ErrorBanner(candidatesError)
                                accountId?.let { id ->
                                    TextButton(onClick = { onLoadCandidates(id, listSource) }) { Text("Try again") }
                                }
                            }
                        }
                    }
                    candidateMessage?.let { message ->
                        item { InfoBanner(message) }
                    }
                    if (candidatesLoading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        if (listSource == AccountListSource.ACCOUNT) {
                                            "Loading repositories…"
                                        } else {
                                            "Loading starred repositories…"
                                        },
                                    )
                                }
                            }
                        }
                    } else if (!candidatesError.isNullOrBlank() && candidates.isEmpty()) {
                        // Error banner above is enough.
                    } else if (candidates.isEmpty()) {
                        item {
                            InfoBanner(
                                if (listSource == AccountListSource.ACCOUNT) {
                                    "No repositories were found for this account."
                                } else {
                                    "No starred repositories were found for this account."
                                },
                            )
                        }
                    } else {
                        items(candidates, key = { "${it.owner.lowercase()}/${it.repo.lowercase()}" }) { candidate ->
                            CandidateRow(
                                candidate = candidate,
                                added = AddFavoriteViewModel.candidateKey(candidate) in addedCandidates,
                                busy = candidateBusy == AddFavoriteViewModel.candidateKey(candidate),
                                enabled = accountId != null && candidateBusy == null,
                                onAdd = { accountId?.let { onAddCandidate(candidate, it) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateRow(
    candidate: RepoCandidate,
    added: Boolean,
    busy: Boolean,
    enabled: Boolean,
    onAdd: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = candidate.owner,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = candidate.repo,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (candidate.description.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = candidate.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            when {
                added -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Added",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Added", style = MaterialTheme.typography.labelMedium)
                }
                busy -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                else -> TextButton(onClick = onAdd, enabled = enabled) { Text("Add") }
            }
        }
    }
}
