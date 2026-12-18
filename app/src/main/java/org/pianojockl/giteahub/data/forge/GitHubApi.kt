package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.ForgeUrls
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoInfo
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.model.StarredRepo
import okhttp3.OkHttpClient

internal class GitHubApi(
    client: OkHttpClient,
    token: String?,
    private val api: String = ForgeUrls.GITHUB_API,
) : ForgeApi {

    private val http = ForgeHttp(
        client = client,
        authHeader = token?.takeIf { it.isNotBlank() }?.let { "Authorization" to "Bearer $it" },
        extraHeaders = mapOf("X-GitHub-Api-Version" to "2022-11-28"),
    )

    private fun repoUrl(ref: RepoRef): String =
        "$api/repos/${enc(ref.owner)}/${enc(ref.repo)}"

    override suspend fun currentUsername(): String {
        val obj = http.getJson("$api/user").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from GitHub.")
        return obj.str("login") ?: throw ForgeException(null, "GitHub did not return a username.")
    }

    override suspend fun getRepository(ref: RepoRef): RepoInfo {
        val obj = http.getJson(repoUrl(ref)).asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected repository response from GitHub.")
        return RepoInfo(
            description = obj.str("description").orEmpty(),
            defaultBranch = obj.str("default_branch")?.takeIf { it.isNotBlank() } ?: "main",
            htmlUrl = obj.str("html_url") ?: "https://github.com/${ref.owner}/${ref.repo}",
            updatedAt = parseDate(obj.str("pushed_at")) ?: parseDate(obj.str("updated_at")),
            isPrivate = obj.bool("private"),
        )
    }

    override suspend fun getLatestCommit(ref: RepoRef, branch: String): CommitInfo? {
        val element = try {
            http.getJson("${repoUrl(ref)}/commits?sha=${enc(branch)}&per_page=1")
        } catch (e: ForgeException) {
            // GitHub answers 409 for the commits endpoint of an empty repository.
            if (e.statusCode == 409) return null
            throw e
        }
        val first = (element as? JsonArray)?.firstOrNull() ?: return null
        return parseCommitElement(first)
    }

    override suspend fun listDirectory(ref: RepoRef, branch: String, path: String): List<RepoEntry> {
        val pathPart = if (path.isBlank()) "" else "/${encPath(path)}"
        val element = http.getJson("${repoUrl(ref)}/contents$pathPart?ref=${enc(branch)}")
        val array = element as? JsonArray ?: return emptyList()
        return array.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val name = obj.str("name") ?: return@mapNotNull null
            val type = obj.str("type").orEmpty()
            RepoEntry(
                name = name,
                path = obj.str("path") ?: if (path.isBlank()) name else "$path/$name",
                isDirectory = type == "dir",
                size = obj.long("size"),
                isSubmodule = type == "submodule",
            )
        }
    }

    override suspend fun getFileBytes(ref: RepoRef, branch: String, path: String): FilePayload {
        val result = http.getBytes(
            "${repoUrl(ref)}/contents/${encPath(path)}?ref=${enc(branch)}",
            "application/vnd.github.raw+json",
        )
        return FilePayload(path = path, bytes = result.bytes, contentType = result.contentType)
    }

    override suspend fun listStarred(): List<StarredRepo> {
        return try {
            starredPages("$api/user/starred")
        } catch (e: ForgeException) {
            // Fine-grained tokens without the Starring permission are rejected by
            // /user/starred. The public user endpoint still returns the stars visible
            // to this token when it is requested by the authenticated user.
            if (e.statusCode == 403 || e.statusCode == 404) {
                try {
                    val username = currentUsername()
                    starredPages("$api/users/${enc(username)}/starred")
                } catch (_: Exception) {
                    throw e
                }
            } else {
                throw e
            }
        }
    }

    private suspend fun starredPages(base: String): List<StarredRepo> {
        val result = mutableListOf<StarredRepo>()
        for (page in 1..ForgeLimits.STAR_MAX_PAGES) {
            val separator = if ('?' in base) '&' else '?'
            val element = http.getJson(
                "$base${separator}per_page=${ForgeLimits.STAR_PAGE_SIZE}&page=$page",
            )
            val array = element as? JsonArray ?: break
            array.mapNotNullTo(result) { parseRepoSummary(it) }
            if (array.size < ForgeLimits.STAR_PAGE_SIZE) break
        }
        return result
    }
}
