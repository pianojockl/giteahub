package org.pianojockl.giteahub.data.settings

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRepositoryTest {

    @Test
    fun cacheLimitAndDynamicColorPersistAndRoundTripThroughBackup() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("giteahub_settings", Context.MODE_PRIVATE).edit().clear().commit()
        val settings = SettingsRepository(context)
        assertEquals(64, settings.cacheLimitMb.value)
        assertFalse(settings.dynamicColor.value)

        settings.setCacheLimitMb(128)
        settings.setDynamicColor(true)
        assertEquals(128, settings.cacheLimitMb.value)
        assertTrue(settings.dynamicColor.value)

        val snapshot = settings.snapshot()
        assertEquals("128", snapshot["cache_limit_mb"])
        assertEquals("true", snapshot["dynamic_color"])

        settings.setCacheLimitMb(512)
        val restored = SettingsRepository(context)
        restored.restore(mapOf("cache_limit_mb" to "32", "dynamic_color" to "false", "theme_mode" to "AMOLED"))
        assertEquals(32, restored.cacheLimitMb.value)
        assertFalse(restored.dynamicColor.value)
        assertEquals(AppThemeMode.AMOLED, restored.themeMode.value)
    }
}
