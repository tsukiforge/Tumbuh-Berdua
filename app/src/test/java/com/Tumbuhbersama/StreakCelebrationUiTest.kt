package com.Tumbuhbersama

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.Tumbuhbersama.data.model.RoomMember
import com.Tumbuhbersama.ui.components.PairRhythmRow
import com.Tumbuhbersama.ui.components.StreakCelebrationEvent
import com.Tumbuhbersama.ui.components.StreakCelebrationOverlay
import com.Tumbuhbersama.ui.theme.TumbuhBerduaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class StreakCelebrationUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pairRhythmRow_updatesAnimatedStreakCounterWhenIncremented() {
        var streakState by mutableLongStateOf(2L)
        var pulseKey by mutableIntStateOf(0)

        composeRule.setContent {
            TumbuhBerduaTheme {
                PairRhythmRow(
                    me = RoomMember(uid = "u1", nickname = "Rani", lastWakeDate = "2026-11-28"),
                    partner = RoomMember(uid = "u2", nickname = "Bima", lastWakeDate = ""),
                    todayDate = "2026-11-28",
                    streak = streakState,
                    streakPulseKey = pulseKey,
                )
            }
        }

        composeRule.onNodeWithTag("shared_streak_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("shared_streak_count").assertTextEquals("02")

        composeRule.runOnIdle {
            streakState = 3L
            pulseKey = 1
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("shared_streak_count").assertTextEquals("03")
    }

    @Test
    fun streakCelebrationOverlay_displaysIncrementedCountAndDismissesOnTap() {
        var visible by mutableStateOf(true)
        var dismissed = false

        composeRule.setContent {
            TumbuhBerduaTheme {
                StreakCelebrationOverlay(
                    event = StreakCelebrationEvent(
                        previousStreak = 4L,
                        newStreak = 5L,
                        triggerKey = 1,
                    ),
                    visible = visible,
                    onDismiss = {
                        dismissed = true
                        visible = false
                    },
                )
            }
        }

        composeRule.onNodeWithTag("streak_celebration_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("STREAK BERSAMA +1 HARI", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("streak_celebration_count", useUnmergedTree = true).assertTextEquals("5 Hari")

        composeRule.onNodeWithTag("streak_celebration_dismiss").performClick()
        composeRule.waitForIdle()

        assertTrue(dismissed)
    }
}
