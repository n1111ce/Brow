package com.brow.browser.ui.media

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.brow.browser.data.PlaylistExportState
import com.brow.browser.ui.PlaylistSortMode
import com.brow.browser.ui.components.BrowPillChip
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary

/**
 * Unified horizontal sort mode strip used across Downloader playlists and Video Studio.
 */
@Composable
fun SortModeBar(
    activeMode: PlaylistSortMode,
    ascending: Boolean,
    onSelectMode: (PlaylistSortMode) -> Unit,
    modifier: Modifier = Modifier,
    modes: List<PlaylistSortMode> = PlaylistSortMode.entries,
    isCustomOrderActive: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 0.dp)
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isCustomOrderActive) {
            item(key = "custom_order_badge") {
                BrowPillChip(
                    label = "Custom",
                    selected = true,
                    onClick = { onSelectMode(activeMode) },
                    selectedContainerColor = AccentPrimary.copy(alpha = 0.2f),
                    selectedContentColor = AccentPrimary
                )
            }
        }
        items(modes, key = { it.name }) { mode ->
            val isSelected = !isCustomOrderActive && activeMode == mode
            val icon = when {
                mode == PlaylistSortMode.RANDOM -> Icons.Default.Casino
                isSelected && mode != PlaylistSortMode.SIMILARITY ->
                    if (ascending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward
                else -> null
            }
            BrowPillChip(
                label = mode.label,
                selected = isSelected,
                onClick = { onSelectMode(mode) },
                leadingIcon = icon
            )
        }
    }
}

/**
 * Unified multi-select batch action bar for clips in Downloader and Video Studio.
 */
@Composable
fun SelectionActionBar(
    selectedCount: Int,
    totalCount: Int,
    onToggleSelectAll: () -> Unit,
    onBatchEdit: () -> Unit,
    onMove: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onExportSelected: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BrowRadius.md),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, AccentPrimary.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(PillShape)
                    .background(SurfaceHover)
                    .clickable(onClick = onToggleSelectAll)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SelectAll,
                        contentDescription = null,
                        tint = AccentPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (selectedCount == totalCount && totalCount > 0) "None" else "All",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
            }

            Text(
                text = "$selectedCount",
                style = MaterialTheme.typography.labelLarge,
                color = AccentPrimary,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.weight(1f))

            if (selectedCount > 0) {
                CompactBarAction(
                    icon = Icons.Default.ContentCut,
                    label = "Edit",
                    tint = TextPrimary,
                    onClick = onBatchEdit
                )
                CompactBarAction(
                    icon = Icons.AutoMirrored.Filled.DriveFileMove,
                    label = "Move",
                    tint = TextPrimary,
                    onClick = onMove
                )
                if (onExportSelected != null) {
                    CompactBarAction(
                        icon = Icons.Default.MovieCreation,
                        label = "Export",
                        tint = BgObsidian,
                        containerColor = TextPrimary,
                        onClick = onExportSelected
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(SurfaceSlate)
                    .clickable(onClick = onDone),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Exit selection",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactBarAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    containerColor: Color = SurfaceHover
) {
    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Unified combined-video export progress/completion/error banner shared by Downloader & Studio.
 */
@Composable
fun ExportProgressBanner(
    state: PlaylistExportState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onPlayOutput: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = when {
        state.error != null -> AccentRed
        state.isCompleted -> AccentGreen
        else -> AccentPrimary
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BrowRadius.md),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when {
                        state.error != null -> Icons.Default.ErrorOutline
                        state.isCompleted -> Icons.Default.CheckCircle
                        else -> Icons.Default.MovieCreation
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            state.isRunning -> "Exporting ${state.playlistName}"
                            state.isCompleted -> "Combined video ready"
                            else -> "Export failed"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val detail = state.error ?: state.statusText
                    if (detail.isNotBlank()) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.error != null) AccentRed else TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (state.isRunning) {
                    Text(
                        text = "${(state.progress.coerceIn(0f, 1f) * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Cancel", color = AccentRed, style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    if (state.isCompleted && !state.outputUri.isNullOrBlank() && onPlayOutput != null) {
                        Row(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(TextPrimary)
                                .clickable { onPlayOutput(state.outputUri) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = BgObsidian,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                "Play",
                                style = MaterialTheme.typography.labelMedium,
                                color = BgObsidian,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(SurfaceSlate)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            if (state.isRunning) {
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .clip(PillShape),
                    color = accent,
                    trackColor = SurfaceBorder
                )
            }
        }
    }
}

/**
 * Smooth, jitter-free Canvas media scrubber bar shared by Video Studio & Floating Popup Player.
 */
@Composable
fun MediaScrubberBar(
    fraction: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    bufferedFraction: Float = 0f,
    activeColor: Color = TextPrimary,
    bufferedColor: Color = Color.White.copy(alpha = 0.28f),
    trackColor: Color = Color.White.copy(alpha = 0.16f),
    trackHeight: Dp = 3.5.dp,
    touchHeight: Dp = 28.dp,
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }

    val displayFraction = if (isDragging) dragFraction else fraction.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(touchHeight)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val f = (offset.x / widthPx).coerceIn(0f, 1f)
                    onSeekFraction(f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        onScrubbingChanged(true)
                        dragFraction = (offset.x / widthPx).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        onSeekFraction(dragFraction)
                        isDragging = false
                        onScrubbingChanged(false)
                    },
                    onDragCancel = {
                        isDragging = false
                        onScrubbingChanged(false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(touchHeight)) {
            val cy = size.height / 2f
            val h = trackHeight.toPx()
            val radius = CornerRadius(h / 2f, h / 2f)
            val top = cy - h / 2f

            // Track
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, top),
                size = Size(size.width, h),
                cornerRadius = radius
            )

            // Buffered
            val bufW = (size.width * bufferedFraction.coerceIn(0f, 1f))
            if (bufW > 0f) {
                drawRoundRect(
                    color = bufferedColor,
                    topLeft = Offset(0f, top),
                    size = Size(bufW, h),
                    cornerRadius = radius
                )
            }

            // Played
            val activeW = size.width * displayFraction
            if (activeW > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, top),
                    size = Size(activeW, h),
                    cornerRadius = radius
                )
            }

            // Thumb
            val thumbRadius = if (isDragging) 7.dp.toPx() else 5.dp.toPx()
            drawCircle(
                color = activeColor,
                radius = thumbRadius,
                center = Offset(activeW.coerceIn(thumbRadius, size.width - thumbRadius), cy)
            )
        }
    }
}
