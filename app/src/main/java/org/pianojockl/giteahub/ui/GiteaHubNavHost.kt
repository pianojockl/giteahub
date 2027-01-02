package org.pianojockl.giteahub.ui

import android.util.Base64
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import kotlinx.coroutines.flow.first
import org.pianojockl.giteahub.data.DeepLinkDestination
import org.pianojockl.giteahub.data.DeepLinkParser
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.pianojockl.giteahub.AppContainer
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.ui.accounts.AccountsScreen
import org.pianojockl.giteahub.ui.accounts.AccountsViewModel
import org.pianojockl.giteahub.ui.add.AddFavoriteScreen
import org.pianojockl.giteahub.ui.add.AddFavoriteViewModel
import org.pianojockl.giteahub.ui.commit.CommitScreen
import org.pianojockl.giteahub.ui.commit.CommitViewModel
import org.pianojockl.giteahub.ui.browse.BrowseScreen
import org.pianojockl.giteahub.ui.browse.BrowseViewModel
import org.pianojockl.giteahub.ui.dashboard.DashboardScreen
import org.pianojockl.giteahub.ui.dashboard.DashboardViewModel
import org.pianojockl.giteahub.ui.issues.IssueDetailScreen
import org.pianojockl.giteahub.ui.issues.IssueDetailViewModel
import org.pianojockl.giteahub.ui.issues.IssuesScreen
import org.pianojockl.giteahub.ui.issues.IssuesViewModel
import org.pianojockl.giteahub.ui.manage.RepoSettingsScreen
import org.pianojockl.giteahub.ui.manage.RepoSettingsViewModel
import org.pianojockl.giteahub.ui.pulls.PullRequestDetailScreen
import org.pianojockl.giteahub.ui.pulls.PullRequestDetailViewModel
import org.pianojockl.giteahub.ui.pulls.PullRequestsScreen
import org.pianojockl.giteahub.ui.pulls.PullRequestsViewModel
import org.pianojockl.giteahub.ui.releases.ReleasesScreen
import org.pianojockl.giteahub.ui.releases.ReleasesViewModel
import org.pianojockl.giteahub.ui.edit.CreateFileScreen
import org.pianojockl.giteahub.ui.edit.CreateFileViewModel
import org.pianojockl.giteahub.ui.edit.EditScreen
import org.pianojockl.giteahub.ui.edit.EditViewModel
import org.pianojockl.giteahub.ui.favorites.FavoritesScreen
import org.pianojockl.giteahub.ui.favorites.FavoritesViewModel
import org.pianojockl.giteahub.ui.file.FileScreen
import org.pianojockl.giteahub.ui.file.FileViewModel
import org.pianojockl.giteahub.ui.history.FileHistoryScreen
import org.pianojockl.giteahub.ui.history.FileHistoryViewModel
import org.pianojockl.giteahub.ui.notifications.NotificationsScreen
import org.pianojockl.giteahub.ui.notifications.NotificationsViewModel
import org.pianojockl.giteahub.ui.offline.OfflineScreen
import org.pianojockl.giteahub.ui.offline.OfflineViewModel
import org.pianojockl.giteahub.ui.pdf.rememberPdfOpener
import org.pianojockl.giteahub.ui.profile.UserProfileScreen
import org.pianojockl.giteahub.ui.profile.UserProfileViewModel
import org.pianojockl.giteahub.ui.repo.RepoScreen
import org.pianojockl.giteahub.ui.repo.RepoViewModel
import org.pianojockl.giteahub.ui.settings.SettingsScreen
import org.pianojockl.giteahub.ui.storage.StorageScreen
import org.pianojockl.giteahub.ui.storage.StorageViewModel
import org.pianojockl.giteahub.ui.settings.SettingsViewModel
import org.pianojockl.giteahub.ui.wiki.WikiScreen
import org.pianojockl.giteahub.ui.wiki.WikiViewModel

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_FAVORITES = "favorites"
private const val ROUTE_BROWSE = "browse?accountId={accountId}&accountMode={accountMode}"
private const val ROUTE_RELEASES = "releases/{favoriteId}"
private const val ROUTE_WIKI = "wiki/{favoriteId}"
private const val ROUTE_ISSUES = "issues/{favoriteId}"
private const val ROUTE_ISSUE = "issue/{favoriteId}/{number}"
private const val ROUTE_PULLS = "pulls/{favoriteId}"
private const val ROUTE_PULL = "pull/{favoriteId}/{number}"
private const val ROUTE_REPO_SETTINGS = "reposettings/{favoriteId}"
private const val ROUTE_NOTIFICATIONS = "notifications"
private const val ROUTE_PROFILE = "profile/{accountId}/{loginToken}"
private const val ROUTE_ADD = "add?url={urlToken}"
private const val ROUTE_ACCOUNTS = "accounts"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_OFFLINE = "offline"
private const val ROUTE_STORAGE = "storage"
private const val ROUTE_REPO = "repo/{favoriteId}"
private const val ROUTE_FILE = "file/{favoriteId}/{refToken}/{pathToken}"
private const val ROUTE_COMMIT = "commit/{favoriteId}/{sha}"
private const val ROUTE_EDIT = "edit/{favoriteId}/{refToken}/{pathToken}"
private const val ROUTE_FILE_HISTORY = "filehistory/{favoriteId}/{refToken}/{pathToken}"
private const val ROUTE_CREATE_FILE = "create/{favoriteId}/{refToken}"
private const val ARG_FAVORITE_ID = "favoriteId"
private const val ARG_REF_TOKEN = "refToken"
private const val ARG_PATH_TOKEN = "pathToken"
private const val ARG_SHA = "sha"
private const val ARG_NUMBER = "number"
private const val ARG_ACCOUNT_ID = "accountId"
private const val ARG_ACCOUNT_MODE = "accountMode"
private const val ARG_URL_TOKEN = "urlToken"
private const val ARG_LOGIN_TOKEN = "loginToken"
private const val FILE_EDITED_SIGNAL = "file_edited"
private const val REPO_CHANGED_SIGNAL = "repo_changed"

