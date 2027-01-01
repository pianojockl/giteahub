package org.pianojockl.giteahub

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pianojockl.giteahub.data.settings.AppAccent
import org.pianojockl.giteahub.data.settings.AppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import org.pianojockl.giteahub.data.DeepLinkParser
import org.pianojockl.giteahub.ui.GiteaHubNavHost
import org.pianojockl.giteahub.ui.theme.GiteaHubTheme

class MainActivity : ComponentActivity() {

    private val pendingLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only consume the launch link once; rotations/theme changes must not re-open it.
        if (savedInstanceState == null) pendingLink.value = sharedLinkFrom(intent)

        val container = (application as GiteaHubApp).container

        setContent {
            val themeMode by container.settings.themeMode.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.SYSTEM,
            )
            val accent by container.settings.accent.collectAsStateWithLifecycle(
                initialValue = AppAccent.MAUVE,
            )
            val dynamicColor by container.settings.dynamicColor.collectAsStateWithLifecycle(
                initialValue = false,
            )
            val deepLink by pendingLink.collectAsStateWithLifecycle()
            GiteaHubTheme(
                mode = themeMode,
                accent = accent,
                dynamicColor = dynamicColor,
                systemDark = isSystemInDarkTheme(),
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    GiteaHubNavHost(
                        container = container,
                        deepLink = deepLink,
                        onDeepLinkHandled = { pendingLink.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingLink.value = sharedLinkFrom(intent)
    }

    private fun sharedLinkFrom(intent: Intent?): String? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.dataString
        Intent.ACTION_SEND ->
            if (intent.type?.startsWith("text/") == true) {
                DeepLinkParser.extractUrlFromSharedText(intent.getStringExtra(Intent.EXTRA_TEXT))
            } else {
                null
            }
        else -> null
    }
}
