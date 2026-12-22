package com.brow.browser.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Persistent user-trained Ad & Popup Blocklist.
 * Learns domains from "Mark as Ad" actions (both initial redirector & final landing domain)
 * and syncs with GeckoView's NavigationDelegate and the built-in WebExtension.
 */
class AdBlockRuleStore(context: Context) {

    private val prefs = context.getSharedPreferences("brow_adblock_rules", Context.MODE_PRIVATE)

    private val _blockedDomains = MutableStateFlow(
        prefs.getStringSet(KEY_DOMAINS, emptySet())?.toSet() ?: emptySet()
    )
    val blockedDomains: StateFlow<Set<String>> = _blockedDomains.asStateFlow()

    private val _blockPopups = MutableStateFlow(
        prefs.getBoolean(KEY_BLOCK_POPUPS, true)
    )
    val blockPopups: StateFlow<Boolean> = _blockPopups.asStateFlow()

    private val _allowedPopupOrigins = MutableStateFlow(
        prefs.getStringSet(KEY_ALLOWED_POPUP_ORIGINS, emptySet())?.toSet() ?: emptySet()
    )
    val allowedPopupOrigins: StateFlow<Set<String>> = _allowedPopupOrigins.asStateFlow()

    fun allowPopupOrigin(domain: String) {
        val norm = normalizeHost(domain)
        if (norm.isBlank() || norm == "other") return
        val updated = _allowedPopupOrigins.value + norm
        prefs.edit().putStringSet(KEY_ALLOWED_POPUP_ORIGINS, updated).apply()
        _allowedPopupOrigins.value = updated
    }

    fun isPopupOriginAllowed(domain: String): Boolean {
        val norm = normalizeHost(domain)
        if (norm.isBlank() || norm == "other") return false
        return _allowedPopupOrigins.value.any { norm == it || norm.endsWith(".$it") }
    }

    fun clearAllowedPopupOrigins() {
        prefs.edit().remove(KEY_ALLOWED_POPUP_ORIGINS).apply()
        _allowedPopupOrigins.value = emptySet()
    }

    fun addBlockedDomains(domains: Collection<String>): List<String> {
        val cleaned = domains
            .map { normalizeHost(it) }
            .filter { it.isNotBlank() && it != "other" && it.contains(".") }
            .distinct()
        if (cleaned.isEmpty()) return emptyList()

        val updated = _blockedDomains.value + cleaned
        prefs.edit().putStringSet(KEY_DOMAINS, updated).apply()
        _blockedDomains.value = updated
        return cleaned
    }

    fun removeBlockedDomain(domain: String) {
        val updated = _blockedDomains.value - normalizeHost(domain)
        prefs.edit().putStringSet(KEY_DOMAINS, updated).apply()
        _blockedDomains.value = updated
    }

    fun clearAll() {
        prefs.edit().remove(KEY_DOMAINS).apply()
        _blockedDomains.value = emptySet()
    }

    fun setBlockPopups(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_POPUPS, enabled).apply()
        _blockPopups.value = enabled
    }

    fun isUrlBlocked(url: String): Boolean {
        val host = normalizeHost(BrowRepository.extractDomain(url))
        if (host.isBlank() || host == "other") return false
        val rules = _blockedDomains.value
        for (rule in rules) {
            if (host == rule || host.endsWith(".$rule")) {
                return true
            }
        }
        return false
    }

    private fun normalizeHost(raw: String): String {
        return raw.trim().lowercase(Locale.US)
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")
    }

    companion object {
        private const val KEY_DOMAINS = "learned_ad_domains"
        private const val KEY_BLOCK_POPUPS = "block_cross_domain_popups"
        private const val KEY_ALLOWED_POPUP_ORIGINS = "allowed_popup_origins"
    }
}
