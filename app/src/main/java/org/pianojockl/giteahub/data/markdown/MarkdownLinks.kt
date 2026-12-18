package org.pianojockl.giteahub.data.markdown

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class InternalTarget(val path: String, val fragment: String?)

/**
 * Resolves relative Markdown links and images against a file's path in the repository.
 *
 * Links that stay inside the repository become internal GiteaHub URLs:
 * `giteahub-open://file?path=...` for pages and `giteahub-image://file?path=...`
 * for images. External URLs are left alone. Images are fetched through the app,
 * so private-repository images work without putting tokens into URLs.
 */
object MarkdownLinks {
    const val OPEN_SCHEME = "giteahub-open"
    const val IMAGE_SCHEME = "giteahub-image"
    private const val IMAGE_HOST = "file"

    fun rewrite(markdown: String, currentPath: String): String {
        val lines = markdown.split('\n')
        var fence: String? = null
        val out = ArrayList<String>(lines.size)
        for (line in lines) {
            val trimmed = line.trimStart()
            val fenceRun = Regex("^(`{3,}|~{3,})").find(trimmed)?.value
            if (fence == null) {
                if (fenceRun != null) {
                    fence = fenceRun
                    out.add(line)
                    continue
                }
            } else {
                if (fenceRun != null && fenceRun[0] == fence[0] && fenceRun.length >= fence.length) {
                    fence = null
                }
                out.add(line)
                continue
            }
            val refMatch = REFERENCE_DEFINITION.matchEntire(line)
            if (refMatch != null) {
                val dest = refMatch.groupValues[2]
                val rewritten = mapDestination(unwrap(dest), currentPath, isImage = false)
                out.add(refMatch.groupValues[1] + wrapIfNeeded(rewritten) + refMatch.groupValues[3])
            } else {
                out.add(rewriteInlineLine(line, currentPath))
            }
        }
        return out.joinToString("\n")
    }

    private val REFERENCE_DEFINITION = Regex("^(\\s{0,3}\\[[^\\]]+\\]:\\s*)(\\S+)(.*)$")

