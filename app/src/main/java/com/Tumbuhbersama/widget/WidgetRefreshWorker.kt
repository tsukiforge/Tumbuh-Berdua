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
    runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) return@runCatching
        val uid = Firebase.auth.currentUser?.uid ?: return@runCatching
        val roomCode = UserPreferencesRepository(context).getRoomCodeOnce(uid)
        if (roomCode.isBlank()) {
            writeWidgetMessageState(context, emptyList(), uid)
            return@runCatching
        }
        val latest = ChatRepository(context).getLatestMessage(roomCode)
        writeWidgetMessageState(
            context = context,
            messages = latest?.let(::listOf).orEmpty(),
            currentUid = uid,
        )
    }
}
