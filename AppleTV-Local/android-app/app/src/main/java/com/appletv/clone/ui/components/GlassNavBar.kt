package com.appletv.clone.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appletv.clone.R
import com.appletv.clone.data.TvTab
import dev.chrisbanes.haze.HazeState

private val Accent = Color(0xFF3EA6FF)

private val PrimaryTabs = listOf(
    TvTab.HOME to "Home",
    TvTab.ORIGINALS to "Apple TV",
    TvTab.STORE to "New",
    TvTab.LIBRARY to "Library",
)

private val GlassBorderBrush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.42f),
    0.45f to Color.White.copy(alpha = 0.08f),
    1f to Color.White.copy(alpha = 0.24f),
)

private val GlassSurfaceBrush = Brush.verticalGradient(
    0f to Color(0xFF2C2C2E).copy(alpha = 0.78f),
    1f to Color(0xFF1C1C1E).copy(alpha = 0.86f),
)

/** High-performance Liquid Glass pill surface (GPU-only, zero blur readback stall). */
private fun Modifier.fastLiquidGlass() = this
    .clip(CircleShape)
    .background(GlassSurfaceBrush)
    .border(width = 0.9.dp, brush = GlassBorderBrush, shape = CircleShape)

@Composable
fun GlassNavBar(
    @Suppress("UNUSED_PARAMETER") haze: HazeState,
    selectedTab: TvTab,
    onSelect: (TvTab) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = PrimaryTabs.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)
    val searchActive = selectedTab == TvTab.SEARCH
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(62.dp)
                .fastLiquidGlass()
                .padding(horizontal = 6.dp, vertical = 5.dp),
        ) {
            val itemWidthDp = maxWidth / PrimaryTabs.size
            val itemWidthPx = with(density) { itemWidthDp.toPx() }
            // GPU-only translationX animation — zero layout pass on every frame.
            val pillOffsetPx by animateFloatAsState(
                targetValue = itemWidthPx * selectedIndex,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "nav_pill_tx",
            )
            val pillAlpha by animateFloatAsState(
                targetValue = if (searchActive) 0f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "nav_pill_alpha",
            )

            Box(
                Modifier
                    .graphicsLayer {
                        translationX = pillOffsetPx
                        alpha = pillAlpha
                    }
                    .width(itemWidthDp)
                    .fillMaxHeight()
                    .padding(horizontal = 2.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(26.dp)),
            )

            Row(Modifier.fillMaxSize()) {
                PrimaryTabs.forEach { (tab, label) ->
                    val isSelected = tab == selectedTab
                    val color by animateColorAsState(
                        targetValue = if (isSelected) Accent else Color.White,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_tint",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (isSelected) 1.04f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        label = "nav_scale",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .selectable(
                                selected = isSelected,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(tab)
                                    }
                                },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        when (tab) {
                            TvTab.HOME -> Icon(
                                Icons.Rounded.Home,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(26.dp),
                            )
                            TvTab.ORIGINALS -> Box(
                                modifier = Modifier
                                    .size(width = 28.dp, height = 22.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(color),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.apple_tv_logo),
                                    contentDescription = null,
                                    tint = Color.Black.copy(alpha = 0.82f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            TvTab.STORE -> Icon(
                                imageVector = Icons.Rounded.DateRange,
                                contentDescription = "New",
                                tint = color,
                                modifier = Modifier.size(23.dp),
                            )
                            TvTab.LIBRARY -> Box(contentAlignment = Alignment.TopEnd) {
                                Column(
                                    modifier = Modifier.size(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(12.dp)
                                            .height(1.8.dp)
                                            .clip(CircleShape)
                                            .background(color),
                                    )
                                    Spacer(Modifier.height(1.8.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(17.dp)
                                            .height(1.8.dp)
                                            .clip(CircleShape)
                                            .background(color),
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(23.dp)
                                            .height(15.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(color),
                                    )
                                }
                                val dlMap by com.appletv.clone.data.ParallelDownloader.downloads.collectAsState()
                                val hasActiveDownloads = remember(dlMap) {
                                    dlMap.values.any { it.status == com.appletv.clone.data.DownloadStatus.DOWNLOADING }
                                }
                                if (hasActiveDownloads) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 5.dp, y = (-3).dp)
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF3B30)),
                                    )
                                }
                            }
                            TvTab.SEARCH -> Unit
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            color = color,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Detached round Liquid Glass search button
        Box(
            modifier = Modifier
                .size(62.dp)
                .fastLiquidGlass()
                .selectable(
                    selected = searchActive,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSearch()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = "Search",
                tint = if (searchActive) Accent else Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
