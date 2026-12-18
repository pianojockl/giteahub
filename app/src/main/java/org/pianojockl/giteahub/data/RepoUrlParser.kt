package org.pianojockl.giteahub.data

import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.ForgeUrls
import java.net.URI

data class ParsedRepo(
    val kind: ForgeKind,
    val serverUrl: String,
    val owner: String,
    val repo: String,
)

/**
 * Parses a pasted repository URL. When an account is selected it also understands
 * URLs below a Gitea sub-path and shorthand such as "owner/repo".
 */
object RepoUrlParser {

    fun parse(input: String, account: Account? = null): ParsedRepo {
        val raw = input.trim()
        require(raw.isNotEmpty()) { "Enter a repository URL." }
        if (account != null && !raw.contains("://")) {
            val shorthand = raw.trim('/').split('/').filter { it.isNotBlank() }
            require(shorthand.size >= 2) { "Enter a URL like https://github.com/owner/repo or owner/repo." }
            return ParsedRepo(account.kind, account.serverUrl, cleanSegment(shorthand[0]), cleanRepo(shorthand[1]))
        }

        val uri = runCatching { URI(if (raw.contains("://")) raw else "https://$raw") }.getOrNull()
            ?: throw IllegalArgumentException("That does not look like a valid URL.")
        val scheme = uri.scheme?.lowercase()
        require(scheme == "https" || scheme == "http") { "Only http and https repository URLs are supported." }
        val host = uri.host?.lowercase() ?: throw IllegalArgumentException("The URL has no host name.")
        val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }

        if (account != null) {
            val base = runCatching { URI(account.serverUrl) }.getOrNull()
                ?: throw IllegalArgumentException("The selected account has an invalid server URL.")
            require(scheme == base.scheme?.lowercase() && host == base.host?.lowercase() && port(uri) == port(base)) {
                "The URL is for $host, but the selected account belongs to ${base.host}."
            }
            val baseSegments = base.path.orEmpty().split('/').filter { it.isNotBlank() }
            require(segments.size >= baseSegments.size + 2 && segments.take(baseSegments.size) == baseSegments) {
                "Enter a repository URL on ${account.serverUrl}."
            }
            val rest = segments.drop(baseSegments.size)
            return ParsedRepo(account.kind, account.serverUrl, cleanSegment(rest[0]), cleanRepo(rest[1]))
        }

        val isGithub = host == "github.com" || host == "www.github.com"
        if (isGithub || host == "api.github.com") {
            require(isGithub) { "Paste the github.com repository URL, not the API URL." }
            require(segments.size >= 2) { "Enter a URL like https://github.com/owner/repo." }
            return ParsedRepo(ForgeKind.GITHUB, ForgeUrls.GITHUB_SERVER, cleanSegment(segments[0]), cleanRepo(segments[1]))
        }

        require(kind == ForgeKind.GITHUB || scheme == "https") {
            "Gitea repository URLs must use https://."
        }

        require(segments.size >= 2) { "Enter a URL like https://gitea.example.com/owner/repo." }
        val authority = uri.rawAuthority?.lowercase() ?: host
        val serverUrl = "$scheme://$authority"
        return ParsedRepo(ForgeKind.GITEA, serverUrl, cleanSegment(segments[0]), cleanRepo(segments[1]))
    }

    private fun port(uri: URI): Int = when {
        uri.port != -1 -> uri.port
        uri.scheme.equals("https", ignoreCase = true) -> 443
        else -> 80
    }

    private fun cleanSegment(value: String): String {
        val cleaned = value.trim()
        require(cleaned.isNotEmpty() && cleaned != "." && cleaned != "..") { "The repository URL is missing owner or name." }
        return cleaned
    }

    private fun cleanRepo(value: String): String =
        cleanSegment(value.removeSuffix(".git"))
}
