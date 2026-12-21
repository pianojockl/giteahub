package org.pianojockl.giteahub

import android.app.Application
import android.content.Context
import org.pianojockl.giteahub.data.AccountRepository
import org.pianojockl.giteahub.data.CacheManager
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.VisitStore
import org.pianojockl.giteahub.data.backup.BackupManager
import org.pianojockl.giteahub.data.db.GiteaHubDatabase
import org.pianojockl.giteahub.data.forge.ForgeApiFactory
import org.pianojockl.giteahub.data.offline.OfflineStore
import org.pianojockl.giteahub.data.settings.SettingsRepository

class GiteaHubApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Process-wide dependencies. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings = SettingsRepository(appContext)
    private val database = GiteaHubDatabase.create(appContext)
    val apiFactory = ForgeApiFactory()
    val offline = OfflineStore(appContext, database)
    val accounts = AccountRepository(database.accountDao(), database.favoriteDao(), apiFactory)
    val repositories = RepositoryStore(database, accounts, apiFactory, offline)
    val cacheManager = CacheManager(database)
    val backup = BackupManager(appContext, database, settings)
    val visits = VisitStore(appContext)
}
