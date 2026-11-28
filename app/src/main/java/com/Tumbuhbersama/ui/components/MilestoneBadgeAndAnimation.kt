package com.Tumbuhbersama.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Tumbuhbersama.config.StreakMilestone
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.ui.theme.BlushLight
import com.Tumbuhbersama.ui.theme.BlushRose
import com.Tumbuhbersama.ui.theme.BotanicalSerifFamily
import com.Tumbuhbersama.ui.theme.CreamElevated
import com.Tumbuhbersama.ui.theme.CreamPaper
import com.Tumbuhbersama.ui.theme.SageDeep
import com.Tumbuhbersama.ui.theme.SageMist
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Botanical scalloped wax-seal badge drawn in Compose Canvas,
 * shown on Home / Tree screens when a streak milestone is reached.
 */
@Composable
fun MilestoneBadgeCard(
    milestone: StreakMilestone?,
    daysTogether: Long,
    currentStreak: Long,
    modifier: Modifier = Modifier,
) {
    val nextMilestone = remember(currentStreak) { TreeConfig.nextMilestoneForStreak(currentStreak) }
    val pulse by rememberInfiniteTransition(label = "seal_pulse").animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "seal_scale",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (milestone != null) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (milestone != null) BlushRose.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(54.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerR = size.minDimension * 0.44f * (if (milestone != null) pulse else 1f)
                    val sealColor = if (milestone != null) BlushRose else SageMist
                    val innerColor = if (milestone != null) BlushLight else CreamElevated

                    // Scalloped botanical wax-seal petals (8 lobes)
                    for (i in 0 until 8) {
                        val angle = (i * 45.0) * (PI / 180.0)
                        val px = cx + (cos(angle) * outerR * 0.56f).toFloat()
                        val py = cy + (sin(angle) * outerR * 0.56f).toFloat()
                        drawCircle(
                            color = sealColor.copy(alpha = 0.9f),
                            radius = outerR * 0.42f,
                            center = Offset(px, py),
                        )
                    }
                    drawCircle(
                        color = innerColor,
                        radius = outerR * 0.68f,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = sealColor,
                        radius = outerR * 0.54f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                }
                Text(
                    text = milestone?.daysThreshold?.toString() ?: daysTogether.coerceAtLeast(1L).toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (milestone != null) MaterialTheme.colorScheme.onSecondaryContainer
                    else SageDeep,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (milestone != null) {
                        "LENCANA MILESTONE · ${milestone.badgeTag}"
                    } else {
                        "JEJAK KEBERSAMAAN"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (milestone != null) BlushRose else MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = milestone?.title ?: "Bersama sejak ${daysTogether.coerceAtLeast(1L)} hari",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = BotanicalSerifFamily,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = buildString {
                        if (daysTogether > 0L) {
                            append("$daysTogether hari bersama")
                        } else {
                            append("Baru memulai")
                        }
                        if (nextMilestone != null) {
                            val remaining = (nextMilestone.daysThreshold - currentStreak).coerceAtLeast(1L)
                            append(" · $remaining hari lagi ke ${nextMilestone.title}")
                        } else if (milestone != null) {
                            append(" · Semua lencana terbuka ✨")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Unique radial botanical aura + spinning blossom ring animation played when
 * opening the app on a streak milestone day.
 */
@Composable
fun MilestoneCelebrationOverlay(
    milestone: StreakMilestone?,
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (milestone == null) return

    var animProgress by remember(milestone, visible) { mutableFloatStateOf(0f) }
    val spin by rememberInfiniteTransition(label = "milestone_spin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "halo_spin",
    )

    LaunchedEffect(milestone, visible) {
        if (visible) {
            animProgress = 0f
            for (i in 1..60) {
                animProgress = i / 60f
                delay(24L)
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(400)) + scaleIn(initialScale = 0.88f),
        exit = fadeOut(tween(300)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            // Luminous radial halo & orbiting botanical petals
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension * 0.48f * animProgress.coerceIn(0.2f, 1f)

                drawRect(color = Color.Black.copy(alpha = 0.34f * animProgress))

                drawCircle(
                    color = BlushLight.copy(alpha = 0.25f * animProgress),
                    radius = maxR * 1.15f,
                    center = center,
                )
                drawCircle(
                    color = SageMist.copy(alpha = 0.20f * animProgress),
                    radius = maxR * 0.92f,
                    center = center,
                )

                rotate(degrees = spin, pivot = center) {
                    val petalCount = 12
                    for (i in 0 until petalCount) {
                        val angle = (i * (360.0 / petalCount)) * (PI / 180.0)
                        val px = center.x + (cos(angle) * maxR * 0.82f).toFloat()
                        val py = center.y + (sin(angle) * maxR * 0.82f).toFloat()
                        val petalColor = if (i % 2 == 0) BlushRose else SageMist
                        val r = 7.dp.toPx() * animProgress
                        val path = Path().apply {
                            moveTo(px - r, py)
                            quadraticTo(px, py - r * 0.9f, px + r, py)
                            quadraticTo(px, py + r * 0.9f, px - r, py)
                            close()
                        }
                        drawPath(path = path, color = petalColor.copy(alpha = 0.85f))
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                shape = RoundedCornerShape(32.dp),
                color = CreamPaper,
                border = BorderStroke(1.5.dp, BlushRose),
                tonalElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "PENCAPAIAN BERSAMA ✨",
                        style = MaterialTheme.typography.labelSmall,
                        color = BlushRose,
                    )
                    Text(
                        text = "${milestone.daysThreshold} Hari Berturut-turut",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SageDeep,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = milestone.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = BotanicalSerifFamily,
                            fontStyle = FontStyle.Italic,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Kalian merawat pohon ini bersama selama ${milestone.daysThreshold} pagi tanpa terputus. Terus tumbuh berdua!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Text(
                            text = "Tutup & Lihat Pohon 🌱",
                            style = MaterialTheme.typography.labelLarge,
                            color = SageDeep,
                        )
                    }
                }
            }
        }
    }
}
