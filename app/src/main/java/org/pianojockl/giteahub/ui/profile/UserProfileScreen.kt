@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.profile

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.UserProfile
import org.pianojockl.giteahub.ui.components.Avatar
import org.pianojockl.giteahub.ui.components.EmptyState
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner
import org.pianojockl.giteahub.ui.components.LinkMenuButton
import org.pianojockl.giteahub.ui.components.LinkMenuCopyItem
import org.pianojockl.giteahub.ui.components.LoadingBox
import org.pianojockl.giteahub.ui.components.openInBrowser

data class ProfileState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val profile: UserProfile? = null,
    val repos: List<RepoCandidate> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val reposError: String? = null,
    val message: String? = null,
)

class UserProfileViewModel(
    private val repositories: RepositoryStore,
    private val accountId: Long,
    private val login: String,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = _state.asStateFlow()

    init { load() }

    fun load() = fetch(refreshing = false)

    fun refresh() {
        if (_state.value.loading || _state.value.refreshing) return
        fetch(refreshing = true)
    }

    private fun fetch(refreshing: Boolean) {
        val previous = _state.value
        _state.value = if (refreshing) previous.copy(refreshing = true, error = null) else ProfileState(loading = true)
        viewModelScope.launch {
            val profile = runCatching { repositories.getUserProfile(accountId, login) }
            val repos = runCatching { repositories.getUserRepositories(accountId, login, 1) }
            profile.onSuccess { user ->
                val repoResult = repos.getOrNull()
                _state.value = ProfileState(
                    loading = false,
                    profile = user,
                    repos = repoResult.orEmpty(),
                    page = 1,
                    hasMore = (repoResult?.size ?: 0) >= PAGE_SIZE,
                    reposError = repos.exceptionOrNull()?.let { friendlyMessage(it) },
                )
            }.onFailure {
                _state.value = ProfileState(loading = false, error = friendlyMessage(it))
            }
        }
    }

    fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || !current.hasMore) return
        val nextPage = current.page + 1
        _state.value = current.copy(loadingMore = true)
        viewModelScope.launch {
            repositories.getUserRepositories(accountId, login, nextPage)
                .onSuccess { more ->
                    val previous = _state.value
                    _state.value = previous.copy(
                        loadingMore = false,
                        repos = previous.repos + more,
                        page = nextPage,
                        hasMore = more.size >= PAGE_SIZE,
                    )
                }
                .onFailure {
                    _state.value = _state.value.copy(loadingMore = false, reposError = friendlyMessage(it))
                }
        }
    }

    fun addFavorite(repo: RepoCandidate) {
        viewModelScope.launch {
            repositories.addFavoriteFromRepo(repo, accountId)
                .onSuccess { _state.value = _state.value.copy(message = "Added ${repo.owner}/${repo.repo} to favorites.") }
                .onFailure { _state.value = _state.value.copy(message = friendlyMessage(it)) }
        }
    }

    fun dismissMessage() {
        _state.value = _state.value.copy(message = null)
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun UserProfileScreen(
    viewModel: UserProfileViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.profile?.let { it.displayName ?: it.login } ?: "Profile",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    state.profile?.let { profile ->
                        LinkMenuButton(
                            url = profile.htmlUrl.takeIf { it.isNotBlank() },
                            copyItems = if (profile.htmlUrl.isNotBlank()) {
                                listOf(LinkMenuCopyItem("Copy profile URL", profile.htmlUrl))
                            } else emptyList(),
                        )
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            val profile = state.profile
            when {
                state.loading && profile == null -> LoadingBox(label = "Loading profile…")
                state.error != null && profile == null -> Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.error?.let { ErrorBanner(it) }
                    TextButton(onClick = viewModel::load) { Text("Try again") }
                }
                profile == null -> EmptyState(title = "Profile unavailable", body = "No profile was returned by the forge.")
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "profile") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(15.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Avatar(profile.avatarUrl, profile.login, size = 64.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            profile.displayName ?: profile.login,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            "@${profile.login} · ${if (profile.isOrganization) "Organization" else "User"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                profile.bio?.let {
                                    Spacer(Modifier.height(8.dp))
                                    Text(it, style = MaterialTheme.typography.bodyMedium)
                                }
                                val facts = buildList {
                                    profile.location?.let { add("Location: $it") }
                                    profile.company?.let { add("Company: $it") }
                                    profile.blog?.let { add("Web: $it") }
                                    add("${profile.followers} followers · ${profile.following} following")
                                    if (profile.publicRepos > 0L) add("${profile.publicRepos} repositories")
                                }
                                if (facts.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        facts.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    profile.htmlUrl.takeIf { it.isNotBlank() }?.let { url ->
                                        TextButton(onClick = { openInBrowser(context, url) }) { Text("Open in browser") }
                                    }
                                }
                            }
                        }
                    }
                    state.error?.let { err ->
                        item(key = "refresh-error") { ErrorBanner(err) }
                    }
                    state.reposError?.let { err ->
                        item(key = "repos-error") { ErrorBanner(err) }
                    }
                    item(key = "repos-header") {
                        Text(
                            "Repositories (${state.repos.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (state.repos.isEmpty() && !state.loading) {
                        item(key = "repos-empty") {
                            InfoBanner("No public repositories were returned for ${profile.login}.")
                        }
                    }
                    items(state.repos, key = { "${it.owner}/${it.repo}" }) { repo ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(13.dp)) {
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
                                        if (repo.isPrivate) append(" · private")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (repo.description.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        repo.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(onClick = { openInBrowser(context, repo.htmlUrl) }) { Text("Open") }
                                    TextButton(onClick = { viewModel.addFavorite(repo) }) { Text("Favorite") }
                                }
                            }
                        }
                    }
                    if (state.hasMore || state.loadingMore) {
                        item(key = "repos-more") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                TextButton(onClick = viewModel::loadMore, enabled = !state.loadingMore) {
                                    Text(if (state.loadingMore) "Loading…" else "Load more repositories")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
