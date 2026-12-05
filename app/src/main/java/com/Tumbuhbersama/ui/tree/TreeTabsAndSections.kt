package com.Tumbuhbersama.ui.tree

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.model.ChatSummarySnapshot
import com.Tumbuhbersama.data.model.JournalEntry
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.ui.components.AnonymousUpgradeBanner
import com.Tumbuhbersama.ui.components.BotanicalTreeWindow
import com.Tumbuhbersama.ui.components.MilestoneBadgeCard
import com.Tumbuhbersama.ui.components.PairRhythmRow
import com.Tumbuhbersama.ui.components.WakeTimelineBar
import com.Tumbuhbersama.ui.theme.AvatarPastels
import com.Tumbuhbersama.ui.theme.BotanicalSerifFamily
import java.time.LocalDate
import java.time.LocalTime

enum class TreeHomeTab(
    val label: String,
    val testTag: String,
) {
    TREE(label = "Pohon", testTag = "tree_nav_tab_tree"),
    JOURNAL(label = "Catatan", testTag = "tree_nav_tab_journal"),
}

@Composable
internal fun TreeBottomNavigationBar(
    activeTab: TreeHomeTab,
    unreadChatCount: Int,
    onSelectTab: (TreeHomeTab) -> Unit,
    onOpenChat: () -> Unit,
    onOpenMap: () -> Unit,
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.testTag("tree_bottom_navigation_bar"),
    ) {
        NavigationBarItem(
            selected = activeTab == TreeHomeTab.TREE,
            onClick = { onSelectTab(TreeHomeTab.TREE) },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Forest,
                    contentDescription = "Tab Pohon",
                )
            },
            label = { Text(TreeHomeTab.TREE.label, maxLines = 1) },
            colors = itemColors,
            modifier = Modifier.testTag(TreeHomeTab.TREE.testTag),
        )

        NavigationBarItem(
            selected = activeTab == TreeHomeTab.JOURNAL,
            onClick = { onSelectTab(TreeHomeTab.JOURNAL) },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = "Tab Catatan & Capaian",
                )
            },
            label = { Text(TreeHomeTab.JOURNAL.label, maxLines = 1) },
            colors = itemColors,
            modifier = Modifier.testTag(TreeHomeTab.JOURNAL.testTag),
        )

        NavigationBarItem(
            selected = false,
            onClick = onOpenChat,
            icon = {
                BadgedBox(
                    badge = {
                        if (unreadChatCount > 0) {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ) {
                                Text(
                                    text = if (unreadChatCount > 99) "99+" else unreadChatCount.toString(),
                                )
                            }
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = "Buka Obrolan Berdua",
                    )
                }
            },
            label = { Text("Obrolan", maxLines = 1) },
            colors = itemColors,
            modifier = Modifier.testTag("tree_nav_tab_chat"),
        )

        NavigationBarItem(
            selected = false,
            onClick = onOpenMap,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = "Buka Peta Kita",
                )
            },
            label = { Text("Peta", maxLines = 1) },
            colors = itemColors,
            modifier = Modifier.testTag("tree_nav_tab_map"),
        )
    }
}

