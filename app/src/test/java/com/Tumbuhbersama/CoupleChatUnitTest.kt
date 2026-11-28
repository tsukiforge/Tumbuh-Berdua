package com.Tumbuhbersama

import com.Tumbuhbersama.data.model.ChatConstants
import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.ui.chat.ChatScreenState
import com.Tumbuhbersama.ui.chat.MessagesUiState
import com.Tumbuhbersama.ui.chat.formatDateHeader
import com.Tumbuhbersama.ui.chat.formatMessageTime
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class CoupleChatUnitTest {

    @Test
    fun messageOwnershipAndUnreadState_workAccurately() {
        val fromAlice = CoupleMessage(
            id = "m1",
            roomCode = "K7M9P2",
            senderUid = "alice",
            senderNickname = "Rani",
            text = "Selamat pagi!",
            readBy = listOf("alice"),
        )
        val readByBoth = fromAlice.copy(readBy = listOf("alice", "bob"))

        assertTrue(fromAlice.isFrom("alice"))
        assertFalse(fromAlice.isFrom("bob"))
        assertFalse(fromAlice.isUnreadFor("alice"))
        assertTrue(fromAlice.isUnreadFor("bob"))
        assertFalse(fromAlice.isReadByPartner("alice", "bob"))

        assertFalse(readByBoth.isUnreadFor("bob"))
        assertTrue(readByBoth.isReadByPartner("alice", "bob"))
        assertTrue(readByBoth.isReadByPartner("alice", null))
    }

    @Test
    fun groupedReactions_countsMatchingEmojisAndIgnoresUnsupported() {
        val message = CoupleMessage(
            id = "m2",
            senderUid = "alice",
            reactions = mapOf(
                "alice" to "❤️",
                "bob" to "❤️",
                "stranger" to "💀",
            ),
        )

        val badgesForAlice = message.groupedReactions("alice")
        assertEquals(1, badgesForAlice.size)
        assertEquals("❤️", badgesForAlice.first().emoji)
        assertEquals(2, badgesForAlice.first().count)
        assertTrue(badgesForAlice.first().selectedByMe)
        assertEquals("❤️", message.reactionOf("alice"))
        assertNull(message.reactionOf("charlie"))
    }

    @Test
    fun chatScreenState_countsOnlyUnreadPartnerMessages() {
        val m1 = CoupleMessage(id = "1", senderUid = "alice", readBy = listOf("alice"))
        val m2 = CoupleMessage(id = "2", senderUid = "bob", readBy = listOf("bob"))
        val m3 = CoupleMessage(id = "3", senderUid = "bob", readBy = listOf("bob", "alice"))
        val m4 = CoupleMessage(id = "4", senderUid = "bob", readBy = listOf("bob"))

        val readyState = ChatScreenState(
            currentUserId = "alice",
            messagesState = MessagesUiState.Ready(listOf(m1, m2, m3, m4)),
        )
        assertEquals(2, readyState.unreadIncomingCount)

        val loadingState = ChatScreenState(
            currentUserId = "alice",
            messagesState = MessagesUiState.Loading,
        )
        assertEquals(0, loadingState.unreadIncomingCount)
    }

    @Test
    fun dateHeaderAndMessageTime_formatCorrectly() {
        val today = LocalDate.of(2026, 11, 28)
        assertEquals("Hari ini", formatDateHeader(today, today))
        assertEquals("Kemarin", formatDateHeader(today.minusDays(1), today))
        assertTrue(formatDateHeader(today.minusDays(5), today).contains("2026"))

        val zone = ZoneId.of("Asia/Jakarta")
        val instant = ZonedDateTime.of(2026, 11, 28, 7, 15, 0, 0, zone).toInstant()
        val msg = CoupleMessage(
            id = "m_time",
            createdAt = Timestamp(instant.epochSecond, instant.nano),
        )
        assertEquals("07:15", formatMessageTime(msg, zone))
        assertEquals("...", formatMessageTime(CoupleMessage(id = "pending", createdAt = null), zone))
    }

    @Test
    fun chatConstants_matchSecurityRulesBounds() {
        assertEquals(500, ChatConstants.MAX_MESSAGE_CHARS)
        assertEquals(6, ChatConstants.REACTION_EMOJIS.size)
        assertTrue(ChatConstants.REACTION_EMOJIS.containsAll(listOf("❤️", "🌱", "☀️", "🤗", "😂", "🌸")))
    }
}
