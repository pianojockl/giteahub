package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoInfo
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.model.StarredRepo
import okhttp3.OkHttpClient

internal class GiteaApi(
    client: OkHttpClient,
    serverUrl: String,
    token: String?,
) : ForgeApi {

    private val webBase = serverUrl.trimEnd('/')

    // Gitea accepts "Authorization: token <token>" for personal access tokens.
    private val http = ForgeHttp(
        client = client,
        authHeader = token?.takeIf { it.isNotBlank() }?.let { "Authorization" to "token $it" },
    )

    private val api = "$webBase/api/v1"

    private fun repoUrl(ref: RepoRef): String =
        "$api/repos/${enc(ref.owner)}/${enc(ref.repo)}"

    override suspend fun currentUsername(): String {
        val obj = http.getJson("$api/user").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from the Gitea server.")
        return obj.str("login") ?: throw ForgeException(null, "The server did not return a username.")
    }

    override suspend fun getRepository(ref: RepoRef): RepoInfo {
        val obj = http.getJson(repoUrl(ref)).asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected repository response from the Gitea server.")
        return RepoInfo(
            description = obj.str("description").orEmpty(),
            defaultBranch = obj.str("default_branch")?.takeIf { it.isNotBlank() } ?: "main",
            htmlUrl = obj.str("html_url") ?: "$webBase/${ref.owner}/${ref.repo}",
            updatedAt = parseDate(obj.str("updated_at")) ?: parseDate(obj.str("created_at")),
            isPrivate = obj.bool("private"),
        )
    }

    override suspend fun getLatestCommit(ref: RepoRef, branch: String): CommitInfo? {
        val element = try {
            http.getJson(
                "${repoUrl(ref)}/commits?sha=${enc(branch)}&limit=1&stat=false&verification=false&files=false",
            )
        } catch (e: ForgeException) {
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
            "${repoUrl(ref)}/raw/${encPath(path)}?ref=${enc(branch)}",
            "*/*",
        )
        return FilePayload(path = path, bytes = result.bytes, contentType = result.contentType)
    }

    override suspend fun listStarred(): List<StarredRepo> {
        val result = mutableListOf<StarredRepo>()
        for (page in 1..ForgeLimits.STAR_MAX_PAGES) {
            val element = http.getJson(
                "$api/user/starred?limit=${ForgeLimits.STAR_PAGE_SIZE}&page=$page",
            )
            val array = element as? JsonArray ?: break
            array.mapNotNullTo(result) { parseRepoSummary(it) }
            if (array.size < ForgeLimits.STAR_PAGE_SIZE) break
        }
        return result
    }
}
