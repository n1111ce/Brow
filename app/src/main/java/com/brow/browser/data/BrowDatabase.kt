package com.brow.browser.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SavedSiteEntity::class, SavedLinkEntity::class],
    version = 1,
    exportSchema = false
)
abstract class BrowDatabase : RoomDatabase() {
    abstract fun savedSiteDao(): SavedSiteDao

    companion object {
        @Volatile
        private var INSTANCE: BrowDatabase? = null

        fun getInstance(context: Context): BrowDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrowDatabase::class.java,
                    "brow_browser.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
