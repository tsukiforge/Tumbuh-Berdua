package com.Tumbuhbersama.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.Tumbuhbersama.MainActivity
import com.Tumbuhbersama.R
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.CoupleMessage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun CoupleMessage.createdAtMillis(): Long {
    val ts = createdAt ?: return 0L
    return ts.seconds * 1_000L + ts.nanoseconds / 1_000_000L
}

/**
 * Pure filter deciding whether an incoming [message] should produce a system chat notification.
 * Only partner messages newer than [lastNotifiedAt] qualify, and never while [chatVisible] is true.
 */
fun shouldNotify(
    message: CoupleMessage,
    currentUid: String,
    lastNotifiedAt: Long,
    chatVisible: Boolean,
    notificationsEnabled: Boolean,
): Boolean {
    if (!notificationsEnabled || chatVisible || currentUid.isBlank()) return false
    if (message.senderUid.isBlank() || message.senderUid == currentUid) return false
    if (message.text.isBlank()) return false
    return message.createdAtMillis() > lastNotifiedAt
}

internal enum class ChatNotificationDecision {
    SKIP,
    MARK_SEEN_ONLY,
    ADVANCE_CURSOR_SUPPRESS_FOREGROUND,
    POST_NOTIFICATION,
}

internal fun evaluateChatNotificationDecision(
    messagesAscending: List<CoupleMessage>,
    currentUid: String,
    lastNotifiedAt: Long,
    chatVisible: Boolean,
    appInForeground: Boolean,
    notificationsEnabled: Boolean,
): ChatNotificationDecision {
    if (currentUid.isBlank()) return ChatNotificationDecision.SKIP
    if (chatVisible) return ChatNotificationDecision.MARK_SEEN_ONLY

    val hasQualifyingMessage = messagesAscending.any { msg ->
        shouldNotify(
            message = msg,
            currentUid = currentUid,
            lastNotifiedAt = lastNotifiedAt,
            chatVisible = false,
            notificationsEnabled = true,
        ) && (lastNotifiedAt > 0L || msg.isUnreadFor(currentUid))
    }
    if (!hasQualifyingMessage) return ChatNotificationDecision.SKIP

    return when {
        appInForeground -> ChatNotificationDecision.ADVANCE_CURSOR_SUPPRESS_FOREGROUND
        notificationsEnabled -> ChatNotificationDecision.POST_NOTIFICATION
        else -> ChatNotificationDecision.SKIP
    }
}

object ChatNotificationManager {

    const val ACTION_OPEN_CHAT = "com.Tumbuhbersama.notifications.ACTION_OPEN_CHAT"
    const val EXTRA_OPEN_CHAT_ROOM_CODE = "extra_open_chat_room_code"
    const val EXTRA_REPLY_ROOM_CODE = "extra_reply_room_code"
    const val EXTRA_PARTNER_NAME = "extra_partner_name"
    const val EXTRA_PARTNER_UID = "extra_partner_uid"
    const val KEY_TEXT_REPLY = "key_text_reply"
    const val INLINE_REPLY_FAILED_TEXT = "Gagal terkirim, buka app untuk mencoba lagi"

    private const val MAX_DISPLAYED_PARTNER_MESSAGES = 5
    private const val CHAT_NOTIFICATION_BASE_ID = 3000

    private val notifyMutex = Mutex()

    fun chatShortcutId(roomCode: String): String = "chat_${roomCode.trim().uppercase()}"

    fun chatNotificationId(roomCode: String): Int =
        CHAT_NOTIFICATION_BASE_ID + (roomCode.trim().uppercase().hashCode() and 0x0FFF)

    fun cancelChatNotification(context: Context, roomCode: String) {
        if (roomCode.isBlank()) return
        NotificationManagerCompat.from(context.applicationContext)
            .cancel(chatNotificationId(roomCode))
    }

    fun removeConversationShortcut(context: Context, roomCode: String) {
        val normalizedRoomCode = roomCode.trim().uppercase()
        if (normalizedRoomCode.isBlank()) return
        val appContext = context.applicationContext
        val shortcutIds = listOf(chatShortcutId(normalizedRoomCode))
        runCatching { ShortcutManagerCompat.removeDynamicShortcuts(appContext, shortcutIds) }
        runCatching { ShortcutManagerCompat.removeLongLivedShortcuts(appContext, shortcutIds) }
    }

