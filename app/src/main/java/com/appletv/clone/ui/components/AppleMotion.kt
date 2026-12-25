package com.appletv.clone.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback

/** Critically damped default UI spring (no overshoot, graceful settle — Apple WWDC standard). */
fun <T> appleDefaultSpring() = spring<T>(
    dampingRatio = 1.0f,
    stiffness = 380f,
)

/** Under-damped momentum spring for flick/sheet/carousel releases (subtle bounce). */
fun <T> appleMomentumSpring() = spring<T>(
    dampingRatio = 0.8f,
    stiffness = 340f,
)

/** Shared Apple TV fluid spring curve. */
fun <T> appleSpring() = appleMomentumSpring<T>()

/** Subtle Apple-style tactile press scale (0.955f) with spring release & light haptic tick. */
fun Modifier.applePressScale(enabled: Boolean = true): Modifier = composed {
    if (!enabled) return@composed this
    var pressed by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "apple_press_scale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
}
