package com.Tumbuhbersama.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.Room
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import java.time.LocalDate
import java.time.LocalTime

const val PARTNER_AWAKE_REMINDER_MESSAGE = "Pasanganmu sudah bangun, giliranmu! 💕"

/**
 * Resolves the notification message for a reminder slot, or returns null when
 * the reminder should be skipped because the user already woke up today.
 */
fun resolveReminderMessage(
    slot: ReminderSlot,
    room: Room?,
    uid: String,
    today: LocalDate = LocalDate.now(),
    now: LocalTime = LocalTime.now(),
): String? {
    val todayStr = today.toString()
    if (room?.memberOf(uid)?.lastWakeDate == todayStr) {
        return null
    }
    val partnerAwake = room?.partnerOf(uid)?.lastWakeDate == todayStr
    return if (partnerAwake && TreeConfig.isWithinWakeWindow(now)) {
        PARTNER_AWAKE_REMINDER_MESSAGE
    } else {
        slot.defaultMessage
    }
}

class ReminderCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!NotificationDispatcher.hasNotificationPermission(applicationContext)) {
            return Result.success()
        }
        if (FirebaseApp.getApps(applicationContext).isEmpty()) {
            return Result.success()
        }

        val slot = ReminderSlot.fromId(inputData.getString(KEY_SLOT_ID))
        val prefs = UserPreferencesRepository(applicationContext)
        val enabledSlots = prefs.getEnabledReminderSlotsOnce()
        if (slot !in enabledSlots) {
            return Result.success()
        }

        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            return Result.success()
        }

        val roomCode = prefs.getRoomCodeOnce(uid)
        val room = if (roomCode.isBlank()) {
            null
        } else {
            RoomRepository(applicationContext).getRoomOnce(roomCode)
        }

        val message = resolveReminderMessage(
            slot = slot,
            room = room,
            uid = uid,
        ) ?: return Result.success()

        NotificationDispatcher.showReminderNotification(
            context = applicationContext,
            title = "Tumbuh Berdua 🌱",
            body = message,
            notificationId = slot.requestCode,
        )
        return Result.success()
    }

    companion object {
        const val KEY_SLOT_ID = "slot_id"
    }
}
