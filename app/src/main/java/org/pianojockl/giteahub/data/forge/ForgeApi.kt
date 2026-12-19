package org.pianojockl.giteahub.data.forge

import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoInfo
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.model.RefSet

/** A readable error from a forge API. */
class ForgeException(val statusCode: Int?, message: String) : java.io.IOException(message)

/** Read-only operations GiteaHub needs from a forge. */
interface ForgeApi {
    suspend fun currentUsername(): String
    suspend fun getRepository(ref: RepoRef): RepoInfo
    suspend fun getLatestCommit(ref: RepoRef, branch: String): CommitInfo?
    suspend fun listDirectory(ref: RepoRef, refName: String, path: String): List<RepoEntry>
    suspend fun getFileBytes(ref: RepoRef, refName: String, path: String): FilePayload
    suspend fun listStarred(): List<RepoCandidate>
    suspend fun listAccountRepos(): List<RepoCandidate>
    suspend fun listRefs(ref: RepoRef): RefSet
    suspend fun listCommits(ref: RepoRef, refName: String, page: Int, perPage: Int): List<CommitInfo>
    suspend fun getCommit(ref: RepoRef, sha: String): CommitDetail
    suspend fun getPathLastModified(ref: RepoRef, refName: String, path: String): Long?
}

internal object ForgeLimits {
    const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
    const val REPO_PAGE_SIZE = 50
    const val REPO_MAX_PAGES = 20
    const val REF_PAGE_SIZE = 50
    const val REF_MAX_PAGES = 10
    const val GITHUB_REF_PAGE_SIZE = 100
    const val COMMITS_PER_PAGE = 30
}
