package com.Tumbuhbersama.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.Tumbuhbersama.MainActivity
import com.Tumbuhbersama.R

/**
 * FCM-ready payload contract.
 * When adding FirebaseMessagingService later, map RemoteMessage.data into PushPayload
 * and pass it directly to NotificationDispatcher.dispatchRemoteReminder(...).
 */
data class PushPayload(
    val title: String,
    val body: String,
    val roomCode: String? = null,
    val notificationId: Int = DEFAULT_NOTIFICATION_ID,
) {
    companion object {
        const val DEFAULT_NOTIFICATION_ID = 2001
    }
}

/**
 * Extension point for future FCM integration without coupling UI/ViewModels to Messaging SDK.
 */
interface PushMessagingBridge {
    fun onNewFcmToken(token: String)
    fun onRemotePushReceived(context: Context, payload: PushPayload)
}

object NotificationDispatcher : PushMessagingBridge {

    const val LEGACY_CHANNEL_ID = "tumbuh_berdua_reminders"
    const val REMINDER_CHANNEL_ID = "tumbuh_reminders_v2"
    const val CHAT_CHANNEL_ID = "tumbuh_chat_v1"
    const val CHANNEL_ID = REMINDER_CHANNEL_ID

    private const val REMINDER_CHANNEL_NAME = "Pengingat Pohon Harian"
    private const val REMINDER_CHANNEL_DESC = "Pengingat lembut untuk menyiram pohon bersama pasangan"

    private const val CHAT_CHANNEL_NAME = "Pesan Pasangan"
    private const val CHAT_CHANNEL_DESC = "Notifikasi pesan baru dari pasangan di ruang obrolan"

    const val TEST_REMINDER_NOTIFICATION_ID = 9001
    const val TEST_CHAT_NOTIFICATION_ID = 9002

    fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Remove legacy IMPORTANCE_DEFAULT channel because Android ignores importance edits after creation.
        if (manager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        }

        if (manager.getNotificationChannel(REMINDER_CHANNEL_ID) == null) {
            val reminderChannel = NotificationChannel(
                REMINDER_CHANNEL_ID,
                REMINDER_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = REMINDER_CHANNEL_DESC
                enableVibration(true)
            }
            manager.createNotificationChannel(reminderChannel)
        }

        if (manager.getNotificationChannel(CHAT_CHANNEL_ID) == null) {
            val chatChannel = NotificationChannel(
                CHAT_CHANNEL_ID,
                CHAT_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = CHAT_CHANNEL_DESC
                enableVibration(true)
                enableLights(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(chatChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areNotificationsEnabled(context: Context): Boolean {
        return hasNotificationPermission(context) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun sageAccentColor(context: Context): Int = ContextCompat.getColor(context, R.color.sage_deep)

    fun showReminderNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = PushPayload.DEFAULT_NOTIFICATION_ID,
    ) {
        if (!areNotificationsEnabled(context)) return
        ensureNotificationChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tree)
            .setColor(sageAccentColor(context))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    /**
     * Posts one test notification on each active channel ([REMINDER_CHANNEL_ID] and [CHAT_CHANNEL_ID]).
     * Returns false when permission or system app notifications are disabled.
     */
    fun sendTestNotifications(context: Context): Boolean {
        ensureNotificationChannel(context)
        if (!areNotificationsEnabled(context)) return false

        val accent = sageAccentColor(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val reminderPendingIntent = PendingIntent.getActivity(
            context,
            TEST_REMINDER_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val chatPendingIntent = PendingIntent.getActivity(
            context,
            TEST_CHAT_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val reminderTest = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tree)
            .setColor(accent)
            .setContentTitle("Tes Pengingat Pohon 🌱")
            .setContentText("Saluran Pengingat Pohon Harian aktif dan siap menyapamu.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(reminderPendingIntent)
            .build()

        val chatTest = NotificationCompat.Builder(context, CHAT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tree)
            .setColor(accent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentTitle("Tes Pesan Pasangan 💕")
            .setContentText("Saluran Pesan Pasangan aktif untuk notifikasi obrolan baru.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(chatPendingIntent)
            .build()

        val managerCompat = NotificationManagerCompat.from(context)
        managerCompat.notify(TEST_REMINDER_NOTIFICATION_ID, reminderTest)
        managerCompat.notify(TEST_CHAT_NOTIFICATION_ID, chatTest)
        return true
    }

    fun cancelTestNotifications(context: Context) {
        val managerCompat = NotificationManagerCompat.from(context.applicationContext)
        managerCompat.cancel(TEST_REMINDER_NOTIFICATION_ID)
        managerCompat.cancel(TEST_CHAT_NOTIFICATION_ID)
    }

    override fun onNewFcmToken(token: String) {
        // Hook for future FCM token registration to Firestore when FCM is added.
    }

    override fun onRemotePushReceived(context: Context, payload: PushPayload) {
        showReminderNotification(
            context = context,
            title = payload.title,
            body = payload.body,
            notificationId = payload.notificationId,
        )
    }
}
