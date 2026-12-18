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
