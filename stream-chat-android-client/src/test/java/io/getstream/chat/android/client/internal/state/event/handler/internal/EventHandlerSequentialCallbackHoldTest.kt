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
import io.getstream.chat.android.client.ChatEventListener
import io.getstream.chat.android.client.api.MessageBufferConfig
import io.getstream.chat.android.client.api.MessageLimitConfig
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.clientstate.DisconnectCause
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ConnectingEvent
import io.getstream.chat.android.client.events.DisconnectedEvent
import io.getstream.chat.android.client.events.NewMessageEvent
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.internal.TypingStore
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.test.randomConnectedEvent
import io.getstream.chat.android.client.test.randomNewMessageEvent
import io.getstream.chat.android.client.test.randomTypingStartEvent
import io.getstream.chat.android.client.utils.internal.ChannelId
import io.getstream.chat.android.client.utils.observable.PublicCallbackHold
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.EventType
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.TestCoroutineExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import java.util.Date

internal class EventHandlerSequentialCallbackHoldTest {

    @ParameterizedTest(name = "legacy channel state: {0}")
    @ValueSource(booleans = [false, true])
    fun `the callbacks of a new message are released once the message is in the channel state`(legacy: Boolean) {
        val fixture = Fixture(legacy)
        val event = fixture.newMessageEvent()

        fixture.receive(event)

        fixture.hold.released shouldBeEqualTo listOf(listOf(event))
        fixture.hold.messageIdsAtRelease shouldBeEqualTo listOf(listOf(event.message.id))
    }

    @Test
    fun `the callbacks of a thread reply are released once the reply is in the thread state`() {
        val fixture = Fixture()
        val parentId = "parent"
        fixture.openThread(parentId)
        val event = fixture.newMessageEvent(parentId = parentId)

        fixture.receive(event)

        fixture.hold.released shouldBeEqualTo listOf(listOf(event))
        fixture.hold.threadMessageIdsAtRelease shouldBeEqualTo listOf(listOf(event.message.id))
    }

    @Test
    fun `an event that arrives right after the handler starts is handled and released`() {
        val handlerScope = TestScope(StandardTestDispatcher())
        val fixture = Fixture(handlerScope = handlerScope)
        val event = fixture.newMessageEvent()

        // Before any coroutine of the handler ran.
        fixture.receive(event, handle = false)
        handlerScope.testScheduler.advanceUntilIdle()
        fixture.eventHandler.stopListening()

        fixture.hold.released shouldBeEqualTo listOf(listOf(event))
    }

    @Test
    fun `the hold opens after the handler is subscribed`() {
        Fixture().startOrder shouldBeEqualTo listOf("subscribe", "hold")
    }

    @Test
    fun `the callbacks of a batch are released in the order of the batch`() {
        val fixture = Fixture()
        val later = fixture.newMessageEvent(createdAt = Date(2_000))
        val earlier = fixture.newMessageEvent(createdAt = Date(1_000))

        fixture.receive(later, earlier)

        fixture.hold.released shouldBeEqualTo listOf(listOf(earlier, later))
    }

    @Test
    fun `the callbacks of a batch that fails are released`() {
        val fixture = Fixture(failingBatch = true)
        val event = fixture.newMessageEvent()

        fixture.receive(event)

        fixture.hold.released shouldBeEqualTo listOf(listOf(event))
    }

    @Test
    fun `nothing is released before the batch is handled`() {
        val fixture = Fixture()

        fixture.receive(fixture.newMessageEvent(), handle = false)

        fixture.hold.released shouldBeEqualTo emptyList()
    }

