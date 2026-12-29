package com.appletv.clone.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appletv.clone.R

private val Soft = Color.White.copy(alpha = 0.78f)
private val Body = TextStyle(color = Soft, fontSize = 15.sp, lineHeight = 20.sp)

data class MediaMeta(
    val year: String,
    val duration: String,
    val score: String? = null,          // "77%"
    val rating: String? = null,         // "M18", "PG-13"
    val quality: String? = null,        // "4K", "HD"
    val dolbyVision: Boolean = false,
    val dolbyAtmos: Boolean = false,
    val access: List<String> = emptyList(), // CC, SDH, AD
)

@Composable
fun ExpandableDescription(text: String, modifier: Modifier = Modifier) {
    var expanded by remember(text) { mutableStateOf(false) }
    val measurer = rememberTextMeasurer()

    BoxWithConstraints(modifier.fillMaxWidth().animateContentSize(appleSpring())) {
        val layout = measurer.measure(text, Body, constraints = constraints.copy(minWidth = 0))

        if (expanded || layout.lineCount <= 2) {
            Column {
                Text(text, style = Body)
                if (expanded && layout.lineCount > 2) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "LESS",
                        style = Body.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(0.85f)),
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable { expanded = false }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        } else {
            val split = layout.getLineEnd(0)
            Column {
                Text(text.substring(0, split).trimEnd(), style = Body, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Second line cuts mid-word and fades out before the pill
                    Text(
                        text.substring(split),
                        style = Body,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.weight(1f).fadeEnd(),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "MORE",
                        style = Body.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(0.92f)),
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable { expanded = true }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

private fun Modifier.fadeEnd() = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Black, Color.Transparent),
                startX = size.width - 36.dp.toPx(),
                endX = size.width,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** Outlined by default (M18, CC); filled for 4K and HD. */
@Composable
private fun Badge(label: String, filled: Boolean = false) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .height(15.dp)
            .defaultMinSize(minWidth = 22.dp)
            .then(
                if (filled) Modifier.background(Soft, shape)
                else Modifier.border(1.1.dp, Soft, shape)
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (filled) Color(0xFF1F1F1F) else Soft,
            fontSize = 9.5.sp,
            lineHeight = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun BrandMark(asset: Painter?, fallback: String, height: Dp) {
    if (asset != null) {
        Image(
            asset,
            contentDescription = fallback,
            modifier = Modifier.height(height),
            colorFilter = ColorFilter.tint(Soft),
        )
    } else {
        Text(fallback, color = Soft, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetaRow(
    meta: MediaMeta,
    dolbyVisionLogo: Painter? = painterResource(R.drawable.ic_dolby_vision),
    dolbyAtmosLogo: Painter? = painterResource(R.drawable.ic_dolby_atmos),
    scoreIcon: Painter? = null,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val item = Modifier.align(Alignment.CenterVertically)

        val metaText = if (meta.duration.isNotBlank()) "${meta.year} · ${meta.duration}" else meta.year
        Text(metaText, style = Body.copy(fontSize = 13.sp), modifier = item)
        meta.score?.let {
            Row(item, verticalAlignment = Alignment.CenterVertically) {
                if (scoreIcon != null) {
                    Image(scoreIcon, "Score", Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(it, style = Body.copy(fontSize = 13.sp))
                } else {
                    Text("★ $it", style = Body.copy(fontSize = 13.sp))
                }
            }
        }
        meta.rating?.let { Box(item) { Badge(it) } }
        meta.quality?.let { Box(item) { Badge(it, filled = true) } }
        if (meta.dolbyVision) Box(item) { BrandMark(dolbyVisionLogo, "Dolby Vision", 20.dp) }
        if (meta.dolbyAtmos) Box(item) { BrandMark(dolbyAtmosLogo, "Dolby Atmos", 15.dp) }
        meta.access.forEach { Box(item) { Badge(it) } }
    }
}
