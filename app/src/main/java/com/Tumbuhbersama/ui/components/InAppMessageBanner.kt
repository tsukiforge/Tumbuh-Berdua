package com.Tumbuhbersama.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.ui.theme.TumbuhBerduaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Immutable
data class BannerMessage(
    val id: String,
    val roomCode: String,
    val senderNickname: String,
    val text: String,
    val createdAtMillis: Long = 0L,
) {
    companion object {
        fun fromCoupleMessage(message: CoupleMessage): BannerMessage {
            val timestampMillis = message.createdAt?.let { ts ->
                ts.seconds * 1_000L + ts.nanoseconds / 1_000_000L
            } ?: 0L
            return BannerMessage(
                id = message.id,
                roomCode = message.roomCode,
                senderNickname = message.senderNickname.ifBlank { "Pasangan" },
                text = message.text,
                createdAtMillis = timestampMillis,
            )
        }
    }
}

/**
 * Pure immutable state machine for the foreground in-app message banner.
 *
 * - Deduplicates by [CoupleMessage.id] via [seenMessageIds].
 * - Never stacks multiple banners: if several unseen partner messages arrive together or in quick
 *   succession, [activeMessage] updates to the latest one while marking intermediate messages seen.
 * - Suppresses showing new banners while [isChatVisible] is true while still marking their IDs seen.
 * - Auto-dismisses cleanly via [onAutoDismiss] only when the expiring ID matches [activeMessage].
 */
@Immutable
data class BannerState(
    val activeMessage: BannerMessage? = null,
    val seenMessageIds: Set<String> = emptySet(),
    val isInitialized: Boolean = false,
) {
    val isVisible: Boolean
        get() = activeMessage != null

    fun seedKnownMessages(messages: List<CoupleMessage>): BannerState {
        val nextSeen = appendSeenIds(seenMessageIds, messages)
        return copy(
            seenMessageIds = nextSeen,
            isInitialized = true,
        )
    }

    fun onMessagesReceived(
        messages: List<CoupleMessage>,
        currentUserId: String,
        isChatVisible: Boolean,
    ): BannerState {
        if (messages.isEmpty()) {
            return if (isChatVisible && activeMessage != null) {
                copy(activeMessage = null, isInitialized = true)
            } else if (!isInitialized) {
                copy(isInitialized = true)
            } else {
                this
            }
        }

        val unseenPartnerMessage = messages.lastOrNull { msg ->
            msg.id.isNotBlank() &&
                msg.id !in seenMessageIds &&
                msg.senderUid.isNotBlank() &&
                !msg.isFrom(currentUserId) &&
                msg.text.isNotBlank()
        }

        val nextSeen = appendSeenIds(seenMessageIds, messages)

        val nextActive = when {
            isChatVisible -> null
            unseenPartnerMessage != null -> BannerMessage.fromCoupleMessage(unseenPartnerMessage)
            else -> activeMessage
        }

        if (nextActive == activeMessage && nextSeen == seenMessageIds && isInitialized) {
            return this
        }

        return copy(
            activeMessage = nextActive,
            seenMessageIds = nextSeen,
            isInitialized = true,
        )
    }

    fun onIncomingMessage(
        message: CoupleMessage,
        currentUserId: String,
        isChatVisible: Boolean,
    ): BannerState = onMessagesReceived(
        messages = listOf(message),
        currentUserId = currentUserId,
        isChatVisible = isChatVisible,
    )

    fun dismiss(): BannerState =
        if (activeMessage == null) this else copy(activeMessage = null)

    fun onAutoDismiss(messageId: String): BannerState =
        if (activeMessage?.id == messageId) copy(activeMessage = null) else this

    fun reset(): BannerState = BannerState()

    private fun appendSeenIds(
        existing: Set<String>,
        messages: List<CoupleMessage>,
    ): Set<String> {
        val incomingIds = messages.asSequence()
            .map { it.id }
            .filter { it.isNotBlank() }
            .toList()
        if (incomingIds.isEmpty()) return existing
        val merged = LinkedHashSet<String>(existing.size + incomingIds.size).apply {
            addAll(existing)
            addAll(incomingIds)
        }
        return if (merged.size <= MAX_SEEN_IDS) {
            merged
        } else {
            merged.toList().takeLast(MAX_SEEN_IDS).toCollection(LinkedHashSet())
        }
    }

    companion object {
        const val AUTO_DISMISS_MILLIS = 4_500L
        const val MAX_SEEN_IDS = 500
    }
}

private const val PULSE_HALF_CYCLE_MILLIS = 260
private const val PULSE_TOTAL_MILLIS = PULSE_HALF_CYCLE_MILLIS * 4L

