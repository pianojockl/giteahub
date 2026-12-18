package org.pianojockl.giteahub

import android.content.Context
import org.pianojockl.giteahub.data.AccountRepository
import org.pianojockl.giteahub.data.RepositoryStore
import org.pianojockl.giteahub.data.db.GiteaHubDatabase
import org.pianojockl.giteahub.data.forge.ForgeApiFactory
import org.pianojockl.giteahub.data.settings.SettingsRepository

/** Process-wide dependencies. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings = SettingsRepository(appContext)
    private val database = GiteaHubDatabase.create(appContext)
    val apiFactory = ForgeApiFactory()
    val accounts = AccountRepository(database.accountDao(), database.favoriteDao(), apiFactory)
    val repositories = RepositoryStore(database, accounts, apiFactory)
}
