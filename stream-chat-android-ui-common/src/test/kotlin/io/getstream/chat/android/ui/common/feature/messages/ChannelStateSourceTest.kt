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

package io.getstream.chat.android.ui.common.feature.messages

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.api.state.state
import io.getstream.chat.android.client.api.state.watchChannelAsState
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.errors.cause.StreamChannelNotFoundException
import io.getstream.chat.android.client.query.CreateChannelParams
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.models.MemberData
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.chat.android.test.asCall
import io.getstream.chat.android.ui.common.state.messages.ChannelCreation
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBe
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeFalse
import org.amshove.kluent.shouldBeInstanceOf
import org.amshove.kluent.shouldBeTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.Answers
import org.mockito.MockedStatic
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

internal class ChannelStateSourceTest {

    private lateinit var chatClient: ChatClient
    private lateinit var clientState: ClientState
    private lateinit var stateRegistry: StateRegistry
    private lateinit var localState: ChannelState
    private lateinit var watchedState: ChannelState
    private lateinit var aroundState: ChannelState
    private lateinit var connectionState: MutableStateFlow<ConnectionState>
    private lateinit var extensions: MockedStatic<*>

    @BeforeEach
    fun setUp() {
        chatClient = mock()
        clientState = mock()
        stateRegistry = mock()
        localState = mock()
        watchedState = mock()
        aroundState = mock()
        connectionState = MutableStateFlow(ConnectionState.Connected)
        whenever(chatClient.clientState) doReturn clientState
        whenever(clientState.initializationState) doReturn MutableStateFlow(InitializationState.COMPLETE)
        whenever(clientState.connectionState) doReturn connectionState
        whenever(stateRegistry.untrackedChannel(CHANNEL_TYPE, CHANNEL_ID)) doReturn localState
        extensions = Mockito.mockStatic(
            Class.forName("io.getstream.chat.android.client.api.state.ChatClientExtensions"),
            Answers.CALLS_REAL_METHODS,
        )
        extensions.`when`<StateRegistry> { any<ChatClient>().state }.thenReturn(stateRegistry)
        extensions.`when`<StateFlow<ChannelState?>> {
            any<ChatClient>().watchChannelAsState(eq(CID), eq(MESSAGE_LIMIT), any<CoroutineScope>())
        }.thenReturn(MutableStateFlow(watchedState))
        extensions.`when`<StateFlow<ChannelState?>> {
            any<ChatClient>().watchChannelAsState(eq(CID), eq(MESSAGE_LIMIT), eq(MESSAGE_ID), any<CoroutineScope>())
        }.thenReturn(MutableStateFlow(aroundState))
    }

    @AfterEach
    fun tearDown() {
        extensions.close()
    }

    @Test
    fun `on open, the channel is watched right away without a lookup`() {
        val source = source(ChannelCreation.OnOpen)

        source.channelState.value shouldBe watchedState
        source.isChannelCreated.value.shouldBeTrue()
        verify(chatClient, never()).getChannel(any<String>(), any<Int>(), any<Int>(), any<Boolean>())
    }

    @Test
    fun `on open, the channel is watched around the message to scroll to`() {
        val source = source(ChannelCreation.OnOpen, aroundMessageId = MESSAGE_ID)

        source.channelState.value shouldBe aroundState
    }

    @Test
    fun `on first message, a channel that exists is watched`() {
        givenLookup(Channel(type = CHANNEL_TYPE, id = CHANNEL_ID).asCall())

        val source = source(onFirstMessage)

        source.channelState.value shouldBe watchedState
        source.isChannelCreated.value.shouldBeTrue()
    }

    @Test
    fun `on first message, a channel that doesn't exist is shown from its local state without watching it`() {
        givenLookup(notFound())

        val source = source(onFirstMessage)

        source.channelState.value shouldBe localState
        source.isChannelCreated.value.shouldBeFalse()
        verifyNotWatched()
    }

    @Test
    fun `sending the first message creates the channel with the members and data, then watches it`() = runTest {
        givenLookup(notFound())
        givenCreation(Channel(type = CHANNEL_TYPE, id = CHANNEL_ID).asCall())
        val source = source(onFirstMessage)

        val result = source.createChannelIfNeeded()

        result.shouldBeInstanceOf<Result.Success<Unit>>()
        verify(chatClient).createChannel(
            CHANNEL_TYPE,
            CHANNEL_ID,
            CreateChannelParams(members = onFirstMessage.members, extraData = onFirstMessage.extraData),
        )
        source.channelState.value shouldBe watchedState
        source.isChannelCreated.value.shouldBeTrue()
    }

    @Test
    fun `a channel that is created is not created again`() = runTest {
        givenLookup(notFound())
        givenCreation(Channel(type = CHANNEL_TYPE, id = CHANNEL_ID).asCall())
        val source = source(onFirstMessage)

        source.createChannelIfNeeded()
        source.createChannelIfNeeded()

        verify(chatClient, times(1)).createChannel(any(), any(), any<CreateChannelParams>())
    }

    @Test
    fun `sends made while the channel is being created share one creation`() = runTest {
        givenLookup(notFound())
        val created = CompletableDeferred<Result<Channel>>()
        givenCreation(DeferredCall(created))
        val source = source(onFirstMessage)
        val results = mutableListOf<Result<Unit>>()

        val first = launch { results += source.createChannelIfNeeded() }
        val second = launch { results += source.createChannelIfNeeded() }
        testScheduler.advanceUntilIdle()
        created.complete(Result.Success(Channel(type = CHANNEL_TYPE, id = CHANNEL_ID)))
        first.join()
        second.join()

        verify(chatClient, times(1)).createChannel(any(), any(), any<CreateChannelParams>())
        results.size shouldBeEqualTo 2
        results.all { it is Result.Success }.shouldBeTrue()
    }

