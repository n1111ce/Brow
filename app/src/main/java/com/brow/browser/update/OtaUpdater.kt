package com.brow.browser.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.brow.browser.BuildConfig
import com.brow.browser.data.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class OtaUpdater(private val context: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Brow-Android/${BuildConfig.VERSION_NAME}")
                .build()

            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("GitHub Releases HTTP ${resp.code}")
                    )
                }
                val json = JSONObject(resp.body?.string() ?: "{}")
                val tag = json.optString("tag_name", "v1.0.0")
                val body = json.optString("body", "")
                val assets = json.optJSONArray("assets")

                var apkUrl = ""
                var apkSize = -1L
                var versionJsonUrl = ""
                val assetUrlByName = mutableMapOf<String, Pair<String, Long>>()

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name", "")
                        val dl = a.optString("browser_download_url", "")
                        val size = a.optLong("size", -1L)
                        assetUrlByName[name] = dl to size
                        if (name.endsWith(".apk", ignoreCase = true) && apkUrl.isBlank()) {
                            apkUrl = dl
                            apkSize = size
                        }
                        if (name.equals("version.json", ignoreCase = true)) {
                            versionJsonUrl = dl
                        }
                    }
                }

                var remoteCode = parseVersionCodeFromTag(tag)
                var remoteName = tag.removePrefix("v")
                var apkSha256: String? = null
                var deltaFromCode = -1
                var deltaUrl: String? = null
                var deltaSize = -1L

                if (versionJsonUrl.isNotBlank()) {
                    try {
                        val vReq = Request.Builder().url(versionJsonUrl).build()
                        http.newCall(vReq).execute().use { vResp ->
                            if (vResp.isSuccessful) {
                                val vJson = JSONObject(vResp.body?.string() ?: "{}")
                                remoteCode = vJson.optInt("versionCode", remoteCode)
                                remoteName = vJson.optString("versionName", remoteName)
                                apkSha256 = vJson.optString("apkSha256", "").ifBlank { null }
                                deltaFromCode = vJson.optInt("deltaFromVersionCode", -1)
                                val deltaName = vJson.optString("deltaFileName", "")
                                if (deltaName.isNotBlank()) {
                                    assetUrlByName[deltaName]?.let { (url, size) ->
                                        deltaUrl = url
                                        deltaSize = size
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                }

                val available = apkUrl.isNotBlank() && remoteCode > BuildConfig.VERSION_CODE
                Result.success(
                    UpdateInfo(
                        latestVersionName = remoteName,
                        latestVersionCode = remoteCode,
                        apkDownloadUrl = apkUrl,
                        releaseNotes = body.ifBlank { "Bug fixes and improvements." },
                        isUpdateAvailable = available,
                        apkSha256 = apkSha256,
                        apkSizeBytes = apkSize,
                        deltaFromVersionCode = deltaFromCode,
                        deltaDownloadUrl = deltaUrl,
                        deltaSizeBytes = deltaSize
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Smart OTA download:
     * 1. If a matching BSDIFF40 delta patch exists for the currently installed versionCode,
     *    downloads only the tiny ~1-3 MB patch, applies it to base.apk, and verifies SHA-256.
     * 2. Automatically falls back to the full APK if skipped versions or verification fails.
     */
    suspend fun downloadOrPatchUpdate(
        info: UpdateInfo,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val outApk = File(dir, "Brow-update.apk")
        if (outApk.exists()) outApk.delete()

        val canUseDelta = info.deltaFromVersionCode == BuildConfig.VERSION_CODE &&
            !info.deltaDownloadUrl.isNullOrBlank() &&
            !info.apkSha256.isNullOrBlank()

        if (canUseDelta) {
            val baseApk = File(context.applicationInfo.sourceDir)
            if (baseApk.exists() && baseApk.canRead()) {
                val patchFile = File(dir, "Brow-delta.bsdiff")
                try {
                    val sizeMb = if (info.deltaSizeBytes > 0) {
                        String.format(" (%.1f MB)", info.deltaSizeBytes / (1024.0 * 1024.0))
                    } else ""
                    onStatus("Downloading delta patch$sizeMb...")
                    downloadFile(info.deltaDownloadUrl!!, patchFile) { p ->
                        onProgress(p * 0.65f)
                    }

                    onStatus("Applying delta patch locally...")
                    BsPatch.applyPatch(baseApk, patchFile, outApk) { p ->
                        onProgress(0.65f + p * 0.30f)
                    }

                    onStatus("Verifying APK integrity...")
                    val actualSha = BsPatch.sha256Hex(outApk)
                    if (actualSha.equals(info.apkSha256, ignoreCase = true)) {
                        patchFile.delete()
                        onProgress(1f)
                        return@withContext Result.success(outApk)
                    } else {
                        outApk.delete()
                    }
                } catch (_: Exception) {
                    outApk.delete()
                } finally {
                    patchFile.delete()
                }
            }
        }

        // Full APK fallback
        val fullMb = if (info.apkSizeBytes > 0) {
            String.format(" (%.0f MB)", info.apkSizeBytes / (1024.0 * 1024.0))
        } else ""
        onStatus("Downloading full v${info.latestVersionName}$fullMb...")
        return@withContext try {
            downloadFile(info.apkDownloadUrl, outApk, onProgress)
            onProgress(1f)
            Result.success(outApk)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun downloadFile(url: String, dest: File, onProgress: (Float) -> Unit) {
        if (dest.exists()) dest.delete()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Brow-Android/${BuildConfig.VERSION_NAME}")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Download HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("Empty response body")
            val total = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(32 * 1024)
                    var copied = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        copied += read
                        if (total > 0) {
                            onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
    }

    fun installApk(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun parseVersionCodeFromTag(tag: String): Int {
        val parts = tag.removePrefix("v").split(".")
        return parts.lastOrNull()?.toIntOrNull() ?: 1
    }
}
