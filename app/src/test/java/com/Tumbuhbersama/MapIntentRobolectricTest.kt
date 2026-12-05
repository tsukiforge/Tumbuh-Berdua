package com.Tumbuhbersama

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.Tumbuhbersama.ui.map.buildNavigationFallbackIntent
import com.Tumbuhbersama.ui.map.buildNavigationIntent
import com.Tumbuhbersama.ui.map.buildViewInMapsIntent
import com.Tumbuhbersama.ui.map.copyCoordinatesToClipboard
import com.Tumbuhbersama.ui.map.formatRoundedCoordinates
import com.Tumbuhbersama.ui.map.launchNavigationWithFallback
import com.Tumbuhbersama.ui.map.launchViewInMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MapIntentRobolectricTest {

    @Test
    fun formatRoundedCoordinates_usesDotSeparatorRegardlessOfLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("id-ID"))
            assertEquals("-6.2088, 106.8456", formatRoundedCoordinates(-6.20884, 106.84561))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun intentBuilders_produceExpectedUrisAndActions() {
        val navIntent = buildNavigationIntent(-6.20884, 106.84561)
        assertEquals(Intent.ACTION_VIEW, navIntent.action)
        assertEquals("google.navigation:q=-6.20884,106.84561&mode=d", navIntent.dataString)
        assertTrue((navIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)

        val fallbackIntent = buildNavigationFallbackIntent(-6.20884, 106.84561)
        assertEquals(Intent.ACTION_VIEW, fallbackIntent.action)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=-6.20884,106.84561",
            fallbackIntent.dataString,
        )

        val geoIntent = buildViewInMapsIntent(-6.20884, 106.84561, "Rani Putri")
        assertEquals(Intent.ACTION_VIEW, geoIntent.action)
        assertEquals(
            "geo:-6.20884,106.84561?q=-6.20884,106.84561(Rani%20Putri)",
            geoIntent.dataString,
        )
    }

    @Test
    fun launchNavigationWithFallback_triesPrimaryThenBrowserFallback() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val seenUris = mutableListOf<String?>()

        val primaryOk = launchNavigationWithFallback(app, -6.2, 106.8) { _, intent ->
            seenUris += intent.dataString
            true
        }
        assertTrue(primaryOk)
        assertEquals(listOf("google.navigation:q=-6.20000,106.80000&mode=d"), seenUris)

        seenUris.clear()
        val fallbackOk = launchNavigationWithFallback(app, -6.2, 106.8) { _, intent ->
            seenUris += intent.dataString
            intent.data?.scheme == "https"
        }
        assertTrue(fallbackOk)
        assertEquals(
            listOf(
                "google.navigation:q=-6.20000,106.80000&mode=d",
                "https://www.google.com/maps/dir/?api=1&destination=-6.20000,106.80000",
            ),
            seenUris,
        )

        val bothFail = launchNavigationWithFallback(app, -6.2, 106.8) { _, _ -> false }
        assertFalse(bothFail)
    }

    @Test
    fun launchViewInMaps_and_copyCoordinatesToClipboard_behaveCorrectly() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        assertFalse(launchViewInMaps(app, -6.2, 106.8, "Rani") { _, _ -> false })
        assertTrue(launchViewInMaps(app, -6.2, 106.8, "Rani") { _, _ -> true })

        val copied = copyCoordinatesToClipboard(app, -6.20884, 106.84561)
        assertEquals("-6.2088, 106.8456", copied)
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip
        assertNotNull(clip)
        assertEquals("-6.2088, 106.8456", clip?.getItemAt(0)?.text?.toString())
    }
}
