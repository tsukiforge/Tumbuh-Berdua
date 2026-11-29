package com.Tumbuhbersama.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.Tumbuhbersama.data.ChatRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

private const val WIDGET_REFRESH_WORK_NAME = "widget_message_refresh"

object WidgetRefreshScheduler {
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(30, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WIDGET_REFRESH_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(WIDGET_REFRESH_WORK_NAME)
    }
}

class WidgetRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        refreshWidgetNow(applicationContext)
        return Result.success()
    }
}

suspend fun refreshWidgetNow(context: Context) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) return
        val uid = Firebase.auth.currentUser?.uid ?: return
        val roomCode = UserPreferencesRepository(context).getRoomCodeOnce(uid)
        if (roomCode.isBlank()) {
            writeWidgetMessageState(context, emptyList(), uid)
            return
        }
        val recentMessages = ChatRepository(context).getRecentMessages(roomCode)
        writeWidgetMessageState(
            context = context,
            messages = recentMessages,
            currentUid = uid,
        )
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Widget refresh is best-effort and must never make WorkManager retry forever.
    }
}
