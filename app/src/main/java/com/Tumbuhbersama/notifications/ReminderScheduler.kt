package com.Tumbuhbersama.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.ZonedDateTime

class ReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleSlot(slot: ReminderSlot, forceNextDay: Boolean = false) {
        val pendingIntent = buildPendingIntent(slot)
        val now = ZonedDateTime.now()
        var target = now
            .withHour(slot.hour)
            .withMinute(slot.minute)
            .withSecond(0)
            .withNano(0)
        if (forceNextDay || !target.isAfter(now)) {
            target = target.plusDays(1)
        }
        val triggerAtMillis = target.toInstant().toEpochMilli()

        // Inexact idle-allowed alarm: avoids needing SCHEDULE_EXACT_ALARM permission
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent,
        )
    }

    fun cancelSlot(slot: ReminderSlot) {
        alarmManager.cancel(buildPendingIntent(slot))
    }

    fun syncEnabledSlots(enabledSlots: Set<ReminderSlot>) {
        ReminderSlot.entries.forEach { slot ->
            if (slot in enabledSlots) {
                scheduleSlot(slot, forceNextDay = false)
            } else {
                cancelSlot(slot)
            }
        }
    }

    private fun buildPendingIntent(slot: ReminderSlot): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_REMINDER
            putExtra(EXTRA_SLOT_ID, slot.id)
        }
        return PendingIntent.getBroadcast(
            context,
            slot.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_TRIGGER_REMINDER = "com.Tumbuhbersama.notifications.ACTION_TRIGGER_REMINDER"
        const val EXTRA_SLOT_ID = "extra_slot_id"
    }
}
