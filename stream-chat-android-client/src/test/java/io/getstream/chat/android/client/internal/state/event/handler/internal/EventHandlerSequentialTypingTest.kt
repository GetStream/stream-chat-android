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
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.events.TypingStartEvent
import io.getstream.chat.android.client.events.TypingStopEvent
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.internal.TypingStore
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.test.randomChannelDeletedEvent
import io.getstream.chat.android.client.test.randomTypingStartEvent
import io.getstream.chat.android.client.test.randomTypingStopEvent
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.TypingUser
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.TestCoroutineExtension
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.`should be equal to`
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

/** Covers who is shown as typing after [EventHandlerSequential] handles typing events, in both channel stacks. */
internal class EventHandlerSequentialTypingTest {

    @ParameterizedTest(name = "legacy state: {0}")
    @ValueSource(booleans = [true, false])
    fun `typing in a channel that was never opened shows in the global state and in the channel state`(
        useLegacyChannelState: Boolean,
    ) = runTest {
        val fixture = Fixture(useLegacyChannelState)

        fixture.eventHandler.handleEvents(start(fixture.other))

        val typing = TypingEvent(CHANNEL_ID, listOf(fixture.other), listOf(TypingUser(fixture.other)))
        fixture.isActiveChannel() `should be equal to` false
        fixture.globalState.typingChannels.value `should be equal to` mapOf(CID to typing)
        fixture.stateRegistry.channel(CHANNEL_TYPE, CHANNEL_ID).typing.value `should be equal to` typing
    }

    @ParameterizedTest(name = "legacy state: {0}")
    @ValueSource(booleans = [true, false])
    fun `typing in a thread shows in the thread state only`(useLegacyChannelState: Boolean) = runTest {
        val fixture = Fixture(useLegacyChannelState)

        fixture.eventHandler.handleEvents(start(fixture.other, parentId = PARENT_ID))

        val typing = TypingEvent(CHANNEL_ID, listOf(fixture.other), listOf(TypingUser(fixture.other)))
        fixture.stateRegistry.thread(PARENT_ID).typing.value `should be equal to` typing
        fixture.globalState.typingChannels.value `should be equal to` emptyMap()
        fixture.stateRegistry.channel(CHANNEL_TYPE, CHANNEL_ID).typing.value `should be equal to` NOBODY
    }

    @ParameterizedTest(name = "legacy state: {0}")
    @ValueSource(booleans = [true, false])
    fun `a typing stop clears the channel state and the thread state`(useLegacyChannelState: Boolean) = runTest {
        val fixture = Fixture(useLegacyChannelState)
        fixture.eventHandler.handleEvents(start(fixture.other), start(fixture.other, parentId = PARENT_ID))

        fixture.eventHandler.handleEvents(stop(fixture.other))

        fixture.stateRegistry.channel(CHANNEL_TYPE, CHANNEL_ID).typing.value `should be equal to` NOBODY
        fixture.stateRegistry.thread(PARENT_ID).typing.value `should be equal to` TypingEvent("", emptyList())
        fixture.globalState.typingChannels.value `should be equal to` emptyMap()
    }

    @ParameterizedTest(name = "legacy state: {0}")
    @ValueSource(booleans = [true, false])
    fun `the current user's own typing is not shown`(useLegacyChannelState: Boolean) = runTest {
        val fixture = Fixture(useLegacyChannelState)

        fixture.eventHandler.handleEvents(start(fixture.currentUser), start(fixture.currentUser, PARENT_ID))

        fixture.globalState.typingChannels.value `should be equal to` emptyMap()
        fixture.stateRegistry.thread(PARENT_ID).typing.value `should be equal to` TypingEvent("", emptyList())
    }

