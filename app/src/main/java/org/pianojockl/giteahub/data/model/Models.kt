package org.pianojockl.giteahub.data.model

enum class ForgeKind(val label: String) {
    GITHUB("GitHub"),
    GITEA("Gitea"),

    ;

    companion object {
        fun fromName(value: String): ForgeKind =
            entries.firstOrNull { it.name == value } ?: GITEA
    }
}

/** A repository on a specific forge. */
data class RepoRef(
    val kind: ForgeKind,
    val serverUrl: String,
    val owner: String,
    val repo: String,
)

data class RepoInfo(
    val description: String,
    val defaultBranch: String,
    val htmlUrl: String,
    val updatedAt: Long?,
    val isPrivate: Boolean,
    val sizeKb: Long = 0,
    val stars: Long = 0,
    val forks: Long = 0,
)

data class TreeListing(
    val entries: List<RepoEntry> = emptyList(),
    val truncated: Boolean = false,
)

data class RepoEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long?,
    val isSubmodule: Boolean = false,
    /** Populated by the repository screen after last-commit dates are fetched for sorting. */
    val lastModifiedAt: Long? = null,
)

data class FilePayload(
    val path: String,
    val bytes: ByteArray,
    val contentType: String?,
)

data class CommitInfo(
    val sha: String,
    val title: String,
    val authorName: String,
    val date: Long,
    val htmlUrl: String,
)

/** A repository that can be picked when importing from an account (owned, collaborator or starred). */
data class RepoCandidate(
    val owner: String,
    val repo: String,
    val description: String,
    val htmlUrl: String,
    val defaultBranch: String = "main",
    val stars: Long = 0,
    val forks: Long = 0,
    val isPrivate: Boolean = false,
    val isArchived: Boolean = false,
    val isFork: Boolean = false,
    val isTemplate: Boolean = false,
    val topics: List<String> = emptyList(),
    val language: String? = null,
    val updatedAt: Long? = null,
)

data class UserSummary(
    val login: String,
    val htmlUrl: String,
    val avatarUrl: String? = null,
    val type: String = "User",
    val isOrganization: Boolean = false,
)

data class RepositoryDetails(
    val owner: String,
    val repo: String,
    val description: String,
    val htmlUrl: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val isArchived: Boolean,
    val isFork: Boolean,
    val isTemplate: Boolean,
    val stars: Long,
    val forks: Long,
    val watchers: Long,
    val openIssues: Long,
    val topics: List<String>,
    val language: String?,
    val sizeKb: Long,
    val updatedAt: Long?,
    val parent: String? = null,
    val canAdmin: Boolean = false,
    val hasIssues: Boolean = true,
    val hasWiki: Boolean = true,
    val hasPullRequests: Boolean = true,
)

/** Where a repository read was served from, for offline/stale indicators. */
enum class DataOrigin {
    NETWORK,
    FRESH_CACHE,
    STALE_CACHE,
    SNAPSHOT,
}

enum class SocialKind(val label: String) { STARS("Stargazers"), WATCHERS("Watchers"), FORKS("Forks") }

data class SocialEntry(
    val title: String,
    val subtitle: String?,
    val htmlUrl: String,
    val avatarUrl: String? = null,
)

data class IssueSummary(
    val number: Long,
    val title: String,
    val state: String,
    val author: String,
    val updatedAt: Long?,
    val htmlUrl: String,
    val isPullRequest: Boolean = false,
    val repository: String? = null,
    val commentCount: Int = 0,
    val authorAvatarUrl: String? = null,
)

data class IssueDetail(
    val summary: IssueSummary,
    val body: String,
    val createdAt: Long?,
    val labels: List<String>,
)

data class IssueComment(
    val author: String,
    val body: String,
    val createdAt: Long?,
    val authorAvatarUrl: String? = null,
)

data class PullRequestSummary(
    val number: Long,
    val title: String,
    val state: String,
    val author: String,
    val createdAt: Long?,
    val updatedAt: Long?,
    val htmlUrl: String,
    val isDraft: Boolean = false,
    val headRef: String = "",
    val baseRef: String = "",
    val authorAvatarUrl: String? = null,
)

data class PullRequestDetail(
    val summary: PullRequestSummary,
    val body: String,
    val merged: Boolean,
    val mergeable: Boolean?,
    val additions: Long,
    val deletions: Long,
    val changedFiles: Long,
    val commitsCount: Long,
    val headSha: String,
    val baseSha: String,
)

data class WikiPageInfo(
    val title: String,
    val htmlUrl: String? = null,
)

data class WikiPage(
    val title: String,
    val markdown: String,
    val htmlUrl: String? = null,
)

data class ReleaseAsset(
    val name: String,
    val size: Long,
    val downloadUrl: String?,
    val id: Long = 0,
    val apiUrl: String? = null,
)

data class NotificationItem(
    val id: String,
    val title: String,
    val type: String,
    val repository: String?,
    val htmlUrl: String,
    val unread: Boolean,
    val updatedAt: Long?,
    val reason: String? = null,
)

data class UserProfile(
    val login: String,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val htmlUrl: String,
    val bio: String? = null,
    val location: String? = null,
    val company: String? = null,
    val blog: String? = null,
    val followers: Long = 0,
    val following: Long = 0,
    val publicRepos: Long = 0,
    val isOrganization: Boolean = false,
)

