package org.pianojockl.giteahub

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import org.pianojockl.giteahub.data.AccountRepository
import org.pianojockl.giteahub.data.CacheManager
import org.pianojockl.giteahub.data.RefStore
import org.pianojockl.giteahub.data.FileCacheStore
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.VisitStore
import org.pianojockl.giteahub.data.backup.BackupManager
import org.pianojockl.giteahub.data.db.GiteaHubDatabase
import org.pianojockl.giteahub.data.forge.ForgeApiFactory
import org.pianojockl.giteahub.data.offline.OfflineStore
import org.pianojockl.giteahub.data.settings.SettingsRepository

class GiteaHubApp : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory()) }
            .crossfade(true)
            .build()
}

/** Process-wide dependencies. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings = SettingsRepository(appContext)
    private val database = GiteaHubDatabase.create(appContext)
    val apiFactory = ForgeApiFactory()
    val offline = OfflineStore(appContext, database)
    val fileCache = FileCacheStore(java.io.File(appContext.filesDir, "file-cache"))
    val accounts = AccountRepository(database.accountDao(), database.favoriteDao(), apiFactory)
    val repositories = RepositoryStore(database, accounts, apiFactory, offline, fileCache, settings)
    val cacheManager = CacheManager(database, fileCache)
    val backup = BackupManager(appContext, database, settings)
    val visits = VisitStore(appContext)
    val refs = RefStore(appContext)
}
