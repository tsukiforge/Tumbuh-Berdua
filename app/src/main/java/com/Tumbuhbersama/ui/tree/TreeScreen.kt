package com.Tumbuhbersama.ui.tree

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.Tumbuhbersama.TumbuhBerduaApp
import com.Tumbuhbersama.audio.RoomAmbiencePlayer
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.ChatSummarySnapshot
import com.Tumbuhbersama.data.model.JournalEntry
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.location.LocationSharingStatus
import com.Tumbuhbersama.location.hasAnyLocationPermission
import com.Tumbuhbersama.location.hasConsentForCurrentPartner
import com.Tumbuhbersama.location.isLocationServicesEnabled
import com.Tumbuhbersama.location.resolveLocationSharingStatus
import com.Tumbuhbersama.notifications.NotificationPermissionState
import com.Tumbuhbersama.notifications.computeNotificationPermissionState
import com.Tumbuhbersama.ui.components.AnonymousUpgradeBanner
import com.Tumbuhbersama.ui.components.BotanicalTreeWindow
import com.Tumbuhbersama.ui.components.FallingPetalsOverlay
import com.Tumbuhbersama.ui.components.MilestoneBadgeCard
import com.Tumbuhbersama.ui.components.MilestoneCelebrationOverlay
import com.Tumbuhbersama.ui.components.PairRhythmRow
import com.Tumbuhbersama.ui.components.StreakCelebrationOverlay
import com.Tumbuhbersama.ui.components.WakeTimelineBar
import com.Tumbuhbersama.ui.theme.AvatarPastels
import com.Tumbuhbersama.ui.theme.BotanicalSerifFamily
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun TreeScreen(
    roomCode: String,
    viewModel: TreeViewModel,
    onOpenChat: () -> Unit,
    onOpenMap: () -> Unit = {},
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onRoomUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var journalDraft by rememberSaveable { mutableStateOf("") }

    val prefsRepository = remember(context) {
        (context.applicationContext as? TumbuhBerduaApp)?.container?.preferencesRepository
            ?: UserPreferencesRepository(context.applicationContext)
    }
    val locationController = remember(context) {
        (context.applicationContext as? TumbuhBerduaApp)?.container?.locationSharingController
    }

    val locationSharingEnabled by prefsRepository.locationSharingEnabledFlow(state.currentUserId)
        .collectAsStateWithLifecycle(initialValue = false)
    val locationSharingPaused by prefsRepository.locationSharingPausedFlow(state.currentUserId)
        .collectAsStateWithLifecycle(initialValue = false)
    val locationConsentShown by prefsRepository.locationConsentShownFlow(state.currentUserId)
        .collectAsStateWithLifecycle(initialValue = false)
    val locationConsentPartnerUid by prefsRepository.locationConsentPartnerUidFlow(state.currentUserId)
        .collectAsStateWithLifecycle(initialValue = "")
    val locationOneTimeNotice by (locationController?.oneTimeNotice ?: flowOf(null))
        .collectAsStateWithLifecycle(initialValue = null)
    var hasLocationPermission by remember(context) {
        mutableStateOf(hasAnyLocationPermission(context))
    }
    var locationServicesOn by remember(context) {
        mutableStateOf(isLocationServicesEnabled(context))
    }
    val currentPartnerUid = (state.roomState as? RoomUiState.Ready)
        ?.room
        ?.memberUids
        ?.takeIf { it.size == 2 }
        ?.firstOrNull { it != state.currentUserId }
    val hasPartnerConsent = hasConsentForCurrentPartner(
        consentShown = locationConsentShown,
        consentedPartnerUid = locationConsentPartnerUid,
        currentPartnerUid = currentPartnerUid,
    )
    val isLocationSharingActive = resolveLocationSharingStatus(
        enabled = locationSharingEnabled,
        paused = locationSharingPaused,
        hasPermission = hasLocationPermission,
        locationServicesEnabled = locationServicesOn,
        hasPartner = !currentPartnerUid.isNullOrBlank(),
        hasConsentForPartner = hasPartnerConsent,
    ) == LocationSharingStatus.ACTIVE

    // Request Android 13+ notification permission gently at most once when CanAsk,
    // and track the persisted DataStore flag so permanent denial is respected.
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        scope.launch {
            prefsRepository.setNotifPermissionAsked(true)
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasAskedBefore = prefsRepository.getNotifPermissionAskedOnce()
            val permissionState = computeNotificationPermissionState(context, hasAskedBefore)
            if (!hasAskedBefore && permissionState == NotificationPermissionState.CanAsk) {
                prefsRepository.setNotifPermissionAsked(true)
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(state.bannerMessage) {
        val msg = state.bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    // Loop the bundled ambience track while the room is open and sound is enabled.
    val ambiencePlayer = remember(context) { RoomAmbiencePlayer(context) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(locationOneTimeNotice, lifecycleOwner) {
        val notice = locationOneTimeNotice
        if (!notice.isNullOrBlank()) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                snackbarHostState.showSnackbar(notice)
                locationController?.consumeOneTimeNotice()
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> ambiencePlayer.pause()
                Lifecycle.Event.ON_START -> ambiencePlayer.resume()
                Lifecycle.Event.ON_RESUME -> {
                    hasLocationPermission = hasAnyLocationPermission(context)
                    locationServicesOn = isLocationServicesEnabled(context)
                    (context.applicationContext as? TumbuhBerduaApp)
                        ?.container
                        ?.locationSharingController
                        ?.refreshEnvironmentState()
                    scope.launch {
                        val hasAskedBefore = prefsRepository.getNotifPermissionAskedOnce()
                        computeNotificationPermissionState(context, hasAskedBefore)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            ambiencePlayer.release()
        }
    }

    LaunchedEffect(
        state.roomState,
        state.ambientSoundEnabled,
        state.ambientWeather,
        state.currentTime.hour,
    ) {
        if (state.roomState is RoomUiState.Ready && state.ambientSoundEnabled) {
            ambiencePlayer.play(
                weather = state.ambientWeather,
                isMorning = TreeConfig.isMorningAmbientTime(state.currentTime),
            )
        } else {
            ambiencePlayer.stop()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                when (val roomUi = state.roomState) {
                    RoomUiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Menyambungkan ke pohon kalian...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    RoomUiState.NotMember -> {
                        NotMemberRoomView(
                            roomCode = roomCode,
                            onBackHome = {
                                viewModel.clearMissingRoom()
                                onRoomUnavailable()
                            },
                        )
                    }

                    RoomUiState.Missing -> {
                        MissingRoomView(
                            roomCode = roomCode,
                            onBackHome = {
                                viewModel.clearMissingRoom()
                                onRoomUnavailable()
                            },
                        )
                    }

                    is RoomUiState.Error -> {
                        ErrorRoomView(
                            message = roomUi.message,
                            onLeaveRoom = {
                                viewModel.clearMissingRoom()
                                onRoomUnavailable()
                            },
                        )
                    }

                    is RoomUiState.Ready -> {
                        TreeMainContent(
                            room = roomUi.room,
                            currentUserId = state.currentUserId,
                            currentTime = state.currentTime,
                            todayDate = state.todayDate,
                            daysTogether = state.daysTogether,
                            streakPulseKey = state.streakPulseKey,
                            treeGrowthPulseKey = state.treeGrowthPulseKey,
                            isPressing = state.isPressing,
                            ambientSoundEnabled = state.ambientSoundEnabled,
                            ambientWeather = state.ambientWeather,
                            chatSummary = state.chatSummary,
                            isLocationSharingActive = isLocationSharingActive,
                            journalDraft = journalDraft,
                            onJournalDraftChange = { input ->
                                journalDraft = input.take(RoomRepository.MAX_JOURNAL_CHARS)
                            },
                            onCopyCode = { code ->
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Kode Ruangan", code))
                                scope.launch {
                                    snackbarHostState.showSnackbar("Kode $code disalin!")
                                }
                            },
                            onTreeTap = viewModel::onTreeTapped,
                            onToggleAmbientSound = viewModel::toggleAmbientSound,
                            onPressWakeUp = {
                                viewModel.pressWakeUp(
                                    journalNote = journalDraft,
                                    onSuccessClearNote = { journalDraft = "" },
                                )
                            },
                            onUpgradeMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onOpenChat = onOpenChat,
                            onOpenMap = onOpenMap,
                            onOpenProfile = onOpenProfile,
                            onOpenSettings = onOpenSettings,
                        )
                    }
                }
            }
        }

        FallingPetalsOverlay(triggerKey = state.petalCelebrationKey)

        StreakCelebrationOverlay(
            event = state.streakCelebration,
            visible = state.showStreakCelebration,
            onDismiss = viewModel::dismissStreakCelebration,
        )

        MilestoneCelebrationOverlay(
            milestone = state.milestoneCelebration,
            visible = state.showMilestoneOverlay,
            onDismiss = viewModel::dismissMilestoneOverlay,
        )
    }
}

@Composable
private fun TreeMainContent(
    room: Room,
    currentUserId: String,
    currentTime: LocalTime,
    todayDate: LocalDate,
    daysTogether: Long,
    streakPulseKey: Int,
    treeGrowthPulseKey: Int,
    isPressing: Boolean,
    ambientSoundEnabled: Boolean,
    ambientWeather: AmbientWeather,
    chatSummary: ChatSummarySnapshot,
    isLocationSharingActive: Boolean,
    journalDraft: String,
    onJournalDraftChange: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onTreeTap: () -> Unit,
    onToggleAmbientSound: () -> Unit,
    onPressWakeUp: () -> Unit,
    onUpgradeMessage: (String) -> Unit,
    onOpenChat: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val stage = TreeConfig.stageForExp(room.totalExp)
    val stageProgress by animateFloatAsState(
        targetValue = TreeConfig.progressToNextStage(room.totalExp),
        animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
        label = "exp_progress",
    )
    val animatedExp by animateIntAsState(
        targetValue = room.totalExp.toInt(),
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "exp_counter",
    )
    val todayStr = todayDate.toString()
    val me = room.memberOf(currentUserId)
    val partner = room.partnerOf(currentUserId)
    val alreadyPressedToday = me?.lastWakeDate == todayStr
    val partnerAwakeToday = partner?.lastWakeDate == todayStr
    val inWakeWindow = TreeConfig.isWithinWakeWindow(currentTime)
    val canPressNow = !alreadyPressedToday && inWakeWindow && !isPressing
    val effectiveStreak = room.effectiveStreak(todayDate)
    val activeMilestone = TreeConfig.highestMilestoneForStreak(effectiveStreak)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Editorial header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "BOTANICA FAJAR · RUANG ${room.roomCode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "tumbuh berdua",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onCopyCode(room.roomCode) }
                        .testTag("copy_room_code_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = room.roomCode,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Salin kode ruangan",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onToggleAmbientSound,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ambient_sound_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (ambientSoundEnabled) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = if (ambientSoundEnabled) {
                            "Matikan suara alam"
                        } else {
                            "Nyalakan suara alam"
                        },
                        tint = if (ambientSoundEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("tree_profile_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = "Profil akun",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("tree_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Pengaturan",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        AnimatedVisibility(visible = isLocationSharingActive) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenSettings)
                    .testTag("tree_location_sharing_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Lokasimu dibagikan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        // 00..24 Wake Window Timeline Bar
        WakeTimelineBar(currentTime = currentTime)

        // Hero Arched Botanical Tree Window
        BotanicalTreeWindow(
            stage = stage,
            currentTime = currentTime,
            ambientWeather = ambientWeather,
            totalExp = room.totalExp,
            meAwakeToday = alreadyPressedToday,
            partnerAwakeToday = partnerAwakeToday,
            growthPulseKey = treeGrowthPulseKey,
            onTreeTap = onTreeTap,
            modifier = Modifier
                .width(216.dp)
                .height(310.dp),
        )

        if (ambientSoundEnabled &&
            (ambientWeather != AmbientWeather.AUTO || TreeConfig.isMorningAmbientTime(currentTime))
        ) {
            val hintText = when (ambientWeather) {
                AmbientWeather.RAINY -> "Ketuk pohon untuk suara gerimis & rintik hujan 🌧️"
                AmbientWeather.NIGHT -> "Ketuk pohon untuk suara angin malam & jangkrik 🌙"
                AmbientWeather.AUTO -> "Ketuk pohon untuk semilir daun & kicau pagi 🍃"
            }
            Text(
                text = hintText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        // Stage & EXP Progress Card
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stage.roman,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stage.label,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = BotanicalSerifFamily,
                    fontStyle = FontStyle.Italic,
                ),
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = if (stage.nextStageExp != null) {
                    "EXP $animatedExp / ${stage.nextStageExp} · ${stage.subtitle}"
                } else {
                    "EXP $animatedExp · ${stage.subtitle}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LinearProgressIndicator(
                progress = { stageProgress },
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        // Two-member avatar rhythm + streak
        PairRhythmRow(
            me = me,
            partner = partner,
            todayDate = todayStr,
            streak = effectiveStreak,
            streakPulseKey = streakPulseKey,
        )

        // Private Couple Chat Entry Card
        CoupleChatEntryCard(
            partnerNickname = partner?.nickname,
            currentUserId = currentUserId,
            chatSummary = chatSummary,
            onOpenChat = onOpenChat,
        )

        // Peta Kita Map Entry Card
        CoupleMapEntryCard(
            onOpenMap = onOpenMap,
        )

        // Milestones visual badge
        MilestoneBadgeCard(
            milestone = activeMilestone,
            daysTogether = daysTogether,
            currentStreak = effectiveStreak,
        )

        AnonymousUpgradeBanner(onUpgradeMessage = onUpgradeMessage)

        // Wake-Up Action + Optional 100-char Shared Journal Input
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedVisibility(visible = !alreadyPressedToday && inWakeWindow) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = journalDraft,
                            onValueChange = onJournalDraftChange,
                            label = { Text("Catatan pagi singkat (opsional)") },
                            placeholder = { Text("Misal: Semangat hari ini ya!") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            },
                            supportingText = {
                                Text(
                                    text = "${journalDraft.length}/${RoomRepository.MAX_JOURNAL_CHARS}",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.End,
                                )
                            },
                            maxLines = 2,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("journal_note_input"),
                        )
                    }
                }

                Button(
                    onClick = onPressWakeUp,
                    enabled = canPressNow,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("aku_bangun_button"),
                ) {
                    if (isPressing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (alreadyPressedToday) "Sudah Bangun Hari Ini 🌱" else "Aku Bangun! ☀️",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }

                if (!canPressNow && !isPressing) {
                    val gentleHint = when {
                        alreadyPressedToday && partner?.lastWakeDate == todayStr ->
                            "Kalian berdua sudah menyiram pohon hari ini (+3 EXP) 💕"
                        alreadyPressedToday ->
                            "Kamu sudah menyiram pohon pagi ini. Menunggu pasangan bangun 🌱"
                        currentTime.isBefore(LocalTime.of(TreeConfig.WAKE_WINDOW_START_HOUR, 0)) ->
                            "Pohon masih tidur nyenyak 🌙 Kembali lagi pukul 04.00–10.00 ya."
                        else ->
                            "Matahari sudah tinggi 🌤️ Ayo bangun pagi lagi besok jam 04.00–10.00!"
                    }
                    Text(
                        text = gentleHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Shared Journal Recent Entries Section
        SharedJournalSection(
            entries = room.journalEntries.asReversed(),
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CoupleChatEntryCard(
    partnerNickname: String?,
    currentUserId: String,
    chatSummary: ChatSummarySnapshot,
    onOpenChat: () -> Unit,
) {
    val partnerLabel = partnerNickname?.ifBlank { null } ?: "Pasangan"
    val latest = chatSummary.latestMessage
    val previewText = when {
        latest == null -> "Sapa $partnerLabel lewat obrolan pribadi berdua"
        latest.isFrom(currentUserId) -> "Kamu: ${latest.text}"
        else -> "${latest.senderNickname.ifBlank { partnerLabel }}: ${latest.text}"
    }

    Surface(
        onClick = onOpenChat,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (chatSummary.unreadCount > 0) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("couple_chat_entry_card"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubbleOutline,
                    contentDescription = "Obrolan berdua",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Obrolan Berdua",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (chatSummary.unreadCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.testTag("couple_chat_unread_badge"),
                        ) {
                            Text(
                                text = if (chatSummary.unreadCount > 99) "99+" else "${chatSummary.unreadCount} baru",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Buka obrolan",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CoupleMapEntryCard(
    onOpenMap: () -> Unit,
) {
    Surface(
        onClick = onOpenMap,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tree_open_map_button"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = "Peta Kita",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Peta Kita",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Lihat jarak dan lokasi terakhir berdua",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Buka Peta Kita",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SharedJournalSection(
    entries: List<JournalEntry>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Catatan Pagi Berdua",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (entries.isEmpty()) {
                Text(
                    text = "Belum ada catatan pagi. Tulis pesan singkat saat menekan Aku Bangun! 🌱",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                entries.take(8).forEach { entry ->
                    JournalEntryRow(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun JournalEntryRow(entry: JournalEntry) {
    val swatch = AvatarPastels[entry.avatarColorIndex.toInt().coerceIn(0, AvatarPastels.lastIndex)]
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(swatch),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entry.nickname,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = entry.date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = entry.message,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun NotMemberRoomView(
    roomCode: String,
    onBackHome: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Kamu bukan anggota ruangan $roomCode",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Ruangan ini milik akun lain di perangkat ini. Masuk dengan kode ruangan yang benar atau buat ruangan baru untuk akunmu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onBackHome,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.testTag("not_member_room_back_button"),
                ) {
                    Text("Kembali ke Beranda")
                }
            }
        }
    }
}

@Composable
private fun MissingRoomView(
    roomCode: String,
    onBackHome: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Ruangan $roomCode tidak ditemukan",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Ruangan mungkin sudah dihapus atau kamu keluar dari ruangan tersebut.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onBackHome,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.testTag("missing_room_back_button"),
                ) {
                    Text("Kembali ke Beranda")
                }
            }
        }
    }
}

@Composable
private fun ErrorRoomView(
    message: String,
    onLeaveRoom: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Tidak dapat membuka ruangan",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TextButton(
                    onClick = onLeaveRoom,
                    modifier = Modifier.testTag("error_room_back_button"),
                ) {
                    Text("Kembali ke Beranda")
                }
            }
        }
    }
}