    suspend fun markChatSeenUpTo(
        context: Context,
        currentUid: String,
        roomCode: String,
        messagesAscending: List<CoupleMessage>,
    ) {
        notifyMutex.withLock {
            cancelChatNotification(context, roomCode)
            val latestMillis = messagesAscending.maxOfOrNull { it.createdAtMillis() } ?: 0L
            if (latestMillis > 0L) {
                UserPreferencesRepository(context.applicationContext)
                    .saveLastChatNotifiedAt(currentUid, latestMillis)
            }
        }
    }

    /**
     * Evaluates [messagesAscending] (oldest -> newest), updates the shared per-uid `lastNotifiedAt`
     * cursor in [UserPreferencesRepository], and posts a MessagingStyle conversation notification
     * when at least one new partner message qualifies and the app is not already in the foreground
     * (where the in-app banner handles notification).
     */
    suspend fun notifyIfNeeded(
        context: Context,
        roomCode: String,
        currentUid: String,
        messagesAscending: List<CoupleMessage>,
        chatVisible: Boolean,
        appInForeground: Boolean = false,
    ) {
        val normalizedRoomCode = roomCode.trim().uppercase()
        if (normalizedRoomCode.isBlank() || currentUid.isBlank()) return

        val appContext = context.applicationContext
        notifyMutex.withLock {
            NotificationDispatcher.ensureNotificationChannel(appContext)
            val prefs = UserPreferencesRepository(appContext)
            val notificationsEnabled = NotificationDispatcher.areNotificationsEnabled(appContext)
            val lastNotifiedAt = prefs.getLastChatNotifiedAtOnce(currentUid)

            when (
                evaluateChatNotificationDecision(
                    messagesAscending = messagesAscending,
                    currentUid = currentUid,
                    lastNotifiedAt = lastNotifiedAt,
                    chatVisible = chatVisible,
                    appInForeground = appInForeground,
                    notificationsEnabled = notificationsEnabled,
                )
            ) {
                ChatNotificationDecision.SKIP -> return
                ChatNotificationDecision.MARK_SEEN_ONLY -> {
                    cancelChatNotification(appContext, normalizedRoomCode)
                    val latestMillis = messagesAscending.maxOfOrNull { it.createdAtMillis() } ?: 0L
                    if (latestMillis > 0L) {
                        prefs.saveLastChatNotifiedAt(currentUid, latestMillis)
                    }
                    return
                }
                ChatNotificationDecision.ADVANCE_CURSOR_SUPPRESS_FOREGROUND -> {
                    val qualifying = messagesAscending.filter { msg ->
                        shouldNotify(
                            message = msg,
                            currentUid = currentUid,
                            lastNotifiedAt = lastNotifiedAt,
                            chatVisible = false,
                            notificationsEnabled = true,
                        ) && (lastNotifiedAt > 0L || msg.isUnreadFor(currentUid))
                    }
                    val latestNewMillis = qualifying.maxOfOrNull { it.createdAtMillis() } ?: 0L
                    if (latestNewMillis > 0L) {
                        prefs.saveLastChatNotifiedAt(currentUid, latestNewMillis)
                    }
                    return
                }
                ChatNotificationDecision.POST_NOTIFICATION -> Unit
            }

            val qualifying = messagesAscending.filter { msg ->
                shouldNotify(
                    message = msg,
                    currentUid = currentUid,
                    lastNotifiedAt = lastNotifiedAt,
                    chatVisible = false,
                    notificationsEnabled = notificationsEnabled,
                ) && (lastNotifiedAt > 0L || msg.isUnreadFor(currentUid))
            }

            if (qualifying.isEmpty()) return

            val latestNewMillis = qualifying.maxOf { it.createdAtMillis() }
            if (latestNewMillis > 0L) {
                prefs.saveLastChatNotifiedAt(currentUid, latestNewMillis)
            }

            val partnerMessages = messagesAscending
                .filter { msg ->
                    msg.senderUid.isNotBlank() &&
                        msg.senderUid != currentUid &&
                        msg.text.isNotBlank() &&
                        (msg.isUnreadFor(currentUid) || msg.createdAtMillis() > lastNotifiedAt)
                }
                .ifEmpty { qualifying }
                .takeLast(MAX_DISPLAYED_PARTNER_MESSAGES)

            val latestMessage = partnerMessages.last()
            val partnerName = latestMessage.senderNickname.ifBlank { "Pasangan" }
            val partnerUid = latestMessage.senderUid
            val myNickname = prefs.getNicknameOnce(currentUid).ifBlank { "Kamu" }

            showPartnerMessagingNotification(
                context = appContext,
                roomCode = normalizedRoomCode,
                currentUid = currentUid,
                myNickname = myNickname,
                partnerUid = partnerUid,
                partnerName = partnerName,
                partnerMessages = partnerMessages,
                onlyAlertOnce = false,
            )
        }
    }

