package org.pianojockl.giteahub.data.forge

import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoInfo
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.model.StarredRepo

/** A readable error from a forge API. */
class ForgeException(val statusCode: Int?, message: String) : java.io.IOException(message)

/** Read-only operations GiteaHub needs from a forge. */
interface ForgeApi {
    suspend fun currentUsername(): String
    suspend fun getRepository(ref: RepoRef): RepoInfo
    suspend fun getLatestCommit(ref: RepoRef, branch: String): CommitInfo?
    suspend fun listDirectory(ref: RepoRef, branch: String, path: String): List<RepoEntry>
    suspend fun getFileBytes(ref: RepoRef, branch: String, path: String): FilePayload
    suspend fun listStarred(): List<StarredRepo>
}

internal object ForgeLimits {
    const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
    const val STAR_PAGE_SIZE = 50
    const val STAR_MAX_PAGES = 20
}

internal fun ForgeKind.userAgentProduct(): String = "GiteaHub"
