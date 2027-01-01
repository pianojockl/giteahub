package org.pianojockl.giteahub.ui.markdown

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.widget.TextView
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.core.spans.HeadingSpan
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.image.ImageItem
import io.noties.markwon.image.ImagesPlugin
import io.noties.markwon.image.SchemeHandler
import io.noties.markwon.image.network.OkHttpNetworkSchemeHandler
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.pianojockl.giteahub.data.markdown.HeadingText
import org.pianojockl.giteahub.data.markdown.MarkdownAnchors
import org.pianojockl.giteahub.data.markdown.MarkdownLinks
import org.pianojockl.giteahub.data.model.FilePayload
import java.io.ByteArrayInputStream

/** One shared HTTP client for external Markdown images instead of one per MarkdownView. */
private val markdownHttpClient: OkHttpClient by lazy { OkHttpClient() }

/**
 * Renders untrusted repository Markdown in a TextView via Markwon. No WebView,
 * no JavaScript and no raw HTML are used.
 */
@Composable
fun MarkdownView(
    markdown: String,
    currentPath: String,
    loadImage: (suspend (String) -> FilePayload)? = null,
    onOpenInternal: (String) -> Unit = {},
    onScrollToOffset: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val loader by rememberUpdatedState(loadImage)
    val openInternal by rememberUpdatedState(onOpenInternal)
    val scrollToOffset = rememberUpdatedState(onScrollToOffset)
    val anchorScroller = remember { AnchorScroller() }
    val rewritten = remember(markdown, currentPath) { MarkdownLinks.rewrite(markdown, currentPath) }

    val markwon = remember(
        currentPath,
        colors.primary,
        colors.onSurface,
        colors.surfaceContainerHigh,
        colors.surfaceContainer,
        colors.outlineVariant,
        colors.error,
    ) {
        Markwon.builder(context)
            .usePlugin(ImagesPlugin.create(object : ImagesPlugin.ImagesConfigure {
                override fun configureImages(plugin: ImagesPlugin) {
                    val currentLoader = loader
                    if (currentLoader != null) {
                        plugin.addSchemeHandler(
                            ForgeImageSchemeHandler { path -> currentLoader(path).bytes },
                        )
                    }
                    plugin.addSchemeHandler(OkHttpNetworkSchemeHandler.create(markdownHttpClient))
                    plugin.placeholderProvider { ColorDrawable(AndroidColor.TRANSPARENT) }
                    plugin.errorHandler { _, _ ->
                        // Keep layout stable for broken images; the link text still explains context.
                        ColorDrawable(AndroidColor.TRANSPARENT)
                    }
                }
            }))
            .usePlugin(TablePlugin.create(context))
            .usePlugin(TaskListPlugin.create(context))
            .usePlugin(object : AbstractMarkwonPlugin() {
                override fun configureTheme(builder: MarkwonTheme.Builder) {
                    builder
                        .linkColor(colors.primary.toArgb())
                        .isLinkUnderlined(true)
                        .codeTextColor(colors.onSurface.toArgb())
                        .codeBackgroundColor(colors.surfaceContainerHigh.toArgb())
                        .codeBlockTextColor(colors.onSurface.toArgb())
                        .codeBlockBackgroundColor(colors.surfaceContainer.toArgb())
                        .blockQuoteColor(colors.primary.toArgb())
                        .blockQuoteWidth(dp(context, 3))
                        .thematicBreakColor(colors.outlineVariant.toArgb())
                        .headingBreakColor(colors.outlineVariant.toArgb())
                        .codeTypeface(Typeface.MONOSPACE)
                        .codeBlockTypeface(Typeface.MONOSPACE)
                }

                override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
                    builder.linkResolver { _, link ->
                        handleLink(context, link, currentPath, openInternal) { fragment ->
                            anchorScroller.scrollTo(fragment)
                        }
                    }
                }
            })
            .build()
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextView(ctx).apply {
                anchorScroller.textView = this
                setTextIsSelectable(true)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setLineSpacing(0f, 1.12f)
                setPadding(0, 0, 0, 0)
                setBackgroundColor(AndroidColor.TRANSPARENT)
                movementMethod = LinkMovementMethod.getInstance()
            }
        },
        update = { textView ->
            anchorScroller.onScroll = { y -> scrollToOffset.value(y) }
            textView.setTextColor(colors.onSurface.toArgb())
            textView.setLinkTextColor(colors.primary.toArgb())
            markwon.setMarkdown(textView, rewritten)
            textView.movementMethod = LinkMovementMethod.getInstance()
        },
    )
}

