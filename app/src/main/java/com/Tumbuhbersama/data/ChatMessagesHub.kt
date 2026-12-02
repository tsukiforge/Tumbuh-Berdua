package com.Tumbuhbersama.data

import com.Tumbuhbersama.data.model.CoupleMessage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.util.concurrent.ConcurrentHashMap

/**
 * App-scoped hub exposing a single shared Firestore message stream (latest 100 messages per room)
 * using [SharingStarted.WhileSubscribed] with a 5-second stop timeout.
 *
 * Shared by the foreground InAppMessageBanner observer, [com.Tumbuhbersama.notifications.ChatNotificationCoordinator],
 * [com.Tumbuhbersama.ui.chat.ChatViewModel], and [com.Tumbuhbersama.ui.tree.TreeViewModel] so the app
 * never opens duplicate Firestore message listeners for the same room.
 */
class ChatMessagesHub(
    private val observeUpstream: (String) -> Flow<List<CoupleMessage>>,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val stopTimeoutMillis: Long = SHARED_STOP_TIMEOUT_MILLIS,
    private val currentUidProvider: () -> String? = {
        runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
    },
) {
    constructor(
        chatRepository: ChatRepository,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        stopTimeoutMillis: Long = SHARED_STOP_TIMEOUT_MILLIS,
    ) : this(
        observeUpstream = { normalizedRoomCode ->
            chatRepository.observeMessages(normalizedRoomCode)
        },
        scope = scope,
        stopTimeoutMillis = stopTimeoutMillis,
    )

    private sealed interface SharedMessagesEvent {
        data class Data(val messages: List<CoupleMessage>) : SharedMessagesEvent
        data class Failure(val error: Throwable) : SharedMessagesEvent
    }

    private val sharedFlows = ConcurrentHashMap<String, Flow<SharedMessagesEvent>>()

    fun observeMessages(roomCode: String): Flow<List<CoupleMessage>> = flow {
        val normalized = roomCode.trim().uppercase()
        require(normalized.matches(RoomRepository.ROOM_CODE_REGEX)) { "Kode ruangan tidak valid." }

        val uidKey = currentUidProvider().orEmpty()
        val key = "$uidKey:$normalized"
        val sharedFlow = synchronized(sharedFlows) {
            sharedFlows[key] ?: createSharedFlow(normalized, key).also {
                sharedFlows[key] = it
            }
        }

        emitAll(
            sharedFlow.map { event ->
                when (event) {
                    is SharedMessagesEvent.Data -> event.messages
                    is SharedMessagesEvent.Failure -> throw event.error
                }
            }
        )
    }

    fun observeRecentMessages(
        roomCode: String,
        limit: Int = DEFAULT_RECENT_LIMIT,
    ): Flow<List<CoupleMessage>> = observeMessages(roomCode).map { messages ->
        val safeLimit = limit.coerceAtLeast(0)
        if (messages.size <= safeLimit) messages else messages.takeLast(safeLimit)
    }

    private fun createSharedFlow(
        normalizedRoomCode: String,
        key: String,
    ): Flow<SharedMessagesEvent> {
        return observeUpstream(normalizedRoomCode)
            .map<List<CoupleMessage>, SharedMessagesEvent> { messages ->
                SharedMessagesEvent.Data(messages)
            }
            .catch { error ->
                if (error is CancellationException) throw error
                sharedFlows.remove(key)
                emit(SharedMessagesEvent.Failure(error))
            }
            .shareIn(
                scope = scope,
                started = SharingStarted.WhileSubscribed(
                    stopTimeoutMillis = stopTimeoutMillis,
                    replayExpirationMillis = 0L,
                ),
                replay = 1,
            )
    }

    companion object {
        const val SHARED_STOP_TIMEOUT_MILLIS = 5_000L
        const val DEFAULT_RECENT_LIMIT = 20
    }
}
