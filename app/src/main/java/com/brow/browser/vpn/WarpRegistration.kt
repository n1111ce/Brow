package com.brow.browser.vpn

import android.content.Context
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class WarpProfile(
    val privateKey: String,
    val addressV4: String,
    val addressV6: String,
    val peerPublicKey: String,
    val endpoint: String,
    val customConfig: String? = null
) {
    fun toWireGuardIni(packageName: String, overrideEndpoint: String? = null): String {
        if (!customConfig.isNullOrBlank()) {
            val normalized = customConfig.replace("AllowedApplications", "IncludedApplications", ignoreCase = true)
            return if (
                normalized.contains("IncludedApplications", ignoreCase = true) ||
                normalized.contains("ExcludedApplications", ignoreCase = true)
            ) {
                normalized
            } else {
                normalized.replace(
                    "[Interface]",
                    "[Interface]\nIncludedApplications = $packageName"
                )
            }
        }
        val addresses = buildString {
            append(if (addressV4.contains("/")) addressV4 else "$addressV4/32")
            if (addressV6.isNotBlank()) {
                append(", ")
                append(if (addressV6.contains("/")) addressV6 else "$addressV6/128")
            }
        }
        val activeEndpoint = overrideEndpoint?.takeIf { it.isNotBlank() } ?: endpoint
        return """
            [Interface]
            PrivateKey = $privateKey
            Address = $addresses
            DNS = 1.1.1.1, 1.0.0.1
            MTU = 1280
            IncludedApplications = $packageName

            [Peer]
            PublicKey = $peerPublicKey
            AllowedIPs = 0.0.0.0/5, 8.0.0.0/7, 11.0.0.0/8, 12.0.0.0/6, 16.0.0.0/4, 32.0.0.0/3, 64.0.0.0/2, 128.0.0.0/3, 160.0.0.0/5, 168.0.0.0/6, 172.0.0.0/12, 172.32.0.0/11, 172.64.0.0/10, 172.128.0.0/9, 173.0.0.0/8, 174.0.0.0/7, 176.0.0.0/4, 192.0.0.0/9, 192.128.0.0/11, 192.160.0.0/13, 192.169.0.0/16, 192.170.0.0/15, 192.172.0.0/14, 192.176.0.0/12, 192.192.0.0/10, 193.0.0.0/8, 194.0.0.0/7, 196.0.0.0/6, 200.0.0.0/5, 208.0.0.0/4, ::/0
            Endpoint = $activeEndpoint
            PersistentKeepalive = 25
        """.trimIndent()
    }
}

class WarpRegistration(context: Context) {

