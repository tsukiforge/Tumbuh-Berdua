package com.Tumbuhbersama.ui.tree

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Tumbuhbersama.audio.MorningAmbientAudioEngine
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.StreakMilestone
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.data.ChatMessagesHub
import com.Tumbuhbersama.data.ChatRepository
import com.Tumbuhbersama.data.LocationRepository
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.ChatSummarySnapshot
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.location.LocationSharingController
import com.Tumbuhbersama.ui.components.StreakCelebrationEvent
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

sealed interface RoomUiState {
    data object Loading : RoomUiState
    data object Missing : RoomUiState
    data object NotMember : RoomUiState
    data class Ready(val room: Room) : RoomUiState
    data class Error(val message: String) : RoomUiState
}

/**
 * Resolves how a room document should be presented to the signed-in account. Firestore rules
 * allow reading an open one-member room so a partner can join with the code, so reading alone
 * is not proof of membership.
 */
internal fun roomUiStateFor(room: Room?, currentUserId: String): RoomUiState = when {
    room == null -> RoomUiState.Missing
    currentUserId.isBlank() -> RoomUiState.Missing
    currentUserId !in room.memberUids -> RoomUiState.NotMember
    else -> RoomUiState.Ready(room)
}

internal data class StreakTransitionResult(
    val shouldCelebrate: Boolean,
    val nextKnownStreak: Long,
)

/**
 * Evaluates whether an observed shared streak value represents a new increment to celebrate.
 *
 * - First room observation (`previousKnownStreak < 0`) records the baseline without celebrating.
 * - Any increase (`currentStreak > previousKnownStreak`) celebrates once and advances baseline.
 * - Resets or unchanged values update baseline silently without celebrating.
 */
internal fun evaluateStreakTransition(
    previousKnownStreak: Long,
    currentStreak: Long,
): StreakTransitionResult {
    val safeCurrent = currentStreak.coerceAtLeast(0L)
    if (previousKnownStreak < 0L) {
        return StreakTransitionResult(shouldCelebrate = false, nextKnownStreak = safeCurrent)
    }
    return if (safeCurrent > previousKnownStreak) {
        StreakTransitionResult(shouldCelebrate = true, nextKnownStreak = safeCurrent)
    } else {
        StreakTransitionResult(shouldCelebrate = false, nextKnownStreak = safeCurrent)
    }
}

data class TreeScreenState(
    val roomState: RoomUiState = RoomUiState.Loading,
    val currentUserId: String = "",
    val currentTime: LocalTime = LocalTime.now(),
    val todayDate: LocalDate = LocalDate.now(),
    val isPressing: Boolean = false,
    val bannerMessage: String? = null,
    val petalCelebrationKey: Int = 0,
    val milestoneCelebration: StreakMilestone? = null,
    val showMilestoneOverlay: Boolean = false,
    val streakPulseKey: Int = 0,
    val streakCelebration: StreakCelebrationEvent? = null,
    val showStreakCelebration: Boolean = false,
    val daysTogether: Long = 1L,
    val ambientSoundEnabled: Boolean = true,
    val ambientWeather: AmbientWeather = AmbientWeather.AUTO,
    val chatSummary: ChatSummarySnapshot = ChatSummarySnapshot(),
    val treeGrowthPulseKey: Int = 0,
)