private fun repoRoute(favoriteId: Long): String = "repo/$favoriteId"

private fun addRoute(url: String? = null): String =
    if (url.isNullOrBlank()) "add" else "add?url=${encodeToken(url)}"

private fun browseRoute(accountId: Long? = null, accountMode: Boolean = false): String =
    "browse?accountId=${accountId ?: -1L}&accountMode=$accountMode"

private fun releasesRoute(favoriteId: Long): String = "releases/$favoriteId"
private fun wikiRoute(favoriteId: Long): String = "wiki/$favoriteId"
private fun issuesRoute(favoriteId: Long): String = "issues/$favoriteId"
private fun issueRoute(favoriteId: Long, number: Long): String = "issue/$favoriteId/$number"
private fun pullsRoute(favoriteId: Long): String = "pulls/$favoriteId"
private fun pullRoute(favoriteId: Long, number: Long): String = "pull/$favoriteId/$number"
private fun repoSettingsRoute(favoriteId: Long): String = "reposettings/$favoriteId"
private fun notificationsRoute(): String = ROUTE_NOTIFICATIONS
private fun profileRoute(accountId: Long, login: String): String =
    "profile/$accountId/${encodeToken(login)}"

private fun fileRoute(favoriteId: Long, ref: String, path: String): String =
    "file/$favoriteId/${encodeToken(ref)}/${encodeToken(path)}"

private fun commitRoute(favoriteId: Long, sha: String): String = "commit/$favoriteId/$sha"

private fun editRoute(favoriteId: Long, ref: String, path: String): String =
    "edit/$favoriteId/${encodeToken(ref)}/${encodeToken(path)}"

private fun fileHistoryRoute(favoriteId: Long, ref: String, path: String): String =
    "filehistory/$favoriteId/${encodeToken(ref)}/${encodeToken(path)}"

private fun createFileRoute(favoriteId: Long, ref: String): String =
    "create/$favoriteId/${encodeToken(ref)}"

private fun encodeToken(value: String): String =
    Base64.encodeToString(
        value.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
    )

private fun decodeToken(token: String): String = runCatching {
    String(
        Base64.decode(token, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
        Charsets.UTF_8,
    )
}.getOrDefault("")

private data class TopLevelDestination(val route: String, val label: String, val icon: ImageVector)

private val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(ROUTE_DASHBOARD, "Dashboard", Icons.Filled.Home),
    TopLevelDestination(ROUTE_FAVORITES, "Favorites", Icons.Filled.MenuBook),
    TopLevelDestination(ROUTE_BROWSE, "Explore", Icons.Filled.Explore),
    TopLevelDestination(ROUTE_OFFLINE, "Offline", Icons.Filled.CloudDownload),
    TopLevelDestination(ROUTE_SETTINGS, "Settings", Icons.Filled.Settings),
)

private fun routeForFavorite(favoriteId: Long, url: String): String {
    val destination = DeepLinkParser.parse(url)?.destination
    return when (destination) {
        is DeepLinkDestination.Issue -> issueRoute(favoriteId, destination.number)
        is DeepLinkDestination.PullRequest -> pullRoute(favoriteId, destination.number)
        is DeepLinkDestination.File -> fileRoute(favoriteId, destination.ref, destination.path)
        is DeepLinkDestination.Commit -> commitRoute(favoriteId, destination.sha)
        DeepLinkDestination.Releases -> releasesRoute(favoriteId)
        DeepLinkDestination.Issues -> issuesRoute(favoriteId)
        DeepLinkDestination.Pulls -> pullsRoute(favoriteId)
        else -> repoRoute(favoriteId)
    }
}

