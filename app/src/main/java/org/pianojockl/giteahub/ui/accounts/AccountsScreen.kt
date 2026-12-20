@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.giteahub.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.ForgeBadge
import org.pianojockl.giteahub.ui.components.InfoBanner

@Composable
fun AccountsScreen(
    accounts: List<Account>,
    adding: Boolean,
    updatingWrite: Boolean,
    error: String?,
    message: String?,
    addedEvent: Long,
    writeEvent: Long,
    onAdd: (ForgeKind, String, String, String?) -> Unit,
    onSetWriteToken: (Long, String?) -> Unit,
    onSetReadToken: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onClearMessages: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var kind by remember { mutableStateOf(ForgeKind.GITHUB) }
    var serverUrl by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var tokenVisible by remember { mutableStateOf(false) }
    var writeToken by remember { mutableStateOf("") }
    var writeTokenVisible by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Account?>(null) }
    var editingAccess by remember { mutableStateOf<Account?>(null) }
    var editWriteToken by remember { mutableStateOf("") }
    var editWriteVisible by remember { mutableStateOf(false) }
    var settingReadTokenFor by remember { mutableStateOf<Account?>(null) }
    var readTokenInput by remember { mutableStateOf("") }
    var readTokenVisible by remember { mutableStateOf(false) }

    LaunchedEffect(addedEvent) {
        if (addedEvent > 0L) {
            token = ""
            tokenVisible = false
            writeToken = ""
            writeTokenVisible = false
        }
    }
    LaunchedEffect(writeEvent) {
        if (writeEvent > 0L) {
            editingAccess = null
            editWriteToken = ""
            editWriteVisible = false
            settingReadTokenFor = null
            readTokenInput = ""
            readTokenVisible = false
        }
    }

    settingReadTokenFor?.let { account ->
        AlertDialog(
            onDismissRequest = { if (!updatingWrite) settingReadTokenFor = null },
            title = { Text("Set read token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Account @${account.username} (${account.kind.label}) has no read token stored " +
                            "(for example after restoring a backup). Enter a token for this account to use it again. " +
                            "The token is validated and encrypted with the Android Keystore.",
                    )
                    OutlinedTextField(
                        value = readTokenInput,
                        onValueChange = { readTokenInput = it },
                        label = { Text("Access token") },
                        singleLine = true,
                        visualTransformation = if (readTokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { readTokenVisible = !readTokenVisible }) {
                                Icon(
                                    if (readTokenVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (readTokenVisible) "Hide token" else "Show token",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) ErrorBanner(error)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onSetReadToken(account.id, readTokenInput) },
                    enabled = !updatingWrite && readTokenInput.isNotBlank(),
                ) { Text(if (updatingWrite) "Checking…" else "Save & verify") }
            },
            dismissButton = {
                TextButton(onClick = { settingReadTokenFor = null }, enabled = !updatingWrite) { Text("Cancel") }
            },
        )
    }

    editingAccess?.let { account ->
        AlertDialog(
            onDismissRequest = { if (!updatingWrite) editingAccess = null },
            title = { Text(if (account.canWrite) "Write access" else "Enable editing") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Account @${account.username} (${account.kind.label}). Editing is read-only unless you " +
                            "provide a separate write token. The token is validated against this account and encrypted " +
                            "with the Android Keystore; it is only used when you commit an edit.",
                    )
                    Text(
                        if (account.kind == ForgeKind.GITHUB) {
                            "GitHub: fine-grained token with Contents read/write (or classic token with repo scope)."
                        } else {
                            "Gitea: token with repository read/write access."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = editWriteToken,
                        onValueChange = { editWriteToken = it },
                        label = { Text("Write token") },
                        singleLine = true,
                        visualTransformation = if (editWriteVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { editWriteVisible = !editWriteVisible }) {
                                Icon(
                                    if (editWriteVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (editWriteVisible) "Hide token" else "Show token",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) ErrorBanner(error)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onSetWriteToken(account.id, editWriteToken) },
                    enabled = !updatingWrite && editWriteToken.isNotBlank(),
                ) { Text(if (updatingWrite) "Checking…" else "Save & verify") }
            },
            dismissButton = {
                Row {
                    if (account.canWrite) {
                        TextButton(
                            onClick = { onSetWriteToken(account.id, null) },
                            enabled = !updatingWrite,
                        ) { Text("Disable editing") }
                    }
                    TextButton(onClick = { editingAccess = null }, enabled = !updatingWrite) { Text("Cancel") }
                }
            },
        )
    }

    pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove account?") },
            text = {
                Text(
                    "@${account.username} (${account.kind.label}) will be removed and its token deleted. " +
                        "Favorites stay in your list; private repositories will need an account again.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDelete(account.id)
                    },
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Accounts", fontWeight = FontWeight.SemiBold) },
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
                InfoBanner(
                    "Accounts are optional for public repositories. Tokens are encrypted with a key in the " +
                        "Android Keystore, never leave this device, and are only sent to the forge they belong to.",
                )
            }
            if (accounts.isNotEmpty()) {
                item {
                    Text("Connected accounts", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                items(accounts, key = { it.id }) { account ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("@${account.username}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    ForgeBadge(account.kind)
                                }
                                Text(
                                    account.serverUrl.removePrefix("https://").removePrefix("http://"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    when {
                                        !account.hasToken -> "Token missing · enter a read token to use this account"
                                        account.canWrite -> "Read + write · editing enabled"
                                        else -> "Read-only account"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        !account.hasToken -> MaterialTheme.colorScheme.error
                                        account.canWrite -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            if (account.hasToken) {
                                TextButton(
                                    onClick = {
                                        onClearMessages()
                                        editWriteToken = ""
                                        editWriteVisible = false
                                        editingAccess = account
                                    },
                                ) {
                                    Text(if (account.canWrite) "Write: on" else "Write: off")
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        onClearMessages()
                                        readTokenInput = ""
                                        readTokenVisible = false
                                        settingReadTokenFor = account
                                    },
                                ) {
                                    Text("Set token")
                                }
                            }
                            IconButton(onClick = { pendingDelete = account }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove account", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            item {
                Text("Add an account", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ForgeKind.entries.forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = { kind = option; onClearMessages() },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
            if (kind == ForgeKind.GITEA) {
                item {
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it; if (error != null) onClearMessages() },
                        label = { Text("Gitea server URL") },
                        placeholder = { Text("https://gitea.example.com") },
                        supportingText = { Text("HTTPS only. A sub-path such as /gitea is supported.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it; if (error != null) onClearMessages() },
                    label = { Text("Access token") },
                    singleLine = true,
                    visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { tokenVisible = !tokenVisible }) {
                            Icon(
                                if (tokenVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (tokenVisible) "Hide token" else "Show token",
                            )
                        }
                    },
                    supportingText = {
                        Text(
                            if (kind == ForgeKind.GITHUB) {
                                "Fine-grained PAT with read-only Contents and Metadata access (Starring read is optional for star import). Classic token: repo."
                            } else {
                                "Gitea token with repository read access."
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedTextField(
                    value = writeToken,
                    onValueChange = { writeToken = it; if (error != null) onClearMessages() },
                    label = { Text("Write token (optional, enables editing)") },
                    singleLine = true,
                    visualTransformation = if (writeTokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { writeTokenVisible = !writeTokenVisible }) {
                            Icon(
                                if (writeTokenVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (writeTokenVisible) "Hide write token" else "Show write token",
                            )
                        }
                    },
                    supportingText = {
                        Text(
                            if (kind == ForgeKind.GITHUB) {
                                "Opt-in for editing: fine-grained Contents read/write access (or classic repo scope). Leave empty for a read-only account."
                            } else {
                                "Opt-in for editing: Gitea token with repository write access. Leave empty for a read-only account."
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (error != null) {
                item { ErrorBanner(error) }
            }
            if (message != null) {
                item { InfoBanner(message) }
            }
            item {
                Button(
                    onClick = { onAdd(kind, serverUrl, token, writeToken.ifBlank { null }) },
                    enabled = !adding && token.isNotBlank() && (kind == ForgeKind.GITHUB || serverUrl.isNotBlank()),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (adding) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Checking token…")
                    } else {
                        Text("Connect account")
                    }
                }
            }
            item {
                Text(
                    "GitHub: create a fine-grained personal access token under Settings → Developer settings, " +
                        "scoped to the repositories you want to read (Contents: read-only; Metadata: read-only is added automatically). " +
                        "Gitea: create a token under Settings → Applications. Editing is opt-in: add a separate write token " +
                        "either here or later via the account's Write button. Read-only is the default, and commits made " +
                        "from GiteaHub are attributed to the token owner.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 24.dp),
                )
            }
        }
    }
}
