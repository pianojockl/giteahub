package org.pianojockl.giteahub.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "favorites",
    indices = [Index(value = ["repoKey"], unique = true)],
)
data class FavoriteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val serverUrl: String,
    val owner: String,
    val repo: String,
    val repoKey: String,
    val accountId: Long? = null,
    val description: String = "",
    val defaultBranch: String = "main",
    val htmlUrl: String = "",
    val updatedAt: Long? = null,
    val lastCommitAt: Long? = null,
    val lastCommitSha: String? = null,
    val lastCommitTitle: String? = null,
    val lastCommitAuthor: String? = null,
    val fetchedAt: Long = 0,
    val lastError: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    /** Repository size in KB as reported by the forge. */
    val sizeKb: Long = 0,
    val stars: Long = 0,
    val forks: Long = 0,
)

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val serverUrl: String,
    val username: String,
    val encryptedToken: String,
    /** Optional opt-in write token, encrypted like the read token. Null means read-only. */
    val encryptedWriteToken: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Cached directory listing, keyed by favorite, revision and path. */
@Entity(tableName = "directory_cache", primaryKeys = ["favoriteId", "ref", "path"])
data class DirectoryCacheEntity(
    val favoriteId: Long,
    val ref: String,
    val path: String,
    val entriesJson: String,
    val fetchedAt: Long,
)

/** Cached last-commit date for one path. A null date means no commit touches the path. */
@Entity(tableName = "path_dates", primaryKeys = ["favoriteId", "ref", "path"])
data class PathDateEntity(
    val favoriteId: Long,
    val ref: String,
    val path: String,
    val lastModifiedAt: Long?,
    val fetchedAt: Long,
)

/**
 * Metadata for cached file previews. Bytes live on the filesystem (see FileCacheStore);
 * storing large BLOBs in SQLite overflows Android's CursorWindow.
 */
@Entity(tableName = "file_cache", primaryKeys = ["favoriteId", "ref", "path"])
data class FileCacheEntity(
    val favoriteId: Long,
    val ref: String,
    val path: String,
    val fileKey: String,
    val contentType: String?,
    val size: Long,
    val fetchedAt: Long,
    val lastAccessedAt: Long,
)

/** Metadata for a downloaded offline snapshot of a favorite's default branch. */
@Entity(tableName = "offline_snapshots")
data class OfflineSnapshotEntity(
    @PrimaryKey val favoriteId: Long,
    val ref: String,
    /** PENDING, READY or FAILED. */
    val status: String,
    val downloading: Boolean = false,
    val commitSha: String? = null,
    val commitAt: Long? = null,
    val downloadedAt: Long? = null,
    val sizeBytes: Long = 0,
    val fileCount: Int = 0,
    val error: String? = null,
    val updatedAt: Long = 0,
)

/** Local draft of an edited file, keyed by favorite, branch and path. */
@Entity(tableName = "edit_drafts", primaryKeys = ["favoriteId", "branch", "path"])
data class EditDraftEntity(
    val favoriteId: Long,
    val branch: String,
    val path: String,
    val baseSha: String,
    val text: String,
    val updatedAt: Long,
)

/** Cached recursive file tree for the repository file finder. */
@Entity(tableName = "tree_cache", primaryKeys = ["favoriteId", "ref"])
data class TreeCacheEntity(
    val favoriteId: Long,
    val ref: String,
    val entriesJson: String,
    val truncated: Boolean,
    val fetchedAt: Long,
)

/** Cached commit-list page for offline History. */
@Entity(tableName = "commit_cache", primaryKeys = ["favoriteId", "ref", "page"])
data class CommitCacheEntity(
    val favoriteId: Long,
    val ref: String,
    val page: Int,
    val commitsJson: String,
    val fetchedAt: Long,
)

/** Cached commit detail with patches. Commit details are immutable for a SHA. */
@Entity(tableName = "commit_detail_cache", primaryKeys = ["favoriteId", "sha"])
data class CommitDetailCacheEntity(
    val favoriteId: Long,
    val sha: String,
    val detailJson: String,
    val fetchedAt: Long,
)
