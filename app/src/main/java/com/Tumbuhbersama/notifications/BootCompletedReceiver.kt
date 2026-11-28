package com.Tumbuhbersama.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.Tumbuhbersama.data.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != "android.intent.action.QUICKBOOT_POWERON") {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotificationDispatcher.ensureNotificationChannel(appContext)
                val prefs = UserPreferencesRepository(appContext)
                val enabledSlots = prefs.getEnabledReminderSlotsOnce()
                ReminderScheduler(appContext).syncEnabledSlots(enabledSlots)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
