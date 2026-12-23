package com.brow.browser.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SavedSiteEntity::class, ShortcutListEntity::class, SavedLinkEntity::class],
    version = 3,
    exportSchema = false
)
abstract class BrowDatabase : RoomDatabase() {
    abstract fun savedSiteDao(): SavedSiteDao

    companion object {
        @Volatile
        private var INSTANCE: BrowDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shortcut_lists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `siteId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`siteId`) REFERENCES `saved_sites`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shortcut_lists_siteId` ON `shortcut_lists` (`siteId`)")
                db.execSQL("ALTER TABLE `saved_links` ADD COLUMN `listId` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `saved_links` ADD COLUMN `thumbnailUrl` TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_links_listId` ON `saved_links` (`listId`)")

                // Create a default "Saved" list tab for every existing shortcut and move its existing links into it
                db.execSQL(
                    """
                    INSERT INTO `shortcut_lists` (`siteId`, `name`, `sortOrder`, `createdAt`)
                    SELECT `id`, 'Saved', 0, `createdAt` FROM `saved_sites`
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE `saved_links`
                    SET `listId` = (
                        SELECT `shortcut_lists`.`id`
                        FROM `shortcut_lists`
                        WHERE `shortcut_lists`.`siteId` = `saved_links`.`siteId`
                        ORDER BY `shortcut_lists`.`sortOrder` ASC, `shortcut_lists`.`id` ASC
                        LIMIT 1
                    )
                    WHERE `listId` IS NULL
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `saved_sites` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    UPDATE `saved_sites`
                    SET `sortOrder` = (
                        SELECT COUNT(*)
                        FROM `saved_sites` AS `s2`
                        WHERE `s2`.`createdAt` < `saved_sites`.`createdAt`
                           OR (`s2`.`createdAt` = `saved_sites`.`createdAt` AND `s2`.`id` < `saved_sites`.`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BrowDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrowDatabase::class.java,
                    "brow_browser.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
