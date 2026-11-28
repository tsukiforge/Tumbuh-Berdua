package com.Tumbuhbersama.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

object ChatConstants {
    const val MESSAGES_SUBCOLLECTION = "messages"
    const val MAX_MESSAGE_CHARS = 500
    const val HISTORY_LIMIT = 100L
    val REACTION_EMOJIS = listOf("❤️", "🌱", "☀️", "🤗", "😂", "🌸")
}

@Keep
@IgnoreExtraProperties
data class CoupleMessage(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val senderUid: String = "",
    val senderNickname: String = "",
    val senderAvatarColorIndex: Long = 0L,
    val text: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun isFrom(uid: String): Boolean = uid.isNotBlank() && senderUid == uid

    fun isUnreadFor(uid: String): Boolean =
        uid.isNotBlank() && senderUid != uid && uid !in readBy

    fun isReadByPartner(currentUserId: String, partnerUid: String?): Boolean {
        if (currentUserId.isBlank() || senderUid != currentUserId) return false
        return if (!partnerUid.isNullOrBlank()) {
            partnerUid in readBy
        } else {
            readBy.any { it != currentUserId }
        }
    }

    fun reactionOf(uid: String): String? = reactions[uid]

    fun groupedReactions(currentUserId: String): List<ReactionBadge> {
        if (reactions.isEmpty()) return emptyList()
        val counts = linkedMapOf<String, Int>()
        reactions.values
            .filter { it in ChatConstants.REACTION_EMOJIS }
            .forEach { emoji ->
                counts[emoji] = (counts[emoji] ?: 0) + 1
            }
        val myReaction = reactions[currentUserId]
        return counts.map { (emoji, count) ->
            ReactionBadge(
                emoji = emoji,
                count = count,
                selectedByMe = emoji == myReaction,
            )
        }
    }
}

data class ReactionBadge(
    val emoji: String,
    val count: Int,
    val selectedByMe: Boolean,
)

data class ChatSummarySnapshot(
    val latestMessage: CoupleMessage? = null,
    val unreadCount: Int = 0,
)
