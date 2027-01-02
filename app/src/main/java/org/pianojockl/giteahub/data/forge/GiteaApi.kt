package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.pianojockl.giteahub.data.model.*
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.EditCommitResult
import org.pianojockl.giteahub.data.model.EditableFile
import org.pianojockl.giteahub.data.model.FileMetadata
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.PullRequestResult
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
            sizeKb = obj.long("size") ?: 0L,
            stars = obj.long("stars_count") ?: 0L,
            forks = obj.long("forks_count") ?: 0L,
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

    override suspend fun getPathLastModified(ref: RepoRef, refName: String, path: String): Long? {
        val element = try {
            http.getJson(
                "${repoUrl(ref)}/commits?sha=${enc(refName)}&path=${enc(path)}&limit=1" +
                    "&stat=false&verification=false&files=false",
            )
        } catch (e: ForgeException) {
            if (e.statusCode == 409) return null
            throw e
        }
        val first = (element as? JsonArray)?.firstOrNull() ?: return null
        return parseCommitElement(first)?.date
    }

    /** Gitea has no batched history query, so the caller uses cached per-path REST lookups. */
    override suspend fun getPathsLastModified(
        ref: RepoRef,
        refName: String,
        paths: List<String>,
    ): Map<String, Long?>? = null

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
        val entries = mutableListOf<RepoEntry>()
        var collected = 0L
        var total = -1L
        var exhausted = false
        for (page in 1..ForgeLimits.TREE_MAX_PAGES) {
            val obj = http.getJson(
                "${repoUrl(ref)}/git/trees/${enc(refName)}?recursive=true" +
                    "&page=$page&per_page=${ForgeLimits.GITEA_TREE_PAGE_SIZE}",
            ).asObjectOrNull() ?: break
            val array = obj.arr("tree") ?: break
            array.mapNotNullTo(entries) { element ->
                val item = element as? JsonObject ?: return@mapNotNullTo null
                val path = item.str("path") ?: return@mapNotNullTo null
                val type = item.str("type").orEmpty()
                RepoEntry(
                    name = path.substringAfterLast('/'),
                    path = path,
                    isDirectory = type == "tree",
                    size = item.long("size"),
                    isSubmodule = type == "commit",
                )
            }
            collected += array.size
            obj.long("total_count")?.takeIf { it > 0 }?.let { total = it }
            if (total > 0 && collected >= total) {
                exhausted = true
                break
            }
            if (array.size < ForgeLimits.GITEA_TREE_PAGE_SIZE) {
                exhausted = true
                break
            }
        }
        return TreeListing(entries = entries, truncated = !exhausted)
    }

    override suspend fun getFileBytes(ref: RepoRef, refName: String, path: String): FilePayload {
        val result = http.getBytes(
            "${repoUrl(ref)}/raw/${encPath(path)}?ref=${enc(refName)}",
            "*/*",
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
            ?: throw ForgeException(null, "Unexpected response from the Gitea server while creating the file.")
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
            ?: throw ForgeException(null, "Unexpected response from the Gitea server while deleting the file.")
        return parseEditCommitResponse(response)
    }

    override suspend fun getFileMetadata(ref: RepoRef, branch: String, path: String): FileMetadata {
        val obj = http.getJson("${repoUrl(ref)}/contents/${encPath(path)}?ref=${enc(branch)}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected file response from the Gitea server.")
        return parseFileMetadata(obj)
    }

    override suspend fun createBranch(ref: RepoRef, branchName: String, fromBranch: String) {
        val body = buildJsonObject {
            put("new_branch_name", branchName)
            put("old_branch_name", fromBranch)
        }.toString()
        http.postJson("${repoUrl(ref)}/branches", body)
    }

    override suspend fun deleteBranch(ref: RepoRef, branchName: String) {
        http.delete("${repoUrl(ref)}/branches/${enc(branchName)}")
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
            ?: throw ForgeException(null, "Unexpected response from the Gitea server while creating the pull request.")
        return parsePullRequest(response)
    }

    override suspend fun streamFile(
        ref: RepoRef,
        refName: String,
        path: String,
        sink: (InputStream) -> Unit,
    ) {
        http.stream("${repoUrl(ref)}/raw/${encPath(path)}?ref=${enc(refName)}", "*/*", sink)
    }

    override suspend fun streamArchive(ref: RepoRef, refName: String, sink: (InputStream) -> Unit) {
        http.streamArchive(
            url = "${repoUrl(ref)}/archive/${encPath(refName)}.zip",
            accept = "*/*",
            authHosts = emptySet(),
            sink = sink,
        )
    }

    override suspend fun getFileForEdit(ref: RepoRef, branch: String, path: String): EditableFile {
        val obj = http.getJson("${repoUrl(ref)}/contents/${encPath(path)}?ref=${enc(branch)}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected file response from the Gitea server.")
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
            ?: throw ForgeException(null, "Unexpected response from the Gitea server while committing.")
        return parseEditCommitResponse(response)
    }

    override suspend fun listStarred(): List<RepoCandidate> =
        candidatePages("$api/user/starred?limit=${ForgeLimits.REPO_PAGE_SIZE}")

    override suspend fun listAccountRepos(): List<RepoCandidate> =
        candidatePages("$api/user/repos?limit=${ForgeLimits.REPO_PAGE_SIZE}")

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
                "${repoUrl(ref)}/branches?limit=${ForgeLimits.REF_PAGE_SIZE}&page=$page",
            ) as? JsonArray ?: break
            array.mapNotNullTo(branches) { element ->
                val obj = element as? JsonObject ?: return@mapNotNullTo null
                val name = obj.str("name") ?: return@mapNotNullTo null
                // Gitea's branch commit is a payload commit with "id"; tags use "sha".
                val commit = obj.obj("commit")
                val sha = commit?.str("sha") ?: commit?.str("id").orEmpty()
                RefInfo(name, RefKind.BRANCH, sha)
            }
            if (array.size < ForgeLimits.REF_PAGE_SIZE) break
        }
        val tags = mutableListOf<RefInfo>()
        for (page in 1..ForgeLimits.REF_MAX_PAGES) {
            val array = http.getJson(
                "${repoUrl(ref)}/tags?limit=${ForgeLimits.REF_PAGE_SIZE}&page=$page",
            ) as? JsonArray ?: break
            array.mapNotNullTo(tags) { element ->
                val obj = element as? JsonObject ?: return@mapNotNullTo null
                val name = obj.str("name") ?: return@mapNotNullTo null
                val commit = obj.obj("commit")
                val sha = commit?.str("sha") ?: commit?.str("id") ?: obj.str("id").orEmpty()
                RefInfo(name, RefKind.TAG, sha)
            }
            if (array.size < ForgeLimits.REF_PAGE_SIZE) break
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
            http.getJson(
                "${repoUrl(ref)}/commits?sha=${enc(refName)}&limit=$perPage&page=$page" +
                    "&stat=false&verification=false&files=false",
            )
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
                "${repoUrl(ref)}/commits?sha=${enc(refName)}&path=${enc(path)}&limit=$perPage&page=$page" +
                    "&stat=false&verification=false&files=false",
            )
        } catch (e: ForgeException) {
            if (e.statusCode == 409) return emptyList()
            throw e
        }
        val array = element as? JsonArray ?: return emptyList()
        return array.mapNotNull { parseCommitElement(it) }
    }

    override suspend fun getCommit(ref: RepoRef, sha: String): CommitDetail {
        val obj = http.getJson("${repoUrl(ref)}/git/commits/${enc(sha)}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected commit response from the Gitea server.")
        val diffText = http.getText("${repoUrl(ref)}/git/commits/${enc(sha)}.diff", "text/plain")
        return parseGiteaCommit(obj, diffText)
            ?: throw ForgeException(null, "The Gitea server did not return commit details.")
    }
    override suspend fun getRepositoryDetails(ref: RepoRef): RepositoryDetails =
        parseRepositoryDetails(http.getJson(repoUrl(ref)).asObjectOrNull() ?: throw ForgeException(null, "Unexpected repository response from the Gitea server."))

    override suspend fun updateRepository(
        ref: RepoRef, name: String, description: String, private: Boolean,
        archived: Boolean, hasIssues: Boolean, hasWiki: Boolean, hasPullRequests: Boolean, defaultBranch: String,
    ): RepositoryDetails {
        val body = buildJsonObject {
            put("name", name); put("description", description); put("private", private)
            put("archived", archived); put("has_issues", hasIssues); put("has_wiki", hasWiki)
            put("has_pull_requests", hasPullRequests); put("default_branch", defaultBranch)
        }.toString()
        val obj = http.patchJson(repoUrl(ref), body).asObjectOrNull() ?: throw ForgeException(null, "Unexpected repository response from the Gitea server.")
        return parseRepositoryDetails(obj)
    }

    override suspend fun updateTopics(ref: RepoRef, topics: List<String>): List<String> {
        val body = buildJsonObject { put("topics", buildJsonArray { topics.forEach { add(JsonPrimitive(it)) } }) }.toString()
        val obj = http.putJson("${repoUrl(ref)}/topics", body).asObjectOrNull() ?: return topics
        return obj.arr("topics")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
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
        (http.getJson("${repoUrl(ref)}/collaborators?limit=100") as? JsonArray).orEmpty().mapNotNull { parseUser(it) }

    override suspend fun addCollaborator(ref: RepoRef, username: String, permission: String) {
        val giteaPermission = if (permission.equals("push", true)) "write" else permission
        http.putJson("${repoUrl(ref)}/collaborators/${enc(username)}", buildJsonObject { put("permission", giteaPermission) }.toString())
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
        val array = http.getJson("${repoUrl(ref)}/$path?limit=100") as? JsonArray ?: return emptyList()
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
        candidatePages("$api/user/subscriptions?limit=${ForgeLimits.REPO_PAGE_SIZE}")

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
        val obj = http.postJson(url, body).asObjectOrNull() ?: throw ForgeException(null, "Unexpected response from the Gitea server while creating the repository.")
        return parseRepoSummary(obj) ?: throw ForgeException(null, "The Gitea server did not return the new repository.")
    }

    override suspend fun setStar(ref: RepoRef, starred: Boolean) {
        val url = "$api/user/starred/${enc(ref.owner)}/${enc(ref.repo)}"
        if (starred) http.putEmpty(url) else http.delete(url)
    }

    override suspend fun setWatch(ref: RepoRef, watching: Boolean) {
        if (watching) {
            http.putJson("${repoUrl(ref)}/subscription", buildJsonObject { put("watch", "watching") }.toString())
        } else {
            http.delete("${repoUrl(ref)}/subscription")
        }
    }

    override suspend fun forkRepository(ref: RepoRef): RepoCandidate {
        val obj = http.postJson("${repoUrl(ref)}/forks", "{}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected response from the Gitea server while forking.")
        return parseRepoSummary(obj) ?: throw ForgeException(null, "The Gitea server did not return the forked repository.")
    }

    override suspend fun searchRepositories(query: String): List<RepoCandidate> {
        val element = http.getJson("$api/repos/search?q=${enc(query)}&limit=30")
        val array = element as? JsonArray ?: (element as? JsonObject)?.arr("data") ?: return emptyList()
        return array.mapNotNull { parseRepoSummary(it) }
    }

    override suspend fun searchIssues(query: String): List<IssueSummary> {
        val element = http.getJson("$api/repos/issues/search?q=${enc(query)}&state=all&type=issues&limit=30")
        val array = element as? JsonArray ?: (element as? JsonObject)?.arr("data") ?: return emptyList()
        return array.mapNotNull { (it as? JsonObject)?.let { o -> parseIssueSummary(o) } }
    }

    override suspend fun searchUsers(query: String, organizations: Boolean): List<UserSummary> {
        val element = http.getJson("$api/users/search?q=${enc(query)}&limit=30")
        val array = element as? JsonArray ?: (element as? JsonObject)?.arr("data") ?: return emptyList()
        return array.mapNotNull { parseUser(it) }.filter { !organizations || it.isOrganization }
    }

    override suspend fun listUnadoptedRepos(): List<String> {
        val element = http.getJson("$api/admin/unadopted?limit=100")
        val array = element as? JsonArray ?: (element as? JsonObject)?.arr("data") ?: return emptyList()
        return array.mapNotNull { e -> (e as? JsonPrimitive)?.contentOrNull ?: (e as? JsonObject)?.str("name") }
    }

    override suspend fun adoptRepository(owner: String, repoName: String) {
        val body = buildJsonObject { put("repo_name", repoName); put("owner_name", owner) }.toString()
        http.postJson("$api/admin/unadopted", body)
    }

    override suspend fun listIssues(ref: RepoRef, state: String, page: Int): List<IssueSummary> =
        (http.getJson("${repoUrl(ref)}/issues?state=${enc(state)}&type=issues&limit=30&page=$page") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let { o -> parseIssueSummary(o) } }

    override suspend fun getIssue(ref: RepoRef, number: Long): IssueDetail =
        parseIssueDetail(http.getJson("${repoUrl(ref)}/issues/$number").asObjectOrNull() ?: throw ForgeException(null, "Unexpected issue response from the Gitea server."))

    override suspend fun listIssueComments(ref: RepoRef, number: Long, page: Int): List<IssueComment> =
        (http.getJson("${repoUrl(ref)}/issues/$number/comments?limit=50&page=$page") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let { o -> parseIssueComment(o) } }

    override suspend fun listPullRequests(ref: RepoRef, state: String, page: Int): List<PullRequestSummary> =
        (http.getJson("${repoUrl(ref)}/pulls?state=${enc(state)}&limit=30&page=$page&sort=recentupdate") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let { o -> parsePullRequestSummary(o) } }

    override suspend fun getPullRequest(ref: RepoRef, number: Long): PullRequestDetail {
        val obj = http.getJson("${repoUrl(ref)}/pulls/$number").asObjectOrNull() ?: throw ForgeException(null, "Unexpected pull request response from the Gitea server.")
        return parsePullRequestDetail(obj)
    }

    override suspend fun getPullRequestDiff(ref: RepoRef, number: Long): List<CommitFile> =
        parseUnifiedDiff(http.getText("${repoUrl(ref)}/pulls/$number.diff", "text/plain"))

    override suspend fun listPullRequestCommits(ref: RepoRef, number: Long): List<CommitInfo> =
        runCatching {
            (http.getJson("${repoUrl(ref)}/pulls/$number/commits?limit=30") as? JsonArray).orEmpty().mapNotNull { parseCommitElement(it) }
        }.getOrDefault(emptyList())

    override suspend fun listReleases(ref: RepoRef, page: Int): List<ReleaseInfo> {
        val array = http.getJson("${repoUrl(ref)}/releases?limit=30&page=$page") as? JsonArray ?: return emptyList()
        return array.mapIndexedNotNull { index, element ->
            val obj = element as? JsonObject ?: return@mapIndexedNotNull null
            val tag = obj.str("tag_name") ?: return@mapIndexedNotNull null
            val id = obj.long("id") ?: 0L
            val base = "$webBase/${ref.owner}/${ref.repo}"
            val assets = if (index < 10) {
                runCatching {
                    (http.getJson("${repoUrl(ref)}/releases/$id/assets") as? JsonArray).orEmpty().mapNotNull { a ->
                        val asset = a as? JsonObject ?: return@mapNotNull null
                        val name = asset.str("name") ?: return@mapNotNull null
                        val assetId = asset.long("id") ?: 0L
                        ReleaseAsset(
                            name = name,
                            size = asset.long("size") ?: 0L,
                            downloadUrl = "$base/releases/download/${encPath(tag)}/${encPath(name)}",
                            id = assetId,
                            apiUrl = assetId.takeIf { it > 0L }?.let { "${repoUrl(ref)}/releases/$id/assets/$it" },
                        )
                    }
                }.getOrDefault(emptyList())
            } else emptyList()
            ReleaseInfo(
                id = id,
                tagName = tag,
                name = obj.str("name").orEmpty().ifBlank { tag },
                body = obj.str("body").orEmpty(),
                isDraft = obj.bool("draft"),
                isPrerelease = obj.bool("prerelease"),
                htmlUrl = obj.str("html_url").orEmpty(),
                publishedAt = parseDate(obj.str("published_at")) ?: parseDate(obj.str("created_at")),
                author = obj.obj("author")?.str("login") ?: obj.obj("author")?.str("username").orEmpty(),
                authorAvatarUrl = obj.obj("author")?.str("avatar_url")?.takeIf { it.isNotBlank() },
                sourceZipUrl = "$base/archive/${encPath(tag)}.zip",
                sourceTarUrl = "$base/archive/${encPath(tag)}.tar.gz",
                assets = assets,
            )
        }
    }

    override suspend fun getCommitStatus(ref: RepoRef, sha: String): CommitStatus? =
        runCatching { parseCommitStatus(http.getJson("${repoUrl(ref)}/commits/${enc(sha)}/status").asObjectOrNull() ?: error("empty")) }.getOrNull()


    override suspend fun addIssueComment(ref: RepoRef, number: Long, body: String): IssueComment {
        val payload = http.postJson(
            "${repoUrl(ref)}/issues/$number/comments",
            buildJsonObject { put("body", body) }.toString(),
        ).asObjectOrNull() ?: throw ForgeException(null, "Unexpected comment response from the Gitea server.")
        return parseIssueComment(payload)
    }

    override suspend fun createIssue(ref: RepoRef, title: String, body: String): IssueSummary {
        val payload = http.postJson(
            "${repoUrl(ref)}/issues",
            buildJsonObject { put("title", title); put("body", body) }.toString(),
        ).asObjectOrNull() ?: throw ForgeException(null, "Unexpected issue response from the Gitea server.")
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
            put("do", method)
            if (!message.isNullOrBlank()) put("merge_message_field", message)
        }.toString()
        http.postJson("${repoUrl(ref)}/pulls/$number/merge", payload)
    }


    override suspend fun listNotifications(): List<NotificationItem> =
        (http.getJson("$api/notifications?all=false&limit=30") as? JsonArray).orEmpty()
            .mapNotNull { parseGiteaNotification(it) }

    override suspend fun markNotificationRead(threadId: String) {
        http.patchEmpty("$api/notifications/threads/${enc(threadId)}?to-status=read")
    }

    override suspend fun markAllNotificationsRead() {
        http.putEmpty("$api/notifications?to-status=read")
    }

    override suspend fun getUserProfile(login: String): UserProfile {
        var organization = false
        val element = runCatching { http.getJson("$api/users/${enc(login)}") }.getOrElse { error ->
            if (error is ForgeException && error.statusCode == 404) {
                organization = true
                http.getJson("$api/orgs/${enc(login)}")
            } else {
                throw error
            }
        }
        val obj = element.asObjectOrNull() ?: throw ForgeException(null, "Unexpected profile response from the Gitea server.")
        return parseGiteaUserProfile(obj, organization)
    }

    override suspend fun getUserRepositories(login: String, page: Int): List<RepoCandidate> {
        val element = runCatching { http.getJson("$api/users/${enc(login)}/repos?limit=30&page=$page") }.getOrElse { error ->
            if (error is ForgeException && error.statusCode == 404) {
                http.getJson("$api/orgs/${enc(login)}/repos?limit=30&page=$page")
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


    override suspend fun listWikiPages(ref: RepoRef): List<WikiPageInfo> {
        val element = http.getJson("${repoUrl(ref)}/wiki/pages")
        val array = element as? JsonArray ?: (element as? JsonObject)?.arr("data") ?: return emptyList()
        return array.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val title = obj.str("title")?.takeIf { it.isNotBlank() }
                ?: obj.str("sub_url")?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            WikiPageInfo(title = title, htmlUrl = obj.str("html_url")?.takeIf { it.isNotBlank() })
        }
    }

    override suspend fun getWikiPage(ref: RepoRef, pageName: String): WikiPage {
        val obj = http.getJson("${repoUrl(ref)}/wiki/page/${encPath(pageName)}").asObjectOrNull()
            ?: throw ForgeException(null, "Unexpected wiki response from the Gitea server.")
        val encoded = obj.str("content_base64").orEmpty()
        val markdown = if (encoded.isNotBlank()) {
            runCatching { String(java.util.Base64.getDecoder().decode(encoded), Charsets.UTF_8) }
                .getOrElse { obj.str("content").orEmpty() }
        } else {
            obj.str("content").orEmpty()
        }
        return WikiPage(
            title = obj.str("title")?.takeIf { it.isNotBlank() } ?: pageName,
            markdown = markdown,
            htmlUrl = obj.str("html_url")?.takeIf { it.isNotBlank() },
        )
    }

}
