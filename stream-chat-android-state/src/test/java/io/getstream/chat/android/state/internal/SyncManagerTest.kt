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

package io.getstream.chat.android.state.internal

import app.cash.turbine.test
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryChannelsResult
import io.getstream.chat.android.client.channel.ChannelClient
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.errors.ChatErrorCode
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ConnectedEvent
import io.getstream.chat.android.client.events.DisconnectedEvent
import io.getstream.chat.android.client.events.HealthEvent
import io.getstream.chat.android.client.parser2.adapters.internal.StreamDateFormatter
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.sync.SyncState
import io.getstream.chat.android.client.test.randomConnectedEvent
import io.getstream.chat.android.client.utils.internal.ServerClockOffset
import io.getstream.chat.android.client.utils.observable.Disposable
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.core.internal.coroutines.Tube
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.GroupedChannels
import io.getstream.chat.android.models.GroupedChannelsGroup
import io.getstream.chat.android.models.GroupedChannelsGroupQuery
import io.getstream.chat.android.models.InFilterObject
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.TimeDuration
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomReaction
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.state.plugin.listener.internal.ReconnectGroupQueries
import io.getstream.chat.android.state.plugin.logic.channel.internal.ChannelLogic
import io.getstream.chat.android.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.state.plugin.logic.querychannels.internal.QueryChannelsLogic
import io.getstream.chat.android.state.plugin.state.StateRegistry
import io.getstream.chat.android.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.state.plugin.state.querychannels.GroupedQueryConfig
import io.getstream.chat.android.state.sync.internal.SyncManager
import io.getstream.chat.android.state.utils.internal.ChannelId
import io.getstream.chat.android.test.TestCall
import io.getstream.chat.android.test.asCall
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.`should not be`
import org.amshove.kluent.shouldBeGreaterThan
import org.amshove.kluent.shouldNotBeNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.mockingDetails
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date
import java.util.concurrent.TimeUnit

