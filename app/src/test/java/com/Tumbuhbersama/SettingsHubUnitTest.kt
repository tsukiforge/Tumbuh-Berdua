package com.Tumbuhbersama

import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.LocationSharingStatus
import com.Tumbuhbersama.notifications.NotificationDiagnosticsSnapshot
import com.Tumbuhbersama.notifications.NotificationPermissionState
import com.Tumbuhbersama.notifications.ReminderSlot
import com.Tumbuhbersama.ui.settings.SettingsHubTone
import com.Tumbuhbersama.ui.settings.SettingsSection
import com.Tumbuhbersama.ui.settings.SettingsUiState
import com.Tumbuhbersama.ui.settings.mapSettingsHubSummaries
import com.Tumbuhbersama.ui.settings.shortLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsHubUnitTest {

    @Test
    fun settingsSection_titlesAndTagsAreDistinctAndComplete() {
        val titles = SettingsSection.entries.map { it.title }
        val tags = SettingsSection.entries.map { it.testTag }
        assertEquals(6, titles.toSet().size)
        assertEquals(6, tags.toSet().size)
        assertEquals("Pengaturan", SettingsSection.HUB.title)
        assertEquals("Notifikasi & Pengingat", SettingsSection.NOTIFICATIONS.title)
        assertEquals("Bantuan & Dukungan", SettingsSection.HELP.title)
    }

    @Test
    fun precisionShortLabel_formatsBothModes() {
        assertEquals("Tepat", LocationPrecision.EXACT.shortLabel())
        assertEquals("Perkiraan (±500 m)", LocationPrecision.APPROX.shortLabel())
    }

    @Test
    fun mapSummaries_profileAndRoomHandlesBlankAndPopulatedStates() {
        val withRoom = mapSettingsHubSummaries(
            SettingsUiState(nickname = "Rani", roomCode = "HRH8QF"),
        )
        assertEquals("Rani · Ruang HRH8QF", withRoom.profileRoom.summary)
        assertEquals(SettingsHubTone.NEUTRAL, withRoom.profileRoom.tone)

        val noRoomBlankNick = mapSettingsHubSummaries(
            SettingsUiState(nickname = "  ", roomCode = ""),
        )
        assertEquals("Pengguna · Belum di ruangan", noRoomBlankNick.profileRoom.summary)
        assertEquals(SettingsHubTone.HIGHLIGHT, noRoomBlankNick.profileRoom.tone)
    }

    @Test
    fun mapSummaries_locationCoversOffActiveAndAllPausedReasons() {
        val off = mapSettingsHubSummaries(
            SettingsUiState(locationSharingStatus = LocationSharingStatus.OFF),
        )
        assertEquals("Mati", off.location.summary)
        assertFalse(off.location.showAttentionDot)

        val activeApprox = mapSettingsHubSummaries(
            SettingsUiState(
                locationSharingStatus = LocationSharingStatus.ACTIVE,
                locationPrecision = LocationPrecision.APPROX,
            ),
        )
        assertEquals("Aktif · Perkiraan (±500 m)", activeApprox.location.summary)
        assertEquals(SettingsHubTone.ACTIVE, activeApprox.location.tone)

        val pausedManual = mapSettingsHubSummaries(
            SettingsUiState(
                roomCode = "HRH8QF",
                partnerUid = "p1",
                hasPartnerConsent = true,
                locationPermissionState = LocationPermissionState.Granted,
                locationServicesEnabled = true,
                locationSharingStatus = LocationSharingStatus.PAUSED,
            ),
        )
        assertEquals("Dijeda · Lokasi disembunyikan", pausedManual.location.summary)
        assertEquals(SettingsHubTone.HIGHLIGHT, pausedManual.location.tone)
        assertFalse(pausedManual.location.showAttentionDot)

        val pausedNoPartner = mapSettingsHubSummaries(
            SettingsUiState(
                roomCode = "HRH8QF",
                partnerUid = "",
                locationSharingStatus = LocationSharingStatus.PAUSED,
            ),
        )
        assertEquals("Menunggu pasangan di ruangan", pausedNoPartner.location.summary)
        assertFalse(pausedNoPartner.location.showAttentionDot)

        val pausedNeedsConsent = mapSettingsHubSummaries(
            SettingsUiState(
                roomCode = "HRH8QF",
                partnerUid = "p2",
                hasPartnerConsent = false,
                locationSharingStatus = LocationSharingStatus.PAUSED,
            ),
        )
        assertEquals("Perlu persetujuan ulang", pausedNeedsConsent.location.summary)
        assertEquals(SettingsHubTone.WARNING, pausedNeedsConsent.location.tone)
        assertTrue(pausedNeedsConsent.location.showAttentionDot)

        val pausedNoPermission = mapSettingsHubSummaries(
            SettingsUiState(
                roomCode = "HRH8QF",
                partnerUid = "p1",
                hasPartnerConsent = true,
                locationPermissionState = LocationPermissionState.CanAsk,
                locationSharingStatus = LocationSharingStatus.PAUSED,
            ),
        )
        assertEquals("Izin lokasi belum aktif", pausedNoPermission.location.summary)
        assertTrue(pausedNoPermission.location.showAttentionDot)

        val pausedGpsOff = mapSettingsHubSummaries(
            SettingsUiState(
                roomCode = "HRH8QF",
                partnerUid = "p1",
                hasPartnerConsent = true,
                locationPermissionState = LocationPermissionState.Granted,
                locationServicesEnabled = false,
                locationSharingStatus = LocationSharingStatus.PAUSED,
            ),
        )
        assertEquals("Layanan lokasi HP mati", pausedGpsOff.location.summary)
        assertTrue(pausedGpsOff.location.showAttentionDot)
    }

    @Test
    fun mapSummaries_ambienceAndNotificationsAndHelpReflectState() {
        val state = SettingsUiState(
            ambientWeather = AmbientWeather.RAINY,
            ambientSoundEnabled = false,
            enabledSlotIds = setOf(ReminderSlot.MORNING_MAIN.id, ReminderSlot.MORNING_LATE.id),
            diagnostics = NotificationDiagnosticsSnapshot(
                permissionState = NotificationPermissionState.Granted,
                appNotificationsEnabled = true,
                ignoringBatteryOptimizations = true,
            ),
        )
        val summaries = mapSettingsHubSummaries(state)
        assertEquals("Hujan Lembut · Suara mati", summaries.ambience.summary)
        assertEquals(SettingsHubTone.NEUTRAL, summaries.ambience.tone)

        assertEquals("2/5 pengingat aktif · Aman", summaries.notifications.summary)
        assertEquals(SettingsHubTone.ACTIVE, summaries.notifications.tone)
        assertFalse(summaries.notifications.showAttentionDot)

        assertEquals("Panduan baterai HP & dukung pengembang", summaries.help.summary)

        val deniedNotif = mapSettingsHubSummaries(
            state.copy(
                diagnostics = NotificationDiagnosticsSnapshot(
                    permissionState = NotificationPermissionState.PermanentlyDenied,
                    appNotificationsEnabled = false,
                ),
            ),
        )
        assertEquals("Perlu izin notifikasi · 2/5 pengingat", deniedNotif.notifications.summary)
        assertEquals(SettingsHubTone.WARNING, deniedNotif.notifications.tone)
        assertTrue(deniedNotif.notifications.showAttentionDot)

        val batteryOptimized = mapSettingsHubSummaries(
            state.copy(
                diagnostics = NotificationDiagnosticsSnapshot(
                    permissionState = NotificationPermissionState.Granted,
                    appNotificationsEnabled = true,
                    ignoringBatteryOptimizations = false,
                ),
            ),
        )
        assertEquals("2/5 pengingat aktif · Baterai dioptimalkan", batteryOptimized.notifications.summary)
        assertEquals(SettingsHubTone.HIGHLIGHT, batteryOptimized.notifications.tone)
    }
}
