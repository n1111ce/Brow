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
                var versionJsonUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name", "")
                        val dl = a.optString("browser_download_url", "")
                        if (name.endsWith(".apk", ignoreCase = true) && apkUrl.isBlank()) {
                            apkUrl = dl
                        }
                        if (name.equals("version.json", ignoreCase = true)) {
                            versionJsonUrl = dl
                        }
                    }
                }

                var remoteCode = parseVersionCodeFromTag(tag)
                var remoteName = tag.removePrefix("v")

                if (versionJsonUrl.isNotBlank()) {
                    try {
                        val vReq = Request.Builder().url(versionJsonUrl).build()
                        http.newCall(vReq).execute().use { vResp ->
                            if (vResp.isSuccessful) {
                                val vJson = JSONObject(vResp.body?.string() ?: "{}")
                                remoteCode = vJson.optInt("versionCode", remoteCode)
                                remoteName = vJson.optString("versionName", remoteName)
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
                        isUpdateAvailable = available
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadApk(
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "Brow-update.apk")
            if (outFile.exists()) outFile.delete()

            val req = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "Brow-Android/${BuildConfig.VERSION_NAME}")
                .build()

            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("APK download HTTP ${resp.code}")
                val body = resp.body ?: throw IllegalStateException("Empty APK body")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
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
            onProgress(1f)
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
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
        // Expects tags like v1.0.12 -> 12
        val parts = tag.removePrefix("v").split(".")
        return parts.lastOrNull()?.toIntOrNull() ?: 1
    }
}
