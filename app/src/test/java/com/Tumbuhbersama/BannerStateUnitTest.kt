package com.Tumbuhbersama

import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.ui.components.BannerState
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerStateUnitTest {

    private fun partnerMsg(
        id: String,
        text: String = "Hai sayang!",
        nickname: String = "Rani",
        senderUid: String = "partner_uid",
        roomCode: String = "K7M9P2",
        seconds: Long = 1_700_000_000L,
    ) = CoupleMessage(
        id = id,
        roomCode = roomCode,
        senderUid = senderUid,
        senderNickname = nickname,
        text = text,
        createdAt = Timestamp(seconds, 0),
    )

    @Test
    fun queueing_showsLatestPartnerMessageWithoutStacking() {
        var state = BannerState().seedKnownMessages(listOf(partnerMsg("m0", "Pesan lama")))
        assertNull(state.activeMessage)

        // Single new partner message arrives
        state = state.onIncomingMessage(
            message = partnerMsg("m1", "Pagi sayang"),
            currentUserId = "my_uid",
            isChatVisible = false,
        )
        assertTrue(state.isVisible)
        assertEquals("m1", state.activeMessage?.id)
        assertEquals("Pagi sayang", state.activeMessage?.text)

        // Multiple messages arrive in quick succession in one snapshot -> replaces with latest
        state = state.onMessagesReceived(
            messages = listOf(
                partnerMsg("m0", "Pesan lama"),
                partnerMsg("m1", "Pagi sayang"),
                partnerMsg("m2", "Sudah bangun?"),
                partnerMsg("m3", "Jangan lupa siram pohon ya 🌱"),
            ),
            currentUserId = "my_uid",
            isChatVisible = false,
        )
        assertTrue(state.isVisible)
        assertEquals("m3", state.activeMessage?.id)
        assertEquals("Jangan lupa siram pohon ya 🌱", state.activeMessage?.text)
        assertTrue(state.seenMessageIds.containsAll(listOf("m0", "m1", "m2", "m3")))
    }

    @Test
    fun dedupe_ignoresAlreadySeenMessagesEvenAfterReactionsOrDismiss() {
        var state = BannerState(isInitialized = true)
        val first = partnerMsg("m1", "Halo!")

        state = state.onIncomingMessage(first, currentUserId = "my_uid", isChatVisible = false)
        assertEquals("m1", state.activeMessage?.id)

        state = state.dismiss()
        assertFalse(state.isVisible)

        // Re-emitting the same message id (e.g. reaction/readBy updated) does not re-show banner
        val reacted = first.copy(reactions = mapOf("my_uid" to "❤️"))
        val afterDuplicate = state.onMessagesReceived(
            messages = listOf(reacted),
            currentUserId = "my_uid",
            isChatVisible = false,
        )
        assertEquals(state, afterDuplicate)
        assertNull(afterDuplicate.activeMessage)
    }

    @Test
    fun dedupe_ignoresOwnMessagesAndBlankMessages() {
        var state = BannerState(isInitialized = true)

        val ownMsg = partnerMsg("m_own", "Aku kirim sendiri", senderUid = "my_uid")
        val blankTextMsg = partnerMsg("m_blank_text", "   ", senderUid = "partner_uid")
        val blankIdMsg = partnerMsg("", "Tanpa ID", senderUid = "partner_uid")

        state = state.onMessagesReceived(
            messages = listOf(ownMsg, blankTextMsg, blankIdMsg),
            currentUserId = "my_uid",
            isChatVisible = false,
        )
        assertNull(state.activeMessage)
        assertFalse(state.isVisible)
        assertTrue("m_own" in state.seenMessageIds)
    }

    @Test
    fun chatVisible_suppressesBannerAndMarksMessageSeen() {
        var state = BannerState(isInitialized = true)
        val msg = partnerMsg("m_visible", "Lagi lihat chat")

        state = state.onIncomingMessage(msg, currentUserId = "my_uid", isChatVisible = true)
        assertNull(state.activeMessage)
        assertTrue("m_visible" in state.seenMessageIds)

        // Leaving chat later must not resurrect the message that arrived while chat was visible
        state = state.onMessagesReceived(listOf(msg), currentUserId = "my_uid", isChatVisible = false)
        assertNull(state.activeMessage)
    }

    @Test
    fun autoDismiss_clearsOnlyMatchingActiveMessageAndPreservesSeenIds() {
        var state = BannerState(isInitialized = true)
        state = state.onIncomingMessage(partnerMsg("m1", "Satu"), "my_uid", isChatVisible = false)
        state = state.onIncomingMessage(partnerMsg("m2", "Dua"), "my_uid", isChatVisible = false)
        assertEquals("m2", state.activeMessage?.id)

        // Stale timer callback from m1 must not dismiss m2
        state = state.onAutoDismiss("m1")
        assertEquals("m2", state.activeMessage?.id)
        assertTrue(state.isVisible)

        // Matching timer callback from m2 dismisses the banner cleanly
        state = state.onAutoDismiss("m2")
        assertNull(state.activeMessage)
        assertFalse(state.isVisible)
        assertTrue(state.seenMessageIds.containsAll(listOf("m1", "m2")))
    }

    @Test
    fun reset_clearsActiveAndSeenState() {
        val state = BannerState(isInitialized = true)
            .onIncomingMessage(partnerMsg("m1", "Tes"), "my_uid", isChatVisible = false)
            .reset()

        assertNull(state.activeMessage)
        assertTrue(state.seenMessageIds.isEmpty())
        assertFalse(state.isInitialized)
    }
}