class TreeViewModel(
    private val roomCode: String,
    private val currentUserId: String,
    private val roomRepository: RoomRepository,
    private val chatRepository: ChatRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val ambientAudioEngine: MorningAmbientAudioEngine,
    private val chatMessagesHub: ChatMessagesHub = ChatMessagesHub(chatRepository),
    private val locationRepository: LocationRepository? = null,
    private val locationSharingController: LocationSharingController? = null,
    private val activeRoomSink: MutableStateFlow<Room?>? = null,
) : ViewModel() {

    private val _currentTime = MutableStateFlow(LocalTime.now())
    private val _todayDate = MutableStateFlow(LocalDate.now())
    private val _isPressing = MutableStateFlow(false)
    private val _bannerMessage = MutableStateFlow<String?>(null)
    private val _petalCelebrationKey = MutableStateFlow(0)
    private val _milestoneCelebration = MutableStateFlow<StreakMilestone?>(null)
    private val _showMilestoneOverlay = MutableStateFlow(false)
    private val _streakPulseKey = MutableStateFlow(0)
    private val _streakCelebration = MutableStateFlow<StreakCelebrationEvent?>(null)
    private val _showStreakCelebration = MutableStateFlow(false)
    private val _treeGrowthPulseKey = MutableStateFlow(0)
    private var playedMorningEntryAmbience = false
    private var sessionRoomObserved = false
    private var lastObservedPartnerWakeDate: String = ""
    private var lastObservedExp: Long = -1L

    private val roomFlow: StateFlow<RoomUiState> = roomRepository.observeRoom(roomCode)
        .map<Room?, RoomUiState> { room -> roomUiStateFor(room, currentUserId) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing room $roomCode", rootError)
            emit(RoomUiState.Error(rootError.localizedMessage ?: "Gagal memuat data ruangan."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = RoomUiState.Loading,
        )

    private val clockAndActionFlow = combine(
        _currentTime,
        _todayDate,
        _isPressing,
        _bannerMessage,
    ) { time, date, pressing, banner ->
        ClockActionSnapshot(time, date, pressing, banner)
    }

    private val streakCelebrationFlow = combine(
        _streakPulseKey,
        _streakCelebration,
        _showStreakCelebration,
    ) { pulseKey, streakEvent, showStreak ->
        StreakCelebrationSnapshot(pulseKey, streakEvent, showStreak)
    }

    private val celebrationFlow = combine(
        _petalCelebrationKey,
        _milestoneCelebration,
        _showMilestoneOverlay,
        preferencesRepository.ambientSoundEnabledFlow,
        preferencesRepository.ambientWeatherFlow,
    ) { petalKey, milestone, showOverlay, soundEnabled, weather ->
        CelebrationSnapshot(petalKey, milestone, showOverlay, soundEnabled, weather)
    }

    private val growthAndStreakFlow = combine(
        streakCelebrationFlow,
        _treeGrowthPulseKey,
    ) { streakCel, growthPulseKey ->
        streakCel to growthPulseKey
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val chatSummaryFlow: StateFlow<ChatSummarySnapshot> = roomFlow
        .flatMapLatest { state ->
            if (state is RoomUiState.Ready) {
                chatMessagesHub.observeMessages(roomCode)
                    .map { messages ->
                        ChatSummarySnapshot(
                            latestMessage = messages.lastOrNull(),
                            unreadCount = messages.count { it.isUnreadFor(currentUserId) },
                        )
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing chat summary in $roomCode", firestoreError ?: error)
                        emit(ChatSummarySnapshot())
                    }
            } else {
                flowOf(ChatSummarySnapshot())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ChatSummarySnapshot(),
        )

    val uiState: StateFlow<TreeScreenState> = combine(
        roomFlow,
        clockAndActionFlow,
        celebrationFlow,
        growthAndStreakFlow,
        chatSummaryFlow,
    ) { roomUi, clock, cel, (streakCel, growthPulseKey), chatSummary ->
        val daysTogether = if (roomUi is RoomUiState.Ready) {
            computeDaysTogether(roomUi.room, clock.date)
        } else {
            1L
        }
        TreeScreenState(
            roomState = roomUi,
            currentUserId = currentUserId,
            currentTime = clock.time,
            todayDate = clock.date,
            isPressing = clock.pressing,
            bannerMessage = clock.banner,
            petalCelebrationKey = cel.petalKey,
            milestoneCelebration = cel.milestone,
            showMilestoneOverlay = cel.showOverlay,
            streakPulseKey = streakCel.pulseKey,
            streakCelebration = streakCel.event,
            showStreakCelebration = streakCel.visible,
            daysTogether = daysTogether,
            ambientSoundEnabled = cel.ambientSoundEnabled,
            ambientWeather = cel.ambientWeather,
            chatSummary = chatSummary,
            treeGrowthPulseKey = growthPulseKey,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = TreeScreenState(currentUserId = currentUserId),
    )

    init {
        startClockTicker()
        observeStageAndMilestones()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (true) {
                _currentTime.value = LocalTime.now()
                _todayDate.value = LocalDate.now()
                delay(CLOCK_POLL_MILLIS)
            }
        }
    }

    private fun observeStageAndMilestones() {
        viewModelScope.launch {
            roomFlow.collect { state ->
                if (state is RoomUiState.Missing || state is RoomUiState.NotMember) {
                    // Best-effort delete any location doc in the orphaned room before dropping the code.
                    runCatching { locationRepository?.stopSharing(roomCode) }
                        .onFailure { if (it is CancellationException) throw it }
                    activeRoomSink?.value = null
                    locationSharingController?.setSession(currentUserId, "", null)
                    locationSharingController?.resetWriteCursor()
                    preferencesRepository.clearRoomCode(currentUserId)
                }
                if (state is RoomUiState.Ready) {
                    val room = state.room
                    activeRoomSink?.value = room
                    val partnerUid = room.memberUids
                        .takeIf { it.size == 2 }
                        ?.firstOrNull { it != currentUserId }
                    locationSharingController?.setSession(
                        uid = currentUserId,
                        roomCode = room.roomCode.ifBlank { roomCode },
                        partnerUid = partnerUid,
                    )
                    val today = LocalDate.now()
                    val nowTime = LocalTime.now()
                    val stage = TreeConfig.stageForExp(room.totalExp)
                    val soundEnabled = preferencesRepository.ambientSoundEnabledFlow.first()
                    val weather = preferencesRepository.ambientWeatherFlow.first()
                    val lastStage = preferencesRepository.lastKnownStageFlow(currentUserId).first()

                    if (!playedMorningEntryAmbience && soundEnabled &&
                        (weather != AmbientWeather.AUTO || TreeConfig.isMorningAmbientTime(nowTime))
                    ) {
                        playedMorningEntryAmbience = true
                        ambientAudioEngine.playEntryAmbience(
                            stage = stage,
                            isMorning = TreeConfig.isMorningAmbientTime(nowTime),
                            weather = weather,
                        )
                    }

                    var triggeredCelebration = false
                    if (lastStage >= 0 && stage.index > lastStage) {
                        _petalCelebrationKey.value += 1
                        triggeredCelebration = true
                        _bannerMessage.value = "Selamat! Pohon naik ke tahap ${stage.subtitle} 🌸"
                        if (soundEnabled && TreeConfig.isMorningAmbientTime(nowTime)) {
                            ambientAudioEngine.playMorningWakeCelebration(stageUpOrBonus = true)
                        }
                    }
                    if (lastStage != stage.index) {
                        preferencesRepository.saveLastKnownStage(currentUserId, stage.index)
                    }

                    val effectiveStreak = room.effectiveStreak(today)
                    val daysTogether = computeDaysTogether(room, today)
                    preferencesRepository.updateCachedCoupleMetrics(currentUserId, effectiveStreak, daysTogether)

                    val milestone = TreeConfig.exactMilestoneForStreak(effectiveStreak)
                        ?: TreeConfig.highestMilestoneForStreak(effectiveStreak)
                    var openedMilestoneModal = false
                    if (milestone != null && effectiveStreak >= milestone.daysThreshold) {
                        val key = "${room.roomCode}_${milestone.daysThreshold}_$today"
                        val celebrated = preferencesRepository.lastMilestoneCelebratedKeyFlow(currentUserId).first()
                        if (celebrated != key) {
                            preferencesRepository.saveMilestoneCelebratedKey(currentUserId, key)
                            _milestoneCelebration.value = milestone
                            _showMilestoneOverlay.value = true
                            openedMilestoneModal = true
                        }
                    }

                    val lastSeenStreak = preferencesRepository.lastSeenStreakFlow(currentUserId).first()
                    val streakTransition = evaluateStreakTransition(lastSeenStreak, effectiveStreak)
                    if (streakTransition.nextKnownStreak != lastSeenStreak) {
                        preferencesRepository.saveLastSeenStreak(currentUserId, streakTransition.nextKnownStreak)
                    }
                    if (streakTransition.shouldCelebrate) {
                        val nextPulseKey = _streakPulseKey.value + 1
                        _streakPulseKey.value = nextPulseKey
                        if (!triggeredCelebration) {
                            _petalCelebrationKey.value += 1
                            triggeredCelebration = true
                            if (soundEnabled && TreeConfig.isMorningAmbientTime(nowTime)) {
                                ambientAudioEngine.playMorningWakeCelebration(stageUpOrBonus = true)
                            }
                        }
                        if (!openedMilestoneModal) {
                            _streakCelebration.value = StreakCelebrationEvent(
                                previousStreak = lastSeenStreak,
                                newStreak = effectiveStreak,
                                triggerKey = nextPulseKey,
                            )
                            _showStreakCelebration.value = true
                        }
                    }

                    val todayStr = today.toString()
                    val partner = room.partnerOf(currentUserId)
                    val partnerWakeDate = partner?.lastWakeDate.orEmpty()
                    val partnerJustCheckedIn = sessionRoomObserved &&
                        lastObservedPartnerWakeDate != todayStr &&
                        partnerWakeDate == todayStr
                    val expIncreased = sessionRoomObserved &&
                        lastObservedExp >= 0L &&
                        room.totalExp > lastObservedExp

                    if (partnerJustCheckedIn || expIncreased) {
                        _treeGrowthPulseKey.value += 1
                    }
                    if (partnerJustCheckedIn) {
                        if (!triggeredCelebration) {
                            _petalCelebrationKey.value += 1
                            if (soundEnabled && TreeConfig.isMorningAmbientTime(nowTime)) {
                                ambientAudioEngine.playMorningWakeCelebration(stageUpOrBonus = false)
                            }
                        }
                        if (!openedMilestoneModal && _bannerMessage.value == null) {
                            val partnerName = partner?.nickname?.ifBlank { "Pasangan" } ?: "Pasangan"
                            _bannerMessage.value = "$partnerName baru menyiram pohon! Pohon bertumbuh 🌱"
                        }
                    }

                    sessionRoomObserved = true
                    lastObservedPartnerWakeDate = partnerWakeDate
                    lastObservedExp = room.totalExp
                }
            }
        }
    }

    fun onTreeTapped() {
        val currentState = uiState.value
        if (!currentState.ambientSoundEnabled) return
        val stage = (currentState.roomState as? RoomUiState.Ready)
            ?.let { TreeConfig.stageForExp(it.room.totalExp) }
            ?: TreeConfig.stageForExp(0L)
        val isMorning = TreeConfig.isMorningAmbientTime(LocalTime.now())
        ambientAudioEngine.playTreeInteraction(
            stage = stage,
            isMorning = isMorning,
            weather = currentState.ambientWeather,
        )
    }

    fun toggleAmbientSound() {
        viewModelScope.launch {
            val next = !uiState.value.ambientSoundEnabled
            preferencesRepository.setAmbientSoundEnabled(next)
            if (next) {
                val weather = uiState.value.ambientWeather
                val stage = (uiState.value.roomState as? RoomUiState.Ready)
                    ?.let { TreeConfig.stageForExp(it.room.totalExp) }
                    ?: TreeConfig.stageForExp(0L)
                ambientAudioEngine.playTreeInteraction(
                    stage = stage,
                    isMorning = TreeConfig.isMorningAmbientTime(LocalTime.now()),
                    weather = weather,
                )
                _bannerMessage.value = when (weather) {
                    AmbientWeather.RAINY -> "Suara hujan diaktifkan 🌧️"
                    AmbientWeather.NIGHT -> "Suara malam diaktifkan 🌙"
                    AmbientWeather.AUTO -> "Suara alam pagi diaktifkan 🍃"
                }
            } else {
                ambientAudioEngine.releaseAll()
                _bannerMessage.value = "Suara suasana dimatikan 🔇"
            }
        }
    }

    fun pressWakeUp(journalNote: String, onSuccessClearNote: () -> Unit) {
        val nowTime = LocalTime.now()
        if (!TreeConfig.isWithinWakeWindow(nowTime)) {
            _bannerMessage.value = "Jendela bangun aktif pukul 04:00–10:00 ya ☀️"
            return
        }
        viewModelScope.launch {
            _isPressing.value = true
            _bannerMessage.value = null
            val result = roomRepository.pressWakeUp(
                roomCode = roomCode,
                journalMessage = journalNote,
                today = LocalDate.now(),
            )
            _isPressing.value = false
            result
                .onSuccess { outcome ->
                    onSuccessClearNote()
                    val stageUp = outcome.newStage.index > outcome.previousStage.index
                    if (stageUp || outcome.unlockedBothBonus) {
                        _petalCelebrationKey.value += 1
                    }
                    if (uiState.value.ambientSoundEnabled && TreeConfig.isMorningAmbientTime(nowTime)) {
                        ambientAudioEngine.playMorningWakeCelebration(
                            stageUpOrBonus = stageUp || outcome.unlockedBothBonus,
                        )
                    }
                    _bannerMessage.value = when {
                        stageUp -> "Pohon tumbuh jadi ${outcome.newStage.subtitle}! +${outcome.gainedExp} EXP 🌸"
                        outcome.unlockedBothBonus -> "Keduanya bangun! +${outcome.gainedExp} EXP (+1 bonus) 💕"
                        else -> "Selamat pagi! +${outcome.gainedExp} EXP untuk pohon kalian 🌱"
                    }
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Gagal menyiram pohon."
                }
        }
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    fun dismissMilestoneOverlay() {
        _showMilestoneOverlay.value = false
    }

    fun dismissStreakCelebration() {
        _showStreakCelebration.value = false
    }

    fun clearMissingRoom() {
        viewModelScope.launch {
            runCatching { locationRepository?.stopSharing(roomCode) }
                .onFailure { if (it is CancellationException) throw it }
            activeRoomSink?.value = null
            locationSharingController?.setSession(currentUserId, "", null)
            locationSharingController?.resetWriteCursor()
            preferencesRepository.clearRoomCode(currentUserId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        ambientAudioEngine.releaseAll()
    }

    private fun computeDaysTogether(room: Room, today: LocalDate): Long {
        val createdDate = room.createdAt
            ?.toDate()
            ?.toInstant()
            ?.atZone(ZoneId.systemDefault())
            ?.toLocalDate()
            ?: return 1L
        return (ChronoUnit.DAYS.between(createdDate, today) + 1L).coerceAtLeast(1L)
    }

    private data class ClockActionSnapshot(
        val time: LocalTime,
        val date: LocalDate,
        val pressing: Boolean,
        val banner: String?,
    )

    private data class CelebrationSnapshot(
        val petalKey: Int,
        val milestone: StreakMilestone?,
        val showOverlay: Boolean,
        val ambientSoundEnabled: Boolean,
        val ambientWeather: AmbientWeather,
    )

    private data class StreakCelebrationSnapshot(
        val pulseKey: Int,
        val event: StreakCelebrationEvent?,
        val visible: Boolean,
    )

    private companion object {
        const val TAG = "TreeVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val CLOCK_POLL_MILLIS = 15_000L
    }
}
