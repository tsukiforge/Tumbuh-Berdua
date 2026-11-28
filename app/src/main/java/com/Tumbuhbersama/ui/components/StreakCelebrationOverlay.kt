package com.Tumbuhbersama.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Tumbuhbersama.ui.theme.BlushLight
import com.Tumbuhbersama.ui.theme.BlushRose
import com.Tumbuhbersama.ui.theme.BotanicalSerifFamily
import com.Tumbuhbersama.ui.theme.CreamElevated
import com.Tumbuhbersama.ui.theme.SageLeaf
import com.Tumbuhbersama.ui.theme.SageMist
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class StreakCelebrationEvent(
    val previousStreak: Long,
    val newStreak: Long,
    val triggerKey: Int,
)

private enum class BurstParticleShape { PETAL, LEAF, SPARK }

private data class StreakBurstParticle(
    val angleRad: Float,
    val speedFactor: Float,
    val gravityFactor: Float,
    val sizeDp: Float,
    val spinSpeed: Float,
    val shape: BurstParticleShape,
    val color: Color,
)

private val DawnGold = Color(0xFFF4C87A)

/**
 * Celebratory Jetpack Compose animation triggered when the couple's shared streak increments.
 * Renders a golden-dawn particle burst & radiating rings in Canvas along with a spring-animated
 * floating streak banner that auto-dismisses or can be tapped to close.
 */
