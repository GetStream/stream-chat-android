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
import io.getstream.chat.android.client.api.models.Pagination
import io.getstream.chat.android.client.api.models.WatchChannelRequest
import io.getstream.chat.android.client.channel.ChannelClient
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.internal.state.plugin.QueryChannelsIdentifier
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.query.pagination.AnyChannelPaginationRequest
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.test.randomChannelHiddenEvent
import io.getstream.chat.android.client.test.randomChannelUpdatedEvent
import io.getstream.chat.android.client.test.randomChannelVisibleEvent
import io.getstream.chat.android.client.test.randomNotificationMessageNewEvent
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.state.plugin.config.MessageBufferConfig
import io.getstream.chat.android.state.plugin.config.MessageLimitConfig
import io.getstream.chat.android.state.plugin.listener.internal.HideChannelListenerState
import io.getstream.chat.android.state.plugin.listener.internal.QueryChannelListenerState
import io.getstream.chat.android.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.state.plugin.state.StateRegistry
import io.getstream.chat.android.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.state.plugin.state.querychannels.internal.toMutableState
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.result.Result
import io.getstream.result.call.CoroutineCall
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub

/** Hiding a channel and showing it again, in a real grouped list with a fake server. */
internal class EventHandlerSequentialShownChannelTest {

    @Test
    fun `a channel shown again stays in a grouped list when it is updated`() = runTest {
        val fixture = Fixture()
        fixture.givenHiddenChannel()

        fixture.handle(fixture.visibleEvent())
        assertEquals(setOf(CID), fixture.listedCids())
        fixture.handle(fixture.updatedEvent())

        assertEquals(setOf(CID), fixture.listedCids())
    }

    @Test
    fun `a channel shown again by a new message stays in a grouped list when it is updated`() = runTest {
        val fixture = Fixture()
        fixture.givenHiddenChannel()

        fixture.handle(fixture.newMessageEvent())
        assertEquals(setOf(CID), fixture.listedCids())
        fixture.handle(fixture.updatedEvent())

        assertEquals(setOf(CID), fixture.listedCids())
    }

    @Test
    fun `a listed channel with a hidden stored copy stays in a grouped list after it is watched and updated`() =
        runTest {
            val fixture = Fixture()
            fixture.storedChannel = fixture.serverChannel.copy(hidden = true)
            fixture.givenListed()

            fixture.startWatch()
            fixture.finishWatch()
            fixture.handle(fixture.updatedEvent())

            assertEquals(setOf(CID), fixture.listedCids())
        }

    @Test
    fun `a channel watched twice at the same time stays in a grouped list when it is updated`() = runTest {
        val fixture = Fixture()
        fixture.storedChannel = fixture.serverChannel.copy(hidden = true)
        fixture.givenListed()

        fixture.startWatch()
        fixture.startWatch()
        fixture.finishWatch()
        fixture.finishWatch()
        fixture.handle(fixture.updatedEvent())

        assertEquals(setOf(CID), fixture.listedCids())
    }

    @Test
    fun `a channel the server still reports as hidden stays hidden after a watch`() = runTest {
        val fixture = Fixture()
        fixture.givenHiddenChannel()
        fixture.serverChannel = fixture.serverChannel.copy(hidden = true)

        fixture.handle(fixture.visibleEvent())
        fixture.handle(fixture.updatedEvent())

        assertEquals(true, fixture.isHidden())
        assertEquals(emptySet<String>(), fixture.listedCids())
    }

    @Test
    fun `a listed channel with a hidden stored copy stays in a grouped list after its older messages load`() = runTest {
        val fixture = Fixture()
        fixture.storedChannel = fixture.serverChannel.copy(hidden = true)
        fixture.givenListed()

        fixture.startWatch(OLDER_MESSAGES)
        fixture.finishWatch(OLDER_MESSAGES)
        fixture.handle(fixture.updatedEvent())

        assertEquals(setOf(CID), fixture.listedCids())
    }

    @Test
    fun `a watch that loads a visible stored copy does not undo a hide in progress`() = runTest {
        val fixture = Fixture()
        fixture.storedChannel = fixture.serverChannel.copy(hidden = false)
        fixture.givenListed()

        fixture.startHide()
        fixture.startWatch()

        assertEquals(true, fixture.isHidden())
    }

    @Test
    fun `a watch that loads a visible stored copy shows a channel hidden by an older stored copy`() = runTest {
        val fixture = Fixture()
        fixture.givenListed()

        fixture.storedChannel = fixture.serverChannel.copy(hidden = true)
        fixture.startWatch()
        fixture.storedChannel = fixture.serverChannel.copy(hidden = false)
        fixture.startWatch()

        assertEquals(false, fixture.isHidden())
    }

    @Test
    fun `an older watch response does not undo a hide in progress`() = runTest {
        val fixture = Fixture()
        fixture.storedChannel = fixture.serverChannel.copy(hidden = true)
        fixture.givenListed()

        fixture.startWatch()
        fixture.startHide()
        fixture.finishWatch()

        assertEquals(true, fixture.isHidden())
    }

