package com.Tumbuhbersama

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.Tumbuhbersama.notifications.NotificationDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationChannelRobolectricTest {

    @Test
    fun ensureNotificationChannel_createsV2AndChatChannelsAndDeletesLegacyChannel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Simulate an older install that still had the legacy DEFAULT channel
        val legacyChannel = NotificationChannel(
            NotificationDispatcher.LEGACY_CHANNEL_ID,
            "Pengingat Pohon",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(legacyChannel)
        assertNotNull(manager.getNotificationChannel(NotificationDispatcher.LEGACY_CHANNEL_ID))

        // First call creates new channels and removes legacy channel
        NotificationDispatcher.ensureNotificationChannel(context)
        // Second call remains idempotent
        NotificationDispatcher.ensureNotificationChannel(context)

        assertNull(manager.getNotificationChannel(NotificationDispatcher.LEGACY_CHANNEL_ID))

        val reminderChannel = manager.getNotificationChannel(NotificationDispatcher.REMINDER_CHANNEL_ID)
        assertNotNull(reminderChannel)
        assertEquals("Pengingat Pohon Harian", reminderChannel?.name?.toString())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, reminderChannel?.importance)

        val chatChannel = manager.getNotificationChannel(NotificationDispatcher.CHAT_CHANNEL_ID)
        assertNotNull(chatChannel)
        assertEquals("Pesan Pasangan", chatChannel?.name?.toString())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, chatChannel?.importance)
        assertTrue(chatChannel?.shouldVibrate() == true)
        assertTrue(chatChannel?.shouldShowLights() == true)
        assertTrue(chatChannel?.canShowBadge() == true)
    }
}
