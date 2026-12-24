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

package io.getstream.chat.android.client.internal.state.event.handler.internal

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.MessageBufferConfig
import io.getstream.chat.android.client.api.MessageLimitConfig
import io.getstream.chat.android.client.api.event.ChatEventHandler
import io.getstream.chat.android.client.api.event.ChatEventHandlerFactory
import io.getstream.chat.android.client.api.event.EventHandlingResult
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryChannelsResult
import io.getstream.chat.android.client.api.models.WatchChannelRequest
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.emptyRepositoryFacade
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.CidEvent
import io.getstream.chat.android.client.extensions.cidToTypeAndId
import io.getstream.chat.android.client.internal.state.plugin.QueryChannelsIdentifier
import io.getstream.chat.android.client.internal.state.plugin.listener.internal.QueryChannelListenerState
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.ChannelsWatcher
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.internal.TypingStore
import io.getstream.chat.android.client.internal.state.plugin.state.querychannels.internal.QueryChannelsMutableState
import io.getstream.chat.android.client.internal.state.plugin.state.querychannels.internal.toMutableState
import io.getstream.chat.android.client.keepCurrentUserStateIn
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.query.QueryChannelsSpec
import io.getstream.chat.android.client.query.pagination.AnyChannelPaginationRequest
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.test.randomChannelHiddenEvent
import io.getstream.chat.android.client.test.randomChannelUpdatedEvent
import io.getstream.chat.android.client.test.randomNotificationAddedToChannelEvent
import io.getstream.chat.android.client.test.randomNotificationChannelPartialUpdatedEvent
import io.getstream.chat.android.client.test.randomNotificationMessageNewEvent
import io.getstream.chat.android.client.test.randomNotificationRemovedFromChannelEvent
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.InFilterObject
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomConfig
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

/**
 * Watching the channels that events add to the channel lists, with real lists and a fake server that records requests.
 */