    @Test
    fun `a channel hidden during a watch is not added back to a grouped list when it is updated`() = runTest {
        val fixture = Fixture()
        fixture.givenListed()

        fixture.startWatch()
        fixture.handle(fixture.hiddenEvent())
        fixture.finishWatch()
        fixture.handle(fixture.updatedEvent())

        assertEquals(emptySet<String>(), fixture.listedCids())
    }

    @Test
    fun `an older watch response does not undo a hide when a later watch loads the hidden stored copy`() = runTest {
        val fixture = Fixture()
        fixture.givenListed()

        fixture.startWatch()
        fixture.handle(fixture.hiddenEvent())
        fixture.storedChannel = fixture.serverChannel.copy(hidden = true)
        fixture.startWatch()
        fixture.finishWatch()
        fixture.handle(fixture.updatedEvent())

        assertEquals(emptySet<String>(), fixture.listedCids())
    }

    private class Fixture {
        private val currentUser = randomUser()

        /** The server leaves `hidden` out for a visible channel. */
        var serverChannel = randomChannel(
            id = CHANNEL_ID,
            type = CHANNEL_TYPE,
            hidden = null,
            hiddenMessagesBefore = null,
            membership = randomMember(user = currentUser),
        )
        var storedChannel: Channel? = null

        private val userFlow = MutableStateFlow<User?>(currentUser)
        private val clientState: ClientState = mock { on { user } doReturn userFlow }
        private val repos: RepositoryFacade = mock<RepositoryFacade>().stub {
            onBlocking { selectChannels(any()) } doAnswer { listOfNotNull(storedChannel) }
            onBlocking { selectChannels(any(), any<AnyChannelPaginationRequest>()) } doAnswer {
                listOfNotNull(storedChannel)
            }
        }
        private val client: ChatClient = mock {
            on { channel(any()) } doAnswer {
                mock<ChannelClient> {
                    on { watch() } doAnswer {
                        CoroutineCall(testCoroutines.scope) {
                            startWatch()
                            finishWatch()
                            Result.Success(serverChannel)
                        }
                    }
                }
            }
        }
        private val mutableGlobalState = MutableGlobalState(currentUser.id)
        private val stateRegistry = StateRegistry(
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
        private val watchListener = QueryChannelListenerState(logicRegistry, mutableGlobalState)
        private val hideListener = HideChannelListenerState(logicRegistry)
        private val groupedLogic = logicRegistry.queryChannels(GROUPED_LIST)
        private val groupedState = stateRegistry.queryChannels(GROUPED_LIST).toMutableState()
            .apply { setChannels(emptyMap()) }
        private val eventHandler = EventHandlerSequential(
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

        suspend fun givenListed() = groupedLogic.addChannel(serverChannel)

        suspend fun givenHiddenChannel() {
            givenListed()
            handle(hiddenEvent())
            storedChannel = serverChannel.copy(hidden = true)
            assertEquals(emptySet<String>(), listedCids())
        }

        suspend fun startWatch(request: WatchChannelRequest = WatchChannelRequest()) =
            watchListener.onQueryChannelRequest(CHANNEL_TYPE, CHANNEL_ID, request)

        suspend fun finishWatch(request: WatchChannelRequest = WatchChannelRequest()) =
            watchListener.onQueryChannelResult(Result.Success(serverChannel), CHANNEL_TYPE, CHANNEL_ID, request)

        suspend fun startHide() = hideListener.onHideChannelRequest(CHANNEL_TYPE, CHANNEL_ID, clearHistory = false)

        suspend fun handle(event: ChatEvent) = eventHandler.handleEvents(event)

        fun listedCids(): Set<String> = groupedState.rawChannels.orEmpty().keys

        fun isHidden(): Boolean = stateRegistry.channel(CHANNEL_TYPE, CHANNEL_ID).hidden.value

        fun hiddenEvent() = randomChannelHiddenEvent(
            cid = CID,
            channelType = CHANNEL_TYPE,
            channelId = CHANNEL_ID,
            user = currentUser,
            clearHistory = false,
            channel = eventChannel(),
        )

        fun visibleEvent() = randomChannelVisibleEvent(
            cid = CID,
            channelType = CHANNEL_TYPE,
            channelId = CHANNEL_ID,
            user = currentUser,
            channel = eventChannel(),
        )

        fun newMessageEvent() = randomNotificationMessageNewEvent(
            cid = CID,
            channelType = CHANNEL_TYPE,
            channelId = CHANNEL_ID,
            channel = eventChannel(),
            message = randomMessage(cid = CID, type = "regular", shadowed = false, extraData = emptyMap()),
        )

        fun updatedEvent() = randomChannelUpdatedEvent(
            cid = CID,
            channelType = CHANNEL_TYPE,
            channelId = CHANNEL_ID,
            channel = eventChannel(),
        )

        /** The channel of an event. The SDK does not read `hidden` from it, and `membership` can be missing. */
        private fun eventChannel(): Channel = serverChannel.copy(hidden = null, membership = null)
    }

    companion object {
        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "channelId"
        private const val CID = "$CHANNEL_TYPE:$CHANNEL_ID"
        private val OLDER_MESSAGES = WatchChannelRequest().withMessages(Pagination.LESS_THAN, "messageId", limit = 30)
        private val GROUPED_LIST = QueryChannelsIdentifier.Grouped("all")

        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }
}