    suspend fun onInlineReplySent(
        context: Context,
        roomCode: String,
        currentUid: String,
        myNickname: String,
        partnerUid: String,
        partnerName: String,
        replyText: String,
    ) {
        val appContext = context.applicationContext
        val normalizedRoomCode = roomCode.trim().uppercase()
        if (normalizedRoomCode.isBlank()) return

        notifyMutex.withLock {
            NotificationDispatcher.ensureNotificationChannel(appContext)
            if (!NotificationDispatcher.areNotificationsEnabled(appContext)) return
            val prefs = UserPreferencesRepository(appContext)
            val nowMillis = System.currentTimeMillis()
            prefs.saveLastChatNotifiedAt(currentUid, nowMillis)

            val mePerson = Person.Builder()
                .setName(myNickname.ifBlank { "Kamu" })
                .setKey(currentUid.ifBlank { "me" })
                .build()

            val partnerPerson = Person.Builder()
                .setName(partnerName.ifBlank { "Pasangan" })
                .setKey(partnerUid.ifBlank { "partner_$normalizedRoomCode" })
                .setImportant(true)
                .build()

            val shortcutId = publishConversationShortcut(
                context = appContext,
                roomCode = normalizedRoomCode,
                partnerName = partnerName.ifBlank { "Pasangan" },
                partnerPerson = partnerPerson,
            )

            val style = NotificationCompat.MessagingStyle(mePerson)
                .setGroupConversation(false)
                .addMessage(replyText, nowMillis, mePerson)

            val notificationId = chatNotificationId(normalizedRoomCode)
            val notification = buildChatNotificationBuilder(
                context = appContext,
                roomCode = normalizedRoomCode,
                partnerUid = partnerUid,
                partnerName = partnerName,
                shortcutId = shortcutId,
                style = style,
                onlyAlertOnce = true,
            )
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
        }
    }

