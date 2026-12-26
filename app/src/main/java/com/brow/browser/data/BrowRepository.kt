package com.brow.browser.data

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.Locale

class BrowRepository(private val dao: SavedSiteDao) {

    val sitesWithLinks: Flow<List<SiteWithLinks>> = combine(
        dao.observeAllSites(),
        dao.observeAllLists(),
        dao.observeAllLinks()
    ) { sites, lists, links ->
        val listsBySite = lists.groupBy { it.siteId }
        val linksBySite = links.groupBy { it.siteId }
        sites.map { site ->
            SiteWithLinks(
                site = site,
                lists = listsBySite[site.id].orEmpty().sortedBy { it.sortOrder },
                links = linksBySite[site.id].orEmpty()
            )
        }
    }

    suspend fun saveLinkForUrl(
        url: String,
        title: String,
        listId: Long? = null,
        thumbnailUrl: String? = null
    ) {
        val normalizedUrl = normalizeUrl(url)
        val domain = extractDomain(normalizedUrl)
        val site = getOrCreateSite(domain, normalizedUrl)
        val targetListId = listId ?: ensureDefaultList(site.id).id
        val cleanTitle = title.ifBlank { domain }
        val cleanThumb = thumbnailUrl?.takeIf { it.isNotBlank() }
        val existing = dao.getLinkBySiteAndUrl(site.id, normalizedUrl)
        if (existing == null) {
            dao.insertLink(
                SavedLinkEntity(
                    siteId = site.id,
                    title = cleanTitle,
                    url = normalizedUrl,
                    listId = targetListId,
                    thumbnailUrl = cleanThumb
                )
            )
        } else {
            dao.updateLink(
                existing.copy(
                    title = cleanTitle,
                    listId = listId ?: existing.listId ?: targetListId,
                    thumbnailUrl = cleanThumb ?: existing.thumbnailUrl
                )
            )
        }
    }

    suspend fun updateLinkThumbnailIfSaved(url: String, thumbnailUrl: String) {
        if (url.isBlank() || thumbnailUrl.isBlank()) return
        val normalized = normalizeUrl(url)
        val noSlash = normalized.trimEnd('/')
        val withSlash = "$noSlash/"
        val existing = dao.getLinkByUrl(normalized)
            ?: dao.getLinkByUrl(url)
            ?: dao.getLinkByUrl(noSlash)
            ?: dao.getLinkByUrl(withSlash)
            ?: return
        if (existing.thumbnailUrl != thumbnailUrl) {
            dao.updateLink(existing.copy(thumbnailUrl = thumbnailUrl))
        }
    }

    suspend fun clearLinkThumbnail(link: SavedLinkEntity) {
        dao.updateLink(link.copy(thumbnailUrl = null))
    }

    suspend fun addSiteOnly(rawUrl: String, customName: String = ""): SavedSiteEntity {
        val normalizedUrl = normalizeUrl(rawUrl)
        val domain = extractDomain(normalizedUrl)
        val site = getOrCreateSite(domain, normalizedUrl, customName)
        ensureDefaultList(site.id)
        return site
    }

    suspend fun getListsForSite(siteId: Long): List<ShortcutListEntity> {
        ensureDefaultList(siteId)
        return dao.getListsForSite(siteId).sortedBy { it.sortOrder }
    }

    suspend fun updateSite(site: SavedSiteEntity, newName: String, newHomepageUrl: String) {
        val cleanName = newName.trim().ifBlank { site.displayName }
        val cleanUrl = if (newHomepageUrl.isNotBlank()) normalizeUrl(newHomepageUrl) else site.homepageUrl
        val newDomain = extractDomain(cleanUrl)
        val newIcon = "https://www.google.com/s2/favicons?domain=$newDomain&sz=128"
        dao.updateSite(
            site.copy(
                displayName = cleanName,
                homepageUrl = cleanUrl,
                iconUrl = newIcon
            )
        )
    }

    suspend fun deleteSite(site: SavedSiteEntity) {
        dao.deleteSite(site)
    }

    suspend fun reorderSites(orderedSites: List<SavedSiteEntity>) {
        val updated = orderedSites.mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        dao.updateSites(updated)
    }

    suspend fun createList(siteId: Long, name: String): ShortcutListEntity {
        val existing = dao.getListsForSite(siteId)
        val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val cleanName = name.trim().ifBlank { "List ${existing.size + 1}" }
        val entity = ShortcutListEntity(siteId = siteId, name = cleanName, sortOrder = nextOrder)
        val id = dao.insertList(entity)
        return entity.copy(id = id)
    }

    suspend fun renameList(list: ShortcutListEntity, newName: String) {
        val clean = newName.trim()
        if (clean.isNotBlank()) {
            dao.updateList(list.copy(name = clean))
        }
    }

    suspend fun reorderLists(orderedLists: List<ShortcutListEntity>) {
        val updated = orderedLists.mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        dao.updateLists(updated)
    }

