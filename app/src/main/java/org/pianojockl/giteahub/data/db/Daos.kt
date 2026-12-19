package org.pianojockl.giteahub.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites ORDER BY id")
    suspend fun getAll(): List<FavoriteEntity>

    @Query("SELECT * FROM favorites WHERE id = :id")
    fun observeById(id: Long): Flow<FavoriteEntity?>

    @Query("SELECT * FROM favorites WHERE id = :id")
    suspend fun getById(id: Long): FavoriteEntity?

    @Query("SELECT * FROM favorites WHERE repoKey = :key")
    suspend fun getByKey(key: String): FavoriteEntity?

    @Insert
    suspend fun insert(favorite: FavoriteEntity): Long

    @Update
    suspend fun update(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE favorites SET accountId = NULL WHERE accountId = :accountId")
    suspend fun unlinkAccount(accountId: Long)
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE kind = :kind AND serverUrl = :serverUrl ORDER BY id LIMIT 1")
    suspend fun findMatching(kind: String, serverUrl: String): AccountEntity?

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Query("UPDATE accounts SET encryptedWriteToken = :encryptedWriteToken WHERE id = :id")
    suspend fun updateWriteToken(id: Long, encryptedWriteToken: String?)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface OfflineDao {
    @Query("SELECT * FROM offline_snapshots")
    fun observeAll(): Flow<List<OfflineSnapshotEntity>>

    @Query("SELECT * FROM offline_snapshots WHERE favoriteId = :favoriteId")
    suspend fun get(favoriteId: Long): OfflineSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: OfflineSnapshotEntity)

    @Query("DELETE FROM offline_snapshots WHERE favoriteId = :favoriteId")
    suspend fun delete(favoriteId: Long)
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM edit_drafts WHERE favoriteId = :favoriteId AND branch = :branch AND path = :path")
    suspend fun get(favoriteId: Long, branch: String, path: String): EditDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(draft: EditDraftEntity)

    @Query("DELETE FROM edit_drafts WHERE favoriteId = :favoriteId AND branch = :branch AND path = :path")
    suspend fun delete(favoriteId: Long, branch: String, path: String)

    @Query("DELETE FROM edit_drafts WHERE favoriteId = :favoriteId")
    suspend fun deleteForFavorite(favoriteId: Long)
}

@Dao
interface CacheDao {
    @Query("SELECT * FROM directory_cache WHERE favoriteId = :favoriteId AND ref = :ref AND path = :path")
    suspend fun getDirectory(favoriteId: Long, ref: String, path: String): DirectoryCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDirectory(entry: DirectoryCacheEntity)

    @Query("DELETE FROM directory_cache WHERE favoriteId = :favoriteId")
    suspend fun deleteDirectoriesForFavorite(favoriteId: Long)

    @Query("SELECT * FROM path_dates WHERE favoriteId = :favoriteId AND ref = :ref AND path IN (:paths)")
    suspend fun getPathDates(favoriteId: Long, ref: String, paths: List<String>): List<PathDateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPathDates(dates: List<PathDateEntity>)

    @Query("DELETE FROM path_dates WHERE favoriteId = :favoriteId")
    suspend fun deletePathDatesForFavorite(favoriteId: Long)

    @Query("SELECT * FROM file_cache WHERE favoriteId = :favoriteId AND ref = :ref AND path = :path")
    suspend fun getFile(favoriteId: Long, ref: String, path: String): FileCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putFile(entry: FileCacheEntity)

    @Query(
        "UPDATE file_cache SET lastAccessedAt = :accessedAt " +
            "WHERE favoriteId = :favoriteId AND ref = :ref AND path = :path",
    )
    suspend fun touchFile(favoriteId: Long, ref: String, path: String, accessedAt: Long)

    @Query("SELECT * FROM file_cache ORDER BY lastAccessedAt ASC")
    suspend fun allFiles(): List<FileCacheEntity>

    @Query("DELETE FROM file_cache WHERE favoriteId = :favoriteId AND ref = :ref AND path = :path")
    suspend fun deleteFile(favoriteId: Long, ref: String, path: String)

    @Query("DELETE FROM file_cache WHERE favoriteId = :favoriteId")
    suspend fun deleteFilesForFavorite(favoriteId: Long)

    @Query("SELECT * FROM commit_cache WHERE favoriteId = :favoriteId AND ref = :ref AND page = :page")
    suspend fun getCommitPage(favoriteId: Long, ref: String, page: Int): CommitCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCommitPage(entry: CommitCacheEntity)

    @Query("DELETE FROM commit_cache WHERE favoriteId = :favoriteId")
    suspend fun deleteCommitPagesForFavorite(favoriteId: Long)

    @Query("SELECT * FROM commit_detail_cache WHERE favoriteId = :favoriteId AND sha = :sha")
    suspend fun getCommitDetail(favoriteId: Long, sha: String): CommitDetailCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCommitDetail(entry: CommitDetailCacheEntity)

    @Query("DELETE FROM commit_detail_cache WHERE favoriteId = :favoriteId")
    suspend fun deleteCommitDetailsForFavorite(favoriteId: Long)
}
