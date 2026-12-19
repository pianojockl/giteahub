package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.ForgeUrls
import org.pianojockl.giteahub.data.model.RefInfo
import org.pianojockl.giteahub.data.model.RefKind
import org.pianojockl.giteahub.data.model.RefSet
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoInfo
import org.pianojockl.giteahub.data.model.RepoRef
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

    override suspend fun getPathLastModified(ref: RepoRef, refName: String, path: String): Long? {
        val element = try {
            http.getJson("${repoUrl(ref)}/commits?sha=${enc(refName)}&path=${enc(path)}&per_page=1")
        } catch (e: ForgeException) {
            if (e.statusCode == 409) return null
            throw e
        }
        val first = (element as? JsonArray)?.firstOrNull() ?: return null
        return parseCommitElement(first)?.date
    }

    override suspend fun listDirectory(ref: RepoRef, refName: String, path: String): List<RepoEntry> {
        val pathPart = if (path.isBlank()) "" else "/${encPath(path)}"
        val element = http.getJson("${repoUrl(ref)}/contents$pathPart?ref=${enc(refName)}")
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

    override suspend fun getFileBytes(ref: RepoRef, refName: String, path: String): FilePayload {
        val result = http.getBytes(
            "${repoUrl(ref)}/contents/${encPath(path)}?ref=${enc(refName)}",
            "application/vnd.github.raw+json",
        )
        return FilePayload(path = path, bytes = result.bytes, contentType = result.contentType)
    }

    override suspend fun listStarred(): List<RepoCandidate> {
        return try {
            candidatePages("$api/user/starred?per_page=${ForgeLimits.REPO_PAGE_SIZE}")
        } catch (e: ForgeException) {
            // Fine-grained tokens without the Starring permission are rejected by
            // /user/starred. The user endpoint still returns the stars visible to this
            // token when it is requested by the authenticated user.
            if (e.statusCode == 403 || e.statusCode == 404) {
                try {
                    val username = currentUsername()
                    candidatePages("$api/users/${enc(username)}/starred?per_page=${ForgeLimits.REPO_PAGE_SIZE}")
                } catch (_: Exception) {
                    throw e
                }
            } else {
                throw e
            }
        }
    }

    override suspend fun listAccountRepos(): List<RepoCandidate> = candidatePages(
        "$api/user/repos?affiliation=owner,collaborator,organization_member&per_page=${ForgeLimits.REPO_PAGE_SIZE}",
    )

    private suspend fun candidatePages(base: String): List<RepoCandidate> {
        val result = mutableListOf<RepoCandidate>()
        for (page in 1..ForgeLimits.REPO_MAX_PAGES) {
            val separator = if ('?' in base) '&' else '?'
            val element = http.getJson("$base${separator}page=$page")
            val array = element as? JsonArray ?: break
            array.mapNotNullTo(result) { parseRepoSummary(it) }
            if (array.size < ForgeLimits.REPO_PAGE_SIZE) break
        }
        return result
    }

    override suspend fun listRefs(ref: RepoRef): RefSet {
        val branches = mutableListOf<RefInfo>()
        for (page in 1..ForgeLimits.REF_MAX_PAGES) {
            val array = http.getJson(
                "${repoUrl(ref)}/branches?per_page=${ForgeLimits.GITHUB_REF_PAGE_SIZE}&page=$page",
            ) as? JsonArray ?: break
            array.mapNotNullTo(branches) { element ->
                val obj = element as? JsonObject ?: return@mapNotNullTo null
                val name = obj.str("name") ?: return@mapNotNullTo null
                RefInfo(name, RefKind.BRANCH, obj.obj("commit")?.str("sha").orEmpty())
            }
            if (array.size < ForgeLimits.GITHUB_REF_PAGE_SIZE) break
        }
        val tags = mutableListOf<RefInfo>()
        for (page in 1..ForgeLimits.REF_MAX_PAGES) {
            val array = http.getJson(
                "${repoUrl(ref)}/tags?per_page=${ForgeLimits.GITHUB_REF_PAGE_SIZE}&page=$page",
            ) as? JsonArray ?: break
            array.mapNotNullTo(tags) { element ->
                val obj = element as? JsonObject ?: return@mapNotNullTo null
                val name = obj.str("name") ?: return@mapNotNullTo null
                RefInfo(name, RefKind.TAG, obj.obj("commit")?.str("sha").orEmpty())
            }
            if (array.size < ForgeLimits.GITHUB_REF_PAGE_SIZE) break
        }
        return RefSet(branches, tags)
    }

    override suspend fun listCommits(
        ref: RepoRef,
        refName: String,
        page: Int,
        perPage: Int,
    ): List<CommitInfo> {
        val element = try {
            http.getJson("${repoUrl(ref)}/commits?sha=${enc(refName)}&per_page=$perPage&page=$page")
        } catch (e: ForgeException) {
            if (e.statusCode == 409) return emptyList()
            throw e
        }
        val array = element as? JsonArray ?: return emptyList()
        return array.mapNotNull { parseCommitElement(it) }
    }

    override suspend fun getCommit(ref: RepoRef, sha: String): CommitDetail {
        val obj = http.getJson("${repoUrl(ref)}/commits/${enc(sha)}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected commit response from GitHub.")
        val meta = parseCommitDetailMeta(obj)
            ?: throw ForgeException(null, "GitHub did not return commit details.")
        return meta.copy(files = parseGithubCommitFiles(obj))
    }
}