data class ReleaseInfo(
    val id: Long,
    val tagName: String,
    val name: String,
    val body: String,
    val isDraft: Boolean,
    val isPrerelease: Boolean,
    val htmlUrl: String,
    val publishedAt: Long?,
    val author: String,
    val authorAvatarUrl: String? = null,
    val sourceZipUrl: String?,
    val sourceTarUrl: String?,
    val assets: List<ReleaseAsset> = emptyList(),
)

data class CommitStatusItem(
    val context: String,
    val description: String,
    val state: String,
    val targetUrl: String?,
)

data class CommitStatus(
    val state: String,
    val statuses: List<CommitStatusItem>,
)

data class RepoSearchResults(
    val repositories: List<RepoCandidate>,
    val issues: List<IssueSummary>,
    val users: List<UserSummary>,
    val organizations: List<UserSummary>,
)

enum class RepoListSource(val label: String) {
    MY("My repositories"),
    STARRED("Starred"),
    WATCHED("Watched"),
    MOST_VISITED("Most visited"),
}

enum class RefKind { BRANCH, TAG }

data class RefInfo(
    val name: String,
    val kind: RefKind,
    val sha: String,
    val isDefault: Boolean = false,
)

data class RefSet(
    val branches: List<RefInfo> = emptyList(),
    val tags: List<RefInfo> = emptyList(),
)

data class CommitFile(
    val filename: String,
    val previousFilename: String? = null,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val changes: Int,
    val patch: String?,
    val binary: Boolean = false,
)

data class CommitDetail(
    val sha: String,
    val title: String,
    val message: String,
    val authorName: String,
    val date: Long,
    val htmlUrl: String,
    val files: List<CommitFile>,
)

/** Account details that are safe to show in the UI (no token). */
data class Account(
    val id: Long,
    val kind: ForgeKind,
    val serverUrl: String,
    val username: String,
    /** False for accounts restored from a backup whose token still has to be entered. */
    val hasToken: Boolean = true,
    /** True when an opt-in write token is stored for this account. */
    val canWrite: Boolean = false,
)

object OfflineStatus {
    const val PENDING = "PENDING"
    const val READY = "READY"
    const val FAILED = "FAILED"
}

/** State of an offline snapshot of a favorite's default branch. */
data class OfflineSnapshot(
    val favoriteId: Long,
    val ref: String,
    val status: String,
    val downloading: Boolean,
    val commitSha: String?,
    val commitAt: Long?,
    val downloadedAt: Long?,
    val sizeBytes: Long,
    val fileCount: Int,
    val error: String?,
    val updatedAt: Long,
) {
    val isReady: Boolean get() = status == OfflineStatus.READY
    val isFailed: Boolean get() = status == OfflineStatus.FAILED
}

/** Result of reading a file for editing; [sha] is the blob SHA needed for a conflict-safe update. */
data class EditableFile(
    val branch: String,
    val path: String,
    val sha: String,
    val text: String,
)


data class EditCommitResult(
    val commitSha: String,
    val contentSha: String,
    val commitUrl: String?,
    val prUrl: String? = null,
    val prError: String? = null,
)

/** Minimal metadata needed to delete a file (including binary/large files). */
data class FileMetadata(
    val sha: String,
    val size: Long,
    val isFile: Boolean,
)

data class PullRequestResult(
    val url: String,
    val number: Int?,
)

/** Local, uncommitted draft of a text edit. */
data class EditDraft(
    val favoriteId: Long,
    val branch: String,
    val path: String,
    val baseSha: String,
    val text: String,
    val updatedAt: Long,
)

data class Favorite(
    val id: Long,
    val kind: ForgeKind,
    val serverUrl: String,
    val owner: String,
    val repo: String,
    val accountId: Long?,
    val description: String,
    val defaultBranch: String,
    val htmlUrl: String,
    val updatedAt: Long?,
    val lastCommitAt: Long?,
    val lastCommitSha: String?,
    val lastCommitTitle: String?,
    val lastCommitAuthor: String?,
    val fetchedAt: Long,
    val lastError: String?,
    val addedAt: Long,
    /** Repository size in KB as reported by the forge. */
    val sizeKb: Long = 0,
    val stars: Long = 0,
    val forks: Long = 0,
) {
    /** The timestamp used for the merged "last modified" ordering. */
    val sortTimestamp: Long get() = lastCommitAt ?: updatedAt ?: 0L

    /** True when the order is based on repository metadata rather than a commit. */
    val isApproximate: Boolean get() = lastCommitAt == null
}

object ForgeUrls {
    const val GITHUB_SERVER = "https://github.com"
    const val GITHUB_API = "https://api.github.com"

    /** Normalizes a forge web base URL so accounts and favorites share a key. */
    fun normalizeServerUrl(kind: ForgeKind, raw: String): String {
        if (kind == ForgeKind.GITHUB) return GITHUB_SERVER
        val trimmed = raw.trim().trimEnd('/')
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return withScheme.lowercase().let { if (it.endsWith("/")) it.dropLast(1) else it }
    }
}
