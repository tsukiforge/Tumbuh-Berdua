package com.Tumbuhbersama

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.LocationPrecision
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LocationPreferencesRobolectricTest {

    private lateinit var prefs: UserPreferencesRepository

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        prefs = UserPreferencesRepository(app)
    }

    @Test
    fun locationPreferences_haveSafeDefaultsAndPerUidIsolationAndClearOnDelete() = runBlocking {
        val uidA = "loc_pref_user_a"
        val uidB = "loc_pref_user_b"

        // Clean slate
        prefs.clearUserData(uidA)
        prefs.clearUserData(uidB)

        // Defaults: sharing = false, precision = exact, consentShown = false
        assertFalse(prefs.getLocationSharingEnabledOnce(uidA))
        assertEquals(LocationPrecision.EXACT, prefs.getLocationPrecisionOnce(uidA))
        assertFalse(prefs.getLocationConsentShownOnce(uidA))

        // Update uidA
        prefs.setLocationSharingEnabled(uidA, true)
        prefs.setLocationPrecision(uidA, LocationPrecision.APPROX)
        prefs.setLocationConsentShown(uidA, true)

        assertTrue(prefs.getLocationSharingEnabledOnce(uidA))
        assertEquals(LocationPrecision.APPROX, prefs.getLocationPrecisionOnce(uidA))
        assertTrue(prefs.getLocationConsentShownOnce(uidA))

        // uidB remains at defaults
        assertFalse(prefs.getLocationSharingEnabledOnce(uidB))
        assertEquals(LocationPrecision.EXACT, prefs.getLocationPrecisionOnce(uidB))
        assertFalse(prefs.getLocationConsentShownOnce(uidB))

        // Leaving room disables active sharing without wiping consent/precision
        prefs.clearRoomCode(uidA)
        assertFalse(prefs.getLocationSharingEnabledOnce(uidA))
        assertEquals(LocationPrecision.APPROX, prefs.getLocationPrecisionOnce(uidA))
        assertTrue(prefs.getLocationConsentShownOnce(uidA))

        // Re-enable then verify clearUserData wipes all 3 keys back to defaults
        prefs.setLocationSharingEnabled(uidA, true)
        prefs.setLocationSharingEnabled(uidB, true)
        prefs.clearUserData(uidA)

        assertFalse(prefs.getLocationSharingEnabledOnce(uidA))
        assertEquals(LocationPrecision.EXACT, prefs.getLocationPrecisionOnce(uidA))
        assertFalse(prefs.getLocationConsentShownOnce(uidA))

        // uidB stays unaffected
        assertTrue(prefs.getLocationSharingEnabledOnce(uidB))
        prefs.clearUserData(uidB)
    }
}
