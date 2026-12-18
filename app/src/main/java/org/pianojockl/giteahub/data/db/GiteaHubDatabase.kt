package org.pianojockl.giteahub.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [FavoriteEntity::class, AccountEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class GiteaHubDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun accountDao(): AccountDao

    companion object {
        fun create(context: Context): GiteaHubDatabase =
            androidx.room.Room.databaseBuilder(
                context.applicationContext,
                GiteaHubDatabase::class.java,
                "giteahub.db",
            ).build()
    }
}
