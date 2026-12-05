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

        // Defaults: sharing = false, precision = exact, consentShown = false, partnerUid = ""
        assertFalse(prefs.getLocationSharingEnabledOnce(uidA))
        assertEquals(LocationPrecision.EXACT, prefs.getLocationPrecisionOnce(uidA))
        assertFalse(prefs.getLocationConsentShownOnce(uidA))
        assertEquals("", prefs.getLocationConsentPartnerUidOnce(uidA))

        // Update uidA
        prefs.setLocationSharingEnabled(uidA, true)
        prefs.setLocationPrecision(uidA, LocationPrecision.APPROX)
        prefs.setLocationConsentShown(uidA, true)
        prefs.setLocationConsentPartnerUid(uidA, "partner_1")

        assertTrue(prefs.getLocationSharingEnabledOnce(uidA))
        assertEquals(LocationPrecision.APPROX, prefs.getLocationPrecisionOnce(uidA))
        assertTrue(prefs.getLocationConsentShownOnce(uidA))
        assertEquals("partner_1", prefs.getLocationConsentPartnerUidOnce(uidA))

        // uidB remains at defaults
        assertFalse(prefs.getLocationSharingEnabledOnce(uidB))
        assertEquals(LocationPrecision.EXACT, prefs.getLocationPrecisionOnce(uidB))
        assertFalse(prefs.getLocationConsentShownOnce(uidB))
        assertEquals("", prefs.getLocationConsentPartnerUidOnce(uidB))

        // Leaving room disables active sharing and clears partner consent binding
        prefs.clearRoomCode(uidA)
        assertFalse(prefs.getLocationSharingEnabledOnce(uidA))
        assertEquals(LocationPrecision.APPROX, prefs.getLocationPrecisionOnce(uidA))
        assertTrue(prefs.getLocationConsentShownOnce(uidA))
        assertEquals("", prefs.getLocationConsentPartnerUidOnce(uidA))

        // Re-enable then verify clearUserData wipes all keys back to defaults
        prefs.setLocationSharingEnabled(uidA, true)
        prefs.setLocationConsentPartnerUid(uidA, "partner_2")
        prefs.setLocationSharingEnabled(uidB, true)
        prefs.setLocationConsentPartnerUid(uidB, "partner_b")
        prefs.clearUserData(uidA)

        assertFalse(prefs.getLocationSharingEnabledOnce(uidA))
        assertEquals(LocationPrecision.EXACT, prefs.getLocationPrecisionOnce(uidA))
        assertFalse(prefs.getLocationConsentShownOnce(uidA))
        assertEquals("", prefs.getLocationConsentPartnerUidOnce(uidA))

        // uidB stays unaffected
        assertTrue(prefs.getLocationSharingEnabledOnce(uidB))
        assertEquals("partner_b", prefs.getLocationConsentPartnerUidOnce(uidB))
        prefs.clearUserData(uidB)
    }
}
