package com.Tumbuhbersama.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.notifications.ReminderSlot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tumbuh_berdua_prefs")

/**
 * Stores user preferences in DataStore.
 *
 * Room code, nickname and per-room caches are scoped to the signed-in Firebase uid so one
 * account can never inherit the room of another account that used the same device. Device
 * level preferences (reminders, ambient sound) stay shared.
 */
class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        // Device-wide preferences, independent of the signed-in account.
        val ENABLED_REMINDERS = stringSetPreferencesKey("enabled_reminders")
        val AMBIENT_SOUND_ENABLED = booleanPreferencesKey("ambient_sound_enabled")
        val AMBIENT_WEATHER = stringPreferencesKey("ambient_weather")
        val NOTIF_PERMISSION_ASKED = booleanPreferencesKey("notif_permission_asked")
        val LOCATION_PERMISSION_ASKED = booleanPreferencesKey("location_permission_asked")
        val LAST_REMINDER_WORKER_AT = longPreferencesKey("last_reminder_worker_run_at")
        val LAST_REMINDER_WORKER_DECISION = stringPreferencesKey("last_reminder_worker_decision")

        // Keys written by older builds that kept a single account-agnostic session.
        val LEGACY_ROOM_CODE = stringPreferencesKey("room_code")
        val LEGACY_NICKNAME = stringPreferencesKey("nickname")
        val LEGACY_LAST_KNOWN_STAGE = intPreferencesKey("last_known_stage")
        val LEGACY_LAST_MILESTONE = stringPreferencesKey("last_milestone_celebrated_key")
        val LEGACY_BEST_STREAK = longPreferencesKey("cached_best_streak")
        val LEGACY_DAYS_TOGETHER = longPreferencesKey("cached_days_together")

        fun roomCode(uid: String) = stringPreferencesKey("room_code_$uid")
        fun nickname(uid: String) = stringPreferencesKey("nickname_$uid")
        fun lastKnownStage(uid: String) = intPreferencesKey("last_known_stage_$uid")
        fun lastMilestone(uid: String) = stringPreferencesKey("last_milestone_celebrated_key_$uid")
        fun bestStreak(uid: String) = longPreferencesKey("cached_best_streak_$uid")
        fun daysTogether(uid: String) = longPreferencesKey("cached_days_together_$uid")
        fun lastSeenStreak(uid: String) = longPreferencesKey("last_seen_streak_$uid")
        fun lastChatNotifiedAt(uid: String) = longPreferencesKey("last_chat_notified_at_$uid")
        fun locationSharingEnabled(uid: String) = booleanPreferencesKey("location_sharing_enabled_$uid")
        fun locationSharingPaused(uid: String) = booleanPreferencesKey("location_sharing_paused_$uid")
        fun locationPrecision(uid: String) = stringPreferencesKey("location_precision_$uid")
        fun locationConsentShown(uid: String) = booleanPreferencesKey("location_consent_shown_$uid")
        fun locationConsentPartnerUid(uid: String) = stringPreferencesKey("location_consent_partner_uid_$uid")
    }

    fun roomCodeFlow(uid: String): Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.roomCode(uid)] ?: prefs[Keys.LEGACY_ROOM_CODE].orEmpty()
    }

    fun nicknameFlow(uid: String): Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.nickname(uid)] ?: prefs[Keys.LEGACY_NICKNAME].orEmpty()
    }

    fun lastKnownStageFlow(uid: String): Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.lastKnownStage(uid)] ?: prefs[Keys.LEGACY_LAST_KNOWN_STAGE] ?: -1
    }

    fun lastMilestoneCelebratedKeyFlow(uid: String): Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.lastMilestone(uid)] ?: prefs[Keys.LEGACY_LAST_MILESTONE].orEmpty()
    }

    fun cachedBestStreakFlow(uid: String): Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.bestStreak(uid)] ?: prefs[Keys.LEGACY_BEST_STREAK] ?: 0L
    }

    fun cachedDaysTogetherFlow(uid: String): Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.daysTogether(uid)] ?: prefs[Keys.LEGACY_DAYS_TOGETHER] ?: 0L
    }

    fun lastSeenStreakFlow(uid: String): Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.lastSeenStreak(uid)] ?: -1L
    }

    val enabledReminderIdsFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.ENABLED_REMINDERS] ?: setOf(ReminderSlot.MORNING_MAIN.id)
    }

    val ambientSoundEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AMBIENT_SOUND_ENABLED] ?: true
    }

    val ambientWeatherFlow: Flow<AmbientWeather> = context.dataStore.data.map { prefs ->
        AmbientWeather.fromId(prefs[Keys.AMBIENT_WEATHER])
    }

    val notifPermissionAskedFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.NOTIF_PERMISSION_ASKED] ?: false
    }

    val locationPermissionAskedFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.LOCATION_PERMISSION_ASKED] ?: false
    }

    val lastReminderWorkerRunFlow: Flow<Pair<Long, String>> = context.dataStore.data.map { prefs ->
        val at = prefs[Keys.LAST_REMINDER_WORKER_AT] ?: 0L
        val decision = prefs[Keys.LAST_REMINDER_WORKER_DECISION].orEmpty()
        at to decision
    }

    fun lastChatNotifiedAtFlow(uid: String): Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.lastChatNotifiedAt(uid)] ?: 0L
    }

    fun locationSharingEnabledFlow(uid: String): Flow<Boolean> =
        if (uid.isBlank()) {
            flowOf(false)
        } else {
            context.dataStore.data.map { prefs ->
                prefs[Keys.locationSharingEnabled(uid)] ?: false
            }
        }

    fun locationSharingPausedFlow(uid: String): Flow<Boolean> =
        if (uid.isBlank()) {
            flowOf(false)
        } else {
            context.dataStore.data.map { prefs ->
                prefs[Keys.locationSharingPaused(uid)] ?: false
            }
        }

    fun locationPrecisionFlow(uid: String): Flow<LocationPrecision> =
        if (uid.isBlank()) {
            flowOf(LocationPrecision.EXACT)
        } else {
            context.dataStore.data.map { prefs ->
                LocationPrecision.fromId(prefs[Keys.locationPrecision(uid)])
            }
        }

    fun locationConsentShownFlow(uid: String): Flow<Boolean> =
        if (uid.isBlank()) {
            flowOf(false)
        } else {
            context.dataStore.data.map { prefs ->
                prefs[Keys.locationConsentShown(uid)] ?: false
            }
        }

    fun locationConsentPartnerUidFlow(uid: String): Flow<String> =
        if (uid.isBlank()) {
            flowOf("")
        } else {
            context.dataStore.data.map { prefs ->
                prefs[Keys.locationConsentPartnerUid(uid)].orEmpty()
            }
        }

    suspend fun getRoomCodeOnce(uid: String): String = roomCodeFlow(uid).first()

    suspend fun getNicknameOnce(uid: String): String = nicknameFlow(uid).first()

    suspend fun getNotifPermissionAskedOnce(): Boolean = notifPermissionAskedFlow.first()

    suspend fun getLocationPermissionAskedOnce(): Boolean = locationPermissionAskedFlow.first()

    suspend fun getLastChatNotifiedAtOnce(uid: String): Long {
        if (uid.isBlank()) return 0L
        return lastChatNotifiedAtFlow(uid).first()
    }

    suspend fun getLocationSharingEnabledOnce(uid: String): Boolean {
        if (uid.isBlank()) return false
        return locationSharingEnabledFlow(uid).first()
    }

    suspend fun getLocationSharingPausedOnce(uid: String): Boolean {
        if (uid.isBlank()) return false
        return locationSharingPausedFlow(uid).first()
    }

    suspend fun getLocationPrecisionOnce(uid: String): LocationPrecision {
        if (uid.isBlank()) return LocationPrecision.EXACT
        return locationPrecisionFlow(uid).first()
    }

    suspend fun getLocationConsentShownOnce(uid: String): Boolean {
        if (uid.isBlank()) return false
        return locationConsentShownFlow(uid).first()
    }

    suspend fun getLocationConsentPartnerUidOnce(uid: String): String {
        if (uid.isBlank()) return ""
        return locationConsentPartnerUidFlow(uid).first()
    }

    suspend fun getLastReminderWorkerRunOnce(): Pair<Long, String> = lastReminderWorkerRunFlow.first()

    suspend fun getEnabledReminderSlotsOnce(): Set<ReminderSlot> {
        val ids = enabledReminderIdsFlow.first()
        return ReminderSlot.entries.filter { it.id in ids }.toSet()
    }

    /**
     * Moves the single shared session written by older builds onto [uid].
     *
     * Runs once: the legacy keys are removed afterwards, so a different account signing in
     * later on the same device starts empty instead of inheriting someone else's room.
     */
    suspend fun adoptLegacySession(uid: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            val legacyRoomCode = prefs[Keys.LEGACY_ROOM_CODE]
            if (legacyRoomCode != null) {
                if (Keys.roomCode(uid) !in prefs) prefs[Keys.roomCode(uid)] = legacyRoomCode
                prefs.remove(Keys.LEGACY_ROOM_CODE)
            }
            val legacyNickname = prefs[Keys.LEGACY_NICKNAME]
            if (legacyNickname != null) {
                if (Keys.nickname(uid) !in prefs) prefs[Keys.nickname(uid)] = legacyNickname
                prefs.remove(Keys.LEGACY_NICKNAME)
            }
            val legacyStage = prefs[Keys.LEGACY_LAST_KNOWN_STAGE]
            if (legacyStage != null) {
                if (Keys.lastKnownStage(uid) !in prefs) prefs[Keys.lastKnownStage(uid)] = legacyStage
                prefs.remove(Keys.LEGACY_LAST_KNOWN_STAGE)
            }
            val legacyMilestone = prefs[Keys.LEGACY_LAST_MILESTONE]
            if (legacyMilestone != null) {
                if (Keys.lastMilestone(uid) !in prefs) prefs[Keys.lastMilestone(uid)] = legacyMilestone
                prefs.remove(Keys.LEGACY_LAST_MILESTONE)
            }
            val legacyBestStreak = prefs[Keys.LEGACY_BEST_STREAK]
            if (legacyBestStreak != null) {
                if (Keys.bestStreak(uid) !in prefs) prefs[Keys.bestStreak(uid)] = legacyBestStreak
                prefs.remove(Keys.LEGACY_BEST_STREAK)
            }
            val legacyDaysTogether = prefs[Keys.LEGACY_DAYS_TOGETHER]
            if (legacyDaysTogether != null) {
                if (Keys.daysTogether(uid) !in prefs) prefs[Keys.daysTogether(uid)] = legacyDaysTogether
                prefs.remove(Keys.LEGACY_DAYS_TOGETHER)
            }
        }
    }

    suspend fun saveRoomCode(uid: String, roomCode: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.roomCode(uid)] = roomCode.trim().uppercase()
        }
    }

    suspend fun clearRoomCode(uid: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.roomCode(uid))
            prefs.remove(Keys.lastKnownStage(uid))
            prefs.remove(Keys.lastMilestone(uid))
            prefs.remove(Keys.lastSeenStreak(uid))
            prefs.remove(Keys.locationSharingEnabled(uid))
            prefs.remove(Keys.locationSharingPaused(uid))
            prefs.remove(Keys.locationConsentPartnerUid(uid))
        }
    }

    suspend fun saveNickname(uid: String, nickname: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.nickname(uid)] = nickname.trim().take(24)
        }
    }

    suspend fun setReminderSlotEnabled(slot: ReminderSlot, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_REMINDERS] ?: setOf(ReminderSlot.MORNING_MAIN.id)
            prefs[Keys.ENABLED_REMINDERS] = if (enabled) {
                current + slot.id
            } else {
                current - slot.id
            }
        }
    }

    suspend fun saveLastKnownStage(uid: String, stageIndex: Int) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.lastKnownStage(uid)] = stageIndex
        }
    }

    suspend fun saveMilestoneCelebratedKey(uid: String, key: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.lastMilestone(uid)] = key
        }
    }

    suspend fun saveLastSeenStreak(uid: String, streak: Long) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.lastSeenStreak(uid)] = streak
        }
    }

    suspend fun updateCachedCoupleMetrics(uid: String, bestStreak: Long, daysTogether: Long) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            val currentBest = prefs[Keys.bestStreak(uid)] ?: 0L
            prefs[Keys.bestStreak(uid)] = maxOf(currentBest, bestStreak)
            prefs[Keys.daysTogether(uid)] = maxOf(0L, daysTogether)
        }
    }

    suspend fun setNotifPermissionAsked(asked: Boolean = true) {
        context.dataStore.edit { prefs ->
            prefs[Keys.NOTIF_PERMISSION_ASKED] = asked
        }
    }

    suspend fun setLocationPermissionAsked(asked: Boolean = true) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCATION_PERMISSION_ASKED] = asked
        }
    }

    suspend fun saveLastChatNotifiedAt(uid: String, timestampMillis: Long) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.lastChatNotifiedAt(uid)] ?: 0L
            if (timestampMillis > current) {
                prefs[Keys.lastChatNotifiedAt(uid)] = timestampMillis
            }
        }
    }

    suspend fun saveLastReminderWorkerRun(timestampMillis: Long, decision: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_REMINDER_WORKER_AT] = timestampMillis
            prefs[Keys.LAST_REMINDER_WORKER_DECISION] = decision
        }
    }

    suspend fun setAmbientSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AMBIENT_SOUND_ENABLED] = enabled
        }
    }

    suspend fun setAmbientWeather(weather: AmbientWeather) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AMBIENT_WEATHER] = weather.id
        }
    }

    suspend fun setLocationSharingEnabled(uid: String, enabled: Boolean) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.locationSharingEnabled(uid)] = enabled
        }
    }

    suspend fun setLocationSharingPaused(uid: String, paused: Boolean) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.locationSharingPaused(uid)] = paused
        }
    }

    suspend fun setLocationPrecision(uid: String, precision: LocationPrecision) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.locationPrecision(uid)] = precision.id
        }
    }

    suspend fun setLocationConsentShown(uid: String, shown: Boolean = true) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.locationConsentShown(uid)] = shown
        }
    }

    suspend fun setLocationConsentPartnerUid(uid: String, partnerUid: String) {
        if (uid.isBlank()) return
        val cleanPartner = partnerUid.trim()
        context.dataStore.edit { prefs ->
            if (cleanPartner.isEmpty()) {
                prefs.remove(Keys.locationConsentPartnerUid(uid))
            } else {
                prefs[Keys.locationConsentPartnerUid(uid)] = cleanPartner
            }
        }
    }

    /** Removes every preference that belongs to [uid], used when the account is deleted. */
    suspend fun clearUserData(uid: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.roomCode(uid))
            prefs.remove(Keys.nickname(uid))
            prefs.remove(Keys.lastKnownStage(uid))
            prefs.remove(Keys.lastMilestone(uid))
            prefs.remove(Keys.bestStreak(uid))
            prefs.remove(Keys.daysTogether(uid))
            prefs.remove(Keys.lastSeenStreak(uid))
            prefs.remove(Keys.lastChatNotifiedAt(uid))
            prefs.remove(Keys.locationSharingEnabled(uid))
            prefs.remove(Keys.locationSharingPaused(uid))
            prefs.remove(Keys.locationPrecision(uid))
            prefs.remove(Keys.locationConsentShown(uid))
            prefs.remove(Keys.locationConsentPartnerUid(uid))
        }
    }
}
