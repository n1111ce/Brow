package com.brow.browser.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.brow.browser.engine.GeckoEngineManager
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Shared OkHttpClient for in-app popup media playback so we reuse connection and thread pools
 * across popup videos instead of spawning a new pool per stream.
 */
object SharedMediaHttpClient {
    val instance: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

@OptIn(UnstableApi::class)
class GeckoBridgeDataSourceFactory(
    private val geckoEngine: GeckoEngineManager,
    private val referer: String,
    private val headers: Map<String, String>
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        GeckoBridgeDataSource(geckoEngine, referer, headers)
}

@OptIn(UnstableApi::class)
class GeckoBridgeDataSource(
    private val geckoEngine: GeckoEngineManager,
    private val referer: String,
    private val headers: Map<String, String>
) : BaseDataSource(true) {

    private var currentUri: Uri? = null
    private var data: ByteArray = ByteArray(0)
    private var readPosition: Int = 0
    private var bytesRemaining: Int = 0
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        val url = dataSpec.uri.toString()
        val rangeHeader = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() ->
                "bytes=${dataSpec.position}-${dataSpec.position + dataSpec.length - 1}"
            dataSpec.position > 0L ->
                "bytes=${dataSpec.position}-"
            else -> null
        }

        val fetched = runBlocking {
            geckoEngine.fetchBytesViaBrowser(url, referer, rangeHeader, headers)
        }.getOrElse { err ->
            throw IOException(err.message ?: "Browser fetch failed", err)
        }

        if (fetched.size >= 14) {
            val head = String(fetched, 0, min(64, fetched.size), Charsets.UTF_8).trimStart().lowercase()
            if (head.startsWith("<!doctype html") || head.startsWith("<html")) {
                throw IOException("Stream returned HTML instead of video")
            }
        }

        data = fetched
        readPosition = 0
        bytesRemaining = fetched.size
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0) return C.RESULT_END_OF_INPUT
        val toRead = min(length, bytesRemaining)
        System.arraycopy(data, readPosition, buffer, offset, toRead)
        readPosition += toRead
        bytesRemaining -= toRead
        bytesTransferred(toRead)
        return toRead
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        data = ByteArray(0)
        readPosition = 0
        bytesRemaining = 0
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}
