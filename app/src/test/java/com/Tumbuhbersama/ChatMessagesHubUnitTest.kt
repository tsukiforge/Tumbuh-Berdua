package com.Tumbuhbersama

import com.Tumbuhbersama.data.ChatMessagesHub
import com.Tumbuhbersama.data.model.CoupleMessage
import com.google.firebase.Timestamp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatMessagesHubUnitTest {

    private fun sampleMessages(count: Int): List<CoupleMessage> = (1..count).map { idx ->
        CoupleMessage(
            id = "m$idx",
            roomCode = "K7M9P2",
            senderUid = if (idx % 2 == 0) "partner" else "me",
            senderNickname = "Rani",
            text = "Pesan ke-$idx",
            createdAt = Timestamp(1_700_000_000L + idx, 0),
        )
    }

    @Test
    fun multipleConsumersShareSingleUpstreamAndCoordinatorReceivesLast20() = runTest {
        val hubScope = TestScope(UnconfinedTestDispatcher(testScheduler))
        var upstreamOpenCount = 0
        var upstreamCloseCount = 0
        val upstreamSource = MutableSharedFlow<List<CoupleMessage>>(replay = 1)

        val hub = ChatMessagesHub(
            observeUpstream = {
                callbackFlow {
                    upstreamOpenCount++
                    val job = launch {
                        upstreamSource.collect { trySend(it) }
                    }
                    awaitClose {
                        upstreamCloseCount++
                        job.cancel()
                    }
                }
            },
            scope = hubScope,
            stopTimeoutMillis = 5_000L,
            currentUidProvider = { "me" },
        )

        val bannerCollector = async { hub.observeMessages("K7M9P2").take(1).toList() }
        val chatCollector = async { hub.observeMessages("K7M9P2").take(1).toList() }
        val coordinatorCollector = async { hub.observeRecentMessages("K7M9P2", limit = 20).take(1).toList() }
        runCurrent()

        assertEquals(1, upstreamOpenCount)
        val hundredMessages = sampleMessages(100)
        upstreamSource.emit(hundredMessages)
        runCurrent()

        assertEquals(100, bannerCollector.await().single().size)
        assertEquals(100, chatCollector.await().single().size)
        val coordinatorBatch = coordinatorCollector.await().single()
        assertEquals(20, coordinatorBatch.size)
        assertEquals("m81", coordinatorBatch.first().id)
        assertEquals("m100", coordinatorBatch.last().id)

        // All subscribers finished; within 5000ms WhileSubscribed timeout upstream stays open
        hubScope.advanceTimeBy(4_900L)
        runCurrent()
        assertEquals(0, upstreamCloseCount)

        // Resubscribing within 5s reuses the single existing listener
        val quickResub = async { hub.observeMessages("K7M9P2").take(1).toList() }
        upstreamSource.emit(hundredMessages)
        runCurrent()
        quickResub.await()
        assertEquals(1, upstreamOpenCount)

        // After 5000ms with no subscribers, upstream closes cleanly
        hubScope.advanceTimeBy(5_100L)
        runCurrent()
        assertEquals(1, upstreamCloseCount)
    }
}
