package com.Tumbuhbersama

import android.app.NotificationManager
import android.os.Build
import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.notifications.ChatNotificationDecision
import com.Tumbuhbersama.notifications.DndModeStatus
import com.Tumbuhbersama.notifications.NotificationDiagnosticsSnapshot
import com.Tumbuhbersama.notifications.NotificationPermissionState
import com.Tumbuhbersama.notifications.ReminderSlot
import com.Tumbuhbersama.notifications.computeNextScheduledReminder
import com.Tumbuhbersama.notifications.evaluateChatNotificationDecision
import com.Tumbuhbersama.notifications.mapInterruptionFilter
import com.Tumbuhbersama.notifications.resolveNotificationPermissionState
import com.Tumbuhbersama.notifications.shouldNotify
import com.Tumbuhbersama.notifications.shouldOpenAppNotificationSettings
import com.google.firebase.Timestamp
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSystemUnitTest {

    private fun message(
        id: String = "m1",
        senderUid: String = "partner",
        text: String = "Selamat pagi!",
        epochSeconds: Long? = 1_700_000_100L,
    ): CoupleMessage = CoupleMessage(
        id = id,
        roomCode = "K7M9P2",
        senderUid = senderUid,
        senderNickname = "Rani",
        text = text,
        createdAt = epochSeconds?.let { Timestamp(it, 0) },
    )

    // --- shouldNotify ---

    @Test
    fun shouldNotify_returnsTrueOnlyForNewerPartnerMessageWhenChatHiddenAndEnabled() {
        val msg = message(epochSeconds = 2_000L)
        assertTrue(
            shouldNotify(
                message = msg,
                currentUid = "me",
                lastNotifiedAt = 1_999_999L,
                chatVisible = false,
                notificationsEnabled = true,
            ),
        )
    }

    @Test
    fun shouldNotify_ignoresOwnMessagesBlankTextAndNullTimestamp() {
        assertFalse(
            shouldNotify(
                message = message(senderUid = "me", epochSeconds = 2_000L),
                currentUid = "me",
                lastNotifiedAt = 0L,
                chatVisible = false,
                notificationsEnabled = true,
            ),
        )
        assertFalse(
            shouldNotify(
                message = message(text = "   ", epochSeconds = 2_000L),
                currentUid = "me",
                lastNotifiedAt = 0L,
                chatVisible = false,
                notificationsEnabled = true,
            ),
        )
        assertFalse(
            shouldNotify(
                message = message(epochSeconds = null),
                currentUid = "me",
                lastNotifiedAt = 0L,
                chatVisible = false,
                notificationsEnabled = true,
            ),
        )
    }

    @Test
    fun shouldNotify_ignoresMessagesAtOrBeforeLastNotifiedAtWhenChatVisibleOrNotifsDisabled() {
        val msg = message(epochSeconds = 2_000L)
        assertFalse(
            shouldNotify(
                message = msg,
                currentUid = "me",
                lastNotifiedAt = 2_000_000L,
                chatVisible = false,
                notificationsEnabled = true,
            ),
        )
        assertFalse(
            shouldNotify(
                message = msg,
                currentUid = "me",
                lastNotifiedAt = 1_000L,
                chatVisible = true,
                notificationsEnabled = true,
            ),
        )
        assertFalse(
            shouldNotify(
                message = msg,
                currentUid = "me",
                lastNotifiedAt = 1_000L,
                chatVisible = false,
                notificationsEnabled = false,
            ),
        )
    }

    @Test
    fun evaluateChatNotificationDecision_suppressesSystemNotifInForegroundWhileAdvancingCursor() {
        val unreadPartnerMsg = message(epochSeconds = 2_000L)

        // App in foreground, chat hidden -> do not post system notification, advance cursor
        assertEquals(
            ChatNotificationDecision.ADVANCE_CURSOR_SUPPRESS_FOREGROUND,
            evaluateChatNotificationDecision(
                messagesAscending = listOf(unreadPartnerMsg),
                currentUid = "me",
                lastNotifiedAt = 1_000L,
                chatVisible = false,
                appInForeground = true,
                notificationsEnabled = true,
            ),
        )

        // App in background, chat hidden, enabled -> post system notification
        assertEquals(
            ChatNotificationDecision.POST_NOTIFICATION,
            evaluateChatNotificationDecision(
                messagesAscending = listOf(unreadPartnerMsg),
                currentUid = "me",
                lastNotifiedAt = 1_000L,
                chatVisible = false,
                appInForeground = false,
                notificationsEnabled = true,
            ),
        )

        // Chat visible -> mark seen only
        assertEquals(
            ChatNotificationDecision.MARK_SEEN_ONLY,
            evaluateChatNotificationDecision(
                messagesAscending = listOf(unreadPartnerMsg),
                currentUid = "me",
                lastNotifiedAt = 1_000L,
                chatVisible = true,
                appInForeground = true,
                notificationsEnabled = true,
            ),
        )

        // Background worker after cursor already advanced -> skip
        assertEquals(
            ChatNotificationDecision.SKIP,
            evaluateChatNotificationDecision(
                messagesAscending = listOf(unreadPartnerMsg),
                currentUid = "me",
                lastNotifiedAt = 2_000_000L,
                chatVisible = false,
                appInForeground = false,
                notificationsEnabled = true,
            ),
        )

        // Background & notifications disabled -> skip
        assertEquals(
            ChatNotificationDecision.SKIP,
            evaluateChatNotificationDecision(
                messagesAscending = listOf(unreadPartnerMsg),
                currentUid = "me",
                lastNotifiedAt = 1_000L,
                chatVisible = false,
                appInForeground = false,
                notificationsEnabled = false,
            ),
        )
    }

    // --- NotificationPermissionState ---

    @Test
    fun resolveNotificationPermissionState_returnsGrantedBelowApi33OrWhenGranted() {
        assertEquals(
            NotificationPermissionState.Granted,
            resolveNotificationPermissionState(
                sdkInt = Build.VERSION_CODES.S_V2,
                hasPermission = false,
                hasAskedBefore = true,
                shouldShowRationale = false,
            ),
        )
        assertEquals(
            NotificationPermissionState.Granted,
            resolveNotificationPermissionState(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                hasPermission = true,
                hasAskedBefore = true,
                shouldShowRationale = false,
            ),
        )
    }

    @Test
    fun resolveNotificationPermissionState_distinguishesCanAskFromPermanentlyDenied() {
        // Never asked yet -> CanAsk
        assertEquals(
            NotificationPermissionState.CanAsk,
            resolveNotificationPermissionState(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                hasPermission = false,
                hasAskedBefore = false,
                shouldShowRationale = false,
            ),
        )
        // Asked once, user denied once -> rationale true -> CanAsk
        assertEquals(
            NotificationPermissionState.CanAsk,
            resolveNotificationPermissionState(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                hasPermission = false,
                hasAskedBefore = true,
                shouldShowRationale = true,
            ),
        )
        // Asked before, still denied, rationale false -> PermanentlyDenied
        assertEquals(
            NotificationPermissionState.PermanentlyDenied,
            resolveNotificationPermissionState(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                hasPermission = false,
                hasAskedBefore = true,
                shouldShowRationale = false,
            ),
        )
    }

    @Test
    fun shouldOpenAppNotificationSettings_trueForPermanentDenialOrDisabledAppNotifications() {
        assertTrue(
            shouldOpenAppNotificationSettings(
                permissionState = NotificationPermissionState.PermanentlyDenied,
                areNotificationsEnabled = true,
            ),
        )
        assertTrue(
            shouldOpenAppNotificationSettings(
                permissionState = NotificationPermissionState.Granted,
                areNotificationsEnabled = false,
            ),
        )
        assertFalse(
            shouldOpenAppNotificationSettings(
                permissionState = NotificationPermissionState.CanAsk,
                areNotificationsEnabled = true,
            ),
        )
    }

    // --- NotificationDiagnostics ---

    @Test
    fun computeNextScheduledReminder_picksEarliestUpcomingSlotAcrossDayBoundary() {
        val zone = ZoneId.of("Asia/Jakarta")
        // 07:30 -> 06:00 already passed today, 09:00 (MORNING_LATE) is next today
        val morningNow = ZonedDateTime.of(2026, 11, 29, 7, 30, 0, 0, zone)
        val slots = setOf(
            ReminderSlot.MORNING_MAIN,
            ReminderSlot.MORNING_LATE,
            ReminderSlot.EVENING,
        )
        val nextToday = computeNextScheduledReminder(slots, morningNow)
        assertEquals(ReminderSlot.MORNING_LATE, nextToday?.first)
        assertEquals(29, nextToday?.second?.dayOfMonth)
        assertEquals(9, nextToday?.second?.hour)

        // 19:00 -> all slots passed today, rolls over to tomorrow's 06:00
        val lateNow = ZonedDateTime.of(2026, 11, 29, 19, 0, 0, 0, zone)
        val nextTomorrow = computeNextScheduledReminder(slots, lateNow)
        assertEquals(ReminderSlot.MORNING_MAIN, nextTomorrow?.first)
        assertEquals(30, nextTomorrow?.second?.dayOfMonth)
        assertEquals(6, nextTomorrow?.second?.hour)

        assertNull(computeNextScheduledReminder(emptySet(), lateNow))
    }

    @Test
    fun dndAndChannelHelpers_reflectPriorityBypassAndImportanceCorrectly() {
        assertEquals(
            DndModeStatus.AllAllowed,
            mapInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL),
        )
        assertEquals(
            DndModeStatus.PriorityOnly,
            mapInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY),
        )
        assertEquals(
            DndModeStatus.AlarmsOnly,
            mapInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS),
        )
        assertEquals(
            DndModeStatus.TotalSilence,
            mapInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE),
        )

        val priorityNoBypass = NotificationDiagnosticsSnapshot(
            interruptionFilter = NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            chatChannelCanBypassDnd = false,
            reminderChannelImportance = NotificationManager.IMPORTANCE_HIGH,
            chatChannelImportance = NotificationManager.IMPORTANCE_NONE,
        )
        assertFalse(priorityNoBypass.isDndAllowingChat)
        assertTrue(priorityNoBypass.isReminderChannelEnabled)
        assertFalse(priorityNoBypass.isChatChannelEnabled)

        val priorityWithBypass = priorityNoBypass.copy(
            chatChannelCanBypassDnd = true,
            chatChannelImportance = NotificationManager.IMPORTANCE_HIGH,
        )
        assertTrue(priorityWithBypass.isDndAllowingChat)
        assertTrue(priorityWithBypass.isChatChannelEnabled)

        val totalSilenceWithBypass = priorityWithBypass.copy(
            interruptionFilter = NotificationManager.INTERRUPTION_FILTER_NONE,
        )
        assertFalse(totalSilenceWithBypass.isDndAllowingChat)
    }
}
