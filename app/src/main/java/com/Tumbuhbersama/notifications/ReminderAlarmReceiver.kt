package com.Tumbuhbersama.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slotId = intent.getStringExtra(ReminderScheduler.EXTRA_SLOT_ID)
        val slot = ReminderSlot.fromId(slotId)

        // Immediately schedule tomorrow's occurrence for this slot
        ReminderScheduler(context.applicationContext).scheduleSlot(slot, forceNextDay = true)

        val inputData = Data.Builder()
            .putString(ReminderCheckWorker.KEY_SLOT_ID, slot.id)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<ReminderCheckWorker>()
            .setInputData(inputData)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            "reminder_check_${slot.id}",
            ExistingWorkPolicy.REPLACE,
            workRequest,
        )
    }
}
