package org.pianojockl.giteahub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.pianojockl.giteahub.data.model.CommitFile

private const val DIFF_CHUNK_LINES = 80
private const val COLLAPSE_LINES = 160

/**
 * Shared diff card for commit details and pull requests. The patch is split into
 * bounded chunks so very large files do not build one gigantic text layout node.
 */
@Composable
fun DiffFileCard(file: CommitFile, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val addedColor = if (dark) Color(0xFFA6E3A1) else Color(0xFF40A02B)
    val removedColor = if (dark) Color(0xFFF38BA8) else Color(0xFFD20F39)
    val hunkColor = if (dark) Color(0xFF89B4FA) else Color(0xFF1E66F5)
    val renamedColor = if (dark) Color(0xFFCBA6F7) else Color(0xFF8839EF)
    val contextColor = MaterialTheme.colorScheme.onSurface
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.InsertDriveFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp).padding(top = 1.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = file.filename,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        file.previousFilename?.let { previous ->
                            Text(
                                text = "renamed from $previous",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    DiffStatusBadge(
                        status = file.status,
                        addedColor = addedColor,
                        removedColor = removedColor,
                        renamedColor = renamedColor,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "+${file.additions}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = addedColor,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "−${file.deletions}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = removedColor,
                    )
                    if (file.binary) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "binary",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val patch = file.patch
            if (patch != null) {
                val allLines = remember(patch) { patch.split('\n') }
                val collapsible = allLines.size > COLLAPSE_LINES
                var expanded by rememberSaveable(file.filename, patch.hashCode()) { mutableStateOf(!collapsible) }
                val visibleLines = if (expanded) allLines else allLines.take(COLLAPSE_LINES)
                val chunks = remember(visibleLines) { visibleLines.chunked(DIFF_CHUNK_LINES) }
                val horizontal = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(surfaceHigh)
                        .horizontalScroll(horizontal),
                ) {
                    SelectionContainer {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            chunks.forEach { chunk ->
                                val annotated = remember(chunk, addedColor, removedColor, hunkColor, contextColor) {
                                    renderPatchLines(chunk, addedColor, removedColor, hunkColor, contextColor)
                                }
                                Text(
                                    text = annotated,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 19.sp,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
                if (collapsible) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.padding(start = 6.dp),
                    ) {
                        Text(
                            if (expanded) "Show less" else "Show full diff (${allLines.size} lines)",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            } else {
                Text(
                    text = if (file.binary) {
                        "Binary file — there is no textual diff to display."
                    } else {
                        "No textual hunks for this file (for example an empty file, rename or mode change), " +
                            "or the forge omitted an oversized patch."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                )
            }
        }
    }
}

@Composable
private fun DiffStatusBadge(
    status: String,
    addedColor: Color,
    removedColor: Color,
    renamedColor: Color,
) {
    val (label, color) = when (status.lowercase()) {
        "added" -> "added" to addedColor
        "removed", "deleted" -> "removed" to removedColor
        "renamed" -> "renamed" to renamedColor
        "copied" -> "copied" to renamedColor
        "modified", "changed" -> "modified" to MaterialTheme.colorScheme.primary
        else -> status to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        contentColor = color,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}

private fun renderPatchLines(
    lines: List<String>,
    addedColor: Color,
    removedColor: Color,
    hunkColor: Color,
    contextColor: Color,
): AnnotatedString = buildAnnotatedString {
    lines.forEachIndexed { index, line ->
        val start = length
        append(line)
        val style = when {
            line.startsWith("@@") -> SpanStyle(color = hunkColor, fontWeight = FontWeight.Medium)
            line.startsWith("+") -> SpanStyle(color = addedColor, background = addedColor.copy(alpha = 0.10f))
            line.startsWith("-") -> SpanStyle(color = removedColor, background = removedColor.copy(alpha = 0.10f))
            line.startsWith("\\") -> SpanStyle(color = contextColor.copy(alpha = 0.65f))
            else -> SpanStyle(color = contextColor)
        }
        addStyle(style, start, length)
        if (index != lines.lastIndex) append('\n')
    }
}
