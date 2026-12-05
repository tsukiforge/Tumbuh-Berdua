package com.Tumbuhbersama.ui.tree

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.Tumbuhbersama.TumbuhBerduaApp
import com.Tumbuhbersama.audio.RoomAmbiencePlayer
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.location.LocationSharingStatus
import com.Tumbuhbersama.location.hasAnyLocationPermission
import com.Tumbuhbersama.location.hasConsentForCurrentPartner
import com.Tumbuhbersama.location.isLocationServicesEnabled
import com.Tumbuhbersama.location.resolveLocationSharingStatus
import com.Tumbuhbersama.notifications.NotificationPermissionState
import com.Tumbuhbersama.notifications.computeNotificationPermissionState
import com.Tumbuhbersama.ui.components.FallingPetalsOverlay
import com.Tumbuhbersama.ui.components.MilestoneCelebrationOverlay
import com.Tumbuhbersama.ui.components.StreakCelebrationOverlay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.LocalTime

private const val TREE_TAB_FADE_MS = 200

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
    var activeTab by rememberSaveable { mutableStateOf(TreeHomeTab.TREE) }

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
        TreeScreenScaffold(
            roomCode = roomCode,
            state = state,
            activeTab = activeTab,
            onSelectTab = { activeTab = it },
            isLocationSharingActive = isLocationSharingActive,
            journalDraft = journalDraft,
            onJournalDraftChange = { input ->
                journalDraft = input.take(RoomRepository.MAX_JOURNAL_CHARS)
            },
            snackbarHostState = snackbarHostState,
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
            onClearMissingRoom = {
                viewModel.clearMissingRoom()
                onRoomUnavailable()
            },
        )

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
internal fun TreeScreenScaffold(
    roomCode: String,
    state: TreeScreenState,
    activeTab: TreeHomeTab,
    onSelectTab: (TreeHomeTab) -> Unit,
    isLocationSharingActive: Boolean,
    journalDraft: String,
    onJournalDraftChange: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    onCopyCode: (String) -> Unit,
    onTreeTap: () -> Unit,
    onToggleAmbientSound: () -> Unit,
    onPressWakeUp: () -> Unit,
    onUpgradeMessage: (String) -> Unit,
    onOpenChat: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearMissingRoom: () -> Unit,
    modifier: Modifier = Modifier,
    upgradeBanner: (@Composable () -> Unit)? = null,
) {
    val isReady = state.roomState is RoomUiState.Ready
    BackHandler(enabled = isReady && activeTab != TreeHomeTab.TREE) {
        onSelectTab(TreeHomeTab.TREE)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isReady) {
                TreeBottomNavigationBar(
                    activeTab = activeTab,
                    unreadChatCount = state.chatSummary.unreadCount,
                    onSelectTab = onSelectTab,
                    onOpenChat = onOpenChat,
                    onOpenMap = onOpenMap,
                )
            }
        },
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
                        onBackHome = onClearMissingRoom,
                    )
                }

                RoomUiState.Missing -> {
                    MissingRoomView(
                        roomCode = roomCode,
                        onBackHome = onClearMissingRoom,
                    )
                }

                is RoomUiState.Error -> {
                    ErrorRoomView(
                        message = roomUi.message,
                        onLeaveRoom = onClearMissingRoom,
                    )
                }

                is RoomUiState.Ready -> {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            fadeIn(tween(TREE_TAB_FADE_MS)) togetherWith
                                fadeOut(tween(TREE_TAB_FADE_MS))
                        },
                        label = "tree_home_tab_transition",
                    ) { tab ->
                        when (tab) {
                            TreeHomeTab.TREE -> TreeMainTabContent(
                                room = roomUi.room,
                                currentUserId = state.currentUserId,
                                currentTime = state.currentTime,
                                todayDate = state.todayDate,
                                streakPulseKey = state.streakPulseKey,
                                treeGrowthPulseKey = state.treeGrowthPulseKey,
                                isPressing = state.isPressing,
                                ambientSoundEnabled = state.ambientSoundEnabled,
                                ambientWeather = state.ambientWeather,
                                chatSummary = state.chatSummary,
                                isLocationSharingActive = isLocationSharingActive,
                                journalDraft = journalDraft,
                                onJournalDraftChange = onJournalDraftChange,
                                onCopyCode = onCopyCode,
                                onTreeTap = onTreeTap,
                                onToggleAmbientSound = onToggleAmbientSound,
                                onPressWakeUp = onPressWakeUp,
                                onOpenChat = onOpenChat,
                                onOpenMap = onOpenMap,
                                onOpenProfile = onOpenProfile,
                                onOpenSettings = onOpenSettings,
                            )

                            TreeHomeTab.JOURNAL -> TreeJournalTabContent(
                                room = roomUi.room,
                                todayDate = state.todayDate,
                                daysTogether = state.daysTogether,
                                ambientSoundEnabled = state.ambientSoundEnabled,
                                isLocationSharingActive = isLocationSharingActive,
                                onCopyCode = onCopyCode,
                                onToggleAmbientSound = onToggleAmbientSound,
                                onOpenProfile = onOpenProfile,
                                onOpenSettings = onOpenSettings,
                                onUpgradeMessage = onUpgradeMessage,
                                upgradeBanner = upgradeBanner ?: {
                                    com.Tumbuhbersama.ui.components.AnonymousUpgradeBanner(
                                        onUpgradeMessage = onUpgradeMessage,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
