package com.brow.browser.data

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.Locale

class BrowRepository(private val dao: SavedSiteDao) {

    val sitesWithLinks: Flow<List<SiteWithLinks>> = combine(
        dao.observeAllSites(),
        dao.observeAllLinks()
    ) { sites, links ->
        val bySite = links.groupBy { it.siteId }
        sites.map { site ->
            SiteWithLinks(site = site, links = bySite[site.id].orEmpty())
        }
    }

    suspend fun saveLinkForUrl(url: String, title: String) {
        val normalizedUrl = normalizeUrl(url)
        val domain = extractDomain(normalizedUrl)
        val site = getOrCreateSite(domain, normalizedUrl)
        val cleanTitle = title.ifBlank { domain }
        val existing = dao.getLinkBySiteAndUrl(site.id, normalizedUrl)
        if (existing == null) {
            dao.insertLink(
                SavedLinkEntity(
                    siteId = site.id,
                    title = cleanTitle,
                    url = normalizedUrl
                )
            )
        } else {
            dao.updateLink(existing.copy(title = cleanTitle))
        }
    }

    suspend fun addSiteOnly(rawUrl: String, customName: String = ""): SavedSiteEntity {
        val normalizedUrl = normalizeUrl(rawUrl)
        val domain = extractDomain(normalizedUrl)
        return getOrCreateSite(domain, normalizedUrl, customName)
    }

    suspend fun deleteSite(site: SavedSiteEntity) {
        dao.deleteSite(site)
    }

    suspend fun deleteLink(link: SavedLinkEntity) {
        dao.deleteLink(link)
    }

    suspend fun renameLink(link: SavedLinkEntity, newTitle: String) {
        if (newTitle.isNotBlank()) {
            dao.updateLink(link.copy(title = newTitle.trim()))
        }
    }

    private suspend fun getOrCreateSite(
        domain: String,
        sampleUrl: String,
        customName: String = ""
    ): SavedSiteEntity {
        val existing = dao.getSiteByDomain(domain)
        if (existing != null) return existing

        val displayName = customName.ifBlank {
            domain.substringBefore(".")
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
        val homepage = "https://$domain"
        val iconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=128"
        val id = dao.insertSite(
            SavedSiteEntity(
                domain = domain,
                displayName = displayName,
                homepageUrl = homepage,
                iconUrl = iconUrl
            )
        )
        return dao.getSiteByDomain(domain) ?: SavedSiteEntity(
            id = id,
            domain = domain,
            displayName = displayName,
            homepageUrl = sampleUrl,
            iconUrl = iconUrl
        )
    }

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
