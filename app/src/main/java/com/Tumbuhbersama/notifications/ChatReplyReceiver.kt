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

        if (replyText.isEmpty() || roomCode.isEmpty()) return

        val partnerName = intent.getStringExtra(ChatNotificationManager.EXTRA_PARTNER_NAME)
            ?.ifBlank { "Pasangan" }
            ?: "Pasangan"
        val partnerUid = intent.getStringExtra(ChatNotificationManager.EXTRA_PARTNER_UID).orEmpty()

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (FirebaseApp.getApps(appContext).isEmpty()) return@launch
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                val prefs = UserPreferencesRepository(appContext)
                val room = RoomRepository(appContext).getRoomOnce(roomCode)
                val member = room?.memberOf(uid)
                val nickname = member?.nickname?.ifBlank { null }
                    ?: prefs.getNicknameOnce(uid).ifBlank { "Kamu" }
                val avatarColorIndex = member?.avatarColorIndex ?: 0L

                val sendResult = ChatRepository(appContext).sendMessage(
                    roomCode = roomCode,
                    senderNickname = nickname,
                    senderAvatarColorIndex = avatarColorIndex,
                    rawText = replyText,
                )

                if (sendResult.isSuccess) {
                    ChatNotificationManager.onInlineReplySent(
                        context = appContext,
                        roomCode = roomCode,
                        currentUid = uid,
                        myNickname = nickname,
                        partnerUid = partnerUid.ifBlank { room?.partnerOf(uid)?.uid.orEmpty() },
                        partnerName = partnerName,
                        replyText = replyText,
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
