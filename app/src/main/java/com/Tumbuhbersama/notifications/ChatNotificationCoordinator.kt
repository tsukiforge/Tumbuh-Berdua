package com.Tumbuhbersama.notifications

import android.content.Context
import android.util.Log
import com.Tumbuhbersama.data.ChatMessagesHub
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.ui.chat.ChatVisibilityTracker
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Observes the last 20 messages via the app-scoped [ChatMessagesHub] while the process is alive,
 * signed in, and joined to a room, posting chat notifications whenever [ChatVisibilityTracker]
 * reports that the chat screen is not visible and [AppForegroundTracker] reports background.
 *
 * NOTE (No-Blaze architecture): Without FCM push notifications, delivery while the app process
 * is completely terminated depends on periodic WorkManager background polling (~15 minutes or more).
 */
class ChatNotificationCoordinator(
    private val appContext: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val chatMessagesHub: ChatMessagesHub,
    private val scope: CoroutineScope,
) {
    private var started = false

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        if (started) return
        started = true

        scope.launch {
            observeAuthUid()
                .distinctUntilChanged()
                .flatMapLatest { uid ->
                    if (uid.isNullOrBlank()) {
                        flowOf(null to "")
                    } else {
                        preferencesRepository.roomCodeFlow(uid)
                            .distinctUntilChanged()
                            .flatMapLatest { roomCode -> flowOf(uid to roomCode) }
                    }
                }
                .flatMapLatest { (uid, roomCode) ->
                    if (uid.isNullOrBlank() || roomCode.isBlank()) {
                        flowOf(Triple("", "", emptyList()))
                    } else {
                        chatMessagesHub.observeRecentMessages(roomCode, limit = RECENT_MESSAGES_LIMIT)
                            .catch { error ->
                                if (error is CancellationException) throw error
                                Log.w(TAG, "ChatNotificationCoordinator listener error for $roomCode", error)
                                emit(emptyList())
                            }
                            .flatMapLatest { messages ->
                                flowOf(Triple(uid, roomCode, messages))
                            }
                    }
                }
                .collect { (uid, roomCode, messages) ->
                    if (uid.isBlank() || roomCode.isBlank() || messages.isEmpty()) return@collect
                    ChatNotificationManager.notifyIfNeeded(
                        context = appContext,
                        roomCode = roomCode,
                        currentUid = uid,
                        messagesAscending = messages,
                        chatVisible = ChatVisibilityTracker.isChatVisible.value,
                        appInForeground = AppForegroundTracker.isForeground.value,
                    )
                }
        }
    }

    private fun observeAuthUid(): Flow<String?> = callbackFlow {
        val auth = runCatching { Firebase.auth }.getOrNull()
        if (auth == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        trySend(auth.currentUser?.uid)
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    private companion object {
        const val TAG = "ChatNotifCoordinator"
        const val RECENT_MESSAGES_LIMIT = 20
    }
}
