package org.pianojockl.giteahub.data

import java.net.URI
import java.net.URLDecoder

sealed interface DeepLinkDestination {
    data object Repository : DeepLinkDestination
    data object Issues : DeepLinkDestination
    data object Pulls : DeepLinkDestination
    data class Issue(val number: Long) : DeepLinkDestination
    data class PullRequest(val number: Long) : DeepLinkDestination
    data class File(val ref: String, val path: String) : DeepLinkDestination
    data class Commit(val sha: String) : DeepLinkDestination
    data object Releases : DeepLinkDestination
}

data class ParsedDeepLink(
    val rawUrl: String,
    val repository: ParsedRepo,
    val destination: DeepLinkDestination,
)

/** Parses repository web URLs into a repository plus an optional inner screen. */
object DeepLinkParser {

    private val urlRegex = Regex("""https?://[^\s<>"']+""")

    /** Extracts the first URL from shared text (Android ACTION_SEND often contains a title + URL). */
    fun extractUrlFromSharedText(text: String?): String? {
        val raw = text ?: return null
        val match = urlRegex.find(raw)?.value ?: return null
        return match.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')
    }

    fun parse(url: String): ParsedDeepLink? {
        val repo = runCatching { RepoUrlParser.parse(url, null) }.getOrNull() ?: return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val segments = uri.path.orEmpty()
            .split('/')
            .filter { it.isNotBlank() }
            .map { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        val rest = segments.drop(2)
        val destination: DeepLinkDestination = when {
            rest.isEmpty() -> DeepLinkDestination.Repository
            rest[0] == "issues" && rest.size == 1 -> DeepLinkDestination.Issues
            rest[0] == "issues" && rest.size >= 2 && rest[1].toLongOrNull() != null ->
                DeepLinkDestination.Issue(rest[1].toLong())
            rest[0] == "pull" && rest.size >= 2 && rest[1].toLongOrNull() != null ->
                DeepLinkDestination.PullRequest(rest[1].toLong())
            rest[0] == "pulls" && rest.size == 1 -> DeepLinkDestination.Pulls
            rest[0] == "pulls" && rest.size >= 2 && rest[1].toLongOrNull() != null ->
                DeepLinkDestination.PullRequest(rest[1].toLong())
            rest[0] == "releases" -> DeepLinkDestination.Releases
            (rest[0] == "commit" || rest[0] == "commits") && rest.size >= 2 ->
                DeepLinkDestination.Commit(rest[1])
            (rest[0] == "blob" || rest[0] == "raw") && rest.size >= 3 ->
                DeepLinkDestination.File(rest[1], rest.drop(2).joinToString("/"))
            rest[0] == "src" && rest.size >= 4 && (rest[1] == "branch" || rest[1] == "tag") ->
                DeepLinkDestination.File(rest[2], rest.drop(3).joinToString("/"))
            else -> DeepLinkDestination.Repository
        }
        return ParsedDeepLink(url, repo, destination)
    }
}
