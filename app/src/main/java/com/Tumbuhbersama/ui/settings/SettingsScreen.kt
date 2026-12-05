package com.Tumbuhbersama.ui.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.location.LOCATION_RUNTIME_PERMISSIONS
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.computeLocationPermissionState
import com.Tumbuhbersama.location.hasAnyLocationPermission
import com.Tumbuhbersama.location.isLocationServicesEnabled
import com.Tumbuhbersama.location.openAppDetailsSettings
import com.Tumbuhbersama.location.openLocationSettings
import com.Tumbuhbersama.notifications.NotificationDiagnosticsSnapshot
import com.Tumbuhbersama.notifications.ReminderSlot
import com.Tumbuhbersama.notifications.dndModeLabel
import com.Tumbuhbersama.notifications.openAppNotificationSettings
import com.Tumbuhbersama.notifications.openChatChannelNotificationSettings
import com.Tumbuhbersama.notifications.shouldOpenAppNotificationSettings
import com.Tumbuhbersama.ui.auth.deleteAccount
import com.Tumbuhbersama.ui.auth.signOut
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onLeftRoom: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Pengaturan",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val diagnostics = state.diagnostics
                val openAppSettingsForNotif = shouldOpenAppNotificationSettings(
                    permissionState = diagnostics.permissionState,
                    areNotificationsEnabled = diagnostics.appNotificationsEnabled,
                )

                // Notification Permission Banner (Android 13+ or OS notification switch disabled)
                if (!diagnostics.isPermissionGranted || !diagnostics.appNotificationsEnabled) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                        modifier = Modifier.testTag("notif_permission_banner_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                                Text(
                                    text = if (openAppSettingsForNotif) {
                                        "Notifikasi Diblokir di Pengaturan"
                                    } else {
                                        "Izin Notifikasi Belum Aktif"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Text(
                                text = if (openAppSettingsForNotif) {
                                    "Izin notifikasi ditolak permanen atau dimatikan dari sistem. Buka pengaturan notifikasi aplikasi untuk mengaktifkan pengingat pohon dan pesan pasangan."
                                } else {
                                    "Izinkan notifikasi agar pengingat pagi dan pesan baru dari pasangan dapat tampil tepat waktu."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Button(
                                onClick = {
                                    if (openAppSettingsForNotif) {
                                        openAppNotificationSettings(context)
                                    } else {
                                        viewModel.markNotificationPermissionAsked(context)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.testTag("request_notif_permission_button"),
                            ) {
                                Text(
                                    if (openAppSettingsForNotif) {
                                        "Buka Pengaturan Notifikasi"
                                    } else {
                                        "Izinkan Notifikasi"
                                    },
                                )
                            }
                        }
                    }
                }

                // Daily Reminder Schedule Card
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Pengingat Harian (Lokal)",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Otomatis dilewati jika kamu sudah menekan Aku Bangun hari itu.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        ReminderSlot.entries.forEachIndexed { index, slot ->
                            val isEnabled = slot.id in state.enabledSlotIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${slot.displayTime} · ${slot.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    Text(
                                        text = if (slot == ReminderSlot.MORNING_MAIN) {
                                            "Pengingat utama (aktif bawaan)"
                                        } else {
                                            "Pengingat opsional"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = isEnabled,
                                    onCheckedChange = { checked ->
                                        if (checked && (!diagnostics.isPermissionGranted || !diagnostics.appNotificationsEnabled)) {
                                            if (!openAppSettingsForNotif &&
                                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                                            ) {
                                                viewModel.markNotificationPermissionAsked(context)
                                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                viewModel.reportStatus(
                                                    "Aktifkan izin notifikasi di Pengaturan agar pengingat dapat tampil.",
                                                )
                                            }
                                        }
                                        viewModel.toggleReminder(slot, checked)
                                    },
                                    modifier = Modifier.testTag("switch_${slot.id}"),
                                )
                            }
                            if (index < ReminderSlot.entries.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }

                // Do Not Disturb Guidance Card for Chat Notifications
                DndGuidanceCard(
                    diagnostics = diagnostics,
                    onOpenChatChannelSettings = { openChatChannelNotificationSettings(context) },
                )

                // Notification Diagnostics & Self-Test Card
                NotificationDiagnosticsCard(
                    diagnostics = diagnostics,
                    onOpenBatterySettings = { openAppBatterySettings(context) },
                    onSendTestNotifications = { viewModel.sendTestNotifications(context) },
                )

                // Ambient Weather & Sound Card
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forest,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Column {
                                    Text(
                                        text = "Cuaca & Suara Suasana",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "Pilih tema langit pohon beserta efek suara alam yang lembut.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = state.ambientSoundEnabled,
                                onCheckedChange = viewModel::toggleAmbientSound,
                                modifier = Modifier.testTag("switch_ambient_sound"),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = "Tema Cuaca Pohon",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AmbientWeather.entries.forEach { weather ->
                                val selected = state.ambientWeather == weather
                                val icon = when (weather) {
                                    AmbientWeather.AUTO -> Icons.Rounded.WbSunny
                                    AmbientWeather.RAINY -> Icons.Rounded.WaterDrop
                                    AmbientWeather.NIGHT -> Icons.Rounded.NightsStay
                                }
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { viewModel.selectAmbientWeather(weather) }
                                        .testTag("weather_option_${weather.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = weather.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = weather.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Tema aktif",
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val previewLabel = when (state.ambientWeather) {
                            AmbientWeather.RAINY -> "Dengarkan Suara Hujan"
                            AmbientWeather.NIGHT -> "Dengarkan Suara Malam"
                            AmbientWeather.AUTO -> "Dengarkan Semilir & Kicau Pagi"
                        }
                        OutlinedButton(
                            onClick = viewModel::previewMorningAmbience,
                            enabled = state.ambientSoundEnabled,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.testTag("preview_ambient_sound_button"),
                        ) {
                            Text(previewLabel)
                        }
                    }
                }

                // Foreground-only Location Sharing Card ("Berbagi Lokasi")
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
                    onSwitchChanged = { checked ->
                        if (checked) {
                            if (state.partnerUid.isBlank()) {
                                viewModel.reportStatus("Menunggu pasangan bergabung di ruangan sebelum membagikan lokasi.")
                            } else if (!state.hasPartnerConsent) {
                                showLocationConsentDialog = true
                            } else {
                                startLocationEnableFlow()
                            }
                        } else {
                            viewModel.disableLocationSharingAndDelete()
                        }
                    },
                    onSelectPrecision = viewModel::selectLocationPrecision,
                    onTogglePause = {
                        if (state.locationSharingPaused) {
                            if (state.partnerUid.isBlank()) {
                                viewModel.reportStatus("Menunggu pasangan bergabung di ruangan sebelum melanjutkan.")
                            } else if (!state.hasPartnerConsent) {
                                showLocationConsentDialog = true
                            } else {
                                viewModel.toggleLocationPause(context)
                            }
                        } else {
                            viewModel.toggleLocationPause(context)
                        }
                    },
                    onStopAndDelete = viewModel::disableLocationSharingAndDelete,
                    onRequestPermissionOrConsent = {
                        if (state.partnerUid.isBlank()) {
                            viewModel.reportStatus("Menunggu pasangan bergabung di ruangan sebelum membagikan lokasi.")
                        } else if (!state.hasPartnerConsent) {
                            showLocationConsentDialog = true
                        } else {
                            startLocationEnableFlow()
                        }
                    },
                    onOpenAppSettings = { openAppDetailsSettings(context) },
                    onOpenLocationSettings = { openLocationSettings(context) },
                )

                // Battery optimization advice for Xiaomi / Oppo / Vivo / Realme
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryAlert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Text(
                                text = "Catatan Hemat Baterai (Xiaomi, Oppo, Vivo)",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = "Pada ponsel Xiaomi (MIUI/HyperOS), Oppo (ColorOS), Vivo (FuntouchOS), atau Realme, pembatasan latar belakang dapat menunda alarm lokal. Aktifkan 'Tanpa Pembatasan' (Unrestricted) dan 'AutoStart' pada info aplikasi agar pengingat 06:00 selalu tepat waktu.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { openAppBatterySettings(context) },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.testTag("open_battery_settings_button"),
                        ) {
                            Text("Buka Info Aplikasi & Baterai")
                        }
                    }
                }

                // Profile & Room Actions
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Profil & Ruangan",
                            style = MaterialTheme.typography.titleMedium,
                        )

                        OutlinedButton(
                            onClick = onOpenProfile,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("settings_open_profile_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Status Akun & Profil")
                        }

                        OutlinedTextField(
                            value = nicknameDraft,
                            onValueChange = { nicknameDraft = it.take(24) },
                            label = { Text("Nama panggilan") },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_nickname_input"),
                        )

                        Button(
                            onClick = { viewModel.updateNickname(nicknameDraft) },
                            enabled = !state.isBusy && nicknameDraft.isNotBlank(),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("save_nickname_button"),
                        ) {
                            Text("Simpan Nama Panggilan")
                        }

                        if (state.roomCode.isNotBlank()) {
                            OutlinedButton(
                                onClick = { viewModel.leaveRoom(onLeftRoom) },
                                enabled = !state.isBusy,
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("leave_room_button"),
                            ) {
                                Text("Keluar dari Ruang ${state.roomCode}")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = onSignedOut,
                                )
                            },
                            enabled = !state.isBusy,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Keluar Akun Google")
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = "Hapus akun akan menghapus akun ini beserta datanya secara permanen. Tindakan ini tidak bisa dibatalkan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        OutlinedButton(
                            onClick = { showDeleteAccountDialog = true },
                            enabled = !state.isBusy && !state.isDeletingAccount,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("delete_account_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hapus Akun")
                        }
                    }
                }

                // Support / Donation
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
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
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Text(
                                text = "Dukung Pengembang",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = "Tumbuh Berdua gratis dan tanpa iklan. Kalau pohon kalian tumbuh sehat, kamu bisa traktir pengembangnya lewat salah satu tautan di bawah.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        SupportRow(
                            icon = Icons.Rounded.LocalCafe,
                            title = "Tako",
                            subtitle = "tako.id/SiMahiro",
                            tag = "support_tako_row",
                            onClick = { openExternalLink("https://tako.id/SiMahiro") },
                        )

                        SupportRow(
                            icon = Icons.Rounded.Favorite,
                            title = "Saweria",
                            subtitle = "saweria.co/MahiroDev",
                            tag = "support_saweria_row",
                            onClick = { openExternalLink("https://saweria.co/MahiroDev") },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

private fun openAppBatterySettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    runCatching { context.startActivity(intent) }
}

