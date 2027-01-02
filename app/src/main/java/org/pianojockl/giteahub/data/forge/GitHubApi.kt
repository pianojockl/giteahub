package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.pianojockl.giteahub.data.model.*
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.EditCommitResult
import org.pianojockl.giteahub.data.model.EditableFile
import org.pianojockl.giteahub.data.model.FileMetadata
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.PullRequestResult
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.ForgeUrls
import org.pianojockl.giteahub.data.model.RefInfo
import org.pianojockl.giteahub.data.model.RefKind
import org.pianojockl.giteahub.data.model.RefSet
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoInfo
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.model.TreeListing
import okhttp3.OkHttpClient
import java.io.InputStream

internal class GitHubApi(
    client: OkHttpClient,
    token: String?,
    private val api: String = ForgeUrls.GITHUB_API,
) : ForgeApi {

    private val hasToken = !token.isNullOrBlank()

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
            sizeKb = obj.long("size") ?: 0L,
            stars = obj.long("stargazers_count") ?: 0L,
            forks = obj.long("forks_count") ?: 0L,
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

    /**
     * Signed-in GitHub accounts get a batched GraphQL lookup: up to
     * [ForgeLimits.GRAPHQL_DATE_BATCH] paths per HTTP request instead of one REST
     * request per directory entry. Unauthenticated users fall back to REST.
     */
    override suspend fun getPathsLastModified(
        ref: RepoRef,
        refName: String,
        paths: List<String>,
    ): Map<String, Long?>? {
        if (!hasToken) return null
        if (paths.isEmpty()) return emptyMap()
        val result = linkedMapOf<String, Long?>()
        for (chunk in paths.chunked(ForgeLimits.GRAPHQL_DATE_BATCH)) {
            val aliases = chunk.mapIndexed { index, path ->
                "p$index: history(first: 1, path: ${JsonPrimitive(path)}) { nodes { committedDate } }"
            }.joinToString(" ")
            val query = "query { repository(owner: ${JsonPrimitive(ref.owner)}, name: ${JsonPrimitive(ref.repo)}) " +
                "{ object(expression: ${JsonPrimitive(refName)}) { __typename ... on Commit { $aliases } } } }"
            val response = graphql(query)
            val obj = response.obj("data")?.obj("repository")?.obj("object")
                ?: throw ForgeException(null, "GitHub returned no commit for revision $refName.")
            if (obj.str("__typename") != "Commit") {
                throw ForgeException(null, "Revision $refName cannot be queried for file dates.")
            }
            chunk.forEachIndexed { index, path ->
                val node = obj.obj("p$index")?.arr("nodes")?.firstOrNull()?.asObjectOrNull()
                result[path] = parseDate(node?.str("committedDate"))
            }
        }
        return result
    }

    private suspend fun graphql(query: String): JsonObject {
        val body = buildJsonObject { put("query", query) }.toString()
        val parsed = http.postJson("$api/graphql", body).asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from GitHub GraphQL.")
        val errors = parsed.arr("errors")
        if (errors != null && errors.isNotEmpty()) {
            val message = (errors.firstOrNull() as? JsonObject)?.str("message")
            throw ForgeException(null, message ?: "GitHub GraphQL request failed.")
        }
        return parsed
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

    override suspend fun listTree(ref: RepoRef, refName: String): TreeListing {
        val obj = http.getJson("${repoUrl(ref)}/git/trees/${enc(refName)}?recursive=1").asObjectOrNull()
            ?: return TreeListing()
        val entries = obj.arr("tree")?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val path = item.str("path") ?: return@mapNotNull null
            val type = item.str("type").orEmpty()
            RepoEntry(
                name = path.substringAfterLast('/'),
                path = path,
                isDirectory = type == "tree",
                size = item.long("size"),
                isSubmodule = type == "commit",
            )
        }.orEmpty()
        return TreeListing(entries = entries, truncated = obj.bool("truncated"))
    }

    override suspend fun getFileBytes(ref: RepoRef, refName: String, path: String): FilePayload {
        val result = http.getBytes(
            "${repoUrl(ref)}/contents/${encPath(path)}?ref=${enc(refName)}",
            "application/vnd.github.raw+json",
        )
        return FilePayload(path = path, bytes = result.bytes, contentType = result.contentType)
    }

    override suspend fun createFile(
        ref: RepoRef,
        branch: String,
        path: String,
        contentBase64: String,
        message: String,
    ): EditCommitResult {
        val body = buildJsonObject {
            put("message", message)
            put("content", contentBase64)
            put("branch", branch)
        }.toString()
        val response = http.putJson("${repoUrl(ref)}/contents/${encPath(path)}", body).asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from GitHub while creating the file.")
        return parseEditCommitResponse(response)
    }

    override suspend fun deleteFile(
        ref: RepoRef,
        branch: String,
        path: String,
        sha: String,
        message: String,
    ): EditCommitResult {
        val body = buildJsonObject {
            put("message", message)
            put("sha", sha)
            put("branch", branch)
        }.toString()
        val response = http.deleteJson("${repoUrl(ref)}/contents/${encPath(path)}", body).asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from GitHub while deleting the file.")
        return parseEditCommitResponse(response)
    }

    override suspend fun getFileMetadata(ref: RepoRef, branch: String, path: String): FileMetadata {
        val obj = http.getJson("${repoUrl(ref)}/contents/${encPath(path)}?ref=${enc(branch)}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected file response from GitHub.")
        return parseFileMetadata(obj)
    }

    override suspend fun createBranch(ref: RepoRef, branchName: String, fromBranch: String) {
        val base = http.getJson("${repoUrl(ref)}/git/ref/heads/${encPath(fromBranch)}").asObjectOrNull()
            ?: throw ForgeException(null, "Could not resolve the base branch \"$fromBranch\".")
        val baseSha = base.obj("object")?.str("sha")?.takeIf { it.isNotBlank() }
            ?: throw ForgeException(null, "Could not resolve the base branch \"$fromBranch\".")
        val body = buildJsonObject {
            put("ref", "refs/heads/$branchName")
            put("sha", baseSha)
        }.toString()
        http.postJson("${repoUrl(ref)}/git/refs", body)
    }

    override suspend fun deleteBranch(ref: RepoRef, branchName: String) {
        http.delete("${repoUrl(ref)}/git/refs/heads/${encPath(branchName)}")
    }

    override suspend fun createPullRequest(
        ref: RepoRef,
        title: String,
        head: String,
        base: String,
        body: String,
    ): PullRequestResult {
        val payload = buildJsonObject {
            put("title", title)
            put("head", head)
            put("base", base)
            put("body", body)
        }.toString()
        val response = http.postJson("${repoUrl(ref)}/pulls", payload).asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from GitHub while creating the pull request.")
        return parsePullRequest(response)
    }

    override suspend fun streamFile(
        ref: RepoRef,
        refName: String,
        path: String,
        sink: (InputStream) -> Unit,
    ) {
        http.stream(
            "${repoUrl(ref)}/contents/${encPath(path)}?ref=${enc(refName)}",
            "application/vnd.github.raw+json",
            sink,
        )
    }

    override suspend fun streamArchive(ref: RepoRef, refName: String, sink: (InputStream) -> Unit) {
        http.streamArchive(
            url = "${repoUrl(ref)}/zipball/${enc(refName)}",
            accept = "application/vnd.github+json",
            authHosts = setOf("codeload.github.com", "github.com"),
            sink = sink,
        )
    }

    override suspend fun getFileForEdit(ref: RepoRef, branch: String, path: String): EditableFile {
        val obj = http.getJson("${repoUrl(ref)}/contents/${encPath(path)}?ref=${enc(branch)}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected file response from GitHub.")
        return parseEditableFile(obj, branch, path)
    }

    override suspend fun putFile(
        ref: RepoRef,
        branch: String,
        path: String,
        contentBase64: String,
        sha: String,
        message: String,
    ): EditCommitResult {
        val body = buildJsonObject {
            put("message", message)
            put("content", contentBase64)
            put("sha", sha)
            put("branch", branch)
        }.toString()
        val response = http.putJson("${repoUrl(ref)}/contents/${encPath(path)}", body).asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from GitHub while committing.")
        return parseEditCommitResponse(response)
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

    override suspend fun listCommitsForPath(
        ref: RepoRef,
        refName: String,
        path: String,
        page: Int,
        perPage: Int,
    ): List<CommitInfo> {
        val element = try {
            http.getJson(
                "${repoUrl(ref)}/commits?sha=${enc(refName)}&path=${enc(path)}&per_page=$perPage&page=$page",
            )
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
    override suspend fun getRepositoryDetails(ref: RepoRef): RepositoryDetails =
        parseRepositoryDetails(http.getJson(repoUrl(ref)).asObjectOrNull() ?: throw ForgeException(null, "Unexpected repository response from GitHub."))

    override suspend fun updateRepository(
        ref: RepoRef, name: String, description: String, private: Boolean,
        archived: Boolean, hasIssues: Boolean, hasWiki: Boolean, hasPullRequests: Boolean, defaultBranch: String,
    ): RepositoryDetails {
        val body = buildJsonObject {
            put("name", name); put("description", description); put("private", private)
            put("archived", archived); put("has_issues", hasIssues); put("has_wiki", hasWiki)
            put("has_pull_requests", hasPullRequests); put("default_branch", defaultBranch)
        }.toString()
        val obj = http.patchJson(repoUrl(ref), body).asObjectOrNull() ?: throw ForgeException(null, "Unexpected repository response from GitHub.")
        return parseRepositoryDetails(obj)
    }

    override suspend fun updateTopics(ref: RepoRef, topics: List<String>): List<String> {
        val body = buildJsonObject { put("names", buildJsonArray { topics.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }) }.toString()
        val obj = http.putJson("${repoUrl(ref)}/topics", body).asObjectOrNull() ?: return topics
        return obj.arr("names")?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }.orEmpty()
    }

    override suspend fun transferRepository(ref: RepoRef, newOwner: String) {
        http.postJson("${repoUrl(ref)}/transfer", buildJsonObject { put("new_owner", newOwner) }.toString())
    }

    override suspend fun deleteRepository(ref: RepoRef) {
        http.delete(repoUrl(ref))
    }

    override suspend fun getLanguages(ref: RepoRef): Map<String, Long> {
        val obj = http.getJson("${repoUrl(ref)}/languages").asObjectOrNull() ?: return emptyMap()
        return obj.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.longOrNull?.let { k to it } }.toMap()
    }

    override suspend fun listCollaborators(ref: RepoRef): List<UserSummary> =
        (http.getJson("${repoUrl(ref)}/collaborators?per_page=100") as? JsonArray).orEmpty().mapNotNull { parseUser(it) }

    override suspend fun addCollaborator(ref: RepoRef, username: String, permission: String) {
        val ghPermission = if (permission.equals("write", true)) "push" else permission
        http.putJson("${repoUrl(ref)}/collaborators/${enc(username)}", buildJsonObject { put("permission", ghPermission) }.toString())
    }

    override suspend fun removeCollaborator(ref: RepoRef, username: String) {
        http.delete("${repoUrl(ref)}/collaborators/${enc(username)}")
    }

    override suspend fun getSocialList(ref: RepoRef, kind: SocialKind): List<SocialEntry> {
        val path = when (kind) {
            SocialKind.STARS -> "stargazers"
            SocialKind.WATCHERS -> "subscribers"
            SocialKind.FORKS -> "forks"
        }
        val array = http.getJson("${repoUrl(ref)}/$path?per_page=100") as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            if (kind == SocialKind.FORKS) {
                val repo = parseRepoSummary(element) ?: return@mapNotNull null
                SocialEntry("${repo.owner}/${repo.repo}", repo.description.takeIf { d -> d.isNotBlank() }, repo.htmlUrl)
            } else {
                val user = parseUser(element) ?: return@mapNotNull null
                SocialEntry(user.login, user.type, user.htmlUrl, user.avatarUrl)
            }
        }
    }

    override suspend fun listWatchedRepos(): List<RepoCandidate> =
        candidatePages("$api/user/subscriptions?per_page=${ForgeLimits.REPO_PAGE_SIZE}")

    override suspend fun isStarred(ref: RepoRef): Boolean? =
        when (http.getStatusCode("$api/user/starred/${enc(ref.owner)}/${enc(ref.repo)}")) {
            200, 204 -> true
            404 -> false
            else -> null
        }

    override suspend fun isWatching(ref: RepoRef): Boolean? =
        when (http.getStatusCode("${repoUrl(ref)}/subscription")) {
            200 -> true
            404 -> false
            else -> null
        }

    override suspend fun createRepository(owner: String?, name: String, description: String, private: Boolean): RepoCandidate {
        val body = buildJsonObject { put("name", name); put("description", description); put("private", private) }.toString()
        val url = if (owner.isNullOrBlank()) "$api/user/repos" else "$api/orgs/${enc(owner)}/repos"
        val obj = http.postJson(url, body).asObjectOrNull() ?: throw ForgeException(null, "Unexpected response from GitHub while creating the repository.")
        return parseRepoSummary(obj) ?: throw ForgeException(null, "GitHub did not return the new repository.")
    }

    override suspend fun setStar(ref: RepoRef, starred: Boolean) {
        val url = "$api/user/starred/${enc(ref.owner)}/${enc(ref.repo)}"
        if (starred) http.putEmpty(url) else http.delete(url)
    }

    override suspend fun setWatch(ref: RepoRef, watching: Boolean) {
        if (watching) {
            http.putJson("${repoUrl(ref)}/subscription", buildJsonObject { put("subscribed", true); put("ignored", false) }.toString())
        } else {
            http.delete("${repoUrl(ref)}/subscription")
        }
    }

    override suspend fun forkRepository(ref: RepoRef): RepoCandidate {
        val obj = http.postJson("${repoUrl(ref)}/forks", "{}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from GitHub while forking.")
        return parseRepoSummary(obj) ?: throw ForgeException(null, "GitHub did not return the forked repository.")
    }

    override suspend fun searchRepositories(query: String): List<RepoCandidate> {
        val obj = http.getJson("$api/search/repositories?q=${enc(query)}&per_page=30").asObjectOrNull() ?: return emptyList()
        return obj.arr("items")?.mapNotNull { parseRepoSummary(it) }.orEmpty()
    }

    override suspend fun searchIssues(query: String): List<IssueSummary> {
        val obj = http.getJson("$api/search/issues?q=${enc(query)}&per_page=30").asObjectOrNull() ?: return emptyList()
        return obj.arr("items")?.mapNotNull { (it as? JsonObject)?.let { o -> parseIssueSummary(o) } }.orEmpty()
    }

    override suspend fun searchUsers(query: String, organizations: Boolean): List<UserSummary> {
        val q = if (organizations) "$query type:org" else query
        val obj = http.getJson("$api/search/users?q=${enc(q)}&per_page=30").asObjectOrNull() ?: return emptyList()
        return obj.arr("items").orEmpty().mapNotNull { parseUser(it) }
            .filter { !organizations || it.isOrganization || it.type.equals("Organization", true) }
    }

    override suspend fun listUnadoptedRepos(): List<String> =
        throw ForgeException(null, "Unadopted repositories are only available for Gitea/Forgejo admin accounts.")

    override suspend fun adoptRepository(owner: String, repoName: String) {
        throw ForgeException(null, "Unadopted repositories are only available for Gitea/Forgejo admin accounts.")
    }

    override suspend fun listIssues(ref: RepoRef, state: String, page: Int): List<IssueSummary> =
        (http.getJson("${repoUrl(ref)}/issues?state=${enc(state)}&per_page=30&page=$page") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let { o -> parseIssueSummary(o) } }
            .filter { !it.isPullRequest }

    override suspend fun getIssue(ref: RepoRef, number: Long): IssueDetail =
        parseIssueDetail(http.getJson("${repoUrl(ref)}/issues/$number").asObjectOrNull() ?: throw ForgeException(null, "Unexpected issue response from GitHub."))

    override suspend fun listIssueComments(ref: RepoRef, number: Long, page: Int): List<IssueComment> =
        (http.getJson("${repoUrl(ref)}/issues/$number/comments?per_page=50&page=$page") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let { o -> parseIssueComment(o) } }

    override suspend fun listPullRequests(ref: RepoRef, state: String, page: Int): List<PullRequestSummary> =
        (http.getJson("${repoUrl(ref)}/pulls?state=${enc(state)}&per_page=30&page=$page") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let { o -> parsePullRequestSummary(o) } }

    override suspend fun getPullRequest(ref: RepoRef, number: Long): PullRequestDetail =
        parsePullRequestDetail(http.getJson("${repoUrl(ref)}/pulls/$number").asObjectOrNull() ?: throw ForgeException(null, "Unexpected pull request response from GitHub."))

    override suspend fun getPullRequestDiff(ref: RepoRef, number: Long): List<CommitFile> =
        parseUnifiedDiff(http.getText("${repoUrl(ref)}/pulls/$number", "application/vnd.github.diff"))

    override suspend fun listPullRequestCommits(ref: RepoRef, number: Long): List<CommitInfo> =
        (http.getJson("${repoUrl(ref)}/pulls/$number/commits?per_page=30") as? JsonArray).orEmpty().mapNotNull { parseCommitElement(it) }

    override suspend fun listReleases(ref: RepoRef, page: Int): List<ReleaseInfo> {
        val array = http.getJson("${repoUrl(ref)}/releases?per_page=30&page=$page") as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val tag = obj.str("tag_name") ?: return@mapNotNull null
            val base = "https://github.com/${ref.owner}/${ref.repo}"
            ReleaseInfo(
                id = obj.long("id") ?: 0L,
                tagName = tag,
                name = obj.str("name").orEmpty().ifBlank { tag },
                body = obj.str("body").orEmpty(),
                isDraft = obj.bool("draft"),
                isPrerelease = obj.bool("prerelease"),
                htmlUrl = obj.str("html_url").orEmpty(),
                publishedAt = parseDate(obj.str("published_at")) ?: parseDate(obj.str("created_at")),
                author = obj.obj("author")?.str("login").orEmpty(),
                authorAvatarUrl = obj.obj("author")?.str("avatar_url")?.takeIf { it.isNotBlank() },
                sourceZipUrl = "$base/archive/refs/tags/${encPath(tag)}.zip",
                sourceTarUrl = "$base/archive/refs/tags/${encPath(tag)}.tar.gz",
                assets = obj.arr("assets")?.mapNotNull { a ->
                    val asset = a as? JsonObject ?: return@mapNotNull null
                    ReleaseAsset(
                        name = asset.str("name") ?: return@mapNotNull null,
                        size = asset.long("size") ?: 0L,
                        downloadUrl = asset.str("browser_download_url"),
                        id = asset.long("id") ?: 0L,
                        apiUrl = asset.str("url"),
                    )
                }.orEmpty(),
            )
        }
    }

    override suspend fun getCommitStatus(ref: RepoRef, sha: String): CommitStatus? =
        runCatching { parseCommitStatus(http.getJson("${repoUrl(ref)}/commits/${enc(sha)}/status").asObjectOrNull() ?: error("empty")) }.getOrNull()


    override suspend fun addIssueComment(ref: RepoRef, number: Long, body: String): IssueComment {
        val payload = http.postJson(
            "${repoUrl(ref)}/issues/$number/comments",
            buildJsonObject { put("body", body) }.toString(),
        ).asObjectOrNull() ?: throw ForgeException(null, "Unexpected comment response from GitHub.")
        return parseIssueComment(payload)
    }

    override suspend fun createIssue(ref: RepoRef, title: String, body: String): IssueSummary {
        val payload = http.postJson(
            "${repoUrl(ref)}/issues",
            buildJsonObject { put("title", title); put("body", body) }.toString(),
        ).asObjectOrNull() ?: throw ForgeException(null, "Unexpected issue response from GitHub.")
        return parseIssueSummary(payload)
    }

    override suspend fun setIssueState(ref: RepoRef, number: Long, state: String) {
        http.patchJson(
            "${repoUrl(ref)}/issues/$number",
            buildJsonObject { put("state", state) }.toString(),
        )
    }

    override suspend fun setPullRequestState(ref: RepoRef, number: Long, state: String) {
        http.patchJson(
            "${repoUrl(ref)}/pulls/$number",
            buildJsonObject { put("state", state) }.toString(),
        )
    }

    override suspend fun mergePullRequest(ref: RepoRef, number: Long, method: String, message: String?) {
        val payload = buildJsonObject {
            put("merge_method", method)
            if (!message.isNullOrBlank()) put("commit_message", message)
        }.toString()
        http.putJson("${repoUrl(ref)}/pulls/$number/merge", payload)
    }


    override suspend fun listNotifications(): List<NotificationItem> =
        (http.getJson("$api/notifications?all=false&per_page=30") as? JsonArray).orEmpty()
            .mapNotNull { parseGitHubNotification(it) }

    override suspend fun markNotificationRead(threadId: String) {
        http.putEmpty("$api/notifications/threads/${enc(threadId)}")
    }

    override suspend fun markAllNotificationsRead() {
        http.putJsonNoContent("$api/notifications", buildJsonObject { put("read", true) }.toString())
    }

    override suspend fun getUserProfile(login: String): UserProfile {
        val obj = http.getJson("$api/users/${enc(login)}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected profile response from GitHub.")
        return parseGitHubUserProfile(obj)
    }

    override suspend fun getUserRepositories(login: String, page: Int): List<RepoCandidate> {
        val element = runCatching {
            http.getJson("$api/users/${enc(login)}/repos?per_page=30&page=$page&sort=updated")
        }.getOrElse { error ->
            if (error is ForgeException && error.statusCode == 404) {
                http.getJson("$api/orgs/${enc(login)}/repos?per_page=30&page=$page&sort=updated")
            } else {
                throw error
            }
        }
        return (element as? JsonArray).orEmpty().mapNotNull { parseRepoSummary(it) }
    }

    override suspend fun streamReleaseAsset(ref: RepoRef, asset: ReleaseAsset, sink: (InputStream) -> Unit) {
        val url = asset.apiUrl?.takeIf { it.isNotBlank() } ?: asset.downloadUrl
            ?: throw ForgeException(null, "This release asset has no download URL.")
        http.stream(url, "application/octet-stream", sink)
    }


    override suspend fun listWikiPages(ref: RepoRef): List<WikiPageInfo> =
        throw ForgeException(null, "Reading wikis is only supported for Gitea/Forgejo repositories.")

    override suspend fun getWikiPage(ref: RepoRef, pageName: String): WikiPage =
        throw ForgeException(null, "Reading wikis is only supported for Gitea/Forgejo repositories.")

}
