package com.appletv.clone.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appletv.clone.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TAU = (2 * PI).toFloat()

// Colours clockwise from 3 o'clock; first and last match so there is no seam
private val ringColors = listOf(
    Color(0xFF9361E6), Color(0xFF6CB2F2), Color(0xFFC4ADA9),
    Color(0xFFCC6B98), Color(0xFF9361E6),
)

/** radius (dp), dot size (dp), dot count, angle offset (in dot steps) */
private data class HaloRing(val radius: Float, val dot: Float, val count: Int, val shift: Float)

private val haloRings = listOf(
    HaloRing(66f, 2.6f, 26, 0f),
    HaloRing(75f, 3.4f, 28, 0.5f),
    HaloRing(84f, 4.1f, 26, 0.25f),
    HaloRing(95f, 5.9f, 22, 0.6f),
)

@Composable
fun SignInLoading(visible: Boolean, message: String = "Signing in…") {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(520, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(560, easing = FastOutSlowInEasing)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF1C1C1E))
                .statusBarsPadding(),
        ) {
            DotHalo(Modifier.align(Alignment.Center).size(220.dp))

            val textAlpha by rememberInfiniteTransition(label = "text").animateFloat(
                0.45f, 0.78f,
                infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "alpha",
            )
            Text(
                message,
                color = Color.White.copy(alpha = textAlpha),
                fontSize = 17.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 110.dp),
            )
        }
    }
}

@Composable
fun DotHalo(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "halo")
    val phase by transition.animateFloat(
        0f, TAU, infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "wave",
    )
    val turn by transition.animateFloat(
        0f, TAU, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "turn",
    )
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sweep = Brush.sweepGradient(ringColors, center)

            haloRings.forEachIndexed { r, ring ->
                val direction = if (r % 2 == 0) 1f else -1f
                repeat(ring.count) { i ->
                    val angle = (i + ring.shift) / ring.count * TAU + turn * direction
                    // A wave travels around the halo, outer rings lagging slightly
                    val wave = sin(angle * 2 - phase - r * 0.6f)
                    val distance = (ring.radius + wave * 2.5f).dp.toPx() * (0.7f + 0.3f * intro.value)
                    drawCircle(
                        brush = sweep,
                        radius = (ring.dot * (1f + 0.28f * wave)).dp.toPx() * intro.value,
                        center = center + Offset(cos(angle), sin(angle)) * distance,
                        alpha = 0.85f + 0.15f * wave,
                    )
                }
            }
        }

        // Gently breathing centre Apple logo
        val logoScale = intro.value * (1f + 0.04f * sin(phase))
        Image(
            painter = painterResource(id = R.drawable.apple_logo),
            contentDescription = "Apple",
            colorFilter = ColorFilter.tint(Color(0xFF6FB4FF)),
            modifier = Modifier
                .size(64.dp)
                .graphicsLayer {
                    scaleX = logoScale
                    scaleY = logoScale
                },
        )
    }
}
