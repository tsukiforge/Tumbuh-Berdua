package com.Tumbuhbersama.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.time.LocalDate

@Keep
@IgnoreExtraProperties
data class RoomMember(
    val uid: String = "",
    val nickname: String = "",
    val avatarColorIndex: Long = 0L,
    val lastWakeDate: String = "",
)

@Keep
@IgnoreExtraProperties
data class JournalEntry(
    val uid: String = "",
    val nickname: String = "",
    val message: String = "",
    val date: String = "",
    val avatarColorIndex: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class Room(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val creatorUid: String = "",
    val memberUids: List<String> = emptyList(),
    val members: Map<String, RoomMember> = emptyMap(),
    val totalExp: Long = 0L,
    val streak: Long = 0L,
    val lastBothDate: String = "",
    val journalEntries: List<JournalEntry> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun memberOf(uid: String): RoomMember? = members[uid]

    fun partnerOf(uid: String): RoomMember? =
        memberUids.firstOrNull { it != uid }?.let { members[it] }

    fun effectiveStreak(today: LocalDate = LocalDate.now()): Long {
        if (streak <= 0L) return 0L
        if (lastBothDate.isBlank()) return streak
        val todayStr = today.toString()
        val yesterdayStr = today.minusDays(1).toString()
        return if (lastBothDate == todayStr || lastBothDate == yesterdayStr || lastBothDate.isBlank()) streak else streak
    }
}
