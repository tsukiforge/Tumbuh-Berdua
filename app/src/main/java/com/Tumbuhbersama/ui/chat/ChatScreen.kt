package com.Tumbuhbersama.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Tumbuhbersama.data.model.ChatConstants
import com.Tumbuhbersama.data.model.CoupleMessage
import com.Tumbuhbersama.data.model.ReactionBadge
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.ui.theme.AvatarPastels
import com.Tumbuhbersama.ui.theme.BotanicalSerifFamily
import com.Tumbuhbersama.ui.tree.RoomUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    roomCode: String,
    viewModel: ChatViewModel,
    onNavigateBack: () -> Unit,
    onRoomUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var messageDraft by rememberSaveable { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onChatVisibilityChanged(true)
                Lifecycle.Event.ON_STOP -> viewModel.onChatVisibilityChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.onChatVisibilityChanged(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(state.bannerMessage) {
        val msg = state.bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val room = (state.roomState as? RoomUiState.Ready)?.room
    val partner = room?.partnerOf(state.currentUserId)
    val headerTitle = partner?.nickname?.ifBlank { "Pasangan" } ?: "Obrolan Berdua"
    val headerSubtitle = if (partner != null) {
        "Ruang $roomCode · Pribadi berdua"
    } else {
        "Ruang $roomCode · Menunggu pasangan"
    }
    val partnerSwatch = AvatarPastels[
        (partner?.avatarColorIndex ?: 0L).toInt().coerceIn(0, AvatarPastels.lastIndex)
    ]

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surface,
        )
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali ke pohon",
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(partnerSwatch.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = headerTitle.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = partnerSwatch,
                            )
                        }
                        Column {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (state.roomState is RoomUiState.Ready) {
                ChatComposerBar(
                    draft = messageDraft,
                    isSending = state.isSending,
                    onDraftChange = { input ->
                        messageDraft = input.take(ChatConstants.MAX_MESSAGE_CHARS)
                    },
                    onSend = {
                        viewModel.sendMessage(
                            rawText = messageDraft,
                            onSuccessClear = { messageDraft = "" },
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (val roomUi = state.roomState) {
                RoomUiState.Loading -> {
                    ChatCenteredState(
                        title = "Menyambungkan obrolan...",
                        body = "Sebentar ya, sedang membuka ruang pesan berdua.",
                        showProgress = true,
                    )
                }

                RoomUiState.Missing, RoomUiState.NotMember -> {
                    ChatCenteredActionState(
                        title = "Ruangan tidak tersedia",
                        body = "Kamu sudah tidak tergabung di ruangan $roomCode.",
                        actionLabel = "Kembali ke Beranda",
                        testTag = "chat_unavailable_back_button",
                        onAction = onRoomUnavailable,
                    )
                }

                is RoomUiState.Error -> {
                    ChatCenteredActionState(
                        title = "Tidak dapat membuka obrolan",
                        body = roomUi.message,
                        actionLabel = "Kembali",
                        testTag = "chat_error_back_button",
                        onAction = onNavigateBack,
                    )
                }

                is RoomUiState.Ready -> {
                    when (val msgUi = state.messagesState) {
                        MessagesUiState.Loading -> {
                            ChatCenteredState(
                                title = "Memuat percakapan...",
                                body = "Menyelaraskan pesan terbaru kalian.",
                                showProgress = true,
                            )
                        }

                        is MessagesUiState.Error -> {
                            ChatCenteredActionState(
                                title = "Obrolan terganggu",
                                body = msgUi.message,
                                actionLabel = "Coba Lagi",
                                testTag = "chat_retry_button",
                                onAction = viewModel::retryMessages,
                            )
                        }

                        is MessagesUiState.Ready -> {
                            ChatConversationContent(
                                room = roomUi.room,
                                messages = msgUi.messages,
                                currentUserId = state.currentUserId,
                                activeReactionMessageId = state.activeReactionMessageId,
                                onToggleReactionPicker = viewModel::openReactionPicker,
                                onDismissReactionPicker = viewModel::dismissReactionPicker,
                                onSelectReaction = viewModel::toggleReaction,
                                onQuickStarterClick = { starter ->
                                    messageDraft = starter
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatConversationContent(
    room: Room,
    messages: List<CoupleMessage>,
    currentUserId: String,
    activeReactionMessageId: String?,
    onToggleReactionPicker: (String) -> Unit,
    onDismissReactionPicker: () -> Unit,
    onSelectReaction: (CoupleMessage, String) -> Unit,
    onQuickStarterClick: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val partner = room.partnerOf(currentUserId)
    val partnerUid = partner?.uid

    LaunchedEffect(messages.size, messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    if (messages.isEmpty()) {
        ChatEmptyState(
            partnerNickname = partner?.nickname,
            onQuickStarterClick = onQuickStarterClick,
        )
        return
    }

    val zoneId = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zoneId) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onDismissReactionPicker,
            )
            .testTag("chat_messages_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            items = messages,
            key = { index, item -> item.id.ifBlank { "pending_$index" } },
        ) { index, message ->
            val currentDate = messageDate(message, zoneId, today)
            val prevDate = if (index > 0) messageDate(messages[index - 1], zoneId, today) else null
            if (index == 0 || currentDate != prevDate) {
                DateSeparatorPill(
                    label = formatDateHeader(currentDate, today),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            CoupleMessageBubbleRow(
                message = message,
                currentUserId = currentUserId,
                partnerUid = partnerUid,
                zoneId = zoneId,
                showReactionPicker = activeReactionMessageId == message.id && message.id.isNotBlank(),
                onOpenReactionPicker = { onToggleReactionPicker(message.id) },
                onSelectReaction = { emoji -> onSelectReaction(message, emoji) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoupleMessageBubbleRow(
    message: CoupleMessage,
    currentUserId: String,
    partnerUid: String?,
    zoneId: ZoneId,
    showReactionPicker: Boolean,
    onOpenReactionPicker: () -> Unit,
    onSelectReaction: (String) -> Unit,
) {
    val isMine = message.isFrom(currentUserId)
    val isReadByPartner = message.isReadByPartner(currentUserId, partnerUid)
    val reactionBadges = remember(message.reactions, currentUserId) {
        message.groupedReactions(currentUserId)
    }
    val myReaction = message.reactionOf(currentUserId)
    val timeLabel = formatMessageTime(message, zoneId)
    val swatch = AvatarPastels[
        message.senderAvatarColorIndex.toInt().coerceIn(0, AvatarPastels.lastIndex)
    ]

    val bubbleShape = if (isMine) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
    }
    val bubbleColor = if (isMine) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val bubbleBorder = if (isMine) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        AnimatedVisibility(
            visible = showReactionPicker,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
        ) {
            ReactionPickerStrip(
                selectedEmoji = myReaction,
                onSelectEmoji = onSelectReaction,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isMine && message.id.isNotBlank()) {
                IconButton(
                    onClick = onOpenReactionPicker,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("react_button_${message.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddReaction,
                        contentDescription = "Beri reaksi emoji",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Surface(
                shape = bubbleShape,
                color = bubbleColor,
                border = bubbleBorder,
                tonalElevation = if (isMine) 0.dp else 1.dp,
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(bubbleShape)
                    .combinedClickable(
                        onClick = { if (message.id.isNotBlank()) onOpenReactionPicker() },
                        onLongClick = { if (message.id.isNotBlank()) onOpenReactionPicker() },
                    )
                    .testTag("chat_bubble_${message.id}"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!isMine && message.senderNickname.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(swatch),
                            )
                            Text(
                                text = message.senderNickname,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
                        color = if (isMine) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (isMine) {
                            when {
                                message.createdAt == null -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = "Mengirim",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                                isReadByPartner -> {
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = "Dibaca pasangan",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Dibaca",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Done,
                                        contentDescription = "Terkirim",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!isMine && message.id.isNotBlank()) {
                IconButton(
                    onClick = onOpenReactionPicker,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("react_button_${message.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddReaction,
                        contentDescription = "Beri reaksi emoji",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (reactionBadges.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                reactionBadges.forEach { badge ->
                    ReactionChip(
                        badge = badge,
                        onClick = { onSelectReaction(badge.emoji) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReactionPickerStrip(
    selectedEmoji: String?,
    onSelectEmoji: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChatConstants.REACTION_EMOJIS.forEach { emoji ->
                val isSelected = emoji == selectedEmoji
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onSelectEmoji(emoji) }
                        .testTag("reaction_option_$emoji"),
                ) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = emoji,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactionChip(
    badge: ReactionBadge,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (badge.selectedByMe) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (badge.selectedByMe) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = badge.emoji,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (badge.count > 1) {
                Text(
                    text = badge.count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun DateSeparatorPill(
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun ChatComposerBar(
    draft: String,
    isSending: Boolean,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    val canSend = draft.trim().isNotEmpty() && !isSending

    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (draft.length > 400) {
                Text(
                    text = "${draft.length}/${ChatConstants.MAX_MESSAGE_CHARS}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (draft.length >= ChatConstants.MAX_MESSAGE_CHARS) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.align(Alignment.End),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text(
                            text = "Tulis pesan untuk pasangan...",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { if (canSend) onSend() },
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input"),
                )

                FilledIconButton(
                    onClick = onSend,
                    enabled = canSend,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("chat_send_button"),
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Kirim pesan",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatEmptyState(
    partnerNickname: String?,
    onQuickStarterClick: (String) -> Unit,
) {
    val partnerLabel = partnerNickname?.ifBlank { null } ?: "pasanganmu"
    val starters = listOf(
        "Pagi sayang ☀️",
        "Jangan lupa siram pohon ya 🌱",
        "Lagi ngapain hari ini?",
    )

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
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = "Ruang obrolan berdua",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = BotanicalSerifFamily,
                        fontStyle = FontStyle.Italic,
                    ),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Belum ada pesan di ruang ini. Sapa $partnerLabel dengan pesan hangat pertama kalian.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(4.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    starters.forEach { starter ->
                        SuggestionChip(
                            onClick = { onQuickStarterClick(starter) },
                            label = {
                                Text(
                                    text = starter,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatCenteredState(
    title: String,
    body: String,
    showProgress: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.widthIn(max = 360.dp),
        ) {
            if (showProgress) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ChatCenteredActionState(
    title: String,
    body: String,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit,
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
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.testTag(testTag),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale("id", "ID"))

internal fun formatMessageTime(message: CoupleMessage, zoneId: ZoneId = ZoneId.systemDefault()): String {
    val ts = message.createdAt ?: return "..."
    return Instant.ofEpochSecond(ts.seconds, ts.nanoseconds.toLong())
        .atZone(zoneId)
        .toLocalTime()
        .format(TIME_FORMATTER)
}

internal fun messageDate(
    message: CoupleMessage,
    zoneId: ZoneId = ZoneId.systemDefault(),
    fallback: LocalDate = LocalDate.now(zoneId),
): LocalDate {
    val ts = message.createdAt ?: return fallback
    return Instant.ofEpochSecond(ts.seconds, ts.nanoseconds.toLong())
        .atZone(zoneId)
        .toLocalDate()
}

internal fun formatDateHeader(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "Hari ini"
    today.minusDays(1) -> "Kemarin"
    else -> date.format(DATE_FORMATTER)
}
