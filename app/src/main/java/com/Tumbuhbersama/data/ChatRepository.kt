package com.Tumbuhbersama.data

import android.content.Context
import com.Tumbuhbersama.createFirestore
import com.Tumbuhbersama.data.model.ChatConstants
import com.Tumbuhbersama.data.model.CoupleMessage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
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
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(createFirestore(context))

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sharedMessageFlows = ConcurrentHashMap<String, Flow<SharedMessagesEvent>>()

    private sealed interface SharedMessagesEvent {
        data class Data(val messages: List<CoupleMessage>) : SharedMessagesEvent
        data class Failure(val error: Throwable) : SharedMessagesEvent
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun messagesCollection(roomCode: String) =
        db.collection(RoomRepository.ROOMS_COLLECTION)
            .document(roomCode)
            .collection(ChatConstants.MESSAGES_SUBCOLLECTION)

    fun observeMessages(roomCode: String): Flow<List<CoupleMessage>> = flow {
        val uid = requireUserId()
        val normalized = roomCode.trim().uppercase()
        require(normalized.matches(RoomRepository.ROOM_CODE_REGEX)) { "Kode ruangan tidak valid." }

        val key = "$uid:$normalized"
        val sharedFlow = synchronized(sharedMessageFlows) {
            sharedMessageFlows[key] ?: createSharedMessagesFlow(uid, normalized, key).also {
                sharedMessageFlows[key] = it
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

    private fun createSharedMessagesFlow(
        uid: String,
        normalizedRoomCode: String,
        key: String,
    ): Flow<SharedMessagesEvent> {
        val collectionRef = messagesCollection(normalizedRoomCode)
        val query = collectionRef
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(ChatConstants.HISTORY_LIMIT)

        return query.snapshots()
            .map<_, SharedMessagesEvent> { snapshot ->
                val messages = snapshot.documents
                    .mapNotNull { doc ->
                        doc.toObject(
                            CoupleMessage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    }
                    .asReversed()
                SharedMessagesEvent.Data(messages)
            }
            .catch { error ->
                sharedMessageFlows.remove(key)
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path)
                }
                emit(SharedMessagesEvent.Failure(error))
            }
            .shareIn(
                scope = repoScope,
                started = SharingStarted.WhileSubscribed(
                    stopTimeoutMillis = SHARED_STOP_TIMEOUT_MILLIS,
                    replayExpirationMillis = 0L,
                ),
                replay = 1,
            )
    }

    fun observeRecentMessages(roomCode: String, limit: Long = 20L): Flow<List<CoupleMessage>> = flow {
        val uid = requireUserId()
        val normalized = roomCode.trim().uppercase()
        require(normalized.matches(RoomRepository.ROOM_CODE_REGEX)) { "Kode ruangan tidak valid." }

        val collectionRef = messagesCollection(normalized)
        val query = collectionRef
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { doc ->
                            doc.toObject(
                                CoupleMessage::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            )
                        }
                        .asReversed()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun getLatestMessage(roomCode: String): CoupleMessage? {
        val normalized = roomCode.trim().uppercase()
        if (!normalized.matches(RoomRepository.ROOM_CODE_REGEX) || auth.currentUser == null) {
            return null
        }
        val collectionRef = messagesCollection(normalized)
        return try {
            collectionRef
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(1)
                .get()
                .await()
                .documents
                .firstOrNull()
                ?.toObject(
                    CoupleMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, collectionRef.path)
            null
        }
    }

    suspend fun getRecentMessages(roomCode: String, limit: Long = 20L): List<CoupleMessage> {
        val normalized = roomCode.trim().uppercase()
        if (!normalized.matches(RoomRepository.ROOM_CODE_REGEX) || auth.currentUser == null) {
            return emptyList()
        }
        val collectionRef = messagesCollection(normalized)
        return try {
            collectionRef
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .get()
                .await()
                .documents
                .mapNotNull { document ->
                    document.toObject(
                        CoupleMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, collectionRef.path)
            emptyList()
        }
    }

    suspend fun sendMessage(
        roomCode: String,
        senderNickname: String,
        senderAvatarColorIndex: Long,
        rawText: String,
    ): Result<String> {
        val code = roomCode.trim().uppercase()
        if (!code.matches(RoomRepository.ROOM_CODE_REGEX)) {
            return Result.failure(IllegalArgumentException("Kode ruangan tidak valid."))
        }
        val cleanText = rawText.trim()
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Pesan tidak boleh kosong."))
        }
        if (cleanText.length > ChatConstants.MAX_MESSAGE_CHARS) {
            return Result.failure(
                IllegalArgumentException("Pesan maksimal ${ChatConstants.MAX_MESSAGE_CHARS} karakter.")
            )
        }
        val cleanNickname = senderNickname.trim().ifBlank { "Kamu" }.take(24)
        val safeColorIndex = senderAvatarColorIndex.coerceIn(0L, 5L)

        val collectionRef = messagesCollection(code)
        val docRef = collectionRef.document()
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "roomCode" to code,
                "senderUid" to uid,
                "senderNickname" to cleanNickname,
                "senderAvatarColorIndex" to safeColorIndex,
                "text" to cleanText,
                "reactions" to emptyMap<String, String>(),
                "readBy" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(
        roomCode: String,
        messageId: String,
        emoji: String,
        currentReaction: String?,
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val cleanId = messageId.trim()
        if (!code.matches(RoomRepository.ROOM_CODE_REGEX) || cleanId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Data pesan tidak valid."))
        }
        if (emoji !in ChatConstants.REACTION_EMOJIS) {
            return Result.failure(IllegalArgumentException("Reaksi emoji tidak didukung."))
        }

        val docRef = messagesCollection(code).document(cleanId)
        return try {
            val uid = requireUserId()
            val nextValue: Any = if (currentReaction == emoji) {
                FieldValue.delete()
            } else {
                emoji
            }
            docRef.update(
                mapOf(
                    "reactions.$uid" to nextValue,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun markMessagesAsRead(
        roomCode: String,
        messageIds: List<String>,
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val ids = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (!code.matches(RoomRepository.ROOM_CODE_REGEX) || ids.isEmpty()) {
            return Result.success(Unit)
        }

        val collectionRef = messagesCollection(code)
        return try {
            val uid = requireUserId()
            ids.chunked(MAX_BATCH_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { messageId ->
                    batch.update(
                        collectionRef.document(messageId),
                        mapOf(
                            "readBy" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, collectionRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoomMessages(roomCode: String): Result<Unit> {
        val code = roomCode.trim().uppercase()
        if (!code.matches(RoomRepository.ROOM_CODE_REGEX)) {
            return Result.success(Unit)
        }
        val collectionRef = messagesCollection(code)
        return try {
            requireUserId()
            while (true) {
                val snap = collectionRef.limit(MAX_BATCH_SIZE.toLong()).get().await()
                if (snap.isEmpty) break
                val batch = db.batch()
                snap.documents.forEach { doc ->
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collectionRef.path)
            Result.failure(e)
        }
    }

    private companion object {
        const val MAX_BATCH_SIZE = 400
        const val SHARED_STOP_TIMEOUT_MILLIS = 5_000L
    }
}