    @Test
    fun `a creation that fails leaves the channel uncreated and unwatched`() = runTest {
        givenLookup(notFound())
        val error = Error.GenericError("rejected")
        givenCreation(error.asCall())
        val source = source(onFirstMessage)

        val result = source.createChannelIfNeeded()

        result shouldBeEqualTo Result.Failure(error)
        source.channelState.value shouldBe localState
        source.isChannelCreated.value.shouldBeFalse()
        verifyNotWatched()
    }

    @Test
    fun `a lookup that fails shows the local state and looks the channel up again on the next connection`() {
        connectionState.value = ConnectionState.Offline
        val lookups = mutableListOf<Call<Channel>>(
            Error.NetworkError(message = "offline", serverErrorCode = 0).asCall(),
            Channel(type = CHANNEL_TYPE, id = CHANNEL_ID).asCall(),
        )
        whenever(chatClient.getChannel(CID)).thenAnswer { lookups.removeAt(0) }

        val source = source(onFirstMessage)

        source.channelState.value shouldBe localState
        source.isChannelCreated.value.shouldBeFalse()

        connectionState.value = ConnectionState.Connected

        source.channelState.value shouldBe watchedState
        source.isChannelCreated.value.shouldBeTrue()
    }

    @Test
    fun `a send made during the lookup waits for it and does not create a channel that exists`() = runTest {
        val lookup = CompletableDeferred<Result<Channel>>()
        givenLookup(DeferredCall(lookup))
        givenCreation(Channel(type = CHANNEL_TYPE, id = CHANNEL_ID).asCall())
        val source = source(onFirstMessage)

        val result = async { source.createChannelIfNeeded() }
        testScheduler.advanceUntilIdle()
        lookup.complete(Result.Success(Channel(type = CHANNEL_TYPE, id = CHANNEL_ID)))

        result.await().shouldBeInstanceOf<Result.Success<Unit>>()
        verify(chatClient, never()).createChannel(any(), any(), any<CreateChannelParams>())
        source.channelState.value shouldBe watchedState
    }

    @Test
    fun `a cancelled source does not look the channel up again on the next connection`() {
        connectionState.value = ConnectionState.Offline
        givenLookup(Error.NetworkError(message = "offline", serverErrorCode = 0).asCall())
        val source = source(onFirstMessage)

        source.cancel()
        connectionState.value = ConnectionState.Connected

        verify(chatClient, times(1)).getChannel(CID)
    }

    @Test
    fun `on first message, the user can write until the server reports the capabilities`() {
        givenLookup(notFound())
        val source = source(onFirstMessage)
        val server = setOf(ChannelCapabilities.READ_EVENTS)

        source.ownCapabilities(isChannelCreated = false, serverCapabilities = server) shouldBeEqualTo
            ChannelStateSource.UNCREATED_CHANNEL_CAPABILITIES
        source.ownCapabilities(isChannelCreated = true, serverCapabilities = emptySet()) shouldBeEqualTo
            ChannelStateSource.UNCREATED_CHANNEL_CAPABILITIES
        source.ownCapabilities(isChannelCreated = true, serverCapabilities = server) shouldBeEqualTo server
    }

    @Test
    fun `on open, the server capabilities always apply`() {
        val source = source(ChannelCreation.OnOpen)

        source.ownCapabilities(isChannelCreated = true, serverCapabilities = emptySet()) shouldBeEqualTo emptySet()
    }

    @Test
    fun `a channel that doesn't exist is shown from a state the registry already holds`() {
        val heldState: ChannelState = mock()
        whenever(stateRegistry.activeChannel(CHANNEL_TYPE, CHANNEL_ID)) doReturn heldState
        givenLookup(notFound())

        val source = source(onFirstMessage)

        source.channelState.value shouldBe heldState
        verify(stateRegistry, never()).channel(any<String>(), any<String>())
    }

    private fun source(channelCreation: ChannelCreation, aroundMessageId: String? = null) = ChannelStateSource(
        cid = CID,
        channelCreation = channelCreation,
        messageLimit = MESSAGE_LIMIT,
        aroundMessageId = aroundMessageId,
        chatClient = chatClient,
        scope = testCoroutines.scope,
    )

    private fun givenLookup(call: Call<Channel>) {
        whenever(chatClient.getChannel(CID)) doReturn call
    }

    private fun givenCreation(call: Call<Channel>) {
        whenever(chatClient.createChannel(eq(CHANNEL_TYPE), eq(CHANNEL_ID), any<CreateChannelParams>())) doReturn call
    }

    private fun notFound(): Call<Channel> {
        val cause = StreamChannelNotFoundException(CID)
        return Error.ThrowableError(cause.message, cause).asCall()
    }

    private fun verifyNotWatched() {
        extensions.verify(
            { any<ChatClient>().watchChannelAsState(any(), any(), any<CoroutineScope>()) },
            never(),
        )
    }

    /** A call whose result arrives when [result] completes. */
    private class DeferredCall<T : Any>(private val result: CompletableDeferred<Result<T>>) : Call<T> {
        override fun execute(): Result<T> = error("Not used")
        override fun enqueue(callback: Call.Callback<T>) = error("Not used")
        override suspend fun await(): Result<T> = result.await()
        override fun cancel() = Unit
    }

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()

        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "123"
        private const val CID = "$CHANNEL_TYPE:$CHANNEL_ID"
        private const val MESSAGE_LIMIT = 30
        private const val MESSAGE_ID = "message-1"

        private val onFirstMessage = ChannelCreation.OnFirstMessage(
            members = listOf(MemberData("luke"), MemberData("leia")),
            extraData = mapOf("name" to "Rebels"),
        )
    }
}