    private fun rewriteInlineLine(line: String, currentPath: String): String {
        val out = StringBuilder(line.length + 32)
        var i = 0
        var copied = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '`') {
                val run = runLength(line, i, '`')
                val close = findBacktickClose(line, i + run, run)
                if (close < 0) break
                i = close + run
                continue
            }
            if (ch == ']' && i + 1 < line.length && line[i + 1] == '(') {
                val contentStart = i + 2
                val dest = parseDestination(line, contentStart)
                if (dest != null) {
                    val closeParen = findClosingParen(line, dest.end)
                    if (closeParen >= 0) {
                        val isImage = isImageLink(line, i)
                        val mapped = mapDestination(dest.value, currentPath, isImage)
                        out.append(line, copied, dest.valueStart)
                        out.append(wrapIfNeeded(mapped))
                        copied = dest.valueEnd
                        i = closeParen + 1
                        continue
                    }
                }
            }
            i++
        }
        out.append(line, copied, line.length)
        return out.toString()
    }

    private data class Destination(
        val value: String,
        val valueStart: Int,
        val valueEnd: Int,
        val end: Int,
    )

    private fun parseDestination(line: String, start: Int): Destination? {
        var i = start
        while (i < line.length && line[i].isWhitespace()) i++
        if (i >= line.length) return null
        if (line[i] == '<') {
            val close = line.indexOf('>', i + 1)
            if (close < 0) return null
            return Destination(line.substring(i + 1, close), i, close + 1, close + 1)
        }
        val valueStart = i
        var depth = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && i + 1 < line.length -> i += 2
                c == '(' -> {
                    depth++
                    i++
                }
                c == ')' -> {
                    if (depth == 0) break
                    depth--
                    i++
                }
                c.isWhitespace() && depth == 0 -> break
                else -> i++
            }
        }
        if (i == valueStart) return null
        return Destination(line.substring(valueStart, i), valueStart, i, i)
    }

    private fun findClosingParen(line: String, from: Int): Int {
        var i = from
        var quote: Char? = null
        var depth = 0
        while (i < line.length) {
            val c = line[i]
            if (quote != null) {
                if (c == '\\' && i + 1 < line.length) {
                    i += 2
                    continue
                }
                if (c == quote) quote = null
            } else {
                when (c) {
                    '"', '\'' -> quote = c
                    '(' -> depth++
                    ')' -> {
                        if (depth == 0) return i
                        depth--
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun isImageLink(line: String, closeBracket: Int): Boolean {
        var depth = 0
        var i = closeBracket
        while (i >= 0) {
            when (line[i]) {
                ']' -> depth++
                '[' -> {
                    depth--
                    if (depth == 0) return i > 0 && line[i - 1] == '!'
                }
            }
            i--
        }
        return false
    }

    private fun runLength(line: String, start: Int, ch: Char): Int {
        var n = 0
        while (start + n < line.length && line[start + n] == ch) n++
        return n
    }

    private fun findBacktickClose(line: String, from: Int, run: Int): Int {
        var i = from
        while (i < line.length) {
            if (line[i] == '`') {
                val n = runLength(line, i, '`')
                if (n == run) return i
                i += n
            } else {
                i++
            }
        }
        return -1
    }

    private fun unwrap(dest: String): String =
        if (dest.startsWith("<") && dest.endsWith(">") && dest.length >= 2) dest.substring(1, dest.length - 1) else dest

    private fun wrapIfNeeded(dest: String): String =
        if (dest.any { it.isWhitespace() } || (dest.contains('(') && dest.contains(')'))) "<$dest>" else dest

    private fun mapDestination(target: String, currentPath: String, isImage: Boolean): String {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return target
        if (SCHEME.matchesAt(trimmed, 0)) {
            val lower = trimmed.lowercase()
            if (isImage && lower.startsWith("data:image/")) return trimmed
            return trimmed
        }
        if (trimmed.startsWith("//")) return trimmed

        val hash = trimmed.indexOf('#')
        val fragment = if (hash >= 0) trimmed.substring(hash + 1) else null
        val beforeHash = if (hash >= 0) trimmed.substring(0, hash) else trimmed
        val query = beforeHash.indexOf('?')
        val pathPart = if (query >= 0) beforeHash.substring(0, query) else beforeHash

        val resolved = when {
            pathPart.isEmpty() && fragment != null -> currentPath
            else -> resolveRelativePath(currentPath, pathPart)
        } ?: return target

        val encodedPath = encode(resolved)
        if (isImage) return "$IMAGE_SCHEME://$IMAGE_HOST?path=$encodedPath"
        val suffix = fragment?.let { "#${encode(it)}" }.orEmpty()
        return "$OPEN_SCHEME://$IMAGE_HOST?path=$encodedPath$suffix"
    }

    private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

    /** Resolves a relative or root-relative repository path; returns null if it escapes the repository. */
    fun resolveRelativePath(currentPath: String, rawTarget: String): String? {
        val target = percentDecode(rawTarget.replace('\\', '/'))
        if (target.startsWith("/")) {
            return normalize(target.trimStart('/').split('/'))
        }
        val currentDir = currentPath.substringBeforeLast('/', "").split('/').filter { it.isNotEmpty() }
        return normalize(currentDir + target.split('/'))
    }

    private fun normalize(parts: List<String>): String? {
        val stack = ArrayDeque<String>()
        for (part in parts) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isEmpty()) return null else stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    /** Extracts the repository path from a rewritten internal link, or null for external/unknown links. */
    fun internalTarget(link: String, scheme: String = OPEN_SCHEME): InternalTarget? {
        val uri = runCatching { URI(link) }.getOrNull() ?: return null
        if (!uri.scheme.equals(scheme, ignoreCase = true)) return null
        val query = uri.rawQuery ?: return null
        val param = query.split('&').firstOrNull { it.startsWith("path=") } ?: return null
        val path = decode(param.removePrefix("path="))
        val fragment = uri.rawFragment?.let { decode(it) }
        return InternalTarget(path, fragment)
    }

    fun imageSource(url: String): String? = internalTarget(url, IMAGE_SCHEME)?.path

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun percentDecode(value: String): String =
        runCatching { URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") }.getOrDefault(value)
}
