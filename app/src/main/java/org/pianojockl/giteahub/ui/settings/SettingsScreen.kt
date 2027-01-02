@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.settings

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    dynamicColor: Boolean,
    cacheLimitMb: Int,
    onThemeMode: (AppThemeMode) -> Unit,
    onAccent: (AppAccent) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onCacheLimitMb: (Int) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenOffline: () -> Unit,
    backupMessage: String?,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onBackupMessageShown: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showLicenses by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) onExportBackup(uri) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) pendingImport = uri }

    LaunchedEffect(backupMessage) {
        backupMessage?.let {
            snackbarHostState.showSnackbar(it)
            onBackupMessageShown()
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Restore backup?") },
            text = {
                Text(
                    "Settings, favorites, accounts, and local drafts from this backup will be merged with " +
                        "what is already on this device. Existing favorites and accounts are kept. Tokens and " +
                        "offline snapshots are not part of backups; restored accounts need their tokens entered again.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImport = null
                        onImportBackup(uri)
                    },
                ) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) { Text("Cancel") }
            },
        )
    }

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
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item {
                    SettingsCard(title = "Material You") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Use system dynamic colours instead of Catppuccin",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(checked = dynamicColor, onCheckedChange = onDynamicColor)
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
                SettingsCard(title = "Storage & cache") {
                    Text(
                        "See how much space directory, file, date, history and diff caches use, and clear them individually.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "File & image cache limit (LRU)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(32, 64, 128, 256, 512).forEach { mb ->
                            FilterChip(
                                selected = cacheLimitMb == mb,
                                onClick = { onCacheLimitMb(mb) },
                                label = { Text("$mb MB") },
                            )
                        }
                    }
                    TextButton(onClick = onOpenStorage) { Text("Manage storage & cache") }
                }
            }
            item {
                SettingsCard(title = "Backup & restore") {
                    Text(
                        "Export settings, favorites, account details and local drafts as JSON. Tokens, offline copies " +
                            "and cached files are not included; re-enter tokens for restored accounts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row {
                        TextButton(onClick = { exportLauncher.launch("giteahub-backup.json") }) {
                            Text("Export backup")
                        }
                        TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                            Text("Restore backup")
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
                        "Dashboard, adaptive navigation, Explore, notifications with exact deep links, profiles, " +
                            "repository browsing/management, Markdown issues/PRs/releases with comments, issue creation, " +
                            "close/reopen, PR merge and checks, commit status, Gitea wiki, deep links, branch ZIP and " +
                            "release asset downloads, remembered branch/tag, cache limits, AMOLED theme, search/filter, " +
                            "file finder, backup/restore and editing are implemented. Possible future work: inline PR " +
                            "review comments, offline multi-branch snapshots, tablet list-detail layouts and string localization.",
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
    AppThemeMode.AMOLED -> "AMOLED Black (dark)"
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
