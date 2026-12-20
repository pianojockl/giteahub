package org.pianojockl.giteahub.data

import dev.snipme.highlights.model.SyntaxLanguage
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Locale

/** File type helpers shared by the viewer and unit tests. */
object FileTypes {
    private val MARKDOWN_EXTENSIONS = setOf("md", "markdown", "mdown", "mkd", "mkdn", "mdwn", "mdx")
    private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp")
    private val BINARY_EXTENSIONS = setOf(
        "pdf", "zip", "gz", "tgz", "bz2", "xz", "7z", "rar", "tar", "jar", "war", "apk", "aab",
        "class", "dex", "exe", "dll", "so", "dylib", "bin", "o", "a", "wasm",
        "ttf", "otf", "woff", "woff2", "eot", "ico", "icns",
        "sqlite", "sqlite3", "db", "mp3", "mp4", "mov", "avi", "mkv", "webm", "wav", "flac", "ogg",
        "psd", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp",
    )

    fun name(path: String): String = path.substringAfterLast('/')

    fun extension(path: String): String {
        val file = name(path)
        val dot = file.lastIndexOf('.')
        return if (dot <= 0) "" else file.substring(dot + 1).lowercase(Locale.ROOT)
    }

    fun isMarkdown(path: String): Boolean = extension(path) in MARKDOWN_EXTENSIONS

    fun isImage(path: String): Boolean = extension(path) in IMAGE_EXTENSIONS

    fun isPdf(path: String): Boolean = extension(path) == "pdf"

    fun isKnownBinary(path: String): Boolean = extension(path) in BINARY_EXTENSIONS

    fun displayMime(path: String): String = when (extension(path)) {
        "md", "markdown", "mdown", "mkd", "mkdn", "mdwn", "mdx" -> "text/markdown"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "svg" -> "image/svg+xml"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js", "mjs", "cjs" -> "text/javascript"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        "txt", "log", "csv", "tsv", "yaml", "yml", "toml", "ini", "conf", "sh",
        "kt", "kts", "java", "py", "go", "rs", "c", "h", "cpp", "hpp", "ts", "tsx", "jsx",
        -> "text/plain"
        else -> "application/octet-stream"
    }

    fun syntaxLanguage(path: String): SyntaxLanguage = when (extension(path)) {
        "kt", "kts" -> SyntaxLanguage.KOTLIN
        "java" -> SyntaxLanguage.JAVA
        "py", "pyi", "pyw" -> SyntaxLanguage.PYTHON
        "js", "mjs", "cjs", "jsx" -> SyntaxLanguage.JAVASCRIPT
        "ts", "tsx" -> SyntaxLanguage.TYPESCRIPT
        "c", "h" -> SyntaxLanguage.C
        "cpp", "cc", "cxx", "hpp", "hh", "hxx", "ino" -> SyntaxLanguage.CPP
        "go" -> SyntaxLanguage.GO
        "rs" -> SyntaxLanguage.RUST
        "rb", "rake", "gemspec" -> SyntaxLanguage.RUBY
        "php" -> SyntaxLanguage.PHP
        "sh", "bash", "zsh", "fish" -> SyntaxLanguage.SHELL
        "swift" -> SyntaxLanguage.SWIFT
        "cs" -> SyntaxLanguage.CSHARP
        "dart" -> SyntaxLanguage.DART
        "pl", "pm" -> SyntaxLanguage.PERL
        "coffee" -> SyntaxLanguage.COFFEESCRIPT
        else -> SyntaxLanguage.DEFAULT
    }

    /**
     * Strictly decodes UTF-8 text. Returns null for binary data, NUL bytes or invalid
     * UTF-8 so the viewer can show a binary file notice instead of mojibake.
     */
    fun decodeUtf8(bytes: ByteArray): String? {
        if (isKnownBinaryBytes(bytes)) return null
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = runCatching { decoder.decode(ByteBuffer.wrap(bytes)).toString() }.getOrNull() ?: return null
        return text.removePrefix("\uFEFF")
    }

    private fun isKnownBinaryBytes(bytes: ByteArray): Boolean {
        val limit = minOf(bytes.size, 8192)
        for (i in 0 until limit) {
            if (bytes[i] == 0.toByte()) return true
        }
        return false
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
