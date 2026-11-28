package com.Tumbuhbersama.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.TreeStage
import com.Tumbuhbersama.ui.theme.BlushLight
import com.Tumbuhbersama.ui.theme.BlushRose
import com.Tumbuhbersama.ui.theme.CreamElevated
import com.Tumbuhbersama.ui.theme.CreamPaper
import com.Tumbuhbersama.ui.theme.SageDeep
import com.Tumbuhbersama.ui.theme.SageLeaf
import com.Tumbuhbersama.ui.theme.SageMist
import com.Tumbuhbersama.ui.theme.TrunkBrown
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class DayPhase { DAWN, DAY, DUSK, NIGHT }

private fun phaseForTime(time: LocalTime): DayPhase = when (time.hour) {
    in 4..7 -> DayPhase.DAWN
    in 8..15 -> DayPhase.DAY
    in 16..18 -> DayPhase.DUSK
    else -> DayPhase.NIGHT
}

private data class FloatingLeafParticle(
    val xFraction: Float,
    val yOffset: Float,
    val speed: Float,
    val driftAmplitude: Float,
    val phase: Float,
    val sizeDp: Float,
    val isBlush: Boolean,
)

private data class CelebrationPetal(
    val xFraction: Float,
    val startY: Float,
    val fallSpeed: Float,
    val swayFreq: Float,
    val swayAmp: Float,
    val spinSpeed: Float,
    val sizeDp: Float,
    val color: Color,
)

private data class RaindropParticle(
    val xFraction: Float,
    val yOffset: Float,
    val speed: Float,
    val lengthDp: Float,
    val alpha: Float,
)

/**
 * Arched botanical capsule window displaying:
 * - Time-of-day or selected ambient weather sky gradient + celestial orb / rain clouds
 * - Floating pastel leaf/pollen particles, raindrops, or night fireflies
 * - Two-tone rolling sage hills
 * - Gently swaying Canvas tree for the current TreeStage
 */
