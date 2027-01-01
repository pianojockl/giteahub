@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.browse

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoListSource
import org.pianojockl.giteahub.ui.components.Avatar
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner
import org.pianojockl.giteahub.ui.components.openInBrowser
import kotlinx.coroutines.delay
import org.pianojockl.giteahub.ui.relativeTime

private enum class RepoFilter(val label: String) {
    ALL("All"),
    TOPICS("With topics"),
    ARCHIVED("Archived"),
    TEMPLATES("Templates"),
}

@Composable
fun BrowseScreen(
    viewModel: BrowseViewModel,
    initialAccountId: Long?,
    initialAccountMode: Boolean,
    onOpenFavorite: (Long) -> Unit,
    onOpenProfile: (Long, String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val accountRepos by viewModel.accountRepos.collectAsStateWithLifecycle()
    val exploreRepos by viewModel.exploreRepos.collectAsStateWithLifecycle()
    val exploreIssues by viewModel.exploreIssues.collectAsStateWithLifecycle()
    val exploreUsers by viewModel.exploreUsers.collectAsStateWithLifecycle()
    val unadopted by viewModel.unadopted.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val errorMessage = error
    val message by viewModel.message.collectAsStateWithLifecycle()
    val searched by viewModel.exploreSearched.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    val actionStates by viewModel.actionStates.collectAsStateWithLifecycle()

    var selectedAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var accountMode by rememberSaveable { mutableStateOf(initialAccountMode) }
    var source by rememberSaveable { mutableStateOf(RepoListSource.MY.name) }
    var exploreTab by rememberSaveable { mutableStateOf(ExploreTab.REPOS.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var repoFilter by rememberSaveable { mutableStateOf(RepoFilter.ALL.name) }
    var showCreate by remember { mutableStateOf(false) }
    var showUnadopted by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    val selectedSource = runCatching { RepoListSource.valueOf(source) }.getOrDefault(RepoListSource.MY)
    val selectedExploreTab = runCatching { ExploreTab.valueOf(exploreTab) }.getOrDefault(ExploreTab.REPOS)
    val selectedFilter = runCatching { RepoFilter.valueOf(repoFilter) }.getOrDefault(RepoFilter.ALL)

    LaunchedEffect(accounts) {
        if (accounts.isNotEmpty() && accounts.none { it.id == selectedAccountId }) {
            selectedAccountId = initialAccountId?.takeIf { id -> accounts.any { it.id == id } } ?: accounts.first().id
        }
    }
    LaunchedEffect(accountMode, selectedAccountId, source) {
        val id = selectedAccountId
        if (accountMode && id != null && selectedSource != RepoListSource.MOST_VISITED) {
            viewModel.loadAccount(id, selectedSource)
        }
    }
    LaunchedEffect(accountMode, selectedAccountId, exploreTab, query) {
        val id = selectedAccountId
        if (!accountMode && id != null && query.isNotBlank()) {
            delay(450)
            viewModel.search(id, query, selectedExploreTab)
        }
    }
    LaunchedEffect(showUnadopted) {
        if (showUnadopted) selectedAccountId?.let(viewModel::loadUnadopted)
    }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    if (showCreate) {
        CreateRepositoryDialog(
            onDismiss = { showCreate = false },
            onCreate = { owner, name, description, private ->
                selectedAccountId?.let { id ->
                    showCreate = false
                    viewModel.createRepository(id, owner, name, description, private)
                }
            },
        )
    }
    if (showUnadopted) {
        AlertDialog(
            onDismissRequest = { showUnadopted = false },
            title = { Text("Unadopted repositories") },
            text = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Repositories found on disk that are not yet owned by an account. Requires Gitea admin rights.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (errorMessage != null) ErrorBanner(errorMessage)
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (unadopted.isEmpty() && !loading) Text("No unadopted repositories found.")
                    unadopted.forEach { name ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = { selectedAccountId?.let { viewModel.adopt(it, name) } },
                                enabled = !loading,
                            ) { Text("Adopt") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUnadopted = false }) { Text("Close") } },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(if (accountMode) "Repositories" else "Explore", fontWeight = FontWeight.SemiBold)
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (accountMode && selectedAccount?.hasToken == true) {
                        IconButton(onClick = { showCreate = true }) {
                            Icon(Icons.Filled.Add, contentDescription = "Create repository")
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "accounts") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (accounts.isEmpty()) {
                        InfoBanner("Add an account in Accounts first. Explore and repository management use an account token.")
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            accounts.forEach { account ->
                                FilterChip(
                                    selected = account.id == selectedAccountId,
                                    onClick = { selectedAccountId = account.id },
                                    label = { Text("@${account.username} · ${account.kind.label}") },
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !accountMode, onClick = { accountMode = false }, label = { Text("Explore") })
                        FilterChip(selected = accountMode, onClick = { accountMode = true }, label = { Text("My repositories") })
                    }
                }
            }
            if (loading) {
                item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
            if (!accountMode) {
                item(key = "explore-tabs") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExploreTab.entries.forEach { tab ->
                            FilterChip(
                                selected = selectedExploreTab == tab,
                                onClick = { exploreTab = tab.name },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
                item(key = "explore-search") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Search ${selectedExploreTab.label.lowercase()}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                focusManager.clearFocus()
                                selectedAccountId?.let { viewModel.search(it, query, selectedExploreTab) }
                            }),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                selectedAccountId?.let { viewModel.search(it, query, selectedExploreTab) }
                            },
                            enabled = selectedAccountId != null && query.isNotBlank(),
                        ) { Icon(Icons.Filled.Search, contentDescription = "Search") }
                    }
                }
                if (errorMessage != null) {
                    item(key = "error") { ErrorBanner(errorMessage) }
                }
                if (!searched && !loading) {
                    item(key = "explore-hint") {
                        Text(
                            "Search public repositories, issues, users or organizations on the selected forge. " +
                                "Adding a repository to favorites makes it available for reading and offline copies.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (selectedExploreTab == ExploreTab.REPOS) {
                    if (searched && exploreRepos.isEmpty() && !loading) {
                        item { Text("No repositories found.") }
                    }
                    items(exploreRepos, key = { "er-${it.owner}/${it.repo}" }) { repo ->
                        RepoActionCard(
                            repo = repo,
                            source = null,
                            accountId = selectedAccountId,
                            actionState = selectedAccountId?.let { actionStates["$it|${repo.owner}/${repo.repo}"] },
                            busy = loading,
                            onProbeState = { selectedAccountId?.let { viewModel.loadState(it, repo) } },
                            onOpen = { openInBrowser(context, repo.htmlUrl) },
                            onFavorite = { viewModel.addFavorite(repo, selectedAccountId) },
                            onStar = { starred -> selectedAccountId?.let { viewModel.star(it, repo, starred) } },
                            onWatch = { watching -> selectedAccountId?.let { viewModel.watch(it, repo, watching) } },
                            onFork = { selectedAccountId?.let { viewModel.fork(it, repo) } },
                        )
                    }
                } else if (selectedExploreTab == ExploreTab.ISSUES) {
                    if (searched && exploreIssues.isEmpty() && !loading) {
                        item { Text("No issues found.") }
                    }
                    items(exploreIssues, key = { "ei-${it.repository}-${it.number}-${it.htmlUrl}" }) { issue ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(13.dp)) {
                                Text(
                                    "#${issue.number} ${issue.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    buildString {
                                        issue.repository?.let { append("$it · ") }
                                        append("${issue.state} · ${issue.author}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { openInBrowser(context, issue.htmlUrl) }) { Text("Open") }
                                }
                            }
                        }
                    }
                } else {
                    if (searched && exploreUsers.isEmpty() && !loading) {
                        item { Text(if (selectedExploreTab == ExploreTab.ORGS) "No organizations found." else "No users found.") }
                    }
                    items(exploreUsers, key = { "eu-$selectedExploreTab-${it.login}" }) { user ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(user.avatarUrl, user.login, size = 36.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(user.login, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(user.type, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = {
                                    selectedAccountId?.let { onOpenProfile(it, user.login) }
                                        ?: openInBrowser(context, user.htmlUrl)
                                }) { Text("Profile") }
                                TextButton(onClick = { openInBrowser(context, user.htmlUrl) }) { Text("Open") }
                            }
                        }
                    }
                }
            } else {
                val account = selectedAccount
                if (account == null) {
                    item { InfoBanner("Add an account in Accounts to browse and manage its repositories.") }
                } else if (!account.hasToken) {
                    item { InfoBanner("This account has no read token. Set its token under Accounts first.") }
                } else {
                    item(key = "source-tabs") {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RepoListSource.entries.forEach { option ->
                                FilterChip(
                                    selected = selectedSource == option,
                                    onClick = { source = option.name },
                                    label = { Text(option.label) },
                                )
                            }
                        }
                    }
                    if (selectedSource == RepoListSource.MOST_VISITED) {
                        val visited = favorites.mapNotNull { fav ->
                            visits[fav.id]?.let { stat -> fav to stat }
                        }.sortedWith(compareByDescending<Pair<org.pianojockl.giteahub.data.model.Favorite, org.pianojockl.giteahub.data.VisitStat>> { it.second.count }
                            .thenByDescending { it.second.lastVisitedAt })
                        if (visited.isEmpty()) {
                            item { Text("No visited favorites yet. Open a repository to record visits.") }
                        }
                        items(visited, key = { "mv-${it.first.id}" }) { (fav, stat) ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${fav.owner}/${fav.repo}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("${stat.count} visit(s) · ${relativeTime(stat.lastVisitedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { onOpenFavorite(fav.id) }) { Text("Open") }
                                }
                            }
                        }
                    } else {
                        item(key = "account-filters") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedTextField(
                                    value = filterQuery,
                                    onValueChange = { filterQuery = it },
                                    label = { Text("Filter by name, description or topic") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    RepoFilter.entries.forEach { option ->
                                        FilterChip(
                                            selected = selectedFilter == option,
                                            onClick = { repoFilter = option.name },
                                            label = { Text(option.label) },
                                        )
                                    }
                                }
                                if (account.kind == ForgeKind.GITEA) {
                                    TextButton(onClick = { showUnadopted = true }) { Text("Adopt unadopted repositories (admin)") }
                                }
                            }
                        }
                        if (errorMessage != null) {
                            item(key = "error") { ErrorBanner(errorMessage) }
                        }
                        val q = filterQuery.trim()
                        val filtered = accountRepos.filter { repo ->
                            val matchesQuery = q.isEmpty() || repo.owner.contains(q, true) || repo.repo.contains(q, true) ||
                                repo.description.contains(q, true) || repo.topics.any { it.contains(q, true) }
                            val matchesFilter = when (selectedFilter) {
                                RepoFilter.ALL -> true
                                RepoFilter.TOPICS -> repo.topics.isNotEmpty()
                                RepoFilter.ARCHIVED -> repo.isArchived
                                RepoFilter.TEMPLATES -> repo.isTemplate
                            }
                            matchesQuery && matchesFilter
                        }
                        if (!loading && filtered.isEmpty()) {
                            item { Text("No repositories match these filters.") }
                        }
                        items(filtered, key = { "ar-${it.owner}/${it.repo}" }) { repo ->
                            RepoActionCard(
                                repo = repo,
                                source = selectedSource,
                                accountId = account.id,
                                actionState = actionStates["${account.id}|${repo.owner}/${repo.repo}"],
                                busy = loading,
                                onProbeState = { viewModel.loadState(account.id, repo) },
                                onOpen = { openInBrowser(context, repo.htmlUrl) },
                                onFavorite = { viewModel.addFavorite(repo, account.id) },
                                onStar = { starred -> viewModel.star(account.id, repo, starred) },
                                onWatch = { watching -> viewModel.watch(account.id, repo, watching) },
                                onFork = { viewModel.fork(account.id, repo) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoActionCard(
    repo: RepoCandidate,
    source: RepoListSource?,
    accountId: Long?,
    actionState: RepoActionState?,
    busy: Boolean,
    onProbeState: () -> Unit,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
    onStar: (Boolean) -> Unit,
    onWatch: (Boolean) -> Unit,
    onFork: () -> Unit,
) {
    LaunchedEffect(accountId, repo.owner, repo.repo) {
        if (accountId != null) onProbeState()
    }
    val starred = actionState?.starred ?: (source == RepoListSource.STARRED)
    val watched = actionState?.watching ?: (source == RepoListSource.WATCHED)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 13.dp, end = 8.dp, top = 11.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${repo.owner}/${repo.repo}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        buildString {
                            append("★ ${repo.stars} · Forks ${repo.forks}")
                            repo.language?.let { append(" · $it") }
                            if (repo.isArchived) append(" · archived")
                            if (repo.isFork) append(" · fork")
                            if (repo.isPrivate) append(" · private")
                            if (repo.isTemplate) append(" · template")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (repo.description.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(repo.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (repo.topics.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(repo.topics.take(4).joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onOpen) { Text("Open") }
                TextButton(onClick = onFavorite, enabled = accountId != null) { Text("Favorite") }
                TextButton(onClick = { onStar(!starred) }, enabled = !busy && accountId != null) { Text(if (starred) "Unstar" else "Star") }
                TextButton(onClick = { onWatch(!watched) }, enabled = !busy && accountId != null) { Text(if (watched) "Unwatch" else "Watch") }
                TextButton(onClick = onFork, enabled = !busy && accountId != null) { Text("Fork") }
            }
        }
    }
}

@Composable
private fun CreateRepositoryDialog(
    onDismiss: () -> Unit,
    onCreate: (String?, String, String, Boolean) -> Unit,
) {
    var owner by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var private by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create repository") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = owner, onValueChange = { owner = it }, label = { Text("Owner (optional)") }, placeholder = { Text("Blank = your account; or an organization") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Repository name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description (optional)") }, minLines = 1, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Private repository", modifier = Modifier.weight(1f))
                    Switch(checked = private, onCheckedChange = { private = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(owner.trim().takeIf { it.isNotEmpty() }, name.trim(), description.trim(), private) }, enabled = name.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
