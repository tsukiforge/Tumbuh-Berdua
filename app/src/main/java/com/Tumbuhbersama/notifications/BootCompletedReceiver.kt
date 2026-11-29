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
        if (action !in SUPPORTED_ACTIONS) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                syncSavedReminders(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"

        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            ACTION_QUICKBOOT_POWERON,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
        )

        suspend fun syncSavedReminders(appContext: Context) {
            NotificationDispatcher.ensureNotificationChannel(appContext)
            val prefs = UserPreferencesRepository(appContext)
            val enabledSlots = prefs.getEnabledReminderSlotsOnce()
            ReminderScheduler(appContext).syncEnabledSlots(enabledSlots)
        }
    }
}
