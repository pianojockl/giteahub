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
import org.pianojockl.giteahub.data.model.StarredRepo
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner

@Composable
fun AddFavoriteScreen(
    accounts: List<Account>,
    adding: Boolean,
    error: String?,
    added: Boolean,
    stars: List<StarredRepo>,
    starsLoading: Boolean,
    starsError: String?,
    addedStars: Set<String>,
    starBusy: String?,
    starMessage: String?,
    onAddUrl: (String, Long?) -> Unit,
    onLoadStars: (Long) -> Unit,
    onAddStar: (StarredRepo, Long) -> Unit,
    onClearError: () -> Unit,
    onClearStarMessage: () -> Unit,
    onAdded: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableIntStateOf(0) }
    var accountId by remember { mutableStateOf<Long?>(null) }
    var url by remember { mutableStateOf("") }
    var loadedFor by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(added) { if (added) onAdded() }
    LaunchedEffect(tab, accounts) {
        if (tab == 1 && accounts.isNotEmpty() && accounts.none { it.id == accountId }) {
            accountId = accounts.first().id
        }
    }
    LaunchedEffect(tab, accountId) {
        val id = accountId
        if (tab == 1 && id != null && loadedFor != id) {
            loadedFor = id
            onLoadStars(id)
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
                        onClick = { tab = 1; onClearStarMessage() },
                        label = { Text("Import stars") },
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (tab == 0) "Which account should be used?" else "Account whose stars to import",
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
                                onClick = { accountId = account.id; onClearError() },
                                label = { Text("@${account.username} · ${account.kind.label}") },
                            )
                        }
                    }
                    Text(
                        text = "Public repositories work without an account. Pick an account for private repositories, " +
                            "for higher GitHub rate limits, or for Gitea servers hosted under a sub-path.",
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
                            "Add an account first (GitHub or Gitea token) to import repositories you have starred. " +
                                "Tokens are stored encrypted on this device.",
                        )
                    }
                } else {
                    item {
                        InfoBanner(
                            "Importing stars is one-way: pick the repositories you want, and they become local favorites. " +
                                "If GitHub rejects the star list, the app falls back to the stars visible to the token.",
                        )
                    }
                    if (starsError != null) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ErrorBanner(starsError)
                                accountId?.let { id ->
                                    TextButton(onClick = { onLoadStars(id) }) { Text("Try again") }
                                }
                            }
                        }
                    }
                    starMessage?.let { message ->
                        item { InfoBanner(message) }
                    }
                    if (starsLoading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text("Loading starred repositories…")
                                }
                            }
                        }
                    } else if (!starsError.isNullOrBlank() && stars.isEmpty()) {
                        // Error banner above is enough.
                    } else if (stars.isEmpty()) {
                        item {
                            InfoBanner("No starred repositories were found for this account.")
                        }
                    } else {
                        items(stars, key = { "${it.owner.lowercase()}/${it.repo.lowercase()}" }) { star ->
                            StarredRow(
                                star = star,
                                added = AddFavoriteViewModel.starKey(star) in addedStars,
                                busy = starBusy == AddFavoriteViewModel.starKey(star),
                                enabled = accountId != null && starBusy == null,
                                onAdd = { accountId?.let { onAddStar(star, it) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StarredRow(
    star: StarredRepo,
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
                    text = star.owner,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = star.repo,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (star.description.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = star.description,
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
