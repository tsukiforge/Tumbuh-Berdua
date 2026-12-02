package com.Tumbuhbersama.ui.chat

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Tumbuhbersama.data.ChatMessagesHub
import com.Tumbuhbersama.data.ChatRepository
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.model.ChatConstants
import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.notifications.ChatNotificationManager
import com.Tumbuhbersama.ui.tree.RoomUiState
import com.Tumbuhbersama.ui.tree.roomUiStateFor
import com.Tumbuhbersama.widget.writeWidgetMessageState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface MessagesUiState {
    data object Loading : MessagesUiState
    data class Ready(val messages: List<CoupleMessage>) : MessagesUiState
    data class Error(val message: String) : MessagesUiState
}

data class ChatScreenState(
    val roomState: RoomUiState = RoomUiState.Loading,
    val messagesState: MessagesUiState = MessagesUiState.Loading,
    val currentUserId: String = "",
    val isSending: Boolean = false,
    val bannerMessage: String? = null,
    val activeReactionMessageId: String? = null,
) {
    val unreadIncomingCount: Int
        get() = (messagesState as? MessagesUiState.Ready)
            ?.messages
            ?.count { it.isUnreadFor(currentUserId) }
            ?: 0
}

class ChatViewModel(
    private val appContext: Context,
    private val roomCode: String,
    private val currentUserId: String,
    private val roomRepository: RoomRepository,
    private val chatRepository: ChatRepository,
    private val chatMessagesHub: ChatMessagesHub = ChatMessagesHub(chatRepository),
) : ViewModel() {

    private val _retryTrigger = MutableStateFlow(0)
    private val _isSending = MutableStateFlow(false)
    private val _bannerMessage = MutableStateFlow<String?>(null)
    private val _activeReactionMessageId = MutableStateFlow<String?>(null)
    private val _isChatVisible = MutableStateFlow(true)
    private val inFlightReadIds = mutableSetOf<String>()

    private val roomFlow: StateFlow<RoomUiState> = roomRepository.observeRoom(roomCode)
        .map<Room?, RoomUiState> { room -> roomUiStateFor(room, currentUserId) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing room $roomCode in chat", rootError)
            emit(RoomUiState.Error(rootError.localizedMessage ?: "Gagal memuat data ruangan."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = RoomUiState.Loading,
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val messagesFlow: StateFlow<MessagesUiState> = combine(
        roomFlow,
        _retryTrigger,
    ) { roomUi, retry ->
        roomUi to retry
    }.flatMapLatest { (roomUi, _) ->
        when (roomUi) {
            is RoomUiState.Ready -> {
                chatMessagesHub.observeMessages(roomCode)
                    .map<List<CoupleMessage>, MessagesUiState> { list ->
                        viewModelScope.launch(Dispatchers.IO) {
                            try {
                                writeWidgetMessageState(appContext, list, currentUserId)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                // Widget refresh is best-effort and must not affect chat UI.
                            }
                        }
                        MessagesUiState.Ready(list)
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing messages in $roomCode", rootError)
                        emit(
                            MessagesUiState.Error(
                                rootError.localizedMessage ?: "Gagal memuat pesan pasangan."
                            )
                        )
                    }
            }
            RoomUiState.Loading -> flowOf(MessagesUiState.Loading)
            else -> flowOf(MessagesUiState.Ready(emptyList()))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = MessagesUiState.Loading,
    )

    val uiState: StateFlow<ChatScreenState> = combine(
        roomFlow,
        messagesFlow,
        _isSending,
        _bannerMessage,
        _activeReactionMessageId,
    ) { roomUi, messagesUi, sending, banner, reactionTargetId ->
        ChatScreenState(
            roomState = roomUi,
            messagesState = messagesUi,
            currentUserId = currentUserId,
            isSending = sending,
            bannerMessage = banner,
            activeReactionMessageId = reactionTargetId,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ChatScreenState(currentUserId = currentUserId),
    )

    init {
        observeIncomingReadReceipts()
    }

    private fun observeIncomingReadReceipts() {
        viewModelScope.launch {
            combine(
                roomFlow,
                messagesFlow,
                _isChatVisible,
            ) { roomUi, messagesUi, visible ->
                Triple(roomUi, messagesUi, visible)
            }.collect { (roomUi, messagesUi, visible) ->
                if (!visible || roomUi !is RoomUiState.Ready || messagesUi !is MessagesUiState.Ready) {
                    return@collect
                }
                ChatNotificationManager.markChatSeenUpTo(
                    context = appContext,
                    currentUid = currentUserId,
                    roomCode = roomCode,
                    messagesAscending = messagesUi.messages,
                )
                val unreadIds = messagesUi.messages
                    .asSequence()
                    .filter { it.id.isNotBlank() && it.isUnreadFor(currentUserId) && it.id !in inFlightReadIds }
                    .map { it.id }
                    .toList()
                if (unreadIds.isEmpty()) return@collect

                inFlightReadIds.addAll(unreadIds)
                val result = chatRepository.markMessagesAsRead(roomCode, unreadIds)
                if (result.isFailure) {
                    inFlightReadIds.removeAll(unreadIds.toSet())
                }
            }
        }
    }

    fun onChatVisibilityChanged(visible: Boolean) {
        _isChatVisible.value = visible
        ChatVisibilityTracker.setChatVisible(visible, roomCode)
        if (visible) {
            ChatNotificationManager.cancelChatNotification(appContext, roomCode)
        }
    }

    fun sendMessage(rawText: String, onSuccessClear: () -> Unit) {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty()) return
        if (cleanText.length > ChatConstants.MAX_MESSAGE_CHARS) {
            _bannerMessage.value = "Pesan maksimal ${ChatConstants.MAX_MESSAGE_CHARS} karakter ya."
            return
        }
        val room = (roomFlow.value as? RoomUiState.Ready)?.room ?: run {
            _bannerMessage.value = "Menunggu koneksi ruangan..."
            return
        }
        val me = room.memberOf(currentUserId)
        val senderNickname = me?.nickname?.ifBlank { "Kamu" } ?: "Kamu"
        val senderAvatarColorIndex = me?.avatarColorIndex ?: 0L

        viewModelScope.launch {
            _isSending.value = true
            _bannerMessage.value = null
            val result = chatRepository.sendMessage(
                roomCode = roomCode,
                senderNickname = senderNickname,
                senderAvatarColorIndex = senderAvatarColorIndex,
                rawText = cleanText,
            )
            _isSending.value = false
            result
                .onSuccess { onSuccessClear() }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Gagal mengirim pesan."
                }
        }
    }

    fun openReactionPicker(messageId: String) {
        _activeReactionMessageId.value =
            if (_activeReactionMessageId.value == messageId) null else messageId
    }

    fun dismissReactionPicker() {
        _activeReactionMessageId.value = null
    }

    fun toggleReaction(message: CoupleMessage, emoji: String) {
        if (message.id.isBlank()) return
        _activeReactionMessageId.value = null
        viewModelScope.launch {
            val result = chatRepository.toggleReaction(
                roomCode = roomCode,
                messageId = message.id,
                emoji = emoji,
                currentReaction = message.reactionOf(currentUserId),
            )
            result.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Gagal memperbarui reaksi."
            }
        }
    }

    fun retryMessages() {
        _retryTrigger.value += 1
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        if (ChatVisibilityTracker.visibleRoomCode.value == roomCode.trim().uppercase()) {
            ChatVisibilityTracker.setChatVisible(false, null)
        }
    }

    private companion object {
        const val TAG = "ChatVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
