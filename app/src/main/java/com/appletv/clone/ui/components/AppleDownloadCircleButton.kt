package com.appletv.clone.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.appletv.clone.data.DownloadStatus
import com.appletv.clone.data.ParallelDownloader

/**
 * Reusable Apple TV-style circular download button with animated progress ring.
 * Supports per-movie (`item.id`) and per-episode (`"${item.id}_s${season}_e${number}"`) keys.
 */
@Composable
fun AppleDownloadCircleButton(
    downloadKey: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    containerColor: Color = Color.White.copy(alpha = 0.14f),
) {
    val dlMap by ParallelDownloader.downloads.collectAsState()
    val dlState = dlMap[downloadKey]
    val haptic = LocalHapticFeedback.current
    val animatedProgress by animateFloatAsState(
        targetValue = dlState?.progress ?: 0f,
        animationSpec = tween(durationMillis = 260),
        label = "dl_ring_$downloadKey",
    )

    Box(
        modifier = modifier
            .size(size)
            .applePressScale()
            .clip(CircleShape)
            .background(containerColor)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        when (dlState?.status) {
            DownloadStatus.IDLE,
            DownloadStatus.DOWNLOADING -> {
                CircularProgressIndicator(
                    progress = { animatedProgress.coerceAtLeast(0.04f) },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    strokeWidth = 2.4.dp,
                    modifier = Modifier.size(size - 4.dp),
                )
                Icon(
                    imageVector = Icons.Filled.Pause,
                    contentDescription = "Pause download",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.45f),
                )
            }
            DownloadStatus.PAUSED,
            DownloadStatus.FAILED -> {
                CircularProgressIndicator(
                    progress = { animatedProgress.coerceAtLeast(0.04f) },
                    color = Color.White.copy(alpha = 0.55f),
                    trackColor = Color.White.copy(alpha = 0.16f),
                    strokeWidth = 2.4.dp,
                    modifier = Modifier.size(size - 4.dp),
                )
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Resume download",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.48f),
                )
            }
            DownloadStatus.COMPLETED -> {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Downloaded",
                    tint = Color(0xFF30D158),
                    modifier = Modifier.size(size * 0.55f),
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Filled.ArrowDownward,
                    contentDescription = "Download",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f),
                )
            }
        }
    }
}
