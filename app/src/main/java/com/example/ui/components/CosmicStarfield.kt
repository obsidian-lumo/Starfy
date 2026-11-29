package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Immutable
private data class CosmicStarSpec(
    val xFraction: Float,
    val yFraction: Float,
    val sizeDp: Float,
    val baseAlpha: Float,
    val isFourPointSparkle: Boolean,
    val usePrimaryTint: Boolean
)

/**
 * Single-pass GPU DisplayList cosmic backdrop (zero infinite tickers, zero offscreen alpha layers).
 * Draws nebula radial glow, constellation lines, distant stars, and 4-point sparkles in one
 * cached pass inside `drawWithCache` so scrolling and swiping stay locked at 120fps.
 */
@Composable
fun CosmicStarfieldBackground(
    enabled: Boolean,
    isDark: Boolean,
    amoledMode: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    val primaryColor = MaterialTheme.colorScheme.primary
    val allStars = remember {
        val rng = Random(4217L)
        List(44) { index ->
            val isSparkle = index % 5 == 0
            CosmicStarSpec(
                xFraction = rng.nextFloat(),
                yFraction = rng.nextFloat(),
                sizeDp = when {
                    isSparkle -> 3.8f + rng.nextFloat() * 3.0f
                    index % 3 == 0 -> 1.7f + rng.nextFloat() * 1.1f
                    else -> 1.0f + rng.nextFloat() * 0.9f
                },
                baseAlpha = if (isSparkle) 0.64f + rng.nextFloat() * 0.30f else 0.24f + rng.nextFloat() * 0.40f,
                isFourPointSparkle = isSparkle,
                usePrimaryTint = index % 3 == 0
            )
        }
    }

    val constellationPairs = remember {
        listOf(
            0 to 5,
            5 to 10,
            10 to 15,
            20 to 25,
            25 to 30
        )
    }

    val pureStarWhite = if (isDark) Color(0xFFF0F6FF) else primaryColor.copy(alpha = 0.78f)
    val secondaryNebula = if (isDark) Color(0xFF6366F1) else primaryColor
    val lightScale = if (isDark) 1f else 0.60f

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val topCenter = Offset(w * 0.82f, h * 0.14f)
                val topRadius = (w * 0.74f).coerceAtLeast(1f)
                val bottomCenter = Offset(w * 0.18f, h * 0.78f)
                val bottomRadius = (w * 0.68f).coerceAtLeast(1f)

                val topNebulaAlpha = if (isDark) 0.16f else 0.10f
                val bottomNebulaAlpha = if (isDark) 0.12f else 0.06f

                val topBrush = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = topNebulaAlpha), Color.Transparent),
                    center = topCenter,
                    radius = topRadius
                )
                val bottomBrush = Brush.radialGradient(
                    colors = listOf(secondaryNebula.copy(alpha = bottomNebulaAlpha), Color.Transparent),
                    center = bottomCenter,
                    radius = bottomRadius
                )

                val lineColor = primaryColor.copy(alpha = if (isDark) 0.09f else 0.07f)
                val lineStrokePx = 0.8.dp.toPx()
                val resolvedLines = constellationPairs.mapNotNull { (aIdx, bIdx) ->
                    if (aIdx < allStars.size && bIdx < allStars.size) {
                        val a = allStars[aIdx]
                        val b = allStars[bIdx]
                        Offset(a.xFraction * w, a.yFraction * h) to Offset(b.xFraction * w, b.yFraction * h)
                    } else null
                }

                val staticDraws = ArrayList<Triple<Offset, Float, Color>>(allStars.size)
                val sparkleDraws = ArrayList<Triple<Path, Pair<Offset, Float>, Color>>(10)

                for (star in allStars) {
                    val center = Offset(star.xFraction * w, star.yFraction * h)
                    val radius = star.sizeDp.dp.toPx()
                    val baseColor = if (star.usePrimaryTint) primaryColor else pureStarWhite
                    if (star.isFourPointSparkle) {
                        val color = baseColor.copy(alpha = (star.baseAlpha * 0.88f * lightScale).coerceIn(0.10f, 0.92f))
                        val path = Path().apply {
                            populateFourPointStar(
                                center = center,
                                outerRadius = radius,
                                innerRadius = radius * 0.24f
                            )
                        }
                        sparkleDraws.add(Triple(path, center to radius, color))
                    } else {
                        val color = baseColor.copy(alpha = (star.baseAlpha * 0.82f * lightScale).coerceIn(0.05f, 0.85f))
                        staticDraws.add(Triple(center, radius, color))
                    }
                }

                onDrawBehind {
                    if (w <= 0f || h <= 0f) return@onDrawBehind

                    if (!amoledMode) {
                        drawCircle(
                            brush = topBrush,
                            radius = topRadius,
                            center = topCenter
                        )
                        drawCircle(
                            brush = bottomBrush,
                            radius = bottomRadius,
                            center = bottomCenter
                        )
                    }

                    for (i in resolvedLines.indices) {
                        val (start, end) = resolvedLines[i]
                        drawLine(
                            color = lineColor,
                            start = start,
                            end = end,
                            strokeWidth = lineStrokePx
                        )
                    }

                    for (i in staticDraws.indices) {
                        val (center, r, color) = staticDraws[i]
                        if (r > 2.2f) {
                            drawCircle(
                                color = color.copy(alpha = color.alpha * 0.22f),
                                radius = r * 2.0f,
                                center = center
                            )
                        }
                        drawCircle(
                            color = color,
                            radius = r,
                            center = center
                        )
                    }

                    for (i in sparkleDraws.indices) {
                        val (path, geom, color) = sparkleDraws[i]
                        drawCircle(
                            color = color.copy(alpha = color.alpha * 0.20f),
                            radius = geom.second * 1.65f,
                            center = geom.first
                        )
                        drawPath(path = path, color = color)
                    }
                }
            }
    )
}

