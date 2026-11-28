package com.Tumbuhbersama.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Tumbuhbersama.data.model.RoomMember
import com.Tumbuhbersama.ui.theme.AvatarPastels
import com.Tumbuhbersama.ui.theme.BlushRose
import com.Tumbuhbersama.ui.theme.BotanicalSerifFamily
import com.Tumbuhbersama.ui.theme.CreamElevated
import com.Tumbuhbersama.ui.theme.SageDeep
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PairRhythmRow(
    me: RoomMember?,
    partner: RoomMember?,
    todayDate: String,
    streak: Long,
    streakPulseKey: Int = 0,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
        tonalElevation = 1.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "dua orang · satu pohon",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = BotanicalSerifFamily,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                AnimatedStreakBadge(
                    streak = streak,
                    streakPulseKey = streakPulseKey,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (me != null) {
                    PartnerAvatarChip(
                        member = me,
                        isMe = true,
                        pressedToday = me.lastWakeDate == todayDate,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (partner != null) {
                    PartnerAvatarChip(
                        member = partner,
                        isMe = false,
                        pressedToday = partner.lastWakeDate == todayDate,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    WaitingPartnerChip(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PartnerAvatarChip(
    member: RoomMember,
    isMe: Boolean,
    pressedToday: Boolean,
    modifier: Modifier = Modifier,
) {
    val swatch = AvatarPastels[(member.avatarColorIndex.toInt().coerceIn(0, AvatarPastels.lastIndex))]
    val initial = member.nickname.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (pressedToday) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(swatch.copy(alpha = 0.85f))
                    .border(
                        width = if (pressedToday) 2.dp else 1.dp,
                        color = if (pressedToday) SageDeep else CreamElevated,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = pressedToday,
                enter = scaleIn(),
                exit = scaleOut(),
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(SageDeep)
                        .border(1.5.dp, CreamElevated, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Sudah bangun hari ini",
                        tint = Color.White,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isMe) "${member.nickname} (Kamu)" else member.nickname,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!pressedToday) {
                    Icon(
                        imageVector = Icons.Rounded.NightlightRound,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp),
                    )
                }
                Text(
                    text = if (pressedToday) "Sudah siram ☀️" else "Belum bangun",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (pressedToday) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WaitingPartnerChip(modifier: Modifier = Modifier) {
    val outline = MaterialTheme.colorScheme.outline
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRoundRect(
                color = outline.copy(alpha = 0.7f),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = "Menunggu pasangan",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column {
                Text(
                    text = "Menunggu pasangan",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Bagikan kode ruang",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AnimatedStreakBadge(
    streak: Long,
    streakPulseKey: Int,
    modifier: Modifier = Modifier,
) {
    var previousStreak by remember { mutableLongStateOf(streak) }
    val scale = remember { Animatable(1f) }
    val sparkleProgress = remember { Animatable(0f) }

    LaunchedEffect(streak, streakPulseKey) {
        val incremented = streak > previousStreak
        previousStreak = streak
        if (incremented || streakPulseKey > 0) {
            launch {
                scale.snapTo(1f)
                scale.animateTo(
                    targetValue = 1.18f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessLow,
                    ),
                )
            }
            launch {
                sparkleProgress.snapTo(0f)
                sparkleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                )
                sparkleProgress.snapTo(0f)
            }
        }
    }

    val burstAlpha = if (sparkleProgress.value > 0f && sparkleProgress.value < 1f) {
        (1f - sparkleProgress.value).coerceIn(0f, 1f)
    } else {
        0f
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (burstAlpha > 0f) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val p = sparkleProgress.value
                val baseRx = size.width * 0.52f + p * 18.dp.toPx()
                val baseRy = size.height * 0.56f + p * 14.dp.toPx()

                for (i in 0 until 8) {
                    val angle = (i * 45.0) * (PI / 180.0)
                    val sx = cx + (cos(angle) * baseRx).toFloat()
                    val sy = cy + (sin(angle) * baseRy).toFloat()
                    drawCircle(
                        color = (if (i % 2 == 0) BlushRose else Color(0xFFF4C87A))
                            .copy(alpha = 0.85f * burstAlpha),
                        radius = (3.4f - p * 1.4f).dp.toPx(),
                        center = Offset(sx, sy),
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = if (burstAlpha > 0f) {
                BlushRose.copy(alpha = 0.28f + 0.25f * burstAlpha)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
            },
            border = if (burstAlpha > 0f) {
                BorderStroke(1.dp, BlushRose.copy(alpha = 0.75f * burstAlpha))
            } else {
                null
            },
            modifier = Modifier
                .scale(scale.value)
                .testTag("shared_streak_badge"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (streak > 0L) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (burstAlpha > 0f) BlushRose else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Text(
                    text = "STREAK",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                AnimatedContent(
                    targetState = streak,
                    transitionSpec = {
                        val goingUp = targetState >= initialState
                        (slideInVertically(tween(320)) { if (goingUp) -it else it } +
                            fadeIn(tween(240)) +
                            scaleIn(initialScale = 0.75f))
                            .togetherWith(
                                slideOutVertically(tween(240)) { if (goingUp) it else -it } +
                                    fadeOut(tween(180)),
                            )
                    },
                    label = "shared_streak_number",
                ) { value ->
                    Text(
                        text = value.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (burstAlpha > 0f) BlushRose else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.testTag("shared_streak_count"),
                    )
                }
                Text(
                    text = "HARI",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

