package com.Tumbuhbersama

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.notifications.AppForegroundTracker
import com.Tumbuhbersama.notifications.ChatNotificationManager
import com.Tumbuhbersama.notifications.ChatReplyReceiver
import com.Tumbuhbersama.notifications.NotificationDispatcher
import com.Tumbuhbersama.ui.chat.ChatVisibilityTracker
import com.Tumbuhbersama.ui.settings.SettingsViewModel
import com.Tumbuhbersama.widget.refreshWidgetNow
import com.google.firebase.Timestamp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationFixesRobolectricTest {

    private lateinit var app: Application
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        NotificationDispatcher.ensureNotificationChannel(app)
        ChatVisibilityTracker.reset()
    }

    @Test
    fun appForegroundTracker_reflectsStartedAndStoppedLifecycleTransitions() {
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        AppForegroundTracker.onStart(owner)
        assertTrue(AppForegroundTracker.isForeground.value)

        AppForegroundTracker.onStop(owner)
        assertFalse(AppForegroundTracker.isForeground.value)
    }

    @Test
    fun notifyIfNeeded_whenAppInForegroundAndChatHidden_advancesCursorWithoutPostingAndPreventsWorkerRepost() =
        runBlocking {
            val uid = "user_fg_test"
            val roomCode = "K7M9P2"
            val msg = CoupleMessage(
                id = "msg_1",
                roomCode = roomCode,
                senderUid = "partner_1",
                senderNickname = "Rani",
                text = "Halo dari foreground!",
                createdAt = Timestamp(1_700_000_500L, 0),
            )

            ChatNotificationManager.notifyIfNeeded(
                context = app,
                roomCode = roomCode,
                currentUid = uid,
                messagesAscending = listOf(msg),
                chatVisible = false,
                appInForeground = true,
            )

            val expectedId = ChatNotificationManager.chatNotificationId(roomCode)
            assertNull(notificationManager.activeNotifications.firstOrNull { it.id == expectedId })
            val savedCursor = UserPreferencesRepository(app).getLastChatNotifiedAtOnce(uid)
            assertEquals(1_700_000_500_000L, savedCursor)

            // Worker path runs later with appInForeground = false: cursor already advanced so no repost
            ChatNotificationManager.notifyIfNeeded(
                context = app,
                roomCode = roomCode,
                currentUid = uid,
                messagesAscending = listOf(msg),
                chatVisible = false,
                appInForeground = false,
            )
            assertNull(notificationManager.activeNotifications.firstOrNull { it.id == expectedId })
        }

    @Test
    fun refreshWidgetNow_whenAppInForeground_doesNotPostNotificationButAdvancesLastNotifiedAt() =
        runBlocking {
            val uid = "user_widget_fg_test"
            val roomCode = "K7M9P2"
            val msg = CoupleMessage(
                id = "msg_widget_fg",
                roomCode = roomCode,
                senderUid = "partner_1",
                senderNickname = "Rani",
                text = "Bangun yuk!",
                createdAt = Timestamp(1_700_000_800L, 0),
            )
            val owner = object : LifecycleOwner {
                val registry = LifecycleRegistry(this)
                override val lifecycle: Lifecycle get() = registry
            }
            AppForegroundTracker.onStart(owner)
            try {
                refreshWidgetNow(
                    context = app,
                    uidProvider = { uid },
                    roomCodeProvider = { roomCode },
                    recentMessagesDescProvider = { listOf(msg) },
                    widgetStateWriter = { _, _, _ -> },
                )

                val expectedId = ChatNotificationManager.chatNotificationId(roomCode)
                assertNull(notificationManager.activeNotifications.firstOrNull { it.id == expectedId })
                val savedCursor = UserPreferencesRepository(app).getLastChatNotifiedAtOnce(uid)
                assertEquals(1_700_000_800_000L, savedCursor)
            } finally {
                AppForegroundTracker.onStop(owner)
            }
        }

    @Test
    fun chatReplyReceiver_onUnconfiguredOrFailure_repostsSameIdWithRetryFailureLine() = runBlocking {
        val uid = "user_reply_fail"
        val roomCode = "K7M9P2"
        val partnerMsg = CoupleMessage(
            id = "msg_partner",
            roomCode = roomCode,
            senderUid = "partner_1",
            senderNickname = "Rani",
            text = "Sudah bangun?",
            createdAt = Timestamp(1_700_000_600L, 0),
        )

        ChatNotificationManager.notifyIfNeeded(
            context = app,
            roomCode = roomCode,
            currentUid = uid,
            messagesAscending = listOf(partnerMsg),
            chatVisible = false,
            appInForeground = false,
        )

        val expectedId = ChatNotificationManager.chatNotificationId(roomCode)
        assertNotNull(notificationManager.activeNotifications.firstOrNull { it.id == expectedId })

        val replyIntent = Intent(app, ChatReplyReceiver::class.java).apply {
            action = ChatNotificationManager.ACTION_OPEN_CHAT
            putExtra(ChatNotificationManager.EXTRA_REPLY_ROOM_CODE, roomCode)
            putExtra(ChatNotificationManager.EXTRA_PARTNER_NAME, "Rani")
            putExtra(ChatNotificationManager.EXTRA_PARTNER_UID, "partner_1")
        }
        val remoteBundle = Bundle().apply {
            putCharSequence(ChatNotificationManager.KEY_TEXT_REPLY, "Sudah sayang")
        }
        RemoteInput.addResultsToIntent(
            arrayOf(RemoteInput.Builder(ChatNotificationManager.KEY_TEXT_REPLY).build()),
            replyIntent,
            remoteBundle,
        )

        ChatReplyReceiver().onReceive(app, replyIntent)

        // Wait briefly for Dispatchers.IO coroutine inside receiver to repost failure notification
        var failureStyle: NotificationCompat.MessagingStyle? = null
        repeat(40) {
            val active = notificationManager.activeNotifications.firstOrNull { it.id == expectedId }
            val style = active?.notification?.let {
                NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it)
            }
            if (style?.messages?.any {
                    it.text?.toString() == ChatNotificationManager.INLINE_REPLY_FAILED_TEXT
                } == true
            ) {
                failureStyle = style
                return@repeat
            }
            Thread.sleep(50L)
        }

        val resolvedStyle = requireNotNull(failureStyle)
        assertTrue(
            resolvedStyle.messages.any { it.text?.toString() == "Sudah bangun?" },
        )
        assertEquals(
            ChatNotificationManager.INLINE_REPLY_FAILED_TEXT,
            resolvedStyle.messages.lastOrNull()?.text?.toString(),
        )
    }

    @Test
    fun accountDeletionCleanup_cancelsNotificationsRemovesShortcutAndResetsChatVisibility() = runBlocking {
        val uid = "user_delete_test"
        val roomCode = "K7M9P2"
        val partnerMsg = CoupleMessage(
            id = "msg_del",
            roomCode = roomCode,
            senderUid = "partner_1",
            senderNickname = "Rani",
            text = "Tes hapus akun",
            createdAt = Timestamp(1_700_000_700L, 0),
        )

        ChatNotificationManager.notifyIfNeeded(
            context = app,
            roomCode = roomCode,
            currentUid = uid,
            messagesAscending = listOf(partnerMsg),
            chatVisible = false,
            appInForeground = false,
        )
        assertTrue(NotificationDispatcher.sendTestNotifications(app))
        ChatVisibilityTracker.setChatVisible(true, roomCode)

        val chatId = ChatNotificationManager.chatNotificationId(roomCode)
        val shortcutId = ChatNotificationManager.chatShortcutId(roomCode)
        assertNotNull(notificationManager.activeNotifications.firstOrNull { it.id == chatId })
        assertNotNull(
            notificationManager.activeNotifications.firstOrNull {
                it.id == NotificationDispatcher.TEST_REMINDER_NOTIFICATION_ID
            },
        )
        assertNotNull(
            notificationManager.activeNotifications.firstOrNull {
                it.id == NotificationDispatcher.TEST_CHAT_NOTIFICATION_ID
            },
        )
        assertTrue(ShortcutManagerCompat.getDynamicShortcuts(app).any { it.id == shortcutId })
        assertTrue(ChatVisibilityTracker.isChatVisible.value)

        SettingsViewModel.clearAccountNotificationArtifacts(app, roomCode)

        assertNull(notificationManager.activeNotifications.firstOrNull { it.id == chatId })
        assertNull(
            notificationManager.activeNotifications.firstOrNull {
                it.id == NotificationDispatcher.TEST_REMINDER_NOTIFICATION_ID
            },
        )
        assertNull(
            notificationManager.activeNotifications.firstOrNull {
                it.id == NotificationDispatcher.TEST_CHAT_NOTIFICATION_ID
            },
        )
        assertFalse(ShortcutManagerCompat.getDynamicShortcuts(app).any { it.id == shortcutId })
        assertFalse(ChatVisibilityTracker.isChatVisible.value)
        assertNull(ChatVisibilityTracker.visibleRoomCode.value)
    }

    @Test
    fun mainActivity_extractChatRoomCode_acceptsOnlyValidRoomFormat() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).get()

        fun intentWith(code: String?) = Intent().apply {
            if (code != null) putExtra(ChatNotificationManager.EXTRA_OPEN_CHAT_ROOM_CODE, code)
        }

        assertEquals("K7M9P2", activity.extractChatRoomCode(intentWith("K7M9P2")))
        assertEquals("A2B3C4", activity.extractChatRoomCode(intentWith(" a2b3c4 ")))

        assertNull(activity.extractChatRoomCode(null))
        assertNull(activity.extractChatRoomCode(intentWith("")))
        assertNull(activity.extractChatRoomCode(intentWith("ABC")))
        assertNull(activity.extractChatRoomCode(intentWith("K7M9P29")))
        // Disallowed ambiguous chars I, O, 0, 1
        assertNull(activity.extractChatRoomCode(intentWith("I7M9P2")))
        assertNull(activity.extractChatRoomCode(intentWith("O7M9P2")))
        assertNull(activity.extractChatRoomCode(intentWith("07M9P2")))
        assertNull(activity.extractChatRoomCode(intentWith("17M9P2")))
        assertNull(activity.extractChatRoomCode(intentWith("../bad")))
    }
}
