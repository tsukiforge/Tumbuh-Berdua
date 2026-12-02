package com.Tumbuhbersama.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.Tumbuhbersama.data.ChatRepository
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ChatReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val replyText = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(ChatNotificationManager.KEY_TEXT_REPLY)
            ?.toString()
            ?.trim()
            .orEmpty()

        val roomCode = intent.getStringExtra(ChatNotificationManager.EXTRA_REPLY_ROOM_CODE)
            ?.trim()
            ?.uppercase()
            .orEmpty()

        if (roomCode.isEmpty()) return

        val partnerName = intent.getStringExtra(ChatNotificationManager.EXTRA_PARTNER_NAME)
            ?.ifBlank { "Pasangan" }
            ?: "Pasangan"
        val partnerUid = intent.getStringExtra(ChatNotificationManager.EXTRA_PARTNER_UID).orEmpty()

        val pendingResult: PendingResult? = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            var uid = ""
            var nickname = "Kamu"
            var resolvedPartnerUid = partnerUid
            var sentSuccessfully = false
            try {
                if (replyText.isNotEmpty() && FirebaseApp.getApps(appContext).isNotEmpty()) {
                    uid = Firebase.auth.currentUser?.uid.orEmpty()
                    if (uid.isNotBlank()) {
                        val prefs = UserPreferencesRepository(appContext)
                        val room = RoomRepository(appContext).getRoomOnce(roomCode)
                        val member = room?.memberOf(uid)
                        if (room != null && member != null) {
                            nickname = member.nickname.ifBlank { null }
                                ?: prefs.getNicknameOnce(uid).ifBlank { "Kamu" }
                            val avatarColorIndex = member.avatarColorIndex
                            if (resolvedPartnerUid.isBlank()) {
                                resolvedPartnerUid = room.partnerOf(uid)?.uid.orEmpty()
                            }

                            val sendResult = ChatRepository(appContext).sendMessage(
                                roomCode = roomCode,
                                senderNickname = nickname,
                                senderAvatarColorIndex = avatarColorIndex,
                                rawText = replyText,
                            )
                            sentSuccessfully = sendResult.isSuccess
                        }
                    }
                }

                if (sentSuccessfully) {
                    ChatNotificationManager.onInlineReplySent(
                        context = appContext,
                        roomCode = roomCode,
                        currentUid = uid,
                        myNickname = nickname,
                        partnerUid = resolvedPartnerUid,
                        partnerName = partnerName,
                        replyText = replyText,
                    )
                } else {
                    ChatNotificationManager.onInlineReplyFailed(
                        context = appContext,
                        roomCode = roomCode,
                        currentUid = uid,
                        myNickname = nickname,
                        partnerUid = resolvedPartnerUid,
                        partnerName = partnerName,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                runCatching {
                    ChatNotificationManager.onInlineReplyFailed(
                        context = appContext,
                        roomCode = roomCode,
                        currentUid = uid,
                        myNickname = nickname,
                        partnerUid = resolvedPartnerUid,
                        partnerName = partnerName,
                    )
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