@Suppress("LargeClass")
@OptIn(InternalStreamChatApi::class)
@ExperimentalCoroutinesApi
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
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
        mutableGlobalState = mock()
        repositoryFacade = mock {
            runBlocking {
                on(it.selectChannelCidsBySyncNeeded()) doReturn emptyList()
                on(it.selectMessageIdsBySyncState(any())) doReturn emptyList()
                on(it.selectReactionIdsBySyncStatus(any())) doReturn emptyList()
            }
        }
    }

    @Test
    fun `when a health check event happens, a request to retry failed entities should happen`() =
        runTest(testDispatcher) {
            /* Given */
            val createdAt = Date()
            val rawCreatedAt = streamDateFormatter.format(createdAt)

            val syncManager = buildSyncManager()

            /* When */

            syncManager.onEvent(
                HealthEvent(
                    type = "type",
                    createdAt = createdAt,
                    rawCreatedAt = rawCreatedAt,
                    connectionId = randomString(),
                ),
            )

            /* Then */
            verify(repositoryFacade).selectChannelCidsBySyncNeeded()
            verify(repositoryFacade).selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)
            verify(repositoryFacade).selectMessageIdsBySyncState(SyncStatus.AWAITING_ATTACHMENTS)
            verify(repositoryFacade).selectReactionIdsBySyncStatus(SyncStatus.SYNC_NEEDED)
        }

    @Test
    fun `when one event of exact same raw time of last sync arrive, it should not be propagated`() =
        runTest(testDispatcher) {
            /*
             *  This checks if the SDK is avoiding loops in the sync. We don't want to handle the same event on every sync,
             *  because this can waste resource and/or some events may not be idempotent.
             */
            val createdAt = localDate()
            val rawCreatedAt = streamDateFormatter.format(createdAt)
            val testSyncState = SyncState(
                userId = randomString(),
                activeChannelIds = emptyList(),
                lastSyncedAt = createdAt,
                rawLastSyncedAt = rawCreatedAt,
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
                Result.Success(listOf(mockedChatEvent)),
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

                expectNoEvents()
            }
            verify(chatClient).getSyncHistoryInternal(any(), eq(rawCreatedAt), any())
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
            Result.Success(listOf(mockedChatEvent)),
        )
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn TestCall(
            Result.Success(listOf(mockedChatEvent)),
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
            Result.Success(emptyList()),
        )

        val syncManager = buildSyncManager()

        /* When */
        syncManager.performSync(cids = cids)

        /* Then */
        verify(chatClient).getSyncHistoryInternal(eq(expectedCids), any<Date>(), eq(false))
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
        syncManager.onEvent(
            HealthEvent(
                type = "type",
                createdAt = Date(currentTime),
                rawCreatedAt = streamDateFormatter.format(Date(currentTime)),
                connectionId = randomString(),
            ),
        )

        /* Then */
        verify(repositoryFacade).deleteChannelMessage(message1)
        verify(repositoryFacade).deleteChannelMessage(message2)
        verify(repositoryFacade).deleteChannelMessage(message3)
        verify(repositoryFacade).deleteChannelMessage(message4)

        verify(chatClient, never()).sendMessage(any(), any(), any(), any())
        verify(chatClient, never()).deleteMessage(any(), any())
        verify(chatClient, never()).updateMessage(any())
    }

    @Test
    fun `test sync max threshold for reactions`() = runTest(testDispatcher) {
        /* Given */
        val reactionId1 = 1
        val reactionId2 = 2
        val reaction1 = randomReaction(deletedAt = null)
        val reaction2 = randomReaction()
        whenever(repositoryFacade.selectReactionIdsBySyncStatus(SyncStatus.SYNC_NEEDED)) doReturn listOf(
            reactionId1, reactionId2,
        )
        whenever(repositoryFacade.selectReactionById(reactionId1)) doReturn reaction1
        whenever(repositoryFacade.selectReactionById(reactionId2)) doReturn reaction2

        val syncManager = buildSyncManager()

        /* When */
        delay(7_000)
        syncManager.onEvent(
            HealthEvent(
                type = "type",
                createdAt = Date(currentTime),
                rawCreatedAt = streamDateFormatter.format(Date(currentTime)),
                connectionId = randomString(),
            ),
        )

        /* Then */
        verify(repositoryFacade).deleteReaction(reaction1)
        verify(repositoryFacade).deleteReaction(reaction1)

        verify(chatClient, never()).sendReaction(any(), any(), any(), any())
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
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn TestCall(result)
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn TestCall(result)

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
    fun `too many events to sync moves the checkpoint to the server time`() = runTest(testDispatcher) {
        /* Given */
        val syncedAt = Date(currentTime - 60_000)
        _syncState.value = SyncState(
            userId = user.id,
            lastSyncedAt = syncedAt,
            rawLastSyncedAt = streamDateFormatter.format(syncedAt),
        )
        stubSyncHistory(Result.Failure(tooManyEventsError()))
        // The device clock runs 30 seconds ahead of the server's.
        val serverTime = Date(currentTime - 30_000)
        val serverClockOffset: ServerClockOffset = mock { on(it.estimatedServerTime()) doReturn serverTime }

        /* When */
        buildSyncManager(serverClockOffset = serverClockOffset).performSync(cids = listOf("messaging:a"))

        /* Then */
        assertEquals(serverTime, _syncState.value?.lastSyncedAt)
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
        stubSyncHistory(Result.Success(emptyList()))

        /* When */
        val syncedCids = buildSyncManager().performSync(cids = listOf("messaging:a"))

        /* Then */
        assertEquals(syncedAt, _syncState.value?.lastSyncedAt)
        assertEquals(setOf("messaging:a"), syncedCids)
        verify(repositoryFacade, never()).insertSyncState(any())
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
            stubSyncHistory(Result.Success(emptyList()))

            /* When */
            val syncedCids = buildSyncManager().performSync(cids = listOf("messaging:a"), cursorCoversGap = false)

            /* Then */
            assertEquals(emptySet<String>(), syncedCids)
        }

    @Test
    fun `a connect keeps the stored checkpoint`() = runTest(testDispatcher) {
        /* Given */
        givenConnectWithoutChannels()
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
    fun `the first connect stores the server time as the checkpoint`() = runTest(testDispatcher) {
        /* Given */
        givenConnectWithoutChannels()
        val serverTime = Date(currentTime - 30_000)
        val serverClockOffset: ServerClockOffset = mock { on(it.estimatedServerTime()) doReturn serverTime }
        // Stamped with a fixed date, as a test server can do.
        val connectedEvent = randomConnectedEvent(createdAt = Date(currentTime - TimeUnit.DAYS.toMillis(150)), me = user)

        /* When */
        buildSyncManager(serverClockOffset = serverClockOffset).onEvent(connectedEvent)

        /* Then */
        assertEquals(serverTime, _syncState.value?.lastSyncedAt)
    }

    @Test
    fun `the first connect stores its checkpoint before the sync starts`() = runTest(testDispatcher) {
        /* Given */
        givenConnectWithoutChannels()
        val channelLogic: ChannelLogic = mock { on(it.cid) doReturn "messaging:a" }
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn listOf(channelLogic)
        val connectedAt = localDate()
        var checkpointDuringSync: Date? = null
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())).thenAnswer {
            checkpointDuringSync = _syncState.value?.lastSyncedAt
            TestCall(Result.Success(emptyList<ChatEvent>()))
        }

        /* When */
        buildSyncManager().onEvent(randomConnectedEvent(createdAt = connectedAt, me = user))

        /* Then */
        assertEquals(connectedAt, checkpointDuringSync)
    }

    @Test
    fun `the reconnect after a first connect asks for the events since that connect`() = runTest(testDispatcher) {
        /* Given */
        givenConnectWithoutChannels()
        val firstConnectAt = localDate()
        val syncManager = buildSyncManager()
        syncManager.onEvent(randomConnectedEvent(createdAt = firstConnectAt, me = user))
        delay(60_000)
        val channelLogic: ChannelLogic = mock { on(it.cid) doReturn "messaging:a" }
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn listOf(channelLogic)
        stubSyncHistory(Result.Success(emptyList()))

        /* When */
        syncManager.onEvent(DisconnectedEvent(type = "type", createdAt = localDate(), rawCreatedAt = null))
        syncManager.onEvent(randomConnectedEvent(createdAt = localDate(), me = user))

        /* Then */
        verify(chatClient).getSyncHistoryInternal(listOf("messaging:a"), firstConnectAt, false)
        assertEquals(firstConnectAt, _syncState.value?.lastSyncedAt)
    }

    private fun givenConnectWithoutChannels() {
        whenever(logicRegistry.getActiveChannelsLogic()) doReturn emptyList()
        whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn emptyList()
        whenever(stateRegistry.getActiveChannelStates()) doReturn emptyMap()
        whenever(stateRegistry.getTrackedWatchedChannels()) doReturn emptySet()
    }

    @Test
    fun `start should subscribe to chatClient events if not already subscribed`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        whenever(chatClient.subscribe(any())).thenReturn(mock())

        sut.start()

        verify(chatClient).subscribe(any())
    }

    @Test
    fun `start should not subscribe again if already subscribed`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val disposable = mock<Disposable> { on { isDisposed } doReturn true }
        whenever(chatClient.subscribe(any())) doReturn disposable
        sut.start()

        whenever(disposable.isDisposed) doReturn false

        sut.start()

        verify(chatClient, times(1)).subscribe(any())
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
    fun `on connected event should schedule live location message updates`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val message1 = randomMessage()
        val message2 = randomMessage()
        val location1 = randomLocation(messageId = message1.id, endAt = Date(currentTime + 100))
        val location2 = randomLocation(messageId = message2.id, endAt = Date(currentTime + 200))
        val activeLiveLocations = MutableStateFlow<List<Location>>(emptyList())
        whenever(mutableGlobalState.activeLiveLocations) doReturn activeLiveLocations
        val set = mapOf("live_location_sharing_ended" to true)
        whenever(chatClient.partialUpdateMessage(messageId = message1.id, set = set)) doReturn message1.asCall()
        whenever(chatClient.partialUpdateMessage(messageId = message2.id, set = set)) doReturn message2.asCall()

        sut.onEvent(event = randomConnectedEvent())
        activeLiveLocations.value = listOf(location1, location2)
        advanceTimeBy(250)

        verify(chatClient).partialUpdateMessage(messageId = message1.id, set = set)
        verify(chatClient).partialUpdateMessage(messageId = message2.id, set = set)
    }

    @Test
    fun `on stop should cancel live location messages updates`() = runTest(testDispatcher) {
        val sut = buildSyncManager()
        val message1 = randomMessage()
        val location1 = randomLocation(messageId = message1.id, endAt = Date(currentTime + 200))
        val activeLiveLocations = MutableStateFlow<List<Location>>(emptyList())
        whenever(mutableGlobalState.activeLiveLocations) doReturn activeLiveLocations
        val set = mapOf("live_location_sharing_ended" to true)
        whenever(chatClient.partialUpdateMessage(messageId = message1.id, set = set)) doReturn message1.asCall()

        sut.onEvent(event = randomConnectedEvent())
        activeLiveLocations.value = listOf(location1)

        sut.stop()
        advanceTimeBy(250)

        verify(chatClient, never()).partialUpdateMessage(messageId = message1.id, set = set)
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
    fun `retryMessages should not fail a message the server already stored`() = runTest(testDispatcher) {
        val message = localRandomMessage()
        val channelClient: ChannelClient = mock()
        val alreadyExists = Error.NetworkError(
            message = "a message with ID ${message.id} already exists",
            serverErrorCode = ChatErrorCode.VALIDATION_ERROR.code,
            statusCode = 400,
        )
        whenever(repositoryFacade.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED)) doReturn listOf(message.id)
        whenever(repositoryFacade.selectMessage(message.id)) doReturn message
        whenever(chatClient.channel(message.cid)) doReturn channelClient
        whenever(channelClient.sendMessage(message)) doReturn TestCall(Result.Failure(alreadyExists))

        val sut = buildSyncManager()
        sut.retryMessages()

        verify(repositoryFacade, never()).insertMessage(
            argThat { message -> message.syncStatus == SyncStatus.FAILED_PERMANENTLY },
        )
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
                Result.Success(listOf(mockedChatEvent)),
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
                TestCall(Result.Success(emptyList()))
            whenever(clientState.isOnline) doReturn true

            val foundChannelId = ChannelId.fromTypeAndId("messaging", "found")!!
            val missingChannelId = ChannelId.fromTypeAndId("messaging", "missing")!!
            val foundChannelState = recoverableChannelState(foundChannelId, createdAt = localDate())
            val missingChannelState = recoverableChannelState(missingChannelId, createdAt = localDate())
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

            verify(foundLogic).updateDataForChannel(foundChannel, foundChannel.messages.size)
            verify(repositoryFacade).storeStateForChannels(listOf(foundChannel))
            verify(missingLogic).watch(userPresence = true)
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
        verify(failedLogic, never()).updateDataForChannel(any(), any(), any(), any(), any(), any())
        verify(loadedLogic).updateDataForChannel(loadedChannel, loadedChannel.messages.size)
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
            whenever(repositoryFacade.selectReactionIdsBySyncStatus(SyncStatus.SYNC_NEEDED)) doAnswer {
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
    fun `on connect, a channel whose first load failed is watched even when the sync filled its channel data`() =
        runTest(testDispatcher) {
            givenReconnectSync()
            val failedChannelId = ChannelId.fromTypeAndId("messaging", "failed")!!
            val failedChannelData = MutableStateFlow(ChannelData(id = failedChannelId.id, type = failedChannelId.type))
            val failedChannelState: ChannelState = mock {
                on(it.recoveryNeeded) doReturn true
                on(it.channelData) doReturn failedChannelData
            }
            whenever(stateRegistry.getActiveChannelStates()) doReturn mapOf(failedChannelId to failedChannelState)
            val activeLogic: ChannelLogic = mock { on(it.cid) doReturn failedChannelId.cid }
            whenever(logicRegistry.getActiveChannelsLogic()) doReturn listOf(activeLogic)
            // A replayed channel event fills the channel data
            whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doAnswer {
                failedChannelData.value = failedChannelData.value.copy(createdAt = Date())
                TestCall(Result.Success(emptyList()))
            }
            val failedLogic: ChannelLogic = mock {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel())
            }
            whenever(logicRegistry.channel(failedChannelId)) doReturn failedLogic

            buildSyncManager(isAutomaticSyncOnReconnectEnabled = true).onEvent(randomConnectedEvent(me = user))

            verify(chatClient).getSyncHistoryInternal(any(), any<String>(), any())
            verify(failedLogic).watch(userPresence = true)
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
        val logics = channelIds.associate { id ->
            id.cid to mock<ChannelLogic> {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel(id = id.id))
            }
        }
        // The value class reaches Mockito unboxed, as its cid.
        whenever(logicRegistry.channel(any<ChannelId>())).thenAnswer { logics.getValue(it.arguments[0] as String) }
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
        val logics = channelIds.associate { id ->
            id.cid to mock<ChannelLogic> {
                onBlocking { it.watch(any(), any()) } doReturn Result.Success(randomChannel(id = id.id))
            }
        }
        // The value class reaches Mockito unboxed, as its cid.
        whenever(logicRegistry.channel(any<ChannelId>())).thenAnswer { logics.getValue(it.arguments[0] as String) }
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

            verify(channelLogic).updateDataForChannel(channel, channel.messages.size)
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
            TestCall(Result.Success(emptyList()))
        whenever(clientState.isOnline) doReturn true
    }

    private fun recoverableChannelState(id: ChannelId, createdAt: Date?): ChannelState = mock {
        on(it.recoveryNeeded) doReturn true
        on(it.channelData) doReturn MutableStateFlow(ChannelData(id = id.id, type = id.type, createdAt = createdAt))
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
            whenever(logicRegistry.channel(any<ChannelId>())) doReturn rewatchedLogic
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
            val channelLogic: ChannelLogic = mock()
            whenever(logicRegistry.channel(any(), any())) doReturn channelLogic
            whenever(logicRegistry.channel(any<ChannelId>())) doReturn channelLogic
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
            verify(channelLogic).updateDataForChannel(channel, channel.messages.size)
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

        val syncedCids = syncManager.performSync(listOf("messaging:1"), watch = true)

        assertEquals(emptySet<String>(), syncedCids)
    }

    @Test
    fun `sync with a last sync date reports the requested channels as synced`() = runTest(testDispatcher) {
        _syncState.value = SyncState(userId = user.id, lastSyncedAt = localDate())
        stubSyncHistory(Result.Success(emptyList()))
        val syncManager = buildSyncManager()

        val syncedCids = syncManager.performSync(listOf("messaging:1", "messaging:2"), watch = true)

        assertEquals(setOf("messaging:1", "messaging:2"), syncedCids)
    }

    @Test
    fun `too many events to sync does not query the channels`() = runTest(testDispatcher) {
        stubSyncHistory(Result.Failure(tooManyEventsError()))
        val syncManager = buildSyncManager()

        val syncedCids = syncManager.performSync(listOf("messaging:1"), watch = true)

        assertEquals(emptySet<String>(), syncedCids)
        verify(chatClient, never()).queryChannelsInternal(any())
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
        whenever(chatClient.getSyncHistoryInternal(any(), any<Date>(), any())) doReturn TestCall(result)
        whenever(chatClient.getSyncHistoryInternal(any(), any<String>(), any())) doReturn TestCall(result)
    }

    /** The arguments of each sync request, whichever last sync date variant it used. */
    private fun syncHistoryCalls(): List<Array<Any?>> = mockingDetails(chatClient).invocations
        .filter { it.method.name == "getSyncHistoryInternal" }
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

    private fun TestScope.localDate() = Date(currentTime)

    private fun TestScope.buildSyncManager(
        isAutomaticSyncOnReconnectEnabled: Boolean = true,
        syncMaxThreshold: TimeDuration = TimeDuration.seconds(5),
        serverClockOffset: ServerClockOffset = ServerClockOffset(localTimeMs = { currentTime }),
    ): SyncManager {
        return SyncManager(
            currentUserId = user.id,
            scope = backgroundScope,
            logicRegistry = logicRegistry,
            stateRegistry = stateRegistry,
            repos = repositoryFacade,
            chatClient = chatClient,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            userPresence = true,
            events = _syncEvents,
            syncState = _syncState,
            isAutomaticSyncOnReconnectEnabled = isAutomaticSyncOnReconnectEnabled,
            syncMaxThreshold = syncMaxThreshold,
            now = { currentTime },
            serverClockOffset = serverClockOffset,
        )
    }
}
