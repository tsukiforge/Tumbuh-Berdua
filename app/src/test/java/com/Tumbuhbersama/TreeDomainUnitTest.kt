package com.Tumbuhbersama

import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.StreakMilestone
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.config.TreeStage
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.data.model.RoomMember
import com.Tumbuhbersama.notifications.PARTNER_AWAKE_REMINDER_MESSAGE
import com.Tumbuhbersama.notifications.ReminderSlot
import com.Tumbuhbersama.notifications.resolveReminderMessage
import com.Tumbuhbersama.ui.tree.evaluateStreakTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TreeDomainUnitTest {

    @Test
    fun stageForExp_matchesAllBoundaries() {
        assertEquals(TreeStage.SPROUT, TreeConfig.stageForExp(0L))
        assertEquals(TreeStage.SPROUT, TreeConfig.stageForExp(19L))
        assertEquals(TreeStage.SAPLING, TreeConfig.stageForExp(20L))
        assertEquals(TreeStage.SAPLING, TreeConfig.stageForExp(49L))
        assertEquals(TreeStage.YOUNG_TREE, TreeConfig.stageForExp(50L))
        assertEquals(TreeStage.YOUNG_TREE, TreeConfig.stageForExp(99L))
        assertEquals(TreeStage.TALL_TREE, TreeConfig.stageForExp(100L))
        assertEquals(TreeStage.TALL_TREE, TreeConfig.stageForExp(250L))
    }

    @Test
    fun progressToNextStage_computesBoundedProgress() {
        assertEquals(0f, TreeConfig.progressToNextStage(0L), 0.001f)
        assertEquals(0.5f, TreeConfig.progressToNextStage(10L), 0.001f)
        assertEquals(0f, TreeConfig.progressToNextStage(20L), 0.001f)
        assertEquals(1f, TreeConfig.progressToNextStage(100L), 0.001f)
    }

    @Test
    fun wakeWindow_onlyAllowsBetween0400And1000Inclusive() {
        assertFalse(TreeConfig.isWithinWakeWindow(LocalTime.of(3, 59)))
        assertTrue(TreeConfig.isWithinWakeWindow(LocalTime.of(4, 0)))
        assertTrue(TreeConfig.isWithinWakeWindow(LocalTime.of(7, 30)))
        assertTrue(TreeConfig.isWithinWakeWindow(LocalTime.of(10, 0)))
        assertFalse(TreeConfig.isWithinWakeWindow(LocalTime.of(10, 1)))
    }

    @Test
    fun morningAmbientWindow_covers0400Through1059() {
        assertFalse(TreeConfig.isMorningAmbientTime(LocalTime.of(3, 59)))
        assertTrue(TreeConfig.isMorningAmbientTime(LocalTime.of(4, 0)))
        assertTrue(TreeConfig.isMorningAmbientTime(LocalTime.of(10, 59)))
        assertFalse(TreeConfig.isMorningAmbientTime(LocalTime.of(11, 0)))
    }

    @Test
    fun generateRoomCode_excludesAmbiguousCharacters() {
        val ambiguous = setOf('O', '0', 'I', '1')
        repeat(50) {
            val code = TreeConfig.generateRoomCode()
            assertEquals(TreeConfig.ROOM_CODE_LENGTH, code.length)
            assertTrue(code.all { it in TreeConfig.ROOM_CODE_ALPHABET })
            assertTrue(code.none { it in ambiguous })
        }
    }

    @Test
    fun milestones_resolveHighestExactAndNext() {
        assertNull(TreeConfig.highestMilestoneForStreak(2L))
        assertEquals(StreakMilestone.THREE_DAYS, TreeConfig.exactMilestoneForStreak(3L))
        assertEquals(StreakMilestone.SEVEN_DAYS, TreeConfig.highestMilestoneForStreak(10L))
        assertNull(TreeConfig.exactMilestoneForStreak(10L))
        assertEquals(StreakMilestone.FOURTEEN_DAYS, TreeConfig.nextMilestoneForStreak(10L))
        assertNull(TreeConfig.nextMilestoneForStreak(100L))
    }

    @Test
    fun roomEffectiveStreak_resetsOnlyAfterMissingFullDay() {
        val today = LocalDate.of(2026, 11, 27)
        val sameDayRoom = Room(streak = 5L, lastBothDate = today.toString())
        val yesterdayRoom = Room(streak = 5L, lastBothDate = today.minusDays(1).toString())
        val staleRoom = Room(streak = 5L, lastBothDate = today.minusDays(2).toString())
        val blankDateRoom = Room(streak = 5L, lastBothDate = "")

        assertEquals(5L, sameDayRoom.effectiveStreak(today))
        assertEquals(5L, yesterdayRoom.effectiveStreak(today))
        assertEquals(5L, staleRoom.effectiveStreak(today))
        assertEquals(5L, blankDateRoom.effectiveStreak(today))
    }

    @Test
    fun roomMemberAndPartnerLookup_returnsExpectedMembers() {
        val m1 = RoomMember(uid = "u1", nickname = "Rani", avatarColorIndex = 0L)
        val m2 = RoomMember(uid = "u2", nickname = "Bima", avatarColorIndex = 1L)
        val room = Room(
            memberUids = listOf("u1", "u2"),
            members = mapOf("u1" to m1, "u2" to m2),
        )
        assertEquals(m1, room.memberOf("u1"))
        assertEquals(m2, room.partnerOf("u1"))
        assertEquals(m1, room.partnerOf("u2"))
    }

    @Test
    fun reminderSlots_onlyMorningMainIsDefaultEnabled() {
        val defaults = ReminderSlot.entries.filter { it.defaultEnabled }
        assertEquals(listOf(ReminderSlot.MORNING_MAIN), defaults)
        assertEquals(ReminderSlot.NOON, ReminderSlot.fromId("slot_1200"))
        assertEquals(ReminderSlot.MORNING_MAIN, ReminderSlot.fromId("unknown"))
    }

    @Test
    fun resolveReminderMessage_skipsWhenUserAlreadyPressedToday() {
        val today = LocalDate.of(2026, 11, 27)
        val room = Room(
            memberUids = listOf("u1", "u2"),
            members = mapOf(
                "u1" to RoomMember(uid = "u1", nickname = "Rani", lastWakeDate = today.toString()),
                "u2" to RoomMember(uid = "u2", nickname = "Bima", lastWakeDate = today.toString()),
            ),
        )
        val result = resolveReminderMessage(
            slot = ReminderSlot.MORNING_MAIN,
            room = room,
            uid = "u1",
            today = today,
            now = LocalTime.of(6, 0),
        )
        assertNull(result)
    }

    @Test
    fun resolveReminderMessage_showsPartnerAwakeInsideWakeWindow() {
        val today = LocalDate.of(2026, 11, 27)
        val room = Room(
            memberUids = listOf("u1", "u2"),
            members = mapOf(
                "u1" to RoomMember(uid = "u1", nickname = "Rani", lastWakeDate = ""),
                "u2" to RoomMember(uid = "u2", nickname = "Bima", lastWakeDate = today.toString()),
            ),
        )
        val result = resolveReminderMessage(
            slot = ReminderSlot.MORNING_LATE,
            room = room,
            uid = "u1",
            today = today,
            now = LocalTime.of(9, 0),
        )
        assertEquals(PARTNER_AWAKE_REMINDER_MESSAGE, result)
    }

    @Test
    fun resolveReminderMessage_usesDefaultSlotMessageWhenPartnerPressedAfterWindow() {
        val today = LocalDate.of(2026, 11, 27)
        val room = Room(
            memberUids = listOf("u1", "u2"),
            members = mapOf(
                "u1" to RoomMember(uid = "u1", nickname = "Rani", lastWakeDate = ""),
                "u2" to RoomMember(uid = "u2", nickname = "Bima", lastWakeDate = today.toString()),
            ),
        )
        val result = resolveReminderMessage(
            slot = ReminderSlot.NOON,
            room = room,
            uid = "u1",
            today = today,
            now = LocalTime.of(12, 0),
        )
        assertEquals(ReminderSlot.NOON.defaultMessage, result)
    }

    @Test
    fun resolveReminderMessage_usesDefaultSlotMessageWhenRoomUnavailable() {
        val today = LocalDate.of(2026, 11, 27)
        val result = resolveReminderMessage(
            slot = ReminderSlot.MORNING_MAIN,
            room = null,
            uid = "u1",
            today = today,
            now = LocalTime.of(6, 0),
        )
        assertEquals(ReminderSlot.MORNING_MAIN.defaultMessage, result)
    }

    @Test
    fun ambientWeather_fromIdResolvesAllModesWithAutoFallback() {
        assertEquals(AmbientWeather.AUTO, AmbientWeather.fromId("auto"))
        assertEquals(AmbientWeather.RAINY, AmbientWeather.fromId("rainy"))
        assertEquals(AmbientWeather.NIGHT, AmbientWeather.fromId("night"))
        assertEquals(AmbientWeather.AUTO, AmbientWeather.fromId("stormy"))
        assertEquals(AmbientWeather.AUTO, AmbientWeather.fromId(null))
    }

    @Test
    fun evaluateStreakTransition_handlesInitialBaselineIncrementAndReset() {
        val initial = evaluateStreakTransition(previousKnownStreak = -1L, currentStreak = 4L)
        assertFalse(initial.shouldCelebrate)
        assertEquals(4L, initial.nextKnownStreak)

        val unchanged = evaluateStreakTransition(previousKnownStreak = 4L, currentStreak = 4L)
        assertFalse(unchanged.shouldCelebrate)
        assertEquals(4L, unchanged.nextKnownStreak)

        val incremented = evaluateStreakTransition(previousKnownStreak = 4L, currentStreak = 5L)
        assertTrue(incremented.shouldCelebrate)
        assertEquals(5L, incremented.nextKnownStreak)

        val reset = evaluateStreakTransition(previousKnownStreak = 5L, currentStreak = 0L)
        assertFalse(reset.shouldCelebrate)
        assertEquals(0L, reset.nextKnownStreak)

        val firstDayAfterReset = evaluateStreakTransition(previousKnownStreak = 0L, currentStreak = 1L)
        assertTrue(firstDayAfterReset.shouldCelebrate)
        assertEquals(1L, firstDayAfterReset.nextKnownStreak)
    }
}