    @Test
    fun `connection events are not held`() {
        val hold = Fixture().hold

        hold.isHeld(randomConnectedEvent()) shouldBeEqualTo false
        hold.isHeld(ConnectingEvent(EventType.CONNECTION_CONNECTING, Date(), null)) shouldBeEqualTo false
        hold.isHeld(
            DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(), null, DisconnectCause.ConnectionReleased),
        ) shouldBeEqualTo false
    }

    @Test
    fun `a new message of a buffered channel type is not held and the other events are`() {
        val fixture = Fixture(bufferConfig = MessageBufferConfig(channelTypes = setOf("livestream")))
        val hold = fixture.hold

        hold.isHeld(fixture.newMessageEvent(channelType = "livestream")) shouldBeEqualTo false
        hold.isHeld(fixture.newMessageEvent(channelType = CHANNEL_TYPE)) shouldBeEqualTo true
        hold.isHeld(randomTypingStartEvent(channelType = "livestream")) shouldBeEqualTo true
    }

    @Test
    fun `stopping closes the hold`() {
        val fixture = Fixture()

        fixture.eventHandler.stopListening()

        fixture.hold.closed shouldBeEqualTo true
    }

    private class RecordingHold(
        val isHeld: (ChatEvent) -> Boolean,
        private val messageIds: () -> List<String>,
        private val threadMessageIds: () -> List<String>,
    ) : PublicCallbackHold {
        val threadMessageIdsAtRelease = mutableListOf<List<String>>()
        val released = mutableListOf<List<ChatEvent>>()
        val messageIdsAtRelease = mutableListOf<List<String>>()
        var closed = false

        override fun release(events: List<ChatEvent>) {
            released += events
            messageIdsAtRelease += messageIds()
            threadMessageIdsAtRelease += threadMessageIds()
        }

        override fun close() {
            closed = true
        }
    }

    private class Fixture(
        legacyChannelState: Boolean = false,
        failingBatch: Boolean = false,
        bufferConfig: MessageBufferConfig = MessageBufferConfig(),
        handlerScope: CoroutineScope = testCoroutines.scope,
    ) {
        val startOrder = mutableListOf<String>()
        private var openThreadId: String? = null

        private val currentUser = randomUser()
        private val userFlow = MutableStateFlow<User?>(currentUser)
        private val clientState: ClientState = mock { on { user } doReturn userFlow }
        private val repos: RepositoryFacade = mock<RepositoryFacade>().apply {
            // Nothing is stored. The lists are stubbed so the batch can read them and complete.
            stub { onBlocking { selectMessages(any()) } doReturn emptyList() }
            stub { onBlocking { selectThreads(any()) } doReturn emptyList() }
            if (failingBatch) {
                stub { onBlocking { selectChannels(any()) } doThrow IllegalStateException("failed") }
            } else {
                stub { onBlocking { selectChannels(any()) } doReturn emptyList() }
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
            useLegacyChannelState = legacyChannelState,
        )
        private val logicRegistry = LogicRegistry(
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            userPresence = false,
            repos = repos,
            client = mock<ChatClient>(),
            coroutineScope = testCoroutines.scope,
            now = { 0L },
            useLegacyChannelLogic = legacyChannelState,
            isLocalUnreadCountEnabled = false,
        )
        private val syncedEvents: Flow<List<ChatEvent>> = MutableSharedFlow()
        private lateinit var socketListener: ChatEventListener<ChatEvent>
        lateinit var hold: RecordingHold
            private set

        val eventHandler = EventHandlerSequential(
            currentUserId = currentUser.id,
            subscribeForEvents = { listener ->
                startOrder += "subscribe"
                socketListener = listener
                mock()
            },
            holdSubscribeCallbacks = { isHeld ->
                startOrder += "hold"
                RecordingHold(
                    isHeld = isHeld,
                    messageIds = { stateRegistry.channel(CHANNEL).messages.value.map { it.id } },
                    threadMessageIds = {
                        openThreadId?.let { parentId -> stateRegistry.thread(parentId).messages.value.map { it.id } }
                            .orEmpty()
                    },
                ).also { hold = it }
            },
            logicRegistry = logicRegistry,
            channelsWatcher = mock(),
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            repos = repos,
            sideEffect = {},
            syncedEvents = syncedEvents,
            bufferConfig = bufferConfig,
            isLocalUnreadCountEnabled = false,
            scope = handlerScope,
            typingStore = TypingStore(handlerScope),
        )

        init {
            // A loaded channel, so its state takes the messages of its events.
            logicRegistry.channel(CHANNEL_TYPE, CHANNEL_ID)
            val channelData = ChannelData(type = CHANNEL_TYPE, id = CHANNEL_ID)
            if (legacyChannelState) {
                stateRegistry.legacyChannelState(CHANNEL).setChannelData(channelData)
            } else {
                stateRegistry.channelState(CHANNEL).updateChannelData { channelData }
            }
            eventHandler.startListening()
        }

        fun openThread(parentId: String) {
            repos.stub { onBlocking { selectMessagesForThread(any(), any()) } doReturn emptyList() }
            logicRegistry.thread(parentId)
            openThreadId = parentId
        }

        fun newMessageEvent(
            channelType: String = CHANNEL_TYPE,
            createdAt: Date = Date(),
            parentId: String? = null,
        ): NewMessageEvent =
            randomNewMessageEvent(
                createdAt = createdAt,
                cid = "$channelType:$CHANNEL_ID",
                channelType = channelType,
                channelId = CHANNEL_ID,
                message = randomMessage(
                    cid = "$channelType:$CHANNEL_ID",
                    type = "regular",
                    shadowed = false,
                    parentId = parentId,
                    createdAt = createdAt,
                    createdLocallyAt = null,
                    deletedAt = null,
                    deletedForMe = false,
                ),
            )

        /** Passes [events] to the handler as the socket does, and lets their batch run when [handle] is set. */
        fun receive(vararg events: ChatEvent, handle: Boolean = true) {
            events.forEach(socketListener::onEvent)
            if (handle) testCoroutines.scope.testScheduler.advanceUntilIdle()
        }
    }

    companion object {
        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "general"
        private val CHANNEL = ChannelId.fromCid("$CHANNEL_TYPE:$CHANNEL_ID")!!

        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }
}
