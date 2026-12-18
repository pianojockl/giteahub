package org.pianojockl.giteahub.ui

import android.util.Base64
import androidx.compose.runtime.Composable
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
import org.pianojockl.giteahub.ui.accounts.AccountsScreen
import org.pianojockl.giteahub.ui.accounts.AccountsViewModel
import org.pianojockl.giteahub.ui.add.AddFavoriteScreen
import org.pianojockl.giteahub.ui.add.AddFavoriteViewModel
import org.pianojockl.giteahub.ui.favorites.FavoritesScreen
import org.pianojockl.giteahub.ui.favorites.FavoritesViewModel
import org.pianojockl.giteahub.ui.file.FileScreen
import org.pianojockl.giteahub.ui.file.FileViewModel
import org.pianojockl.giteahub.ui.repo.RepoScreen
import org.pianojockl.giteahub.ui.repo.RepoViewModel
import org.pianojockl.giteahub.ui.settings.SettingsScreen
import org.pianojockl.giteahub.ui.settings.SettingsViewModel

private const val ROUTE_FAVORITES = "favorites"
private const val ROUTE_ADD = "add"
private const val ROUTE_ACCOUNTS = "accounts"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_REPO = "repo/{favoriteId}"
private const val ROUTE_FILE = "file/{favoriteId}/{pathToken}"
private const val ARG_FAVORITE_ID = "favoriteId"
private const val ARG_PATH_TOKEN = "pathToken"

private fun repoRoute(favoriteId: Long): String = "repo/$favoriteId"

private fun fileRoute(favoriteId: Long, path: String): String =
    "file/$favoriteId/${encodePathToken(path)}"

private fun encodePathToken(path: String): String =
    Base64.encodeToString(
        path.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
    )

private fun decodePathToken(token: String): String = runCatching {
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
                viewModelFactory { initializer { FavoritesViewModel(container.repositories) } }
            }
            val viewModel: FavoritesViewModel = viewModel(factory = factory)
            val favorites by viewModel.favorites.collectAsStateWithLifecycle()
            val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
            val message by viewModel.message.collectAsStateWithLifecycle()
            val removed by viewModel.removed.collectAsStateWithLifecycle()

            FavoritesScreen(
                favorites = favorites,
                refreshing = refreshing,
                message = message,
                removed = removed,
                onRefreshStale = viewModel::refreshIfStale,
                onRefresh = viewModel::refresh,
                onAdd = { navController.navigate(ROUTE_ADD) },
                onOpen = { navController.navigate(repoRoute(it.id)) },
                onRemove = viewModel::remove,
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
            val stars by viewModel.stars.collectAsStateWithLifecycle()
            val starsLoading by viewModel.starsLoading.collectAsStateWithLifecycle()
            val starsError by viewModel.starsError.collectAsStateWithLifecycle()
            val addedStars by viewModel.addedStars.collectAsStateWithLifecycle()
            val starBusy by viewModel.starBusy.collectAsStateWithLifecycle()
            val starMessage by viewModel.starMessage.collectAsStateWithLifecycle()

            AddFavoriteScreen(
                accounts = accounts,
                adding = adding,
                error = error,
                added = added,
                stars = stars,
                starsLoading = starsLoading,
                starsError = starsError,
                addedStars = addedStars,
                starBusy = starBusy,
                starMessage = starMessage,
                onAddUrl = viewModel::addFromUrl,
                onLoadStars = viewModel::loadStars,
                onAddStar = viewModel::addStar,
                onClearError = viewModel::clearError,
                onClearStarMessage = viewModel::clearStarMessage,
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
            val error by viewModel.error.collectAsStateWithLifecycle()
            val message by viewModel.message.collectAsStateWithLifecycle()
            val addedEvent by viewModel.addedEvent.collectAsStateWithLifecycle()

            AccountsScreen(
                accounts = accounts,
                adding = adding,
                error = error,
                message = message,
                addedEvent = addedEvent,
                onAdd = viewModel::add,
                onDelete = viewModel::delete,
                onClearMessages = viewModel::clearMessages,
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_SETTINGS) {
            val factory = remember(container) {
                viewModelFactory { initializer { SettingsViewModel(container.settings) } }
            }
            val viewModel: SettingsViewModel = viewModel(factory = factory)
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val accent by viewModel.accent.collectAsStateWithLifecycle()

            SettingsScreen(
                themeMode = themeMode,
                accent = accent,
                onThemeMode = viewModel::setThemeMode,
                onAccent = viewModel::setAccent,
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
                    initializer { RepoViewModel(container.repositories, favoriteId) }
                }
            }
            val viewModel: RepoViewModel = viewModel(factory = factory)
            val favorite by viewModel.favorite.collectAsStateWithLifecycle()
            val path by viewModel.path.collectAsStateWithLifecycle()
            val entries by viewModel.entries.collectAsStateWithLifecycle()
            val loading by viewModel.loading.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val tab by viewModel.tab.collectAsStateWithLifecycle()
            val readme by viewModel.readme.collectAsStateWithLifecycle()

            RepoScreen(
                favorite = favorite,
                path = path,
                entries = entries,
                loading = loading,
                error = error,
                tab = tab,
                readme = readme,
                loadImage = { p -> container.repositories.readFile(favoriteId, p) },
                onLoadDirectory = viewModel::loadDirectory,
                onSelectTab = viewModel::selectTab,
                onOpenFile = { p -> navController.navigate(fileRoute(favoriteId, p)) },
                onGoUp = { viewModel.goUp() },
                onRefresh = viewModel::refresh,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_FILE,
            arguments = listOf(
                navArgument(ARG_FAVORITE_ID) { type = NavType.LongType },
                navArgument(ARG_PATH_TOKEN) { type = NavType.StringType },
            ),
        ) { entry ->
            val favoriteId = entry.arguments?.getLong(ARG_FAVORITE_ID) ?: 0L
            val path = decodePathToken(entry.arguments?.getString(ARG_PATH_TOKEN).orEmpty())
            val factory = remember(container, favoriteId, path) {
                viewModelFactory {
                    initializer { FileViewModel(container.repositories, favoriteId, path) }
                }
            }
            val viewModel: FileViewModel = viewModel(factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()

            FileScreen(
                path = path,
                state = state,
                loadFile = { p -> container.repositories.readFile(favoriteId, p) },
                onOpenFile = { p -> navController.navigate(fileRoute(favoriteId, p)) },
                onRetry = viewModel::load,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
