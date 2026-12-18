package org.pianojockl.giteahub.ui.file

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.snipme.highlights.Highlights
import dev.snipme.highlights.model.BoldHighlight
import dev.snipme.highlights.model.CodeHighlight
import dev.snipme.highlights.model.ColorHighlight
import dev.snipme.highlights.model.SyntaxLanguage
import dev.snipme.highlights.model.SyntaxThemes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Selectable source-code viewer with line numbers and optional wrapping. */
@Composable
fun CodeView(
    text: String,
    language: SyntaxLanguage,
    modifier: Modifier = Modifier,
) {
    var wrap by rememberSaveable { mutableStateOf(false) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val codeColor = MaterialTheme.colorScheme.onSurface
    val highlights by produceState(
        initialValue = emptyList<CodeHighlight>(),
        text,
        language,
        dark,
    ) {
        value = if (text.length > MAX_HIGHLIGHT_CHARS) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                runCatching {
                    Highlights.Builder()
                        .code(text)
                        .language(language)
                        .theme(if (dark) SyntaxThemes.monokai(true) else SyntaxThemes.atom(false))
                        .build()
                        .getHighlights()
                }.getOrDefault(emptyList())
            }
        }
    }
    val annotated: AnnotatedString = remember(text, highlights, codeColor) {
        buildAnnotatedString {
            append(text)
            highlights.forEach { highlight ->
                val start = highlight.location.start.coerceIn(0, text.length)
                val end = highlight.location.end.coerceIn(start, text.length)
                if (end > start) {
                    when (highlight) {
                        is ColorHighlight -> addStyle(
                            SpanStyle(color = Color(0xFF000000L or highlight.rgb.toLong())),
                            start,
                            end,
                        )
                        is BoldHighlight -> addStyle(
                            SpanStyle(fontWeight = FontWeight.Bold),
                            start,
                            end,
                        )
                    }
                }
            }
        }
    }
    val lineCount = remember(text) { if (text.isEmpty()) 1 else text.count { it == '\n' } + 1 }
    val numbers = remember(lineCount) { (1..lineCount).joinToString("\n") }

    Column(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                text = buildString {
                    append("$lineCount lines")
                    if (language != SyntaxLanguage.DEFAULT) append(" · ${language.name.lowercase()}")
                    if (text.length > MAX_HIGHLIGHT_CHARS) append(" · highlighting off (large file)")
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = wrap,
                onClick = { wrap = !wrap },
                label = { Text(if (wrap) "Wrap on" else "Wrap off") },
            )
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (wrap) {
                SelectionContainer {
                    Text(
                        text = annotated,
                        color = codeColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        softWrap = true,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            } else {
                val horizontal = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(horizontal)
                        .padding(vertical = 12.dp),
                ) {
                    Text(
                        text = numbers,
                        color = MaterialTheme.colorScheme.outline,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.End,
                        softWrap = false,
                        modifier = Modifier.width(52.dp).padding(end = 8.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    SelectionContainer {
                        Text(
                            text = annotated,
                            color = codeColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            softWrap = false,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private const val MAX_HIGHLIGHT_CHARS = 300_000
