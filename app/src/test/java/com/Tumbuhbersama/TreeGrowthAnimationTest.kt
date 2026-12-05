package com.Tumbuhbersama

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performClick
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.config.TreeStage
import com.Tumbuhbersama.ui.components.BotanicalTreeWindow
import com.Tumbuhbersama.ui.components.GrowthReactionType
import com.Tumbuhbersama.ui.components.TreeGrowthSnapshot
import com.Tumbuhbersama.ui.components.computeGrowthStretchFactor
import com.Tumbuhbersama.ui.components.computeStageMorphInScale
import com.Tumbuhbersama.ui.components.computeTapScaleBounce
import com.Tumbuhbersama.ui.components.computeTapSwayImpulse
import com.Tumbuhbersama.ui.components.computeWithinStageScale
import com.Tumbuhbersama.ui.components.evaluateTreeGrowthReaction
import com.Tumbuhbersama.ui.theme.TumbuhBerduaTheme
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TreeGrowthAnimationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun evaluateTreeGrowthReaction_distinguishesInitialPartnerSelfAndStageUp() {
        val base = TreeGrowthSnapshot(
            totalExp = 10L,
            stage = TreeStage.SPROUT,
            meAwakeToday = false,
            partnerAwakeToday = false,
        )

        assertEquals(GrowthReactionType.NONE, evaluateTreeGrowthReaction(null, base))
        assertEquals(GrowthReactionType.NONE, evaluateTreeGrowthReaction(base, base))

        val partnerCheckedIn = base.copy(totalExp = 11L, partnerAwakeToday = true)
        assertEquals(
            GrowthReactionType.PARTNER_CHECK_IN,
            evaluateTreeGrowthReaction(base, partnerCheckedIn),
        )

        val selfCheckedIn = base.copy(totalExp = 11L, meAwakeToday = true)
        assertEquals(
            GrowthReactionType.SELF_CHECK_IN,
            evaluateTreeGrowthReaction(base, selfCheckedIn),
        )

        val stagedUp = base.copy(
            totalExp = 20L,
            stage = TreeStage.SAPLING,
            partnerAwakeToday = true,
        )
        assertEquals(
            GrowthReactionType.STAGE_UP,
            evaluateTreeGrowthReaction(base, stagedUp),
        )
    }

    @Test
    fun growthMath_progressesSmoothlyAndSettlesAtBounds() {
        val startScale = computeWithinStageScale(0f)
        val midScale = computeWithinStageScale(0.5f)
        val endScale = computeWithinStageScale(1f)
        assertTrue(startScale < midScale && midScale < endScale)

        assertEquals(0f, computeGrowthStretchFactor(0f), 0.0001f)
        assertEquals(0f, computeGrowthStretchFactor(1f), 0.0001f)
        assertTrue(computeGrowthStretchFactor(0.42f) > 0.05f)

        assertTrue(computeStageMorphInScale(0f) < 0.8f)
        assertEquals(1f, computeStageMorphInScale(1f), 0.0001f)
    }

    @Test
    fun botanicalTreeWindow_displaysPartnerCheckInAndStageUpReactionsThenSettles() {
        var totalExp by mutableLongStateOf(18L)
        var partnerAwake by mutableStateOf(false)

        composeRule.setContent {
            TumbuhBerduaTheme {
                BotanicalTreeWindow(
                    stage = TreeConfig.stageForExp(totalExp),
                    currentTime = LocalTime.of(6, 30),
                    totalExp = totalExp,
                    meAwakeToday = false,
                    partnerAwakeToday = partnerAwake,
                    animationsEnabledOverride = true,
                    modifier = Modifier.size(width = 216.dp, height = 310.dp),
                )
            }
        }

        composeRule.onNodeWithTag("botanical_tree_window").assertIsDisplayed()
        composeRule.onNodeWithTag("tree_growth_reaction_pill").assertDoesNotExist()

        // Partner checks in -> EXP 18 -> 19 (still SPROUT)
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle {
            totalExp = 19L
            partnerAwake = true
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tree_growth_reaction_pill")
            .assertIsDisplayed()
            .assertTextEquals("Pasangan menyiram pohon 🌱")

        // Settles after growth burst and exit fade-out complete
        composeRule.mainClock.advanceTimeBy(2300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tree_growth_reaction_pill")
            .assertDoesNotExist()

        // Next check-in triggers Stage Up -> SAPLING (EXP 20)
        composeRule.runOnIdle {
            totalExp = 20L
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tree_growth_reaction_pill")
            .assertIsDisplayed()
            .assertTextEquals("Naik tahap! Pohon tumbuh ✨")
    }

    @Test
    fun tapAnimationMath_producesSquashReboundAndVisibleSwayThenSettles() {
        assertEquals(0f to 0f, computeTapScaleBounce(0f))
        assertEquals(0f to 0f, computeTapScaleBounce(1f))
        val (pressDx, pressDy) = computeTapScaleBounce(0.09f)
        assertTrue(pressDx > 0.02f)
        assertTrue(pressDy < -0.02f)

        val (reboundDx, reboundDy) = computeTapScaleBounce(0.35f)
        assertTrue(reboundDy > 0.04f)
        assertTrue(reboundDx < -0.01f)

        assertEquals(0f, computeTapSwayImpulse(0f), 0.0001f)
        assertEquals(0f, computeTapSwayImpulse(1f), 0.0001f)
        assertTrue(computeTapSwayImpulse(0.14f) > 5f)
        assertTrue(computeTapSwayImpulse(0.42f) < -3f)
    }

    @Test
    fun botanicalTreeWindow_handlesRapidTapsAndInvokesCallback() {
        var tapCount = 0

        composeRule.setContent {
            TumbuhBerduaTheme {
                BotanicalTreeWindow(
                    stage = TreeStage.SPROUT,
                    currentTime = LocalTime.of(8, 30),
                    totalExp = 2L,
                    animationsEnabledOverride = true,
                    onTreeTap = { tapCount += 1 },
                    modifier = Modifier.size(width = 178.dp, height = 218.dp),
                )
            }
        }

        val treeWindow = composeRule.onNodeWithTag("botanical_tree_window")
        treeWindow.assertIsDisplayed()
        treeWindow.performClick()
        composeRule.mainClock.advanceTimeBy(120L)
        treeWindow.performClick()
        composeRule.mainClock.advanceTimeBy(950L)
        composeRule.waitForIdle()

        assertEquals(2, tapCount)
    }
}
