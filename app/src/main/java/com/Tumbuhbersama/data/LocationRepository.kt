package com.Tumbuhbersama.data

import android.content.Context
import com.Tumbuhbersama.createFirestore
import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationConstants
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.data.model.SharedLocation
import com.Tumbuhbersama.data.model.approximate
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

class LocationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(createFirestore(context))

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun locationsCollection(roomCode: String) =
        db.collection(RoomRepository.ROOMS_COLLECTION)
            .document(roomCode)
            .collection(LocationConstants.LOCATIONS_SUBCOLLECTION)

    suspend fun updateMyLocation(
        roomCode: String,
        lat: Double,
        lng: Double,
        accuracyM: Double,
        precision: LocationPrecision = LocationPrecision.EXACT,
        batteryLevel: Int = LocationConstants.BATTERY_LEVEL_UNKNOWN,
        batteryCharging: Boolean = false,
        deviceName: String = "",
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        if (!code.matches(RoomRepository.ROOM_CODE_REGEX)) {
            return Result.failure(IllegalArgumentException("Kode ruangan tidak valid."))
        }
        if (!lat.isFinite() || lat !in -90.0..90.0) {
            return Result.failure(IllegalArgumentException("Nilai lintang tidak valid."))
        }
        if (!lng.isFinite() || lng !in -180.0..180.0) {
            return Result.failure(IllegalArgumentException("Nilai bujur tidak valid."))
        }
        if (!accuracyM.isFinite() || accuracyM < 0.0) {
            return Result.failure(IllegalArgumentException("Nilai akurasi lokasi tidak valid."))
        }

        val point = if (precision == LocationPrecision.APPROX) {
            approximate(lat, lng)
        } else {
            LatLngPoint(lat = lat, lng = lng)
        }
        val effectiveAccuracyM = if (precision == LocationPrecision.APPROX) {
            maxOf(accuracyM, LocationConstants.APPROX_GRID_METERS)
                .coerceIn(0.0, LocationConstants.MAX_ACCURACY_METERS)
        } else {
            accuracyM.coerceIn(0.0, LocationConstants.MAX_ACCURACY_METERS)
        }
        val cleanBattery = if (batteryLevel in 0..100) {
            batteryLevel
        } else {
            LocationConstants.BATTERY_LEVEL_UNKNOWN
        }
        val cleanDeviceName = deviceName.trim().take(LocationConstants.MAX_DEVICE_NAME_CHARS)

        var currentPath = "rooms/$code/${LocationConstants.LOCATIONS_SUBCOLLECTION}"
        return try {
            val uid = requireUserId()
            val docRef = locationsCollection(code).document(uid)
            currentPath = docRef.path
            val payload = mapOf(
                "uid" to uid,
                "lat" to point.lat,
                "lng" to point.lng,
                "accuracyM" to effectiveAccuracyM,
                "precision" to precision.id,
                "batteryLevel" to cleanBattery,
                "batteryCharging" to batteryCharging,
                "deviceName" to cleanDeviceName,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun stopSharing(roomCode: String): Result<Unit> {
        val code = roomCode.trim().uppercase()
        if (!code.matches(RoomRepository.ROOM_CODE_REGEX)) {
            return Result.success(Unit)
        }
        var currentPath = "rooms/$code/${LocationConstants.LOCATIONS_SUBCOLLECTION}"
        return try {
            val uid = requireUserId()
            val docRef = locationsCollection(code).document(uid)
            currentPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun getMyLocationOnce(roomCode: String): SharedLocation? {
        val code = roomCode.trim().uppercase()
        if (!code.matches(RoomRepository.ROOM_CODE_REGEX)) return null
        val uid = auth.currentUser?.uid ?: return null
        val docRef = locationsCollection(code).document(uid)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                null
            } else {
                snap.toObject(
                    SharedLocation::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            null
        }
    }

    fun observePartnerLocation(roomCode: String, partnerUid: String): Flow<SharedLocation?> = flow {
        val uid = requireUserId()
        val normalized = roomCode.trim().uppercase()
        require(normalized.matches(RoomRepository.ROOM_CODE_REGEX)) { "Kode ruangan tidak valid." }
        val cleanPartnerUid = partnerUid.trim()
        require(cleanPartnerUid.isNotEmpty()) { "UID pasangan tidak boleh kosong." }

        val docRef = locationsCollection(normalized).document(cleanPartnerUid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            SharedLocation::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    }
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
                },
        )
    }
}
