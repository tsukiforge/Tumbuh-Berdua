package com.Tumbuhbersama.config

import java.time.LocalTime

/**
 * Easy-to-edit game constants for Tumbuh Berdua.
 * Adjust EXP thresholds, milestone streak thresholds, wake-up window hours,
 * or room code alphabet in this single file.
 */
object TreeConfig {
    // 6-character uppercase alphabet excluding ambiguous chars (O, 0, I, 1)
    const val ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val ROOM_CODE_LENGTH = 6

    // Daily wake-up window in device local time (04:00 to 10:00 inclusive)
    const val WAKE_WINDOW_START_HOUR = 4
    const val WAKE_WINDOW_START_MINUTE = 0
    const val WAKE_WINDOW_END_HOUR = 10
    const val WAKE_WINDOW_END_MINUTE = 0

    // Morning ambient sound window (04:00 to 10:59 device local time)
    const val MORNING_AMBIENT_START_HOUR = 4
    const val MORNING_AMBIENT_END_HOUR = 11

    // EXP rewards per day (max 3 EXP/day when both press)
    const val EXP_PER_PRESS = 1L
    const val EXP_BOTH_BONUS = 1L

    // Growth stage thresholds by total EXP
    const val STAGE_1_MAX_EXP = 19L   // 0..19: Tunas (Sprout)
    const val STAGE_2_MAX_EXP = 49L   // 20..49: Bibit (Sapling)
    const val STAGE_3_MAX_EXP = 99L   // 50..99: Muda (Young Tree)
    const val STAGE_4_MIN_EXP = 100L  // 100+: Tinggi (Tall Flowering & Fruiting Tree)

    fun stageForExp(totalExp: Long): TreeStage = when {
        totalExp <= STAGE_1_MAX_EXP -> TreeStage.SPROUT
        totalExp <= STAGE_2_MAX_EXP -> TreeStage.SAPLING
        totalExp <= STAGE_3_MAX_EXP -> TreeStage.YOUNG_TREE
        else -> TreeStage.TALL_TREE
    }

    fun progressToNextStage(totalExp: Long): Float {
        val stage = stageForExp(totalExp)
        val next = stage.nextStageExp ?: return 1f
        val span = (next - stage.minExp).coerceAtLeast(1L)
        val earned = (totalExp - stage.minExp).coerceIn(0L, span)
        return earned.toFloat() / span.toFloat()
    }

    fun isWithinWakeWindow(time: LocalTime = LocalTime.now()): Boolean {
        val start = LocalTime.of(WAKE_WINDOW_START_HOUR, WAKE_WINDOW_START_MINUTE)
        val end = LocalTime.of(WAKE_WINDOW_END_HOUR, WAKE_WINDOW_END_MINUTE)
        return !time.isBefore(start) && !time.isAfter(end)
    }

    fun isMorningAmbientTime(time: LocalTime = LocalTime.now()): Boolean {
        return time.hour in MORNING_AMBIENT_START_HOUR until MORNING_AMBIENT_END_HOUR
    }

    fun generateRoomCode(): String {
        val chars = ROOM_CODE_ALPHABET
        return buildString(ROOM_CODE_LENGTH) {
            repeat(ROOM_CODE_LENGTH) {
                append(chars.random())
            }
        }
    }

    fun highestMilestoneForStreak(streak: Long): StreakMilestone? =
        StreakMilestone.entries.lastOrNull { streak >= it.daysThreshold }

    fun exactMilestoneForStreak(streak: Long): StreakMilestone? =
        StreakMilestone.entries.firstOrNull { it.daysThreshold == streak }

    fun nextMilestoneForStreak(streak: Long): StreakMilestone? =
        StreakMilestone.entries.firstOrNull { it.daysThreshold > streak }
}

enum class TreeStage(
    val index: Int,
    val roman: String,
    val label: String,
    val subtitle: String,
    val minExp: Long,
    val nextStageExp: Long?,
) {
    SPROUT(
        index = 0,
        roman = "I",
        label = "tunas",
        subtitle = "Tunas Kecil",
        minExp = 0L,
        nextStageExp = TreeConfig.STAGE_1_MAX_EXP + 1L,
    ),
    SAPLING(
        index = 1,
        roman = "II",
        label = "bibit",
        subtitle = "Bibit Rimbun",
        minExp = TreeConfig.STAGE_1_MAX_EXP + 1L,
        nextStageExp = TreeConfig.STAGE_2_MAX_EXP + 1L,
    ),
    YOUNG_TREE(
        index = 2,
        roman = "III",
        label = "muda",
        subtitle = "Pohon Muda",
        minExp = TreeConfig.STAGE_2_MAX_EXP + 1L,
        nextStageExp = TreeConfig.STAGE_3_MAX_EXP + 1L,
    ),
    TALL_TREE(
        index = 3,
        roman = "IV",
        label = "tinggi",
        subtitle = "Pohon Berbunga & Berbuah",
        minExp = TreeConfig.STAGE_4_MIN_EXP,
        nextStageExp = null,
    ),
}

enum class StreakMilestone(
    val daysThreshold: Long,
    val title: String,
    val badgeTag: String,
) {
    THREE_DAYS(3L, "Akar Pertama", "3 HARI"),
    SEVEN_DAYS(7L, "Sepekan Harmonis", "7 HARI"),
    FOURTEEN_DAYS(14L, "Dua Pekan Mekar", "14 HARI"),
    THIRTY_DAYS(30L, "Sebulan Bersemi", "30 HARI"),
    SIXTY_DAYS(60L, "Pohon Rindang", "60 HARI"),
    HUNDRED_DAYS(100L, "Seratus Pagi Abadi", "100 HARI"),
}
