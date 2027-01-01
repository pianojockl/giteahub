package org.pianojockl.giteahub.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.settings.AppAccent
import org.pianojockl.giteahub.data.settings.AppThemeMode
import org.pianojockl.giteahub.ui.theme.GiteaHubTheme
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun errorBannerShowsMessageAndRetryCallback() {
        var retried = false
        compose.setContent {
            GiteaHubTheme(mode = AppThemeMode.MOCHA, accent = AppAccent.MAUVE) {
                ErrorBanner("Something failed", onRetry = { retried = true })
            }
        }
        compose.onNodeWithText("Something failed").assertIsDisplayed()
        compose.onNodeWithText("Retry").performClick()
        assertTrue(retried)
    }

    @Test
    fun avatarWithoutUrlShowsInitial() {
        compose.setContent {
            GiteaHubTheme(mode = AppThemeMode.MOCHA, accent = AppAccent.MAUVE) {
                Avatar(url = null, name = "alice", size = 32.dp)
            }
        }
        compose.onNodeWithText("A").assertIsDisplayed()
    }

    @Test
    fun emptyStateAndForgeBadgeRender() {
        compose.setContent {
            GiteaHubTheme(mode = AppThemeMode.LATTE, accent = AppAccent.TEAL) {
                androidx.compose.foundation.layout.Column {
                    ForgeBadge(ForgeKind.GITHUB)
                    EmptyState(title = "Nothing here", body = "Try again later")
                }
            }
        }
        compose.onNodeWithText("GitHub").assertIsDisplayed()
        compose.onNodeWithText("Nothing here").assertIsDisplayed()
        compose.onNodeWithText("Try again later").assertIsDisplayed()
    }
}
