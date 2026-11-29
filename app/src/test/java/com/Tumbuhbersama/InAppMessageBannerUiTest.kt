package com.Tumbuhbersama

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.ui.components.BannerMessage
import com.Tumbuhbersama.ui.components.BannerState
import com.Tumbuhbersama.ui.components.InAppMessageBanner
import com.Tumbuhbersama.ui.theme.TumbuhBerduaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class InAppMessageBannerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun banner_displaysContentAccessibilityAndNavigatesOnTap() {
        var tappedMessage: BannerMessage? = null
        var state by mutableStateOf(
            BannerState(
                activeMessage = BannerMessage(
                    id = "m1",
                    roomCode = "K7M9P2",
                    senderNickname = "Rani",
                    text = "Jangan lupa siram pohon kita ya!",
                ),
                isInitialized = true,
            )
        )

        composeRule.setContent {
            TumbuhBerduaTheme {
                InAppMessageBanner(
                    state = state,
                    onDismiss = { state = state.dismiss() },
                    onAutoDismiss = { id -> state = state.onAutoDismiss(id) },
                    onTap = { msg -> tappedMessage = msg },
                    animationsEnabledOverride = false,
                )
            }
        }

        val bannerNode = composeRule.onNodeWithTag("in_app_message_banner")
        bannerNode.assertIsDisplayed()
        bannerNode.assert(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        )
        bannerNode.assert(
            SemanticsMatcher("ContentDescription includes sender and text") { node ->
                val desc = node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
                    .joinToString(" ")
                desc.contains("Rani") && desc.contains("Jangan lupa siram pohon kita ya!")
            }
        )

        composeRule.onNodeWithTag("in_app_message_banner_sender", useUnmergedTree = true)
            .assertTextEquals("Rani")
        composeRule.onNodeWithTag("in_app_message_banner_text", useUnmergedTree = true)
            .assertTextEquals("Jangan lupa siram pohon kita ya!")

        bannerNode.performClick()
        composeRule.waitForIdle()

        assertEquals("K7M9P2", tappedMessage?.roomCode)
        assertEquals("m1", tappedMessage?.id)
    }

    @Test
    fun banner_updatesTextWithoutStackingAndAutoDismissesAfterFourPointFiveSeconds() {
        var state by mutableStateOf(
            BannerState(isInitialized = true).onIncomingMessage(
                CoupleMessage(
                    id = "m1",
                    roomCode = "K7M9P2",
                    senderUid = "partner",
                    senderNickname = "Rani",
                    text = "Pesan pertama",
                ),
                currentUserId = "me",
                isChatVisible = false,
            )
        )

        composeRule.setContent {
            TumbuhBerduaTheme {
                InAppMessageBanner(
                    state = state,
                    onDismiss = { state = state.dismiss() },
                    onAutoDismiss = { id -> state = state.onAutoDismiss(id) },
                    onTap = {},
                    animationsEnabledOverride = false,
                )
            }
        }

        composeRule.onNodeWithTag("in_app_message_banner_text", useUnmergedTree = true)
            .assertTextEquals("Pesan pertama")

        // New message arrives -> updates the single banner in place
        composeRule.runOnIdle {
            state = state.onIncomingMessage(
                CoupleMessage(
                    id = "m2",
                    roomCode = "K7M9P2",
                    senderUid = "partner",
                    senderNickname = "Rani",
                    text = "Pesan terbaru!",
                ),
                currentUserId = "me",
                isChatVisible = false,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("in_app_message_banner_text", useUnmergedTree = true)
            .assertTextEquals("Pesan terbaru!")
        assertTrue(state.isVisible)

        // Advance past 4.5s auto-dismiss timeout
        composeRule.mainClock.advanceTimeBy(BannerState.AUTO_DISMISS_MILLIS + 150L)
        composeRule.waitForIdle()

        assertFalse(state.isVisible)
        composeRule.onNodeWithTag("in_app_message_banner").assertDoesNotExist()
    }
}
