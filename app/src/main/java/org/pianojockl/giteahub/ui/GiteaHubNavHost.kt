package org.pianojockl.giteahub.ui

import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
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
import org.pianojockl.giteahub.ui.offline.OfflineScreen
import org.pianojockl.giteahub.ui.offline.OfflineViewModel
import org.pianojockl.giteahub.ui.pdf.rememberPdfOpener
import org.pianojockl.giteahub.ui.repo.RepoScreen
import org.pianojockl.giteahub.ui.repo.RepoViewModel
import org.pianojockl.giteahub.ui.settings.SettingsScreen
import org.pianojockl.giteahub.ui.storage.StorageScreen
import org.pianojockl.giteahub.ui.storage.StorageViewModel
import org.pianojockl.giteahub.ui.settings.SettingsViewModel

private const val ROUTE_FAVORITES = "favorites"
private const val ROUTE_ADD = "add"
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
private const val FILE_EDITED_SIGNAL = "file_edited"
private const val REPO_CHANGED_SIGNAL = "repo_changed"

private fun repoRoute(favoriteId: Long): String = "repo/$favoriteId"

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

@Composable
fun GiteaHubNavHost(container: AppContainer, modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = ROUTE_FAVORITES,
        modifier = modifier,
    ) {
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
                onAdd = { navController.navigate(ROUTE_ADD) },
                onOpen = { navController.navigate(repoRoute(it.id)) },
                onRemove = viewModel::remove,
                snapshots = snapshots,
                onDownloadOffline = viewModel::downloadOffline,
                onCancelOffline = viewModel::cancelOffline,
                onRemoveOffline = viewModel::removeOffline,
                onOpenOffline = { navController.navigate(ROUTE_OFFLINE) },
                onOpenAccounts = { navController.navigate(ROUTE_ACCOUNTS) },
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                onMessageShown = viewModel::dismissMessage,
                onRemovedShown = viewModel::dismissRemoved,
            )
        }

        composable(ROUTE_ADD) {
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
            val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()

            SettingsScreen(
                themeMode = themeMode,
                accent = accent,
                onThemeMode = viewModel::setThemeMode,
                onAccent = viewModel::setAccent,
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
                        RepoViewModel(container.repositories, container.settings, favoriteId)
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
