package org.pianojockl.giteahub.data.forge

import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.EditCommitResult
import org.pianojockl.giteahub.data.model.EditableFile
import org.pianojockl.giteahub.data.model.FileMetadata
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.PullRequestResult
import org.pianojockl.giteahub.data.model.RefSet
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoInfo
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.model.TreeListing
import java.io.InputStream

/** A readable error from a forge API. */
open class ForgeException(val statusCode: Int?, message: String) : java.io.IOException(message)

/**
 * A file or response exceeded the in-memory preview limit. Forge file downloads
 * can still be streamed to disk via [ForgeApi.streamFile].
 */
class FileTooLargeException(
    val fileSize: Long?,
    val contentType: String?,
) : ForgeException(
    null,
    "This file is larger than ${ForgeLimits.MAX_RESPONSE_BYTES / (1024 * 1024)} MB.",
)

/** Read-only operations GiteaHub needs from a forge. */
interface ForgeApi {
    suspend fun currentUsername(): String
    suspend fun getRepository(ref: RepoRef): RepoInfo
    suspend fun getLatestCommit(ref: RepoRef, branch: String): CommitInfo?
    suspend fun listDirectory(ref: RepoRef, refName: String, path: String): List<RepoEntry>

    /** Recursive file tree for the file finder; [TreeListing.truncated] is true when incomplete. */
    suspend fun listTree(ref: RepoRef, refName: String): TreeListing
    suspend fun getFileBytes(ref: RepoRef, refName: String, path: String): FilePayload

    /** Streams raw file bytes into [sink] without an in-memory size limit. */
    suspend fun streamFile(ref: RepoRef, refName: String, path: String, sink: (InputStream) -> Unit)

    /** Streams a zip archive of [refName] (GitHub zipball / Gitea archive) into [sink]. */
    suspend fun streamArchive(ref: RepoRef, refName: String, sink: (InputStream) -> Unit)

    /** Reads a text file together with its blob SHA for a conflict-safe update. */
    suspend fun getFileForEdit(ref: RepoRef, branch: String, path: String): EditableFile

    /**
     * Creates a commit updating [path] on [branch]. [contentBase64] is the new UTF-8
     * file content; [sha] is the blob SHA the edit was based on and is checked by the
     * forge so a concurrent remote change is rejected instead of overwritten.
     */
    suspend fun putFile(
        ref: RepoRef,
        branch: String,
        path: String,
        contentBase64: String,
        sha: String,
        message: String,
    ): EditCommitResult

    /** Creates a new file (text or binary) on [branch]; the forge rejects the request if it exists. */
    suspend fun createFile(
        ref: RepoRef,
        branch: String,
        path: String,
        contentBase64: String,
        message: String,
    ): EditCommitResult

    /** Deletes an existing file identified by its blob [sha]. */
    suspend fun deleteFile(
        ref: RepoRef,
        branch: String,
        path: String,
        sha: String,
        message: String,
    ): EditCommitResult

    /** Reads a file's blob SHA and size without downloading/decoding its content. */
    suspend fun getFileMetadata(ref: RepoRef, branch: String, path: String): FileMetadata

    /** Creates a branch named [branchName] starting at [fromBranch]. */
    suspend fun createBranch(ref: RepoRef, branchName: String, fromBranch: String)

    /** Deletes the branch named [branchName]. */
    suspend fun deleteBranch(ref: RepoRef, branchName: String)

    /** Opens a pull request from [head] into [base] (both branches in this repository). */
    suspend fun createPullRequest(
        ref: RepoRef,
        title: String,
        head: String,
        base: String,
        body: String,
    ): PullRequestResult

    suspend fun listStarred(): List<RepoCandidate>
    suspend fun listAccountRepos(): List<RepoCandidate>
    suspend fun listRefs(ref: RepoRef): RefSet
    suspend fun listCommits(ref: RepoRef, refName: String, page: Int, perPage: Int): List<CommitInfo>

    /** Commit history filtered to one file path (for "History for this file"). */
    suspend fun listCommitsForPath(
        ref: RepoRef,
        refName: String,
        path: String,
        page: Int,
        perPage: Int,
    ): List<CommitInfo>
    suspend fun getCommit(ref: RepoRef, sha: String): CommitDetail
    suspend fun getPathLastModified(ref: RepoRef, refName: String, path: String): Long?

    /**
     * Optional batched lookup of last-commit dates. Returns a map containing every
     * requested path (null value = no commit touches it), or null if this forge/account
     * has no batch implementation and the caller should use [getPathLastModified].
     */
    suspend fun getPathsLastModified(ref: RepoRef, refName: String, paths: List<String>): Map<String, Long?>?
}

/** Limits for the opt-in editor. */
object EditLimits {
    const val MAX_EDIT_BYTES = 512 * 1024
    const val MAX_COMMIT_MESSAGE_CHARS = 4000
}

/** Limits for creating, uploading and authoring through the repository contents API. */
object AuthoringLimits {
    const val MAX_UPLOAD_BYTES = 2 * 1024 * 1024
    const val MAX_PR_TITLE_CHARS = 256
    const val MAX_PR_BODY_CHARS = 8000
}

internal object ForgeLimits {
    const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
    const val REPO_PAGE_SIZE = 50
    const val REPO_MAX_PAGES = 20
    const val REF_PAGE_SIZE = 50
    const val REF_MAX_PAGES = 10
    const val GITHUB_REF_PAGE_SIZE = 100
    const val COMMITS_PER_PAGE = 30
    const val GRAPHQL_DATE_BATCH = 25
    const val GITEA_TREE_PAGE_SIZE = 1000
    const val TREE_MAX_PAGES = 20
}