/**
 * Branded Starfy emblem badge using zero-allocation drawWithCache and lightweight Box.
 */
@Composable
fun StarfyLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = tint.copy(alpha = 0.16f)
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
    ) {
        Spacer(
            modifier = Modifier
                .size(size * 0.64f)
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height
                    val mainPath = Path().apply {
                        populateFourPointStar(
                            center = Offset(w * 0.44f, h * 0.54f),
                            outerRadius = w * 0.42f,
                            innerRadius = w * 0.11f
                        )
                    }
                    val companionPath = Path().apply {
                        populateFourPointStar(
                            center = Offset(w * 0.80f, h * 0.22f),
                            outerRadius = w * 0.18f,
                            innerRadius = w * 0.05f
                        )
                    }
                    val companionColor = tint.copy(alpha = 0.9f)
                    val dotColor = tint.copy(alpha = 0.75f)
                    val dotRadius = w * 0.055f
                    val dotCenter = Offset(w * 0.80f, h * 0.78f)

                    onDrawBehind {
                        drawPath(path = mainPath, color = tint)
                        drawPath(path = companionPath, color = companionColor)
                        drawCircle(color = dotColor, radius = dotRadius, center = dotCenter)
                    }
                }
        )
    }
}

/**
 * Celestial orbital rings and glowing 4-point stars surrounding the main connection core.
 * Spins smoothly only when connected/connecting AND the Home page is currently visible.
 */
@Composable
fun OrbitalStarRingCanvas(
    color: Color,
    isActive: Boolean,
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    val rotationAngle: () -> Float = if (animate && isActive) {
        val infiniteTransition = rememberInfiniteTransition(label = "orbit_spin")
        val anim = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbit_angle"
        )
        val provider = { anim.value }
        provider
    } else {
        { 18f }
    }

    val activeIntensityState = animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "orbit_intensity"
    )

    Spacer(
        modifier = modifier.drawWithCache {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerOrbitRadius = size.minDimension * 0.46f
            val innerOrbitRadius = size.minDimension * 0.38f
            val outerStroke = Stroke(
                width = 1.1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 14f), 0f)
            )
            val innerStroke = Stroke(width = 1.dp.toPx())

            val primaryStarR = 6.5.dp.toPx()
            val secondaryStarR = 4.8.dp.toPx()
            val primaryStarPath = Path().apply {
                populateFourPointStar(Offset.Zero, primaryStarR, primaryStarR * 0.25f)
            }
            val secondaryStarPath = Path().apply {
                populateFourPointStar(Offset.Zero, secondaryStarR, secondaryStarR * 0.25f)
            }
            val starAnglesRad = floatArrayOf(
                0f,
                120f * (PI.toFloat() / 180f),
                240f * (PI.toFloat() / 180f)
            )
            val precomputedOffsets = Array(starAnglesRad.size) { idx ->
                val rad = starAnglesRad[idx]
                val orbitR = if (idx == 0) outerOrbitRadius else innerOrbitRadius
                Offset(center.x + cos(rad) * orbitR, center.y + sin(rad) * orbitR)
            }

            onDrawBehind {
                val activeT = activeIntensityState.value
                val rotationDeg = rotationAngle()
                val outerRingColor = color.copy(alpha = 0.18f + 0.18f * activeT)
                val innerRingColor = color.copy(alpha = 0.12f + 0.14f * activeT)
                val glowColor = color.copy(alpha = 0.16f + 0.18f * activeT)
                val coreStarColor = if (activeT > 0.5f) Color.White else color.copy(alpha = 0.85f)

                drawCircle(
                    color = outerRingColor,
                    radius = outerOrbitRadius,
                    center = center,
                    style = outerStroke
                )
                drawCircle(
                    color = innerRingColor,
                    radius = innerOrbitRadius,
                    center = center,
                    style = innerStroke
                )
                rotate(degrees = rotationDeg, pivot = center) {
                    for (idx in precomputedOffsets.indices) {
                        val starCenter = precomputedOffsets[idx]
                        val starR = if (idx == 0) primaryStarR else secondaryStarR
                        val path = if (idx == 0) primaryStarPath else secondaryStarPath

                        drawCircle(
                            color = glowColor,
                            radius = starR * 1.75f,
                            center = starCenter
                        )
                        translate(left = starCenter.x, top = starCenter.y) {
                            drawPath(path = path, color = coreStarColor)
                        }
                    }
                }
            }
        }
    )
}

private fun Path.populateFourPointStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float
) {
    reset()
    val cx = center.x
    val cy = center.y
    val diag = innerRadius * 0.7071f

    moveTo(cx, cy - outerRadius)
    lineTo(cx + diag, cy - diag)
    lineTo(cx + outerRadius, cy)
    lineTo(cx + diag, cy + diag)
    lineTo(cx, cy + outerRadius)
    lineTo(cx - diag, cy + diag)
    lineTo(cx - outerRadius, cy)
    lineTo(cx - diag, cy - diag)
    close()
}

fun DrawScope.drawFourPointStar(
    path: Path,
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color
) {
    path.populateFourPointStar(center, outerRadius, innerRadius)
    drawPath(path = path, color = color)
}
