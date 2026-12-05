package com.Tumbuhbersama.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.Tumbuhbersama.location.LOCATION_RUNTIME_PERMISSIONS
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.computeLocationPermissionState
import com.Tumbuhbersama.location.hasAnyLocationPermission
import com.Tumbuhbersama.location.isLocationServicesEnabled
import com.Tumbuhbersama.location.openAppDetailsSettings
import com.Tumbuhbersama.location.openLocationSettings
import com.Tumbuhbersama.ui.auth.deleteAccount
import com.Tumbuhbersama.ui.auth.signOut

private const val SETTINGS_TRANSITION_ENTER_MS = 220
private const val SETTINGS_TRANSITION_EXIT_MS = 180

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onLeftRoom: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
    initialSection: SettingsSection = SettingsSection.HUB,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var activeSection by rememberSaveable { mutableStateOf(initialSection) }
    var nicknameDraft by rememberSaveable { mutableStateOf("") }
    var nickInitialized by rememberSaveable { mutableStateOf(false) }
    var showDeleteAccountDialog by rememberSaveable { mutableStateOf(false) }
    var showLocationConsentDialog by rememberSaveable { mutableStateOf(false) }
    var showLocationServicesDialog by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val openExternalLink: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.markNotificationPermissionAsked(context)
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.markLocationPermissionAsked(context)
        if (hasAnyLocationPermission(context)) {
            viewModel.enableLocationSharing(context)
            if (!isLocationServicesEnabled(context)) {
                showLocationServicesDialog = true
            }
        } else {
            val nextPermState = computeLocationPermissionState(context, hasAskedBefore = true)
            if (nextPermState == LocationPermissionState.PermanentlyDenied) {
                viewModel.reportStatus(
                    "Izin lokasi ditolak permanen. Buka Pengaturan Aplikasi untuk mengaktifkannya.",
                )
            } else {
                viewModel.reportStatus(
                    "Izin lokasi diperlukan untuk membagikan posisimu ke pasangan.",
                )
            }
        }
    }

    val startLocationEnableFlow: () -> Unit = {
        val currentPermState = computeLocationPermissionState(
            context = context,
            hasAskedBefore = state.locationPermissionAsked,
        )
        when (currentPermState) {
            LocationPermissionState.Granted -> {
                viewModel.enableLocationSharing(context)
                if (!isLocationServicesEnabled(context)) {
                    showLocationServicesDialog = true
                }
            }

            LocationPermissionState.CanAsk -> {
                viewModel.markLocationPermissionAsked(context)
                locationPermissionLauncher.launch(LOCATION_RUNTIME_PERMISSIONS)
            }

            LocationPermissionState.PermanentlyDenied -> {
                viewModel.reportStatus(
                    "Izin lokasi ditolak permanen. Ketuk 'Buka Pengaturan Aplikasi' di kartu Berbagi Lokasi.",
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshDiagnostics(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDiagnostics(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(state.nickname) {
        if (!nickInitialized && state.nickname.isNotBlank()) {
            nicknameDraft = state.nickname
            nickInitialized = true
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(state.locationOneTimeNotice, lifecycleOwner) {
        val notice = state.locationOneTimeNotice
        if (!notice.isNullOrBlank()) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                snackbarHostState.showSnackbar(notice)
                viewModel.consumeLocationOneTimeNotice()
            }
        }
    }

    if (showLocationConsentDialog) {
        LocationConsentDialog(
            onDismiss = { showLocationConsentDialog = false },
            onAgree = {
                showLocationConsentDialog = false
                if (state.partnerUid.isBlank()) {
                    viewModel.reportStatus("Menunggu pasangan bergabung di ruangan sebelum membagikan lokasi.")
                } else {
                    viewModel.markLocationConsentAgreed(context, state.partnerUid)
                    startLocationEnableFlow()
                }
            },
        )
    }

    if (showLocationServicesDialog) {
        LocationServicesOffDialog(
            onDismiss = { showLocationServicesDialog = false },
            onOpenLocationSettings = {
                showLocationServicesDialog = false
                openLocationSettings(context)
            },
        )
    }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmDialog(
            isBusy = state.isDeletingAccount,
            onDismiss = { showDeleteAccountDialog = false },
            onConfirm = {
                deleteAccount(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onBeforeDelete = { viewModel.purgeAccountData() },
                    onDeleted = {
                        showDeleteAccountDialog = false
                        onSignedOut()
                    },
                    onError = { message ->
                        showDeleteAccountDialog = false
                        viewModel.reportStatus(message)
                    },
                )
            },
        )
    }

    val summaries = remember(state) { mapSettingsHubSummaries(state) }

    SettingsScreenScaffold(
        state = state,
        summaries = summaries,
        activeSection = activeSection,
        onSectionChange = { activeSection = it },
        nicknameDraft = nicknameDraft,
        onNicknameDraftChange = { nicknameDraft = it },
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onOpenProfile = onOpenProfile,
        onSaveNickname = { viewModel.updateNickname(nicknameDraft) },
        onLeaveRoom = { viewModel.leaveRoom(onLeftRoom) },
        onSignOut = {
            signOut(
                credentialManager = credentialManager,
                scope = scope,
                onSignOutComplete = onSignedOut,
            )
        },
        onRequestDeleteAccount = { showDeleteAccountDialog = true },
        onToggleAmbientSound = viewModel::toggleAmbientSound,
        onSelectAmbientWeather = viewModel::selectAmbientWeather,
        onPreviewMorningAmbience = viewModel::previewMorningAmbience,
        onLocationSwitchChanged = { checked ->
            if (checked) {
                if (state.partnerUid.isBlank()) {
                    viewModel.reportStatus(
                        "Menunggu pasangan bergabung di ruangan sebelum membagikan lokasi.",
                    )
                } else if (!state.hasPartnerConsent) {
                    showLocationConsentDialog = true
                } else {
                    startLocationEnableFlow()
                }
            } else {
                viewModel.disableLocationSharingAndDelete()
            }
        },
        onSelectLocationPrecision = viewModel::selectLocationPrecision,
        onToggleLocationPause = {
            if (state.locationSharingPaused) {
                if (state.partnerUid.isBlank()) {
                    viewModel.reportStatus(
                        "Menunggu pasangan bergabung di ruangan sebelum melanjutkan.",
                    )
                } else if (!state.hasPartnerConsent) {
                    showLocationConsentDialog = true
                } else {
                    viewModel.toggleLocationPause(context)
                }
            } else {
                viewModel.toggleLocationPause(context)
            }
        },
        onStopAndDeleteLocation = viewModel::disableLocationSharingAndDelete,
        onRequestLocationPermissionOrConsent = {
            if (state.partnerUid.isBlank()) {
                viewModel.reportStatus(
                    "Menunggu pasangan bergabung di ruangan sebelum membagikan lokasi.",
                )
            } else if (!state.hasPartnerConsent) {
                showLocationConsentDialog = true
            } else {
                startLocationEnableFlow()
            }
        },
        onOpenAppDetailsSettings = { openAppDetailsSettings(context) },
        onOpenLocationSettings = { openLocationSettings(context) },
        onRequestPostNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onMarkNotificationPermissionAsked = {
            viewModel.markNotificationPermissionAsked(context)
        },
        onToggleReminder = viewModel::toggleReminder,
        onReportStatus = viewModel::reportStatus,
        onSendTestNotifications = { viewModel.sendTestNotifications(context) },
        onOpenBatterySettings = { openAppBatterySettings(context) },
        onOpenExternalLink = openExternalLink,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreenScaffold(
    state: SettingsUiState,
    summaries: SettingsHubSummaries,
    activeSection: SettingsSection,
    onSectionChange: (SettingsSection) -> Unit,
    nicknameDraft: String,
    onNicknameDraftChange: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onSaveNickname: () -> Unit,
    onLeaveRoom: () -> Unit,
    onSignOut: () -> Unit,
    onRequestDeleteAccount: () -> Unit,
    onToggleAmbientSound: (Boolean) -> Unit,
    onSelectAmbientWeather: (com.Tumbuhbersama.config.AmbientWeather) -> Unit,
    onPreviewMorningAmbience: () -> Unit,
    onLocationSwitchChanged: (Boolean) -> Unit,
    onSelectLocationPrecision: (com.Tumbuhbersama.data.model.LocationPrecision) -> Unit,
    onToggleLocationPause: () -> Unit,
    onStopAndDeleteLocation: () -> Unit,
    onRequestLocationPermissionOrConsent: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onMarkNotificationPermissionAsked: () -> Unit,
    onToggleReminder: (com.Tumbuhbersama.notifications.ReminderSlot, Boolean) -> Unit,
    onReportStatus: (String) -> Unit,
    onSendTestNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenExternalLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    BackHandler(enabled = activeSection != SettingsSection.HUB) {
        onSectionChange(SettingsSection.HUB)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = activeSection.title,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.testTag("settings_topbar_title"),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (activeSection == SettingsSection.HUB) {
                                onNavigateBack()
                            } else {
                                onSectionChange(SettingsSection.HUB)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        AnimatedContent(
            targetState = activeSection,
            transitionSpec = {
                val forward = targetState != SettingsSection.HUB && initialState == SettingsSection.HUB
                if (forward) {
                    (slideInHorizontally(tween(SETTINGS_TRANSITION_ENTER_MS)) { it / 5 } +
                        fadeIn(tween(SETTINGS_TRANSITION_ENTER_MS)))
                        .togetherWith(
                            slideOutHorizontally(tween(SETTINGS_TRANSITION_EXIT_MS)) { -it / 6 } +
                                fadeOut(tween(SETTINGS_TRANSITION_EXIT_MS)),
                        )
                } else {
                    (slideInHorizontally(tween(SETTINGS_TRANSITION_ENTER_MS)) { -it / 5 } +
                        fadeIn(tween(SETTINGS_TRANSITION_ENTER_MS)))
                        .togetherWith(
                            slideOutHorizontally(tween(SETTINGS_TRANSITION_EXIT_MS)) { it / 6 } +
                                fadeOut(tween(SETTINGS_TRANSITION_EXIT_MS)),
                        )
                }
            },
            label = "settings_section_transition",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { section ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp),
                ) {
                    when (section) {
                        SettingsSection.HUB -> SettingsHubContent(
                            summaries = summaries,
                            onSelectSection = onSectionChange,
                        )

                        SettingsSection.PROFILE_ROOM -> ProfileRoomSubScreen(
                            state = state,
                            nicknameDraft = nicknameDraft,
                            onNicknameDraftChange = onNicknameDraftChange,
                            onOpenProfile = onOpenProfile,
                            onSaveNickname = onSaveNickname,
                            onLeaveRoom = onLeaveRoom,
                            onSignOut = onSignOut,
                            onRequestDeleteAccount = onRequestDeleteAccount,
                        )

                        SettingsSection.LOCATION -> Column(modifier = Modifier.fillMaxWidth()) {
                            LocationSharingCard(
                                roomCode = state.roomCode,
                                hasPartner = state.partnerUid.isNotBlank(),
                                hasConsentForPartner = state.hasPartnerConsent,
                                isBusy = state.isBusy,
                                sharingEnabled = state.locationSharingEnabled,
                                sharingPaused = state.locationSharingPaused,
                                precision = state.locationPrecision,
                                permissionState = state.locationPermissionState,
                                locationServicesEnabled = state.locationServicesEnabled,
                                status = state.locationSharingStatus,
                                onSwitchChanged = onLocationSwitchChanged,
                                onSelectPrecision = onSelectLocationPrecision,
                                onTogglePause = onToggleLocationPause,
                                onStopAndDelete = onStopAndDeleteLocation,
                                onRequestPermissionOrConsent = onRequestLocationPermissionOrConsent,
                                onOpenAppSettings = onOpenAppDetailsSettings,
                                onOpenLocationSettings = onOpenLocationSettings,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        SettingsSection.AMBIENCE -> AmbienceSubScreen(
                            state = state,
                            onToggleAmbientSound = onToggleAmbientSound,
                            onSelectAmbientWeather = onSelectAmbientWeather,
                            onPreviewMorningAmbience = onPreviewMorningAmbience,
                        )

                        SettingsSection.NOTIFICATIONS -> NotificationsSubScreen(
                            state = state,
                            context = context,
                            onRequestPostNotifications = onRequestPostNotifications,
                            onMarkNotificationPermissionAsked = onMarkNotificationPermissionAsked,
                            onToggleReminder = onToggleReminder,
                            onReportStatus = onReportStatus,
                            onSendTestNotifications = onSendTestNotifications,
                            onOpenBatterySettings = onOpenBatterySettings,
                        )

                        SettingsSection.HELP -> HelpSupportSubScreen(
                            onOpenBatterySettings = onOpenBatterySettings,
                            onOpenExternalLink = onOpenExternalLink,
                        )
                    }
                }
            }
        }
    }
}
