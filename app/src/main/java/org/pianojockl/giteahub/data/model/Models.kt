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
)

data class RepoEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long?,
    val isSubmodule: Boolean = false,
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

data class StarredRepo(
    val owner: String,
    val repo: String,
    val description: String,
    val htmlUrl: String,
)

/** Account details that are safe to show in the UI (no token). */
data class Account(
    val id: Long,
    val kind: ForgeKind,
    val serverUrl: String,
    val username: String,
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
