/*
 * Copyright (c) 2014-2026 Stream.io Inc. All rights reserved.
 *
 * Licensed under the Stream License;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    https://github.com/GetStream/stream-chat-android/blob/main/LICENSE
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.getstream.chat.android.client.internal.state.internal

import app.cash.turbine.test
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryChannelsResult
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.api.state.querychannels.GroupedQueryConfig
import io.getstream.chat.android.client.channel.ChannelClient
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.errors.ChatErrorCode
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ConnectedEvent
import io.getstream.chat.android.client.events.DisconnectedEvent
import io.getstream.chat.android.client.events.MarkAllReadEvent
import io.getstream.chat.android.client.internal.offline.repository.database.internal.WriteRecorder
import io.getstream.chat.android.client.internal.state.plugin.QueryChannelsIdentifier
import io.getstream.chat.android.client.internal.state.plugin.listener.internal.ReconnectGroupQueries
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.thread.internal.ThreadLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.QueryChannelsLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.querythreads.internal.QueryThreadsLogic
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.sync.internal.PendingMessagePins
import io.getstream.chat.android.client.internal.state.sync.internal.SyncManager
import io.getstream.chat.android.client.internal.state.sync.internal.sameInstant
import io.getstream.chat.android.client.parser2.SyncedEvents
import io.getstream.chat.android.client.parser2.adapters.internal.StreamDateFormatter
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.query.CreateChannelParams
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.sync.SyncState
import io.getstream.chat.android.client.test.randomConnectedEvent
import io.getstream.chat.android.client.utils.channel.isMultiMemberPlaceholderCid
import io.getstream.chat.android.client.utils.internal.ChannelId
import io.getstream.chat.android.client.utils.internal.ServerClockOffset
import io.getstream.chat.android.client.utils.observable.Disposable
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.core.internal.coroutines.Tube
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.EventType
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.GroupedChannels
import io.getstream.chat.android.models.GroupedChannelsGroup
import io.getstream.chat.android.models.GroupedChannelsGroupQuery
import io.getstream.chat.android.models.InFilterObject
import io.getstream.chat.android.models.MemberData
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.TimeDuration
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomReaction
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.TestCall
import io.getstream.chat.android.test.asCall
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.amshove.kluent.`should not be`
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeGreaterThan
import org.amshove.kluent.shouldNotBeNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.mockingDetails
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.util.Date
import java.util.concurrent.TimeUnit

@Suppress("LargeClass")
@OptIn(InternalStreamChatApi::class)
@ExperimentalCoroutinesApi
internal class SyncManagerTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var chatClient: ChatClient
    private lateinit var logicRegistry: LogicRegistry
    private lateinit var stateRegistry: StateRegistry
    private lateinit var clientState: ClientState
    private lateinit var mutableGlobalState: MutableGlobalState
    private lateinit var repositoryFacade: RepositoryFacade
    private lateinit var user: User

    private val _syncEvents: Tube<List<ChatEvent>> = Tube()
    private val _syncState: MutableStateFlow<SyncState?> = MutableStateFlow(null)

    private val connectionState = MutableStateFlow(ConnectionState.Offline)
    private val streamDateFormatter = StreamDateFormatter()
    private val liveLocationEndedSet = mapOf("live_location_sharing_ended" to true)

    @BeforeEach
    fun setUp() {
        _syncState.value = null
        val channelLogic: ChannelLogic = mock {
            on(it.cid) doReturn randomCID()
        }

        user = randomUser()
        chatClient = mock()
        logicRegistry = mock {
            on(it.getActiveChannelsLogic()) doReturn listOf(channelLogic)
        }
        stateRegistry = mock()
        clientState = mock {
            on(it.connectionState) doReturn connectionState
        }
        mutableGlobalState = mock {
            on(it.activeLiveLocations) doReturn MutableStateFlow(emptyList())
            on(it.endLiveLocation(any())) doReturn true
        }
        repositoryFacade = mock {
            runBlocking {
                on(it.selectChannelCidsBySyncNeeded()) doReturn emptyList()
                on(it.selectChannelCidsBySyncStatus(any())) doReturn emptyList()
                on(it.selectChannels(any<List<String>>())) doReturn emptyList()
                on(it.selectMessageIdsBySyncState(any())) doReturn emptyList()
                on(it.selectReactionsBySyncStatus(any())) doReturn emptyList()
                on(it.selectDraftMessages()) doReturn emptyList()
                on(it.selectPendingDraftMessages()) doReturn emptyList()
                on(it.selectDeletedDraftMessages()) doReturn emptyList()
            }
        }
    }

    @Test
    fun `when the connection is established, a request to retry failed entities should happen`() =
        runTest(testDispatcher) {
            /* Given */
            val syncManager = buildSyncManager()

            /* When */
            syncManager.onEvent(randomConnectedEvent())

            /* Then */
            // Also read before the retries, to record the stored placeholders
            verify(repositoryFacade, times(2)).selectChannelCidsBySyncNeeded()
            verify(repositoryFacade).selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)
            verify(repositoryFacade).selectMessageIdsBySyncState(SyncStatus.AWAITING_ATTACHMENTS)
            verify(repositoryFacade).selectReactionsBySyncStatus(SyncStatus.SYNC_NEEDED)
        }

    @Test
    fun `when the connection is established, nothing is retried without offline support`() =
        runTest(testDispatcher) {
            val syncManager = buildSyncManager(retriesFailedEntities = false)

            syncManager.onEvent(randomConnectedEvent())

            // Read once, to record the stored placeholders
            verify(repositoryFacade, times(1)).selectChannelCidsBySyncNeeded()
            verify(repositoryFacade, never()).selectMessageIdsBySyncState(any())
            verify(repositoryFacade, never()).selectReactionsBySyncStatus(SyncStatus.SYNC_NEEDED)
            verify(repositoryFacade, never()).selectPendingDraftMessages()
        }

    @ParameterizedTest
    @CsvSource(
        "2026-10-14T11:13:25.61465Z, 2026-10-14T11:13:25.614650000Z, true",
        "2026-10-14T11:13:25Z, 2026-10-14T11:13:25.000000000Z, true",
        "2026-10-14T11:13:25.614650759Z, 2026-10-14T11:13:25.614650759Z, true",
        "2026-10-14T11:13:25.61465Z, 2026-10-14T11:13:25.614651000Z, false",
        "2026-10-14T11:13:25.61465Z, 2026-10-14T11:13:26.61465Z, false",
        // Dates that don't parse are compared as written.
        ", , true",
        "not a date, not a date, true",
        "2026-10-14T11:13:25Z, , false",
    )
    fun `sameInstant compares raw dates whatever the precision of their fraction`(
        raw: String?,
        other: String?,
        expected: Boolean,
    ) {
        assertEquals(expected, sameInstant(raw, other))
        assertEquals(expected, sameInstant(other, raw))
    }

    /**
     * The SDK must not handle the event at the sync cursor on every sync: it wastes resources, and some events are not
     * idempotent. The cursor's date can be written with another precision than the replayed event's.
     */
    @ParameterizedTest
    @CsvSource(
        "2026-10-14T11:13:25.614650759Z, 2026-10-14T11:13:25.614650759Z, false",
        "2026-10-14T11:13:25.61465Z, 2026-10-14T11:13:25.614650000Z, false",
        "2026-10-14T11:13:25Z, 2026-10-14T11:13:25.000000000Z, false",
        "2026-10-14T11:13:25.61465Z, 2026-10-14T11:13:25.614651000Z, true",
    )
    fun `a synced event is propagated only when it is not at the cursor's instant`(
        rawLastSyncedAt: String,
        rawCreatedAt: String,
        propagated: Boolean,
    ) = runTest(testDispatcher) {
        val createdAt = localDate()
        val testSyncState = SyncState(
            userId = randomString(),
            activeChannelIds = emptyList(),
            lastSyncedAt = createdAt,
            rawLastSyncedAt = rawLastSyncedAt,
            markedAllReadAt = createdAt,
        )
        val syncManager = buildSyncManager()
        val mockedChatEvent: ChatEvent = mock {
            on(it.createdAt) doReturn createdAt
            on(it.rawCreatedAt) doReturn rawCreatedAt
        }
        whenever(repositoryFacade.selectMessages(any())) doReturn listOf(randomMessage())
        whenever(repositoryFacade.selectChannels(any())) doReturn listOf(randomChannel())
        whenever(repositoryFacade.selectSyncState(any())) doReturn testSyncState
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn TestCall(
            Result.Success(listOf(mockedChatEvent)).synced(),
        )
        val connectingEvent = ConnectedEvent(
            type = "type",
            createdAt = createdAt,
            rawCreatedAt = rawCreatedAt,
            connectionId = randomString(),
            me = randomUser(),
        )

        _syncEvents.test {
            syncManager.onEvent(connectingEvent)

            if (propagated) assertEquals(listOf(mockedChatEvent), awaitItem()) else expectNoEvents()
        }
    }

    @Test
    fun `A sync counts every channel as synced when no event was skipped`() = runTest(testDispatcher) {
        assertEquals(setOf("messaging:a", "messaging:b"), syncedCidsAfterSkipping(emptySet(), false))
    }

    @Test
    fun `A sync leaves the channels of skipped events out of the synced ones`() = runTest(testDispatcher) {
        assertEquals(setOf("messaging:a"), syncedCidsAfterSkipping(setOf("messaging:b"), false))
    }

    @Test
    fun `A sync counts no channel as synced when a skipped event's channel is unknown`() = runTest(testDispatcher) {
        assertEquals(emptySet<String>(), syncedCidsAfterSkipping(setOf("messaging:b"), true))
    }

    private suspend fun TestScope.syncedCidsAfterSkipping(
        skippedCids: Set<String>,
        hasSkippedWithoutCid: Boolean,
    ): Set<String> {
        val createdAt = localDate()
        whenever(repositoryFacade.selectMessages(any())) doReturn listOf(randomMessage())
        whenever(repositoryFacade.selectChannels(any())) doReturn listOf(randomChannel())
        whenever(repositoryFacade.selectSyncState(any())) doReturn SyncState(
            userId = randomString(),
            activeChannelIds = emptyList(),
            lastSyncedAt = createdAt,
            rawLastSyncedAt = "2026-10-14T11:13:25.61465Z",
            markedAllReadAt = createdAt,
        )
        val event: ChatEvent = mock {
            on(it.createdAt) doReturn createdAt
            on(it.rawCreatedAt) doReturn "2026-10-14T11:13:26.000000000Z"
        }
        val synced = SyncedEvents(listOf(event), skippedCids, hasSkippedWithoutCid)
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(synced))

        return buildSyncManager().performSync(cids = listOf("messaging:a", "messaging:b")).syncedCids
    }

    @Test
    fun `test initial syncing when rawLastSyncedAt is null`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = Date()
        val rawCreatedAt = streamDateFormatter.format(createdAt)

        val mockedChatEvent: ChatEvent = mock {
            on(it.createdAt) doReturn createdAt
            on(it.rawCreatedAt) doReturn rawCreatedAt
        }

        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn TestCall(
            Result.Success(listOf(mockedChatEvent)).synced(),
        )
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn TestCall(
            Result.Success(listOf(mockedChatEvent)).synced(),
        )

        val syncManager = buildSyncManager()

        _syncEvents.test {
            /* When */
            syncManager.performSync(cids = listOf("1", "2"))

            /* Then */
            assertEquals(listOf(mockedChatEvent), awaitItem())
        }
    }

    @Test
    fun `performSync caps channel_cids at 100`() = runTest(testDispatcher) {
        /* Given */
        _syncState.value = null
        whenever(repositoryFacade.selectSyncState(any())) doReturn null
        val cids = (1..150).map { "messaging:channel-$it" }
        val expectedCids = cids.take(100)

        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn TestCall(
            Result.Success(emptyList<ChatEvent>()).synced(),
        )

        val syncManager = buildSyncManager()

        /* When */
        syncManager.performSync(cids = cids)

        /* Then */
        verify(chatClient).getSyncHistoryInternal(eq(expectedCids), any<Date>(), eq(false))
    }

    @Test
    fun `performSync skips event replay and refreshes watched channels when the payload is oversized`() =
        runTest(testDispatcher) {
            /* Given */
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)
            val watchedChannel = randomChannel(type = "messaging", id = "watched")
            givenOversizedSyncPayload(eventCount = 3, createdAt = createdAt, rawCreatedAt = rawCreatedAt)
            givenWatchedChannels(cids = setOf(watchedChannel.cid), foundChannels = listOf(watchedChannel))

            val syncManager = buildSyncManager(eventReplayMaxCount = 2)

            /* When */
            _syncEvents.test {
                syncManager.performSync(cids = listOf("1", "2"))

                /* Then */
                expectNoEvents()
            }
            argumentCaptor<QueryChannelsRequest> {
                verify(chatClient).queryChannelsInternal(capture())
                val filter = firstValue.filter as InFilterObject
                assertEquals(setOf(watchedChannel.cid), filter.values)
                // `state` and `watch` default to true on the request, so asserting them proves
                // nothing. `presence` defaults to false, so this one does.
                assertEquals(true, firstValue.presence)
            }
            verify(repositoryFacade).storeStateForChannels(listOf(watchedChannel))
            // The timestamp moves to the newest skipped event so the same payload is not retried.
            assertEquals(createdAt, _syncState.value?.lastSyncedAt)
        }

    @Test
    fun `performSync refreshes the watched channels with their scheduled messages`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        val watchedChannel = randomChannel(type = "messaging", id = "watched")
        givenOversizedSyncPayload(eventCount = 3, createdAt = createdAt, rawCreatedAt = streamDateFormatter.format(createdAt))
        givenWatchedChannels(cids = setOf(watchedChannel.cid), foundChannels = listOf(watchedChannel))

        /* When */
        buildSyncManager(eventReplayMaxCount = 2).performSync(cids = listOf("1", "2"))

        /* Then */
        argumentCaptor<QueryChannelsRequest> {
            verify(chatClient).queryChannelsInternal(capture())
            assertEquals(true, firstValue.includeScheduledMessages)
        }
    }

    @Test
    fun `performSync adds the drafts of the refreshed watched channels to the global state`() =
        runTest(testDispatcher) {
            /* Given */
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)
            val watchedChannel = randomChannel(
                type = "messaging",
                id = "watched",
                draftMessage = randomDraftMessage(parentId = null),
            )
            givenOversizedSyncPayload(eventCount = 3, createdAt = createdAt, rawCreatedAt = rawCreatedAt)
            givenWatchedChannels(cids = setOf(watchedChannel.cid), foundChannels = listOf(watchedChannel))

            val syncManager = buildSyncManager(eventReplayMaxCount = 2)

            /* When */
            syncManager.performSync(cids = listOf("1", "2"))

            /* Then */
            verify(mutableGlobalState).updateChannelDrafts(listOf(watchedChannel))
        }

    @Test
    fun `performSync replays events when the payload size equals the replay limit`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        val rawCreatedAt = streamDateFormatter.format(createdAt)
        val events = givenOversizedSyncPayload(eventCount = 2, createdAt = createdAt, rawCreatedAt = rawCreatedAt)
        givenWatchedChannels(cids = setOf(randomCID()), foundChannels = emptyList())

        val syncManager = buildSyncManager(eventReplayMaxCount = 2)

        _syncEvents.test {
            /* When */
            syncManager.performSync(cids = listOf("1", "2"))

            /* Then */
            assertEquals(events, awaitItem())
        }
        verify(chatClient, never()).queryChannelsInternal(any<QueryChannelsRequest>())
    }

    @Test
    fun `performSync stores the cursor only after the events are replayed`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        givenOversizedSyncPayload(eventCount = 2, createdAt, streamDateFormatter.format(createdAt))
        val previousSyncedAt = _syncState.value?.lastSyncedAt
        var cursorDuringReplay: Date? = null
        val replay = launch { _syncEvents.collect { cursorDuringReplay = _syncState.value?.lastSyncedAt } }

        /* When */
        buildSyncManager(eventReplayMaxCount = 2).performSync(cids = listOf("1", "2"))
        replay.cancel()

        /* Then */
        assertEquals(previousSyncedAt, cursorDuringReplay)
        assertEquals(createdAt, _syncState.value?.lastSyncedAt)
    }

    @Test
    fun `performSync keeps the cursor when the replay is cancelled`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        givenOversizedSyncPayload(eventCount = 2, createdAt, streamDateFormatter.format(createdAt))
        val previousSyncedAt = _syncState.value?.lastSyncedAt
        val syncManager = buildSyncManager(eventReplayMaxCount = 2)
        val sync = launch(start = CoroutineStart.LAZY) { syncManager.performSync(cids = listOf("1", "2")) }
        val replay = launch { _syncEvents.collect { sync.cancel() } }

        /* When */
        sync.join()
        replay.cancel()

        /* Then */
        assertEquals(previousSyncedAt, _syncState.value?.lastSyncedAt)
        verify(repositoryFacade, never()).insertSyncState(any())
    }

    @Test
    fun `when the reconnect sync fails, nothing keeps waiting for it`() = runTest(testDispatcher) {
        /* Given */
        whenever(repositoryFacade.selectSyncState(any())) doThrow IllegalStateException("The database is closed")
        val syncManager = buildSyncManager()

        /* When */
        syncManager.onEvent(randomConnectedEvent())

        /* Then */
        withTimeout(AWAIT_SYNCING_TIMEOUT_MS) { syncManager.awaitSyncing() }
    }

    @Test
    fun `when the sync manager stops during the reconnect sync, nothing keeps waiting for it`() =
        runTest(testDispatcher) {
            /* Given */
            whenever(repositoryFacade.selectSyncState(any())) doSuspendableAnswer { awaitCancellation() }
            val syncManager = buildSyncManager()
            syncManager.onEvent(randomConnectedEvent())

            /* When */
            syncManager.stop()

            /* Then */
            withTimeout(AWAIT_SYNCING_TIMEOUT_MS) { syncManager.awaitSyncing() }
        }

    @Test
    fun `when a disconnect ends after a newer reconnect sync started, that sync keeps running and is awaited`() =
        runTest(testDispatcher) {
            /* Given */
            _syncState.value = SyncState(userId = user.id)
            val disconnectGate = CompletableDeferred<Unit>()
            whenever(repositoryFacade.insertSyncState(any())) doSuspendableAnswer { disconnectGate.await() }
            whenever(repositoryFacade.selectReactionsBySyncStatus(any())) doSuspendableAnswer { awaitCancellation() }
            val syncManager = buildSyncManager()
            syncManager.onEvent(DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(currentTime), null))
            syncManager.onEvent(randomConnectedEvent())

            /* When */
            disconnectGate.complete(Unit)

            /* Then */
            assertNull(withTimeoutOrNull(AWAIT_SYNCING_TIMEOUT_MS) { syncManager.awaitSyncing() })
        }

    @Test
    fun `the reconnect sync is awaited from the moment the connected event arrives`() = runTest(testDispatcher) {
        /* Given */
        val syncManager = buildSyncManager(scope = backgroundScope + StandardTestDispatcher(testScheduler))

        /* When */
        syncManager.onEvent(randomConnectedEvent())
        val waiting = launch { syncManager.awaitSyncing() }

        /* Then */
        assertTrue(waiting.isActive)
        waiting.cancel()
    }

    @Test
    fun `when the sync manager stops before the reconnect sync starts, nothing keeps waiting for it`() =
        runTest(testDispatcher) {
            /* Given */
            val syncManager = buildSyncManager(scope = backgroundScope + StandardTestDispatcher(testScheduler))
            syncManager.onEvent(randomConnectedEvent())

            /* When */
            syncManager.stop()

            /* Then */
            withTimeout(AWAIT_SYNCING_TIMEOUT_MS) { syncManager.awaitSyncing() }
        }

    @Test
    fun `when a requested sync ends during the reconnect sync, the reconnect sync is still awaited`() =
        runTest(testDispatcher) {
            /* Given */
            _syncState.value = SyncState(userId = user.id)
            whenever(repositoryFacade.selectReactionsBySyncStatus(any())) doSuspendableAnswer { awaitCancellation() }
            val syncManager = buildSyncManager()
            syncManager.onEvent(randomConnectedEvent())

            /* When */
            runCatching { syncManager.sync() }

            /* Then */
            assertNull(withTimeoutOrNull(AWAIT_SYNCING_TIMEOUT_MS) { syncManager.awaitSyncing() })
        }

    @Test
    fun `when a cancelled reconnect sync fails late, the newer one is still awaited`() = runTest(testDispatcher) {
        /* Given */
        val cancelledSyncGate = CompletableDeferred<Unit>()
        var syncStateReads = 0
        whenever(repositoryFacade.selectSyncState(any())) doSuspendableAnswer {
            if (syncStateReads++ > 0) awaitCancellation()
            withContext(NonCancellable) { cancelledSyncGate.await() }
            throw IllegalStateException("The database is closed")
        }
        val syncManager = buildSyncManager()
        syncManager.onEvent(randomConnectedEvent())
        syncManager.onEvent(DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(currentTime), null))
        syncManager.onEvent(randomConnectedEvent())

        /* When */
        cancelledSyncGate.complete(Unit)

        /* Then */
        assertNull(withTimeoutOrNull(AWAIT_SYNCING_TIMEOUT_MS) { syncManager.awaitSyncing() })
    }

    @Test
    fun `when a cancelled reconnect sync ends without failing, the newer one is still awaited`() =
        runTest(testDispatcher) {
            /* Given */
            _syncState.value = SyncState(userId = user.id)
            val cancelledSyncGate = CompletableDeferred<Unit>()
            var reactionReads = 0
            whenever(repositoryFacade.selectReactionsBySyncStatus(any())) doSuspendableAnswer {
                if (reactionReads++ > 0) awaitCancellation()
                withContext(NonCancellable) { cancelledSyncGate.await() }
                emptyList()
            }
            val syncManager = buildSyncManager(isAutomaticSyncOnReconnectEnabled = false)
            syncManager.onEvent(randomConnectedEvent())
            syncManager.onEvent(DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(currentTime), null))
            syncManager.onEvent(randomConnectedEvent())

            /* When */
            cancelledSyncGate.complete(Unit)

            /* Then */
            assertNull(withTimeoutOrNull(AWAIT_SYNCING_TIMEOUT_MS) { syncManager.awaitSyncing() })
        }

    @Test
    fun `when the reconnect sync is cancelled, the work that follows it is not started`() = runTest(testDispatcher) {
        /* Given */
        whenever(repositoryFacade.selectSyncState(any())) doSuspendableAnswer { awaitCancellation() }
        val pendingMessagePins = mock<PendingMessagePins>()
        val syncManager = buildSyncManager(pendingMessagePins = pendingMessagePins)
        syncManager.onEvent(randomConnectedEvent())

        /* When */
        syncManager.onEvent(DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(currentTime), null))

        /* Then */
        verify(pendingMessagePins, never()).sendPending()
    }

    @Test
    fun `when a requested sync fails, nothing keeps waiting for it`() = runTest(testDispatcher) {
        /* Given */
        whenever(repositoryFacade.selectSyncState(any())) doThrow IllegalStateException("The database is closed")
        val syncManager = buildSyncManager()

        /* When */
        val result = runCatching { syncManager.sync() }

        /* Then */
        assertInstanceOf(IllegalStateException::class.java, result.exceptionOrNull())
        withTimeout(AWAIT_SYNCING_TIMEOUT_MS) { syncManager.awaitSyncing() }
    }

    @Test
    fun `performSync refreshes watched channels when sync fails with too many events`() = runTest(testDispatcher) {
        /* Given */
        val watchedChannel = randomChannel(type = "messaging", id = "watched")
        val error = Error.NetworkError(
            serverErrorCode = ChatErrorCode.VALIDATION_ERROR.code,
            message = "Too many events to sync, please use a more recent last_sync_at parameter",
            statusCode = 400,
        )
        _syncState.value = null
        whenever(repositoryFacade.selectSyncState(any())) doReturn null
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Failure(error).synced())
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn TestCall(Result.Failure(error).synced())
        givenWatchedChannels(cids = setOf(watchedChannel.cid), foundChannels = listOf(watchedChannel))

        val syncManager = buildSyncManager()

        /* When */
        _syncEvents.test {
            syncManager.performSync(cids = listOf("1", "2"))

            /* Then */
            expectNoEvents()
        }
        verify(chatClient).queryChannelsInternal(any<QueryChannelsRequest>())
        verify(repositoryFacade).storeStateForChannels(listOf(watchedChannel))
    }

    @Test
    fun `performSync batches the watched channels fallback by the queryChannels page limit`() =
        runTest(testDispatcher) {
            /* Given */
            val createdAt = localDate()
            val watchedCids = (1..35).map { "messaging:watched-$it" }.toSet()
            givenOversizedSyncPayload(
                eventCount = 3,
                createdAt = createdAt,
                rawCreatedAt = streamDateFormatter.format(createdAt),
            )
            givenWatchedChannels(cids = watchedCids, foundChannels = emptyList())

            val syncManager = buildSyncManager(eventReplayMaxCount = 2)

            /* When */
            syncManager.performSync(cids = listOf("1", "2"))

            /* Then */
            argumentCaptor<QueryChannelsRequest> {
                verify(chatClient, times(2)).queryChannelsInternal(capture())
                val requestedCids = allValues.flatMap { (it.filter as InFilterObject).values }
                assertEquals(watchedCids, requestedCids.toSet())
                assertEquals(30, allValues.first().limit)
                assertEquals(5, allValues.last().limit)
            }
        }

    @Test
    fun `performSync keeps lastSyncedAt when the watched channels fallback fails`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        givenOversizedSyncPayload(
            eventCount = 3,
            createdAt = createdAt,
            rawCreatedAt = streamDateFormatter.format(createdAt),
        )
        val previousSyncedAt = _syncState.value!!.lastSyncedAt
        givenWatchedChannels(cids = setOf(randomCID()), foundChannels = emptyList())
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
            Result.Failure(Error.NetworkError(serverErrorCode = 0, message = "boom", statusCode = 500)),
        )

        val syncManager = buildSyncManager(eventReplayMaxCount = 2)

        /* When */
        syncManager.performSync(cids = listOf("1", "2"))

        /* Then */
        // Advancing here would make the skipped events unrecoverable on the next reconnect.
        assertEquals(previousSyncedAt, _syncState.value?.lastSyncedAt)
        verify(repositoryFacade, never()).insertSyncState(any())
    }

    @Test
    fun `performSync keeps lastSyncedAt when only one fallback batch fails`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        givenOversizedSyncPayload(
            eventCount = 3,
            createdAt = createdAt,
            rawCreatedAt = streamDateFormatter.format(createdAt),
        )
        val previousSyncedAt = _syncState.value!!.lastSyncedAt
        val foundChannel = randomChannel(type = "messaging", id = "watched-1")
        givenWatchedChannels(
            cids = (1..35).map { "messaging:watched-$it" }.toSet(),
            foundChannels = listOf(foundChannel),
        )
        // First batch succeeds, second fails.
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>()))
            .doReturn(
                TestCall(Result.Success(QueryChannelsResult(channels = listOf(foundChannel), predefinedFilter = null))),
                TestCall(Result.Failure(Error.NetworkError(serverErrorCode = 0, message = "boom", statusCode = 500))),
            )

        val syncManager = buildSyncManager(eventReplayMaxCount = 2)

        /* When */
        syncManager.performSync(cids = listOf("1", "2"))

        /* Then */
        verify(chatClient, times(2)).queryChannelsInternal(any<QueryChannelsRequest>())
        assertEquals(previousSyncedAt, _syncState.value?.lastSyncedAt)
    }

    @Test
    fun `performSync skips sync entirely when lastSyncedAt is older than the max age`() = runTest(testDispatcher) {
        /* Given */
        val staleSyncedAt = Date(currentTime - TimeUnit.DAYS.toMillis(31))
        _syncState.value = SyncState(
            userId = user.id,
            activeChannelIds = emptyList(),
            lastSyncedAt = staleSyncedAt,
            rawLastSyncedAt = streamDateFormatter.format(staleSyncedAt),
            markedAllReadAt = staleSyncedAt,
        )
        whenever(repositoryFacade.selectSyncState(any())) doReturn _syncState.value

        val syncManager = buildSyncManager()

        /* When */
        syncManager.performSync(cids = listOf("1", "2"))

        /* Then */
        // Without this ceiling a checkpoint that stops advancing is retried on every reconnect.
        verify(chatClient, never()).getSyncHistoryInternal(any(), any<String>(), any())
        verify(chatClient, never()).getSyncHistoryInternal(any(), any<Date>(), any())
        _syncState.value!!.lastSyncedAt!! shouldBeGreaterThan staleSyncedAt
    }

    @Test
    fun `performSync keeps the checkpoint when the window has no events`() = runTest(testDispatcher) {
        /* Given */
        val syncedAt = Date(currentTime - 10_000)
        _syncState.value = SyncState(
            userId = user.id,
            lastSyncedAt = syncedAt,
            rawLastSyncedAt = streamDateFormatter.format(syncedAt),
        )
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(emptyList<ChatEvent>()).synced())

        /* When */
        buildSyncManager().performSync(cids = listOf("messaging:a"))

        /* Then */
        assertEquals(syncedAt, _syncState.value?.lastSyncedAt)
        verify(repositoryFacade, never()).insertSyncState(any())
    }

    @Test
    fun `performSync keeps the checkpoint when every event was skipped`() = runTest(testDispatcher) {
        /* Given */
        val syncedAt = Date(currentTime - 10_000)
        _syncState.value = SyncState(
            userId = user.id,
            lastSyncedAt = syncedAt,
            rawLastSyncedAt = streamDateFormatter.format(syncedAt),
        )
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(SyncedEvents(emptyList(), skippedCids = setOf("messaging:a"))))

        /* When */
        val outcome = buildSyncManager().performSync(cids = listOf("messaging:a"))

        /* Then */
        assertEquals(syncedAt, _syncState.value?.lastSyncedAt)
        assertEquals(emptySet<String>(), outcome.syncedCids)
    }

    @Test
    fun `performSync counts no channel as synced when the checkpoint does not cover the offline gap`() =
        runTest(testDispatcher) {
            /* Given */
            val syncedAt = Date(currentTime - 10_000)
            _syncState.value = SyncState(
                userId = user.id,
                lastSyncedAt = syncedAt,
                rawLastSyncedAt = streamDateFormatter.format(syncedAt),
            )
            whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
                TestCall(Result.Success(emptyList<ChatEvent>()).synced())
            val syncManager = buildSyncManager()

            /* When */
            val covered = syncManager.performSync(cids = listOf("messaging:a"))
            val uncovered = syncManager.performSync(cids = listOf("messaging:a"), cursorCoversGap = false)

            /* Then */
            assertEquals(setOf("messaging:a"), covered.syncedCids)
            assertEquals(emptySet<String>(), uncovered.syncedCids)
        }

    @Test
    fun `a connect keeps the stored checkpoint`() = runTest(testDispatcher) {
        /* Given */
        givenFirstConnectWithoutChannels()
        val syncedAt = Date(currentTime - 10_000)
        whenever(repositoryFacade.selectSyncState(user.id)) doReturn SyncState(
            userId = user.id,
            lastSyncedAt = syncedAt,
            rawLastSyncedAt = streamDateFormatter.format(syncedAt),
        )

        /* When */
        buildSyncManager().onEvent(randomConnectedEvent(createdAt = localDate(), me = user))

        /* Then */
        assertEquals(syncedAt, _syncState.value?.lastSyncedAt)
        verify(repositoryFacade, never()).insertSyncState(any())
    }

    @Test
    fun `the first connect stores its checkpoint before the sync starts`() = runTest(testDispatcher) {
        /* Given */
        givenFirstConnectWithoutChannels()
        val channelLogic: ChannelLogic = mock { on(it.cid) doReturn "messaging:a" }
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn listOf(channelLogic)
        val connectedEvent = randomConnectedEvent(createdAt = localDate(), me = user)
        var checkpointDuringSync: Date? = null
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())).thenAnswer {
            checkpointDuringSync = _syncState.value?.lastSyncedAt
            TestCall(Result.Success(emptyList<ChatEvent>()).synced())
        }

        /* When */
        buildSyncManager().onEvent(connectedEvent)

        /* Then */
        assertEquals(connectedEvent.createdAt, checkpointDuringSync)
    }

    @Test
    fun `the first connect stores the connection time as the checkpoint`() = runTest(testDispatcher) {
        /* Given */
        givenFirstConnectWithoutChannels()
        val connectedEvent = randomConnectedEvent(createdAt = Date(currentTime - 30_000), me = user)

        /* When */
        buildSyncManager().onEvent(connectedEvent)

        /* Then */
        verify(chatClient, never()).getSyncHistoryInternal(any(), any<Date>(), any())
        assertEquals(connectedEvent.createdAt, _syncState.value?.lastSyncedAt)
        assertEquals(connectedEvent.rawCreatedAt, _syncState.value?.rawLastSyncedAt)
    }

    @Test
    fun `the reconnect after a first connect asks for the events since that connect`() = runTest(testDispatcher) {
        /* Given */
        givenFirstConnectWithoutChannels()
        val firstConnect = randomConnectedEvent(createdAt = localDate(), me = user)
        val syncManager = buildSyncManager()
        syncManager.onEvent(firstConnect)
        delay(60_000)
        val channelLogic: ChannelLogic = mock { on(it.cid) doReturn "messaging:a" }
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn listOf(channelLogic)
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(emptyList<ChatEvent>()).synced())

        /* When */
        syncManager.onEvent(DisconnectedEvent(type = "type", createdAt = localDate(), rawCreatedAt = null))
        syncManager.onEvent(randomConnectedEvent(createdAt = localDate(), me = user))

        /* Then */
        verify(chatClient).getSyncHistoryInternal(listOf("messaging:a"), firstConnect.rawCreatedAt, false)
        assertEquals(firstConnect.createdAt, _syncState.value?.lastSyncedAt)
    }

    private fun givenFirstConnectWithoutChannels() {
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
        whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn emptyList()
        whenever(stateRegistry.getActiveChannelStates()) doReturn emptyMap()
        whenever(stateRegistry.getTrackedWatchedChannels()) doReturn emptySet()
    }

    @Test
    fun `performSync fallback ignores channels that are only in the active channel logic cache`() =
        runTest(testDispatcher) {
            /* Given */
            val createdAt = localDate()
            givenOversizedSyncPayload(
                eventCount = 3,
                createdAt = createdAt,
                rawCreatedAt = streamDateFormatter.format(createdAt),
            )
            givenWatchedChannels(cids = emptySet(), foundChannels = emptyList())
            // The logic cache holds an entry for every channel any query has paged through, not the
            // ones the user is watching, so refreshing from it would `watch` channels nobody opened.
            val pagedChannels = (1..40).map { index ->
                mock<ChannelLogic> { on(it.cid) doReturn "messaging:paged-$index" }
            }
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn pagedChannels

            val syncManager = buildSyncManager(eventReplayMaxCount = 2)

            /* When */
            syncManager.performSync(cids = listOf("messaging:synced-1"))

            /* Then */
            // Only the synced cid, none of the 40 paged ones.
            argumentCaptor<QueryChannelsRequest> {
                verify(chatClient).queryChannelsInternal(capture())
                assertEquals(setOf("messaging:synced-1"), (firstValue.filter as InFilterObject).values)
            }
        }

    @Test
    fun `performSync fallback refreshes the synced cids when no channel is watched yet`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        givenOversizedSyncPayload(
            eventCount = 3,
            createdAt = createdAt,
            rawCreatedAt = streamDateFormatter.format(createdAt),
        )
        // Cold start: nothing has subscribed, which is also when the payload is most likely oversized.
        givenWatchedChannels(cids = emptySet(), foundChannels = emptyList())
        val syncedCids = listOf("messaging:synced-1", "messaging:synced-2")

        val syncManager = buildSyncManager(eventReplayMaxCount = 2)

        /* When */
        syncManager.performSync(cids = syncedCids)

        /* Then */
        argumentCaptor<QueryChannelsRequest> {
            verify(chatClient).queryChannelsInternal(capture())
            val filter = firstValue.filter as InFilterObject
            assertEquals(syncedCids.toSet(), filter.values)
        }
    }

    @Test
    fun `performSync stops the fallback at the first failed batch`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        givenOversizedSyncPayload(
            eventCount = 3,
            createdAt = createdAt,
            rawCreatedAt = streamDateFormatter.format(createdAt),
        )
        // 35 cids is two batches; the first one fails.
        givenWatchedChannels(cids = (1..35).map { "messaging:watched-$it" }.toSet(), foundChannels = emptyList())
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
            Result.Failure(Error.NetworkError(serverErrorCode = 0, message = "boom", statusCode = 500)),
        )

        val syncManager = buildSyncManager(eventReplayMaxCount = 2)

        /* When */
        syncManager.performSync(cids = listOf("1", "2"))

        /* Then */
        // The second batch would be spent on a refresh the caller rejects anyway.
        verify(chatClient, times(1)).queryChannelsInternal(any<QueryChannelsRequest>())
    }

    @Test
    fun `performSync still applies MarkAllReadEvent when it skips event replay`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        val rawCreatedAt = streamDateFormatter.format(createdAt)
        val markAllRead = MarkAllReadEvent(createdAt = createdAt, rawCreatedAt = rawCreatedAt, user = user)
        val filler: ChatEvent = mock {
            on(it.createdAt) doReturn createdAt
            on(it.rawCreatedAt) doReturn rawCreatedAt
        }
        val previousSyncedAt = Date(createdAt.time - 60_000)
        _syncState.value = SyncState(
            userId = user.id,
            activeChannelIds = emptyList(),
            lastSyncedAt = previousSyncedAt,
            rawLastSyncedAt = streamDateFormatter.format(previousSyncedAt),
            markedAllReadAt = previousSyncedAt,
        )
        whenever(repositoryFacade.selectSyncState(any())) doReturn _syncState.value
        val events = listOf(markAllRead, filler, filler)
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(events).synced())
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn
            TestCall(Result.Success(events).synced())
        givenWatchedChannels(cids = emptySet(), foundChannels = emptyList())

        val syncManager = buildSyncManager(eventReplayMaxCount = 2)

        /* When */
        syncManager.performSync(cids = listOf("1", "2"))

        /* Then */
        // Read state is not carried by the queryChannels refresh, so dropping it loses it entirely.
        assertEquals(createdAt, _syncState.value?.markedAllReadAt)
    }

    @Test
    fun `the refresh after an oversized sync leaves placeholders out and keeps real distinct channels`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            givenOversizedSyncPayload(eventCount = 3, createdAt = createdAt, rawCreatedAt = streamDateFormatter.format(createdAt))
            val sessionPlaceholder = "messaging:!members-me"
            val storedPlaceholder = "messaging:!members-a, c"
            val distinctChannel = "messaging:!members-${randomString()}"
            givenWatchedChannels(cids = setOf(sessionPlaceholder, storedPlaceholder, distinctChannel), foundChannels = emptyList())
            givenPlaceholders(sessionPlaceholder)

            buildSyncManager(eventReplayMaxCount = 2).performSync(cids = listOf("messaging:1", "messaging:2"))

            argumentCaptor<QueryChannelsRequest> {
                verify(chatClient).queryChannelsInternal(capture())
                assertEquals(setOf(distinctChannel), (firstValue.filter as InFilterObject).values)
            }
        }

    @Test
    fun `the refresh after an oversized sync falls back to the synced channels when only placeholders are watched`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            givenOversizedSyncPayload(eventCount = 3, createdAt = createdAt, rawCreatedAt = streamDateFormatter.format(createdAt))
            givenWatchedChannels(cids = setOf("messaging:!members-a, b"), foundChannels = emptyList())
            givenPlaceholders()

            buildSyncManager(eventReplayMaxCount = 2).performSync(cids = listOf("messaging:1", "messaging:2"))

            argumentCaptor<QueryChannelsRequest> {
                verify(chatClient).queryChannelsInternal(capture())
                assertEquals(setOf("messaging:1", "messaging:2"), (firstValue.filter as InFilterObject).values)
            }
        }

    @Test
    fun `a disconnect saves the active channels without placeholders`() = runTest(testDispatcher) {
        val real = "messaging:${randomString()}"
        val placeholder = "messaging:!members-a, b"
        val activeLogics = listOf(real, placeholder).map { cid -> mock<ChannelLogic> { on(it.cid) doReturn cid } }
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn activeLogics
        givenPlaceholders()
        _syncState.value = SyncState(userId = user.id)

        buildSyncManager().onEvent(DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(currentTime), null))

        verify(repositoryFacade).insertSyncState(argThat { activeChannelIds == listOf(real) })
    }

    @Test
    fun `a sync with only placeholders active falls back to the saved channels without placeholders`() =
        runTest(testDispatcher) {
            val real = "messaging:${randomString()}"
            val placeholder = "messaging:!members-a, b"
            val placeholderLogic = mock<ChannelLogic> { on(it.cid) doReturn placeholder }
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn listOf(placeholderLogic)
            givenPlaceholders()
            val syncedAt = localDate()
            whenever(repositoryFacade.selectSyncState(any())) doReturn SyncState(
                userId = user.id,
                activeChannelIds = listOf(real, placeholder),
                lastSyncedAt = syncedAt,
                rawLastSyncedAt = streamDateFormatter.format(syncedAt),
            )
            whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
                TestCall(Result.Success(emptyList<ChatEvent>()).synced())

            buildSyncManager().onEvent(randomConnectedEvent())

            verify(chatClient).getSyncHistoryInternal(eq(listOf(real)), any<String>(), any())
        }

    @Test
    fun `a sync leaves the placeholders of grouped lists out`() = runTest(testDispatcher) {
        val real = "messaging:${randomString()}"
        val placeholder = "messaging:!members-a, b"
        val groupedQuery = mock<QueryChannelsLogic> {
            on(it.groupKey()) doReturn "all"
            on(it.cids()) doReturn setOf(real, placeholder)
        }
        whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(groupedQuery)
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
        givenPlaceholders()
        val syncedAt = localDate()
        whenever(repositoryFacade.selectSyncState(any())) doReturn SyncState(
            userId = user.id,
            lastSyncedAt = syncedAt,
            rawLastSyncedAt = streamDateFormatter.format(syncedAt),
        )
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(emptyList<ChatEvent>()).synced())

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(chatClient).getSyncHistoryInternal(eq(listOf(real)), any<String>(), any())
    }

    @Test
    fun `channels missing after a reconnect are queried and watched without placeholders`() = runTest(testDispatcher) {
        val real = "messaging:${randomString()}"
        val placeholder = "messaging:!members-a, b"
        whenever(clientState.isOnline) doReturn true
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
        val activeStates = listOf(real, placeholder).associate { cid ->
            val id = ChannelId.fromCid(cid)!!
            id to recoverableChannelState(id, createdAt = Date())
        }
        whenever(stateRegistry.getActiveChannelStates()) doReturn activeStates
        whenever(logicRegistry.channel(any<ChannelId>())) doReturn mock()
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
            Result.Success(QueryChannelsResult(channels = emptyList(), predefinedFilter = null)),
        )
        givenPlaceholders()

        buildSyncManager().onEvent(randomConnectedEvent())

        argumentCaptor<QueryChannelsRequest> {
            verify(chatClient).queryChannelsInternal(capture())
            assertEquals(setOf(real), (firstValue.filter as InFilterObject).values)
        }
        verify(logicRegistry).channel(ChannelId.fromCid(real)!!)
        verify(logicRegistry, never()).channel(ChannelId.fromCid(placeholder)!!)
    }

    @Test
    fun `a connect records the placeholders an earlier session stored`() = runTest(testDispatcher) {
        val singleMember = randomChannel(
            id = "!members-bob@x.com",
            type = "messaging",
            members = listOf(randomMember(user = randomUser(id = "bob@x.com"))),
        )
        val distinct = randomChannel(
            id = "!members-${randomString()}",
            type = "messaging",
            members = listOf(randomMember(user = randomUser(id = "bob@x.com"))),
        )
        whenever(repositoryFacade.selectChannelCidsBySyncStatus(SyncStatus.FAILED_PERMANENTLY)) doReturn
            listOf(singleMember.cid, distinct.cid)
        whenever(repositoryFacade.selectChannels(listOf(singleMember.cid, distinct.cid))) doReturn
            listOf(singleMember, distinct)

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(logicRegistry).markPlaceholderChannel(singleMember.cid)
        verify(logicRegistry, never()).markPlaceholderChannel(distinct.cid)
    }

    /**
     * Applies [LogicRegistry.isPlaceholderChannel]'s rule, with [sessionCids] as the placeholders created this session.
     */
    private fun givenPlaceholders(vararg sessionCids: String) {
        whenever(logicRegistry.isPlaceholderChannel(any())) doAnswer { invocation ->
            val cid = invocation.getArgument<String>(0)
            cid in sessionCids || isMultiMemberPlaceholderCid(cid)
        }
    }

    /**
     * Stubs `/sync` to return [eventCount] identical events, with no previously stored sync state.
     */
    private suspend fun givenOversizedSyncPayload(
        eventCount: Int,
        createdAt: Date,
        rawCreatedAt: String,
    ): List<ChatEvent> {
        val previousSyncedAt = Date(createdAt.time - 60_000)
        val previousSyncState = SyncState(
            userId = user.id,
            activeChannelIds = emptyList(),
            lastSyncedAt = previousSyncedAt,
            rawLastSyncedAt = streamDateFormatter.format(previousSyncedAt),
            markedAllReadAt = previousSyncedAt,
        )
        _syncState.value = previousSyncState
        whenever(repositoryFacade.selectSyncState(any())) doReturn previousSyncState
        val events = List(eventCount) {
            mock<ChatEvent> {
                on(it.createdAt) doReturn createdAt
                on(it.rawCreatedAt) doReturn rawCreatedAt
            }
        }
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(events).synced())
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn
            TestCall(Result.Success(events).synced())
        return events
    }

    /**
     * Stubs the actively watched channels and the `queryChannels` response the fallback receives.
     */
    private fun givenWatchedChannels(cids: Set<String>, foundChannels: List<Channel>) {
        whenever(clientState.isOnline) doReturn true
        whenever(stateRegistry.getTrackedWatchedChannels()) doReturn cids
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
        whenever(logicRegistry.channel(any<ChannelId>())) doReturn mock()
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
            Result.Success(QueryChannelsResult(channels = foundChannels, predefinedFilter = null)),
        )
    }

    @Test
    fun `test sync max threshold for messages`() = runTest(testDispatcher) {
        /* Given */
        val message1 = localRandomMessage()
        val message2 = randomMessage(deletedAt = localDate(), deletedForMe = false)
        val message3 = randomMessage(deletedAt = null, deletedForMe = false)
        val message4 = localRandomMessage()
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(
            message1.id, message2.id, message3.id,
        )
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.AWAITING_ATTACHMENTS)) doReturn
            listOf(message4.id)

        whenever(repositoryFacade.selectMessage(message1.id)) doReturn message1
        whenever(repositoryFacade.selectMessage(message2.id)) doReturn message2
        whenever(repositoryFacade.selectMessage(message3.id)) doReturn message3
        whenever(repositoryFacade.selectMessage(message4.id)) doReturn message4

        val syncManager = buildSyncManager()

        /* When */
        delay(7_000)
        syncManager.onEvent(randomConnectedEvent())

        /* Then */
        verify(repositoryFacade).insertMessage(
            argThat { id == message1.id && syncStatus == SyncStatus.FAILED_PERMANENTLY },
        )
        verify(repositoryFacade).deleteChannelMessage(message2)
        verify(repositoryFacade).deleteChannelMessage(message3)
        verify(repositoryFacade).insertMessage(
            argThat { id == message4.id && syncStatus == SyncStatus.FAILED_PERMANENTLY },
        )
        verify(repositoryFacade, never()).deleteChannelMessage(message1)
        verify(repositoryFacade, never()).deleteChannelMessage(message4)

        verify(chatClient, never()).sendMessage(any(), any(), any(), any())
        verify(chatClient, never()).deleteMessage(any(), any())
        verify(chatClient, never()).updateMessage(any())
    }

    @Test
    fun `an outdated unsent message is shown as failed in its channel and threads`() = runTest(testDispatcher) {
        verifyShownAsFailed(localRandomMessage().copy(syncStatus = SyncStatus.SYNC_NEEDED))
    }

    @Test
    fun `an outdated message awaiting attachments is shown as failed in its channel and threads`() =
        runTest(testDispatcher) {
            verifyShownAsFailed(
                localRandomMessage().copy(syncStatus = SyncStatus.AWAITING_ATTACHMENTS, attachments = emptyList()),
            )
        }

    @Test
    fun `a message whose attachment upload failed is shown as failed in its channel and threads`() =
        runTest(testDispatcher) {
            verifyShownAsFailed(failedUploadMessage())
        }

    @Test
    fun `a message whose attachment upload failed is removed with its channel when the channel is too old to create`() =
        runTest(testDispatcher) {
            val placeholder = placeholderChannel(id = "!members-a, b")
            val message = failedUploadMessage().copy(cid = placeholder.cid)
            delay(7_000)
            whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(placeholder.cid)
            whenever(repositoryFacade.selectChannel(placeholder.cid)) doReturn placeholder
            whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.AWAITING_ATTACHMENTS)) doReturn
                listOf(message.id)
            whenever(repositoryFacade.selectMessage(message.id)) doReturn message

            buildSyncManager().onEvent(randomConnectedEvent())

            verify(repositoryFacade).deleteChannel(placeholder.cid)
            verify(repositoryFacade).deleteChannelMessage(message)
            verify(repositoryFacade, never()).insertMessage(any())
        }

    /** Stubs the stored reactions with [status], and the read of each by its message, user and type. */
    private suspend fun stubReactions(status: SyncStatus, vararg reactions: Reaction) {
        whenever(repositoryFacade.selectReactionsBySyncStatus(status)) doReturn reactions.toList()
        reactions.forEach {
            whenever(repositoryFacade.selectUserReactionToMessage(it.type, it.messageId, it.userId)) doReturn it
        }
    }

    private fun TestScope.failedUploadMessage(): Message = localRandomMessage().copy(
        syncStatus = SyncStatus.AWAITING_ATTACHMENTS,
        attachments = listOf(Attachment(uploadState = Attachment.UploadState.Failed(Error.GenericError("upload")))),
    )

    private suspend fun TestScope.verifyShownAsFailed(message: Message) {
        whenever(repositoryFacade.selectMessageIdsBySyncState(message.syncStatus)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        val channelLogic: ChannelLogic = mock()
        val threadLogic: ThreadLogic = mock()
        val queryThreadsLogic: QueryThreadsLogic = mock()
        val queryChannelsLogic: QueryChannelsLogic = mock()
        whenever(logicRegistry.channelFromMessage(any())) doReturn channelLogic
        whenever(logicRegistry.threadFromMessage(any())) doReturn threadLogic
        whenever(logicRegistry.getActiveQueryThreadsLogic()) doReturn listOf(queryThreadsLogic)
        whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryChannelsLogic)

        val sut = buildSyncManager()
        delay(7_000)
        sut.retryMessages()

        val isFailed: Message.() -> Boolean = { id == message.id && syncStatus == SyncStatus.FAILED_PERMANENTLY }
        verify(channelLogic).upsertMessage(argThat(isFailed))
        verify(threadLogic).upsertMessage(argThat(isFailed))
        verify(queryThreadsLogic).upsertMessage(argThat(isFailed))
        verify(queryChannelsLogic).refreshChannelState(message.cid)
        verify(channelLogic, never()).deleteMessage(any())
    }

    @Test
    fun `test sync max threshold for reactions`() = runTest(testDispatcher) {
        /* Given */
        val reaction1 = randomReaction(deletedAt = null, syncStatus = SyncStatus.SYNC_NEEDED)
        val reaction2 = randomReaction(syncStatus = SyncStatus.SYNC_NEEDED)
        stubReactions(SyncStatus.SYNC_NEEDED, reaction1, reaction2)

        val syncManager = buildSyncManager()

        /* When */
        delay(7_000)
        syncManager.onEvent(randomConnectedEvent())

        /* Then */
        verify(repositoryFacade).deleteReaction(reaction1)
        verify(repositoryFacade).deleteReaction(reaction2)

        verify(chatClient, never()).sendReaction(any(), any(), any(), any())
        verify(chatClient, never()).deleteReaction(any(), any(), any())
    }

    @Test
    fun `a pending reaction deleted since it was listed is retried as a deletion`() = runTest(testDispatcher) {
        val listed = randomReaction(deletedAt = null, syncStatus = SyncStatus.SYNC_NEEDED)
            .copy(createdLocallyAt = localDate())
        val stored = listed.copy(deletedAt = localDate())
        whenever(repositoryFacade.selectReactionsBySyncStatus(SyncStatus.SYNC_NEEDED)) doReturn listOf(listed)
        whenever(
            repositoryFacade.selectUserReactionToMessage(listed.type, listed.messageId, listed.userId),
        ) doReturn stored
        whenever(chatClient.deleteReaction(any(), any(), anyOrNull())) doReturn
            TestCall(Result.Success(randomMessage()))
        val syncManager = buildSyncManager()

        syncManager.onEvent(randomConnectedEvent())

        verify(chatClient).deleteReaction(stored.messageId, stored.type, null)
        verify(chatClient, never()).sendReaction(any(), any(), anyOrNull(), any())
    }

    @Test
    fun `a pending reaction that is no longer pending when it is read again is not retried`() =
        runTest(testDispatcher) {
            val listed = randomReaction(deletedAt = null, syncStatus = SyncStatus.SYNC_NEEDED)
            whenever(repositoryFacade.selectReactionsBySyncStatus(SyncStatus.SYNC_NEEDED)) doReturn listOf(listed)
            whenever(
                repositoryFacade.selectUserReactionToMessage(listed.type, listed.messageId, listed.userId),
            ) doReturn listed.copy(syncStatus = SyncStatus.COMPLETED)
            val syncManager = buildSyncManager()

            delay(7_000)
            syncManager.onEvent(randomConnectedEvent())

            verify(repositoryFacade, never()).deleteReaction(any())
            verify(chatClient, never()).sendReaction(any(), any(), any(), any())
        }

    @Test
    fun `start leaves a reaction that is no longer in progress when it is read again`() = runTest(testDispatcher) {
        val listed = randomReaction(syncStatus = SyncStatus.IN_PROGRESS)
        whenever(repositoryFacade.selectReactionsBySyncStatus(SyncStatus.IN_PROGRESS)) doReturn listOf(listed)
        whenever(
            repositoryFacade.selectUserReactionToMessage(listed.type, listed.messageId, listed.userId),
        ) doReturn listed.copy(syncStatus = SyncStatus.COMPLETED)
        whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

        buildSyncManager().start()

        verify(repositoryFacade, never()).insertReaction(any())
    }

    @Test
    fun `a pending reaction that is no longer stored is not retried`() = runTest(testDispatcher) {
        val listed = randomReaction(deletedAt = null)
        whenever(repositoryFacade.selectReactionsBySyncStatus(SyncStatus.SYNC_NEEDED)) doReturn listOf(listed)
        val syncManager = buildSyncManager()

        delay(7_000)
        syncManager.onEvent(randomConnectedEvent())

        verify(repositoryFacade, never()).deleteReaction(any())
        verify(chatClient, never()).sendReaction(any(), any(), any(), any())
    }

    @Test
    fun `an outdated unsent reaction is removed from its message in the database, channel and threads`() =
        runTest(testDispatcher) {
            val reaction = randomReaction(score = 1, deletedAt = null, syncStatus = SyncStatus.SYNC_NEEDED)
            val message = randomMessage(
                id = reaction.messageId,
                reactionCounts = mapOf(reaction.type to 1),
                reactionScores = mapOf(reaction.type to 1),
                latestReactions = listOf(reaction),
                ownReactions = listOf(reaction),
            )
            stubReactions(SyncStatus.SYNC_NEEDED, reaction)
            whenever(repositoryFacade.selectMessage(message.id)) doReturn message
            val channelLogic: ChannelLogic = mock { on(it.getMessage(message.id)) doReturn message }
            val threadLogic: ThreadLogic = mock { on(it.getMessage(message.id)) doReturn message }
            val queryThreadsLogic: QueryThreadsLogic = mock { on(it.getMessage(message.id)) doReturn message }
            whenever(logicRegistry.channelFromMessageId(message.id)) doReturn channelLogic
            whenever(logicRegistry.threadFromMessageId(message.id)) doReturn threadLogic
            whenever(logicRegistry.getActiveQueryThreadsLogic()) doReturn listOf(queryThreadsLogic)

            buildSyncManager().onEvent(randomConnectedEvent())

            val hasNoReaction: Message.() -> Boolean = {
                id == message.id && ownReactions.isEmpty() && latestReactions.isEmpty() &&
                    reactionCounts.isEmpty() && reactionScores.isEmpty()
            }
            // The row goes last: a message read after it is deleted no longer lists the reaction, and a failed
            // message write must leave the row for the next sync.
            inOrder(repositoryFacade) {
                verify(repositoryFacade).selectMessage(message.id)
                verify(repositoryFacade).insertMessage(argThat(hasNoReaction))
                verify(repositoryFacade).deleteReaction(reaction)
            }
            verify(channelLogic).upsertMessage(argThat(hasNoReaction))
            verify(threadLogic).upsertMessage(argThat(hasNoReaction))
            verify(queryThreadsLogic).upsertMessage(argThat(hasNoReaction))
            verify(chatClient, never()).sendReaction(any(), any(), any(), any())
        }

    @Test
    fun `an outdated unsent reaction stays pending when its message cannot be stored`() = runTest(testDispatcher) {
        val reaction = randomReaction(deletedAt = null, syncStatus = SyncStatus.SYNC_NEEDED)
        val message = randomMessage(id = reaction.messageId, ownReactions = listOf(reaction))
        stubReactions(SyncStatus.SYNC_NEEDED, reaction)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        whenever(repositoryFacade.insertMessage(any())).thenThrow(IllegalStateException("database closed"))

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(repositoryFacade, never()).deleteReaction(any())
    }

    @Test
    fun `an outdated reaction deletion is dropped without changing its message again`() = runTest(testDispatcher) {
        val reaction = randomReaction(deletedAt = Date(0), syncStatus = SyncStatus.SYNC_NEEDED)
        stubReactions(SyncStatus.SYNC_NEEDED, reaction)
        // The server copy of the message still has the reaction.
        val message = randomMessage(id = reaction.messageId, ownReactions = listOf(reaction.copy(deletedAt = null)))
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        val channelLogic: ChannelLogic = mock { on(it.getMessage(message.id)) doReturn message }
        whenever(logicRegistry.channelFromMessageId(reaction.messageId)) doReturn channelLogic

        val sut = buildSyncManager()
        delay(7_000)
        sut.onEvent(randomConnectedEvent())

        verify(repositoryFacade).deleteReaction(reaction)
        verify(repositoryFacade, never()).insertMessage(any())
        verify(channelLogic, never()).upsertMessage(any())
        verify(chatClient, never()).deleteReaction(any(), any(), any())
    }

    @Test
    fun `test too many events to sync error`() = runTest(testDispatcher) {
        /* Given */
        val createdAt = localDate()
        val rawCreatedAt = streamDateFormatter.format(createdAt)
        val testSyncState = SyncState(
            userId = randomString(),
            activeChannelIds = emptyList(),
            lastSyncedAt = createdAt,
            rawLastSyncedAt = rawCreatedAt,
            markedAllReadAt = createdAt,
        )

        val connectingEvent = ConnectedEvent(
            type = "type",
            createdAt = createdAt,
            rawCreatedAt = rawCreatedAt,
            connectionId = randomString(),
            me = randomUser(),
        )

        val error = Error.NetworkError(
            serverErrorCode = ChatErrorCode.VALIDATION_ERROR.code,
            message = "Too many events to sync, please use a more recent last_sync_at parameter",
            statusCode = 400,
        )
        val result = Result.Failure(error)

        whenever(repositoryFacade.selectMessages(any())) doReturn listOf(randomMessage())
        whenever(repositoryFacade.selectChannels(any())) doReturn listOf(randomChannel())
        whenever(repositoryFacade.selectSyncState(any())) doReturn testSyncState
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn TestCall(result.synced())
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn TestCall(result.synced())
        // The timestamp only advances once the watched-channels fallback succeeded, so the client
        // has to be able to run it. The failure and offline cases are covered separately.
        whenever(clientState.isOnline) doReturn true
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
            Result.Success(QueryChannelsResult(channels = emptyList(), predefinedFilter = null)),
        )

        val syncManager = buildSyncManager()

        /* When */
        delay(1000)
        syncManager.onEvent(connectingEvent)
        delay(1000)
        syncManager.performSync(cids = listOf("1", "2"))
        delay(1000)

        /* Then */
        _syncEvents.test { expectNoEvents() }
        _syncState.value `should not be` testSyncState
        _syncState.value.shouldNotBeNull()
        _syncState.value!!.lastSyncedAt.shouldNotBeNull()
        _syncState.value!!.lastSyncedAt!! shouldBeGreaterThan testSyncState.lastSyncedAt!!
    }

    @Test
    fun `start should subscribe to chatClient events if not already subscribed`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

        sut.start()

        verify(chatClient).subscribeInternal(any())
    }

    @Test
    fun `start should not subscribe again if already subscribed`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val disposable = mock<Disposable> { on { isDisposed } doReturn true }
        whenever(chatClient.subscribeInternal(any())) doReturn disposable
        sut.start()

        whenever(disposable.isDisposed) doReturn false

        sut.start()

        verify(chatClient, times(1)).subscribeInternal(any())
    }

    @Test
    fun `start should hand channels stuck in progress back to the retry flow`() = runTest(testDispatcher) {
        val channel = randomChannel(syncStatus = SyncStatus.IN_PROGRESS)
        whenever(repositoryFacade.selectChannelCidsBySyncStatus(SyncStatus.IN_PROGRESS)) doReturn listOf(channel.cid)
        whenever(repositoryFacade.selectChannel(channel.cid)) doReturn channel
        whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

        val sut = buildSyncManager()
        sut.start()

        verify(repositoryFacade).insertChannel(channel.copy(syncStatus = SyncStatus.SYNC_NEEDED))
    }

    @Test
    fun `start should hand messages stuck in progress back to the retry flow`() = runTest(testDispatcher) {
        val messageId = randomString()
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.IN_PROGRESS)) doReturn listOf(messageId)
        whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

        val sut = buildSyncManager()
        sut.start()

        verify(repositoryFacade).updateMessageSyncStatus(messageId, SyncStatus.SYNC_NEEDED)
    }

    @Test
    fun `start should complete the deletes past the sync threshold before handing messages back`() =
        runTest(testDispatcher) {
            whenever(chatClient.subscribeInternal(any())).thenReturn(mock())
            advanceTimeBy(10_000)
            val startedAt = currentTime

            val sut = buildSyncManager(syncMaxThreshold = TimeDuration.seconds(5))
            sut.start()

            inOrder(repositoryFacade) {
                verify(repositoryFacade).markDeletesInProgressAsCompleted(Date(startedAt - 5_000))
                verify(repositoryFacade).selectMessageIdsBySyncState(SyncStatus.IN_PROGRESS)
            }
        }

    @Test
    fun `start should hand reactions stuck in progress back to the retry flow`() = runTest(testDispatcher) {
        val reaction = randomReaction(syncStatus = SyncStatus.IN_PROGRESS)
        stubReactions(SyncStatus.IN_PROGRESS, reaction)
        whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

        val sut = buildSyncManager()
        sut.start()

        verify(repositoryFacade).insertReaction(reaction.copy(syncStatus = SyncStatus.SYNC_NEEDED))
    }

    @Test
    fun `start should skip entities in progress that are gone before the rescue reads them`() =
        runTest(testDispatcher) {
            whenever(repositoryFacade.selectChannelCidsBySyncStatus(SyncStatus.IN_PROGRESS)) doReturn listOf(randomCID())
            whenever(repositoryFacade.selectReactionsBySyncStatus(SyncStatus.IN_PROGRESS)) doReturn
                listOf(randomReaction())
            whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

            val sut = buildSyncManager()
            sut.start()

            verify(repositoryFacade, never()).insertChannel(any())
            verify(repositoryFacade, never()).insertReaction(any())
        }

    @Test
    fun `a failed rescue of channels in progress should not stop the rescue of messages and reactions`() =
        runTest(testDispatcher) {
            whenever(repositoryFacade.selectChannelCidsBySyncStatus(SyncStatus.IN_PROGRESS))
                .thenThrow(IllegalStateException("database closed"))
            val messageId = randomString()
            whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.IN_PROGRESS)) doReturn listOf(messageId)
            val reaction = randomReaction(syncStatus = SyncStatus.IN_PROGRESS)
            stubReactions(SyncStatus.IN_PROGRESS, reaction)
            whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

            val sut = buildSyncManager()
            sut.start()

            verify(chatClient).subscribeInternal(any())
            verify(repositoryFacade).updateMessageSyncStatus(messageId, SyncStatus.SYNC_NEEDED)
            verify(repositoryFacade).insertReaction(reaction.copy(syncStatus = SyncStatus.SYNC_NEEDED))
        }

    @Test
    fun `a disconnect while connecting should not cancel the rescue of messages in progress`() =
        runTest(testDispatcher) {
            val messageId = randomString()
            whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.IN_PROGRESS)) doSuspendableAnswer {
                delay(100)
                listOf(messageId)
            }
            whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

            val sut = buildSyncManager()
            sut.start()
            sut.onEvent(DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(currentTime), null))
            advanceTimeBy(200)

            verify(repositoryFacade).updateMessageSyncStatus(messageId, SyncStatus.SYNC_NEEDED)
        }

    @Test
    fun `the rescue of entities in progress should stop when its scope is cancelled`() = runTest(testDispatcher) {
        whenever(repositoryFacade.selectChannelCidsBySyncStatus(SyncStatus.IN_PROGRESS)) doSuspendableAnswer {
            delay(100)
            emptyList()
        }
        whenever(chatClient.subscribeInternal(any())).thenReturn(mock())

        val sut = buildSyncManager()
        sut.start()
        backgroundScope.coroutineContext.job.cancelChildren()
        advanceTimeBy(200)

        verify(repositoryFacade, never()).selectMessageIdsBySyncState(SyncStatus.IN_PROGRESS)
    }

    @Test
    fun `start should not rescue entities in progress when already started`() = runTest(testDispatcher) {
        val disposable = mock<Disposable> { on { isDisposed } doReturn false }
        whenever(chatClient.subscribeInternal(any())) doReturn disposable

        val sut = buildSyncManager()
        sut.start()
        sut.start()

        verify(repositoryFacade, times(1)).selectMessageIdsBySyncState(SyncStatus.IN_PROGRESS)
    }

    @Test
    fun `on connected event should sync offline draft messages`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val draftMessages = listOf(randomDraftMessage(), randomDraftMessage())
        whenever(repositoryFacade.selectDraftMessages()).thenReturn(draftMessages)

        sut.onEvent(event = randomConnectedEvent())

        draftMessages.forEach(verify(mutableGlobalState)::updateDraftMessage)
    }

    @Test
    fun `start should sync offline draft messages without a connected event`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val draftMessages = listOf(randomDraftMessage(), randomDraftMessage())
        whenever(repositoryFacade.selectDraftMessages()).thenReturn(draftMessages)

        sut.start()

        draftMessages.forEach(verify(mutableGlobalState)::updateDraftMessage)
    }

    @Test
    fun `reconnect should send the drafts saved or deleted offline before refreshing the channels`() =
        runTest(testDispatcher) {
            val sut = buildSyncManager()
            val deleted = randomDraftMessage(cid = "messaging:deleted")
            val pending = randomDraftMessage(cid = "messaging:pending")
            whenever(repositoryFacade.selectDeletedDraftMessages()).thenReturn(listOf(deleted))
            whenever(repositoryFacade.selectPendingDraftMessages()).thenReturn(listOf(pending))
            whenever(chatClient.deleteDraftMessages(any(), any(), any())) doReturn TestCall(Result.Success(Unit))
            whenever(chatClient.createDraftMessage(any(), any(), any())) doReturn pending.asCall()

            sut.onEvent(randomConnectedEvent())

            inOrder(chatClient, repositoryFacade) {
                verify(chatClient).deleteDraftMessages("messaging", "deleted", deleted)
                verify(chatClient).createDraftMessage("messaging", "pending", pending)
                // The sync after the retries is what brings the server copies of the channels.
                verify(repositoryFacade).selectSyncState(any())
            }
        }

    @Test
    fun `a live location ends on time while offline without a server call`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val location = randomLocation(userId = user.id, endAt = Date(currentTime + 100))
        val activeLiveLocations = MutableStateFlow(listOf(location))
        whenever(mutableGlobalState.activeLiveLocations) doReturn activeLiveLocations

        sut.start()
        sut.onEvent(DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(currentTime), null))
        advanceTimeBy(99)
        verify(mutableGlobalState, never()).endLiveLocation(any())
        advanceTimeBy(2)

        verify(mutableGlobalState).endLiveLocation(location)
        verify(chatClient, never()).partialUpdateMessage(any(), any(), any())
    }

    @Test
    fun `a live location that ended offline is sent to the server once on the next connection`() =
        runTest(testDispatcher) {
            val sut = buildSyncManager()
            val message = randomMessage()
            val location = randomLocation(userId = user.id, messageId = message.id, endAt = Date(currentTime + 100))
            whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))
            whenever(chatClient.partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)) doReturn
                message.asCall()

            sut.start()
            advanceTimeBy(101)
            sut.onEvent(randomConnectedEvent())
            sut.onEvent(randomConnectedEvent())

            verify(chatClient, times(1)).partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)
        }

    @Test
    fun `a pin that failed offline is sent on the next connection`() = runTest(testDispatcher) {
        val message = randomMessage()
        val sent = mutableListOf<Pair<String, Map<String, Any>>>()
        val pins = PendingMessagePins(
            logic = logicRegistry,
            sendPin = { messageId, set ->
                sent += messageId to set
                Result.Success(message)
            },
            getCurrentUser = { user },
            isNetworkAvailable = { false },
        )
        val sut = buildSyncManager(pendingMessagePins = pins)
        val offline = Error.NetworkError(
            message = "offline",
            serverErrorCode = ChatErrorCode.NETWORK_FAILED.code,
            statusCode = -1,
            cause = IOException("offline"),
        )
        pins.onPinResult(message, pinned = true, pinExpires = null, result = Result.Failure(offline))

        sut.onEvent(randomConnectedEvent())

        sent shouldBeEqualTo listOf(message.id to mapOf<String, Any>("pinned" to true))
    }

    @Test
    fun `a live location that ends online is ended locally and sent to the server`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val message = randomMessage()
        val location = randomLocation(userId = user.id, messageId = message.id, endAt = Date(currentTime + 100))
        whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))
        whenever(clientState.isOnline) doReturn true
        whenever(chatClient.partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)) doReturn
            message.asCall()

        sut.start()
        advanceTimeBy(101)

        verify(mutableGlobalState).endLiveLocation(location)
        verify(chatClient).partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)
    }

    @Test
    fun `a live location with a new end time ends at the new end time`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val location = randomLocation(userId = user.id, endAt = Date(currentTime + 100))
        val extendedLocation = location.copy(endAt = Date(currentTime + 300))
        val activeLiveLocations = MutableStateFlow(listOf(location))
        whenever(mutableGlobalState.activeLiveLocations) doReturn activeLiveLocations

        sut.start()
        activeLiveLocations.value = listOf(extendedLocation)
        advanceTimeBy(299)
        verify(mutableGlobalState, never()).endLiveLocation(any())
        advanceTimeBy(2)

        verify(mutableGlobalState).endLiveLocation(extendedLocation)
    }

    @Test
    fun `a live location update that failed with a temporary error is sent again on the next connection`() =
        runTest(testDispatcher) {
            val sut = buildSyncManager()
            val message = randomMessage()
            val location = randomLocation(userId = user.id, messageId = message.id, endAt = Date(currentTime + 100))
            whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))
            whenever(clientState.isOnline) doReturn true
            val temporaryError = Error.NetworkError(serverErrorCode = 0, message = "boom", statusCode = 500)
            whenever(chatClient.partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet))
                .doReturn(TestCall(Result.Failure(temporaryError)), message.asCall())

            sut.start()
            advanceTimeBy(101)
            sut.onEvent(randomConnectedEvent())
            sut.onEvent(randomConnectedEvent())

            verify(chatClient, times(2)).partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)
        }

    @Test
    fun `a live location update that failed with a permanent error is not sent again`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val message = randomMessage()
        val location = randomLocation(userId = user.id, messageId = message.id, endAt = Date(currentTime + 100))
        whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))
        whenever(clientState.isOnline) doReturn true
        val permanentError = Error.NetworkError(serverErrorCode = 17, message = "not allowed", statusCode = 403)
        whenever(chatClient.partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)) doReturn
            TestCall(Result.Failure(permanentError))

        sut.start()
        advanceTimeBy(101)
        sut.onEvent(randomConnectedEvent())

        verify(chatClient, times(1)).partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)
    }

    @Test
    fun `a live location update that failed with a non-network error is not sent again`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val message = randomMessage()
        val location = randomLocation(userId = user.id, messageId = message.id, endAt = Date(currentTime + 100))
        whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))
        whenever(clientState.isOnline) doReturn true
        whenever(chatClient.partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)) doReturn
            TestCall(Result.Failure(Error.GenericError(message = "boom")))

        sut.start()
        advanceTimeBy(101)
        sut.onEvent(randomConnectedEvent())

        verify(chatClient, times(1)).partialUpdateMessage(messageId = message.id, set = liveLocationEndedSet)
    }

    @Test
    fun `another member's live location is ended locally without a server call`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val location = randomLocation(endAt = Date(currentTime + 100))
        whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))
        whenever(clientState.isOnline) doReturn true

        sut.start()
        advanceTimeBy(101)
        sut.onEvent(randomConnectedEvent())

        verify(mutableGlobalState).endLiveLocation(location)
        verify(chatClient, never()).partialUpdateMessage(any(), any(), any())
    }

    @Test
    fun `a live location that was already ended is not sent to the server`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val location = randomLocation(userId = user.id, endAt = Date(currentTime + 100))
        whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))
        whenever(mutableGlobalState.endLiveLocation(location)) doReturn false
        whenever(clientState.isOnline) doReturn true

        sut.start()
        advanceTimeBy(101)
        sut.onEvent(randomConnectedEvent())

        verify(chatClient, never()).partialUpdateMessage(any(), any(), any())
    }

    @Test
    fun `stop drops the live location updates not sent yet`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val location = randomLocation(userId = user.id, endAt = Date(currentTime + 100))
        whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))

        sut.start()
        advanceTimeBy(101)
        sut.stop()
        sut.onEvent(randomConnectedEvent())

        verify(chatClient, never()).partialUpdateMessage(any(), any(), any())
    }

    @Test
    fun `live locations ending one after another are each ended and sent once`() = runTest(testDispatcher) {
        mutableGlobalState = MutableGlobalState(userId = user.id, now = { currentTime })
        val sut = buildSyncManager()
        val message1 = randomMessage()
        val message2 = randomMessage()
        mutableGlobalState.addLiveLocations(
            listOf(
                randomLocation(userId = user.id, messageId = message1.id, endAt = Date(currentTime + 100)),
                randomLocation(userId = user.id, messageId = message2.id, endAt = Date(currentTime + 200)),
            ),
        )
        whenever(clientState.isOnline) doReturn true
        whenever(chatClient.partialUpdateMessage(messageId = message1.id, set = liveLocationEndedSet)) doReturn
            message1.asCall()
        whenever(chatClient.partialUpdateMessage(messageId = message2.id, set = liveLocationEndedSet)) doReturn
            message2.asCall()

        sut.start()
        advanceTimeBy(201)

        mutableGlobalState.activeLiveLocations.value shouldBeEqualTo emptyList()
        verify(chatClient, times(1)).partialUpdateMessage(messageId = message1.id, set = liveLocationEndedSet)
        verify(chatClient, times(1)).partialUpdateMessage(messageId = message2.id, set = liveLocationEndedSet)
    }

    @Test
    fun `stop cancels the end of live locations`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val location = randomLocation(userId = user.id, endAt = Date(currentTime + 100))
        whenever(mutableGlobalState.activeLiveLocations) doReturn MutableStateFlow(listOf(location))
        whenever(clientState.isOnline) doReturn true

        sut.start()
        sut.stop()
        advanceTimeBy(101)

        verify(mutableGlobalState, never()).endLiveLocation(any())
        verify(chatClient, never()).partialUpdateMessage(any(), any(), any())
    }

    @Test
    fun `retryMessages should retry a hard delete as a hard delete`() = runTest(testDispatcher) {
        verifyDeleteRetriedAs(hard = true)
    }

    @Test
    fun `retryMessages should retry a soft delete as a soft delete`() = runTest(testDispatcher) {
        verifyDeleteRetriedAs(hard = false)
    }

    private suspend fun TestScope.verifyDeleteRetriedAs(hard: Boolean) {
        val message = randomMessage(deletedAt = localDate(), deletedForMe = false, syncStatus = SyncStatus.SYNC_NEEDED)
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        whenever(repositoryFacade.selectIsHardDelete(message.id)) doReturn hard
        val channelClient: ChannelClient = mock {
            on(it.deleteMessage(message.id, hard)) doReturn message.asCall()
        }
        whenever(chatClient.channel(message.cid)) doReturn channelClient

        val sut = buildSyncManager()
        sut.retryMessages()

        verify(channelClient).deleteMessage(message.id, hard)
    }

    @Test
    fun `retryMessages should retry deleting messages for me`() = runTest(testDispatcher) {
        val message = randomMessage(deletedAt = null, deletedForMe = true, syncStatus = SyncStatus.SYNC_NEEDED)
        whenever(repositoryFacade.selectMessageIdsBySyncState(syncStatus = SyncStatus.SYNC_NEEDED)) doReturn
            listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        whenever(chatClient.deleteMessageForMe(message.id)) doReturn message.asCall()

        val sut = buildSyncManager()
        sut.retryMessages()

        verify(chatClient).deleteMessageForMe(message.id)
    }

    @Test
    fun `retryMessages should not write the local message when the send succeeds`() = runTest(testDispatcher) {
        val message = localRandomMessage().copy(type = MessageType.REGULAR, syncStatus = SyncStatus.SYNC_NEEDED)
        val rejectedEcho = message.copy(type = MessageType.ERROR, syncStatus = SyncStatus.COMPLETED)
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        val channelClient: ChannelClient = mock {
            on(it.sendMessage(message)) doReturn rejectedEcho.asCall()
        }
        whenever(chatClient.channel(message.cid)) doReturn channelClient

        val sut = buildSyncManager()
        sut.retryMessages()

        verify(channelClient).sendMessage(message)
        verify(repositoryFacade, never()).insertMessage(any())
    }

    @Test
    fun `retryMessages should not write the local message when the send fails`() = runTest(testDispatcher) {
        val message = localRandomMessage().copy(type = MessageType.REGULAR, syncStatus = SyncStatus.SYNC_NEEDED)
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        val channelClient: ChannelClient = mock {
            on(it.sendMessage(message)) doReturn TestCall(
                Result.Failure(Error.NetworkError(message = "forbidden", serverErrorCode = 17, statusCode = 403)),
            )
        }
        whenever(chatClient.channel(message.cid)) doReturn channelClient

        val sut = buildSyncManager()
        sut.retryMessages()

        verify(channelClient).sendMessage(message)
        verify(repositoryFacade, never()).insertMessage(any())
    }

    @Test
    fun `retryMessages should resend once a message marked to resend on reconnect`() = runTest(testDispatcher) {
        val message = localRandomMessage().copy(type = MessageType.REGULAR, syncStatus = SyncStatus.FAILED_PERMANENTLY)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        val channelClient: ChannelClient = mock {
            on(it.sendMessage(message)) doReturn message.asCall()
        }
        whenever(chatClient.channel(message.cid)) doReturn channelClient

        val sut = buildSyncManager()
        sut.resendOnReconnect(message.id)
        sut.retryMessages()
        sut.retryMessages()

        verify(channelClient, times(1)).sendMessage(message)
    }

    @Test
    fun `retryMessages should leave an outdated message marked to resend failed`() = runTest(testDispatcher) {
        val message = localRandomMessage().copy(
            type = MessageType.REGULAR,
            syncStatus = SyncStatus.FAILED_PERMANENTLY,
            createdLocallyAt = null,
        )
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message

        val sut = buildSyncManager()
        sut.resendOnReconnect(message.id)
        sut.retryMessages()

        verify(chatClient, never()).channel(any<String>())
        verify(repositoryFacade, never()).insertMessage(any())
        verify(repositoryFacade, never()).deleteChannelMessage(any())
    }

    @Test
    fun `retryMessages should not resend a message that is no longer failed`() = runTest(testDispatcher) {
        val message = localRandomMessage().copy(type = MessageType.REGULAR, syncStatus = SyncStatus.COMPLETED)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message

        val sut = buildSyncManager()
        sut.resendOnReconnect(message.id)
        sut.retryMessages()

        verify(chatClient, never()).channel(any<String>())
    }

    @Test
    fun `when isAutomaticSyncOnReconnectEnabled is true, getSyncHistory should be called on connected event`() =
        runTest(testDispatcher) {
            /* Given */
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)
            val testSyncState = SyncState(
                userId = user.id,
                activeChannelIds = listOf(randomCID()),
                lastSyncedAt = createdAt,
                rawLastSyncedAt = rawCreatedAt,
                markedAllReadAt = createdAt,
            )

            val mockedChatEvent: ChatEvent = mock {
                on(it.createdAt) doReturn createdAt
                on(it.rawCreatedAt) doReturn rawCreatedAt
            }

            whenever(repositoryFacade.selectSyncState(user.id)) doReturn testSyncState
            whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn TestCall(
                Result.Success(listOf(mockedChatEvent)).synced(),
            )
            whenever(clientState.isOnline) doReturn true

            val syncManager = buildSyncManager(isAutomaticSyncOnReconnectEnabled = true)

            val connectingEvent = ConnectedEvent(
                type = "type",
                createdAt = createdAt,
                rawCreatedAt = rawCreatedAt,
                connectionId = randomString(),
                me = user,
            )

            /* When */
            syncManager.onEvent(connectingEvent)
            delay(100)

            /* Then */
            verify(chatClient).getSyncHistoryInternal(any(), any<String>(), any())
        }

    @Test
    fun `on reconnect, recoverable active channels found by the server get updated and missing ones get watched`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)
            val syncState = SyncState(
                userId = user.id,
                activeChannelIds = emptyList(),
                lastSyncedAt = createdAt,
                rawLastSyncedAt = rawCreatedAt,
                markedAllReadAt = createdAt,
            )
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn syncState
            whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
                TestCall(Result.Success(emptyList<ChatEvent>()).synced())
            whenever(clientState.isOnline) doReturn true

            val foundChannelId = ChannelId.fromTypeAndId("messaging", "found")!!
            val missingChannelId = ChannelId.fromTypeAndId("messaging", "missing")!!
            val foundChannelState = recoverableChannelState(foundChannelId, createdAt = createdAt)
            val missingChannelState = recoverableChannelState(missingChannelId, createdAt = createdAt)
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(
                foundChannelId to foundChannelState,
                missingChannelId to missingChannelState,
            )

            val foundChannel = randomChannel(type = "messaging", id = "found")
            whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
                Result.Success(QueryChannelsResult(channels = listOf(foundChannel), predefinedFilter = null)),
            )

            val foundLogic: ChannelLogic = mock()
            val missingLogic: ChannelLogic = mock {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(foundChannel)
            }
            val writes = RecordedWrites()
            whenever(repositoryFacade.storeStateForChannels(any())) doSuspendableAnswer { writes.record("store") }
            whenever(logicRegistry.channel(foundChannelId)) doReturn foundLogic
            whenever(logicRegistry.channel(missingChannelId)) doReturn missingLogic

            val syncManager = buildSyncManager(isAutomaticSyncOnReconnectEnabled = true)

            syncManager.onEvent(
                ConnectedEvent(
                    type = "type",
                    createdAt = createdAt,
                    rawCreatedAt = rawCreatedAt,
                    connectionId = randomString(),
                    me = user,
                ),
            )

            verify(foundLogic).updateDataForChannel(foundChannel, foundChannel.messages.size, fromServer = true)
            verify(repositoryFacade).storeStateForChannels(listOf(foundChannel))
            writes.shouldBeOneWrite("store")
            verify(missingLogic).watch(userPresence = true)
        }

    @Test
    fun `on reconnect, up to 30 active channels are queried in one request with presence`() = runTest(testDispatcher) {
        val channelIds = (1..40).map { ChannelId.fromTypeAndId("messaging", "c$it")!! }
        answerQueryWith { requestedIds -> Result.Success(channelsFor(requestedIds)) }
        stubChannelLogics(channelIds)

        reconnectWithActiveChannels(channelIds)

        argumentCaptor<QueryChannelsRequest> {
            verify(chatClient, times(1)).queryChannelsInternal(capture())
            assertEquals(channelIds.take(30).map(ChannelId::cid).toSet(), (firstValue.filter as InFilterObject).values)
            assertEquals(30, firstValue.limit)
            assertEquals(true, firstValue.presence)
        }
    }

    @Test
    fun `on reconnect, the active channels are queried with their scheduled messages`() = runTest(testDispatcher) {
        val channelIds = (1..3).map { ChannelId.fromTypeAndId("messaging", "c$it")!! }
        answerQueryWith { requestedIds -> Result.Success(channelsFor(requestedIds)) }
        stubChannelLogics(channelIds)

        reconnectWithActiveChannels(channelIds)

        argumentCaptor<QueryChannelsRequest> {
            verify(chatClient, times(1)).queryChannelsInternal(capture())
            assertEquals(true, firstValue.includeScheduledMessages)
        }
    }

    @Test
    fun `on reconnect, open active channels are queried first, also past the cap`() = runTest(testDispatcher) {
        val channelIds = (1..40).map { ChannelId.fromTypeAndId("messaging", "c$it")!! }
        val openId = channelIds.last()
        answerQueryWith { requestedIds -> Result.Success(channelsFor(requestedIds)) }
        stubChannelLogics(channelIds)

        reconnectWithActiveChannels(channelIds, openCids = setOf(openId.cid))

        argumentCaptor<QueryChannelsRequest> {
            verify(chatClient, times(1)).queryChannelsInternal(capture())
            assertEquals(
                (listOf(openId) + channelIds.take(29)).map(ChannelId::cid).toSet(),
                (firstValue.filter as InFilterObject).values,
            )
        }
    }

    @Test
    fun `on reconnect, only the active channels the server does not return are watched`() = runTest(testDispatcher) {
        val channelIds = (1..20).map { ChannelId.fromTypeAndId("messaging", "c$it")!! }
        answerQueryWith { requestedIds -> Result.Success(channelsFor(requestedIds.take(10))) }
        val logics = stubChannelLogics(channelIds)

        reconnectWithActiveChannels(channelIds)

        channelIds.take(10).forEach { verify(logics.getValue(it.cid), never()).watch(any(), any()) }
        channelIds.drop(10).forEach { verify(logics.getValue(it.cid)).watch(userPresence = true) }
    }

    @Test
    fun `on reconnect, a failed request watches only the open channels it asked for`() = runTest(testDispatcher) {
        val channelIds = (1..40).map { ChannelId.fromTypeAndId("messaging", "c$it")!! }
        val openIds = listOf(channelIds[4], channelIds[34])
        answerQueryWith { Result.Failure(Error.GenericError("rejected")) }
        val logics = stubChannelLogics(channelIds)

        reconnectWithActiveChannels(channelIds, openCids = openIds.map(ChannelId::cid).toSet())

        verify(chatClient, times(1)).queryChannelsInternal(any<QueryChannelsRequest>())
        channelIds.forEach { id ->
            if (id in openIds) {
                verify(logics.getValue(id.cid)).watch(userPresence = true)
            } else {
                verify(logics.getValue(id.cid), never()).watch(any(), any())
            }
        }
    }

    @Test
    fun `on connect, a channel whose first load failed is watched instead of queried`() = runTest(testDispatcher) {
        givenReconnectSync()
        val failedChannelId = ChannelId.fromTypeAndId("messaging", "failed")!!
        val loadedChannelId = ChannelId.fromTypeAndId("messaging", "loaded")!!
        val failedChannelState = recoverableChannelState(failedChannelId, createdAt = null)
        val loadedChannelState = recoverableChannelState(loadedChannelId, createdAt = localDate())
        whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(
            failedChannelId to failedChannelState,
            loadedChannelId to loadedChannelState,
        )
        val loadedChannel = randomChannel(type = "messaging", id = "loaded")
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
            Result.Success(QueryChannelsResult(channels = listOf(loadedChannel), predefinedFilter = null)),
        )
        val failedLogic: ChannelLogic = mock {
            onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel())
        }
        val loadedLogic: ChannelLogic = mock()
        whenever(logicRegistry.channel(failedChannelId)) doReturn failedLogic
        whenever(logicRegistry.channel(loadedChannelId)) doReturn loadedLogic

        buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

        verify(failedLogic).watch(userPresence = true)
        verify(failedLogic, never()).updateDataForChannel(any(), any(), any(), any(), any(), any(), any())
        verify(loadedLogic).updateDataForChannel(loadedChannel, loadedChannel.messages.size, fromServer = true)
        verify(loadedLogic, never()).watch(any(), any())
        verify(chatClient).queryChannelsInternal(
            argThat { (filter as InFilterObject).values == setOf(loadedChannelId.cid) },
        )
    }

    @Test
    fun `on connect, a channel whose first load failed is watched even when the retries filled its channel data`() =
        runTest(testDispatcher) {
            givenReconnectSync()
            val failedChannelId = ChannelId.fromTypeAndId("messaging", "failed")!!
            val failedChannelData = MutableStateFlow(ChannelData(id = failedChannelId.id, type = failedChannelId.type))
            val failedChannelState: ChannelState = mock {
                on(it.recoveryNeeded) doReturn true
                on(it.channelData) doReturn failedChannelData
            }
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(failedChannelId to failedChannelState)
            // An event handled while the failed entities are retried fills the channel data
            whenever(repositoryFacade.selectReactionsBySyncStatus(SyncStatus.SYNC_NEEDED)) doAnswer {
                failedChannelData.value = failedChannelData.value.copy(createdAt = localDate())
                emptyList()
            }
            val failedLogic: ChannelLogic = mock {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel())
            }
            whenever(logicRegistry.channel(failedChannelId)) doReturn failedLogic

            buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

            verify(failedLogic).watch(userPresence = true)
            verify(chatClient, never()).queryChannelsInternal(any())
        }

    @Test
    fun `on connect, a channel whose first load failed is watched even when a channel list refreshed it`() =
        runTest(testDispatcher) {
            givenReconnectSync()
            val failedChannelId = ChannelId.fromTypeAndId("messaging", "failed")!!
            val loadedChannelId = ChannelId.fromTypeAndId("messaging", "loaded")!!
            val failedChannelData = MutableStateFlow(ChannelData(id = failedChannelId.id, type = failedChannelId.type))
            val failedChannelState: ChannelState = mock {
                on(it.recoveryNeeded) doReturn true
                on(it.channelData) doReturn failedChannelData
            }
            val loadedChannelState = recoverableChannelState(loadedChannelId, createdAt = localDate())
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(
                failedChannelId to failedChannelState,
                loadedChannelId to loadedChannelState,
            )
            val listChannels = listOf(
                randomChannel(type = failedChannelId.type, id = failedChannelId.id),
                randomChannel(type = loadedChannelId.type, id = loadedChannelId.id),
            )
            val standardQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn null
                on(it.recoveryNeeded()) doReturn MutableStateFlow(true)
                // The list refresh fills the channel data of the channels it returns
                onBlocking { it.queryFirstPage() } doAnswer {
                    failedChannelData.value = failedChannelData.value.copy(createdAt = localDate())
                    Result.Success(listChannels)
                }
            }
            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(standardQuery)
            val failedLogic: ChannelLogic = mock {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel())
            }
            val loadedLogic: ChannelLogic = mock()
            whenever(logicRegistry.channel(failedChannelId)) doReturn failedLogic
            whenever(logicRegistry.channel(loadedChannelId)) doReturn loadedLogic

            buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

            verify(failedLogic).watch(userPresence = true)
            verify(loadedLogic, never()).watch(any(), any())
            verify(chatClient, never()).queryChannelsInternal(any())
        }

    @Test
    fun `on connect, a channel whose first load failed is watched even when the sync fallback refreshed it`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            givenOversizedSyncPayload(
                eventCount = 3,
                createdAt = createdAt,
                rawCreatedAt = streamDateFormatter.format(createdAt),
            )
            val failedChannelId = ChannelId.fromTypeAndId("messaging", "failed")!!
            val failedChannel = randomChannel(type = failedChannelId.type, id = failedChannelId.id)
            givenWatchedChannels(cids = setOf(failedChannelId.cid), foundChannels = listOf(failedChannel))
            val activeLogic: ChannelLogic = mock { on(it.cid) doReturn failedChannelId.cid }
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn listOf(activeLogic)
            val failedChannelData = MutableStateFlow(ChannelData(id = failedChannelId.id, type = failedChannelId.type))
            val failedChannelState: ChannelState = mock {
                on(it.recoveryNeeded) doReturn true
                on(it.channelData) doReturn failedChannelData
            }
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(failedChannelId to failedChannelState)
            val failedLogic: ChannelLogic = mock {
                // The fallback refresh fills the channel data
                onBlocking { it.updateDataForChannel(any(), any(), any(), any(), any(), any(), any()) } doAnswer {
                    failedChannelData.value = failedChannelData.value.copy(createdAt = createdAt)
                }
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(failedChannel)
            }
            whenever(logicRegistry.channel(failedChannelId)) doReturn failedLogic

            buildSyncManager(isAutomaticSyncOnReconnectEnabled = true, eventReplayMaxCount = 2)
                .onEvent(randomConnectedEvent(me = user))

            verify(failedLogic).updateDataForChannel(failedChannel, failedChannel.messages.size, fromServer = true)
            verify(failedLogic).watch(userPresence = true)
        }

    @Test
    fun `on connect, a channel whose first load failed is watched even when the channel list refresh fails`() =
        runTest(testDispatcher) {
            givenReconnectSync()
            val failedChannelId = ChannelId.fromTypeAndId("messaging", "failed")!!
            val failedChannelState = recoverableChannelState(failedChannelId, createdAt = null)
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(failedChannelId to failedChannelState)
            val standardQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn null
                on(it.recoveryNeeded()) doReturn MutableStateFlow(true)
                onBlocking { it.queryFirstPage() } doReturn Result.Failure(Error.GenericError("fail"))
            }
            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(standardQuery)
            val failedLogic: ChannelLogic = mock {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel())
            }
            whenever(logicRegistry.channel(failedChannelId)) doReturn failedLogic

            buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

            verify(failedLogic).watch(userPresence = true)
            verify(chatClient, never()).queryChannelsInternal(any())
        }

    @Test
    fun `on connect with only grouped queries, each channel whose first load failed is watched once`() =
        runTest(testDispatcher) {
            givenReconnectSync()
            val failedChannelId = ChannelId.fromTypeAndId("messaging", "failed")!!
            val trackedChannelId = ChannelId.fromTypeAndId("messaging", "tracked")!!
            val trackedChannelState = recoverableChannelState(trackedChannelId, createdAt = null)
            val failedChannelState = recoverableChannelState(failedChannelId, createdAt = null)
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(
                failedChannelId to failedChannelState,
                trackedChannelId to trackedChannelState,
            )
            whenever(stateRegistry.getTrackedWatchedChannels()) doReturn setOf(trackedChannelId.cid)
            val groupedQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
            }
            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(groupedQuery)
            val failedLogic: ChannelLogic = mock {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel())
            }
            // The channel still needs recovery after this watch fails
            val trackedLogic: ChannelLogic = mock {
                onBlocking { it.watch(any(), any()) } doReturn Result.Failure(Error.GenericError("fail"))
            }
            whenever(logicRegistry.channel(failedChannelId)) doReturn failedLogic
            whenever(logicRegistry.channel(trackedChannelId)) doReturn trackedLogic
            whenever(logicRegistry.channel(trackedChannelId.type, trackedChannelId.id)) doReturn trackedLogic

            buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

            verify(failedLogic).watch(userPresence = true)
            verify(trackedLogic).watch(userPresence = true)
            verify(chatClient, never()).queryChannelsInternal(any())
        }

    @Test
    fun `on connect, a channel whose first load failed is not watched when it loaded during the reconnect`() =
        runTest(testDispatcher) {
            givenReconnectSync()
            val failedChannelId = ChannelId.fromTypeAndId("messaging", "failed")!!
            var recovered = false
            val failedChannelState: ChannelState = mock {
                on(it.recoveryNeeded) doAnswer { !recovered }
                on(it.channelData) doReturn MutableStateFlow(
                    ChannelData(id = failedChannelId.id, type = failedChannelId.type),
                )
            }
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(failedChannelId to failedChannelState)
            val standardQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn null
                on(it.recoveryNeeded()) doReturn MutableStateFlow(true)
                // The channel's own retry succeeds while the list refreshes
                onBlocking { it.queryFirstPage() } doAnswer {
                    recovered = true
                    Result.Success(emptyList())
                }
            }
            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(standardQuery)
            val failedLogic: ChannelLogic = mock()
            whenever(logicRegistry.channel(failedChannelId)) doReturn failedLogic

            buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

            verify(failedLogic, never()).watch(any(), any())
        }

    @Test
    fun `on connect, up to 30 channels whose first load failed are watched and the rest are queried`() = runTest(testDispatcher) {
        givenReconnectSync()
        val channelIds = (1..40).map { ChannelId.fromTypeAndId("messaging", "c$it")!! }
        val failedStates = channelIds.associateWith { recoverableChannelState(it, createdAt = null) }
        whenever(stateRegistry.getActiveChannelStates()) doReturn failedStates
        val logics = stubChannelLogics(channelIds)
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
            Result.Success(
                QueryChannelsResult(
                    channels = channelIds.drop(30).map { randomChannel(type = it.type, id = it.id) },
                    predefinedFilter = null,
                ),
            ),
        )

        buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

        channelIds.take(30).forEach { verify(logics.getValue(it.cid)).watch(userPresence = true) }
        channelIds.drop(30).forEach { verify(logics.getValue(it.cid), never()).watch(any(), any()) }
        val request = argumentCaptor<QueryChannelsRequest>()
        verify(chatClient).queryChannelsInternal(request.capture())
        assertEquals(Filters.`in`("cid", channelIds.drop(30).map(ChannelId::cid)), request.firstValue.filter)
    }

    @Test
    fun `on connect, an open channel whose first load failed is watched before the others`() = runTest(testDispatcher) {
        givenReconnectSync()
        val channelIds = (1..40).map { ChannelId.fromTypeAndId("messaging", "c$it")!! }
        val openChannelId = channelIds.last()
        val failedStates = channelIds.associateWith { recoverableChannelState(it, createdAt = null) }
        whenever(stateRegistry.getActiveChannelStates()) doReturn failedStates
        whenever(stateRegistry.getTrackedWatchedChannels()) doReturn setOf(openChannelId.cid)
        val logics = stubChannelLogics(channelIds)
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
            Result.Success(QueryChannelsResult(channels = emptyList(), predefinedFilter = null)),
        )

        buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

        verify(logics.getValue(openChannelId.cid)).watch(userPresence = true)
        val request = argumentCaptor<QueryChannelsRequest>()
        verify(chatClient).queryChannelsInternal(request.capture())
        assertEquals(Filters.`in`("cid", channelIds.drop(29).dropLast(1).map(ChannelId::cid)), request.firstValue.filter)
    }

    @Test
    fun `on reconnect, a channel state that was never loaded is queried instead of watched`() =
        runTest(testDispatcher) {
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null
            whenever(clientState.isOnline) doReturn true
            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn emptyList()
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            val channelId = ChannelId.fromTypeAndId("messaging", "unloaded")!!
            val channelState: ChannelState = mock {
                on(it.recoveryNeeded) doReturn false
                on(it.channelData) doReturn MutableStateFlow(ChannelData(id = channelId.id, type = channelId.type))
            }
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(channelId to channelState)
            val channel = randomChannel(type = channelId.type, id = channelId.id)
            whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())) doReturn TestCall(
                Result.Success(QueryChannelsResult(channels = listOf(channel), predefinedFilter = null)),
            )
            val channelLogic: ChannelLogic = mock()
            whenever(logicRegistry.channel(channelId)) doReturn channelLogic
            val syncManager = buildSyncManager(isAutomaticSyncOnReconnectEnabled = true)

            // The second connect recovers every active channel
            syncManager.onEvent(randomConnectedEvent(me = user))
            delay(100)
            syncManager.onEvent(randomConnectedEvent(me = user))
            delay(100)

            verify(channelLogic).updateDataForChannel(channel, channel.messages.size, fromServer = true)
            verify(channelLogic, never()).watch(any(), any())
        }

    private suspend fun TestScope.givenReconnectSync() {
        val createdAt = localDate()
        whenever(repositoryFacade.selectSyncState(user.id)) doReturn SyncState(
            userId = user.id,
            activeChannelIds = emptyList(),
            lastSyncedAt = createdAt,
            rawLastSyncedAt = streamDateFormatter.format(createdAt),
            markedAllReadAt = createdAt,
        )
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(emptyList<ChatEvent>()).synced())
        whenever(clientState.isOnline) doReturn true
    }

    private fun recoverableChannelState(id: ChannelId, createdAt: Date?): ChannelState = mock {
        on(it.recoveryNeeded) doReturn true
        on(it.channelData) doReturn MutableStateFlow(ChannelData(id = id.id, type = id.type, createdAt = createdAt))
    }

    /** Answers `queryChannels` with [respond], given the channel ids the request asks for. */
    private fun answerQueryWith(respond: (List<ChannelId>) -> Result<List<Channel>>) {
        whenever(chatClient.queryChannelsInternal(any<QueryChannelsRequest>())).thenAnswer { invocation ->
            val request = invocation.getArgument<QueryChannelsRequest>(0)
            val requestedIds = (request.filter as InFilterObject).values
                .map { cid -> ChannelId.fromCid(cid as String)!! }
            TestCall(respond(requestedIds).map { QueryChannelsResult(it, predefinedFilter = null) })
        }
    }

    private fun channelsFor(ids: List<ChannelId>): List<Channel> = ids.map { randomChannel(type = it.type, id = it.id) }

    /** Stubs one [ChannelLogic] per id in [channelIds] and returns them by cid. */
    private fun stubChannelLogics(channelIds: List<ChannelId>): Map<String, ChannelLogic> {
        val logics = channelIds.associate { id ->
            id.cid to mock<ChannelLogic> {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel(id = id.id))
            }
        }
        // The value class reaches Mockito unboxed, as its cid.
        whenever(logicRegistry.channel(any<ChannelId>())).thenAnswer { logics.getValue(it.arguments[0] as String) }
        return logics
    }

    /** Connects again with [channelIds] as recoverable active channel states, and no channel queries. */
    private suspend fun TestScope.reconnectWithActiveChannels(
        channelIds: List<ChannelId>,
        openCids: Set<String> = emptySet(),
    ) {
        val createdAt = localDate()
        val rawCreatedAt = streamDateFormatter.format(createdAt)
        whenever(repositoryFacade.selectSyncState(user.id)) doReturn SyncState(
            userId = user.id,
            activeChannelIds = emptyList(),
            lastSyncedAt = createdAt,
            rawLastSyncedAt = rawCreatedAt,
            markedAllReadAt = createdAt,
        )
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
            TestCall(Result.Success(emptyList<ChatEvent>()).synced())
        whenever(clientState.isOnline) doReturn true
        val recoverableStates = channelIds.associateWith { recoverableChannelState(it, createdAt = createdAt) }
        whenever(stateRegistry.getActiveChannelStates()) doReturn recoverableStates
        whenever(stateRegistry.getTrackedWatchedChannels()) doReturn openCids

        buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(
            ConnectedEvent(
                type = "type",
                createdAt = createdAt,
                rawCreatedAt = rawCreatedAt,
                connectionId = randomString(),
                me = user,
            ),
        )
    }

    @Test
    fun `when isAutomaticSyncOnReconnectEnabled is false, getSyncHistory should not be called on connected event`() =
        runTest(testDispatcher) {
            /* Given */
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)
            val testSyncState = SyncState(
                userId = user.id,
                activeChannelIds = listOf(randomCID()),
                lastSyncedAt = createdAt,
                rawLastSyncedAt = rawCreatedAt,
                markedAllReadAt = createdAt,
            )

            whenever(repositoryFacade.selectSyncState(user.id)) doReturn testSyncState
            whenever(clientState.isOnline) doReturn true

            val syncManager = buildSyncManager(isAutomaticSyncOnReconnectEnabled = false)

            val connectingEvent = ConnectedEvent(
                type = "type",
                createdAt = createdAt,
                rawCreatedAt = rawCreatedAt,
                connectionId = randomString(),
                me = user,
            )

            /* When */
            syncManager.onEvent(connectingEvent)
            delay(100)

            /* Then */
            verify(chatClient, never()).getSyncHistoryInternal(any(), any<String>(), any())
            verify(chatClient, never()).getSyncHistoryInternal(any(), any<Date>(), any())
        }

    // region Grouped Channels Sync

    @Test
    fun `on reconnect should call queryGroupedChannels instead of queryFirstPage for prefilled queries`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val channelA = randomChannel(type = "messaging", id = "a")
            val channelB = randomChannel(type = "messaging", id = "b")

            val queryLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
                    limit = null,
                    pageSize = 5,
                    watch = true,
                    presence = false,
                )
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryLogic)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(
                Result.Success(
                    GroupedChannels(
                        groups = mapOf("all" to GroupedChannelsGroup(groupKey = "all", channels = listOf(channelA, channelB))),
                    ),
                ),
            )
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()

            // First event marks isFirstConnect=false
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            // Second event triggers reconnect with recoverAll=true
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            verify(chatClient).queryGroupedChannelsInternal(
                limit = null,
                groups = mapOf("all" to GroupedChannelsGroupQuery(limit = 5)),
                watch = true,
                presence = false,
            )
            verify(queryLogic, never()).queryFirstPage()
        }

    @Test
    fun `on reconnect with only grouped queries updateActiveChannels should not run`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val channelA = randomChannel(type = "messaging", id = "a")

            val queryLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
                    limit = null,
                    pageSize = null,
                    watch = true,
                    presence = false,
                )
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryLogic)
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(
                Result.Success(
                    GroupedChannels(
                        groups = mapOf("all" to GroupedChannelsGroup(groupKey = "all", channels = listOf(channelA))),
                    ),
                ),
            )
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()

            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            // The standard path (updateActiveChannels) should not run when only grouped queries exist.
            verify(chatClient, never()).queryChannelsInternal(any())
        }

    @Test
    fun `on reconnect with grouped query failure standard path should not run`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val queryLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
                    limit = null,
                    pageSize = null,
                    watch = true,
                    presence = false,
                )
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryLogic)
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(
                Result.Failure(
                    Error.NetworkError(message = "fail", serverErrorCode = 0, statusCode = 500),
                ),
            )
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()

            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            // The standard path should not run when only grouped queries exist, even on failure.
            verify(chatClient, never()).queryChannelsInternal(any())
        }

    @Test
    fun `reconnect should add the drafts of the recovered channel list to the global state`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)
            val channel = randomChannel(draftMessage = randomDraftMessage(parentId = null))
            val standardQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn null
                on(it.recoveryNeeded()) doReturn MutableStateFlow(true)
                onBlocking { it.queryFirstPage() } doReturn Result.Success(listOf(channel))
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(standardQuery)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(stateRegistry.getActiveChannelStates()) doReturn emptyMap()
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            verify(mutableGlobalState, atLeastOnce()).updateChannelDrafts(listOf(channel))
        }

    @Test
    fun `updateActiveQueryChannels should skip grouped queries`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val groupedQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(true)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
                    limit = null,
                    pageSize = null,
                    watch = true,
                    presence = false,
                )
            }

            val standardQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn null
                on(it.recoveryNeeded()) doReturn MutableStateFlow(true)
                onBlocking { it.queryFirstPage() } doReturn Result.Success(emptyList())
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(groupedQuery, standardQuery)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(stateRegistry.getActiveChannelStates()) doReturn emptyMap()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(
                Result.Success(GroupedChannels(groups = emptyMap())),
            )
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()

            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            // Standard query should have queryFirstPage called (once per connect event)
            verify(standardQuery, times(2)).queryFirstPage()
            // Grouped query should NOT have queryFirstPage called
            verify(groupedQuery, never()).queryFirstPage()
        }

    @Test
    @Suppress("LongMethod")
    fun `dual-mode reconnect updateActiveChannels should query only cids not covered by grouped or standard`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            // Three distinct cids: one from the grouped response, one from the standard response,
            // one only present in the active channel states (must be the only cid queried).
            val groupedChannel = randomChannel(type = "messaging", id = "grouped")
            val standardChannel = randomChannel(type = "messaging", id = "standard")
            val activeOnlyCid = "messaging:active"

            val groupedQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
                    null,
                    null,
                    true,
                    false,
                )
            }
            val standardQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn null
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                onBlocking { it.queryFirstPage() } doReturn Result.Success(listOf(standardChannel))
            }

            val groupedActiveState: ChannelState = mock {
                on(it.cid) doReturn groupedChannel.cid
                on(it.recoveryNeeded) doReturn false
            }
            val standardActiveState: ChannelState = mock {
                on(it.cid) doReturn standardChannel.cid
                on(it.recoveryNeeded) doReturn false
            }
            val activeOnlyState: ChannelState = mock {
                on(it.cid) doReturn activeOnlyCid
                on(it.recoveryNeeded) doReturn false
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(groupedQuery, standardQuery)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            val groupedActiveChannelId = ChannelId.fromCid(groupedChannel.cid)!!
            val standardActiveChannelId = ChannelId.fromCid(standardChannel.cid)!!
            val activeOnlyChannelId = ChannelId.fromCid(activeOnlyCid)!!
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(
                groupedActiveChannelId to groupedActiveState,
                standardActiveChannelId to standardActiveState,
                activeOnlyChannelId to activeOnlyState,
            )
            whenever(stateRegistry.getTrackedWatchedChannels()) doReturn emptySet()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(
                Result.Success(
                    GroupedChannels(
                        groups = mapOf(
                            "all" to GroupedChannelsGroup(groupKey = "all", channels = listOf(groupedChannel)),
                        ),
                    ),
                ),
            )
            whenever(chatClient.queryChannelsInternal(any())) doReturn TestCall(
                Result.Success(QueryChannelsResult(channels = emptyList(), predefinedFilter = null)),
            )
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient).queryChannelsInternal(captor.capture())
            val filter = captor.firstValue.filter as InFilterObject
            assertEquals("cid", filter.fieldName)
            assertEquals(setOf(activeOnlyCid), filter.values)
        }

    @Test
    fun `on reconnect, an open channel a list refreshed is queried again with presence`() =
        runTest(testDispatcher) {
            reconnectWithOpenChannelInList()

            argumentCaptor<QueryChannelsRequest> {
                verify(chatClient).queryChannelsInternal(capture())
                assertEquals(setOf(OPEN_CID), (firstValue.filter as InFilterObject).values)
                assertEquals(true, firstValue.presence)
            }
        }

    @Test
    fun `on reconnect without user presence, an open channel a list refreshed is not queried again`() =
        runTest(testDispatcher) {
            reconnectWithOpenChannelInList(userPresence = false)

            verify(chatClient, never()).queryChannelsInternal(any())
        }

    private suspend fun TestScope.reconnectWithOpenChannelInList(userPresence: Boolean = true) {
        val createdAt = localDate()
        val rawCreatedAt = streamDateFormatter.format(createdAt)
        val openChannel = randomChannel(type = "messaging", id = OPEN_CID.substringAfter(':'))
        val listedChannel = randomChannel(type = "messaging", id = "listed")
        val standardQuery: QueryChannelsLogic = mock {
            on(it.groupKey()) doReturn null
            on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
            onBlocking { it.queryFirstPage() } doReturn Result.Success(listOf(openChannel, listedChannel))
        }
        whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(standardQuery)
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
        val activeStates = listOf(openChannel, listedChannel).associate { channel ->
            ChannelId.fromCid(channel.cid)!! to mock<ChannelState> {
                on(it.cid) doReturn channel.cid
                on(it.recoveryNeeded) doReturn false
            }
        }
        val channelLogic: ChannelLogic = mock()
        whenever(stateRegistry.getActiveChannelStates()) doReturn activeStates
        whenever(stateRegistry.getTrackedWatchedChannels()) doReturn setOf(OPEN_CID)
        whenever(chatClient.queryChannelsInternal(any())) doReturn TestCall(
            Result.Success(QueryChannelsResult(channels = listOf(openChannel), predefinedFilter = null)),
        )
        whenever(logicRegistry.channel(any<ChannelId>())) doReturn channelLogic
        whenever(clientState.isOnline) doReturn true
        whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

        val syncManager = buildSyncManager(userPresence = userPresence)
        syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
        delay(100)
        syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
        delay(100)
    }

    @Test
    @Suppress("LongMethod")
    fun `dual-mode reconnect should exclude tracked watched cids from updateActiveChannels`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val watchedCid = "messaging:watched"
            val activeOnlyCid = "messaging:active"

            val groupedQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
                    limit = null,
                    pageSize = null,
                    watch = true,
                    presence = false,
                )
            }
            val standardQuery: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn null
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                onBlocking { it.queryFirstPage() } doReturn Result.Success(emptyList())
            }

            val watchedState: ChannelState = mock {
                on(it.cid) doReturn watchedCid
                on(it.recoveryNeeded) doReturn false
            }
            val activeOnlyState: ChannelState = mock {
                on(it.cid) doReturn activeOnlyCid
                on(it.recoveryNeeded) doReturn false
            }

            val rewatchedLogic: ChannelLogic = mock {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel())
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(groupedQuery, standardQuery)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(logicRegistry.channel(any(), any())) doReturn rewatchedLogic
            val watchedChannelId = ChannelId.fromCid(watchedCid)!!
            val activeOnlyChannelId = ChannelId.fromCid(activeOnlyCid)!!
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(
                watchedChannelId to watchedState,
                activeOnlyChannelId to activeOnlyState,
            )
            whenever(stateRegistry.getTrackedWatchedChannels()) doReturn setOf(watchedCid)
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(Result.Success(GroupedChannels(groups = emptyMap())))
            whenever(chatClient.queryChannelsInternal(any())) doReturn TestCall(
                Result.Success(QueryChannelsResult(channels = emptyList(), predefinedFilter = null)),
            )
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient).queryChannelsInternal(captor.capture())
            val filter = captor.firstValue.filter as InFilterObject
            assertEquals("cid", filter.fieldName)
            assertEquals(setOf(activeOnlyCid), filter.values)
        }

    @Test
    fun `reconnect with no grouped or standard queries should query all active channel states`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val cidA = "messaging:a"
            val cidB = "messaging:b"
            val activeStateA: ChannelState = mock {
                on(it.cid) doReturn cidA
                on(it.recoveryNeeded) doReturn false
            }
            val activeStateB: ChannelState = mock {
                on(it.cid) doReturn cidB
                on(it.recoveryNeeded) doReturn false
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn emptyList()
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            val channelIdA = ChannelId.fromCid(cidA)!!
            val channelIdB = ChannelId.fromCid(cidB)!!
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(
                channelIdA to activeStateA,
                channelIdB to activeStateB,
            )
            whenever(chatClient.queryChannelsInternal(any())) doReturn TestCall(
                Result.Success(QueryChannelsResult(channels = emptyList(), predefinedFilter = null)),
            )
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            // No grouped path, no standard path → exclusion set is empty, all active cids are queried.
            verify(chatClient, never()).queryGroupedChannelsInternal(
                limit = anyOrNull(),
                groups = anyOrNull(),
                watch = any(),
                presence = any(),
                sort = anyOrNull(),
            )
            val captor = argumentCaptor<QueryChannelsRequest>()
            verify(chatClient).queryChannelsInternal(captor.capture())
            val filter = captor.firstValue.filter as InFilterObject
            assertEquals("cid", filter.fieldName)
            assertEquals(setOf(cidA, cidB), filter.values)
        }

    @Test
    fun `reconnect should add the drafts of the refreshed channels to the global state`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)
            val channel = randomChannel(type = "messaging", id = "a", draftMessage = randomDraftMessage(parentId = null))
            val activeState: ChannelState = mock {
                on(it.cid) doReturn channel.cid
                on(it.recoveryNeeded) doReturn false
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn emptyList()
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(logicRegistry.channel(any(), any())) doReturn mock<ChannelLogic>()
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(ChannelId.fromCid(channel.cid)!! to activeState)
            whenever(chatClient.queryChannelsInternal(any())) doReturn TestCall(
                Result.Success(QueryChannelsResult(channels = listOf(channel), predefinedFilter = null)),
            )
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            verify(mutableGlobalState).updateChannelDrafts(listOf(channel))
        }

    @Test
    fun `on reconnect with multiple grouped queries should pass per-group limits and filters and shared flags`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val filter = Filters.greaterThanEquals("query_timestamp", "now-14d")
            val sort = QuerySortByField.descByName<Channel>("query_timestamp")
            val sharedConfigA = GroupedQueryConfig(
                limit = null,
                pageSize = 5,
                watch = true,
                presence = false,
                filter = filter,
                sort = sort,
            )
            val sharedConfigB = GroupedQueryConfig(limit = null, pageSize = 5, watch = true, presence = false, sort = sort)
            val queryLogicA: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "a"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn sharedConfigA
            }
            val queryLogicB: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "b"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn sharedConfigB
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryLogicA, queryLogicB)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(Result.Success(GroupedChannels(groups = emptyMap())))
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            verify(chatClient).queryGroupedChannelsInternal(
                limit = null,
                groups = mapOf(
                    "a" to GroupedChannelsGroupQuery(limit = 5, filter = filter),
                    "b" to GroupedChannelsGroupQuery(limit = 5),
                ),
                watch = true,
                presence = false,
                sort = sort,
            )
        }

    @Test
    fun `on reconnect with grouped queries requested with different sorts should recover each sort separately`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val filter = Filters.greaterThanEquals("query_timestamp", "now-14d")
            val sort = QuerySortByField.descByName<Channel>("query_timestamp")
            val filteredLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "expired"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
                    limit = null,
                    pageSize = null,
                    watch = true,
                    presence = false,
                    filter = filter,
                    sort = sort,
                )
            }
            val legacyLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "support"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(null, null, watch = true, presence = false)
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(filteredLogic, legacyLogic)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(Result.Success(GroupedChannels(groups = emptyMap())))
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            verify(chatClient).queryGroupedChannelsInternal(
                limit = null,
                groups = mapOf("expired" to GroupedChannelsGroupQuery(filter = filter)),
                watch = true,
                presence = false,
                sort = sort,
            )
            verify(chatClient).queryGroupedChannelsInternal(
                limit = null,
                groups = mapOf("support" to GroupedChannelsGroupQuery()),
                watch = true,
                presence = false,
                sort = null,
            )
        }

    @Test
    fun `on reconnect should take the shared request options from a requested config over a restored one`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val sort = QuerySortByField.descByName<Channel>("query_timestamp")
            val restoredLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "expired"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.isGroupedQueryConfigRestored()) doReturn true
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(null, null, watch = true, presence = false, sort = sort)
            }
            val requestedLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "current"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(20, null, watch = true, presence = true, sort = sort)
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(restoredLogic, requestedLogic)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(Result.Success(GroupedChannels(groups = emptyMap())))
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            verify(chatClient).queryGroupedChannelsInternal(
                limit = 20,
                groups = mapOf("expired" to GroupedChannelsGroupQuery(), "current" to GroupedChannelsGroupQuery()),
                watch = true,
                presence = true,
                sort = sort,
            )
        }

    @Test
    fun `on reconnect when no captured per-group pageSize should still include the group key with empty entry`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            // Caller had set a request-level limit but no per-group override → captured pageSize is null.
            val queryLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
                on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
                    limit = 20,
                    pageSize = null,
                    watch = true,
                    presence = false,
                )
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryLogic)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(Result.Success(GroupedChannels(groups = emptyMap())))
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            // The group key is kept in the map even with no per-group pageSize so the server
            // still refreshes it. The empty `GroupedChannelsGroupQuery(limit = null)` serializes
            // as `{}` and signals "include this group in the response".
            verify(chatClient).queryGroupedChannelsInternal(
                limit = 20,
                groups = mapOf("all" to GroupedChannelsGroupQuery(limit = null)),
                watch = true,
                presence = false,
            )
        }

    @Test
    fun `on reconnect with no captured config should still include the group key with empty entry`() =
        runTest(testDispatcher) {
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            // No groupedQueryConfig stubbed → first response hasn't landed yet.
            val queryLogic: QueryChannelsLogic = mock {
                on(it.groupKey()) doReturn "all"
                on(it.currentRequest()) doReturn mock()
                on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
            }

            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryLogic)
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
            whenever(
                chatClient.queryGroupedChannelsInternal(
                    limit = anyOrNull(),
                    groups = anyOrNull(),
                    watch = any(),
                    presence = any(),
                    sort = anyOrNull(),
                ),
            ) doReturn TestCall(Result.Success(GroupedChannels(groups = emptyMap())))
            whenever(clientState.isOnline) doReturn true
            whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

            val syncManager = buildSyncManager()
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)
            syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
            delay(100)

            verify(chatClient).queryGroupedChannelsInternal(
                limit = null,
                groups = mapOf("all" to GroupedChannelsGroupQuery(limit = null)),
                watch = true,
                presence = false,
            )
        }

    @Test
    fun `on reconnect a grouped list keeps its loaded pages when the sync covered them`() = runTest(testDispatcher) {
        givenReconnect(listOf(groupedQueryLogic(watch = true, cids = setOf("messaging:a", "messaging:b"))))

        assertEquals(setOf("all"), keysKeepingPages())
    }

    @Test
    fun `on reconnect a grouped list queried with presence is reset`() = runTest(testDispatcher) {
        givenReconnect(listOf(groupedQueryLogic(watch = true, cids = setOf("messaging:a"), presence = true)))

        assertEquals(emptySet<String>(), keysKeepingPages())
    }

    @Test
    fun `on reconnect a grouped list holding a placeholder keeps its loaded pages`() = runTest(testDispatcher) {
        givenPlaceholders()
        givenReconnect(listOf(groupedQueryLogic(watch = true, cids = setOf("messaging:a", "messaging:!members-a, b"))))

        assertEquals(setOf("all"), keysKeepingPages())
    }

    @Test
    fun `on reconnect a grouped list is reset when the sync reported too many events`() = runTest(testDispatcher) {
        givenReconnect(
            listOf(groupedQueryLogic(watch = true, cids = setOf("messaging:a"))),
            syncResult = Result.Failure(tooManyEventsError()),
        )

        assertEquals(emptySet<String>(), keysKeepingPages())
    }

    @Test
    fun `on reconnect a grouped list is reset when the sync failed`() = runTest(testDispatcher) {
        givenReconnect(
            listOf(groupedQueryLogic(watch = true, cids = setOf("messaging:a"))),
            syncResult = Result.Failure(Error.NetworkError(message = randomString(), serverErrorCode = 0, statusCode = 500)),
        )

        assertEquals(emptySet<String>(), keysKeepingPages())
    }

    @Test
    fun `on reconnect a grouped list is reset when its channels do not fit in one sync`() = runTest(testDispatcher) {
        val cids = (1..101).mapTo(mutableSetOf()) { "messaging:$it" }

        givenReconnect(listOf(groupedQueryLogic(watch = true, cids = cids)))

        assertEquals(emptySet<String>(), keysKeepingPages())
    }

    @Test
    fun `on reconnect only the grouped lists the sync covered keep their loaded pages`() = runTest(testDispatcher) {
        val coveredLogic = groupedQueryLogic(watch = true, cids = setOf("messaging:a"))
        val uncoveredLogic = groupedQueryLogic(
            watch = true,
            cids = (1..100).mapTo(mutableSetOf()) { "messaging:$it" },
            groupKey = "new",
        )

        givenReconnect(listOf(coveredLogic, uncoveredLogic))

        assertEquals(setOf("all"), keysKeepingPages())
    }

    @Test
    fun `on reconnect sync watches the channels when a grouped list watches`() = runTest(testDispatcher) {
        givenReconnect(listOf(groupedQueryLogic(watch = true)))

        assertEquals(true, syncHistoryCalls().last()[2])
    }

    @Test
    fun `on first connect sync does not watch the channels`() = runTest(testDispatcher) {
        givenReconnect(listOf(groupedQueryLogic(watch = true)), reconnect = false)

        assertEquals(listOf(false), syncHistoryCalls().map { it[2] })
    }

    @Test
    fun `on reconnect sync does not watch the channels when no grouped list watches`() = runTest(testDispatcher) {
        givenReconnect(listOf(groupedQueryLogic(watch = false), standardQueryLogic()))

        assertEquals(false, syncHistoryCalls().last()[2])
    }

    @Test
    fun `sync does not watch the channels and does not put grouped lists first`() = runTest(testDispatcher) {
        val channelLogics = (1..150).map { index -> mock<ChannelLogic> { on(it.cid) doReturn "messaging:$index" } }
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn channelLogics
        val queryLogic = groupedQueryLogic(watch = true, cids = setOf("messaging:grouped"))
        whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryLogic)
        stubSyncHistory(Result.Success(emptyList()))

        buildSyncManager().sync()

        val call = syncHistoryCalls().single()
        assertEquals(false, call[2])
        assertEquals(channelLogics.take(100).map { it.cid }, call[0])
    }

    @Test
    fun `on connect sync sends the channels of grouped lists first`() = runTest(testDispatcher) {
        val channelLogics = (1..150).map { index -> mock<ChannelLogic> { on(it.cid) doReturn "messaging:$index" } }
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn channelLogics
        val groupedCid = "messaging:grouped"
        val standardLogic = standardQueryLogic(cids = setOf("messaging:standard"))
        val groupedLogic = groupedQueryLogic(watch = true, cids = setOf(groupedCid))

        givenReconnect(listOf(standardLogic, groupedLogic), reconnect = false)

        val cids = syncHistoryCalls().single()[0] as List<*>
        assertEquals(100, cids.size)
        assertEquals(groupedCid, cids.first())
    }

    @Test
    fun `sync without a last sync date reports no synced channels`() = runTest(testDispatcher) {
        // The request then starts now, so it misses what happened before.
        stubSyncHistory(Result.Success(emptyList()))
        val syncManager = buildSyncManager()

        val outcome = syncManager.performSync(listOf("messaging:1"), watch = true)

        assertEquals(emptySet<String>(), outcome.syncedCids)
    }

    @Test
    fun `sync with a last sync date reports the requested channels as synced`() = runTest(testDispatcher) {
        _syncState.value = SyncState(userId = user.id, lastSyncedAt = localDate())
        stubSyncHistory(Result.Success(emptyList()))
        val syncManager = buildSyncManager()

        val outcome = syncManager.performSync(listOf("messaging:1", "messaging:2"), watch = true)

        assertEquals(setOf("messaging:1", "messaging:2"), outcome.syncedCids)
    }

    @Test
    fun `too many events to sync reports no synced channels`() = runTest(testDispatcher) {
        _syncState.value = SyncState(userId = user.id, lastSyncedAt = localDate())
        stubSyncHistory(Result.Failure(tooManyEventsError()))
        givenWatchedChannels(cids = setOf("messaging:1"), foundChannels = emptyList())
        val syncManager = buildSyncManager()

        val outcome = syncManager.performSync(listOf("messaging:1"), watch = true)

        assertEquals(emptySet<String>(), outcome.syncedCids)
    }

    @Test
    fun `sync payload too large to replay reports no synced channels`() = runTest(testDispatcher) {
        val createdAt = localDate()
        givenOversizedSyncPayload(
            eventCount = 3,
            createdAt = createdAt,
            rawCreatedAt = streamDateFormatter.format(createdAt),
        )
        givenWatchedChannels(cids = setOf("messaging:1"), foundChannels = emptyList())
        val syncManager = buildSyncManager(eventReplayMaxCount = 2)

        val outcome = syncManager.performSync(listOf("messaging:1"), watch = true)

        assertEquals(emptySet<String>(), outcome.syncedCids)
    }

    @Test
    fun `on reconnect the tracked channel list is refreshed when 4 lists were queried before it`() =
        runTest(testDispatcher) {
            val untracked = (1..4).map { standardListLogic("untracked-$it") }
            val tracked = standardListLogic("tracked")
            val trackedIdentifiers = listOf(tracked.identifier)
            whenever(stateRegistry.getTrackedQueryChannels()) doReturn trackedIdentifiers

            givenStandardListsReconnect(untracked + tracked)

            verify(tracked, times(2)).queryFirstPage()
            inOrder(tracked, untracked[0], untracked[1]) {
                verify(tracked).queryFirstPage()
                verify(untracked[0]).queryFirstPage()
                verify(untracked[1]).queryFirstPage()
            }
            verify(untracked[2], never()).queryFirstPage()
            verify(untracked[3], never()).queryFirstPage()
        }

    @Test
    fun `on reconnect the most recently tracked channel lists are refreshed first`() = runTest(testDispatcher) {
        val lists = (1..4).map { standardListLogic("list-$it") }
        // Newest first: list-4 was tracked last, list-1 first.
        val trackedIdentifiers = lists.reversed().map { it.identifier }
        whenever(stateRegistry.getTrackedQueryChannels()) doReturn trackedIdentifiers

        givenStandardListsReconnect(lists)

        inOrder(lists[3], lists[2], lists[1]) {
            verify(lists[3]).queryFirstPage()
            verify(lists[2]).queryFirstPage()
            verify(lists[1]).queryFirstPage()
        }
        verify(lists[0], never()).queryFirstPage()
    }

    @Test
    fun `on reconnect a released channel list is no longer refreshed first`() = runTest(testDispatcher) {
        val untracked = (1..4).map { standardListLogic("untracked-$it") }
        val released = standardListLogic("released")
        // The flow of the list was released, so it is no longer tracked.
        whenever(stateRegistry.getTrackedQueryChannels()) doReturn emptyList()

        givenStandardListsReconnect(untracked + released)

        untracked.take(3).forEach { verify(it, times(2)).queryFirstPage() }
        verify(untracked[3], never()).queryFirstPage()
        verify(released, never()).queryFirstPage()
    }

    private fun standardListLogic(name: String): QueryChannelsLogic {
        val identifier = QueryChannelsIdentifier.Standard(
            filter = Filters.eq("name", name),
            sort = QuerySortByField.descByName("last_message_at"),
        )
        return mock {
            on(it.identifier) doReturn identifier
            on(it.groupKey()) doReturn null
            on(it.recoveryNeeded()) doReturn MutableStateFlow(true)
            onBlocking { it.queryFirstPage() } doReturn Result.Success(emptyList())
        }
    }

    /**
     * Connects, then reconnects, with the standard [queryLogics] active.
     */
    private suspend fun TestScope.givenStandardListsReconnect(queryLogics: List<QueryChannelsLogic>) {
        val createdAt = localDate()
        val rawCreatedAt = streamDateFormatter.format(createdAt)
        whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn queryLogics
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
        whenever(stateRegistry.getActiveChannelStates()) doReturn emptyMap()
        whenever(clientState.isOnline) doReturn true
        whenever(repositoryFacade.selectSyncState(user.id)) doReturn null

        val syncManager = buildSyncManager()
        syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
        delay(100)
        syncManager.onEvent(connectedEvent(createdAt, rawCreatedAt))
        delay(100)
    }

    private fun groupedQueryLogic(
        watch: Boolean,
        cids: Set<String> = emptySet(),
        groupKey: String = "all",
        presence: Boolean = false,
    ): QueryChannelsLogic = mock {
        on(it.groupKey()) doReturn groupKey
        on(it.currentRequest()) doReturn mock()
        on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
        on(it.cids()) doReturn cids
        on(it.groupedQueryConfig()) doReturn GroupedQueryConfig(
            limit = null,
            pageSize = null,
            watch = watch,
            presence = presence,
        )
    }

    private fun standardQueryLogic(cids: Set<String> = emptySet()): QueryChannelsLogic = mock {
        on(it.groupKey()) doReturn null
        on(it.recoveryNeeded()) doReturn MutableStateFlow(false)
        on(it.cids()) doReturn cids
    }

    /**
     * Connects, and with [reconnect] connects again, which is when the grouped lists are refreshed.
     */
    private suspend fun TestScope.givenReconnect(
        queryLogics: List<QueryChannelsLogic>,
        syncResult: Result<List<ChatEvent>> = Result.Success(emptyList()),
        reconnect: Boolean = true,
    ) {
        val createdAt = localDate()
        whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn queryLogics
        stubSyncHistory(syncResult)
        whenever(
            chatClient.queryGroupedChannelsInternal(
                limit = anyOrNull(),
                groups = anyOrNull(),
                watch = any(),
                presence = any(),
                sort = anyOrNull(),
            ),
        ) doReturn TestCall(Result.Success(GroupedChannels(groups = emptyMap())))
        whenever(chatClient.queryChannelsInternal(any())) doReturn TestCall(
            Result.Success(QueryChannelsResult(channels = emptyList(), predefinedFilter = null)),
        )
        whenever(clientState.isOnline) doReturn true
        val syncManager = buildSyncManager()
        syncManager.onEvent(connectedEvent(createdAt, streamDateFormatter.format(createdAt)))
        delay(100)
        if (reconnect) {
            syncManager.onEvent(connectedEvent(createdAt, streamDateFormatter.format(createdAt)))
            delay(100)
        }
    }

    private fun keysKeepingPages(): Set<String> =
        (reconnectRefreshGroups() as ReconnectGroupQueries).keysKeepingPages

    private fun reconnectRefreshGroups(): Map<String, GroupedChannelsGroupQuery>? {
        val captor = argumentCaptor<Map<String, GroupedChannelsGroupQuery>>()
        verify(chatClient).queryGroupedChannelsInternal(
            limit = anyOrNull(),
            groups = captor.capture(),
            watch = any(),
            presence = any(),
            sort = anyOrNull(),
        )
        return captor.firstValue
    }

    private fun stubSyncHistory(result: Result<List<ChatEvent>>) {
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn TestCall(result.synced())
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn TestCall(result.synced())
    }

    /** The arguments of each sync request, whichever last sync date variant it used. */
    private fun syncHistoryCalls(): List<Array<Any?>> = mockingDetails(chatClient).invocations
        // The JVM name of an internal function carries the module name as a suffix.
        .filter { it.method.name.startsWith("getSyncHistoryInternal") }
        .map { it.arguments }

    private fun tooManyEventsError() = Error.NetworkError(
        serverErrorCode = ChatErrorCode.VALIDATION_ERROR.code,
        message = "Too many events to sync, please use a more recent last_sync_at parameter",
        statusCode = 400,
    )

    private fun connectedEvent(createdAt: Date, rawCreatedAt: String) = ConnectedEvent(
        type = "type",
        createdAt = createdAt,
        rawCreatedAt = rawCreatedAt,
        connectionId = randomString(),
        me = user,
    )

    // endregion

    private fun TestScope.localRandomMessage() = randomMessage(
        createdLocallyAt = Date(currentTime),
        createdAt = null,
        updatedAt = null,
        deletedAt = null,
        deletedForMe = false,
    )

    @Test
    fun `retrying a placeholder lets the server resolve the channel and leaves the replacement to the create`() =
        runTest(testDispatcher) {
            val placeholder = placeholderChannel(id = "!members-a, b")
            whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(placeholder.cid)
            whenever(repositoryFacade.selectChannel(placeholder.cid)) doReturn placeholder
            whenever(chatClient.createChannel(eq("messaging"), eq(""), any<CreateChannelParams>())) doReturn
                TestCall(Result.Success(randomChannel(id = "!members-${randomString()}", type = "messaging")))

            buildSyncManager().onEvent(randomConnectedEvent())

            verify(chatClient).createChannel(eq("messaging"), eq(""), any<CreateChannelParams>())
            verify(repositoryFacade, never()).replacePlaceholderChannel(any(), any())
        }

    @Test
    fun `an unsorted placeholder is renamed to the sorted one before the retry`() = runTest(testDispatcher) {
        val placeholder = placeholderChannel(id = "!members-b, a")
        whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(placeholder.cid)
        whenever(repositoryFacade.selectChannel(placeholder.cid)) doReturn placeholder
        whenever(chatClient.createChannel(eq("messaging"), eq(""), any<CreateChannelParams>())) doReturn
            TestCall(Result.Success(randomChannel(id = "!members-${randomString()}", type = "messaging")))

        buildSyncManager().onEvent(randomConnectedEvent())

        val order = inOrder(repositoryFacade, chatClient)
        order.verify(repositoryFacade).insertChannel(placeholder.copy(id = "!members-a, b"))
        order.verify(repositoryFacade).replacePlaceholderChannel(placeholder.cid, "messaging:!members-a, b")
        order.verify(chatClient).createChannel(eq("messaging"), eq(""), any<CreateChannelParams>())
        // The renamed placeholder stays listed until the server creates the channel
        verify(stateRegistry, never()).removeChannel(any(), any())
    }

    @Test
    fun `a retried channel keeps its members' roles`() = runTest(testDispatcher) {
        val member = randomMember(channelRole = "channel_moderator")
        val channel = randomChannel(
            type = "messaging",
            createdAt = localDate(),
            syncStatus = SyncStatus.SYNC_NEEDED,
            members = listOf(member),
        )
        whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(channel.cid)
        whenever(repositoryFacade.selectChannel(channel.cid)) doReturn channel
        whenever(chatClient.createChannel(eq("messaging"), eq(channel.id), any<CreateChannelParams>())) doReturn
            TestCall(Result.Success(channel))

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(chatClient).createChannel(
            eq("messaging"),
            eq(channel.id),
            argThat<CreateChannelParams> {
                members == listOf(MemberData(member.getUserId(), member.extraData, channelRole = "channel_moderator"))
            },
        )
    }

    @Test
    fun `a server distinct channel is retried with its own id`() = runTest(testDispatcher) {
        val channel = placeholderChannel(id = "!members-${randomString()}")
        whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(channel.cid)
        whenever(repositoryFacade.selectChannel(channel.cid)) doReturn channel
        whenever(chatClient.createChannel(eq("messaging"), eq(channel.id), any<CreateChannelParams>())) doReturn
            TestCall(Result.Success(channel))

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(chatClient).createChannel(eq("messaging"), eq(channel.id), any<CreateChannelParams>())
        verify(repositoryFacade, never()).replacePlaceholderChannel(any(), any())
    }

    @Test
    fun `messages of a channel created with its own id are sent once the create returns it`() =
        runTest(testDispatcher) {
            val channel = randomChannel(type = "messaging", createdAt = localDate(), syncStatus = SyncStatus.SYNC_NEEDED)
            whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(channel.cid)
            whenever(repositoryFacade.selectChannel(channel.cid)) doReturn channel
            whenever(chatClient.createChannel(eq("messaging"), eq(channel.id), any<CreateChannelParams>())) doReturn
                TestCall(Result.Success(channel))
            val message = localRandomMessage().copy(cid = channel.cid, syncStatus = SyncStatus.SYNC_NEEDED)
            whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
            whenever(repositoryFacade.selectMessage(message.id)) doReturn message
            val channelClient: ChannelClient = mock {
                on(it.sendMessage(message)) doReturn message.asCall()
            }
            whenever(chatClient.channel(channel.cid)) doReturn channelClient

            buildSyncManager().onEvent(randomConnectedEvent())

            verify(channelClient).sendMessage(message)
        }

    @Test
    fun `messages wait when the create falls back to the stored placeholder`() = runTest(testDispatcher) {
        val placeholder = placeholderChannel(id = "!members-a, b")
        whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(placeholder.cid)
        whenever(repositoryFacade.selectChannel(placeholder.cid)) doReturn placeholder
        whenever(chatClient.createChannel(eq("messaging"), eq(""), any<CreateChannelParams>())) doReturn
            TestCall(Result.Success(placeholder))
        val message = localRandomMessage().copy(cid = placeholder.cid, syncStatus = SyncStatus.SYNC_NEEDED)
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(chatClient, never()).channel(placeholder.cid)
    }

    @Test
    fun `messages of a placeholder whose retry failed wait for a later retry`() = runTest(testDispatcher) {
        val placeholder = placeholderChannel(id = "!members-a, b")
        whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(placeholder.cid)
        whenever(repositoryFacade.selectChannel(placeholder.cid)) doReturn placeholder
        whenever(chatClient.createChannel(eq("messaging"), eq(""), any<CreateChannelParams>())) doReturn TestCall(
            Result.Failure(Error.NetworkError(message = "too many requests", serverErrorCode = 9, statusCode = 429)),
        )
        val pending = localRandomMessage().copy(cid = placeholder.cid, syncStatus = SyncStatus.SYNC_NEEDED)
        val other = localRandomMessage().copy(type = MessageType.REGULAR, syncStatus = SyncStatus.SYNC_NEEDED)
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn
            listOf(pending.id, other.id)
        whenever(repositoryFacade.selectMessage(pending.id)) doReturn pending
        whenever(repositoryFacade.selectMessage(other.id)) doReturn other
        val channelClient: ChannelClient = mock {
            on(it.sendMessage(other)) doReturn other.asCall()
        }
        whenever(chatClient.channel(other.cid)) doReturn channelClient

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(chatClient, never()).channel(placeholder.cid)
        verify(channelClient).sendMessage(other)
    }

    @Test
    fun `messages of a channel the server rejects for good are sent so they fail where the user sees them`() =
        runTest(testDispatcher) {
            val placeholder = placeholderChannel(id = "!members-a, b")
            givenChannelRetryFails(placeholder, statusCode = 400)
            val message = localRandomMessage().copy(cid = placeholder.cid, syncStatus = SyncStatus.SYNC_NEEDED)
            whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
            whenever(repositoryFacade.selectMessage(message.id)) doReturn message
            val channelClient: ChannelClient = mock {
                on(it.sendMessage(message)) doReturn message.asCall()
            }
            whenever(chatClient.channel(message.cid)) doReturn channelClient

            buildSyncManager().onEvent(randomConnectedEvent())

            verify(channelClient).sendMessage(message)
        }

    @Test
    fun `an outdated message stops waiting for its channel and is marked as failed`() = runTest(testDispatcher) {
        val message = localRandomMessage().copy(cid = "messaging:!members-a, b", syncStatus = SyncStatus.SYNC_NEEDED)
        delay(7_000)
        val placeholder = placeholderChannel(id = "!members-a, b")
        givenChannelRetryFails(placeholder, statusCode = 429)
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(repositoryFacade).insertMessage(
            argThat { id == message.id && syncStatus == SyncStatus.FAILED_PERMANENTLY },
        )
        verify(repositoryFacade, never()).deleteChannelMessage(message)
    }

    @Test
    fun `an outdated message is removed with its channel when the channel is too old to create`() =
        runTest(testDispatcher) {
            val placeholder = placeholderChannel(id = "!members-a, b")
            val message = localRandomMessage().copy(cid = placeholder.cid, syncStatus = SyncStatus.SYNC_NEEDED)
            delay(7_000)
            whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(placeholder.cid)
            whenever(repositoryFacade.selectChannel(placeholder.cid)) doReturn placeholder
            whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
            whenever(repositoryFacade.selectMessage(message.id)) doReturn message

            buildSyncManager().onEvent(randomConnectedEvent())

            verify(repositoryFacade).deleteChannel(placeholder.cid)
            verify(repositoryFacade).deleteChannelMessage(message)
            verify(repositoryFacade, never()).insertMessage(any())
        }

    @Test
    fun `an outdated message without a local creation date is removed`() = runTest(testDispatcher) {
        val message = localRandomMessage().copy(createdLocallyAt = null, syncStatus = SyncStatus.SYNC_NEEDED)
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message

        buildSyncManager().retryMessages()

        verify(repositoryFacade).deleteChannelMessage(message)
        verify(repositoryFacade, never()).insertMessage(any())
    }

    @Test
    fun `messages awaiting attachments wait for their channel too`() = runTest(testDispatcher) {
        val placeholder = placeholderChannel(id = "!members-a, b")
        givenChannelRetryFails(placeholder, statusCode = 429)
        val message = localRandomMessage().copy(
            cid = placeholder.cid,
            syncStatus = SyncStatus.AWAITING_ATTACHMENTS,
            attachments = emptyList(),
        )
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.AWAITING_ATTACHMENTS)) doReturn
            listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(chatClient, never()).sendMessage(any(), any(), any(), any())
        verify(repositoryFacade, never()).deleteChannelMessage(any())
    }

    @Test
    fun `messages awaiting attachments in a created channel are sent`() = runTest(testDispatcher) {
        givenPlaceholders()
        val message = localRandomMessage().copy(
            cid = "messaging:general",
            syncStatus = SyncStatus.AWAITING_ATTACHMENTS,
            attachments = listOf(Attachment(uploadState = Attachment.UploadState.Idle)),
        )
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.AWAITING_ATTACHMENTS)) doReturn
            listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        whenever(chatClient.sendMessage(any(), any(), any(), any())) doReturn message.asCall()

        buildSyncManager().retryMessages()

        verify(chatClient).sendMessage("messaging", "general", message, true)
        verify(repositoryFacade, never()).insertMessage(any())
    }

    @Test
    fun `messages awaiting attachments of a rejected channel are sent, so their upload fails them`() =
        runTest(testDispatcher) {
            val placeholder = placeholderChannel(id = "!members-a, b")
            givenChannelRetryFails(placeholder, statusCode = 400)
            val message = localRandomMessage().copy(
                cid = placeholder.cid,
                syncStatus = SyncStatus.AWAITING_ATTACHMENTS,
                attachments = listOf(Attachment(uploadState = Attachment.UploadState.Idle)),
            )
            whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.AWAITING_ATTACHMENTS)) doReturn
                listOf(message.id)
            whenever(repositoryFacade.selectMessage(message.id)) doReturn message
            whenever(chatClient.sendMessage(any(), any(), any(), any())) doReturn message.asCall()

            buildSyncManager().onEvent(randomConnectedEvent())

            verify(chatClient).createChannel(eq(placeholder.type), eq(""), any<CreateChannelParams>())
            verify(chatClient).sendMessage(placeholder.type, placeholder.id, message, true)
        }

    private suspend fun givenChannelRetryFails(channel: Channel, statusCode: Int) {
        whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(channel.cid)
        whenever(repositoryFacade.selectChannel(channel.cid)) doReturn channel
        whenever(chatClient.createChannel(eq(channel.type), eq(""), any<CreateChannelParams>())) doReturn TestCall(
            Result.Failure(Error.NetworkError(message = "rejected", serverErrorCode = 4, statusCode = statusCode)),
        )
    }

    @Test
    fun `retrying a channel with a regular id sends that id`() = runTest(testDispatcher) {
        val channel = randomChannel(type = "messaging", createdAt = localDate(), syncStatus = SyncStatus.SYNC_NEEDED)
        whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(channel.cid)
        whenever(repositoryFacade.selectChannel(channel.cid)) doReturn channel
        whenever(chatClient.createChannel(eq("messaging"), eq(channel.id), any<CreateChannelParams>())) doReturn
            TestCall(Result.Success(channel))

        buildSyncManager().onEvent(randomConnectedEvent())

        verify(chatClient).createChannel(eq("messaging"), eq(channel.id), any<CreateChannelParams>())
        verify(repositoryFacade, never()).deleteChannel(channel.cid)
    }

    @Test
    fun `an outdated unsent reaction is removed from its message and deleted in one write`() =
        runTest(testDispatcher) {
            val reaction = randomReaction(deletedAt = null, syncStatus = SyncStatus.SYNC_NEEDED)
            val message = randomMessage(id = reaction.messageId, ownReactions = listOf(reaction))
            stubReactions(SyncStatus.SYNC_NEEDED, reaction)
            val writes = RecordedWrites()
            whenever(repositoryFacade.selectMessage(message.id)) doSuspendableAnswer {
                writes.record("select")
                message
            }
            whenever(repositoryFacade.insertMessage(any())) doSuspendableAnswer { writes.record("insert") }
            whenever(repositoryFacade.deleteReaction(reaction)) doSuspendableAnswer { writes.record("delete") }

            buildSyncManager().onEvent(randomConnectedEvent())

            writes.shouldBeOneWrite("select", "insert", "delete")
        }

    @Test
    fun `an unsorted placeholder is renamed in one write that ends before the create request`() =
        runTest(testDispatcher) {
            val placeholder = placeholderChannel(id = "!members-b, a")
            whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(placeholder.cid)
            whenever(repositoryFacade.selectChannel(placeholder.cid)) doReturn placeholder
            val writes = RecordedWrites()
            whenever(repositoryFacade.insertChannel(any<Channel>())) doSuspendableAnswer { writes.record("insert") }
            whenever(repositoryFacade.replacePlaceholderChannel(any(), any())) doSuspendableAnswer {
                writes.record("replace")
            }
            whenever(chatClient.createChannel(eq("messaging"), eq(""), any<CreateChannelParams>())) doAnswer {
                writes.record("create")
                TestCall(Result.Success(randomChannel(id = "!members-${randomString()}", type = "messaging")))
            }

            buildSyncManager().onEvent(randomConnectedEvent())

            val (insert, replace, create) = writes.calls
            insert.second.shouldNotBeNull()
            replace shouldBeEqualTo ("replace" to insert.second)
            create shouldBeEqualTo ("create" to null)
        }

    @Test
    fun `a channel too old to create and its message are each deleted in a write`() = runTest(testDispatcher) {
        val placeholder = placeholderChannel(id = "!members-a, b")
        val message = failedUploadMessage().copy(cid = placeholder.cid)
        delay(7_000)
        whenever(repositoryFacade.selectChannelCidsBySyncNeeded()) doReturn listOf(placeholder.cid)
        whenever(repositoryFacade.selectChannel(placeholder.cid)) doReturn placeholder
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.AWAITING_ATTACHMENTS)) doReturn
            listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        val writes = RecordedWrites()
        whenever(repositoryFacade.deleteChannel(placeholder.cid)) doSuspendableAnswer { writes.record("channel") }
        whenever(repositoryFacade.deleteChannelMessage(message)) doSuspendableAnswer { writes.record("message") }

        buildSyncManager().onEvent(randomConnectedEvent())

        writes.calls.map { it.first } shouldBeEqualTo listOf("channel", "message")
        writes.calls.forEach { it.second.shouldNotBeNull() }
    }

    @Test
    fun `a message whose attachment upload failed is stored as failed in a write`() = runTest(testDispatcher) {
        val message = failedUploadMessage()
        whenever(repositoryFacade.selectMessageIdsBySyncState(message.syncStatus)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        val writes = RecordedWrites()
        whenever(repositoryFacade.insertMessage(any())) doSuspendableAnswer { writes.record("insert") }

        buildSyncManager().retryMessages()

        writes.shouldBeOneWrite("insert")
    }

    @Test
    fun `start reads and hands back each channel stuck in progress in a write of its own`() =
        runTest(testDispatcher) {
            val channels = listOf(randomChannel(), randomChannel())
            whenever(chatClient.subscribeInternal(any())).thenReturn(mock())
            whenever(repositoryFacade.selectChannelCidsBySyncStatus(SyncStatus.IN_PROGRESS)) doReturn
                channels.map(Channel::cid)
            val writes = RecordedWrites()
            channels.forEach { channel ->
                whenever(repositoryFacade.selectChannel(channel.cid)) doSuspendableAnswer {
                    writes.record("select")
                    channel
                }
            }
            whenever(repositoryFacade.insertChannel(any<Channel>())) doSuspendableAnswer { writes.record("insert") }

            buildSyncManager().start()

            writes.shouldBeOneWriteForEachPair("select", "insert")
        }

    @Test
    fun `start completes the old deletes and hands the messages stuck in progress back in one write`() =
        runTest(testDispatcher) {
            whenever(chatClient.subscribeInternal(any())).thenReturn(mock())
            val writes = RecordedWrites()
            whenever(repositoryFacade.markDeletesInProgressAsCompleted(any())) doSuspendableAnswer {
                writes.record("deletes")
            }
            whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.IN_PROGRESS)) doSuspendableAnswer {
                writes.record("ids")
                listOf(randomString())
            }
            whenever(repositoryFacade.updateMessageSyncStatus(any(), any())) doSuspendableAnswer {
                writes.record("status")
            }

            buildSyncManager().start()

            writes.shouldBeOneWrite("deletes", "ids", "status")
        }

    @Test
    fun `start reads and hands back each reaction stuck in progress in a write of its own`() =
        runTest(testDispatcher) {
            whenever(chatClient.subscribeInternal(any())).thenReturn(mock())
            whenever(repositoryFacade.selectReactionsBySyncStatus(SyncStatus.IN_PROGRESS)) doReturn
                listOf(randomReaction(), randomReaction())
            val writes = RecordedWrites()
            whenever(repositoryFacade.selectUserReactionToMessage(any(), any(), any())) doSuspendableAnswer {
                writes.record("select")
                randomReaction(syncStatus = SyncStatus.IN_PROGRESS)
            }
            whenever(repositoryFacade.insertReaction(any())) doSuspendableAnswer { writes.record("insert") }

            buildSyncManager().start()

            writes.shouldBeOneWriteForEachPair("select", "insert")
        }

    @Test
    fun `a mark all read event reads and stores the sync state in one write`() = runTest(testDispatcher) {
        val syncState = SyncState(userId = user.id, markedAllReadAt = Date(1_000))
        val writes = RecordedWrites()
        whenever(repositoryFacade.selectSyncState(user.id)) doSuspendableAnswer {
            writes.record("select")
            syncState
        }
        whenever(repositoryFacade.insertSyncState(any())) doSuspendableAnswer { writes.record("insert") }

        buildSyncManager().onEvent(MarkAllReadEvent(createdAt = Date(2_000), rawCreatedAt = "", user = user))

        writes.shouldBeOneWrite("select", "insert")
        _syncState.value?.markedAllReadAt shouldBeEqualTo Date(2_000)
    }

    @Test
    fun `the watched channels refreshed when the sync has too many events are stored in one write`() =
        runTest(testDispatcher) {
            val watchedChannel = randomChannel(type = "messaging", id = "watched")
            val error = Error.NetworkError(
                serverErrorCode = ChatErrorCode.VALIDATION_ERROR.code,
                message = "Too many events to sync, please use a more recent last_sync_at parameter",
                statusCode = 400,
            )
            whenever(repositoryFacade.selectSyncState(any())) doReturn null
            whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn
                TestCall(Result.Failure(error).synced())
            whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn
                TestCall(Result.Failure(error).synced())
            givenWatchedChannels(cids = setOf(watchedChannel.cid), foundChannels = listOf(watchedChannel))
            val writes = RecordedWrites()
            whenever(repositoryFacade.storeStateForChannels(any())) doSuspendableAnswer { writes.record("store") }

            buildSyncManager().performSync(cids = listOf("1", "2"))

            writes.shouldBeOneWrite("store")
        }

    /** The repository calls a test asks it to record, each with the write it ran in, or null outside of one. */
    private inner class RecordedWrites {
        private val recorder = WriteRecorder().also { whenever(repositoryFacade.store) doReturn it.store }
        val calls = mutableListOf<Pair<String, Int?>>()

        fun record(call: String) {
            calls += call to recorder.writes.takeIf { recorder.isWriting }
        }

        fun shouldBeOneWrite(vararg expectedCalls: String) {
            calls.map { it.first } shouldBeEqualTo expectedCalls.toList()
            calls.map { it.second }.distinct().single().shouldNotBeNull()
        }

        /** Two pairs of calls, the calls of a pair in one write and each pair in a write of its own. */
        fun shouldBeOneWriteForEachPair(first: String, second: String) {
            calls.map { it.first } shouldBeEqualTo listOf(first, second, first, second)
            val (firstWrite, secondWrite) = calls.chunked(2).map { pair -> pair.map { it.second }.distinct().single() }
            firstWrite.shouldNotBeNull()
            secondWrite.shouldNotBeNull()
            (firstWrite == secondWrite) shouldBeEqualTo false
        }
    }

    private fun TestScope.localDate() = Date(currentTime)

    private fun TestScope.placeholderChannel(id: String) = randomChannel(
        id = id,
        type = "messaging",
        members = listOf(randomMember(user = randomUser(id = "a")), randomMember(user = randomUser(id = "b"))),
        createdAt = localDate(),
        syncStatus = SyncStatus.SYNC_NEEDED,
    )

    private fun TestScope.buildSyncManager(
        isAutomaticSyncOnReconnectEnabled: Boolean = true,
        syncMaxThreshold: TimeDuration = TimeDuration.seconds(5),
        eventReplayMaxCount: Int = 250,
        pendingMessagePins: PendingMessagePins? = null,
        scope: CoroutineScope = backgroundScope,
        userPresence: Boolean = true,
        retriesFailedEntities: Boolean = true,
    ): SyncManager {
        return SyncManager(
            eventReplayMaxCount = eventReplayMaxCount,
            currentUserId = user.id,
            scope = scope,
            logicRegistry = logicRegistry,
            stateRegistry = stateRegistry,
            repos = repositoryFacade,
            chatClient = chatClient,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            userPresence = userPresence,
            events = _syncEvents,
            syncState = _syncState,
            isAutomaticSyncOnReconnectEnabled = isAutomaticSyncOnReconnectEnabled,
            syncMaxThreshold = syncMaxThreshold,
            now = { currentTime },
            serverClockOffset = ServerClockOffset(localTimeMs = { currentTime }),
            pendingMessagePins = pendingMessagePins,
            retriesFailedEntities = retriesFailedEntities,
        )
    }
}

private const val AWAIT_SYNCING_TIMEOUT_MS = 1_000L

private fun Result<List<ChatEvent>>.synced(): Result<SyncedEvents> = map { SyncedEvents(it) }

private const val OPEN_CID = "messaging:open"
