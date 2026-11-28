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

    const val CHANNEL_ID = "tumbuh_berdua_reminders"
    private const val CHANNEL_NAME = "Pengingat Pohon Harian"
    private const val CHANNEL_DESC = "Pengingat lembut untuk menyiram pohon bersama pasangan"

    fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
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

    fun showReminderNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = PushPayload.DEFAULT_NOTIFICATION_ID,
    ) {
        if (!hasNotificationPermission(context)) return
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

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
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
