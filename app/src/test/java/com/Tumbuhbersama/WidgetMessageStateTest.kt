package com.Tumbuhbersama

import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.widget.WidgetMessageState
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class WidgetMessageStateTest {
    private val now = Instant.parse("2026-11-29T06:00:00Z")

    @Test
    fun noMessages_usesFallbacks() {
        assertEquals(
            WidgetMessageState("Pasangan", "Sapa pasanganmu di Tumbuh Berdua! 🌱", "baru saja"),
            WidgetMessageState.fromMessages(emptyList(), "me", now),
        )
    }

    @Test
    fun onlyOwnMessages_usesFallbacks() {
        val own = CoupleMessage(senderUid = "me", senderNickname = "Aku", text = "Halo")
        assertEquals(
            WidgetMessageState("Pasangan", "Sapa pasanganmu di Tumbuh Berdua! 🌱", "baru saja"),
            WidgetMessageState.fromMessages(listOf(own), "me", now),
        )
    }

    @Test
    fun onlyOwnMessages_withRecentTimestamp_stillUsesDefaultText() {
        val own = CoupleMessage(
            senderUid = "me",
            senderNickname = "Aku",
            text = "Pesanku sendiri",
            createdAt = timestamp(now),
        )
        assertEquals(
            "Sapa pasanganmu di Tumbuh Berdua! 🌱",
            WidgetMessageState.fromMessages(listOf(own), "me", now).message,
        )
    }

    @Test
    fun partnerMessage_usesLatestPartnerAndFallbackNickname() {
        val partner = CoupleMessage(
            senderUid = "partner",
            senderNickname = "Rani",
            text = "Pagi sayang",
            createdAt = timestamp(now.minusSeconds(5 * 60)),
        )
        val ownNewer = partner.copy(senderUid = "me", text = "Balasanku", createdAt = timestamp(now))
        assertEquals(
            WidgetMessageState("Rani", "Pagi sayang", "5 menit lalu"),
            WidgetMessageState.fromMessages(listOf(partner, ownNewer), "me", now),
        )
    }

    @Test
    fun longText_isTrimmedTo120Characters() {
        val message = CoupleMessage(
            senderUid = "partner",
            text = "x".repeat(140),
            createdAt = timestamp(now),
        )
        assertEquals(120, WidgetMessageState.fromMessages(listOf(message), "me", now).message.length)
    }

    @Test
    fun relativeTime_usesExpectedBuckets() {
        fun stateAt(secondsAgo: Long) = WidgetMessageState.fromMessages(
            listOf(CoupleMessage(senderUid = "partner", createdAt = timestamp(now.minusSeconds(secondsAgo)))),
            "me",
            now,
        ).time

        assertEquals("baru saja", stateAt(59))
        assertEquals("1 menit lalu", stateAt(60))
        assertEquals("1 jam lalu", stateAt(60 * 60))
        assertEquals("kemarin", stateAt(24 * 60 * 60))
        assertEquals("3 hari lalu", stateAt(3 * 24 * 60 * 60))
    }

    private fun timestamp(instant: Instant): Timestamp =
        Timestamp(instant.epochSecond, instant.nano)
}
