package com.Tumbuhbersama.data

import android.content.Context
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.config.TreeStage
import com.Tumbuhbersama.data.model.ChatConstants
import com.Tumbuhbersama.data.model.JournalEntry
import com.Tumbuhbersama.data.model.LocationConstants
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.createFirestore
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

data class WakePressOutcome(
    val gainedExp: Long,
    val unlockedBothBonus: Boolean,
    val newTotalExp: Long,
    val newStage: TreeStage,
    val previousStage: TreeStage,
)

class RoomRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(createFirestore(context))

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    fun observeRoom(roomCode: String): Flow<Room?> = flow {
        val uid = requireUserId()
        val normalized = roomCode.trim().uppercase()
        require(normalized.matches(ROOM_CODE_REGEX)) { "Kode ruangan tidak valid." }
        val docRef = db.collection("rooms").document(normalized)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    sealed interface RoomMembershipStatus {
        data class Member(val room: Room) : RoomMembershipStatus
        data object MissingOrNotMember : RoomMembershipStatus
        data object UnknownError : RoomMembershipStatus
    }

    suspend fun checkRoomMembership(roomCode: String): RoomMembershipStatus {
        val normalized = roomCode.trim().uppercase()
        if (!normalized.matches(ROOM_CODE_REGEX)) return RoomMembershipStatus.MissingOrNotMember
        val uid = auth.currentUser?.uid ?: return RoomMembershipStatus.UnknownError
        val docRef = db.collection("rooms").document(normalized)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                RoomMembershipStatus.MissingOrNotMember
            } else {
                val room = snap.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (room != null && uid in room.memberUids) {
                    RoomMembershipStatus.Member(room)
                } else {
                    RoomMembershipStatus.MissingOrNotMember
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                RoomMembershipStatus.MissingOrNotMember
            } else {
                handleFirestoreError(e, OperationType.GET, docRef.path)
                RoomMembershipStatus.UnknownError
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            RoomMembershipStatus.UnknownError
        }
    }

    suspend fun getRoomOnce(roomCode: String): Room? {
        val normalized = roomCode.trim().uppercase()
        if (!normalized.matches(ROOM_CODE_REGEX)) return null
        if (auth.currentUser == null) return null
        val docRef = db.collection("rooms").document(normalized)
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                snap.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            null
        }
    }

    suspend fun createRoom(nickname: String): Result<String> {
        val cleanNick = nickname.trim().take(24)
        if (cleanNick.isEmpty()) {
            return Result.failure(IllegalArgumentException("Nama panggilan tidak boleh kosong."))
        }
        var currentPath = "rooms"
        return try {
            val uid = requireUserId()
            repeat(5) {
                val candidate = TreeConfig.generateRoomCode()
                val docRef = db.collection("rooms").document(candidate)
                currentPath = docRef.path
                val created = db.runTransaction { tx ->
                    val snap = tx.get(docRef)
                    if (snap.exists()) {
                        return@runTransaction false
                    }
                    val payload = mapOf(
                        "roomCode" to candidate,
                        "creatorUid" to uid,
                        "memberUids" to listOf(uid),
                        "members" to mapOf(
                            uid to mapOf(
                                "uid" to uid,
                                "nickname" to cleanNick,
                                "avatarColorIndex" to 0L,
                                "lastWakeDate" to "",
                            )
                        ),
                        "totalExp" to 0L,
                        "streak" to 0L,
                        "lastBothDate" to "",
                        "journalEntries" to emptyList<Map<String, Any>>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    tx.set(docRef, payload)
                    true
                }.await()
                if (created) {
                    return Result.success(candidate)
                }
            }
            Result.failure(IllegalStateException("Gagal membuat kode ruangan unik. Coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(rawCode: String, nickname: String): Result<String> {
        val code = rawCode.trim().uppercase()
        val cleanNick = nickname.trim().take(24)
        if (!code.matches(ROOM_CODE_REGEX)) {
            return Result.failure(IllegalArgumentException("Kode ruangan harus 6 karakter huruf/angka."))
        }
        if (cleanNick.isEmpty()) {
            return Result.failure(IllegalArgumentException("Nama panggilan tidak boleh kosong."))
        }
        val docRef = db.collection("rooms").document(code)
        return try {
            val uid = requireUserId()
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    val projectId = runCatching { db.app.options.projectId }.getOrNull()
                    val serverLabel = if (!projectId.isNullOrBlank()) "project $projectId" else "server ini"
                    throw RoomJoinValidationException(
                        "Ruangan $code tidak ditemukan di $serverLabel. Pastikan HP/pembuat ruangan memakai project Firebase yang sama dan belum keluar dari ruangan."
                    )
                }
                val room = snap.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw RoomJoinValidationException("Data ruangan tidak dapat dibaca.")
                if (uid in room.memberUids) {
                    return@runTransaction
                }
                if (room.memberUids.size >= 2) {
                    throw RoomJoinValidationException("Ruangan $code sudah penuh (maksimal 2 orang).")
                }
                val existingFirstColor = room.members[room.memberUids.firstOrNull()]?.avatarColorIndex ?: 0L
                val partnerColor = if (existingFirstColor == 0L) 1L else 0L
                val updatedUids = room.memberUids + uid
                tx.update(
                    docRef,
                    mapOf(
                        "memberUids" to updatedUids,
                        "members.$uid" to mapOf(
                            "uid" to uid,
                            "nickname" to cleanNick,
                            "avatarColorIndex" to partnerColor,
                            "lastWakeDate" to "",
                        ),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RoomJoinValidationException) {
            Result.failure(e)
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            val mapped = when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    IllegalStateException("Ruangan $code sudah penuh (2/2 anggota) atau tidak dapat diakses.", e)
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    IllegalStateException("Tidak dapat terhubung ke server. Periksa koneksi internet lalu coba lagi.", e)
                else -> e
            }
            Result.failure(mapped)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun pressWakeUp(
        roomCode: String,
        journalMessage: String = "",
        today: LocalDate = LocalDate.now(),
    ): Result<WakePressOutcome> {
        val code = roomCode.trim().uppercase()
        if (!code.matches(ROOM_CODE_REGEX)) {
            return Result.failure(IllegalArgumentException("Kode ruangan tidak valid."))
        }
        val cleanNote = journalMessage.trim().take(MAX_JOURNAL_CHARS)
        val todayStr = today.toString()
        val yesterdayStr = today.minusDays(1).toString()
        val docRef = db.collection("rooms").document(code)

        return try {
            val uid = requireUserId()
            val outcome = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val room = snap.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Ruangan tidak ditemukan.")
                val me = room.memberOf(uid)
                    ?: throw IllegalStateException("Kamu bukan anggota ruangan ini.")
                if (me.lastWakeDate == todayStr) {
                    throw IllegalStateException("Kamu sudah menekan Aku Bangun hari ini!")
                }

                val previousStage = TreeConfig.stageForExp(room.totalExp)
                var gainedExp = TreeConfig.EXP_PER_PRESS
                var unlockedBonus = false
                var newStreak = room.streak
                var newLastBothDate = room.lastBothDate

                val partner = room.partnerOf(uid)
                val partnerPressedToday = partner != null && partner.lastWakeDate == todayStr
                if (partnerPressedToday && room.lastBothDate != todayStr) {
                    gainedExp += TreeConfig.EXP_BOTH_BONUS
                    unlockedBonus = true
                    newLastBothDate = todayStr
                    newStreak = if (room.lastBothDate == yesterdayStr) room.streak + 1L else 1L
                }

                val newTotalExp = room.totalExp + gainedExp
                val newStage = TreeConfig.stageForExp(newTotalExp)

                val updatePayload = mutableMapOf<String, Any>(
                    "members.$uid.lastWakeDate" to todayStr,
                    "totalExp" to newTotalExp,
                    "streak" to newStreak,
                    "lastBothDate" to newLastBothDate,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )

                if (cleanNote.isNotEmpty()) {
                    val newEntry = JournalEntry(
                        uid = uid,
                        nickname = me.nickname.ifBlank { "Pasangan" }.take(24),
                        message = cleanNote,
                        date = todayStr,
                        avatarColorIndex = me.avatarColorIndex.coerceIn(0L, 5L),
                    )
                    val updatedEntries = (room.journalEntries + newEntry)
                        .takeLast(MAX_JOURNAL_ENTRIES)
                        .map { entry ->
                            mapOf(
                                "uid" to entry.uid,
                                "nickname" to entry.nickname,
                                "message" to entry.message,
                                "date" to entry.date,
                                "avatarColorIndex" to entry.avatarColorIndex,
                            )
                        }
                    updatePayload["journalEntries"] = updatedEntries
                }

                tx.update(docRef, updatePayload)

                WakePressOutcome(
                    gainedExp = gainedExp,
                    unlockedBothBonus = unlockedBonus,
                    newTotalExp = newTotalExp,
                    newStage = newStage,
                    previousStage = previousStage,
                )
            }.await()
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateNickname(roomCode: String, newNickname: String): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val cleanNick = newNickname.trim().take(24)
        if (!code.matches(ROOM_CODE_REGEX)) {
            return Result.failure(IllegalArgumentException("Kode ruangan tidak valid."))
        }
        if (cleanNick.isEmpty()) {
            return Result.failure(IllegalArgumentException("Nama panggilan tidak boleh kosong."))
        }
        val docRef = db.collection("rooms").document(code)
        return try {
            val uid = requireUserId()
            docRef.update(
                mapOf(
                    "members.$uid.nickname" to cleanNick,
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

    suspend fun leaveRoom(roomCode: String): Result<Unit> {
        val code = roomCode.trim().uppercase()
        if (!code.matches(ROOM_CODE_REGEX)) {
            return Result.success(Unit)
        }
        val docRef = db.collection("rooms").document(code)
        return try {
            val uid = requireUserId()
            val preSnap = docRef.get().await()
            val preRoom = preSnap.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (preSnap.exists() && preRoom != null && uid in preRoom.memberUids) {
                if (preRoom.memberUids.size <= 1) {
                    deleteRoomMessagesIfPresent(code)
                    deleteRoomLocationsIfPresent(code, uid)
                } else {
                    deleteMyLocationIfPresent(code, uid)
                }
            }
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction
                val room = snap.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return@runTransaction
                if (uid !in room.memberUids) return@runTransaction

                if (room.memberUids.size <= 1) {
                    tx.delete(docRef)
                } else {
                    val remainingUids = room.memberUids.filter { it != uid }
                    tx.update(
                        docRef,
                        mapOf(
                            "memberUids" to remainingUids,
                            "members.$uid" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    /**
     * Removes every room the signed-in user still belongs to before the account is deleted.
     *
     * A room where the user is the only member is deleted. A shared room keeps the partner's
     * progress and only drops this user's membership, so the partner's tree is never erased.
     */
    suspend fun deleteAccountData(knownRoomCode: String? = null): Result<Unit> {
        return try {
            val uid = requireUserId()
            val rooms = try {
                db.collection(ROOMS_COLLECTION)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                    .documents
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Listing can be rejected by security rules; fall back to the room remembered on
                // this device so account deletion still works in the common single-room case.
                val fallback = knownRoomCode
                    ?.trim()
                    ?.uppercase()
                    ?.takeIf { it.matches(ROOM_CODE_REGEX) }
                    ?: return Result.failure(e)
                listOf(db.collection(ROOMS_COLLECTION).document(fallback).get().await())
                    .filter { it.exists() }
            }
            rooms.forEach { doc ->
                val room = doc.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return@forEach
                if (uid !in room.memberUids) return@forEach
                if (room.memberUids.size <= 1) {
                    deleteRoomMessagesIfPresent(doc.id)
                    deleteRoomLocationsIfPresent(doc.id, uid)
                    doc.reference.delete().await()
                } else {
                    deleteMyLocationIfPresent(doc.id, uid)
                    val remainingUids = room.memberUids.filter { it != uid }
                    doc.reference.update(
                        mapOf(
                            "memberUids" to remainingUids,
                            "members.$uid" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ROOMS_COLLECTION)
            Result.failure(e)
        }
    }

    private suspend fun deleteMyLocationIfPresent(roomCode: String, uid: String) {
        db.collection(ROOMS_COLLECTION)
            .document(roomCode)
            .collection(LocationConstants.LOCATIONS_SUBCOLLECTION)
            .document(uid)
            .delete()
            .await()
    }

    private suspend fun deleteRoomLocationsIfPresent(roomCode: String, currentUid: String) {
        val locationsRef = db.collection(ROOMS_COLLECTION)
            .document(roomCode)
            .collection(LocationConstants.LOCATIONS_SUBCOLLECTION)
        deleteMyLocationIfPresent(roomCode, currentUid)
        val snap = runCatching { locationsRef.limit(50L).get().await() }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull() ?: return
        snap.documents.forEach { locationDoc ->
            if (locationDoc.id == currentUid) return@forEach
            try {
                locationDoc.reference.delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Only the owner of a location doc may delete it under Firestore security rules.
            }
        }
    }

    private suspend fun deleteRoomMessagesIfPresent(roomCode: String) {
        val messagesRef = db.collection(ROOMS_COLLECTION)
            .document(roomCode)
            .collection(ChatConstants.MESSAGES_SUBCOLLECTION)
        while (true) {
            val snap = messagesRef.limit(400L).get().await()
            if (snap.isEmpty) break
            val batch = db.batch()
            snap.documents.forEach { messageDoc -> batch.delete(messageDoc.reference) }
            batch.commit().await()
        }
    }

    suspend fun verifyRoomPreservedAfterUpgrade(roomCode: String): Result<Room?> {
        val code = roomCode.trim().uppercase()
        if (!code.matches(ROOM_CODE_REGEX)) {
            return Result.success(null)
        }
        val docRef = db.collection("rooms").document(code)
        return try {
            val uid = requireUserId()
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                return Result.success(null)
            }
            val room = snapshot.toObject(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (room != null && uid in room.memberUids) {
                Result.success(room)
            } else {
                Result.failure(IllegalStateException("Keanggotaan ruangan tidak ditemukan setelah penautan."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    private class RoomJoinValidationException(message: String) : IllegalStateException(message)

    companion object {
        const val ROOMS_COLLECTION = "rooms"
        val ROOM_CODE_REGEX = Regex("^[A-HJ-NP-Z2-9]{6}$")
        const val MAX_JOURNAL_CHARS = 100
        const val MAX_JOURNAL_ENTRIES = 20
    }
}
