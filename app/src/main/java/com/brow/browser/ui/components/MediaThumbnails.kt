package com.brow.browser.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.brow.browser.data.DownloadTask
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * In-memory LRU bitmap cache for local MediaStore / video frame thumbnails so scrolling
 * playlists, clip lists, and download libraries stays silky smooth at 120Hz without re-decoding.
 */
object VideoThumbnailCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 16L)
        .toInt()
        .coerceIn(8 * 1024, 32 * 1024)

    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    suspend fun load(context: Context, uriString: String, widthPx: Int, heightPx: Int): Bitmap? {
        val cacheKey = "$uriString@${widthPx}x$heightPx"
        cache.get(cacheKey)?.let { return it }

        val decoded = withContext(Dispatchers.IO) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            val fromResolver = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    context.contentResolver.loadThumbnail(uri, Size(widthPx, heightPx), null)
                }.getOrNull()
            } else {
                null
            }
            if (fromResolver != null) return@withContext fromResolver

            // Reliable fallback for API < 29 or when MediaStore thumbnail hasn't indexed yet.
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(
                    500_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: retriever.frameAtTime
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
        if (decoded != null) {
            cache.put(cacheKey, decoded)
        }
        return decoded
    }
}

/**
 * Unified video/media thumbnail box supporting local MediaStore URIs (with LRU cache &
 * MediaMetadataRetriever fallback), remote poster URLs, animated quarter-turn rotation
 * without clipping distortion, and optional overlay content (badges, play button, etc.).
 */
@Composable
fun MediaThumbnail(
    savedUri: String?,
    fallbackPosterUrl: String?,
    modifier: Modifier = Modifier,
    rotationDegrees: Int = 0,
    cornerRadius: Dp = BrowRadius.sm,
    decodeWidthPx: Int = 360,
    decodeHeightPx: Int = 240,
    placeholderIcon: ImageVector = Icons.Default.Movie,
    placeholderIconSize: Dp = 22.dp,
    borderColor: Color = SurfaceBorder,
    contentDescription: String? = null,
    overlay: (@Composable BoxScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val normalizedRotation = DownloadTask.normalizeRotationDegrees(rotationDegrees)
    val animatedRotation by animateFloatAsState(
        targetValue = normalizedRotation.toFloat(),
        label = "thumb_rotation"
    )
    val isQuarterTurn = normalizedRotation == 90 || normalizedRotation == 270
    val cacheKey = remember(savedUri, decodeWidthPx, decodeHeightPx) {
        savedUri?.let { "$it@${decodeWidthPx}x$decodeHeightPx" }
    }
    var localBitmap by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { VideoThumbnailCache.get(it) })
    }

    LaunchedEffect(savedUri, decodeWidthPx, decodeHeightPx) {
        if (savedUri.isNullOrBlank()) {
            localBitmap = null
        } else if (localBitmap == null) {
            localBitmap = VideoThumbnailCache.load(context, savedUri, decodeWidthPx, decodeHeightPx)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(SurfaceSlate)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(1.dp, borderColor, shape)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            val imageModifier = if (isQuarterTurn) {
                Modifier
                    .requiredSize(width = maxHeight, height = maxWidth)
                    .graphicsLayer { rotationZ = animatedRotation }
            } else {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = animatedRotation }
            }

            when {
                localBitmap != null -> {
                    Image(
                        bitmap = localBitmap!!.asImageBitmap(),
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = imageModifier
                    )
                }
                !fallbackPosterUrl.isNullOrBlank() -> {
                    AsyncImage(
                        model = fallbackPosterUrl,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = imageModifier
                    )
                }
                else -> {
                    Icon(
                        imageVector = placeholderIcon,
                        contentDescription = contentDescription,
                        tint = TextTertiary,
                        modifier = Modifier.size(placeholderIconSize)
                    )
                }
            }
        }
        if (overlay != null) {
            overlay()
        }
    }
}