@Composable
fun GiteaHubNavHost(
    container: AppContainer,
    deepLink: String? = null,
    onDeepLinkHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(deepLink) {
        val link = deepLink ?: return@LaunchedEffect
        try {
            // Wait until NavHost has installed its graph before navigating.
            navController.currentBackStackEntryFlow.first()
            val favorite = container.repositories.findFavoriteByUrl(link)
            if (favorite != null) {
                navController.navigate(routeForFavorite(favorite.id, link))
            } else {
                navController.navigate(addRoute(link))
            }
        } finally {
            // Clear only after navigation; clearing earlier cancelled this coroutine
            // while the suspend repository lookup was still running.
            onDeepLinkHandled()
        }
    }
    val currentRoute = backStackEntry?.destination?.route
    val showTopLevel = TOP_LEVEL_DESTINATIONS.any { it.route == currentRoute }
    val openTopLevel: (String) -> Unit = { route ->
        val target = if (route == ROUTE_BROWSE) browseRoute() else route
        navController.navigate(target) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                if (showTopLevel) {
                    NavigationRail {
                        TOP_LEVEL_DESTINATIONS.forEach { destination ->
                            NavigationRailItem(
                                selected = currentRoute == destination.route,
                                onClick = { openTopLevel(destination.route) },
                                icon = { Icon(destination.icon, contentDescription = destination.label) },
                                label = { Text(destination.label) },
                            )
                        }
                    }
                }
                AppNavGraph(navController, container, Modifier.weight(1f).fillMaxSize())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                AppNavGraph(navController, container, Modifier.weight(1f).fillMaxSize())
                if (showTopLevel) {
                    NavigationBar {
                        TOP_LEVEL_DESTINATIONS.forEach { destination ->
                            NavigationBarItem(
                                selected = currentRoute == destination.route,
                                onClick = { openTopLevel(destination.route) },
                                icon = { Icon(destination.icon, contentDescription = destination.label) },
                                label = { Text(destination.label) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavGraph(
    navController: NavHostController,
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_DASHBOARD,
        modifier = modifier,
    ) {
        composable(ROUTE_DASHBOARD) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer {
                        DashboardViewModel(container.repositories, container.offline, container.visits)
                    }
                }
            }
            val viewModel: DashboardViewModel = viewModel(factory = factory)
            DashboardScreen(
                viewModel = viewModel,
                onOpenFavorites = { navController.navigate(ROUTE_FAVORITES) },
                onOpenRepo = { navController.navigate(repoRoute(it.id)) },
                onOpenExplore = { navController.navigate(browseRoute()) },
                onOpenOffline = { navController.navigate(ROUTE_OFFLINE) },
                onOpenAccounts = { navController.navigate(ROUTE_ACCOUNTS) },
                onOpenNotifications = { navController.navigate(notificationsRoute()) },
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
            )
        }

        composable(
            route = ROUTE_BROWSE,
            arguments = listOf(
                navArgument(ARG_ACCOUNT_ID) { type = NavType.LongType; defaultValue = -1L },
                navArgument(ARG_ACCOUNT_MODE) { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            val initialAccountId = (entry.arguments?.getLong(ARG_ACCOUNT_ID) ?: -1L).takeIf { it > 0L }
            val initialAccountMode = entry.arguments?.getBoolean(ARG_ACCOUNT_MODE) ?: false
            val factory = remember(container) {
                viewModelFactory {
                    initializer {
                        BrowseViewModel(container.repositories, container.accounts, container.visits)
                    }
                }
            }
            val viewModel: BrowseViewModel = viewModel(factory = factory)
            BrowseScreen(
                viewModel = viewModel,
                initialAccountId = initialAccountId,
                initialAccountMode = initialAccountMode,
                onOpenFavorite = { navController.navigate(repoRoute(it)) },
                onOpenProfile = { accountId, login -> navController.navigate(profileRoute(accountId, login)) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_FAVORITES) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer {
                        FavoritesViewModel(container.repositories, container.settings, container.offline)
                    }
                }
            }
            val viewModel: FavoritesViewModel = viewModel(factory = factory)
            val favorites by viewModel.favorites.collectAsStateWithLifecycle()
            val sortField by viewModel.sortField.collectAsStateWithLifecycle()
            val sortDirection by viewModel.sortDirection.collectAsStateWithLifecycle()
            val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
            val message by viewModel.message.collectAsStateWithLifecycle()
            val removed by viewModel.removed.collectAsStateWithLifecycle()
            val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()

            FavoritesScreen(
                favorites = favorites,
                sortField = sortField,
                sortDirection = sortDirection,
                refreshing = refreshing,
                message = message,
                removed = removed,
                onSortFieldChange = viewModel::setSortField,
                onSortDirectionChange = viewModel::setSortDirection,
                onRefreshStale = viewModel::refreshIfStale,
                onRefresh = viewModel::refresh,
                onAdd = { navController.navigate(addRoute()) },
                onOpen = { navController.navigate(repoRoute(it.id)) },
                onRemove = viewModel::remove,
                onUndoRemove = viewModel::undoRemove,
                snapshots = snapshots,
                onDownloadOffline = viewModel::downloadOffline,
                onCancelOffline = viewModel::cancelOffline,
                onRemoveOffline = viewModel::removeOffline,
                onOpenOffline = { navController.navigate(ROUTE_OFFLINE) },
                onOpenAccounts = { navController.navigate(ROUTE_ACCOUNTS) },
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                onOpenDashboard = {
                    navController.navigate(ROUTE_DASHBOARD) {
                        popUpTo(ROUTE_DASHBOARD) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onOpenExplore = { navController.navigate(browseRoute()) },
                onMessageShown = viewModel::dismissMessage,
                onRemovedShown = viewModel::dismissRemoved,
            )
        }

        composable(
            route = ROUTE_ADD,
            arguments = listOf(
                navArgument(ARG_URL_TOKEN) { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val initialUrl = decodeToken(entry.arguments?.getString(ARG_URL_TOKEN).orEmpty())
            val factory = remember(container) {
                viewModelFactory {
                    initializer { AddFavoriteViewModel(container.repositories, container.accounts) }
                }
            }
            val viewModel: AddFavoriteViewModel = viewModel(factory = factory)
            val accounts by viewModel.accounts.collectAsStateWithLifecycle()
            val adding by viewModel.adding.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val added by viewModel.added.collectAsStateWithLifecycle()
            val candidates by viewModel.candidates.collectAsStateWithLifecycle()
            val candidatesLoading by viewModel.candidatesLoading.collectAsStateWithLifecycle()
            val candidatesError by viewModel.candidatesError.collectAsStateWithLifecycle()
            val addedCandidates by viewModel.addedCandidates.collectAsStateWithLifecycle()
            val candidateBusy by viewModel.candidateBusy.collectAsStateWithLifecycle()
            val candidateMessage by viewModel.candidateMessage.collectAsStateWithLifecycle()

            AddFavoriteScreen(
                accounts = accounts,
                adding = adding,
                error = error,
                added = added,
                candidates = candidates,
                candidatesLoading = candidatesLoading,
                candidatesError = candidatesError,
                addedCandidates = addedCandidates,
                candidateBusy = candidateBusy,
                candidateMessage = candidateMessage,
                onAddUrl = viewModel::addFromUrl,
                onLoadCandidates = viewModel::loadCandidates,
                onAddCandidate = viewModel::addCandidate,
                onClearError = viewModel::clearError,
                onClearCandidateMessage = viewModel::clearCandidateMessage,
                onAdded = { navController.popBackStack() },
                onBack = { navController.popBackStack() },
                initialUrl = initialUrl,
            )
        }

        composable(ROUTE_ACCOUNTS) {
            val factory = remember(container) {
                viewModelFactory { initializer { AccountsViewModel(container.accounts) } }
            }
            val viewModel: AccountsViewModel = viewModel(factory = factory)
            val accounts by viewModel.accounts.collectAsStateWithLifecycle()
            val adding by viewModel.adding.collectAsStateWithLifecycle()
            val updatingWrite by viewModel.updatingWrite.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val message by viewModel.message.collectAsStateWithLifecycle()
            val addedEvent by viewModel.addedEvent.collectAsStateWithLifecycle()
            val writeEvent by viewModel.writeEvent.collectAsStateWithLifecycle()

            AccountsScreen(
                accounts = accounts,
                adding = adding,
                updatingWrite = updatingWrite,
                error = error,
                message = message,
                addedEvent = addedEvent,
                writeEvent = writeEvent,
                onAdd = viewModel::add,
                onSetWriteToken = viewModel::setWriteToken,
                onSetReadToken = viewModel::setReadToken,
                onDelete = viewModel::delete,
                onClearMessages = viewModel::clearMessages,
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_SETTINGS) {
            val factory = remember(container) {
                viewModelFactory { initializer { SettingsViewModel(container.settings, container.backup) } }
            }
            val viewModel: SettingsViewModel = viewModel(factory = factory)
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val accent by viewModel.accent.collectAsStateWithLifecycle()
            val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
            val cacheLimitMb by viewModel.cacheLimitMb.collectAsStateWithLifecycle()
            val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()

            SettingsScreen(
                themeMode = themeMode,
                accent = accent,
                dynamicColor = dynamicColor,
                cacheLimitMb = cacheLimitMb,
                onThemeMode = viewModel::setThemeMode,
                onAccent = viewModel::setAccent,
                onDynamicColor = viewModel::setDynamicColor,
                onCacheLimitMb = viewModel::setCacheLimitMb,
                onOpenStorage = { navController.navigate(ROUTE_STORAGE) },
                onOpenOffline = { navController.navigate(ROUTE_OFFLINE) },
                backupMessage = backupMessage,
                onExportBackup = viewModel::exportBackup,
                onImportBackup = viewModel::importBackup,
                onBackupMessageShown = viewModel::dismissBackupMessage,
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_STORAGE) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { StorageViewModel(container.cacheManager, container.offline) }
                }
            }
            val viewModel: StorageViewModel = viewModel(factory = factory)
            StorageScreen(
                viewModel = viewModel,
                onOpenOffline = { navController.navigate(ROUTE_OFFLINE) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_OFFLINE) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { OfflineViewModel(container.repositories, container.offline) }
                }
            }
            val viewModel: OfflineViewModel = viewModel(factory = factory)
            OfflineScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_REPO,
            arguments = listOf(navArgument(ARG_FAVORITE_ID) { type = NavType.LongType }),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val factory = remember(container, favoriteId) {
                viewModelFactory {
                    initializer {
                        RepoViewModel(container.repositories, container.settings, favoriteId, container.visits, container.refs)
                    }
                }
            }
            val viewModel: RepoViewModel = viewModel(factory = factory)
            val favorite by viewModel.favorite.collectAsStateWithLifecycle()
            val ref by viewModel.currentRef.collectAsStateWithLifecycle()
            val path by viewModel.path.collectAsStateWithLifecycle()
            val entries by viewModel.entries.collectAsStateWithLifecycle()
            val loading by viewModel.loading.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val datesLoading by viewModel.datesLoading.collectAsStateWithLifecycle()
            val datesError by viewModel.datesError.collectAsStateWithLifecycle()
            val sortField by viewModel.sortField.collectAsStateWithLifecycle()
            val sortDirection by viewModel.sortDirection.collectAsStateWithLifecycle()
            val tab by viewModel.tab.collectAsStateWithLifecycle()
            val readme by viewModel.readme.collectAsStateWithLifecycle()
            val refs by viewModel.refs.collectAsStateWithLifecycle()
            val refsLoading by viewModel.refsLoading.collectAsStateWithLifecycle()
            val refsError by viewModel.refsError.collectAsStateWithLifecycle()
            val commits by viewModel.commits.collectAsStateWithLifecycle()
            val commitsLoading by viewModel.commitsLoading.collectAsStateWithLifecycle()
            val commitsLoadingMore by viewModel.commitsLoadingMore.collectAsStateWithLifecycle()
            val commitsError by viewModel.commitsError.collectAsStateWithLifecycle()
            val hasMoreCommits by viewModel.hasMoreCommits.collectAsStateWithLifecycle()
            val repoChanged by entry.savedStateHandle
                .getStateFlow(REPO_CHANGED_SIGNAL, 0L)
                .collectAsStateWithLifecycle()
            val treeEntries by viewModel.treeEntries.collectAsStateWithLifecycle()
            val treeLoading by viewModel.treeLoading.collectAsStateWithLifecycle()
            val treeError by viewModel.treeError.collectAsStateWithLifecycle()
            val treeTruncated by viewModel.treeTruncated.collectAsStateWithLifecycle()
            val canWrite by viewModel.canWrite.collectAsStateWithLifecycle()
            val repositoryDetails by viewModel.repositoryDetails.collectAsStateWithLifecycle()
            val languages by viewModel.languages.collectAsStateWithLifecycle()
            val dataOrigin by viewModel.dataOrigin.collectAsStateWithLifecycle()
            val branchBusy by viewModel.branchBusy.collectAsStateWithLifecycle()
            val branchError by viewModel.branchError.collectAsStateWithLifecycle()
            val branchMessage by viewModel.branchMessage.collectAsStateWithLifecycle()
            LaunchedEffect(repoChanged) {
                if (repoChanged > 0L) viewModel.onRepositoryChanged()
            }
            val openPdf = rememberPdfOpener(container.repositories, favoriteId, ref)

            RepoScreen(
                favorite = favorite,
                ref = ref,
                path = path,
                repositoryDetails = repositoryDetails,
                languages = languages,
                dataOrigin = dataOrigin,
                entries = entries,
                loading = loading,
                error = error,
                datesLoading = datesLoading,
                datesError = datesError,
                sortField = sortField,
                sortDirection = sortDirection,
                readme = readme,
                tab = tab,
                refs = refs,
                refsLoading = refsLoading,
                refsError = refsError,
                commits = commits,
                commitsLoading = commitsLoading,
                commitsLoadingMore = commitsLoadingMore,
                commitsError = commitsError,
                hasMoreCommits = hasMoreCommits,
                treeEntries = treeEntries,
                treeLoading = treeLoading,
                treeError = treeError,
                treeTruncated = treeTruncated,
                onLoadTree = viewModel::loadTree,
                canWrite = canWrite,
                branchBusy = branchBusy,
                branchError = branchError,
                branchMessage = branchMessage,
                onNewFile = { navController.navigate(createFileRoute(favoriteId, ref)) },
                onUploadFile = { navController.navigate(createFileRoute(favoriteId, ref)) },
                onCreateBranch = viewModel::createBranch,
                onDeleteBranch = viewModel::deleteBranch,
                onClearBranchMessage = viewModel::clearBranchMessage,
                loadImage = { p -> container.repositories.readFile(favoriteId, p, ref) },
                saveArchive = { out ->
                    container.repositories.streamArchive(favoriteId, ref) { input ->
                        input.copyTo(out, 64 * 1024)
                    }
                },
                onLoadDirectory = viewModel::loadDirectory,
                onSelectTab = viewModel::selectTab,
                onOpenFile = { p ->
                    if (FileTypes.isPdf(p)) {
                        openPdf(p)
                    } else {
                        navController.navigate(fileRoute(favoriteId, ref, p))
                    }
                },
                onOpenPdf = openPdf,
                onOpenReleases = { navController.navigate(releasesRoute(favoriteId)) },
                onOpenWiki = { navController.navigate(wikiRoute(favoriteId)) },
                onOpenIssues = { navController.navigate(issuesRoute(favoriteId)) },
                onOpenPullRequests = { navController.navigate(pullsRoute(favoriteId)) },
                onOpenRepoSettings = { navController.navigate(repoSettingsRoute(favoriteId)) },
                onOpenCommit = { sha -> navController.navigate(commitRoute(favoriteId, sha)) },
                onGoUp = { viewModel.goUp() },
                onRefresh = viewModel::refresh,
                onBack = { navController.popBackStack() },
                onSortFieldChange = viewModel::setSortField,
                onSortDirectionChange = viewModel::setSortDirection,
                onLoadRefs = viewModel::loadRefs,
                onSelectRef = viewModel::selectRef,
                onLoadMoreCommits = { viewModel.loadCommits(reset = false) },
                onRetryCommits = { viewModel.loadCommits(reset = true) },
            )
        }

        composable(
            route = ROUTE_FILE,
            arguments = listOf(
                navArgument(ARG_FAVORITE_ID) { type = NavType.LongType },
                navArgument(ARG_REF_TOKEN) { type = NavType.StringType },
                navArgument(ARG_PATH_TOKEN) { type = NavType.StringType },
            ),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val ref = decodeToken(entry.arguments?.getString(ARG_REF_TOKEN).orEmpty())
            val path = decodeToken(entry.arguments?.getString(ARG_PATH_TOKEN).orEmpty())
            val factory = remember(container, favoriteId, ref, path) {
                viewModelFactory {
                    initializer { FileViewModel(container.repositories, favoriteId, ref, path) }
                }
            }
            val viewModel: FileViewModel = viewModel(factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()
            val canEdit by viewModel.canEdit.collectAsStateWithLifecycle()
            val webUrl by viewModel.webUrl.collectAsStateWithLifecycle()
            val refreshSignal by entry.savedStateHandle
                .getStateFlow(FILE_EDITED_SIGNAL, 0L)
                .collectAsStateWithLifecycle()
            val openPdf = rememberPdfOpener(container.repositories, favoriteId, ref)
            LaunchedEffect(refreshSignal) {
                if (refreshSignal > 0L) {
                    viewModel.load(force = true)
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        REPO_CHANGED_SIGNAL,
                        System.currentTimeMillis(),
                    )
                }
            }

            FileScreen(
                ref = ref,
                path = path,
                state = state,
                loadFile = { p -> container.repositories.readFile(favoriteId, p, ref) },
                streamFile = { sink ->
                    container.repositories.streamFile(favoriteId, ref, path) { input -> sink(input) }
                },
                canEdit = canEdit,
                webUrl = webUrl,
                onEdit = { navController.navigate(editRoute(favoriteId, ref, path)) },
                onOpenHistory = { navController.navigate(fileHistoryRoute(favoriteId, ref, path)) },
                onOpenPdf = { openPdf(path) },
                onOpenFile = { p ->
                    if (FileTypes.isPdf(p)) {
                        openPdf(p)
                    } else {
                        navController.navigate(fileRoute(favoriteId, ref, p))
                    }
                },
                onDeleteFile = { message ->
                    container.repositories.deleteFile(favoriteId, ref, path, message).map { Unit }
                },
                onDeleted = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        REPO_CHANGED_SIGNAL,
                        System.currentTimeMillis(),
                    )
                    navController.popBackStack()
                },
                onRetry = { viewModel.load(force = true) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_CREATE_FILE,
            arguments = listOf(
                navArgument(ARG_FAVORITE_ID) { type = NavType.LongType },
                navArgument(ARG_REF_TOKEN) { type = NavType.StringType },
            ),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val requestedRef = decodeToken(entry.arguments?.getString(ARG_REF_TOKEN).orEmpty())
            val factory = remember(container, favoriteId, requestedRef) {
                viewModelFactory {
                    initializer {
                        CreateFileViewModel(container.repositories, favoriteId, requestedRef)
                    }
                }
            }
            val viewModel: CreateFileViewModel = viewModel(factory = factory)
            CreateFileScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onCommitted = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        REPO_CHANGED_SIGNAL,
                        System.currentTimeMillis(),
                    )
                    navController.popBackStack()
                },
            )
        }

        composable(
            route = ROUTE_FILE_HISTORY,
            arguments = listOf(
                navArgument(ARG_FAVORITE_ID) { type = NavType.LongType },
                navArgument(ARG_REF_TOKEN) { type = NavType.StringType },
                navArgument(ARG_PATH_TOKEN) { type = NavType.StringType },
            ),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val ref = decodeToken(entry.arguments?.getString(ARG_REF_TOKEN).orEmpty())
            val path = decodeToken(entry.arguments?.getString(ARG_PATH_TOKEN).orEmpty())
            val factory = remember(container, favoriteId, ref, path) {
                viewModelFactory {
                    initializer {
                        FileHistoryViewModel(container.repositories, favoriteId, ref, path)
                    }
                }
            }
            val viewModel: FileHistoryViewModel = viewModel(factory = factory)
            FileHistoryScreen(
                ref = ref,
                path = path,
                viewModel = viewModel,
                onOpenCommit = { sha -> navController.navigate(commitRoute(favoriteId, sha)) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_EDIT,
            arguments = listOf(
                navArgument(ARG_FAVORITE_ID) { type = NavType.LongType },
                navArgument(ARG_REF_TOKEN) { type = NavType.StringType },
                navArgument(ARG_PATH_TOKEN) { type = NavType.StringType },
            ),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val requestedRef = decodeToken(entry.arguments?.getString(ARG_REF_TOKEN).orEmpty())
            val path = decodeToken(entry.arguments?.getString(ARG_PATH_TOKEN).orEmpty())
            val factory = remember(container, favoriteId, requestedRef, path) {
                viewModelFactory {
                    initializer {
                        EditViewModel(container.repositories, favoriteId, requestedRef, path)
                    }
                }
            }
            val viewModel: EditViewModel = viewModel(factory = factory)
            EditScreen(
                viewModel = viewModel,
                path = path,
                onBack = { navController.popBackStack() },
                onCommitted = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        FILE_EDITED_SIGNAL,
                        System.currentTimeMillis(),
                    )
                    navController.popBackStack()
                },
            )
        }

        composable(
            route = ROUTE_WIKI,
            arguments = listOf(navArgument(ARG_FAVORITE_ID) { type = NavType.LongType }),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val factory = remember(container, favoriteId) {
                viewModelFactory { initializer { WikiViewModel(container.repositories, favoriteId) } }
            }
            val viewModel: WikiViewModel = viewModel(factory = factory)
            WikiScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

        composable(
            route = ROUTE_RELEASES,
            arguments = listOf(navArgument(ARG_FAVORITE_ID) { type = NavType.LongType }),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val factory = remember(container, favoriteId) {
                viewModelFactory { initializer { ReleasesViewModel(container.repositories, favoriteId) } }
            }
            val viewModel: ReleasesViewModel = viewModel(factory = factory)
            ReleasesScreen(
                viewModel = viewModel,
                saveAsset = { asset, out ->
                    container.repositories.streamReleaseAsset(favoriteId, asset) { input ->
                        input.copyTo(out, 64 * 1024)
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_ISSUES,
            arguments = listOf(navArgument(ARG_FAVORITE_ID) { type = NavType.LongType }),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val factory = remember(container, favoriteId) {
                viewModelFactory { initializer { IssuesViewModel(container.repositories, favoriteId) } }
            }
            val viewModel: IssuesViewModel = viewModel(factory = factory)
            IssuesScreen(
                viewModel = viewModel,
                onOpenIssue = { number -> navController.navigate(issueRoute(favoriteId, number)) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_ISSUE,
            arguments = listOf(
                navArgument(ARG_FAVORITE_ID) { type = NavType.LongType },
                navArgument(ARG_NUMBER) { type = NavType.LongType },
            ),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val number = entry.arguments?.getLong(ARG_NUMBER) ?: 0L
            val factory = remember(container, favoriteId, number) {
                viewModelFactory { initializer { IssueDetailViewModel(container.repositories, favoriteId, number) } }
            }
            val viewModel: IssueDetailViewModel = viewModel(factory = factory)
            IssueDetailScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

        composable(
            route = ROUTE_PULLS,
            arguments = listOf(navArgument(ARG_FAVORITE_ID) { type = NavType.LongType }),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val factory = remember(container, favoriteId) {
                viewModelFactory { initializer { PullRequestsViewModel(container.repositories, favoriteId) } }
            }
            val viewModel: PullRequestsViewModel = viewModel(factory = factory)
            PullRequestsScreen(
                viewModel = viewModel,
                onOpenPull = { number -> navController.navigate(pullRoute(favoriteId, number)) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_PULL,
            arguments = listOf(
                navArgument(ARG_FAVORITE_ID) { type = NavType.LongType },
                navArgument(ARG_NUMBER) { type = NavType.LongType },
            ),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val number = entry.arguments?.getLong(ARG_NUMBER) ?: 0L
            val factory = remember(container, favoriteId, number) {
                viewModelFactory { initializer { PullRequestDetailViewModel(container.repositories, favoriteId, number) } }
            }
            val viewModel: PullRequestDetailViewModel = viewModel(factory = factory)
            PullRequestDetailScreen(
                viewModel = viewModel,
                onOpenCommit = { sha -> navController.navigate(commitRoute(favoriteId, sha)) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_REPO_SETTINGS,
            arguments = listOf(navArgument(ARG_FAVORITE_ID) { type = NavType.LongType }),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val factory = remember(container, favoriteId) {
                viewModelFactory { initializer { RepoSettingsViewModel(container.repositories, favoriteId) } }
            }
            val viewModel: RepoSettingsViewModel = viewModel(factory = factory)
            RepoSettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onRepoChanged = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        REPO_CHANGED_SIGNAL,
                        System.currentTimeMillis(),
                    )
                },
                onDeleted = {
                    navController.navigate(ROUTE_FAVORITES) {
                        popUpTo(ROUTE_DASHBOARD) { inclusive = false }
                    }
                },
            )
        }

        composable(ROUTE_NOTIFICATIONS) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { NotificationsViewModel(container.repositories, container.accounts.accounts, container.repositories.favorites) }
                }
            }
            val viewModel: NotificationsViewModel = viewModel(factory = factory)
            NotificationsScreen(
                viewModel = viewModel,
                onOpenNotification = { favoriteId, url -> navController.navigate(routeForFavorite(favoriteId, url)) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_PROFILE,
            arguments = listOf(
                navArgument(ARG_ACCOUNT_ID) { type = NavType.LongType },
                navArgument(ARG_LOGIN_TOKEN) { type = NavType.StringType },
            ),
        ) { entry ->
            val accountId = entry.arguments?.getLong(ARG_ACCOUNT_ID) ?: 0L
            val login = decodeToken(entry.arguments?.getString(ARG_LOGIN_TOKEN).orEmpty())
            val factory = remember(container, accountId, login) {
                viewModelFactory {
                    initializer { UserProfileViewModel(container.repositories, accountId, login) }
                }
            }
            val viewModel: UserProfileViewModel = viewModel(factory = factory)
            UserProfileScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_COMMIT,
            arguments = listOf(
                navArgument(ARG_FAVORITE_ID) { type = NavType.LongType },
                navArgument(ARG_SHA) { type = NavType.StringType },
            ),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val sha = entry.arguments?.getString(ARG_SHA).orEmpty()
            val factory = remember(container, favoriteId, sha) {
                viewModelFactory {
                    initializer { CommitViewModel(container.repositories, favoriteId, sha) }
                }
            }
            val viewModel: CommitViewModel = viewModel(factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()

            CommitScreen(
                sha = sha,
                state = state,
                onRetry = viewModel::load,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
