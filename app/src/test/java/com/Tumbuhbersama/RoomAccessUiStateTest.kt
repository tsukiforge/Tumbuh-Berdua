package com.Tumbuhbersama

import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.data.model.RoomMember
import com.Tumbuhbersama.ui.tree.RoomUiState
import com.Tumbuhbersama.ui.tree.roomUiStateFor
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomAccessUiStateTest {

    private val openRoom = Room(
        id = "K7M9P2",
        roomCode = "K7M9P2",
        creatorUid = "uid_a",
        memberUids = listOf("uid_a"),
        members = mapOf("uid_a" to RoomMember(uid = "uid_a", nickname = "Akun A")),
    )

    @Test
    fun missingRoom_mapsToMissing() {
        assertEquals(RoomUiState.Missing, roomUiStateFor(null, "uid_b"))
    }

    @Test
    fun blankUid_neverOpensRoom() {
        assertEquals(RoomUiState.Missing, roomUiStateFor(openRoom, ""))
    }

    @Test
    fun roomReadableByRulesButOwnedByAnotherAccount_mapsToNotMember() {
        // Security rules allow reading a one-member room so a partner can join with the code,
        // so read access alone must never be treated as membership.
        assertEquals(RoomUiState.NotMember, roomUiStateFor(openRoom, "uid_b"))
    }

    @Test
    fun memberAccount_mapsToReady() {
        assertEquals(RoomUiState.Ready(openRoom), roomUiStateFor(openRoom, "uid_a"))
    }
}
