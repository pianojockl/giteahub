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
    ],
    version = 2,
    exportSchema = false,
)
abstract class GiteaHubDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun accountDao(): AccountDao
    abstract fun cacheDao(): CacheDao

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

        fun create(context: Context): GiteaHubDatabase =
            androidx.room.Room.databaseBuilder(
                context.applicationContext,
                GiteaHubDatabase::class.java,
                "giteahub.db",
            ).addMigrations(MIGRATION_1_2).build()
    }
}