    /**
     * Always ends the RemoteInput "sending" state on failure by reposting the notification with
     * the same [chatNotificationId] and an added MessagingStyle failure status line.
     */
    suspend fun onInlineReplyFailed(
        context: Context,
        roomCode: String,
        currentUid: String,
        myNickname: String,
        partnerUid: String,
        partnerName: String,
    ) {
        val appContext = context.applicationContext
        val normalizedRoomCode = roomCode.trim().uppercase()
        if (normalizedRoomCode.isBlank()) return

        notifyMutex.withLock {
            NotificationDispatcher.ensureNotificationChannel(appContext)
            if (!NotificationDispatcher.areNotificationsEnabled(appContext)) return
            val nowMillis = System.currentTimeMillis()
            val notificationId = chatNotificationId(normalizedRoomCode)

            val mePerson = Person.Builder()
                .setName(myNickname.ifBlank { "Kamu" })
                .setKey(currentUid.ifBlank { "me" })
                .build()

            val partnerPerson = Person.Builder()
                .setName(partnerName.ifBlank { "Pasangan" })
                .setKey(partnerUid.ifBlank { "partner_$normalizedRoomCode" })
                .setImportant(true)
                .build()

            val shortcutId = publishConversationShortcut(
                context = appContext,
                roomCode = normalizedRoomCode,
                partnerName = partnerName.ifBlank { "Pasangan" },
                partnerPerson = partnerPerson,
            )

            val systemManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existingNotification = runCatching {
                systemManager.activeNotifications.firstOrNull { it.id == notificationId }?.notification
            }.getOrNull()
            val existingStyle = existingNotification?.let {
                NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it)
            }

            val styleUser = existingStyle?.user ?: mePerson
            val style = NotificationCompat.MessagingStyle(styleUser)
                .setGroupConversation(false)

            existingStyle?.messages
                ?.filter { it.text?.toString() != INLINE_REPLY_FAILED_TEXT }
                ?.takeLast(MAX_DISPLAYED_PARTNER_MESSAGES)
                ?.forEach { msg ->
                    style.addMessage(msg.text ?: "", msg.timestamp, msg.person)
                }

            style.addMessage(INLINE_REPLY_FAILED_TEXT, nowMillis, styleUser)

            val notification = buildChatNotificationBuilder(
                context = appContext,
                roomCode = normalizedRoomCode,
                partnerUid = partnerUid,
                partnerName = partnerName,
                shortcutId = shortcutId,
                style = style,
                onlyAlertOnce = true,
            )
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
        }
    }

    private fun showPartnerMessagingNotification(
        context: Context,
        roomCode: String,
        currentUid: String,
        myNickname: String,
        partnerUid: String,
        partnerName: String,
        partnerMessages: List<CoupleMessage>,
        onlyAlertOnce: Boolean,
    ) {
        val mePerson = Person.Builder()
            .setName(myNickname.ifBlank { "Kamu" })
            .setKey(currentUid)
            .build()

        val partnerPerson = Person.Builder()
            .setName(partnerName)
            .setKey(partnerUid)
            .setImportant(true)
            .build()

        val shortcutId = publishConversationShortcut(
            context = context,
            roomCode = roomCode,
            partnerName = partnerName,
            partnerPerson = partnerPerson,
        )

        val style = NotificationCompat.MessagingStyle(mePerson)
            .setGroupConversation(false)

        partnerMessages.forEach { msg ->
            val ts = msg.createdAtMillis().takeIf { it > 0L } ?: System.currentTimeMillis()
            style.addMessage(msg.text, ts, partnerPerson)
        }

        val notification = buildChatNotificationBuilder(
            context = context,
            roomCode = roomCode,
            partnerUid = partnerUid,
            partnerName = partnerName,
            shortcutId = shortcutId,
            style = style,
            onlyAlertOnce = onlyAlertOnce,
        ).build()

        NotificationManagerCompat.from(context).notify(chatNotificationId(roomCode), notification)
    }

    private fun buildChatNotificationBuilder(
        context: Context,
        roomCode: String,
        partnerUid: String,
        partnerName: String,
        shortcutId: String,
        style: NotificationCompat.MessagingStyle,
        onlyAlertOnce: Boolean,
    ): NotificationCompat.Builder {
        val notificationId = chatNotificationId(roomCode)
        val openChatIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CHAT
            putExtra(EXTRA_OPEN_CHAT_ROOM_CODE, roomCode)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openChatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Balas pesan...")
            .build()

        val replyIntent = Intent(context, ChatReplyReceiver::class.java).apply {
            action = ACTION_OPEN_CHAT
            putExtra(EXTRA_REPLY_ROOM_CODE, roomCode)
            putExtra(EXTRA_PARTNER_NAME, partnerName)
            putExtra(EXTRA_PARTNER_UID, partnerUid)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 10_000,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )

        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_stat_tree,
            "Balas",
            replyPendingIntent,
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        return NotificationCompat.Builder(context, NotificationDispatcher.CHAT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tree)
            .setColor(NotificationDispatcher.sageAccentColor(context))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setStyle(style)
            .setGroup(roomCode)
            .setShortcutId(shortcutId)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(onlyAlertOnce)
            .setContentIntent(tapPendingIntent)
            .addAction(replyAction)
    }

    private fun publishConversationShortcut(
        context: Context,
        roomCode: String,
        partnerName: String,
        partnerPerson: Person,
    ): String {
        val shortcutId = chatShortcutId(roomCode)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CHAT
            putExtra(EXTRA_OPEN_CHAT_ROOM_CODE, roomCode)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(partnerName)
            .setLongLabel("Obrolan dengan $partnerName")
            .setLongLived(true)
            .setPerson(partnerPerson)
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_stat_tree))
            .setIntent(launchIntent)
            .build()

        runCatching {
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }
        return shortcutId
    }
}