@Composable
fun InAppMessageBanner(
    state: BannerState,
    onDismiss: () -> Unit,
    onAutoDismiss: (String) -> Unit,
    onTap: (BannerMessage) -> Unit,
    modifier: Modifier = Modifier,
    animationsEnabledOverride: Boolean? = null,
    initialProgressFraction: Float = 1f,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val animationsEnabled = animationsEnabledOverride ?: remember(context, state.activeMessage?.id) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }

    val activeMessage = state.activeMessage
    var displayedMessage by remember { mutableStateOf(activeMessage) }
    if (activeMessage != null) {
        displayedMessage = activeMessage
    }

    LaunchedEffect(activeMessage?.id) {
        if (activeMessage != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val enterTransition = if (animationsEnabled) {
        slideInVertically(
            animationSpec = spring(
                dampingRatio = 0.6f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            initialOffsetY = { fullHeight -> -fullHeight },
        ) + fadeIn(animationSpec = tween(durationMillis = 220))
    } else {
        EnterTransition.None
    }

    val exitTransition = if (animationsEnabled) {
        slideOutVertically(
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            targetOffsetY = { fullHeight -> -fullHeight },
        ) + fadeOut(animationSpec = tween(durationMillis = 180))
    } else {
        ExitTransition.None
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = activeMessage != null,
            enter = enterTransition,
            exit = exitTransition,
        ) {
            val messageToRender = activeMessage ?: displayedMessage ?: return@AnimatedVisibility

            val progress = remember(messageToRender.id) {
                Animatable(initialProgressFraction.coerceIn(0f, 1f))
            }
            var isPulsing by remember(messageToRender.id) {
                mutableStateOf(animationsEnabled)
            }

            LaunchedEffect(messageToRender.id, animationsEnabled) {
                if (activeMessage == null) return@LaunchedEffect
                progress.snapTo(initialProgressFraction.coerceIn(0f, 1f))
                if (animationsEnabled) {
                    isPulsing = true
                    launch {
                        delay(PULSE_TOTAL_MILLIS)
                        isPulsing = false
                    }
                    progress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = BannerState.AUTO_DISMISS_MILLIS.toInt(),
                            easing = LinearEasing,
                        ),
                    )
                } else {
                    isPulsing = false
                    delay(BannerState.AUTO_DISMISS_MILLIS)
                    progress.snapTo(0f)
                }
                onAutoDismiss(messageToRender.id)
            }

            val iconScale = if (animationsEnabled && isPulsing) {
                val pulseTransition = rememberInfiniteTransition(label = "in_app_banner_icon_pulse")
                val animatedScale by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.24f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = PULSE_HALF_CYCLE_MILLIS,
                            easing = FastOutSlowInEasing,
                        ),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "in_app_banner_icon_scale",
                )
                animatedScale
            } else {
                1f
            }

            InAppMessageBannerCard(
                message = messageToRender,
                progressFraction = progress.value,
                iconScale = iconScale,
                animationsEnabled = animationsEnabled,
                onDismiss = onDismiss,
                onTap = { onTap(messageToRender) },
            )
        }
    }
}

@Composable
private fun InAppMessageBannerCard(
    message: BannerMessage,
    progressFraction: Float,
    iconScale: Float,
    animationsEnabled: Boolean,
    onDismiss: () -> Unit,
    onTap: () -> Unit,
) {
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 40.dp.toPx() } }
    val dragOffsetY = remember(message.id) { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()

    val senderName = message.senderNickname.ifBlank { "Pasangan" }
    val accessibilityAnnouncement = "Pesan baru dari $senderName: ${message.text}"

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 8.dp,
        tonalElevation = 4.dp,
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
            .clip(RoundedCornerShape(28.dp))
            .minimumInteractiveComponentSize()
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    val nextOffset = (dragOffsetY.value + delta).coerceAtMost(0f)
                    coroutineScope.launch {
                        dragOffsetY.snapTo(nextOffset)
                    }
                },
                onDragStopped = { velocity ->
                    if (dragOffsetY.value <= -dismissThresholdPx || velocity <= -500f) {
                        onDismiss()
                    } else {
                        coroutineScope.launch {
                            if (animationsEnabled) {
                                dragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.7f,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            } else {
                                dragOffsetY.snapTo(0f)
                            }
                        }
                    }
                },
            )
            .clickable(onClick = onTap)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = accessibilityAnnouncement
            }
            .testTag("in_app_message_banner"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .size(18.dp)
                            .scale(iconScale),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = senderName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("in_app_message_banner_sender"),
                    )
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("in_app_message_banner_text"),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    .testTag("in_app_message_banner_progress"),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
                )
            }
        }
    }
}

@Preview(showBackground = true, name = "In-App Message Banner")
@Composable
private fun InAppMessageBannerPreview() {
    TumbuhBerduaTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(bottom = 24.dp),
        ) {
            InAppMessageBanner(
                state = BannerState(
                    activeMessage = BannerMessage(
                        id = "preview_msg_1",
                        roomCode = "K7M9P2",
                        senderNickname = "Rani",
                        text = "Pagi sayang! Aku baru aja nyiram pohon kita nih 🌱☀️",
                    ),
                    isInitialized = true,
                ),
                onDismiss = {},
                onAutoDismiss = {},
                onTap = {},
                animationsEnabledOverride = false,
                initialProgressFraction = 0.68f,
            )
        }
    }
}
