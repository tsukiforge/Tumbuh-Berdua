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
import com.Tumbuhbersama.notifications.ReminderSlot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tumbuh_berdua_prefs")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val ROOM_CODE = stringPreferencesKey("room_code")
        val NICKNAME = stringPreferencesKey("nickname")
        val ENABLED_REMINDERS = stringSetPreferencesKey("enabled_reminders")
        val LAST_KNOWN_STAGE = intPreferencesKey("last_known_stage")
        val LAST_MILESTONE_CELEBRATED_KEY = stringPreferencesKey("last_milestone_celebrated_key")
        val CACHED_BEST_STREAK = longPreferencesKey("cached_best_streak")
        val CACHED_DAYS_TOGETHER = longPreferencesKey("cached_days_together")
        val AMBIENT_SOUND_ENABLED = booleanPreferencesKey("ambient_sound_enabled")
        val AMBIENT_WEATHER = stringPreferencesKey("ambient_weather")
    }

    val roomCodeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.ROOM_CODE].orEmpty()
    }

    val nicknameFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.NICKNAME].orEmpty()
    }

    val enabledReminderIdsFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.ENABLED_REMINDERS] ?: setOf(ReminderSlot.MORNING_MAIN.id)
    }

    val lastKnownStageFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_KNOWN_STAGE] ?: -1
    }

    val lastMilestoneCelebratedKeyFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_MILESTONE_CELEBRATED_KEY].orEmpty()
    }

    val cachedBestStreakFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.CACHED_BEST_STREAK] ?: 0L
    }

    val cachedDaysTogetherFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.CACHED_DAYS_TOGETHER] ?: 0L
    }

    val ambientSoundEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AMBIENT_SOUND_ENABLED] ?: true
    }

    val ambientWeatherFlow: Flow<AmbientWeather> = context.dataStore.data.map { prefs ->
        AmbientWeather.fromId(prefs[Keys.AMBIENT_WEATHER])
    }

    suspend fun getRoomCodeOnce(): String = roomCodeFlow.first()

    suspend fun getNicknameOnce(): String = nicknameFlow.first()

    suspend fun getEnabledReminderSlotsOnce(): Set<ReminderSlot> {
        val ids = enabledReminderIdsFlow.first()
        return ReminderSlot.entries.filter { it.id in ids }.toSet()
    }

    suspend fun saveRoomCode(roomCode: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ROOM_CODE] = roomCode.trim().uppercase()
        }
    }

    suspend fun clearRoomCode() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.ROOM_CODE)
            prefs.remove(Keys.LAST_KNOWN_STAGE)
        }
    }

    suspend fun saveNickname(nickname: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.NICKNAME] = nickname.trim().take(24)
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

    suspend fun saveLastKnownStage(stageIndex: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_KNOWN_STAGE] = stageIndex
        }
    }

    suspend fun saveMilestoneCelebratedKey(key: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_MILESTONE_CELEBRATED_KEY] = key
        }
    }

    suspend fun updateCachedCoupleMetrics(bestStreak: Long, daysTogether: Long) {
        context.dataStore.edit { prefs ->
            val currentBest = prefs[Keys.CACHED_BEST_STREAK] ?: 0L
            prefs[Keys.CACHED_BEST_STREAK] = maxOf(currentBest, bestStreak)
            prefs[Keys.CACHED_DAYS_TOGETHER] = maxOf(0L, daysTogether)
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
}
