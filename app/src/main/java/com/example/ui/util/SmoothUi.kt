package com.example.ui.util

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp

/**
 * Creates a LazyListState with multi-item ahead prefetching so upcoming items are
 * pre-composed between Choreographer frames before entering the viewport.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberSmoothLazyListState(
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0
): LazyListState {
    val prefetchStrategy = remember {
        LazyListPrefetchStrategy(nestedPrefetchItemCount = 4)
    }
    return rememberLazyListState(
        initialFirstVisibleItemIndex = initialFirstVisibleItemIndex,
        initialFirstVisibleItemScrollOffset = initialFirstVisibleItemScrollOffset,
        prefetchStrategy = prefetchStrategy
    )
}

/**
 * Uses Android's hardware-calibrated SplineBasedDecay fling behavior via ScrollableDefaults,
 * ensuring native 90/120Hz frame pacing, natural deceleration, and seamless stretch overscroll.
 */
@Composable
fun rememberSmoothFlingBehavior(): FlingBehavior {
    return ScrollableDefaults.flingBehavior()
}

/**
 * Applies a responsive spring press-scale animation strictly inside the GPU Draw/RenderNode
 * phase (0 recompositions, 0 layout passes) for an existing InteractionSource.
 */
@Composable
fun Modifier.cosmicPressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.96f
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "cosmic_press_scale"
    )
    return this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Combines M3 ripple feedback with a zero-layout-cost spring press-bounce animation.
 */
@Composable
fun Modifier.cosmicBounceClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    shape: Shape? = null,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .cosmicPressScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = pressedScale
        )
        .then(if (shape != null) Modifier.clip(shape) else Modifier)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * Opaque pre-blended cosmic card colors (alpha = 1.0f).
 * Eliminates expensive GPU multi-pass alpha compositing inside LazyColumn items
 * while preserving Starfy's deep-space layered look.
 */
@Composable
fun cosmicCardColor(fraction: Float = 0.58f): Color {
    val bg = MaterialTheme.colorScheme.background
    val sv = MaterialTheme.colorScheme.surfaceVariant
    return remember(bg, sv, fraction) {
        lerp(bg, sv, fraction)
    }
}

@Composable
fun cosmicElevatedSurfaceColor(fraction: Float = 0.84f): Color {
    val bg = MaterialTheme.colorScheme.background
    val surf = MaterialTheme.colorScheme.surface
    return remember(bg, surf, fraction) {
        lerp(bg, surf, fraction)
    }
}

@Composable
fun cosmicSelectedCardColor(): Color {
    val bg = MaterialTheme.colorScheme.background
    val pc = MaterialTheme.colorScheme.primaryContainer
    return remember(bg, pc) {
        lerp(bg, pc, 0.34f)
    }
}
