package com.Tumbuhbersama

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.notifications.ChatNotificationManager
import com.Tumbuhbersama.ui.auth.AuthScreen
import com.Tumbuhbersama.ui.chat.ChatScreen
import com.Tumbuhbersama.ui.chat.ChatViewModel
import com.Tumbuhbersama.ui.chat.ChatVisibilityTracker
import com.Tumbuhbersama.ui.components.BannerState
import com.Tumbuhbersama.ui.components.InAppMessageBanner
import com.Tumbuhbersama.ui.home.HomeScreen
import com.Tumbuhbersama.ui.home.HomeViewModel
import com.Tumbuhbersama.ui.map.MapScreen
import com.Tumbuhbersama.ui.map.MapViewModel
import com.Tumbuhbersama.ui.preview.GuestPreviewScreen
import com.Tumbuhbersama.ui.profile.ProfileScreen
import com.Tumbuhbersama.ui.profile.ProfileViewModel
import com.Tumbuhbersama.ui.settings.SettingsScreen
import com.Tumbuhbersama.ui.settings.SettingsViewModel
import com.Tumbuhbersama.ui.theme.TumbuhBerduaTheme
import com.Tumbuhbersama.ui.tree.TreeScreen
import com.Tumbuhbersama.ui.tree.TreeViewModel
import com.Tumbuhbersama.widget.WidgetRefreshScheduler
import com.Tumbuhbersama.widget.refreshWidgetNow
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
data class TreeRoute(val roomCode: String)

@Serializable
data class ChatRoute(val roomCode: String)

@Serializable
data class MapRoute(val roomCode: String)

@Serializable
object SettingsRoute

@Serializable
object ProfileRoute

class MainActivity : ComponentActivity() {
    private var pendingChatRoomCode by mutableStateOf<String?>(null)

    override fun onResume() {
        super.onResume()
        runCatching { WidgetRefreshScheduler.schedule(this) }
        runCatching {
            (application as? TumbuhBerduaApp)?.container?.locationSharingController?.refreshEnvironmentState()
        }
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            refreshWidgetNow(this@MainActivity)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractChatRoomCode(intent)?.let { code ->
            pendingChatRoomCode = code
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            pendingChatRoomCode = extractChatRoomCode(intent)
        }
        setContent {
            TumbuhBerduaTheme {
                var bannerState by remember { mutableStateOf(BannerState()) }
                var openChatHandler by remember { mutableStateOf<((String) -> Unit)?>(null) }

                Box(modifier = Modifier.fillMaxSize()) {
                    TumbuhBerduaRoot(
                        pendingChatRoomCode = pendingChatRoomCode,
                        onConsumePendingChatRoom = { pendingChatRoomCode = null },
                        onUpdateBannerState = { transform -> bannerState = transform(bannerState) },
                        onRegisterOpenChat = { handler -> openChatHandler = handler },
                    )
                    InAppMessageBanner(
                        state = bannerState,
                        onDismiss = { bannerState = bannerState.dismiss() },
                        onAutoDismiss = { messageId ->
                            bannerState = bannerState.onAutoDismiss(messageId)
                        },
                        onTap = { message ->
                            bannerState = bannerState.dismiss()
                            openChatHandler?.invoke(message.roomCode)
                        },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }
    }

    internal fun extractChatRoomCode(intent: Intent?): String? {
        val candidate = intent
            ?.getStringExtra(ChatNotificationManager.EXTRA_OPEN_CHAT_ROOM_CODE)
            ?.trim()
            ?.uppercase()
            ?: return null
        return candidate.takeIf { it.matches(RoomRepository.ROOM_CODE_REGEX) }
    }
}

@Composable
fun TumbuhBerduaRoot(
    pendingChatRoomCode: String? = null,
    onConsumePendingChatRoom: () -> Unit = {},
    onUpdateBannerState: ((BannerState) -> BannerState) -> Unit = {},
    onRegisterOpenChat: (((String) -> Unit)?) -> Unit = {},
) {
    val context = LocalContext.current
    val isFirebaseReady = remember(context) {
        FirebaseApp.getApps(context).isNotEmpty()
    }
    if (!isFirebaseReady) {
        FirebaseNotConfiguredScreen()
        return
    }

    var currentUser by remember {
        mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull())
    }
    var showGuestPreview by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = runCatching { auth.currentUser }.getOrNull()
            if (currentUser != null) {
                showGuestPreview = false
            }
        }
        val tokenListener = FirebaseAuth.IdTokenListener { auth ->
            currentUser = runCatching { auth.currentUser }.getOrNull()
        }
        runCatching {
            Firebase.auth.addAuthStateListener(listener)
            Firebase.auth.addIdTokenListener(tokenListener)
        }
        onDispose {
            runCatching {
                Firebase.auth.removeAuthStateListener(listener)
                Firebase.auth.removeIdTokenListener(tokenListener)
            }
        }
    }

