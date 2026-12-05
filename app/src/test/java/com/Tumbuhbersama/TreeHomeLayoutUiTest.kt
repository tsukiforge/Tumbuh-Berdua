package com.Tumbuhbersama

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.Tumbuhbersama.data.model.ChatSummarySnapshot
import com.Tumbuhbersama.data.model.JournalEntry
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.data.model.RoomMember
import com.Tumbuhbersama.ui.tree.RoomUiState
import com.Tumbuhbersama.ui.tree.TreeHomeTab
import com.Tumbuhbersama.ui.tree.TreeScreenScaffold
import com.Tumbuhbersama.ui.tree.TreeScreenState
import com.Tumbuhbersama.ui.theme.TumbuhBerduaTheme
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TreeHomeLayoutUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleState(): TreeScreenState {
        val room = Room(
            id = "HRH8QF",
            roomCode = "HRH8QF",
            creatorUid = "u1",
            memberUids = listOf("u1", "u2"),
            members = mapOf(
                "u1" to RoomMember(uid = "u1", nickname = "Fajar", avatarColorIndex = 0),
                "u2" to RoomMember(uid = "u2", nickname = "Rani", avatarColorIndex = 1),
            ),
            totalExp = 5L,
            streak = 4L,
            journalEntries = listOf(
                JournalEntry(
                    uid = "u2",
                    nickname = "Rani",
                    message = "Selamat pagi sayang!",
                    date = "2026-12-05",
                    avatarColorIndex = 1,
                ),
            ),
        )
        return TreeScreenState(
            roomState = RoomUiState.Ready(room),
            currentUserId = "u1",
            currentTime = LocalTime.of(7, 30),
            todayDate = LocalDate.of(2026, 12, 5),
            daysTogether = 12L,
            chatSummary = ChatSummarySnapshot(unreadCount = 2),
        )
    }

    @Test
    fun treeHomeShowsBottomNavAndShortcutsAndSwitchesToJournalTab() {
        var openChatCount = 0
        var openMapCount = 0
        val state = sampleState()

        composeRule.setContent {
            var activeTab by remember { mutableStateOf(TreeHomeTab.TREE) }
            var draft by remember { mutableStateOf("") }
            val snackbarHostState = remember { SnackbarHostState() }

            TumbuhBerduaTheme {
                TreeScreenScaffold(
                    roomCode = "HRH8QF",
                    state = state,
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    isLocationSharingActive = true,
                    journalDraft = draft,
                    onJournalDraftChange = { draft = it },
                    snackbarHostState = snackbarHostState,
                    onCopyCode = {},
                    onTreeTap = {},
                    onToggleAmbientSound = {},
                    onPressWakeUp = {},
                    onUpgradeMessage = {},
                    onOpenChat = { openChatCount += 1 },
                    onOpenMap = { openMapCount += 1 },
                    onOpenProfile = {},
                    onOpenSettings = {},
                    onClearMissingRoom = {},
                    upgradeBanner = {},
                )
            }
        }

        // Bottom bar and 4 items exist and are visible
        composeRule.onNodeWithTag("tree_bottom_navigation_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("tree_nav_tab_tree").assertIsDisplayed()
        composeRule.onNodeWithTag("tree_nav_tab_journal").assertIsDisplayed()
        composeRule.onNodeWithTag("tree_nav_tab_chat").assertIsDisplayed()
        composeRule.onNodeWithTag("tree_nav_tab_map").assertIsDisplayed()

        // Priority Tree tab elements exist
        composeRule.onNodeWithTag("tree_header_title").assertIsDisplayed()
        composeRule.onNodeWithTag("tree_location_sharing_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("botanical_tree_window").assertIsDisplayed()
        composeRule.onNodeWithTag("couple_chat_entry_card").assertExists()
        composeRule.onNodeWithTag("couple_chat_unread_badge", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("tree_open_map_button").assertExists()
        composeRule.onNodeWithTag("aku_bangun_button").assertExists()
        composeRule.onNodeWithTag("tree_journal_section").assertDoesNotExist()

        // Tapping quick shortcuts & bottom nav Chat/Map callbacks work
        composeRule.onNodeWithTag("tree_nav_tab_chat").performClick()
        composeRule.onNodeWithTag("tree_nav_tab_map").performClick()
        composeRule.onNodeWithTag("couple_chat_entry_card").performScrollTo().performClick()
        composeRule.onNodeWithTag("tree_open_map_button").performScrollTo().performClick()
        assertEquals(2, openChatCount)
        assertEquals(2, openMapCount)

        // Switching to Catatan tab displays Milestone & Shared Journal
        composeRule.onNodeWithTag("tree_nav_tab_journal").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tree_journal_section").assertExists()
        composeRule.onNodeWithText("Selamat pagi sayang!").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("botanical_tree_window").assertDoesNotExist()

        // Switching back to Pohon tab restores tree canvas
        composeRule.onNodeWithTag("tree_nav_tab_tree").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("botanical_tree_window").assertIsDisplayed()
    }
}