private fun dp(context: Context, value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

private class ForgeImageSchemeHandler(
    private val load: suspend (String) -> ByteArray,
) : SchemeHandler() {
    override fun handle(raw: String, uri: Uri): ImageItem {
        // Inline images use the image scheme. Reference definitions are always
        // rewritten as page links (a definition can serve both links and images),
        // so image references such as ![logo][ref] arrive here with the open scheme.
        val path = MarkdownLinks.imageSource(raw)
            ?: MarkdownLinks.internalTarget(raw, MarkdownLinks.OPEN_SCHEME)?.path
            ?: throw IllegalStateException("Unsupported image URL")
        val bytes = runBlocking { load(path) }
        return ImageItem.withDecodingNeeded(null, ByteArrayInputStream(bytes))
    }

    override fun supportedSchemes(): Collection<String> =
        listOf(MarkdownLinks.IMAGE_SCHEME, MarkdownLinks.OPEN_SCHEME)
}

private fun handleLink(
    context: Context,
    link: String,
    currentPath: String,
    onOpenInternal: (String) -> Unit,
    onAnchor: (String) -> Unit,
) {
    if (link.startsWith("#")) {
        val fragment = link.removePrefix("#")
        if (fragment.isNotBlank()) onAnchor(fragment)
        return
    }
    if (link.startsWith("${MarkdownLinks.OPEN_SCHEME}:")) {
        val target = MarkdownLinks.internalTarget(link) ?: return
        if (target.path == currentPath) {
            // Same-document heading link: scroll instead of reloading the file.
            target.fragment?.takeIf { it.isNotBlank() }?.let(onAnchor)
            return
        }
        onOpenInternal(target.path)
        return
    }
    val uri = runCatching { Uri.parse(link) }.getOrNull() ?: return
    val scheme = uri.scheme?.lowercase()
    if (scheme == "http" || scheme == "https" || scheme == "mailto") {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/**
 * Renders a standalone Markdown block (issue/PR/release text) without repository-relative
 * image resolution. Network images and external links still work.
 */
@Composable
fun MarkdownBody(markdown: String, modifier: Modifier = Modifier) {
    MarkdownView(
        markdown = markdown,
        currentPath = "",
        loadImage = null,
        onOpenInternal = {},
        onScrollToOffset = {},
        modifier = modifier,
    )
}

/**
 * Finds a Markwon heading span by its GitHub-style slug and reports the vertical
 * offset of that heading inside the rendered TextView's parent.
 */
private class AnchorScroller {
    var textView: TextView? = null
    var onScroll: ((Int) -> Unit)? = null

    fun scrollTo(fragment: String) {
        val view = textView ?: return
        val text = view.text as? Spanned ?: return
        val layout = view.layout ?: return
        val spans = text.getSpans(0, text.length, HeadingSpan::class.java)
        val headings = spans.map { span ->
            val start = text.getSpanStart(span).coerceAtLeast(0)
            val end = text.getSpanEnd(span).coerceIn(start, text.length)
            HeadingText(start, text.subSequence(start, end).toString())
        }
        val offsets = MarkdownAnchors.offsets(headings)
        val offset = offsets[MarkdownAnchors.normalizeFragment(fragment)] ?: return
        val line = layout.getLineForOffset(offset.coerceIn(0, text.length))
        val y = view.top + view.totalPaddingTop + layout.getLineTop(line)
        onScroll?.invoke(y)
    }
}