    val user = currentUser
    if (user == null) {
        LaunchedEffect(Unit) {
            onUpdateBannerState { it.reset() }
            onRegisterOpenChat(null)
        }
        if (showGuestPreview) {
            GuestPreviewScreen(
                onBackToAuth = { showGuestPreview = false },
                onAuthSuccess = {
                    showGuestPreview = false
                    currentUser = Firebase.auth.currentUser
                },
            )
        } else {
            AuthScreen(
                onAuthSuccess = {
                    showGuestPreview = false
                    currentUser = Firebase.auth.currentUser
                },
                onEnterGuestPreview = { showGuestPreview = true },
            )
        }
    } else {
        key(user.uid) {
            AuthenticatedNavHost(
                currentUserId = user.uid,
                pendingChatRoomCode = pendingChatRoomCode,
                onConsumePendingChatRoom = onConsumePendingChatRoom,
                onUpdateBannerState = onUpdateBannerState,
                onRegisterOpenChat = onRegisterOpenChat,
                onSignedOut = { currentUser = Firebase.auth.currentUser },
            )
        }
    }
}

@Composable
private fun FirebaseNotConfiguredScreen() {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Konfigurasi Firebase belum terpasang.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("firebase_not_configured_text"),
            )
        }
    }
}

@Composable
private fun AuthenticatedNavHost(
    currentUserId: String,
    pendingChatRoomCode: String?,
    onConsumePendingChatRoom: () -> Unit,
    onUpdateBannerState: ((BannerState) -> BannerState) -> Unit,
    onRegisterOpenChat: (((String) -> Unit)?) -> Unit,
    onSignedOut: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = remember(context) { context.applicationContext as TumbuhBerduaApp }

    // Move a session saved by an older build onto this account exactly once, so a different
    // account signing in later on the same device never inherits this room. Afterwards verify the
    // remembered room still exists and still includes this user; if not, delete any orphaned
    // location doc before clearing the local room code.
    LaunchedEffect(currentUserId) {
        app.container.preferencesRepository.adoptLegacySession(currentUserId)
        val rememberedCode = app.container.preferencesRepository.getRoomCodeOnce(currentUserId)
        if (rememberedCode.isNotBlank()) {
            when (app.container.roomRepository.checkRoomMembership(rememberedCode)) {
                RoomRepository.RoomMembershipStatus.MissingOrNotMember -> {
                    runCatching { app.container.locationRepositoryOrNull?.stopSharing(rememberedCode) }
                        .onFailure { if (it is CancellationException) throw it }
                    app.container.preferencesRepository.clearRoomCode(currentUserId)
                }
                is RoomRepository.RoomMembershipStatus.Member,
                RoomRepository.RoomMembershipStatus.UnknownError -> Unit
            }
        }
    }

    val savedRoomCode by app.container.preferencesRepository.roomCodeFlow(currentUserId)
        .collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(currentUserId, savedRoomCode) {
        if (savedRoomCode.isNullOrBlank()) {
            app.container.locationSharingController.setSession(currentUserId, "", null)
            app.container.activeRoomFlow.value = null
        }
    }

    DisposableEffect(currentUserId) {
        onDispose {
            app.container.locationSharingController.setSession("", "", null)
            app.container.activeRoomFlow.value = null
        }
    }

    val isChatVisible by ChatVisibilityTracker.isChatVisible.collectAsStateWithLifecycle()
    LaunchedEffect(isChatVisible) {
        if (isChatVisible) {
            onUpdateBannerState { it.dismiss() }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(currentUserId, savedRoomCode, lifecycleOwner) {
        onUpdateBannerState { it.reset() }
        val roomCode = savedRoomCode
        if (roomCode.isNullOrBlank()) return@LaunchedEffect

        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var seededThisForeground = false
            app.container.chatMessagesHub
                .observeMessages(roomCode)
                .catch { /* Foreground banner is best-effort; Tree/Chat handle error UI. */ }
                .collect { messages ->
                    if (!seededThisForeground) {
                        seededThisForeground = true
                        onUpdateBannerState { it.seedKnownMessages(messages) }
                    } else {
                        val chatVisibleNow = ChatVisibilityTracker.isChatVisible.value
                        onUpdateBannerState { state ->
                            state.onMessagesReceived(
                                messages = messages,
                                currentUserId = currentUserId,
                                isChatVisible = chatVisibleNow,
                            )
                        }
                    }
                }
        }
    }

    val initialRoomCode = savedRoomCode
    if (initialRoomCode == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    val navController = rememberNavController()
    DisposableEffect(navController, currentUserId, savedRoomCode) {
        val openChat: (String) -> Unit = { messageRoomCode ->
            val targetRoomCode = messageRoomCode.ifBlank { savedRoomCode.orEmpty() }.trim().uppercase()
            if (targetRoomCode.isNotBlank()) {
                navController.navigate(ChatRoute(targetRoomCode)) {
                    launchSingleTop = true
                }
            }
        }
        onRegisterOpenChat(openChat)
        onDispose {
            onRegisterOpenChat(null)
        }
    }

    val startDestination: Any = remember(currentUserId) {
        if (initialRoomCode.isNotBlank()) TreeRoute(initialRoomCode) else HomeRoute
    }

    LaunchedEffect(pendingChatRoomCode, initialRoomCode) {
        val requestedCode = pendingChatRoomCode?.trim()?.uppercase()
        if (!requestedCode.isNullOrBlank()) {
            navController.navigate(ChatRoute(requestedCode)) {
                launchSingleTop = true
            }
            onConsumePendingChatRoom()
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
    ) {
        composable<HomeRoute> {
            val homeViewModel: HomeViewModel = viewModel(
                key = "home_$currentUserId",
                factory = viewModelFactory {
                    initializer {
                        val application = checkNotNull(this[APPLICATION_KEY]) as TumbuhBerduaApp
                        HomeViewModel(
                            currentUserId = currentUserId,
                            roomRepository = application.container.roomRepository,
                            preferencesRepository = application.container.preferencesRepository,
                        )
                    }
                },
            )
            HomeScreen(
                viewModel = homeViewModel,
                onRoomEntered = { code ->
                    navController.navigate(TreeRoute(code)) {
                        popUpTo<HomeRoute> { inclusive = true }
                    }
                },
                onOpenProfile = { navController.navigate(ProfileRoute) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
            )
        }

        composable<TreeRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<TreeRoute>()
            val treeViewModel: TreeViewModel = viewModel(
                key = "tree_${currentUserId}_${route.roomCode}",
                factory = viewModelFactory {
                    initializer {
                        val application = checkNotNull(this[APPLICATION_KEY]) as TumbuhBerduaApp
                        TreeViewModel(
                            roomCode = route.roomCode,
                            currentUserId = currentUserId,
                            roomRepository = application.container.roomRepository,
                            chatRepository = application.container.chatRepository,
                            preferencesRepository = application.container.preferencesRepository,
                            ambientAudioEngine = application.container.ambientAudioEngine,
                            chatMessagesHub = application.container.chatMessagesHub,
                            locationRepository = application.container.locationRepositoryOrNull,
                            locationSharingController = application.container.locationSharingController,
                            activeRoomSink = application.container.activeRoomFlow,
                        )
                    }
                },
            )
            TreeScreen(
                roomCode = route.roomCode,
                viewModel = treeViewModel,
                onOpenChat = { navController.navigate(ChatRoute(route.roomCode)) },
                onOpenMap = { navController.navigate(MapRoute(route.roomCode)) },
                onOpenProfile = { navController.navigate(ProfileRoute) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onRoomUnavailable = {
                    navController.navigate(HomeRoute) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<MapRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<MapRoute>()
            val mapViewModel: MapViewModel = viewModel(
                key = "map_${currentUserId}_${route.roomCode}",
                factory = viewModelFactory {
                    initializer {
                        val application = checkNotNull(this[APPLICATION_KEY]) as TumbuhBerduaApp
                        MapViewModel(
                            appContext = application.applicationContext,
                            roomCode = route.roomCode,
                            currentUserId = currentUserId,
                            roomRepository = application.container.roomRepository,
                            locationRepository = application.container.locationRepository,
                            preferencesRepository = application.container.preferencesRepository,
                            locationSharingController = application.container.locationSharingController,
                            activeRoomFlow = application.container.activeRoomFlow,
                        )
                    }
                },
            )
            MapScreen(
                viewModel = mapViewModel,
                onNavigateBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(SettingsRoute) },
            )
        }

        composable<ChatRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<ChatRoute>()
            val chatViewModel: ChatViewModel = viewModel(
                key = "chat_${currentUserId}_${route.roomCode}",
                factory = viewModelFactory {
                    initializer {
                        val application = checkNotNull(this[APPLICATION_KEY]) as TumbuhBerduaApp
                        ChatViewModel(
                            appContext = application.applicationContext,
                            roomCode = route.roomCode,
                            currentUserId = currentUserId,
                            roomRepository = application.container.roomRepository,
                            chatRepository = application.container.chatRepository,
                            chatMessagesHub = application.container.chatMessagesHub,
                        )
                    }
                },
            )
            ChatScreen(
                roomCode = route.roomCode,
                viewModel = chatViewModel,
                onNavigateBack = { navController.popBackStack() },
                onRoomUnavailable = {
                    navController.navigate(HomeRoute) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<SettingsRoute> {
            val settingsViewModel: SettingsViewModel = viewModel(
                key = "settings_$currentUserId",
                factory = viewModelFactory {
                    initializer {
                        val application = checkNotNull(this[APPLICATION_KEY]) as TumbuhBerduaApp
                        SettingsViewModel(
                            appContext = application.applicationContext,
                            currentUserId = currentUserId,
                            roomRepository = application.container.roomRepository,
                            preferencesRepository = application.container.preferencesRepository,
                            reminderScheduler = application.container.reminderScheduler,
                            ambientAudioEngine = application.container.ambientAudioEngine,
                            locationRepository = application.container.locationRepositoryOrNull,
                            locationSharingController = application.container.locationSharingController,
                        )
                    }
                },
            )
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = { navController.popBackStack() },
                onOpenProfile = { navController.navigate(ProfileRoute) },
                onLeftRoom = {
                    navController.navigate(HomeRoute) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onSignedOut = onSignedOut,
            )
        }

        composable<ProfileRoute> {
            val profileViewModel: ProfileViewModel = viewModel(
                key = "profile_$currentUserId",
                factory = viewModelFactory {
                    initializer {
                        val application = checkNotNull(this[APPLICATION_KEY]) as TumbuhBerduaApp
                        ProfileViewModel(
                            currentUserId = currentUserId,
                            roomRepository = application.container.roomRepository,
                            preferencesRepository = application.container.preferencesRepository,
                        )
                    }
                },
            )
            ProfileScreen(
                viewModel = profileViewModel,
                onNavigateBack = { navController.popBackStack() },
                onSignedOut = onSignedOut,
            )
        }
    }
}