    suspend fun deleteList(list: ShortcutListEntity) {
        val siblings = dao.getListsForSite(list.siteId).filter { it.id != list.id }
        if (siblings.isEmpty()) {
            // Keep at least one list; just rename it back to "Saved" instead of deleting
            dao.updateList(list.copy(name = "Saved", sortOrder = 0))
            return
        }
        val fallbackId = siblings.first().id
        dao.moveLinksBetweenLists(oldListId = list.id, targetListId = fallbackId)
        dao.deleteList(list)
        reorderLists(siblings)
    }

    suspend fun deleteLink(link: SavedLinkEntity) {
        dao.deleteLink(link)
    }

    suspend fun updateLink(link: SavedLinkEntity, newTitle: String, newListId: Long?) {
        val cleanTitle = newTitle.trim().ifBlank { link.title }
        dao.updateLink(link.copy(title = cleanTitle, listId = newListId ?: link.listId))
    }

    suspend fun renameLink(link: SavedLinkEntity, newTitle: String) {
        if (newTitle.isNotBlank()) {
            dao.updateLink(link.copy(title = newTitle.trim()))
        }
    }

    private suspend fun ensureDefaultList(siteId: Long): ShortcutListEntity {
        val existing = dao.getListsForSite(siteId)
        if (existing.isNotEmpty()) return existing.first()
        val def = ShortcutListEntity(siteId = siteId, name = "Saved", sortOrder = 0)
        val id = dao.insertList(def)
        return def.copy(id = id)
    }

    private suspend fun getOrCreateSite(
        domain: String,
        sampleUrl: String,
        customName: String = ""
    ): SavedSiteEntity {
        val existing = dao.getSiteByDomain(domain)
        if (existing != null) {
            ensureDefaultList(existing.id)
            return existing
        }

        val displayName = customName.ifBlank {
            domain.substringBefore(".")
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
        val homepage = "https://$domain"
        val iconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=128"
        val nextSortOrder = (dao.getMaxSiteSortOrder() ?: -1) + 1
        val id = dao.insertSite(
            SavedSiteEntity(
                domain = domain,
                displayName = displayName,
                homepageUrl = homepage,
                iconUrl = iconUrl,
                sortOrder = nextSortOrder
            )
        )
        val created = dao.getSiteByDomain(domain) ?: SavedSiteEntity(
            id = id,
            domain = domain,
            displayName = displayName,
            homepageUrl = sampleUrl,
            iconUrl = iconUrl,
            sortOrder = nextSortOrder
        )
        ensureDefaultList(created.id)
        return created
    }

    suspend fun mergeSyncedSite(
        domain: String,
        displayName: String,
        homepageUrl: String,
        listNames: List<String>,
        links: List<SyncedLinkInput>
    ): Int {
        if (domain.isBlank()) return 0
        val sampleUrl = homepageUrl.ifBlank { "https://$domain" }
        val site = getOrCreateSite(domain, sampleUrl, displayName)
        val existingLists = getListsForSite(site.id).toMutableList()
        val listIdByName = mutableMapOf<String, Long>()
        existingLists.forEach { listIdByName[it.name.lowercase(Locale.US)] = it.id }

        listNames.forEach { rawName ->
            val clean = rawName.trim()
            if (clean.isNotBlank() && !listIdByName.containsKey(clean.lowercase(Locale.US))) {
                val created = createList(site.id, clean)
                listIdByName[created.name.lowercase(Locale.US)] = created.id
            }
        }

        var addedCount = 0
        links.forEach { link ->
            val normalized = normalizeUrl(link.url)
            val targetListId = link.listName
                ?.trim()
                ?.lowercase(Locale.US)
                ?.let { listIdByName[it] }
                ?: existingLists.firstOrNull()?.id
                ?: ensureDefaultList(site.id).id
            val existing = dao.getLinkBySiteAndUrl(site.id, normalized)
            if (existing == null) {
                dao.insertLink(
                    SavedLinkEntity(
                        siteId = site.id,
                        title = link.title.ifBlank { domain },
                        url = normalized,
                        listId = targetListId,
                        thumbnailUrl = link.thumbnailUrl?.takeIf { it.isNotBlank() }
                    )
                )
                addedCount++
            } else if (existing.thumbnailUrl.isNullOrBlank() && !link.thumbnailUrl.isNullOrBlank()) {
                dao.updateLink(existing.copy(thumbnailUrl = link.thumbnailUrl))
            }
        }
        return addedCount
    }

    data class SyncedLinkInput(
        val url: String,
        val title: String,
        val listName: String?,
        val thumbnailUrl: String?
    )

    companion object {
        fun normalizeUrl(input: String): String {
            val trimmed = input.trim()
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                return trimmed
            }
            return if (trimmed.contains(".") && !trimmed.contains(" ")) {
                "https://$trimmed"
            } else {
                "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
            }
        }

        fun extractDomain(url: String): String {
            return try {
                val host = Uri.parse(url).host?.lowercase(Locale.US) ?: return "other"
                host.removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
            } catch (_: Exception) {
                "other"
            }
        }
    }
}
