package com.brow.browser.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedSiteDao {

    @Query("SELECT * FROM saved_sites ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAllSites(): Flow<List<SavedSiteEntity>>

    @Query("SELECT MAX(sortOrder) FROM saved_sites")
    suspend fun getMaxSiteSortOrder(): Int?

    @Query("SELECT * FROM shortcut_lists ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAllLists(): Flow<List<ShortcutListEntity>>

    @Query("SELECT * FROM saved_links ORDER BY createdAt DESC")
    fun observeAllLinks(): Flow<List<SavedLinkEntity>>

    @Query("SELECT * FROM saved_sites WHERE domain = :domain LIMIT 1")
    suspend fun getSiteByDomain(domain: String): SavedSiteEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSite(site: SavedSiteEntity): Long

    @Update
    suspend fun updateSite(site: SavedSiteEntity)

    @Update
    suspend fun updateSites(sites: List<SavedSiteEntity>)

    @Delete
    suspend fun deleteSite(site: SavedSiteEntity)

    @Query("SELECT * FROM shortcut_lists WHERE siteId = :siteId ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getListsForSite(siteId: Long): List<ShortcutListEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertList(list: ShortcutListEntity): Long

    @Update
    suspend fun updateList(list: ShortcutListEntity)

    @Update
    suspend fun updateLists(lists: List<ShortcutListEntity>)

    @Delete
    suspend fun deleteList(list: ShortcutListEntity)

    @Query("UPDATE saved_links SET listId = :targetListId WHERE listId = :oldListId")
    suspend fun moveLinksBetweenLists(oldListId: Long, targetListId: Long)

    @Query("SELECT * FROM saved_links WHERE siteId = :siteId AND url = :url LIMIT 1")
    suspend fun getLinkBySiteAndUrl(siteId: Long, url: String): SavedLinkEntity?

    @Query("SELECT * FROM saved_links WHERE url = :url LIMIT 1")
    suspend fun getLinkByUrl(url: String): SavedLinkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(link: SavedLinkEntity): Long

    @Update
    suspend fun updateLink(link: SavedLinkEntity)

    @Delete
    suspend fun deleteLink(link: SavedLinkEntity)
}
