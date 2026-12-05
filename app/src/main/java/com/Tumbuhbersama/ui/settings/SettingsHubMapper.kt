package com.Tumbuhbersama.ui.settings

import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.LocationSharingStatus
import com.Tumbuhbersama.notifications.ReminderSlot

enum class SettingsSection(
    val title: String,
    val testTag: String,
) {
    HUB(title = "Pengaturan", testTag = "settings_hub_root"),
    PROFILE_ROOM(title = "Profil & Ruangan", testTag = "settings_hub_profile"),
    LOCATION(title = "Berbagi Lokasi", testTag = "settings_hub_location"),
    AMBIENCE(title = "Cuaca & Suara Pohon", testTag = "settings_hub_ambience"),
    NOTIFICATIONS(title = "Notifikasi & Pengingat", testTag = "settings_hub_notifications"),
    HELP(title = "Bantuan & Dukungan", testTag = "settings_hub_help"),
}

enum class SettingsHubTone {
    NEUTRAL,
    ACTIVE,
    HIGHLIGHT,
    WARNING,
}

data class SettingsHubRowUi(
    val section: SettingsSection,
    val title: String,
    val summary: String,
    val tone: SettingsHubTone = SettingsHubTone.NEUTRAL,
    val showAttentionDot: Boolean = false,
)

data class SettingsHubSummaries(
    val profileRoom: SettingsHubRowUi,
    val location: SettingsHubRowUi,
    val ambience: SettingsHubRowUi,
    val notifications: SettingsHubRowUi,
    val help: SettingsHubRowUi,
) {
    fun asList(): List<SettingsHubRowUi> = listOf(
        profileRoom,
        location,
        ambience,
        notifications,
        help,
    )
}

fun LocationPrecision.shortLabel(): String = when (this) {
    LocationPrecision.EXACT -> "Tepat"
    LocationPrecision.APPROX -> "Perkiraan (±500 m)"
}

fun mapSettingsHubSummaries(state: SettingsUiState): SettingsHubSummaries {
    val cleanNickname = state.nickname.trim().ifBlank { "Pengguna" }
    val cleanRoom = state.roomCode.trim()
    val profileSummary = if (cleanRoom.isNotEmpty()) {
        "$cleanNickname · Ruang $cleanRoom"
    } else {
        "$cleanNickname · Belum di ruangan"
    }
    val profileRow = SettingsHubRowUi(
        section = SettingsSection.PROFILE_ROOM,
        title = SettingsSection.PROFILE_ROOM.title,
        summary = profileSummary,
        tone = if (cleanRoom.isNotEmpty()) SettingsHubTone.NEUTRAL else SettingsHubTone.HIGHLIGHT,
        showAttentionDot = false,
    )

    val locationRow = when (state.locationSharingStatus) {
        LocationSharingStatus.OFF -> SettingsHubRowUi(
            section = SettingsSection.LOCATION,
            title = SettingsSection.LOCATION.title,
            summary = "Mati",
            tone = SettingsHubTone.NEUTRAL,
            showAttentionDot = false,
        )

        LocationSharingStatus.ACTIVE -> SettingsHubRowUi(
            section = SettingsSection.LOCATION,
            title = SettingsSection.LOCATION.title,
            summary = "Aktif · ${state.locationPrecision.shortLabel()}",
            tone = SettingsHubTone.ACTIVE,
            showAttentionDot = false,
        )

        LocationSharingStatus.PAUSED -> when {
            state.roomCode.isNotBlank() &&
                state.partnerUid.isNotBlank() &&
                !state.hasPartnerConsent -> SettingsHubRowUi(
                section = SettingsSection.LOCATION,
                title = SettingsSection.LOCATION.title,
                summary = "Perlu persetujuan ulang",
                tone = SettingsHubTone.WARNING,
                showAttentionDot = true,
            )

            state.partnerUid.isBlank() -> SettingsHubRowUi(
                section = SettingsSection.LOCATION,
                title = SettingsSection.LOCATION.title,
                summary = "Menunggu pasangan di ruangan",
                tone = SettingsHubTone.NEUTRAL,
                showAttentionDot = false,
            )

            state.locationPermissionState != LocationPermissionState.Granted -> SettingsHubRowUi(
                section = SettingsSection.LOCATION,
                title = SettingsSection.LOCATION.title,
                summary = "Izin lokasi belum aktif",
                tone = SettingsHubTone.WARNING,
                showAttentionDot = true,
            )

            !state.locationServicesEnabled -> SettingsHubRowUi(
                section = SettingsSection.LOCATION,
                title = SettingsSection.LOCATION.title,
                summary = "Layanan lokasi HP mati",
                tone = SettingsHubTone.WARNING,
                showAttentionDot = true,
            )

            else -> SettingsHubRowUi(
                section = SettingsSection.LOCATION,
                title = SettingsSection.LOCATION.title,
                summary = "Dijeda · Lokasi disembunyikan",
                tone = SettingsHubTone.HIGHLIGHT,
                showAttentionDot = false,
            )
        }
    }

    val ambienceRow = SettingsHubRowUi(
        section = SettingsSection.AMBIENCE,
        title = SettingsSection.AMBIENCE.title,
        summary = "${state.ambientWeather.label} · ${
            if (state.ambientSoundEnabled) "Suara alam aktif" else "Suara mati"
        }",
        tone = if (state.ambientSoundEnabled) SettingsHubTone.ACTIVE else SettingsHubTone.NEUTRAL,
        showAttentionDot = false,
    )

    val activeReminders = ReminderSlot.entries.count { it.id in state.enabledSlotIds }
    val totalReminders = ReminderSlot.entries.size
    val diagnostics = state.diagnostics
    val notificationsRow = when {
        !diagnostics.isPermissionGranted || !diagnostics.appNotificationsEnabled -> SettingsHubRowUi(
            section = SettingsSection.NOTIFICATIONS,
            title = SettingsSection.NOTIFICATIONS.title,
            summary = "Perlu izin notifikasi · $activeReminders/$totalReminders pengingat",
            tone = SettingsHubTone.WARNING,
            showAttentionDot = true,
        )

        !diagnostics.ignoringBatteryOptimizations -> SettingsHubRowUi(
            section = SettingsSection.NOTIFICATIONS,
            title = SettingsSection.NOTIFICATIONS.title,
            summary = "$activeReminders/$totalReminders pengingat aktif · Baterai dioptimalkan",
            tone = SettingsHubTone.HIGHLIGHT,
            showAttentionDot = false,
        )

        else -> SettingsHubRowUi(
            section = SettingsSection.NOTIFICATIONS,
            title = SettingsSection.NOTIFICATIONS.title,
            summary = "$activeReminders/$totalReminders pengingat aktif · Aman",
            tone = SettingsHubTone.ACTIVE,
            showAttentionDot = false,
        )
    }

    val helpRow = SettingsHubRowUi(
        section = SettingsSection.HELP,
        title = SettingsSection.HELP.title,
        summary = "Panduan baterai HP & dukung pengembang",
        tone = SettingsHubTone.NEUTRAL,
        showAttentionDot = false,
    )

    return SettingsHubSummaries(
        profileRoom = profileRow,
        location = locationRow,
        ambience = ambienceRow,
        notifications = notificationsRow,
        help = helpRow,
    )
}