    @ParameterizedTest(name = "legacy state: {0}")
    @ValueSource(booleans = [true, false])
    fun `nobody is typing in a channel once it is deleted`(useLegacyChannelState: Boolean) = runTest {
        val fixture = Fixture(useLegacyChannelState)
        fixture.eventHandler.handleEvents(start(fixture.other), start(fixture.other, parentId = PARENT_ID))

        fixture.eventHandler.handleEvents(
            randomChannelDeletedEvent(cid = CID, channelType = CHANNEL_TYPE, channelId = CHANNEL_ID),
        )

        fixture.globalState.typingChannels.value `should be equal to` emptyMap()
        fixture.stateRegistry.thread(PARENT_ID).typing.value `should be equal to` TypingEvent("", emptyList())
    }

    @ParameterizedTest(name = "legacy state: {0}")
    @ValueSource(booleans = [true, false])
    fun `nobody is typing once the handler stops listening`(useLegacyChannelState: Boolean) = runTest {
        val fixture = Fixture(useLegacyChannelState)
        fixture.eventHandler.handleEvents(start(fixture.other), start(fixture.other, parentId = PARENT_ID))

        fixture.eventHandler.stopListening()

        fixture.globalState.typingChannels.value `should be equal to` emptyMap()
        fixture.stateRegistry.thread(PARENT_ID).typing.value `should be equal to` TypingEvent("", emptyList())
    }

    private fun start(user: User, parentId: String? = null): TypingStartEvent = randomTypingStartEvent().copy(
        user = user,
        cid = CID,
        channelType = CHANNEL_TYPE,
        channelId = CHANNEL_ID,
        parentId = parentId,
        member = null,
    )

    private fun stop(user: User): TypingStopEvent = randomTypingStopEvent().copy(
        user = user,
        cid = CID,
        channelType = CHANNEL_TYPE,
        channelId = CHANNEL_ID,
        parentId = null,
    )

    private class Fixture(useLegacyChannelState: Boolean) {
        val currentUser = randomUser()
        val other = randomUser()
        private val userFlow = MutableStateFlow<User?>(currentUser)
        private val clientState: ClientState = mock { on { user } doReturn userFlow }
        private val repos: RepositoryFacade = mock()
        private val client: ChatClient = mock()
        private val typingStore = TypingStore(testCoroutines.scope)
        val globalState = MutableGlobalState(currentUser.id, typingChannels = typingStore.channels)
        val stateRegistry = StateRegistry(
            userStateFlow = userFlow,
            latestUsers = MutableStateFlow(mapOf(currentUser.id to currentUser)),
            activeLiveLocations = MutableStateFlow(emptyList<Location>()),
            job = Job(),
            now = { 0L },
            scope = testCoroutines.scope,
            messageLimitConfig = MessageLimitConfig(),
            useLegacyChannelState = useLegacyChannelState,
            typingChannels = typingStore.channels,
            typingThreads = typingStore.threads,
        )
        private val logicRegistry = LogicRegistry(
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = globalState,
            userPresence = false,
            repos = repos,
            client = client,
            coroutineScope = testCoroutines.scope,
            now = { 0L },
            useLegacyChannelLogic = useLegacyChannelState,
            isLocalUnreadCountEnabled = false,
        )
        val eventHandler = EventHandlerSequential(
            currentUserId = currentUser.id,
            subscribeForEvents = { EventHandlerSequential.EMPTY_DISPOSABLE },
            logicRegistry = logicRegistry,
            channelsWatcher = mock(),
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = globalState,
            repos = repos,
            sideEffect = {},
            syncedEvents = emptyFlow(),
            bufferConfig = MessageBufferConfig(),
            isLocalUnreadCountEnabled = false,
            scope = testCoroutines.scope,
            typingStore = typingStore,
        )

        fun isActiveChannel() = logicRegistry.isActiveChannel(CHANNEL_TYPE, CHANNEL_ID)
    }

    companion object {
        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "channelId"
        private const val CID = "$CHANNEL_TYPE:$CHANNEL_ID"
        private const val PARENT_ID = "parentId"
        private val NOBODY = TypingEvent(CHANNEL_ID, emptyList())

        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }
}