@Composable
fun StreakCelebrationOverlay(
    event: StreakCelebrationEvent?,
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (event == null) return

    val burstProgress = remember(event.triggerKey) { Animatable(0f) }
    val emblemScale = remember(event.triggerKey) { Animatable(0.55f) }
    val spin by rememberInfiniteTransition(label = "streak_rays_spin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
        ),
        label = "streak_rays_angle",
    )

    val particles = remember(event.triggerKey) {
        val rng = Random(event.triggerKey * 1307 + event.newStreak.toInt())
        val palette = listOf(BlushRose, BlushLight, SageLeaf, SageMist, DawnGold, CreamElevated)
        List(32) { idx ->
            val spreadAngle = (-155f + rng.nextFloat() * 130f) * (PI.toFloat() / 180f)
            StreakBurstParticle(
                angleRad = spreadAngle,
                speedFactor = 0.55f + rng.nextFloat() * 0.75f,
                gravityFactor = 0.55f + rng.nextFloat() * 0.45f,
                sizeDp = 5.5f + rng.nextFloat() * 6f,
                spinSpeed = 160f + rng.nextFloat() * 260f,
                shape = when (idx % 3) {
                    0 -> BurstParticleShape.PETAL
                    1 -> BurstParticleShape.LEAF
                    else -> BurstParticleShape.SPARK
                },
                color = palette[idx % palette.size],
            )
        }
    }

    LaunchedEffect(event.triggerKey, visible) {
        if (visible) {
            burstProgress.snapTo(0f)
            emblemScale.snapTo(0.55f)
            launch {
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                )
            }
            launch {
                emblemScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            delay(3600L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)) + slideInVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ) { -it / 2 } + scaleIn(initialScale = 0.9f),
        exit = fadeOut(tween(320)) + slideOutVertically(tween(280)) { -it / 3 },
        modifier = modifier
            .fillMaxSize()
            .testTag("streak_celebration_overlay"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Layer 1: Radiating dawn aura + botanical burst particles in Canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = burstProgress.value
                if (p < 1f) {
                    val origin = Offset(size.width / 2f, size.height * 0.19f)
                    val maxRadius = size.minDimension * 0.46f
                    val fade = if (p > 0.65f) ((1f - p) / 0.35f).coerceIn(0f, 1f) else 1f

                    // Expanding dewdrop aura rings
                    drawCircle(
                        color = DawnGold.copy(alpha = 0.38f * fade),
                        radius = maxRadius * (0.18f + p * 0.85f),
                        center = origin,
                        style = Stroke(width = (3.5f * (1f - p * 0.6f)).dp.toPx()),
                    )
                    drawCircle(
                        color = BlushRose.copy(alpha = 0.30f * fade),
                        radius = maxRadius * (0.12f + p * 0.62f),
                        center = origin,
                        style = Stroke(width = (2.5f * (1f - p * 0.5f)).dp.toPx()),
                    )

                    // Subtle rotating morning sunburst rays
                    rotate(degrees = spin, pivot = origin) {
                        val rayCount = 10
                        for (i in 0 until rayCount) {
                            val angle = (i * (360f / rayCount)) * (PI.toFloat() / 180f)
                            val inner = maxRadius * 0.14f
                            val outer = maxRadius * (0.34f + 0.32f * sin(p * PI.toFloat()))
                            drawLine(
                                color = DawnGold.copy(alpha = 0.24f * fade),
                                start = Offset(
                                    origin.x + cos(angle) * inner,
                                    origin.y + sin(angle) * inner,
                                ),
                                end = Offset(
                                    origin.x + cos(angle) * outer,
                                    origin.y + sin(angle) * outer,
                                ),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                    }

                    // Fountain of petals, leaves, and golden sparks
                    val travelDist = size.minDimension * 0.55f
                    val gravity = size.height * 0.28f
                    particles.forEach { particle ->
                        val vx = cos(particle.angleRad) * travelDist * particle.speedFactor
                        val vy = sin(particle.angleRad) * travelDist * particle.speedFactor
                        val px = origin.x + vx * p
                        val py = origin.y + vy * p + gravity * particle.gravityFactor * p * p
                        val sz = particle.sizeDp.dp.toPx() * (0.7f + 0.4f * (1f - p))
                        rotate(degrees = p * particle.spinSpeed, pivot = Offset(px, py)) {
                            when (particle.shape) {
                                BurstParticleShape.PETAL -> {
                                    val petal = Path().apply {
                                        moveTo(px - sz, py)
                                        quadraticTo(px, py - sz * 0.85f, px + sz, py)
                                        quadraticTo(px, py + sz * 0.65f, px - sz, py)
                                        close()
                                    }
                                    drawPath(petal, color = particle.color.copy(alpha = 0.92f * fade))
                                }

                                BurstParticleShape.LEAF -> {
                                    val leaf = Path().apply {
                                        moveTo(px, py - sz)
                                        quadraticTo(px + sz * 0.75f, py, px, py + sz)
                                        quadraticTo(px - sz * 0.75f, py, px, py - sz)
                                        close()
                                    }
                                    drawPath(leaf, color = particle.color.copy(alpha = 0.9f * fade))
                                }

                                BurstParticleShape.SPARK -> {
                                    drawCircle(
                                        color = particle.color.copy(alpha = 0.95f * fade),
                                        radius = sz * 0.45f,
                                        center = Offset(px, py),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Layer 2: Floating celebration banner card
            val increment = (event.newStreak - event.previousStreak).coerceAtLeast(1L)
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                border = BorderStroke(1.5.dp, BlushRose.copy(alpha = 0.8f)),
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clickable(onClick = onDismiss)
                    .testTag("streak_celebration_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Animated Twin-Sprout & Flame Emblem
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .scale(emblemScale.value),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val r = size.minDimension * 0.46f

                            drawCircle(
                                color = DawnGold.copy(alpha = 0.24f),
                                radius = r,
                                center = Offset(cx, cy),
                            )
                            drawCircle(
                                color = BlushRose.copy(alpha = 0.7f),
                                radius = r * 0.86f,
                                center = Offset(cx, cy),
                                style = Stroke(width = 1.6.dp.toPx()),
                            )

                            // Left sage leaf
                            val leftLeaf = Path().apply {
                                moveTo(cx, cy + r * 0.34f)
                                quadraticTo(cx - r * 0.56f, cy + r * 0.1f, cx - r * 0.38f, cy - r * 0.34f)
                                quadraticTo(cx - r * 0.04f, cy - r * 0.14f, cx, cy + r * 0.34f)
                                close()
                            }
                            drawPath(leftLeaf, color = SageLeaf)

                            // Right blush-rose leaf
                            val rightLeaf = Path().apply {
                                moveTo(cx, cy + r * 0.34f)
                                quadraticTo(cx + r * 0.56f, cy + r * 0.1f, cx + r * 0.38f, cy - r * 0.34f)
                                quadraticTo(cx + r * 0.04f, cy - r * 0.14f, cx, cy + r * 0.34f)
                                close()
                            }
                            drawPath(rightLeaf, color = BlushRose)

                            // Center morning spark
                            drawCircle(
                                color = DawnGold,
                                radius = r * 0.16f,
                                center = Offset(cx, cy - r * 0.34f),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "STREAK BERSAMA +$increment HARI",
                                style = MaterialTheme.typography.labelSmall,
                                color = BlushRose,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AnimatedContent(
                                targetState = event.newStreak,
                                transitionSpec = {
                                    (slideInVertically(tween(360)) { -it } + fadeIn(tween(260)))
                                        .togetherWith(slideOutVertically(tween(240)) { it } + fadeOut(tween(180)))
                                },
                                label = "overlay_streak_roll",
                            ) { count ->
                                Text(
                                    text = "$count Hari",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = BotanicalSerifFamily,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("streak_celebration_count"),
                                )
                            }
                            Text(
                                text = "berturut-turut!",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Text(
                            text = "Kalian berdua kompak menyiram pohon pagi ini 🌱",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("streak_celebration_dismiss"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup perayaan streak",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