internal class EventHandlerSequentialWatchChannelsTest {

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `channels added in one batch are watched with a few requests and listed`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy)
        val channels = fixture.givenServerChannels(count = 70)

        fixture.handle(channels.map(::addedTo))

        assertEquals(emptyList<String>(), fixture.watchedCids)
        assertEquals(listOf(30, 30, 10), fixture.queriedCids.map { it.size })
        assertEquals(channels.serverNames(), fixture.firstList.listedNames())
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `a channel added to several lists is requested once`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy)
        val channels = fixture.givenServerChannels(count = 5)

        fixture.handle(channels.map(::addedTo))

        assertEquals(channels.map { it.cid }, fixture.queriedCids.flatten())
        assertEquals(channels.serverNames(), fixture.firstList.listedNames())
        assertEquals(channels.serverNames(), fixture.secondList.listedNames())
    }

    @Test
    fun `a single added channel is watched on its own`() = runTest {
        val fixture = Fixture()
        val channel = fixture.givenServerChannels(count = 1).single()

        fixture.handle(listOf(addedTo(channel)))

        assertEquals(listOf(channel.cid), fixture.watchedCids)
        assertEquals(emptyList<List<String>>(), fixture.queriedCids)
        assertEquals(listOf(channel).serverNames(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel added and then hidden in one batch is not watched or listed`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        val hidden = channels.first()

        fixture.handle(channels.map(::addedTo) + randomChannelHiddenEvent(cid = hidden.cid, channel = hidden))

        assertEquals(channels.cids() - hidden.cid, fixture.queriedCids.flatten().toSet())
        assertEquals(channels.serverNames() - hidden.cid, fixture.firstList.listedNames())
    }

    @Test
    fun `a channel hidden and then added again in one batch is listed`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        val hidden = randomChannelHiddenEvent(cid = channels.first().cid, channel = channels.first())

        fixture.handle(listOf<ChatEvent>(hidden) + channels.map(::addedTo))

        assertEquals(channels.serverNames(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel the user already left is not listed when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        val left = channels.first()
        val removal = randomNotificationRemovedFromChannelEvent(
            cid = left.cid,
            channel = left,
            member = randomMember(user = fixture.currentUser),
        )
        fixture.queryError = RATE_LIMIT_ERROR
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(channels.map(::addedTo) + removal)

        assertEquals(channels.eventNames() - left.cid, fixture.firstList.listedNames())
    }

    @Test
    fun `a channel the user left is not listed when a later event asks to watch it and it fails for now`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        val left = channels.first()
        val message = randomNotificationMessageNewEvent(cid = left.cid, channel = left)
        fixture.queryError = RATE_LIMIT_ERROR
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(channels.map(::addedTo) + fixture.currentUserLeft(left) + message)

        assertEquals(listOf(left.cid), fixture.watchedCids)
        assertEquals(channels.eventNames() - left.cid, fixture.firstList.listedNames())
    }

    @Test
    fun `a channel the user left and was added to again is listed when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        fixture.queryError = RATE_LIMIT_ERROR

        fixture.handle(
            channels.map(::addedTo) + fixture.currentUserLeft(channels.first()) + addedTo(channels.first()),
        )

        assertEquals(emptyList<String>(), fixture.watchedCids)
        assertEquals(channels.eventNames(), fixture.firstList.listedNames())
    }

    @ParameterizedTest(name = "channels: {0}")
    @ValueSource(ints = [1, 2])
    fun `a channel whose watch a plugin refuses is not listed`(count: Int) = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count)
        fixture.refusedCids += channels.first().cid

        fixture.handle(channels.map(::addedTo))

        assertEquals(channels.drop(1).serverNames(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel is listed when its request waits too long for the connection`() = runTest {
        val fixture = Fixture()
        val channel = randomChannel(type = "messaging", hidden = false)
        fixture.watchError = Error.GenericError("Waiting for WS connection was too long.")

        fixture.handle(listOf(addedTo(channel)))

        assertEquals(listOf(channel).eventNames(), fixture.firstList.listedNames())
    }

    @Test
    fun `channels listed after a failed batch request are stored with one write for each list`() = runTest {
        val fixture = Fixture()
        fixture.queryError = RATE_LIMIT_ERROR

        fixture.handle(fixture.givenServerChannels(count = 5).map(::addedTo))

        val storedLists = argumentCaptor<QueryChannelsSpec>()
        verify(fixture.repos, times(2)).insertQueryChannels(storedLists.capture())
        assertEquals(
            setOf(fixture.firstList.filter, fixture.secondList.filter),
            storedLists.allValues.mapTo(mutableSetOf()) { it.filter },
        )
    }

    @Test
    fun `a channel the query leaves out is watched on its own`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        val leftOut = channels.last()
        fixture.cidsLeftOutOfQueries += leftOut.cid

        fixture.handle(channels.map(::addedTo))

        assertEquals(listOf(leftOut.cid), fixture.watchedCids)
        assertEquals(channels.serverNames(), fixture.firstList.listedNames())
    }

    @Test
    fun `channels are listed from their events when the batch request hits the rate limit`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        fixture.queryError = RATE_LIMIT_ERROR

        fixture.handle(channels.map(::addedTo))

        assertEquals(emptyList<String>(), fixture.watchedCids)
        assertEquals(channels.eventNames(), fixture.firstList.listedNames())
    }

    @Test
    fun `channels are watched on their own when the server rejects the batch request`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        fixture.queryError = REJECTED_ERROR

        fixture.handle(channels.map(::addedTo))

        assertEquals(channels.map { it.cid }, fixture.watchedCids)
        assertEquals(channels.serverNames(), fixture.firstList.listedNames())
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `a channel is listed with the data of its event when its watch fails for now`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy)
        val channel = randomChannel(type = "messaging", hidden = false)
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(listOf(addedTo(channel)))

        assertEquals(listOf(channel).eventNames(), fixture.firstList.listedNames())
    }

    @Test
    fun `a channel is not listed when the server refuses its watch`() = runTest {
        val fixture = Fixture()
        fixture.watchError = REJECTED_ERROR

        fixture.handle(listOf(addedTo(randomChannel(type = "messaging", hidden = false))))

        assertEquals(1, fixture.watchedCids.size)
        assertEquals(emptySet<String>(), fixture.firstList.rawChannels.orEmpty().keys)
    }

    @Test
    fun `a stub of an unreadable channel is not listed when its watch fails for now`() = runTest {
        val fixture = Fixture()
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(listOf(addedTo(randomChannel(type = "messaging", hidden = false, createdAt = Date(0)))))

        assertEquals(1, fixture.watchedCids.size)
        assertEquals(emptySet<String>(), fixture.firstList.rawChannels.orEmpty().keys)
    }

    @Test
    fun `the incomplete channel of a partial update is not listed when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val channel = randomChannel(type = "messaging", hidden = false)
        fixture.firstList.handleEventsWith { EventHandlingResult.WatchAndAdd(channel.cid) }
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(listOf(randomNotificationChannelPartialUpdatedEvent(cid = channel.cid, channel = channel)))

        assertEquals(listOf(channel.cid), fixture.watchedCids)
        assertEquals(emptySet<String>(), fixture.firstList.rawChannels.orEmpty().keys)
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `channels watched together keep the unread count of this device`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy, isLocalUnreadCountEnabled = true)
        val channels = fixture.givenServerChannels(count = 2, config = randomConfig(readEventsEnabled = false))
        val read = randomChannelUserRead(user = fixture.currentUser, unreadMessages = 5)
        channels.forEach { fixture.givenStored(it.copy(read = listOf(read))) }

        fixture.handle(channels.map(::addedTo))

        val listed = fixture.firstList.rawChannels.orEmpty().values
        assertEquals(listOf(5, 5), listed.map { channel -> channel.read.single().unreadMessages })
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `a stored channel is listed with the data of its event when its watch fails for now`(
        legacy: Boolean,
    ) = runTest {
        val fixture = Fixture(legacy)
        val channel = randomChannel(type = "messaging", hidden = false)
        fixture.givenStored(channel.copy(name = "stored name"))
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(listOf(addedTo(channel)))

        assertEquals(listOf(channel).eventNames(), fixture.firstList.listedNames())
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `channels of a failed batch request are left for the recovery to watch`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy)
        val channels = fixture.givenServerChannels(count = 2)
        fixture.queryError = RATE_LIMIT_ERROR

        fixture.handle(channels.map(::addedTo))

        val states = channels.map { fixture.stateRegistry.activeChannel(it.type, it.id) }
        assertEquals(listOf(true, true), states.map { it?.recoveryNeeded })
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `channels watched after a failed batch request are not left for the recovery`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy)
        val channels = fixture.givenServerChannels(count = 2)
        fixture.queryError = RATE_LIMIT_ERROR
        fixture.failedQueries = 1

        fixture.handle(channels.map(::addedTo))
        fixture.handle(channels.map(::addedTo))

        val states = channels.map { fixture.stateRegistry.activeChannel(it.type, it.id) }
        assertEquals(listOf(false, false), states.map { it?.recoveryNeeded })
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `a channel whose messages failed to load is left for the recovery after a watch`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy)
        val channels = fixture.givenServerChannels(count = 2)
        fixture.givenFailedMessages(channels.first())

        fixture.handle(channels.map(::addedTo))

        val states = channels.map { fixture.stateRegistry.activeChannel(it.type, it.id) }
        assertEquals(listOf(true, false), states.map { it?.recoveryNeeded })
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `a channel whose messages the server refused is not left for the recovery after a watch`(
        legacy: Boolean,
    ) = runTest {
        val fixture = Fixture(legacy)
        val channels = fixture.givenServerChannels(count = 2)
        fixture.givenFailedMessages(channels.first(), RATE_LIMIT_ERROR)
        fixture.givenFailedMessages(channels.first(), REJECTED_ERROR)

        fixture.handle(channels.map(::addedTo))

        val states = channels.map { fixture.stateRegistry.activeChannel(it.type, it.id) }
        assertEquals(listOf(false, false), states.map { it?.recoveryNeeded })
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `a stored channel keeps the membership when its watch fails for now`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy)
        val membership = randomMember(user = fixture.currentUser)
        val channel = randomChannel(type = "messaging", hidden = false, membership = null)
        fixture.givenStored(channel.copy(membership = membership))
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(listOf(addedTo(channel)))

        assertEquals(membership.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `a stored channel the user is added to again gets the new membership when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val member = randomMember(user = fixture.currentUser)
        val channel = randomChannel(type = "messaging", hidden = false, membership = null)
        fixture.givenStored(channel)
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(listOf(addedTo(channel, member)))

        assertEquals(member.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `a new channel has the current user as its membership when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val member = randomMember(user = fixture.currentUser)
        val channel = randomChannel(type = "messaging", hidden = false, membership = null)
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(listOf(addedTo(channel, member)))

        assertEquals(member.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `a new message keeps the membership of an added channel when its watch fails for now`() = runTest {
        val fixture = Fixture()
        val member = randomMember(user = fixture.currentUser)
        val channel = randomChannel(type = "messaging", hidden = false, membership = null, members = emptyList())
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(
            listOf(
                addedTo(channel, member),
                randomNotificationMessageNewEvent(cid = channel.cid, channel = channel),
            ),
        )

        assertEquals(member.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @Test
    fun `channels of partial updates are watched together`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 3)
        val updates = channels.map { randomNotificationChannelPartialUpdatedEvent(cid = it.cid, channel = it) }
        fixture.firstList.chatEventHandlerFactory = object : ChatEventHandlerFactory(clientState = mock()) {
            override fun chatEventHandler(channels: StateFlow<Map<String, Channel>?>) =
                ChatEventHandler { event, _, _ -> EventHandlingResult.WatchAndAdd((event as CidEvent).cid) }
        }

        fixture.handle(updates)

        assertEquals(listOf(channels.map { it.cid }), fixture.queriedCids)
        assertEquals(emptyList<String>(), fixture.watchedCids)
        assertEquals(channels.serverNames(), fixture.firstList.listedNames())
    }

    @Test
    fun `a failed batch request does not affect the channels of another one`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 32)
        fixture.queryError = RATE_LIMIT_ERROR
        fixture.failedQueries = 1

        fixture.handle(channels.map(::addedTo))

        val expected = channels.take(30).eventNames() + channels.drop(30).serverNames()
        assertEquals(expected, fixture.firstList.listedNames())
    }

    @Test
    fun `channels the user may not have access to are not in the batch request`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 4)
        val left = channels[0]
        val stub = channels[1]
        val removal = randomNotificationRemovedFromChannelEvent(
            cid = left.cid,
            channel = left,
            member = randomMember(user = fixture.currentUser),
        )

        fixture.handle(
            listOf(addedTo(left), addedTo(stub.copy(createdAt = Date(0)))) + channels.drop(2).map(::addedTo) + removal,
        )

        assertEquals(listOf(channels.drop(2).map { it.cid }), fixture.queriedCids)
        assertEquals(listOf(left.cid, stub.cid), fixture.watchedCids)
    }

    @Test
    fun `a list with a failing event handler does not keep the others from being updated`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 2)
        fixture.firstList.handleEventsWith { error("Failing handler") }

        fixture.handle(channels.map(::addedTo))

        assertEquals(channels.serverNames(), fixture.secondList.listedNames())
    }

    @Test
    fun `a malformed cid does not keep the other channels from being listed`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 2)
        fixture.firstList.handleEventsWith { EventHandlingResult.WatchAndAdd("malformed") }

        fixture.handle(channels.map(::addedTo))

        assertEquals(channels.serverNames(), fixture.secondList.listedNames())
    }

    @Test
    fun `a list with nothing to watch is refreshed without waiting for other lists`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 2)
        val listed = randomChannel(type = "messaging", hidden = false)
        fixture.givenLoaded(listed)
        fixture.secondList.setChannels(mapOf(listed.cid to listed))
        fixture.secondList.setCids(setOf(listed.cid))
        fixture.secondList.handleEventsWith { EventHandlingResult.Skip }
        fixture.requestGate = CompletableDeferred()
        val update = randomChannelUpdatedEvent(cid = listed.cid, channel = listed.copy(name = "new name"))

        val handling = launch { fixture.handle(channels.map(::addedTo) + update) }
        advanceUntilIdle()

        val namesDuringTheRequest = fixture.secondList.listedNames()
        fixture.requestGate.complete(Unit)
        handling.join()

        assertEquals(1, fixture.queriedCids.size)
        assertEquals(mapOf(listed.cid to "new name"), namesDuringTheRequest)
    }

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `a loaded channel keeps its data when its watch fails for now`(legacy: Boolean) = runTest {
        val fixture = Fixture(legacy)
        val membership = randomMember(user = fixture.currentUser)
        val channel = randomChannel(type = "messaging", hidden = false, membership = null)
        fixture.givenLoaded(channel.copy(membership = membership))
        fixture.watchError = RATE_LIMIT_ERROR

        fixture.handle(listOf(addedTo(channel)))

        assertEquals(membership.getUserId(), fixture.firstList.listedMembershipOf(channel)?.getUserId())
    }

    @ParameterizedTest(name = "channels: {0}")
    @ValueSource(ints = [1, 2])
    fun `no channel is listed when the handler stops during the request`(count: Int) = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count)
        fixture.requestGate = CompletableDeferred()

        val handling = launch { fixture.handle(channels.map(::addedTo)) }
        advanceUntilIdle()
        handling.cancel()
        fixture.requestGate.complete(Unit)
        handling.join()

        assertEquals(1, fixture.queriedCids.size + fixture.watchedCids.size)
        assertEquals(emptyMap<String, String>(), fixture.firstList.listedNames())
    }

    @Test
    fun `channels watched together keep the messages only this device has`() = runTest {
        val fixture = Fixture()
        val channels = fixture.givenServerChannels(count = 2)
        val unsent = randomMessage(
            cid = channels.first().cid,
            parentId = null,
            type = "regular",
            createdAt = Date(),
            deletedAt = null,
            shadowed = false,
            syncStatus = SyncStatus.SYNC_NEEDED,
        )
        fixture.givenStored(channels.first())
        whenever(fixture.repos.selectLocalOnlyMessagesForChannel(channels.first().cid)) doReturn listOf(unsent)

        fixture.handle(channels.map(::addedTo))

        val listed = fixture.firstList.rawChannels.orEmpty().getValue(channels.first().cid)
        assertTrue(listed.messages.any { it.id == unsent.id })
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

    private fun addedTo(channel: Channel): ChatEvent = addedTo(channel, member = randomMember())

    private fun addedTo(channel: Channel, member: Member): ChatEvent =
        randomNotificationAddedToChannelEvent(
            member = member,
            cid = channel.cid,
            channelType = channel.type,
            channelId = channel.id,
            channel = channel.copy(name = eventName(channel)),
        )

    /** Differs from the name on the server, to tell where a listed channel comes from. */
    private fun eventName(channel: Channel): String = "event ${channel.name}"

    private fun List<Channel>.cids(): Set<String> = mapTo(mutableSetOf()) { it.cid }

    private fun List<Channel>.serverNames(): Map<String, String> = associate { it.cid to it.name }

    private fun List<Channel>.eventNames(): Map<String, String> = associate { it.cid to eventName(it) }

    private class Fixture(legacyChannelState: Boolean = false, isLocalUnreadCountEnabled: Boolean = false) {
        val currentUser = randomUser()
        private val userFlow = MutableStateFlow<User?>(currentUser)
        private val clientState: ClientState = mock { on { user } doReturn userFlow }
        val repos: RepositoryFacade = emptyRepositoryFacade().stub {
            onBlocking { selectLocalOnlyMessagesForChannel(any()) } doReturn emptyList()
            onBlocking { selectChannels(any(), any<AnyChannelPaginationRequest>()) } doReturn emptyList()
        }
        private val mutableGlobalState = MutableGlobalState(currentUser.id).also(repos::keepCurrentUserStateIn)

        val serverChannels = mutableMapOf<String, Channel>()

        /** The cids of each `queryChannels` request. */
        val queriedCids = mutableListOf<List<String>>()

        /** The cids requested one by one. */
        val watchedCids = mutableListOf<String>()

        /** Channels a query leaves out and a watch returns, such as hidden ones. */
        val cidsLeftOutOfQueries = mutableSetOf<String>()

        /** Channels a plugin refuses to watch, before any request. */
        val refusedCids = mutableSetOf<String>()
        var queryError: Error? = null

        /** How many `queryChannels` requests fail with [queryError], the first ones. */
        var failedQueries = Int.MAX_VALUE
        var watchError: Error? = null

        /** Completed to let the requests answer. */
        var requestGate = CompletableDeferred(Unit)

        private val client: ChatClient = mock {
            on { queryChannelsInternal(any()) } doAnswer { invocation ->
                val request = invocation.getArgument<QueryChannelsRequest>(0)
                val cids = (request.filter as InFilterObject).values.map { it as String }
                queriedCids += cids
                val error = queryError.takeIf { queriedCids.size <= failedQueries }
                assertEquals(cids.size, request.limit)
                val found = (cids - cidsLeftOutOfQueries).mapNotNull(serverChannels::get)
                CoroutineCall(testCoroutines.scope) {
                    requestGate.await()
                    error?.let { Result.Failure(it) }
                        ?: Result.Success(QueryChannelsResult(found, predefinedFilter = null))
                }
            }
            on { watchChannel(any(), any(), any()) } doAnswer { invocation ->
                watchCall("${invocation.getArgument<String>(0)}:${invocation.getArgument<String>(1)}") {
                    invocation.getArgument<suspend () -> Result<Channel>?>(2).invoke()
                }
            }
        }

        /** A watch as the real client runs it, with the state updated before and after the request. */
        private fun watchCall(cid: String, load: suspend () -> Result<Channel>?): Call<Channel> {
            val listener = QueryChannelListenerState(logicRegistry)
            val (type, id) = cid.cidToTypeAndId()
            val request = WatchChannelRequest()
            if (cid in refusedCids) return Error.GenericError("Refused by a plugin").asCall()
            return CoroutineCall(testCoroutines.scope) {
                listener.onQueryChannelRequest(type, id, request)
                val result = load() ?: requestAlone(cid)
                listener.onQueryChannelResult(result, type, id, request)
                result
            }
        }

        private suspend fun requestAlone(cid: String): Result<Channel> {
            watchedCids += cid
            requestGate.await()
            return watchError?.let { Result.Failure(it) } ?: Result.Success(serverChannels.getValue(cid))
        }

        val stateRegistry = StateRegistry(
            userStateFlow = userFlow,
            latestUsers = MutableStateFlow(mapOf(currentUser.id to currentUser)),
            activeLiveLocations = MutableStateFlow(emptyList<Location>()),
            job = Job(),
            now = { 0L },
            scope = testCoroutines.scope,
            messageLimitConfig = MessageLimitConfig(),
            useLegacyChannelState = legacyChannelState,
            isLocalUnreadCountEnabled = isLocalUnreadCountEnabled,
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
            useLegacyChannelLogic = legacyChannelState,
            isLocalUnreadCountEnabled = isLocalUnreadCountEnabled,
        )
        val firstList = givenList("messaging")
        val secondList = givenList("team")
        private val eventHandler = EventHandlerSequential(
            currentUserId = currentUser.id,
            subscribeForEvents = { EventHandlerSequential.EMPTY_DISPOSABLE },
            logicRegistry = logicRegistry,
            channelsWatcher = ChannelsWatcher(client),
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            repos = repos,
            sideEffect = {},
            syncedEvents = emptyFlow(),
            bufferConfig = MessageBufferConfig(),
            isLocalUnreadCountEnabled = isLocalUnreadCountEnabled,
            scope = testCoroutines.scope,
            typingStore = TypingStore(testCoroutines.scope),
        )

        private fun givenList(type: String): QueryChannelsMutableState {
            val identifier = QueryChannelsIdentifier.Standard(Filters.eq("type", type), QuerySortByField())
            logicRegistry.queryChannels(identifier)
            return stateRegistry.queryChannels(identifier).toMutableState().apply {
                chatEventHandlerFactory = ChatEventHandlerFactory(clientState)
                setChannels(emptyMap())
            }
        }

        /** A user opened the channel, and the request for its messages failed with [error]. */
        suspend fun givenFailedMessages(channel: Channel, error: Error = RATE_LIMIT_ERROR) {
            val request = WatchChannelRequest().withMessages(30)
            QueryChannelListenerState(logicRegistry).run {
                onQueryChannelRequest(channel.type, channel.id, request)
                onQueryChannelResult(Result.Failure(error), channel.type, channel.id, request)
            }
        }

        fun givenServerChannels(count: Int, config: Config = randomConfig()): List<Channel> =
            List(count) { index ->
                randomChannel(
                    type = "messaging",
                    id = "added-$index",
                    hidden = false,
                    hiddenMessagesBefore = null,
                    config = config,
                )
            }.onEach { serverChannels[it.cid] = it }

        fun currentUserLeft(channel: Channel): ChatEvent = randomNotificationRemovedFromChannelEvent(
            cid = channel.cid,
            channel = channel,
            member = randomMember(user = currentUser),
        )

        suspend fun givenLoaded(channel: Channel) {
            logicRegistry.channel(channel.type, channel.id).updateDataForChannel(channel, messageLimit = 0)
        }

        fun givenStored(channel: Channel) {
            repos.stub {
                onBlocking { selectChannel(channel.cid) } doReturn channel
                onBlocking { selectMessagesForChannel(eq(channel.cid), anyOrNull()) } doReturn emptyList()
                onBlocking { selectChannels(eq(listOf(channel.cid)), any<AnyChannelPaginationRequest>()) } doReturn
                    listOf(channel)
            }
        }

        suspend fun handle(events: List<ChatEvent>) = eventHandler.handleEvents(*events.toTypedArray())
    }

    companion object {
        private val RATE_LIMIT_ERROR = Error.NetworkError("Too many requests", serverErrorCode = 9, statusCode = 429)
        private val REJECTED_ERROR = Error.NetworkError("Not allowed", serverErrorCode = 17, statusCode = 403)

        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }
}
