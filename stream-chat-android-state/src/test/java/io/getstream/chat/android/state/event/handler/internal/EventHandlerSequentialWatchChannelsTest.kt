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

package io.getstream.chat.android.state.event.handler.internal

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.models.WatchChannelRequest
import io.getstream.chat.android.client.channel.ChannelClient
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.extensions.cidToTypeAndId
import io.getstream.chat.android.client.internal.state.plugin.QueryChannelsIdentifier
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.query.pagination.AnyChannelPaginationRequest
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.test.randomChannelHiddenEvent
import io.getstream.chat.android.client.test.randomChannelVisibleEvent
import io.getstream.chat.android.client.test.randomNewMessageEvent
import io.getstream.chat.android.client.test.randomNotificationAddedToChannelEvent
import io.getstream.chat.android.client.test.randomNotificationChannelPartialUpdatedEvent
import io.getstream.chat.android.client.test.randomNotificationMessageNewEvent
import io.getstream.chat.android.client.test.randomNotificationRemovedFromChannelEvent
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.state.event.handler.chat.ChatEventHandler
import io.getstream.chat.android.state.event.handler.chat.EventHandlingResult
import io.getstream.chat.android.state.event.handler.chat.factory.ChatEventHandlerFactory
import io.getstream.chat.android.state.plugin.config.MessageBufferConfig
import io.getstream.chat.android.state.plugin.config.MessageLimitConfig
import io.getstream.chat.android.state.plugin.listener.internal.QueryChannelListenerState
import io.getstream.chat.android.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.state.plugin.state.StateRegistry
import io.getstream.chat.android.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.state.plugin.state.querychannels.internal.QueryChannelsMutableState
import io.getstream.chat.android.state.plugin.state.querychannels.internal.toMutableState
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.chat.android.test.asCall
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import io.getstream.result.call.CoroutineCall
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import java.util.Date

/** Watching the channels that events add to the channel lists, with real lists and a fake server. */
internal class EventHandlerSequentialWatchChannelsTest {

    @Test
    fun `an added channel is watched and listed with the data of the server`() = runTest {
        val fixture = Fixture()
        val channel = fixture.givenServerChannel()

        fixture.handle(addedTo(channel))

        assertEquals(mapOf(channel.cid to channel.name), fixture.firstList.listedNames())
        assertEquals(mapOf(channel.cid to channel.name), fixture.secondList.listedNames())
    }

