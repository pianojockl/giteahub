package org.pianojockl.giteahub

import android.app.Application
import android.content.Context
import org.pianojockl.giteahub.data.settings.SettingsRepository

class GiteaHubApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    val settings = SettingsRepository(context.applicationContext)
}
