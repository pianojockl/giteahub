@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.pianojockl.giteahub.BuildConfig
import org.pianojockl.giteahub.data.settings.AppAccent
import org.pianojockl.giteahub.data.settings.AppThemeMode

@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    accent: AppAccent,
    onThemeMode: (AppThemeMode) -> Unit,
    onAccent: (AppAccent) -> Unit,
    onOpenOffline: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showLicenses by remember { mutableStateOf(false) }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text("Open-source licenses") },
            text = {
                Text(
                    "GiteaHub is free software under the Apache License 2.0.\n\n" +
                        "It uses AndroidX, Jetpack Compose, Material 3, Room, Kotlin, kotlinx.coroutines, " +
                        "kotlinx.serialization, OkHttp, Markwon and Highlights, all under Apache-2.0. " +
                        "JUnit (tests only) is under EPL-1.0.\n\n" +
                        "Full notices are included in THIRD_PARTY_NOTICES.md in the source repository. " +
                        "GiteaHub has no ads, analytics or telemetry.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) { Text("Close") }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsCard(title = "Theme") {
                    AppThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onThemeMode(mode) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = themeMode == mode, onClick = { onThemeMode(mode) })
                            Text(themeLabel(mode), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item {
                SettingsCard(title = "Accent colour") {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppAccent.entries.forEach { option ->
                            FilterChip(
                                selected = accent == option,
                                onClick = { onAccent(option) },
                                label = { Text(accentLabel(option)) },
                            )
                        }
                    }
                }
            }
            item {
                SettingsCard(title = "Offline copies") {
                    Text(
                        "Download favorites for reading without a connection and manage the storage they use.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onOpenOffline) { Text("Manage offline copies") }
                }
            }
            item {
                SettingsCard(title = "About") {
                    Text(
                        "GiteaHub ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "A read-only reading client for Gitea/Forgejo and GitHub repositories. " +
                            "Favorites are stored locally; tokens stay encrypted on this device and are never sent anywhere else. " +
                            "Repository content is untrusted: GiteaHub does not run repository scripts or HTML.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { showLicenses = true }) { Text("Open-source licenses") }
                }
            }
            item {
                SettingsCard(title = "Roadmap") {
                    Text(
                        "All initial roadmap items are implemented: offline snapshots, cached History, large-file streaming, " +
                            "Markdown heading anchors and opt-in editing with conflict-safe commits. Possible future work: " +
                            "jumping to anchors across files, creating/deleting files, and pull requests.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

private fun themeLabel(mode: AppThemeMode): String = when (mode) {
    AppThemeMode.SYSTEM -> "Follow system (Latte in light, Mocha in dark)"
    AppThemeMode.LATTE -> "Latte (light)"
    AppThemeMode.MOCHA -> "Mocha (dark)"
    AppThemeMode.MACCHIATO -> "Macchiato (dark)"
    AppThemeMode.FRAPPE -> "Frappé (dark)"
}

private fun accentLabel(accent: AppAccent): String = when (accent) {
    AppAccent.MAUVE -> "Mauve"
    AppAccent.TEAL -> "Teal"
    AppAccent.SKY -> "Sky"
    AppAccent.GREEN -> "Green"
    AppAccent.PEACH -> "Peach"
    AppAccent.PINK -> "Pink"
    AppAccent.LAVENDER -> "Lavender"
    AppAccent.ROSEWATER -> "Rosewater"
    AppAccent.FLAMINGO -> "Flamingo"
}