private fun formatDiagnosticsTimestamp(millis: Long): String {
    if (millis <= 0L) return "Belum ada"
    val formatter = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("id-ID"))
    return formatter.format(Date(millis))
}

@Composable
private fun DndGuidanceCard(
    diagnostics: NotificationDiagnosticsSnapshot,
    onOpenChatChannelSettings: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag("dnd_guidance_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DoNotDisturbOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Notifikasi chat saat Jangan Ganggu",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Text(
                text = "Aplikasi tidak dapat memaksa melewati Jangan Ganggu secara otomatis (izin itu dikunci oleh Android). Agar pesan pasangan tetap masuk saat DND aktif, buka pengaturan saluran Pesan Pasangan, aktifkan \"Abaikan Jangan Ganggu\", dan izinkan percakapan di pengaturan Jangan Ganggu perangkat (catatan: hanya berlaku pada mode Prioritas).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DiagnosticsStatusRow(
                        label = "Mode Jangan Ganggu saat ini",
                        detail = dndModeLabel(diagnostics.dndStatus),
                        ok = diagnostics.isDndAllowingChat,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DiagnosticsStatusRow(
                        label = "Saluran Pesan Pasangan (canBypassDnd)",
                        detail = if (diagnostics.chatChannelCanBypassDnd) {
                            "Aktif · dapat menembus mode Prioritas"
                        } else {
                            "Belum aktif · ketuk tombol di bawah untuk mengizinkan"
                        },
                        ok = diagnostics.chatChannelCanBypassDnd,
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenChatChannelSettings,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open_chat_channel_dnd_settings_button"),
            ) {
                Text("Buka Pengaturan Saluran Pesan Pasangan")
            }
        }
    }
}

