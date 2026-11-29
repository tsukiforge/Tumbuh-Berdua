package com.Tumbuhbersama.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.PreferencesGlanceStateDefinition
import androidx.glance.appwidget.state.updateAppWidgetState
import com.Tumbuhbersama.data.model.CoupleMessage
import com.google.firebase.Timestamp
import java.time.Duration
import java.time.Instant

/** The three values rendered by CoupleMessageWidget. */
data class WidgetMessageState(
    val sender: String,
    val message: String,
    val time: String,
) {
    companion object {
        const val DEFAULT_SENDER = "Pasangan"
        const val DEFAULT_MESSAGE = "Sapa pasanganmu di Tumbuh Berdua! 🌱"
        const val DEFAULT_TIME = "baru saja"
        private const val MAX_MESSAGE_LENGTH = 120

        fun fromMessages(
            messages: List<CoupleMessage>,
            currentUid: String,
            now: Instant = Instant.now(),
        ): WidgetMessageState {
            val latestPartnerMessage = messages
                .asSequence()
                .filter { it.senderUid != currentUid }
                .maxWithOrNull(compareBy<CoupleMessage> { message ->
                    message.createdAt?.toInstant() ?: Instant.MIN
                })
                ?: return WidgetMessageState(DEFAULT_SENDER, DEFAULT_MESSAGE, DEFAULT_TIME)

            val sender = latestPartnerMessage.senderNickname.trim()
                .ifBlank { DEFAULT_SENDER }
            val message = latestPartnerMessage.text.trim()
                .take(MAX_MESSAGE_LENGTH)
                .ifBlank { DEFAULT_MESSAGE }
            val time = latestPartnerMessage.createdAt?.toInstant()?.let { createdAt ->
                relativeTime(createdAt, now)
            } ?: DEFAULT_TIME
            return WidgetMessageState(sender, message, time)
        }

        private fun relativeTime(createdAt: Instant, now: Instant): String {
            val seconds = Duration.between(createdAt, now).seconds.coerceAtLeast(0)
            return when {
                seconds < 60 -> "baru saja"
                seconds < 60 * 60 -> "${seconds / 60} menit lalu"
                seconds < 24 * 60 * 60 -> "${seconds / (60 * 60)} jam lalu"
                seconds < 2 * 24 * 60 * 60 -> "kemarin"
                seconds < 30 * 24 * 60 * 60 -> "${seconds / (24 * 60 * 60)} hari lalu"
                seconds < 365 * 24 * 60 * 60 -> "${seconds / (30 * 24 * 60 * 60)} bulan lalu"
                else -> "${seconds / (365 * 24 * 60 * 60)} tahun lalu"
            }
        }
    }
}

private fun Timestamp.toInstant(): Instant = Instant.ofEpochSecond(seconds, nanoseconds.toLong())

/** Writes the mapped state to every currently installed CoupleMessageWidget. */
suspend fun writeWidgetMessageState(
    context: Context,
    messages: List<CoupleMessage>,
    currentUid: String,
) {
    val state = WidgetMessageState.fromMessages(messages, currentUid)
    val manager = GlanceAppWidgetManager(context)
    val glanceIds: List<GlanceId> = manager.getGlanceIds(CoupleMessageWidget::class.java)
    glanceIds.forEach { glanceId ->
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs[CoupleMessageWidget.PreferencesKeys.LATEST_SENDER] = state.sender
            prefs[CoupleMessageWidget.PreferencesKeys.LATEST_MESSAGE] = state.message
            prefs[CoupleMessageWidget.PreferencesKeys.LATEST_TIME] = state.time
        }
        CoupleMessageWidget().update(context, glanceId)
    }
}
