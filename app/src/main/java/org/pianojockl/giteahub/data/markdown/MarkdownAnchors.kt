package org.pianojockl.giteahub.data.markdown

import java.net.URLDecoder
import java.util.Locale

data class HeadingText(val offset: Int, val text: String)

/**
 * GitHub-style heading anchors used to scroll within a rendered Markdown document.
 * Headings are lower-cased, punctuation is dropped, spaces become hyphens and
 * duplicate slugs get -1, -2, ... suffixes.
 */
object MarkdownAnchors {

    fun slugify(text: String): String {
        val lower = text.trim().lowercase(Locale.ROOT)
        val out = StringBuilder(lower.length)
        for (ch in lower) {
            if (ch.isLetterOrDigit() || ch == ' ' || ch == '-' || ch == '_') out.append(ch)
        }
        return out.toString().trim().replace(' ', '-')
    }

    fun normalizeFragment(fragment: String): String {
        val raw = fragment.trim().removePrefix("#")
        val decoded = runCatching { URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault(raw)
        return slugify(decoded)
    }

    /** Maps normalized slugs to character offsets in the rendered text. */
    fun offsets(headings: List<HeadingText>): Map<String, Int> {
        val result = linkedMapOf<String, Int>()
        val used = mutableSetOf<String>()
        for (heading in headings.sortedBy { it.offset }) {
            val base = slugify(heading.text)
            if (base.isEmpty()) continue
            var slug = base
            var suffix = 0
            while (slug in used) {
                suffix += 1
                slug = "$base-$suffix"
            }
            used.add(slug)
            result[slug] = heading.offset
        }
        return result
    }
}
