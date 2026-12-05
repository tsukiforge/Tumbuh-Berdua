package com.Tumbuhbersama

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.LocationSharingStatus
import com.Tumbuhbersama.notifications.NotificationDiagnosticsSnapshot
import com.Tumbuhbersama.notifications.NotificationPermissionState
import com.Tumbuhbersama.notifications.ReminderSlot
import com.Tumbuhbersama.ui.settings.SettingsScreenScaffold
import com.Tumbuhbersama.ui.settings.SettingsSection
import com.Tumbuhbersama.ui.settings.SettingsUiState
import com.Tumbuhbersama.ui.settings.mapSettingsHubSummaries
import com.Tumbuhbersama.ui.theme.TumbuhBerduaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SettingsHubUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleState(): SettingsUiState = SettingsUiState(
        roomCode = "HRH8QF",
        nickname = "Rani",
        partnerUid = "partner-1",
        hasPartnerConsent = true,
        enabledSlotIds = setOf(ReminderSlot.MORNING_MAIN.id, ReminderSlot.MORNING_LATE.id),
        ambientSoundEnabled = true,
        ambientWeather = AmbientWeather.AUTO,
        locationSharingEnabled = true,
        locationSharingPaused = false,
        locationPrecision = LocationPrecision.EXACT,
        locationPermissionState = LocationPermissionState.Granted,
        locationServicesEnabled = true,
        locationSharingStatus = LocationSharingStatus.ACTIVE,
        diagnostics = NotificationDiagnosticsSnapshot(
            permissionState = NotificationPermissionState.Granted,
            appNotificationsEnabled = true,
            ignoringBatteryOptimizations = true,
        ),
    )

    @Test
    fun hubShowsAllFiveCategoriesAndNavigatesToSubScreensAndBack() {
        var exitedSettings = false
        val state = sampleState()

        composeRule.setContent {
            var activeSection by remember { mutableStateOf(SettingsSection.HUB) }
            var nicknameDraft by remember { mutableStateOf(state.nickname) }
            val snackbarHostState = remember { SnackbarHostState() }

            TumbuhBerduaTheme {
                SettingsScreenScaffold(
                    state = state,
                    summaries = mapSettingsHubSummaries(state),
                    activeSection = activeSection,
                    onSectionChange = { activeSection = it },
                    nicknameDraft = nicknameDraft,
                    onNicknameDraftChange = { nicknameDraft = it },
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = { exitedSettings = true },
                    onOpenProfile = {},
                    onSaveNickname = {},
                    onLeaveRoom = {},
                    onSignOut = {},
                    onRequestDeleteAccount = {},
                    onToggleAmbientSound = {},
                    onSelectAmbientWeather = {},
                    onPreviewMorningAmbience = {},
                    onLocationSwitchChanged = {},
                    onSelectLocationPrecision = {},
                    onToggleLocationPause = {},
                    onStopAndDeleteLocation = {},
                    onRequestLocationPermissionOrConsent = {},
                    onOpenAppDetailsSettings = {},
                    onOpenLocationSettings = {},
                    onRequestPostNotifications = {},
                    onMarkNotificationPermissionAsked = {},
                    onToggleReminder = { _, _ -> },
                    onReportStatus = {},
                    onSendTestNotifications = {},
                    onOpenBatterySettings = {},
                    onOpenExternalLink = {},
                )
            }
        }

        // Verify Hub renders all 5 category rows and summaries
        composeRule.onNodeWithTag("settings_topbar_title").assertTextEquals("Pengaturan")
        composeRule.onNodeWithTag("settings_hub_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_profile").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_location").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_ambience").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_notifications").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_help").assertIsDisplayed()

        composeRule.onNodeWithText("Rani · Ruang HRH8QF").assertIsDisplayed()
        composeRule.onNodeWithText("Aktif · Tepat").assertIsDisplayed()
        composeRule.onNodeWithText("Alami (Waktu) · Suara alam aktif").assertIsDisplayed()
        composeRule.onNodeWithText("2/5 pengingat aktif · Aman").assertIsDisplayed()

        // Navigate into Location sub-screen and back via topbar
        composeRule.onNodeWithTag("settings_hub_location").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_topbar_title").assertTextEquals("Berbagi Lokasi")
        composeRule.onNodeWithTag("location_sharing_card").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_topbar_title").assertTextEquals("Pengaturan")
        assertEquals(false, exitedSettings)

        // Navigate into Notifications sub-screen (has reminders, DND, and diagnostics)
        composeRule.onNodeWithTag("settings_hub_notifications").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_topbar_title").assertTextEquals("Notifikasi & Pengingat")
        composeRule.onNodeWithTag("switch_slot_0600").assertIsDisplayed()
        composeRule.onNodeWithTag("dnd_guidance_card").assertExists()
        composeRule.onNodeWithTag("notif_diagnostics_card").assertExists()

        // Return to Hub, then visit Help & Support
        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hub_help").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_topbar_title").assertTextEquals("Bantuan & Dukungan")
        composeRule.onNodeWithTag("open_battery_settings_button").assertIsDisplayed()
        composeRule.onNodeWithTag("support_tako_row").assertExists()
        composeRule.onNodeWithTag("support_saweria_row").assertExists()

        // Return to Hub and tap back once more to exit Settings
        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()
        assertTrue(exitedSettings)
    }

    @Test
    fun profileAndAmbienceSubScreensRenderExistingControls() {
        val state = sampleState()

        composeRule.setContent {
            var activeSection by remember { mutableStateOf(SettingsSection.PROFILE_ROOM) }
            var nicknameDraft by remember { mutableStateOf(state.nickname) }
            val snackbarHostState = remember { SnackbarHostState() }

            TumbuhBerduaTheme {
                SettingsScreenScaffold(
                    state = state,
                    summaries = mapSettingsHubSummaries(state),
                    activeSection = activeSection,
                    onSectionChange = { activeSection = it },
                    nicknameDraft = nicknameDraft,
                    onNicknameDraftChange = { nicknameDraft = it },
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = {},
                    onOpenProfile = {},
                    onSaveNickname = {},
                    onLeaveRoom = {},
                    onSignOut = {},
                    onRequestDeleteAccount = {},
                    onToggleAmbientSound = {},
                    onSelectAmbientWeather = {},
                    onPreviewMorningAmbience = {},
                    onLocationSwitchChanged = {},
                    onSelectLocationPrecision = {},
                    onToggleLocationPause = {},
                    onStopAndDeleteLocation = {},
                    onRequestLocationPermissionOrConsent = {},
                    onOpenAppDetailsSettings = {},
                    onOpenLocationSettings = {},
                    onRequestPostNotifications = {},
                    onMarkNotificationPermissionAsked = {},
                    onToggleReminder = { _, _ -> },
                    onReportStatus = {},
                    onSendTestNotifications = {},
                    onOpenBatterySettings = {},
                    onOpenExternalLink = {},
                )
            }
        }

        composeRule.onNodeWithTag("settings_open_profile_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_nickname_input").assertIsDisplayed()
        composeRule.onNodeWithTag("save_nickname_button").assertIsDisplayed()
        composeRule.onNodeWithTag("leave_room_button").assertExists()
        composeRule.onNodeWithTag("delete_account_button").assertExists()

        // Navigate back to Hub and open Ambience
        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hub_ambience").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("switch_ambient_sound").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_option_auto").assertIsDisplayed()
        composeRule.onNodeWithTag("preview_ambient_sound_button").assertExists()
    }
}
