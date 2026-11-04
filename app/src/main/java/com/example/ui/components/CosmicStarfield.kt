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
    val twinkleOffset: Float,
    val twinkleSpeed: Float,
    val isFourPointSparkle: Boolean,
    val usePrimaryTint: Boolean
)

@Immutable
private data class ResolvedSparkle(
    val center: Offset,
    val baseRadiusPx: Float,
    val baseAlpha: Float,
    val twinkleOffset: Float,
    val twinkleSpeed: Float,
    val color: Color
)

/**
 * High-performance outer-space starfield split into two zero-recomposition layers:
 * 1. Static cached backdrop (nebula gradients, constellation lines, distant stars) with zero
 *    offscreen FBO overhead.
 * 2. Twinkling 4-point sparkle layer that reads animation State strictly inside `onDrawBehind`
 *    (0 recompositions/sec, 0 layout passes/sec, 0 allocations/sec), keeping scrolling 100% smooth.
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
        List(50) { index ->
            val isSparkle = index % 5 == 0
            CosmicStarSpec(
                xFraction = rng.nextFloat(),
                yFraction = rng.nextFloat(),
                sizeDp = when {
                    isSparkle -> 3.6f + rng.nextFloat() * 3.2f
                    index % 3 == 0 -> 1.7f + rng.nextFloat() * 1.3f
                    else -> 1.0f + rng.nextFloat() * 1.0f
                },
                baseAlpha = if (isSparkle) 0.56f + rng.nextFloat() * 0.36f else 0.24f + rng.nextFloat() * 0.42f,
                twinkleOffset = rng.nextFloat() * 2f * PI.toFloat(),
                twinkleSpeed = if (index % 2 == 0) 1f else 2f,
                isFourPointSparkle = isSparkle,
                usePrimaryTint = index % 3 == 0
            )
        }
    }

    val staticStars = remember(allStars) { allStars.filter { !it.isFourPointSparkle } }
    val sparkleStars = remember(allStars) { allStars.filter { it.isFourPointSparkle } }

    val constellationPairs = remember {
        listOf(
            0 to 5,
            5 to 10,
            10 to 15,
            20 to 25,
            25 to 30
        )
    }

    val pureStarWhite = if (isDark) Color(0xFFF0F6FF) else primaryColor.copy(alpha = 0.75f)
    val secondaryNebula = if (isDark) Color(0xFF6366F1) else primaryColor
    val lightScale = if (isDark) 1f else 0.55f

    val infiniteTransition = rememberInfiniteTransition(label = "cosmic_twinkle")
    // State<Float> is intentionally NOT dereferenced in Composition so CosmicStarfieldBackground
    // never recomposes and drawWithCache never rebuilds on animation ticks.
    val phaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "twinkle_phase"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 1: Static cached backdrop (nebula + constellations + distant stars)
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val topCenter = Offset(w * 0.82f, h * 0.14f)
                    val topRadius = (w * 0.72f).coerceAtLeast(1f)
                    val bottomCenter = Offset(w * 0.18f, h * 0.78f)
                    val bottomRadius = (w * 0.68f).coerceAtLeast(1f)

                    val topNebulaAlpha = if (isDark) 0.14f else 0.08f
                    val bottomNebulaAlpha = if (isDark) 0.10f else 0.05f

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

                    val resolvedStatic = staticStars.map { star ->
                        val alpha = (star.baseAlpha * 0.82f * lightScale).coerceIn(0.05f, 0.90f)
                        val baseColor = if (star.usePrimaryTint) primaryColor else pureStarWhite
                        Triple(
                            Offset(star.xFraction * w, star.yFraction * h),
                            star.sizeDp.dp.toPx(),
                            baseColor.copy(alpha = alpha)
                        )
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

                        for (i in resolvedStatic.indices) {
                            val (center, r, color) = resolvedStatic[i]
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
                    }
                }
        )

        // Layer 2: Draw-phase-only twinkling 4-point sparkles (0 recompositions, 0 allocations)
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val reusablePath = Path()
                    val resolvedSparkles = sparkleStars.map { star ->
                        ResolvedSparkle(
                            center = Offset(star.xFraction * w, star.yFraction * h),
                            baseRadiusPx = star.sizeDp.dp.toPx(),
                            baseAlpha = star.baseAlpha * lightScale,
                            twinkleOffset = star.twinkleOffset,
                            twinkleSpeed = star.twinkleSpeed,
                            color = if (star.usePrimaryTint) primaryColor else pureStarWhite
                        )
                    }

                    onDrawBehind {
                        if (w <= 0f || h <= 0f) return@onDrawBehind
                        val phase = phaseState.value
                        for (i in resolvedSparkles.indices) {
                            val sp = resolvedSparkles[i]
                            val wave = 0.64f + 0.36f * sin(phase * sp.twinkleSpeed + sp.twinkleOffset)
                            val alpha = (sp.baseAlpha * wave).coerceIn(0.06f, 0.95f)
                            val outerRadius = sp.baseRadiusPx * (0.86f + 0.18f * wave)

                            drawCircle(
                                color = sp.color.copy(alpha = alpha * 0.20f),
                                radius = outerRadius * 1.65f,
                                center = sp.center
                            )
                            drawFourPointStar(
                                path = reusablePath,
                                center = sp.center,
                                outerRadius = outerRadius,
                                innerRadius = outerRadius * 0.24f,
                                color = sp.color.copy(alpha = alpha)
                            )
                        }
                    }
                }
        )
    }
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
 * Reads rotation and active intensity strictly inside `onDrawBehind` for zero-recomposition motion.
 */
@Composable
fun OrbitalStarRingCanvas(
    color: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbit_spin")
    val rotationState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActive) 13000 else 38000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )
    val activeIntensityState = animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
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

            val starPath = Path()
            val starAnglesRad = floatArrayOf(
                0f,
                120f * (PI.toFloat() / 180f),
                240f * (PI.toFloat() / 180f)
            )
            val primaryStarR = 6.5.dp.toPx()
            val secondaryStarR = 4.8.dp.toPx()

            onDrawBehind {
                val activeT = activeIntensityState.value
                val rotationDeg = rotationState.value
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
                    for (idx in starAnglesRad.indices) {
                        val rad = starAnglesRad[idx]
                        val orbitR = if (idx == 0) outerOrbitRadius else innerOrbitRadius
                        val sx = center.x + cos(rad) * orbitR
                        val sy = center.y + sin(rad) * orbitR
                        val starR = (if (idx == 0) primaryStarR else secondaryStarR) * (0.94f + 0.12f * activeT)
                        val starCenter = Offset(sx, sy)

                        drawCircle(
                            color = glowColor,
                            radius = starR * 1.75f,
                            center = starCenter
                        )
                        drawFourPointStar(
                            path = starPath,
                            center = starCenter,
                            outerRadius = starR,
                            innerRadius = starR * 0.25f,
                            color = coreStarColor
                        )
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
