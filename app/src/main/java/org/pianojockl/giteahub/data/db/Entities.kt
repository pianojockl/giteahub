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
)

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val serverUrl: String,
    val username: String,
    val encryptedToken: String,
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

/** Cached file bytes for recently viewed files, READMEs and images (LRU-evicted by size). */
@Entity(tableName = "file_cache", primaryKeys = ["favoriteId", "ref", "path"])
data class FileCacheEntity(
    val favoriteId: Long,
    val ref: String,
    val path: String,
    val bytes: ByteArray,
    val contentType: String?,
    val size: Long,
    val fetchedAt: Long,
    val lastAccessedAt: Long,
)