@Composable
fun BotanicalTreeWindow(
    stage: TreeStage,
    currentTime: LocalTime,
    modifier: Modifier = Modifier,
    ambientWeather: AmbientWeather = AmbientWeather.AUTO,
    onTreeTap: (() -> Unit)? = null,
) {
    val isDark = isSystemInDarkTheme()
    val outlineColor = MaterialTheme.colorScheme.outline
    val phase = remember(currentTime.hour, ambientWeather) {
        if (ambientWeather == AmbientWeather.NIGHT) DayPhase.NIGHT else phaseForTime(currentTime)
    }
    val isRainy = ambientWeather == AmbientWeather.RAINY
    val isNightScene = phase == DayPhase.NIGHT || ambientWeather == AmbientWeather.NIGHT
    val scope = rememberCoroutineScope()
    val tapGust = remember { Animatable(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "botanical_motion")
    val swayAngle by infiniteTransition.animateFloat(
        initialValue = -2.4f,
        targetValue = 2.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "tree_sway",
    )
    val particleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "leaf_particles",
    )
    val rainProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rain_progress",
    )

    val particles = remember {
        val rng = Random(42)
        List(14) { idx ->
            FloatingLeafParticle(
                xFraction = 0.1f + rng.nextFloat() * 0.8f,
                yOffset = rng.nextFloat(),
                speed = 0.7f + rng.nextFloat() * 0.7f,
                driftAmplitude = 0.03f + rng.nextFloat() * 0.04f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                sizeDp = 4.5f + rng.nextFloat() * 4.5f,
                isBlush = idx % 3 == 0,
            )
        }
    }
    val raindrops = remember {
        val rng = Random(77)
        List(32) {
            RaindropParticle(
                xFraction = 0.04f + rng.nextFloat() * 0.92f,
                yOffset = rng.nextFloat(),
                speed = 0.85f + rng.nextFloat() * 0.65f,
                lengthDp = 9f + rng.nextFloat() * 9f,
                alpha = 0.25f + rng.nextFloat() * 0.35f,
            )
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val interactiveModifier = if (onTreeTap != null) {
        modifier
            .testTag("botanical_tree_window")
            .semantics {
                contentDescription = "Jendela pohon bersama. Ketuk untuk menyentuh dedaunan."
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    scope.launch {
                        tapGust.snapTo(0f)
                        tapGust.animateTo(4.2f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
                        tapGust.animateTo(-2.8f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
                        tapGust.animateTo(0f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
                    }
                    onTreeTap()
                },
            )
    } else {
        modifier.testTag("botanical_tree_window")
    }

    Canvas(modifier = interactiveModifier) {
        val w = size.width
        val h = size.height
        val cornerBottom = 28.dp.toPx()
        val archRadius = (w * 0.48f).coerceAtLeast(cornerBottom)

        // Outer hairline border + inner capsule arch
        val outerPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    topLeft = CornerRadius(archRadius, archRadius),
                    topRight = CornerRadius(archRadius, archRadius),
                    bottomLeft = CornerRadius(cornerBottom, cornerBottom),
                    bottomRight = CornerRadius(cornerBottom, cornerBottom),
                )
            )
        }

        val inset = 5.dp.toPx()
        val innerW = (w - inset * 2f).coerceAtLeast(1f)
        val innerH = (h - inset * 2f).coerceAtLeast(1f)
        val innerArch = (innerW * 0.48f).coerceAtLeast(24.dp.toPx())
        val innerBottom = (cornerBottom - inset).coerceAtLeast(16.dp.toPx())
        val innerPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(inset, inset, inset + innerW, inset + innerH),
                    topLeft = CornerRadius(innerArch, innerArch),
                    topRight = CornerRadius(innerArch, innerArch),
                    bottomLeft = CornerRadius(innerBottom, innerBottom),
                    bottomRight = CornerRadius(innerBottom, innerBottom),
                )
            )
        }

        drawPath(
            path = outerPath,
            color = outlineColor.copy(alpha = 0.75f),
            style = Stroke(width = 1.2.dp.toPx()),
        )

        clipPath(innerPath) {
            drawSkyBackdrop(
                phase = phase,
                isDark = isDark,
                isRainy = isRainy,
                w = w,
                h = h,
            )
            drawFloatingLeaves(
                particles = particles,
                progress = particleProgress,
                w = w,
                h = h,
                isNight = isNightScene || isDark,
            )
            if (isNightScene) {
                drawNightFireflies(
                    particles = particles,
                    progress = particleProgress,
                    w = w,
                    h = h,
                )
            }
            drawHills(w = w, h = h, isDark = isDark || isRainy || isNightScene)
            drawBotanicalTree(
                stage = stage,
                swayDegrees = (if (isRainy) swayAngle * 1.2f else swayAngle) + tapGust.value,
                w = w,
                h = h,
            )
            if (isRainy) {
                drawRaindrops(
                    raindrops = raindrops,
                    progress = rainProgress,
                    w = w,
                    h = h,
                )
            }
        }

        drawPath(
            path = innerPath,
            color = outlineColor.copy(alpha = 0.45f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

private fun DrawScope.drawSkyBackdrop(
    phase: DayPhase,
    isDark: Boolean,
    isRainy: Boolean,
    w: Float,
    h: Float,
) {
    val skyColors = when {
        isRainy && isDark -> listOf(
            Color(0xFF232E36),
            Color(0xFF34434B),
            Color(0xFF4B5C62),
        )
        isRainy -> listOf(
            Color(0xFF43545E),
            Color(0xFF5E717A),
            Color(0xFF889999),
        )
        phase == DayPhase.NIGHT -> listOf(
            Color(0xFF2B3544),
            Color(0xFF435060),
            Color(0xFF6B7379),
        )
        isDark && phase == DayPhase.DAWN -> listOf(
            Color(0xFF5D464D),
            Color(0xFF8C6B6E),
            Color(0xFFC49E98),
        )
        isDark && phase == DayPhase.DAY -> listOf(
            Color(0xFF3E524E),
            Color(0xFF5D746D),
            Color(0xFF86998C),
        )
        isDark && phase == DayPhase.DUSK -> listOf(
            Color(0xFF4E4158),
            Color(0xFF835E69),
            Color(0xFFB4867E),
        )
        phase == DayPhase.DAWN -> listOf(
            Color(0xFFF0C7C5),
            Color(0xFFF5DDD5),
            Color(0xFFF8EDE2),
        )
        phase == DayPhase.DAY -> listOf(
            Color(0xFFD0DFDA),
            Color(0xFFE4ECE7),
            Color(0xFFF4EFE4),
        )
        else -> listOf(
            Color(0xFFCEB8CE),
            Color(0xFFEAC2BE),
            Color(0xFFF6DFCF),
        )
    }

    drawRect(brush = Brush.verticalGradient(colors = skyColors))

    if (isRainy) {
        drawRainClouds(w = w, h = h, isDark = isDark)
        return
    }

    // Celestial orb (sun with concentric soft halo or crescent moon + stars)
    when (phase) {
        DayPhase.DAWN -> {
            val orbCenter = Offset(w * 0.28f, h * 0.67f)
            drawSunOrb(orbCenter, w * 0.085f, BlushRose, BlushLight)
        }
        DayPhase.DAY -> {
            val orbCenter = Offset(w * 0.72f, h * 0.24f)
            drawSunOrb(orbCenter, w * 0.082f, Color(0xFFF3D27A), Color(0xFFF9E8B2))
        }
        DayPhase.DUSK -> {
            val orbCenter = Offset(w * 0.74f, h * 0.64f)
            drawSunOrb(orbCenter, w * 0.088f, BlushRose, Color(0xFFF4CBBF))
        }
        DayPhase.NIGHT -> {
            val moonCenter = Offset(w * 0.70f, h * 0.23f)
            val r = w * 0.072f
            drawCircle(color = CreamPaper.copy(alpha = 0.14f), radius = r * 1.9f, center = moonCenter)
            drawCircle(color = CreamPaper.copy(alpha = 0.92f), radius = r, center = moonCenter)
            drawCircle(
                color = Color(0xFF333E4E),
                radius = r * 0.85f,
                center = Offset(moonCenter.x + r * 0.38f, moonCenter.y - r * 0.24f),
            )
            // Delicate stars
            val starOffsets = listOf(
                Offset(0.24f, 0.20f),
                Offset(0.38f, 0.14f),
                Offset(0.55f, 0.28f),
                Offset(0.22f, 0.36f),
                Offset(0.80f, 0.38f),
                Offset(0.45f, 0.42f),
            )
            starOffsets.forEachIndexed { i, pos ->
                drawCircle(
                    color = CreamPaper.copy(alpha = if (i % 2 == 0) 0.75f else 0.45f),
                    radius = if (i % 2 == 0) 2.2.dp.toPx() else 1.5.dp.toPx(),
                    center = Offset(w * pos.x, h * pos.y),
                )
            }
        }
    }
}

private fun DrawScope.drawRainClouds(w: Float, h: Float, isDark: Boolean) {
    val cloudBack = if (isDark) Color(0xFF42515A) else Color(0xFF6B7D86)
    val cloudFront = if (isDark) Color(0xFF556670) else Color(0xFF83969E)

    val puffs = listOf(
        Triple(Offset(w * 0.26f, h * 0.19f), w * 0.22f, cloudBack),
        Triple(Offset(w * 0.42f, h * 0.16f), w * 0.24f, cloudBack),
        Triple(Offset(w * 0.66f, h * 0.22f), w * 0.21f, cloudFront),
        Triple(Offset(w * 0.52f, h * 0.23f), w * 0.19f, cloudFront),
        Triple(Offset(w * 0.34f, h * 0.24f), w * 0.16f, cloudFront),
    )
    puffs.forEach { (center, rx, color) ->
        drawOval(
            color = color.copy(alpha = 0.62f),
            topLeft = Offset(center.x - rx, center.y - rx * 0.46f),
            size = Size(rx * 2f, rx * 0.92f),
        )
    }
}

private fun DrawScope.drawRaindrops(
    raindrops: List<RaindropParticle>,
    progress: Float,
    w: Float,
    h: Float,
) {
    raindrops.forEach { drop ->
        val t = (progress * drop.speed + drop.yOffset) % 1f
        val y = h * (0.12f + t * 0.84f)
        val x = w * ((drop.xFraction - t * 0.06f + 1f) % 1f)
        val len = drop.lengthDp.dp.toPx()
        drawLine(
            color = CreamPaper.copy(alpha = drop.alpha),
            start = Offset(x, y),
            end = Offset(x - len * 0.24f, y + len),
            strokeWidth = 1.15.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawNightFireflies(
    particles: List<FloatingLeafParticle>,
    progress: Float,
    w: Float,
    h: Float,
) {
    particles.take(7).forEachIndexed { idx, p ->
        val t = (progress * 0.65f + p.yOffset + idx * 0.13f) % 1f
        val y = h * (0.46f + 0.30f * sin(t * 2f * PI.toFloat() + p.phase) * 0.5f + 0.10f)
        val x = w * (p.xFraction + cos(t * 2f * PI.toFloat() + idx) * 0.06f)
        val pulse = (0.35f + 0.65f * (0.5f + 0.5f * sin(t * 6f * PI.toFloat()))).coerceIn(0.2f, 1f)
        val r = 2.2.dp.toPx()
        drawCircle(
            color = Color(0xFFF6E3A1).copy(alpha = 0.22f * pulse),
            radius = r * 2.8f,
            center = Offset(x, y),
        )
        drawCircle(
            color = Color(0xFFFFF4C8).copy(alpha = 0.85f * pulse),
            radius = r,
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawSunOrb(
    center: Offset,
    radius: Float,
    coreColor: Color,
    haloColor: Color,
) {
    drawCircle(color = haloColor.copy(alpha = 0.28f), radius = radius * 2.15f, center = center)
    drawCircle(color = haloColor.copy(alpha = 0.42f), radius = radius * 1.55f, center = center)
    drawCircle(color = coreColor.copy(alpha = 0.92f), radius = radius, center = center)
}

private fun DrawScope.drawFloatingLeaves(
    particles: List<FloatingLeafParticle>,
    progress: Float,
    w: Float,
    h: Float,
    isNight: Boolean,
) {
    particles.forEach { p ->
        val t = (progress * p.speed + p.yOffset) % 1f
        val y = h * (0.08f + t * 0.72f)
        val x = w * (p.xFraction + sin(t * 2f * PI.toFloat() + p.phase) * p.driftAmplitude)
        val alpha = sin(t * PI.toFloat()).coerceIn(0f, 1f) * 0.75f
        val leafColor = when {
            isNight -> CreamPaper.copy(alpha = alpha * 0.55f)
            p.isBlush -> BlushRose.copy(alpha = alpha)
            else -> SageMist.copy(alpha = alpha)
        }
        val sz = p.sizeDp.dp.toPx()
        rotate(degrees = (t * 240f) + p.phase * 40f, pivot = Offset(x, y)) {
            val path = Path().apply {
                moveTo(x - sz, y)
                quadraticTo(x, y - sz * 0.75f, x + sz, y)
                quadraticTo(x, y + sz * 0.75f, x - sz, y)
                close()
            }
            drawPath(path = path, color = leafColor)
        }
    }
}

private fun DrawScope.drawHills(w: Float, h: Float, isDark: Boolean) {
    val horizonY = h * 0.75f
    val backHillColor = if (isDark) Color(0xFF475C4A) else SageMist.copy(alpha = 0.65f)
    val frontHillTop = if (isDark) Color(0xFF567058) else Color(0xFF93AE8E)
    val frontHillBottom = if (isDark) Color(0xFF3E5240) else SageDeep

    val backHill = Path().apply {
        moveTo(0f, horizonY + h * 0.03f)
        cubicTo(
            w * 0.28f, horizonY - h * 0.05f,
            w * 0.70f, horizonY - h * 0.03f,
            w, horizonY + h * 0.02f,
        )
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(path = backHill, color = backHillColor)

    val frontHill = Path().apply {
        moveTo(0f, horizonY + h * 0.045f)
        cubicTo(
            w * 0.34f, horizonY - h * 0.015f,
            w * 0.66f, horizonY - h * 0.025f,
            w, horizonY + h * 0.035f,
        )
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(
        path = frontHill,
        brush = Brush.verticalGradient(
            colors = listOf(frontHillTop, frontHillBottom),
            startY = horizonY - h * 0.02f,
            endY = h,
        ),
    )

    // Tiny botanical grass tufts
    val tuftColor = if (isDark) NightGrassColor else SageDeep.copy(alpha = 0.55f)
    listOf(0.18f, 0.20f, 0.76f, 0.79f, 0.34f).forEachIndexed { idx, xf ->
        val gx = w * xf
        val gy = horizonY + h * (0.045f + (idx % 2) * 0.025f)
        val gh = (5 + (idx % 3) * 2).dp.toPx()
        drawLine(
            color = tuftColor,
            start = Offset(gx, gy),
            end = Offset(gx - 1.5.dp.toPx(), gy - gh),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tuftColor,
            start = Offset(gx, gy),
            end = Offset(gx + 2.dp.toPx(), gy - gh * 0.85f),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    // Subtle ground soil shadow oval under tree base
    drawOval(
        color = TrunkBrown.copy(alpha = 0.25f),
        topLeft = Offset(w * 0.42f, horizonY + h * 0.008f),
        size = Size(w * 0.16f, 8.dp.toPx()),
    )
}

private val NightGrassColor = Color(0xFF7B987D)

private fun DrawScope.drawBotanicalTree(
    stage: TreeStage,
    swayDegrees: Float,
    w: Float,
    h: Float,
) {
    val baseX = w * 0.50f
    val baseY = h * 0.768f

    when (stage) {
        TreeStage.SPROUT -> drawSprout(baseX, baseY, swayDegrees, w, h)
        TreeStage.SAPLING -> drawSapling(baseX, baseY, swayDegrees, w, h)
        TreeStage.YOUNG_TREE -> drawYoungTree(baseX, baseY, swayDegrees, w, h)
        TreeStage.TALL_TREE -> drawTallTree(baseX, baseY, swayDegrees, w, h)
    }
}

private fun DrawScope.drawSprout(
    baseX: Float,
    baseY: Float,
    sway: Float,
    w: Float,
    h: Float,
) {
    val stemHeight = h * 0.14f
    rotate(degrees = sway * 0.7f, pivot = Offset(baseX, baseY)) {
        val stemPath = Path().apply {
            moveTo(baseX - 2.2.dp.toPx(), baseY)
            quadraticTo(baseX - 3.dp.toPx(), baseY - stemHeight * 0.5f, baseX, baseY - stemHeight)
            quadraticTo(baseX + 3.dp.toPx(), baseY - stemHeight * 0.5f, baseX + 2.2.dp.toPx(), baseY)
            close()
        }
        drawPath(stemPath, color = TrunkBrown)

        val topY = baseY - stemHeight * 0.85f
        val leafW = w * 0.14f
        val leafH = h * 0.048f

        // Left leaf
        val leftLeaf = Path().apply {
            moveTo(baseX, topY)
            cubicTo(
                baseX - leafW * 0.4f, topY - leafH * 1.1f,
                baseX - leafW, topY - leafH * 0.75f,
                baseX - leafW * 1.05f, topY - leafH * 0.15f,
            )
            cubicTo(
                baseX - leafW * 0.7f, topY + leafH * 0.35f,
                baseX - leafW * 0.25f, topY + leafH * 0.2f,
                baseX, topY,
            )
            close()
        }
        drawPath(leftLeaf, color = SageDeep)

        // Right leaf
        val rightLeaf = Path().apply {
            moveTo(baseX, topY - 3.dp.toPx())
            cubicTo(
                baseX + leafW * 0.42f, topY - leafH * 1.18f,
                baseX + leafW * 1.02f, topY - leafH * 0.85f,
                baseX + leafW * 1.08f, topY - leafH * 0.22f,
            )
            cubicTo(
                baseX + leafW * 0.72f, topY + leafH * 0.3f,
                baseX + leafW * 0.25f, topY + leafH * 0.15f,
                baseX, topY - 3.dp.toPx(),
            )
            close()
        }
        drawPath(rightLeaf, color = SageLeaf)

        // Tiny tender shoot bud at top
        drawCircle(
            color = SageMist,
            radius = 3.dp.toPx(),
            center = Offset(baseX, topY - 8.dp.toPx()),
        )
    }
}

private fun DrawScope.drawSapling(
    baseX: Float,
    baseY: Float,
    sway: Float,
    w: Float,
    h: Float,
) {
    val trunkH = h * 0.27f
    rotate(degrees = sway * 0.85f, pivot = Offset(baseX, baseY)) {
        // Curving tapered trunk
        val trunk = Path().apply {
            moveTo(baseX - 5.dp.toPx(), baseY)
            cubicTo(
                baseX - 4.dp.toPx(), baseY - trunkH * 0.45f,
                baseX - 8.dp.toPx(), baseY - trunkH * 0.75f,
                baseX - 2.dp.toPx(), baseY - trunkH,
            )
            lineTo(baseX + 2.dp.toPx(), baseY - trunkH)
            cubicTo(
                baseX - 2.dp.toPx(), baseY - trunkH * 0.72f,
                baseX + 3.dp.toPx(), baseY - trunkH * 0.42f,
                baseX + 5.dp.toPx(), baseY,
            )
            close()
        }
        drawPath(trunk, color = TrunkBrown)

        // Secondary branches
        val branchStart = Offset(baseX - 2.dp.toPx(), baseY - trunkH * 0.62f)
        drawLine(
            color = TrunkBrown,
            start = branchStart,
            end = Offset(baseX - w * 0.13f, baseY - trunkH * 0.92f),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = TrunkBrown,
            start = Offset(baseX - 1.dp.toPx(), baseY - trunkH * 0.76f),
            end = Offset(baseX + w * 0.12f, baseY - trunkH * 0.96f),
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Faceted layered leaf canopy clusters
        drawCanopyCluster(
            center = Offset(baseX - w * 0.13f, baseY - trunkH * 0.95f),
            radiusX = w * 0.14f,
            radiusY = h * 0.068f,
            baseColor = SageDeep,
            highlightColor = SageMist,
        )
        drawCanopyCluster(
            center = Offset(baseX + w * 0.12f, baseY - trunkH * 0.98f),
            radiusX = w * 0.13f,
            radiusY = h * 0.062f,
            baseColor = SageLeaf,
            highlightColor = SageMist,
        )
        drawCanopyCluster(
            center = Offset(baseX, baseY - trunkH * 1.12f),
            radiusX = w * 0.15f,
            radiusY = h * 0.075f,
            baseColor = SageLeaf,
            highlightColor = Color(0xFFBDD0B4),
        )
    }
}

private fun DrawScope.drawYoungTree(
    baseX: Float,
    baseY: Float,
    sway: Float,
    w: Float,
    h: Float,
) {
    val trunkH = h * 0.40f
    rotate(degrees = sway * 0.75f, pivot = Offset(baseX, baseY)) {
        val trunk = Path().apply {
            moveTo(baseX - 7.5.dp.toPx(), baseY)
            cubicTo(
                baseX - 5.dp.toPx(), baseY - trunkH * 0.35f,
                baseX + 3.dp.toPx(), baseY - trunkH * 0.68f,
                baseX - 2.dp.toPx(), baseY - trunkH,
            )
            lineTo(baseX + 3.dp.toPx(), baseY - trunkH)
            cubicTo(
                baseX + 8.dp.toPx(), baseY - trunkH * 0.65f,
                baseX + 1.dp.toPx(), baseY - trunkH * 0.33f,
                baseX + 7.5.dp.toPx(), baseY,
            )
            close()
        }
        drawPath(trunk, color = TrunkBrown)

        // Poised branches
        drawLine(
            color = TrunkBrown,
            start = Offset(baseX + 1.dp.toPx(), baseY - trunkH * 0.74f),
            end = Offset(baseX - w * 0.15f, baseY - trunkH * 0.98f),
            strokeWidth = 3.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = TrunkBrown,
            start = Offset(baseX + 2.dp.toPx(), baseY - trunkH * 0.80f),
            end = Offset(baseX + w * 0.14f, baseY - trunkH * 1.02f),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Layered tall canopy
        drawCanopyCluster(
            center = Offset(baseX - w * 0.15f, baseY - trunkH * 1.00f),
            radiusX = w * 0.15f,
            radiusY = h * 0.082f,
            baseColor = SageDeep,
            highlightColor = SageMist,
        )
        drawCanopyCluster(
            center = Offset(baseX + w * 0.14f, baseY - trunkH * 1.04f),
            radiusX = w * 0.15f,
            radiusY = h * 0.080f,
            baseColor = SageLeaf,
            highlightColor = SageMist,
        )
        drawCanopyCluster(
            center = Offset(baseX - w * 0.03f, baseY - trunkH * 1.17f),
            radiusX = w * 0.17f,
            radiusY = h * 0.095f,
            baseColor = SageLeaf,
            highlightColor = Color(0xFFC2D4B9),
        )
    }
}

private fun DrawScope.drawTallTree(
    baseX: Float,
    baseY: Float,
    sway: Float,
    w: Float,
    h: Float,
) {
    val trunkH = h * 0.48f
    rotate(degrees = sway * 0.65f, pivot = Offset(baseX, baseY)) {
        // Majestic curved trunk
        val trunk = Path().apply {
            moveTo(baseX - 9.5.dp.toPx(), baseY)
            cubicTo(
                baseX - 6.dp.toPx(), baseY - trunkH * 0.35f,
                baseX - 11.dp.toPx(), baseY - trunkH * 0.70f,
                baseX - 2.dp.toPx(), baseY - trunkH,
            )
            lineTo(baseX + 4.dp.toPx(), baseY - trunkH)
            cubicTo(
                baseX - 3.dp.toPx(), baseY - trunkH * 0.68f,
                baseX + 4.dp.toPx(), baseY - trunkH * 0.35f,
                baseX + 9.5.dp.toPx(), baseY,
            )
            close()
        }
        drawPath(trunk, color = TrunkBrown)

        // Graceful upper boughs
        val forkY = baseY - trunkH * 0.76f
        drawLine(
            color = TrunkBrown,
            start = Offset(baseX - 2.dp.toPx(), forkY),
            end = Offset(baseX - w * 0.18f, baseY - trunkH * 1.02f),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = TrunkBrown,
            start = Offset(baseX + 2.dp.toPx(), forkY - 8.dp.toPx()),
            end = Offset(baseX + w * 0.17f, baseY - trunkH * 1.04f),
            strokeWidth = 3.8.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Rich multi-tiered botanical crown
        val leftCenter = Offset(baseX - w * 0.17f, baseY - trunkH * 1.03f)
        val rightCenter = Offset(baseX + w * 0.16f, baseY - trunkH * 1.05f)
        val topCenter = Offset(baseX, baseY - trunkH * 1.21f)
        val midCenter = Offset(baseX - w * 0.02f, baseY - trunkH * 0.96f)

        drawCanopyCluster(leftCenter, w * 0.16f, h * 0.085f, SageDeep, SageMist)
        drawCanopyCluster(rightCenter, w * 0.16f, h * 0.085f, SageDeep, SageMist)
        drawCanopyCluster(midCenter, w * 0.18f, h * 0.085f, SageLeaf, Color(0xFFB8CCB0))
        drawCanopyCluster(topCenter, w * 0.18f, h * 0.095f, SageLeaf, Color(0xFFC5D7BC))

        // Blush blossoms
        val blossomSpots = listOf(
            Offset(leftCenter.x - w * 0.05f, leftCenter.y - h * 0.01f),
            Offset(leftCenter.x + w * 0.04f, leftCenter.y + h * 0.02f),
            Offset(topCenter.x - w * 0.06f, topCenter.y - h * 0.02f),
            Offset(topCenter.x + w * 0.05f, topCenter.y + h * 0.01f),
            Offset(rightCenter.x + w * 0.03f, rightCenter.y - h * 0.02f),
            Offset(midCenter.x, midCenter.y + h * 0.01f),
        )
        blossomSpots.forEach { pos ->
            drawBlossom(pos, radius = 5.5.dp.toPx())
        }

        // Rosy-coral fruits
        val fruitSpots = listOf(
            Offset(leftCenter.x + w * 0.02f, leftCenter.y - h * 0.04f),
            Offset(rightCenter.x - w * 0.03f, rightCenter.y + h * 0.025f),
            Offset(topCenter.x, topCenter.y - h * 0.045f),
            Offset(midCenter.x - w * 0.07f, midCenter.y + h * 0.02f),
            Offset(midCenter.x + w * 0.08f, midCenter.y - h * 0.01f),
        )
        fruitSpots.forEach { pos ->
            drawCircle(color = BlushRose, radius = 4.2.dp.toPx(), center = pos)
            drawCircle(
                color = CreamPaper.copy(alpha = 0.7f),
                radius = 1.3.dp.toPx(),
                center = Offset(pos.x - 1.3.dp.toPx(), pos.y - 1.3.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawCanopyCluster(
    center: Offset,
    radiusX: Float,
    radiusY: Float,
    baseColor: Color,
    highlightColor: Color,
) {
    // Organic botanical leaf crown made of overlapping soft lobes
    drawOval(
        color = baseColor,
        topLeft = Offset(center.x - radiusX, center.y - radiusY * 0.85f),
        size = Size(radiusX * 2f, radiusY * 1.7f),
    )
    drawOval(
        color = highlightColor.copy(alpha = 0.75f),
        topLeft = Offset(center.x - radiusX * 0.72f, center.y - radiusY * 0.95f),
        size = Size(radiusX * 1.44f, radiusY * 1.25f),
    )
    drawOval(
        color = baseColor.copy(alpha = 0.85f),
        topLeft = Offset(center.x - radiusX * 0.95f, center.y - radiusY * 0.35f),
        size = Size(radiusX * 1.05f, radiusY * 1.15f),
    )
}

private fun DrawScope.drawBlossom(center: Offset, radius: Float) {
    for (i in 0 until 5) {
        val angle = (i * 72f) * (PI / 180.0)
        val px = center.x + (cos(angle) * radius * 0.65f).toFloat()
        val py = center.y + (sin(angle) * radius * 0.65f).toFloat()
        drawCircle(
            color = BlushLight,
            radius = radius * 0.52f,
            center = Offset(px, py),
        )
    }
    drawCircle(
        color = CreamPaper,
        radius = radius * 0.35f,
        center = center,
    )
}

/**
 * Full-screen falling sakura/pastel petals celebration animation.
 * Increment [triggerKey] whenever the tree advances to a new stage (or celebrates a check-in).
 */
@Composable
fun FallingPetalsOverlay(
    triggerKey: Int,
    modifier: Modifier = Modifier,
) {
    if (triggerKey <= 0) return

    var progress by remember(triggerKey) { mutableFloatStateOf(0f) }
    val petals = remember(triggerKey) {
        val rng = Random(triggerKey * 997 + 13)
        val palette = listOf(BlushLight, BlushRose, CreamElevated, SageMist)
        List(46) { idx ->
            CelebrationPetal(
                xFraction = rng.nextFloat(),
                startY = -0.05f - rng.nextFloat() * 0.45f,
                fallSpeed = 0.85f + rng.nextFloat() * 0.65f,
                swayFreq = 2f + rng.nextFloat() * 3f,
                swayAmp = 0.025f + rng.nextFloat() * 0.045f,
                spinSpeed = 180f + rng.nextFloat() * 240f,
                sizeDp = 6f + rng.nextFloat() * 6f,
                color = palette[idx % palette.size],
            )
        }
    }

    LaunchedEffect(triggerKey) {
        progress = 0f
        val steps = 110
        val stepMs = 30L
        for (i in 1..steps) {
            progress = i.toFloat() / steps.toFloat()
            delay(stepMs)
        }
    }

    if (progress >= 1f) return

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val fadeOut = if (progress > 0.78f) ((1f - progress) / 0.22f).coerceIn(0f, 1f) else 1f
            petals.forEach { petal ->
                val y = h * (petal.startY + progress * 1.45f * petal.fallSpeed)
                if (y in -40f..(h + 40f)) {
                    val x = w * (petal.xFraction + sin(progress * petal.swayFreq * PI.toFloat()) * petal.swayAmp)
                    val sz = petal.sizeDp.dp.toPx()
                    rotate(degrees = progress * petal.spinSpeed, pivot = Offset(x, y)) {
                        val path = Path().apply {
                            moveTo(x - sz, y)
                            quadraticTo(x, y - sz * 0.85f, x + sz, y)
                            quadraticTo(x, y + sz * 0.65f, x - sz, y)
                            close()
                        }
                        drawPath(path = path, color = petal.color.copy(alpha = 0.9f * fadeOut))
                    }
                }
            }
        }
    }
}