    private val prefs = context.getSharedPreferences("brow_warp_prefs", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun getSavedProfile(): WarpProfile? {
        val custom = prefs.getString("custom_wg_config", null)
        if (!custom.isNullOrBlank()) {
            return WarpProfile(
                privateKey = "",
                addressV4 = "",
                addressV6 = "",
                peerPublicKey = "",
                endpoint = "Custom WireGuard",
                customConfig = custom
            )
        }
        // Discard any legacy profile that was registered without PATCH warp_enabled=true
        if (!prefs.getBoolean("warp_activated", false)) {
            return null
        }
        val priv = prefs.getString("priv_key", null) ?: return null
        val v4 = prefs.getString("addr_v4", null) ?: return null
        val v6 = prefs.getString("addr_v6", "") ?: ""
        val peerPub = prefs.getString("peer_pub", DEFAULT_WARP_PUBKEY) ?: DEFAULT_WARP_PUBKEY
        val endpoint = prefs.getString("endpoint", DEFAULT_WARP_ENDPOINT) ?: DEFAULT_WARP_ENDPOINT
        return WarpProfile(priv, v4, v6, peerPub, endpoint, null)
    }

    fun saveWorkingEndpoint(endpoint: String) {
        prefs.edit().putString("endpoint", endpoint).apply()
    }

    fun getSavedMasqueAccountJson(): String? =
        prefs.getString("masque_account_json", null)?.takeIf { it.isNotBlank() }

    fun saveMasqueAccountJson(accountJson: String) {
        prefs.edit().putString("masque_account_json", accountJson).apply()
    }

    fun getPreferredProtocol(): String =
        prefs.getString("preferred_protocol", PROTO_WIREGUARD) ?: PROTO_WIREGUARD

    fun savePreferredProtocol(protocol: String) {
        prefs.edit().putString("preferred_protocol", protocol).apply()
    }

    fun saveCustomConfig(configIni: String) {
        prefs.edit().putString("custom_wg_config", configIni.trim()).apply()
    }

    fun clearCustomConfig() {
        prefs.edit().remove("custom_wg_config").apply()
    }

    fun resetProfile() {
        prefs.edit().clear().apply()
    }

    suspend fun getOrRegisterProfile(forceNew: Boolean = false): Result<WarpProfile> = withContext(Dispatchers.IO) {
        if (!forceNew) {
            getSavedProfile()?.let { return@withContext Result.success(it) }
        }

        try {
            val keyPair = KeyPair()
            val privKey = keyPair.privateKey.toBase64()
            val pubKey = keyPair.publicKey.toBase64()

            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val bodyJson = JSONObject().apply {
                put("key", pubKey)
                put("install_id", "")
                put("fcm_token", "")
                put("tos", isoFormat.format(Date()))
                put("model", "Android")
                put("type", "Android")
                put("locale", "en_US")
            }

            val mediaType = "application/json; charset=UTF-8".toMediaType()
            val req = Request.Builder()
                .url("https://api.cloudflareclient.com/v0a2158/reg")
                .header("User-Agent", "okhttp/3.12.1")
                .header("CF-Client-Version", "a-6.11-2223")
                .header("Content-Type", "application/json; charset=UTF-8")
                .post(bodyJson.toString().toRequestBody(mediaType))
                .build()

            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Cloudflare WARP registration HTTP ${resp.code}")
                    )
                }
                val text = resp.body?.string() ?: throw IllegalStateException("Empty WARP response")
                val json = JSONObject(text)
                val deviceId = json.optString("id", "")
                val token = json.optString("token", "")

                // CRITICAL: Activate WARP routing on this device via PATCH /reg/{id}
                if (deviceId.isNotBlank() && token.isNotBlank()) {
                    val patchBody = JSONObject().put("warp_enabled", true).toString()
                    val patchReq = Request.Builder()
                        .url("https://api.cloudflareclient.com/v0a2158/reg/$deviceId")
                        .header("User-Agent", "okhttp/3.12.1")
                        .header("CF-Client-Version", "a-6.11-2223")
                        .header("Authorization", "Bearer $token")
                        .header("Content-Type", "application/json; charset=UTF-8")
                        .patch(patchBody.toRequestBody(mediaType))
                        .build()
                    http.newCall(patchReq).execute().use { patchResp ->
                        if (!patchResp.isSuccessful) {
                            return@withContext Result.failure(
                                IllegalStateException("Cloudflare WARP activation HTTP ${patchResp.code}")
                            )
                        }
                    }
                }

                val cfg = json.getJSONObject("config")
                val iface = cfg.getJSONObject("interface")
                val addrs = iface.getJSONObject("addresses")
                val v4 = addrs.optString("v4", "172.16.0.2")
                val v6 = addrs.optString("v6", "")

                val peers = cfg.optJSONArray("peers")
                val peer = peers?.optJSONObject(0)
                val peerPub = peer?.optString("public_key", DEFAULT_WARP_PUBKEY)
                    ?.ifBlank { DEFAULT_WARP_PUBKEY } ?: DEFAULT_WARP_PUBKEY
                val endpointObj = peer?.optJSONObject("endpoint")
                val endpointHost = endpointObj?.optString("host", DEFAULT_WARP_ENDPOINT)
                    ?.ifBlank { DEFAULT_WARP_ENDPOINT } ?: DEFAULT_WARP_ENDPOINT

                val resolvedEndpoint = if (endpointHost.contains(":")) {
                    endpointHost
                } else {
                    "$endpointHost:2408"
                }

                prefs.edit()
                    .putString("priv_key", privKey)
                    .putString("addr_v4", v4)
                    .putString("addr_v6", v6)
                    .putString("peer_pub", peerPub)
                    .putString("endpoint", resolvedEndpoint)
                    .putBoolean("warp_activated", true)
                    .apply()

                Result.success(WarpProfile(privKey, v4, v6, peerPub, resolvedEndpoint))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        const val PROTO_WIREGUARD = "wireguard"
        const val PROTO_MASQUE_H3 = "masque_h3"
        const val PROTO_MASQUE_H2 = "masque_h2"
        const val DEFAULT_WARP_PUBKEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
        const val DEFAULT_WARP_ENDPOINT = "engage.cloudflareclient.com:2408"
        val FALLBACK_ENDPOINTS = listOf(
            // Standard WARP port first
            "162.159.192.1:2408",
            // Non-VPN alternate Cloudflare WARP ports across multiple Anycast ranges
            // (often open on restrictive Wi-Fi firewalls that block 2408/500/4500/1701)
            "162.159.192.1:854",
            "162.159.193.10:894",
            "162.159.195.1:908",
            "162.159.195.2:2506",
            "188.114.96.3:4198",
            "188.114.97.7:7156",
            "162.159.193.5:8854",
            "162.159.192.8:1074",
            // Classic IPsec/L2TP fallback ports
            "162.159.192.1:500",
            "162.159.192.1:4500",
            "162.159.193.10:1701"
        )
    }
}
