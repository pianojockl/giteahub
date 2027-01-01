package org.pianojockl.giteahub.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FavoriteEntity::class,
        AccountEntity::class,
        DirectoryCacheEntity::class,
        PathDateEntity::class,
        FileCacheEntity::class,
        OfflineSnapshotEntity::class,
        EditDraftEntity::class,
        CommitCacheEntity::class,
        CommitDetailCacheEntity::class,
        TreeCacheEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class GiteaHubDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun accountDao(): AccountDao
    abstract fun cacheDao(): CacheDao
    abstract fun offlineDao(): OfflineDao
    abstract fun draftDao(): DraftDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `favorites` ADD COLUMN `sizeKb` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `directory_cache` (" +
                        "`favoriteId` INTEGER NOT NULL, `ref` TEXT NOT NULL, `path` TEXT NOT NULL, " +
                        "`entriesJson` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`favoriteId`, `ref`, `path`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `path_dates` (" +
                        "`favoriteId` INTEGER NOT NULL, `ref` TEXT NOT NULL, `path` TEXT NOT NULL, " +
                        "`lastModifiedAt` INTEGER, `fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`favoriteId`, `ref`, `path`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `file_cache` (" +
                        "`favoriteId` INTEGER NOT NULL, `ref` TEXT NOT NULL, `path` TEXT NOT NULL, " +
                        "`bytes` BLOB NOT NULL, `contentType` TEXT, `size` INTEGER NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, `lastAccessedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`favoriteId`, `ref`, `path`))",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `encryptedWriteToken` TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `offline_snapshots` (" +
                        "`favoriteId` INTEGER NOT NULL, `ref` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                        "`downloading` INTEGER NOT NULL, `commitSha` TEXT, `commitAt` INTEGER, " +
                        "`downloadedAt` INTEGER, `sizeBytes` INTEGER NOT NULL, `fileCount` INTEGER NOT NULL, " +
                        "`error` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`favoriteId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `edit_drafts` (" +
                        "`favoriteId` INTEGER NOT NULL, `branch` TEXT NOT NULL, `path` TEXT NOT NULL, " +
                        "`baseSha` TEXT NOT NULL, `text` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`favoriteId`, `branch`, `path`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `commit_cache` (" +
                        "`favoriteId` INTEGER NOT NULL, `ref` TEXT NOT NULL, `page` INTEGER NOT NULL, " +
                        "`commitsJson` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`favoriteId`, `ref`, `page`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `commit_detail_cache` (" +
                        "`favoriteId` INTEGER NOT NULL, `sha` TEXT NOT NULL, " +
                        "`detailJson` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`favoriteId`, `sha`))",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `favorites` ADD COLUMN `stars` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `favorites` ADD COLUMN `forks` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tree_cache` (" +
                        "`favoriteId` INTEGER NOT NULL, `ref` TEXT NOT NULL, " +
                        "`entriesJson` TEXT NOT NULL, `truncated` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`favoriteId`, `ref`))",
                )
            }
        }

        /**
         * Replaces the SQLite BLOB file cache with filesystem-backed metadata.
         * The old cache is regenerable and may contain rows too large for CursorWindow,
         * so dropping it during migration is safe and avoids loading those rows.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `file_cache`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `file_cache` (" +
                        "`favoriteId` INTEGER NOT NULL, `ref` TEXT NOT NULL, `path` TEXT NOT NULL, " +
                        "`fileKey` TEXT NOT NULL, `contentType` TEXT, `size` INTEGER NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, `lastAccessedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`favoriteId`, `ref`, `path`))",
                )
            }
        }

        fun create(context: Context): GiteaHubDatabase =
            androidx.room.Room.databaseBuilder(
                context.applicationContext,
                GiteaHubDatabase::class.java,
                "giteahub.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
    }
}