@Composable
internal fun TreeHeaderBar(
    roomCode: String,
    ambientSoundEnabled: Boolean,
    isLocationSharingActive: Boolean,
    onCopyCode: (String) -> Unit,
    onToggleAmbientSound: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "BOTANICA FAJAR · RUANG $roomCode",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .testTag("tree_header_eyebrow"),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                IconButton(
                    onClick = onToggleAmbientSound,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ambient_sound_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (ambientSoundEnabled) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = if (ambientSoundEnabled) {
                            "Matikan suara alam"
                        } else {
                            "Nyalakan suara alam"
                        },
                        tint = if (ambientSoundEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("tree_profile_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = "Profil akun",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("tree_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Pengaturan",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "tumbuh berdua",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
                    .testTag("tree_header_title"),
            )

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onCopyCode(roomCode) }
                    .testTag("copy_room_code_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = roomCode,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Salin kode ruangan",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        AnimatedVisibility(visible = isLocationSharingActive) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenSettings)
                    .testTag("tree_location_sharing_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "Lokasimu dibagikan",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun TreeMainTabContent(
    room: Room,
    currentUserId: String,
    currentTime: LocalTime,
    todayDate: LocalDate,
    streakPulseKey: Int,
    treeGrowthPulseKey: Int,
    isPressing: Boolean,
    ambientSoundEnabled: Boolean,
    ambientWeather: AmbientWeather,
    chatSummary: ChatSummarySnapshot,
    isLocationSharingActive: Boolean,
    journalDraft: String,
    onJournalDraftChange: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onTreeTap: () -> Unit,
    onToggleAmbientSound: () -> Unit,
    onPressWakeUp: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val stage = TreeConfig.stageForExp(room.totalExp)
    val stageProgress by animateFloatAsState(
        targetValue = TreeConfig.progressToNextStage(room.totalExp),
        animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
        label = "exp_progress",
    )
    val animatedExp by animateIntAsState(
        targetValue = room.totalExp.toInt(),
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "exp_counter",
    )
    val todayStr = todayDate.toString()
    val me = room.memberOf(currentUserId)
    val partner = room.partnerOf(currentUserId)
    val alreadyPressedToday = me?.lastWakeDate == todayStr
    val partnerAwakeToday = partner?.lastWakeDate == todayStr
    val inWakeWindow = TreeConfig.isWithinWakeWindow(currentTime)
    val canPressNow = !alreadyPressedToday && inWakeWindow && !isPressing
    val effectiveStreak = room.effectiveStreak(todayDate)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TreeHeaderBar(
            roomCode = room.roomCode,
            ambientSoundEnabled = ambientSoundEnabled,
            isLocationSharingActive = isLocationSharingActive,
            onCopyCode = onCopyCode,
            onToggleAmbientSound = onToggleAmbientSound,
            onOpenProfile = onOpenProfile,
            onOpenSettings = onOpenSettings,
        )

        WakeTimelineBar(currentTime = currentTime)

        BotanicalTreeWindow(
            stage = stage,
            currentTime = currentTime,
            ambientWeather = ambientWeather,
            totalExp = room.totalExp,
            meAwakeToday = alreadyPressedToday,
            partnerAwakeToday = partnerAwakeToday,
            growthPulseKey = treeGrowthPulseKey,
            onTreeTap = onTreeTap,
            modifier = Modifier
                .width(168.dp)
                .height(198.dp),
        )

        // Compact Stage & EXP Progress Strip
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(0.86f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${stage.roman} · ${stage.label}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = BotanicalSerifFamily,
                        fontStyle = FontStyle.Italic,
                    ),
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (stage.nextStageExp != null) {
                        "EXP $animatedExp / ${stage.nextStageExp}"
                    } else {
                        "EXP $animatedExp"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            LinearProgressIndicator(
                progress = { stageProgress },
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        // Two-member avatar rhythm + streak
        PairRhythmRow(
            me = me,
            partner = partner,
            todayDate = todayStr,
            streak = effectiveStreak,
            streakPulseKey = streakPulseKey,
        )

        // Side-by-side quick shortcuts for Chat & Map
        CoupleQuickShortcutsRow(
            unreadCount = chatSummary.unreadCount,
            onOpenChat = onOpenChat,
            onOpenMap = onOpenMap,
        )

        // Wake-Up Action Card (+ contextual morning note inside wake window)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(visible = !alreadyPressedToday && inWakeWindow) {
                    OutlinedTextField(
                        value = journalDraft,
                        onValueChange = onJournalDraftChange,
                        label = { Text("Catatan pagi singkat (opsional)") },
                        placeholder = { Text("Misal: Semangat hari ini ya!") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        },
                        supportingText = {
                            Text(
                                text = "${journalDraft.length}/${RoomRepository.MAX_JOURNAL_CHARS}",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.End,
                            )
                        },
                        maxLines = 2,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("journal_note_input"),
                    )
                }

                Button(
                    onClick = onPressWakeUp,
                    enabled = canPressNow,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("aku_bangun_button"),
                ) {
                    if (isPressing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (alreadyPressedToday) "Sudah Bangun Hari Ini 🌱" else "Aku Bangun! ☀️",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }

                if (!canPressNow && !isPressing) {
                    val gentleHint = when {
                        alreadyPressedToday && partner?.lastWakeDate == todayStr ->
                            "Kalian berdua sudah menyiram pohon hari ini (+3 EXP) 💕"
                        alreadyPressedToday ->
                            "Kamu sudah menyiram pohon pagi ini. Menunggu pasangan bangun 🌱"
                        currentTime.isBefore(LocalTime.of(TreeConfig.WAKE_WINDOW_START_HOUR, 0)) ->
                            "Pohon masih tidur nyenyak 🌙 Kembali pukul 04.00–10.00 ya."
                        else ->
                            "Matahari sudah tinggi 🌤️ Ayo bangun pagi lagi besok jam 04.00–10.00!"
                    }
                    Text(
                        text = gentleHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CoupleQuickShortcutsRow(
    unreadCount: Int,
    onOpenChat: () -> Unit,
    onOpenMap: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            onClick = onOpenChat,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                color = if (unreadCount > 0) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
            ),
            tonalElevation = 1.dp,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 58.dp)
                .testTag("couple_chat_entry_card"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = "Obrolan Berdua",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "Obrolan",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        if (unreadCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.testTag("couple_chat_unread_badge"),
                            ) {
                                Text(
                                    text = if (unreadCount > 99) "99+" else "$unreadCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = if (unreadCount > 0) "Pesan baru" else "Sapa pasangan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Surface(
            onClick = onOpenMap,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 1.dp,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 58.dp)
                .testTag("tree_open_map_button"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = "Peta Kita",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Peta Kita",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = "Jarak berdua",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun TreeJournalTabContent(
    room: Room,
    todayDate: LocalDate,
    daysTogether: Long,
    ambientSoundEnabled: Boolean,
    isLocationSharingActive: Boolean,
    onCopyCode: (String) -> Unit,
    onToggleAmbientSound: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpgradeMessage: (String) -> Unit,
    upgradeBanner: @Composable () -> Unit = {
        AnonymousUpgradeBanner(onUpgradeMessage = onUpgradeMessage)
    },
) {
    val effectiveStreak = room.effectiveStreak(todayDate)
    val activeMilestone = TreeConfig.highestMilestoneForStreak(effectiveStreak)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TreeHeaderBar(
            roomCode = room.roomCode,
            ambientSoundEnabled = ambientSoundEnabled,
            isLocationSharingActive = isLocationSharingActive,
            onCopyCode = onCopyCode,
            onToggleAmbientSound = onToggleAmbientSound,
            onOpenProfile = onOpenProfile,
            onOpenSettings = onOpenSettings,
        )

        MilestoneBadgeCard(
            milestone = activeMilestone,
            daysTogether = daysTogether,
            currentStreak = effectiveStreak,
        )

        upgradeBanner()

        SharedJournalSection(
            entries = room.journalEntries.asReversed(),
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SharedJournalSection(
    entries: List<JournalEntry>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tree_journal_section"),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Catatan Pagi Berdua",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (entries.isEmpty()) {
                Text(
                    text = "Belum ada catatan pagi. Tulis pesan singkat saat menekan Aku Bangun! 🌱",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                entries.take(12).forEach { entry ->
                    JournalEntryRow(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun JournalEntryRow(entry: JournalEntry) {
    val swatch = AvatarPastels[entry.avatarColorIndex.toInt().coerceIn(0, AvatarPastels.lastIndex)]
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(swatch),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entry.nickname,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = entry.date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = entry.message,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun NotMemberRoomView(
    roomCode: String,
    onBackHome: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Kamu bukan anggota ruangan $roomCode",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Ruangan ini milik akun lain di perangkat ini. Masuk dengan kode ruangan yang benar atau buat ruangan baru untuk akunmu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onBackHome,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.testTag("not_member_room_back_button"),
                ) {
                    Text("Kembali ke Beranda")
                }
            }
        }
    }
}

@Composable
internal fun MissingRoomView(
    roomCode: String,
    onBackHome: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Ruangan $roomCode tidak ditemukan",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Ruangan mungkin sudah dihapus atau kamu keluar dari ruangan tersebut.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onBackHome,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.testTag("missing_room_back_button"),
                ) {
                    Text("Kembali ke Beranda")
                }
            }
        }
    }
}

@Composable
internal fun ErrorRoomView(
    message: String,
    onLeaveRoom: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Tidak dapat membuka ruangan",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TextButton(
                    onClick = onLeaveRoom,
                    modifier = Modifier.testTag("error_room_back_button"),
                ) {
                    Text("Kembali ke Beranda")
                }
            }
        }
    }
}
