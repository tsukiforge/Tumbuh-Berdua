package com.Tumbuhbersama.notifications

import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import java.time.ZonedDateTime

enum class DndModeStatus {
    AllAllowed,
    PriorityOnly,
    AlarmsOnly,
    TotalSilence,
    Unknown,
}

fun mapInterruptionFilter(filter: Int): DndModeStatus = when (filter) {
    NotificationManager.INTERRUPTION_FILTER_ALL -> DndModeStatus.AllAllowed
    NotificationManager.INTERRUPTION_FILTER_PRIORITY -> DndModeStatus.PriorityOnly
    NotificationManager.INTERRUPTION_FILTER_ALARMS -> DndModeStatus.AlarmsOnly
    NotificationManager.INTERRUPTION_FILTER_NONE -> DndModeStatus.TotalSilence
    else -> DndModeStatus.Unknown
}

fun dndModeLabel(status: DndModeStatus): String = when (status) {
    DndModeStatus.AllAllowed -> "Normal (Jangan Ganggu nonaktif)"
    DndModeStatus.PriorityOnly -> "Jangan Ganggu · Mode Prioritas"
    DndModeStatus.AlarmsOnly -> "Jangan Ganggu · Khusus Alarm"
    DndModeStatus.TotalSilence -> "Jangan Ganggu · Hening Total"
    DndModeStatus.Unknown -> "Tidak diketahui"
}

/**
 * Computes the earliest upcoming trigger among [enabledSlots] relative to [now],
 * or null if no slots are enabled.
 */
fun computeNextScheduledReminder(
    enabledSlots: Set<ReminderSlot>,
    now: ZonedDateTime = ZonedDateTime.now(),
): Pair<ReminderSlot, ZonedDateTime>? {
    if (enabledSlots.isEmpty()) return null
    return enabledSlots
        .map { slot ->
            var target = now
                .withHour(slot.hour)
                .withMinute(slot.minute)
                .withSecond(0)
                .withNano(0)
            if (!target.isAfter(now)) {
                target = target.plusDays(1)
            }
            slot to target
        }
        .minByOrNull { (_, triggerTime) -> triggerTime.toInstant().toEpochMilli() }
}

data class NotificationDiagnosticsSnapshot(
    val permissionState: NotificationPermissionState = NotificationPermissionState.Granted,
    val appNotificationsEnabled: Boolean = true,
    val reminderChannelImportance: Int = NotificationManager.IMPORTANCE_HIGH,
    val chatChannelImportance: Int = NotificationManager.IMPORTANCE_HIGH,
    val chatChannelCanBypassDnd: Boolean = false,
    val interruptionFilter: Int = NotificationManager.INTERRUPTION_FILTER_ALL,
    val ignoringBatteryOptimizations: Boolean = false,
    val nextScheduledSlot: ReminderSlot? = null,
    val nextScheduledAtMillis: Long? = null,
    val lastWorkerRunAtMillis: Long = 0L,
    val lastWorkerDecision: String = "",
) {
    val isPermissionGranted: Boolean
        get() = permissionState == NotificationPermissionState.Granted

    val isReminderChannelEnabled: Boolean
        get() = reminderChannelImportance != NotificationManager.IMPORTANCE_NONE

    val isChatChannelEnabled: Boolean
        get() = chatChannelImportance != NotificationManager.IMPORTANCE_NONE

    val dndStatus: DndModeStatus
        get() = mapInterruptionFilter(interruptionFilter)

    val isDndAllowingChat: Boolean
        get() = when (dndStatus) {
            DndModeStatus.AllAllowed -> true
            DndModeStatus.PriorityOnly -> chatChannelCanBypassDnd
            DndModeStatus.AlarmsOnly, DndModeStatus.TotalSilence, DndModeStatus.Unknown -> false
        }
}

fun collectNotificationDiagnostics(
    context: Context,
    hasAskedPermission: Boolean,
    enabledSlots: Set<ReminderSlot>,
    lastWorkerRunAtMillis: Long,
    lastWorkerDecision: String,
    now: ZonedDateTime = ZonedDateTime.now(),
): NotificationDiagnosticsSnapshot {
    NotificationDispatcher.ensureNotificationChannel(context)

    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    val permissionState = computeNotificationPermissionState(context, hasAskedPermission)
    val appEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()

    val reminderChannel = notificationManager.getNotificationChannel(NotificationDispatcher.REMINDER_CHANNEL_ID)
    val chatChannel = notificationManager.getNotificationChannel(NotificationDispatcher.CHAT_CHANNEL_ID)

    val nextReminder = computeNextScheduledReminder(enabledSlots, now)

    return NotificationDiagnosticsSnapshot(
        permissionState = permissionState,
        appNotificationsEnabled = appEnabled,
        reminderChannelImportance = reminderChannel?.importance ?: NotificationManager.IMPORTANCE_NONE,
        chatChannelImportance = chatChannel?.importance ?: NotificationManager.IMPORTANCE_NONE,
        chatChannelCanBypassDnd = chatChannel?.canBypassDnd() ?: false,
        interruptionFilter = notificationManager.currentInterruptionFilter,
        ignoringBatteryOptimizations = runCatching {
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false),
        nextScheduledSlot = nextReminder?.first,
        nextScheduledAtMillis = nextReminder?.second?.toInstant()?.toEpochMilli(),
        lastWorkerRunAtMillis = lastWorkerRunAtMillis,
        lastWorkerDecision = lastWorkerDecision,
    )
}
