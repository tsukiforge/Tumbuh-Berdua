package com.Tumbuhbersama

import android.app.Application
import android.content.Context
import com.Tumbuhbersama.audio.MorningAmbientAudioEngine
import com.Tumbuhbersama.data.ChatMessagesHub
import com.Tumbuhbersama.data.ChatRepository
import com.Tumbuhbersama.data.LocationRepository
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.location.LocationSharingController
import com.Tumbuhbersama.notifications.AppForegroundTracker
import com.Tumbuhbersama.notifications.ChatNotificationCoordinator
import com.Tumbuhbersama.notifications.NotificationDispatcher
import com.Tumbuhbersama.notifications.ReminderScheduler
import com.Tumbuhbersama.widget.WidgetRefreshScheduler
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val appContext = application.applicationContext
    val isFirebaseConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)
    val databaseId: String by lazy { resolveFirestoreDatabaseId(appContext) }
    val firestoreOrNull: FirebaseFirestore? by lazy {
        if (!isFirebaseConfigured) return@lazy null
        runCatching {
            createFirestore(appContext)
        }.recoverCatching {
            FirebaseFirestore.getInstance()
        }.getOrNull()
    }
    val firestore: FirebaseFirestore
        get() = checkNotNull(firestoreOrNull) { "Konfigurasi Firebase belum terpasang." }
    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }
    val roomRepositoryOrNull: RoomRepository? by lazy {
        firestoreOrNull?.let { RoomRepository(it) }
    }
    val roomRepository: RoomRepository
        get() = checkNotNull(roomRepositoryOrNull) { "Konfigurasi Firebase belum terpasang." }
    val chatRepositoryOrNull: ChatRepository? by lazy {
        firestoreOrNull?.let { ChatRepository(it) }
    }
    val chatRepository: ChatRepository
        get() = checkNotNull(chatRepositoryOrNull) { "Konfigurasi Firebase belum terpasang." }
    val chatMessagesHubOrNull: ChatMessagesHub? by lazy {
        chatRepositoryOrNull?.let { ChatMessagesHub(it) }
    }
    val chatMessagesHub: ChatMessagesHub
        get() = checkNotNull(chatMessagesHubOrNull) { "Konfigurasi Firebase belum terpasang." }
    val locationRepositoryOrNull: LocationRepository? by lazy {
        firestoreOrNull?.let { LocationRepository(it) }
    }
    val locationRepository: LocationRepository
        get() = checkNotNull(locationRepositoryOrNull) { "Konfigurasi Firebase belum terpasang." }
    val activeRoomFlow = MutableStateFlow<Room?>(null)
    private val locationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val locationSharingController: LocationSharingController by lazy {
        LocationSharingController(
            appContext = appContext,
            preferencesRepository = preferencesRepository,
            locationRepositoryProvider = { locationRepositoryOrNull },
            scope = locationScope,
        )
    }
    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(appContext)
    }
    val ambientAudioEngine: MorningAmbientAudioEngine by lazy {
        MorningAmbientAudioEngine()
    }
    fun createChatNotificationCoordinator(scope: CoroutineScope): ChatNotificationCoordinator? {
        val hub = chatMessagesHubOrNull ?: return null
        return ChatNotificationCoordinator(
            appContext = appContext,
            preferencesRepository = preferencesRepository,
            chatMessagesHub = hub,
            scope = scope,
        )
    }
}

internal fun createFirestore(context: Context): FirebaseFirestore {
    val id = resolveFirestoreDatabaseId(context)
    return if (id.isBlank() || id == "(default)") {
        FirebaseFirestore.getInstance()
    } else {
        FirebaseFirestore.getInstance(id)
    }
}

internal fun resolveFirestoreDatabaseId(context: Context): String {
    return runCatching {
        val resId = context.resources.getIdentifier("firestore_database_id", "string", context.packageName)
        if (resId != 0) {
            context.getString(resId).takeIf { it.isNotBlank() } ?: "(default)"
        } else {
            "(default)"
        }
    }.getOrDefault("(default)")
}

class TumbuhBerduaApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }
        container = AppContainer(this)
        AppForegroundTracker.start()
        runCatching { WidgetRefreshScheduler.schedule(this) }
        runCatching {
            NotificationDispatcher.ensureNotificationChannel(this)
        }
        if (!container.isFirebaseConfigured) {
            return
        }
        container.createChatNotificationCoordinator(appScope)?.start()
        container.locationSharingController.start()
        appScope.launch {
            runCatching {
                val enabled = container.preferencesRepository.getEnabledReminderSlotsOnce()
                container.reminderScheduler.syncEnabledSlots(enabled)
            }
        }
    }
}