    @Test
    fun `a channel is listed with the data of its event when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel))

        assertEquals(mapOf(channel.cid to eventName(channel)), fixture.firstList.listedNames())
        assertEquals(mapOf(channel.cid to eventName(channel)), fixture.secondList.listedNames())
    }

    @Test
    fun `a channel is listed when its request waits too long for the connection`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = Error.GenericError("Waiting for WS connection was too long.")

        fixture.handle(addedTo(channel))

        assertEquals(mapOf(channel.cid to eventName(channel)), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel is not listed when the server refuses its watch`() = runTest {
        val fixture = Fixture()
        fixture.watchError = REJECTED_ERROR

        fixture.handle(addedTo(visibleChannel()))

        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel is not listed when the server refuses its watch after an earlier one failed for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR
        fixture.handle(addedTo(channel), fixture.currentUserLeft(channel))
        fixture.watchError = REJECTED_ERROR

        fixture.handle(addedTo(channel))

        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel whose watch a plugin refuses is not listed`() = runTest {
        val fixture = Fixture()
        val channel = fixture.givenServerChannel()
        fixture.refusedCids += channel.cid

        fixture.handle(addedTo(channel))

        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `a stub of an unreadable channel is not listed when its watch fails for now`() = runTest {
        val fixture = Fixture()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(visibleChannel().copy(createdAt = Date(0))))

        assertEquals(1, fixture.watchedCids.toSet().size)
        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `the incomplete channel of a partial update is not listed when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.firstList.handleEventsWith { EventHandlingResult.WatchAndAdd(channel.cid) }
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(randomNotificationChannelPartialUpdatedEvent(cid = channel.cid, channel = channel))

        assertEquals(setOf(channel.cid), fixture.watchedCids.toSet())
        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel the user already left is not listed when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel), fixture.currentUserLeft(channel))

        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel the user left is not listed when a later event asks to watch it and it fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel), fixture.currentUserLeft(channel), newMessageIn(channel))

        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel the user left and was added to again is listed when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel), fixture.currentUserLeft(channel), addedTo(channel))

        assertEquals(mapOf(channel.cid to eventName(channel)), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel added and then hidden in one batch is not listed`() = runTest {
        val fixture = Fixture()
        val channel = fixture.givenServerChannel()

        fixture.handle(addedTo(channel), randomChannelHiddenEvent(cid = channel.cid, channel = channel))

        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `a stored channel is listed with the data of its event when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.givenStored(channel.copy(name = "stored name"))
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel))

        assertEquals(mapOf(channel.cid to eventName(channel)), fixture.firstList.listedNames())
        assertEquals(mapOf(channel.cid to eventName(channel)), fixture.secondList.listedNames())
    }

    @Test
    fun `a stored channel keeps the membership when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val membership = randomMember(user = fixture.currentUser)
        val channel = visibleChannel()
        fixture.givenStored(channel.copy(membership = membership))
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel))

        assertEquals(membership.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `a stored channel the user is added to again gets the new membership when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val member = randomMember(user = fixture.currentUser)
        val channel = visibleChannel()
        fixture.givenStored(channel)
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel, member))

        assertEquals(member.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `a new message keeps the membership of an added channel when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val member = randomMember(user = fixture.currentUser)
        val channel = visibleChannel().copy(members = emptyList())
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel, member), newMessageIn(channel.copy(name = "newest name")))

        assertEquals(mapOf(channel.cid to "newest name"), fixture.firstList.listedNames())
        assertEquals(member.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `a loaded channel keeps its membership when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val membership = randomMember(user = fixture.currentUser)
        val channel = visibleChannel()
        fixture.givenStored(channel.copy(membership = membership))
        fixture.givenLoaded(channel.copy(membership = membership))
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel))

        assertEquals(membership.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `a loaded channel the user is added to again gets the new membership when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val member = randomMember(user = fixture.currentUser)
        val channel = visibleChannel()
        fixture.givenStored(channel)
        fixture.givenLoaded(channel)
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel, member))

        assertEquals(member.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `a hidden channel shown again is added to a grouped list when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.givenStored(channel.copy(hidden = true))
        fixture.givenLoaded(channel)
        fixture.stateRegistry.mutableChannel(channel.type, channel.id).setHidden(true)
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(randomChannelVisibleEvent(cid = channel.cid, channel = channel))

        assertEquals(setOf(channel.cid), fixture.groupedList.listedNames().keys)
    }

    @Test
    fun `a hidden channel the user is added to again is not added to a grouped list when its watch fails for now`() =
        runTest {
            val fixture = Fixture()
            val channel = visibleChannel()
            fixture.givenStored(channel.copy(hidden = true))
            fixture.watchError = RATE_LIMIT_ERROR

            fixture.handle(addedTo(channel))

            assertEquals(emptyMap<String, String>(), fixture.groupedList.listedNames())
            assertEquals(setOf(channel.cid), fixture.firstList.listedNames().keys)
        }

    @Test
    fun `a hidden channel shown and then added is added to a grouped list when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.givenStored(channel.copy(hidden = true))
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(randomChannelVisibleEvent(cid = channel.cid, channel = channel), addedTo(channel))

        assertEquals(setOf(channel.cid), fixture.groupedList.listedNames().keys)
    }

    @Test
    fun `a blocked channel listed after a failed watch stays hidden when a message arrives`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel().copy(extraData = emptyMap())
        fixture.givenStored(channel.copy(hidden = true, extraData = mapOf("blocked" to true)))
        fixture.watchError = RATE_LIMIT_ERROR
        fixture.handle(addedTo(channel))

        fixture.handle(
            randomNewMessageEvent(
                cid = channel.cid,
                channelType = channel.type,
                channelId = channel.id,
                message = randomMessage(
                    cid = channel.cid,
                    type = "regular",
                    parentId = null,
                    shadowed = false,
                    extraData = emptyMap(),
                ),
            ),
        )

        assertEquals(true, fixture.stateRegistry.channel(channel.type, channel.id).hidden.value)
    }

    @Test
    fun `a message does not add a hidden blocked channel to a grouped list when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel().copy(extraData = emptyMap())
        fixture.givenStored(channel.copy(hidden = true, extraData = mapOf("blocked" to true)))
        // A loaded channel may not know that it is hidden.
        fixture.givenLoaded(channel)
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(newMessageIn(channel))

        assertEquals(emptyMap<String, String>(), fixture.groupedList.listedNames())
    }

    @Test
    fun `a new message adds its channel to a grouped list when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(newMessageIn(channel))

        assertEquals(setOf(channel.cid), fixture.groupedList.listedNames().keys)
    }

    @Test
    fun `a message that shows no hidden channel adds none to a grouped list when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(newMessageIn(channel, type = "system"))

        assertEquals(emptyMap<String, String>(), fixture.groupedList.listedNames())
        assertEquals(setOf(channel.cid), fixture.firstList.listedNames().keys)
    }

    @Test
    fun `a listed channel the user left is not listed again by a later message when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR
        fixture.handle(addedTo(channel))

        fixture.handle(fixture.currentUserLeft(channel), newMessageIn(channel))

        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `a new message after a partial update lists its channel when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.firstList.handleEventsWith { EventHandlingResult.WatchAndAdd(channel.cid) }
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(
            randomNotificationChannelPartialUpdatedEvent(cid = channel.cid, channel = channel),
            newMessageIn(channel),
        )

        assertEquals(setOf(channel.cid), fixture.firstList.listedNames().keys)
    }

    @Test
    fun `a loaded channel is not listed from a partial update when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.givenLoaded(channel.copy(hidden = true))
        fixture.groupedList.handleEventsWith { EventHandlingResult.WatchAndAdd(channel.cid) }
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(randomNotificationChannelPartialUpdatedEvent(cid = channel.cid, channel = channel))

        assertEquals(emptyMap<String, String>(), fixture.groupedList.listedNames())
    }

    @Test
    fun `an added channel is listed when a partial update follows it and its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.firstList.handleEventsWith { EventHandlingResult.WatchAndAdd(channel.cid) }
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(
            addedTo(channel),
            randomNotificationChannelPartialUpdatedEvent(cid = channel.cid, channel = channel),
        )

        assertEquals(mapOf(channel.cid to eventName(channel)), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel listed after a failed watch is marked for recovery`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(addedTo(channel))

        assertEquals(setOf(channel.cid), fixture.firstList.listedNames().keys)
        assertEquals(true, fixture.stateRegistry.channel(channel.type, channel.id).recoveryNeeded)
    }

    @Test
    fun `no channel is listed when the handler stops during the request`() = runTest {
        val fixture = Fixture()
        val channel = visibleChannel()
        fixture.requestGate = CompletableDeferred()
        fixture.watchError = RATE_LIMIT_ERROR

        val handling = launch { fixture.handle(addedTo(channel)) }
        advanceUntilIdle()
        fixture.eventHandler.stopListening()
        fixture.requestGate.complete(Unit)
        handling.join()

        assertEquals(setOf(channel.cid), fixture.watchedCids.toSet())
        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    private fun QueryChannelsMutableState.handleEventsWith(result: () -> EventHandlingResult) {
        chatEventHandlerFactory = object : ChatEventHandlerFactory(clientState = mock()) {
            override fun chatEventHandler(channels: StateFlow<Map<String, Channel>?>) =
                ChatEventHandler { _, _, _ -> result() }
        }
    }

    private fun QueryChannelsMutableState.listedMembershipOf(channel: Channel): Member? =
        rawChannels.orEmpty().getValue(channel.cid).membership

    private fun QueryChannelsMutableState.listedNames(): Map<String, String> =
        rawChannels.orEmpty().mapValues { (_, channel) -> channel.name }

    private fun newMessageIn(channel: Channel, type: String = "regular"): ChatEvent =
        randomNotificationMessageNewEvent(
            cid = channel.cid,
            channel = channel,
            message = randomMessage(cid = channel.cid, type = type, shadowed = false, extraData = emptyMap()),
        )

    private fun addedTo(channel: Channel, member: Member = randomMember()): ChatEvent =
        randomNotificationAddedToChannelEvent(
            member = member,
            cid = channel.cid,
            channelType = channel.type,
            channelId = channel.id,
            channel = channel.copy(name = eventName(channel)),
        )

    /** Differs from the name on the server, to tell where a listed channel comes from. */
    private fun eventName(channel: Channel): String = "event ${channel.name}"

    private class Fixture {
        val currentUser = randomUser()
        private val userFlow = MutableStateFlow<User?>(currentUser)
        private val clientState: ClientState = mock { on { user } doReturn userFlow }
        private val repos: RepositoryFacade = mock<RepositoryFacade>().stub {
            onBlocking { selectChannels(any()) } doReturn emptyList()
            onBlocking { selectChannels(any(), any<AnyChannelPaginationRequest>()) } doReturn emptyList()
        }
        private val mutableGlobalState = MutableGlobalState(currentUser.id)
        private val serverChannels = mutableMapOf<String, Channel>()

        /** The cid of each request. */
        val watchedCids = mutableListOf<String>()

        /** Channels a plugin refuses to watch, before any request. */
        val refusedCids = mutableSetOf<String>()
        var watchError: Error? = null

        /** Completed to let the requests answer. */
        var requestGate = CompletableDeferred(Unit)

        private val client: ChatClient = mock {
            on { channel(any()) } doAnswer { invocation ->
                val cid = invocation.getArgument<String>(0)
                mock<ChannelClient> { on { watch() } doAnswer { watchCall(cid) } }
            }
        }

        val stateRegistry = StateRegistry(
            userStateFlow = userFlow,
            latestUsers = MutableStateFlow(mapOf(currentUser.id to currentUser)),
            activeLiveLocations = MutableStateFlow(emptyList<Location>()),
            job = Job(),
            now = { 0L },
            scope = testCoroutines.scope,
            messageLimitConfig = MessageLimitConfig(),
        )
        private val logicRegistry = LogicRegistry(
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            userPresence = false,
            repos = repos,
            client = client,
            coroutineScope = testCoroutines.scope,
            now = { 0L },
        )
        val firstList = givenList(standardList("messaging"))
        val secondList = givenList(standardList("team"))
        val groupedList = givenList(QueryChannelsIdentifier.Grouped("all"))
        val eventHandler = EventHandlerSequential(
            currentUserId = currentUser.id,
            subscribeForEvents = { EventHandlerSequential.EMPTY_DISPOSABLE },
            logicRegistry = logicRegistry,
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            repos = repos,
            sideEffect = {},
            syncedEvents = emptyFlow(),
            bufferConfig = MessageBufferConfig(),
            scope = testCoroutines.scope,
        )

        /** A watch as the real client runs it, with the state updated before and after the request. */
        private fun watchCall(cid: String): Call<Channel> {
            if (cid in refusedCids) return Error.GenericError("Refused by a plugin").asCall()
            val listener = QueryChannelListenerState(logicRegistry, mutableGlobalState)
            val (type, id) = cid.cidToTypeAndId()
            val request = WatchChannelRequest()
            return CoroutineCall(testCoroutines.scope) {
                listener.onQueryChannelRequest(type, id, request)
                watchedCids += cid
                requestGate.await()
                val result = watchError?.let { Result.Failure(it) } ?: Result.Success(serverChannels.getValue(cid))
                listener.onQueryChannelResult(result, type, id, request)
                result
            }
        }

        private fun standardList(type: String) =
            QueryChannelsIdentifier.Standard(Filters.eq("type", type), QuerySortByField())

        private fun givenList(identifier: QueryChannelsIdentifier): QueryChannelsMutableState {
            logicRegistry.queryChannels(identifier)
            return stateRegistry.queryChannels(identifier).toMutableState().apply {
                // A grouped list keeps the handler that the registry gives it.
                if (identifier !is QueryChannelsIdentifier.Grouped) {
                    chatEventHandlerFactory = ChatEventHandlerFactory(clientState)
                }
                setChannels(emptyMap())
            }
        }

        fun givenServerChannel(): Channel = visibleChannel().also { serverChannels[it.cid] = it }

        fun currentUserLeft(channel: Channel): ChatEvent = randomNotificationRemovedFromChannelEvent(
            cid = channel.cid,
            channel = channel,
            member = randomMember(user = currentUser),
        )

        fun givenLoaded(channel: Channel) {
            logicRegistry.channel(channel.type, channel.id).updateDataForChannel(channel, messageLimit = 0)
        }

        fun givenStored(channel: Channel) {
            repos.stub {
                onBlocking { selectChannel(channel.cid) } doReturn channel
                onBlocking { selectChannels(eq(listOf(channel.cid))) } doReturn listOf(channel)
                onBlocking { selectChannels(eq(listOf(channel.cid)), any<AnyChannelPaginationRequest>()) } doReturn
                    listOf(channel)
            }
        }

        suspend fun handle(vararg events: ChatEvent) = eventHandler.handleEvents(*events)
    }

    companion object {
        private val RATE_LIMIT_ERROR = Error.NetworkError("Too many requests", serverErrorCode = 9, statusCode = 429)
        private val REJECTED_ERROR = Error.NetworkError("Not allowed", serverErrorCode = 17, statusCode = 403)

        private fun visibleChannel(): Channel = randomChannel(
            type = "messaging",
            // As in events, which leave out the user's own state.
            hidden = null,
            hiddenMessagesBefore = null,
            createdAt = Date(1_000),
            membership = null,
        )

        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }
}
