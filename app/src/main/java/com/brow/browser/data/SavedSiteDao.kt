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

    @Query("SELECT * FROM saved_sites ORDER BY createdAt ASC")
    fun observeAllSites(): Flow<List<SavedSiteEntity>>

    @Query("SELECT * FROM saved_links ORDER BY createdAt DESC")
    fun observeAllLinks(): Flow<List<SavedLinkEntity>>

    @Query("SELECT * FROM saved_sites WHERE domain = :domain LIMIT 1")
    suspend fun getSiteByDomain(domain: String): SavedSiteEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSite(site: SavedSiteEntity): Long

    @Update
    suspend fun updateSite(site: SavedSiteEntity)

    @Delete
    suspend fun deleteSite(site: SavedSiteEntity)

    @Query("SELECT * FROM saved_links WHERE siteId = :siteId AND url = :url LIMIT 1")
    suspend fun getLinkBySiteAndUrl(siteId: Long, url: String): SavedLinkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(link: SavedLinkEntity): Long

    @Update
    suspend fun updateLink(link: SavedLinkEntity)

    @Delete
    suspend fun deleteLink(link: SavedLinkEntity)
}