@Composable
private fun NotificationDiagnosticsCard(
    diagnostics: NotificationDiagnosticsSnapshot,
    onOpenBatterySettings: () -> Unit,
    onSendTestNotifications: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag("notif_diagnostics_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FactCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Cek Notifikasi",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Text(
                text = "Ringkasan kesehatan saluran pengingat harian, pesan pasangan, baterai, dan jadwal pengingat berikutnya.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            DiagnosticsStatusRow(
                label = "Izin notifikasi (POST_NOTIFICATIONS)",
                detail = when {
                    diagnostics.isPermissionGranted -> "Diizinkan"
                    shouldOpenAppNotificationSettings(
                        diagnostics.permissionState,
                        diagnostics.appNotificationsEnabled,
                    ) -> "Ditolak permanen · aktifkan lewat Pengaturan"
                    else -> "Belum diizinkan"
                },
                ok = diagnostics.isPermissionGranted,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Notifikasi aplikasi (Sistem)",
                detail = if (diagnostics.appNotificationsEnabled) "Aktif" else "Dimatikan di pengaturan sistem",
                ok = diagnostics.appNotificationsEnabled,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Saluran Pengingat Pohon Harian",
                detail = if (diagnostics.isReminderChannelEnabled) {
                    "Aktif (Prioritas ${importanceLabel(diagnostics.reminderChannelImportance)})"
                } else {
                    "Dimatikan di pengaturan saluran"
                },
                ok = diagnostics.isReminderChannelEnabled,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Saluran Pesan Pasangan",
                detail = if (diagnostics.isChatChannelEnabled) {
                    "Aktif (Prioritas ${importanceLabel(diagnostics.chatChannelImportance)})"
                } else {
                    "Dimatikan di pengaturan saluran"
                },
                ok = diagnostics.isChatChannelEnabled,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Optimasi baterai",
                detail = if (diagnostics.ignoringBatteryOptimizations) {
                    "Bebas pembatasan (Unrestricted)"
                } else {
                    "Dioptimalkan sistem · pengingat bisa tertunda saat layar mati"
                },
                ok = diagnostics.ignoringBatteryOptimizations,
            )
            if (!diagnostics.ignoringBatteryOptimizations) {
                OutlinedButton(
                    onClick = onOpenBatterySettings,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("diagnostics_battery_settings_button"),
                ) {
                    Text("Atur Baterai ke Tanpa Pembatasan")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Status Jangan Ganggu & Bypass Chat",
                detail = "${dndModeLabel(diagnostics.dndStatus)} · Bypass chat ${
                    if (diagnostics.chatChannelCanBypassDnd) "aktif" else "nonaktif"
                }",
                ok = diagnostics.isDndAllowingChat,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            val nextSlot = diagnostics.nextScheduledSlot
            val nextAtMillis = diagnostics.nextScheduledAtMillis ?: 0L
            DiagnosticsStatusRow(
                label = "Jadwal pengingat berikutnya",
                detail = if (nextSlot != null && nextAtMillis > 0L) {
                    "${nextSlot.displayTime} (${nextSlot.title}) · ${formatDiagnosticsTimestamp(nextAtMillis)}"
                } else {
                    "Tidak ada slot pengingat aktif"
                },
                ok = nextSlot != null,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticsStatusRow(
                label = "Eksekusi ReminderCheckWorker terakhir",
                detail = if (diagnostics.lastWorkerRunAtMillis > 0L) {
                    val decisionText = diagnostics.lastWorkerDecision.ifBlank { "selesai" }
                    "${formatDiagnosticsTimestamp(diagnostics.lastWorkerRunAtMillis)} · $decisionText"
                } else {
                    "Belum pernah berjalan di sesi ini"
                },
                ok = diagnostics.lastWorkerRunAtMillis > 0L,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onSendTestNotifications,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("send_test_notifications_button"),
            ) {
                Text("Kirim notifikasi tes")
            }
        }
    }
}

private fun importanceLabel(importance: Int): String = when (importance) {
    NotificationManager.IMPORTANCE_HIGH, NotificationManager.IMPORTANCE_MAX -> "Tinggi"
    NotificationManager.IMPORTANCE_DEFAULT -> "Sedang"
    NotificationManager.IMPORTANCE_LOW -> "Rendah"
    NotificationManager.IMPORTANCE_MIN -> "Minimal"
    else -> "Nonaktif"
}

@Composable
private fun DiagnosticsStatusRow(
    label: String,
    detail: String,
    ok: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
            contentDescription = if (ok) "Sesuai" else "Perlu perhatian",
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SupportRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Buka di browser",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val DELETE_DIALOG_ANIMATION_MILLIS = 220

@Composable
private fun DeleteAccountConfirmDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var contentVisible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { contentVisible = true }

    val closeDialog: () -> Unit = {
        if (!isBusy && !closing) {
            closing = true
            contentVisible = false
            scope.launch {
                delay(DELETE_DIALOG_ANIMATION_MILLIS.toLong())
                onDismiss()
            }
        }
    }

    Dialog(
        onDismissRequest = closeDialog,
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = contentVisible,
                enter = scaleIn(
                    initialScale = 0.55f,
                    animationSpec = tween(DELETE_DIALOG_ANIMATION_MILLIS),
                ) + fadeIn(animationSpec = tween(DELETE_DIALOG_ANIMATION_MILLIS)),
                exit = scaleOut(
                    targetScale = 0.55f,
                    animationSpec = tween(DELETE_DIALOG_ANIMATION_MILLIS),
                ) + fadeOut(animationSpec = tween(DELETE_DIALOG_ANIMATION_MILLIS)),
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(max = 420.dp)
                        .testTag("delete_account_dialog"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = "Hapus akun?",
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                        Text(
                            text = "Akun ini akan dihapus permanen. Ruangan yang hanya berisi kamu ikut dihapus, sedangkan ruangan bersama pasangan tetap aman untuk pasanganmu. Data di perangkat ini juga dibersihkan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (isBusy) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = "Menghapus akun...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = closeDialog,
                                enabled = !isBusy,
                                modifier = Modifier.testTag("delete_account_cancel_button"),
                            ) {
                                Text("Tidak")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onConfirm,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                                modifier = Modifier.testTag("delete_account_confirm_button"),
                            ) {
                                Text("Ya, Hapus")
                            }
                        }
                    }
                }
            }
        }
    }
}
