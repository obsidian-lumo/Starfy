package com.example.ui.util

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalUiStyle
import com.example.ui.theme.UiStyle

/**
 * Creates a LazyListState with lookahead prefetching so upcoming items are
 * pre-composed between Choreographer frames before entering the viewport.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberSmoothLazyListState(
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0
): LazyListState {
    val prefetchStrategy = remember {
        LazyListPrefetchStrategy(nestedPrefetchItemCount = 3)
    }
    return rememberLazyListState(
        initialFirstVisibleItemIndex = initialFirstVisibleItemIndex,
        initialFirstVisibleItemScrollOffset = initialFirstVisibleItemScrollOffset,
        prefetchStrategy = prefetchStrategy
    )
}

/**
 * Uses Android's hardware-calibrated SplineBasedDecay fling behavior via ScrollableDefaults,
 * ensuring native 90/120Hz frame pacing and natural deceleration.
 */
@Composable
fun rememberSmoothFlingBehavior(): FlingBehavior {
    return ScrollableDefaults.flingBehavior()
}

/**
 * Smooth press-scale animation strictly inside the GPU RenderNode phase.
 * Reserve for hero action controls (not scrollable list items).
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
            stiffness = Spring.StiffnessLow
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
 * Combines M3 ripple feedback with a gentle spring press-bounce animation for compact standalone chips/buttons.
 */
@Composable
fun Modifier.cosmicBounceClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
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
 * Grouped card corner shapes for M3 Expressive segmented lists.
 */
enum class GroupedItemPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM
}

@Composable
fun rememberGroupedItemShape(position: GroupedItemPosition): Shape {
    val large = MaterialTheme.shapes.large
    return remember(position, large) {
        when (position) {
            GroupedItemPosition.SINGLE -> large
            GroupedItemPosition.TOP -> RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 6.dp,
                bottomEnd = 6.dp
            )
            GroupedItemPosition.MIDDLE -> RoundedCornerShape(6.dp)
            GroupedItemPosition.BOTTOM -> RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 6.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp
            )
        }
    }
}

val SmoothEaseOut = FastOutSlowInEasing

@Composable
fun starfyIsGlassStyle(): Boolean {
    return LocalUiStyle.current == UiStyle.LIQUID_GLASS
}

/**
 * Card fill color adapting automatically to UiStyle:
 * - LIQUID_GLASS: translucent refractive crystal base so stars & glow shine cleanly through
 * - STANDARD: clean solid Material 3 card (pure white in Light mode, cosmic dark in Dark mode)
 */
@Composable
fun cosmicCardColor(fraction: Float = 0.58f): Color {
    val isGlass = starfyIsGlassStyle()
    val bg = MaterialTheme.colorScheme.background
    val sv = MaterialTheme.colorScheme.surfaceVariant
    val surf = MaterialTheme.colorScheme.surface
    return remember(isGlass, bg, sv, surf, fraction) {
        val isLight = bg.luminance() > 0.5f
        if (isGlass) {
            if (isLight) {
                Color.White.copy(alpha = (0.48f + fraction * 0.14f).coerceIn(0.46f, 0.64f))
            } else {
                lerp(surf, sv, 0.45f).copy(alpha = (0.26f + fraction * 0.16f).coerceIn(0.24f, 0.44f))
            }
        } else {
            if (isLight) {
                lerp(surf, sv, (fraction * 0.25f).coerceIn(0.05f, 0.22f))
            } else {
                lerp(bg, sv, fraction)
            }
        }
    }
}

@Composable
fun cosmicElevatedSurfaceColor(fraction: Float = 0.84f): Color {
    val isGlass = starfyIsGlassStyle()
    val bg = MaterialTheme.colorScheme.background
    val surf = MaterialTheme.colorScheme.surface
    val sv = MaterialTheme.colorScheme.surfaceVariant
    return remember(isGlass, bg, surf, sv, fraction) {
        val isLight = bg.luminance() > 0.5f
        if (isGlass) {
            if (isLight) {
                Color.White.copy(alpha = 0.62f)
            } else {
                lerp(surf, sv, 0.35f).copy(alpha = 0.42f)
            }
        } else {
            if (isLight) surf else lerp(bg, surf, fraction)
        }
    }
}

@Composable
fun cosmicSelectedCardColor(): Color {
    val isGlass = starfyIsGlassStyle()
    val bg = MaterialTheme.colorScheme.background
    val pc = MaterialTheme.colorScheme.primaryContainer
    return remember(isGlass, bg, pc) {
        val isLight = bg.luminance() > 0.5f
        if (isGlass) {
            pc.copy(alpha = if (isLight) 0.54f else 0.36f)
        } else {
            lerp(bg, pc, 0.34f)
        }
    }
}

/**
 * Diagonal Fresnel specular rim for iOS 26 Liquid Glass cards, or crisp hairline in light Standard mode.
 */
@Composable
fun starfyGlassBorderStroke(isSelected: Boolean = false): BorderStroke? {
    val isGlass = starfyIsGlassStyle()
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val outline = MaterialTheme.colorScheme.outlineVariant
    return remember(isGlass, isSelected, primary, bg, outline) {
        val isLight = bg.luminance() > 0.5f
        when {
            isSelected -> BorderStroke(1.5.dp, primary)
            isGlass -> {
                val brush = if (isLight) {
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.98f),
                            Color.White.copy(alpha = 0.40f),
                            primary.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.85f)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.46f),
                            Color.White.copy(alpha = 0.10f),
                            primary.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.24f)
                        )
                    )
                }
                BorderStroke(1.15.dp, brush)
            }
            isLight -> BorderStroke(0.8.dp, outline.copy(alpha = 0.72f))
            else -> null
        }
    }
}

@Composable
fun starfyGlassSheenBrush(): Brush? {
    val isGlass = starfyIsGlassStyle()
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    return remember(isGlass, bg, primary) {
        if (!isGlass) return@remember null
        val isLight = bg.luminance() > 0.5f
        if (isLight) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.50f),
                    Color.White.copy(alpha = 0.10f),
                    primary.copy(alpha = 0.05f),
                    Color.White.copy(alpha = 0.24f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.03f),
                    primary.copy(alpha = 0.06f),
                    Color.White.copy(alpha = 0.08f)
                )
            )
        }
    }
}

@Composable
fun Modifier.starfySurface(
    shape: Shape,
    backgroundColor: Color,
    isSelected: Boolean = false
): Modifier {
    val borderStroke = starfyGlassBorderStroke(isSelected = isSelected)
    val sheenBrush = starfyGlassSheenBrush()
    return this
        .background(backgroundColor, shape)
        .then(if (sheenBrush != null) Modifier.background(sheenBrush, shape) else Modifier)
        .then(if (borderStroke != null) Modifier.border(borderStroke, shape) else Modifier)
}
