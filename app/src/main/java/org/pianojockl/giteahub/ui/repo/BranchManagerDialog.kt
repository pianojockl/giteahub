package org.pianojockl.giteahub.ui.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.pianojockl.giteahub.data.model.RefInfo
import org.pianojockl.giteahub.ui.components.ErrorBanner
import org.pianojockl.giteahub.ui.components.InfoBanner

/** Create and delete branches using the account's opt-in write token. */
@Composable
fun BranchManagerDialog(
    branches: List<RefInfo>,
    defaultBranch: String,
    loading: Boolean,
    loadError: String?,
    busy: Boolean,
    error: String?,
    message: String?,
    onReload: () -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newBranchName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Manage branches") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "New branches are created from the default branch “$defaultBranch”. " +
                        "Deleting a branch removes only that branch; other branches are untouched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newBranchName,
                        onValueChange = { newBranchName = it },
                        label = { Text("New branch name") },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val name = newBranchName.trim()
                            if (name.isNotEmpty()) {
                                onCreate(name)
                                newBranchName = ""
                            }
                        },
                        enabled = !busy && newBranchName.isNotBlank(),
                    ) { Text("Create") }
                }
                if (error != null) ErrorBanner(error)
                if (message != null) InfoBanner(message)
                if (loadError != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ErrorBanner(loadError)
                        TextButton(onClick = onReload) { Text("Reload branches") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Existing branches",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (loading || busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(branches, key = { it.name }) { branch ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = branch.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (branch.isDefault) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (branch.isDefault) {
                                    Text(
                                        "default branch",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            when {
                                branch.isDefault -> Spacer(Modifier.width(4.dp))
                                confirmDelete == branch.name -> Row {
                                    TextButton(
                                        onClick = {
                                            confirmDelete = null
                                            onDelete(branch.name)
                                        },
                                        enabled = !busy,
                                    ) { Text("Confirm delete") }
                                    TextButton(onClick = { confirmDelete = null }, enabled = !busy) { Text("Cancel") }
                                }
                                else -> TextButton(
                                    onClick = { confirmDelete = branch.name },
                                    enabled = !busy,
                                ) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Close") }
        },
    )
}
