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

package io.getstream.chat.android.ui.common.feature.messages.list

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomMessageMark
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

internal class MessagePlayedMarkerTest {

    private lateinit var call: Call<MessageMark>
    private lateinit var chatClient: ChatClient
    private lateinit var channelConfig: MutableStateFlow<Config>
    private lateinit var channelData: MutableStateFlow<ChannelData>
    private var requestedCid: String? = null
    private lateinit var marker: MessagePlayedMarker

    @BeforeEach
    fun setUp() {
        call = mock()
        chatClient = mock {
            on { getCurrentUser() } doReturn User(id = CURRENT_USER_ID)
            on { sendMessageMark(any(), any()) } doReturn call
        }
        channelConfig = MutableStateFlow(Config(markTypes = listOf(MessageMark.TYPE_PLAYED)))
        channelData = MutableStateFlow(
            ChannelData(
                id = CHANNEL_ID,
                type = CHANNEL_TYPE,
                ownCapabilities = setOf(ChannelCapabilities.SEND_MESSAGE_MARK),
            ),
        )
        val channelState: ChannelState = mock {
            on { channelConfig } doReturn channelConfig
            on { channelData } doReturn channelData
        }
        requestedCid = null
        marker = MessagePlayedMarker(chatClient) { channelType, channelId ->
            requestedCid = "$channelType:$channelId"
            channelState
        }
    }

    @Test
    fun `marks another user's message as played`() {
        val message = otherUserMessage()

        marker.markPlayed(message)

        verify(chatClient).sendMessageMark(message.id, MessageMark.TYPE_PLAYED)
        verify(call).enqueue(any())
        assertEquals(CID, requestedCid)
    }

    @Test
    fun `does not mark the current user's own message`() {
        marker.markPlayed(otherUserMessage().copy(user = User(id = CURRENT_USER_ID)))

        verifyNothingSent()
    }

    @Test
    fun `does not mark a message the current user already played`() {
        val message = otherUserMessage().let {
            it.copy(ownMarks = listOf(randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = it.id)))
        }

        marker.markPlayed(message)

        verifyNothingSent()
    }

    @Test
    fun `marks a message whose only own marks have another type`() {
        val message = otherUserMessage().let {
            it.copy(ownMarks = listOf(randomMessageMark(type = "other", messageId = it.id)))
        }

        marker.markPlayed(message)

        verify(chatClient).sendMessageMark(message.id, MessageMark.TYPE_PLAYED)
    }

    @Test
    fun `does not mark a message in a channel whose type has no played marks`() {
        channelConfig.value = Config(markTypes = emptyList())

        marker.markPlayed(otherUserMessage())

        verifyNothingSent()
    }

    @Test
    fun `does not mark a message in a channel without the capability`() {
        channelData.value = channelData.value.copy(ownCapabilities = setOf(ChannelCapabilities.SEND_MESSAGE))

        marker.markPlayed(otherUserMessage())

        verifyNothingSent()
    }

    @Test
    fun `does not mark a message without a current user`() {
        whenever(chatClient.getCurrentUser()) doReturn null

        marker.markPlayed(otherUserMessage())

        verifyNothingSent()
    }

    @Test
    fun `does not mark a message with a malformed cid`() {
        marker.markPlayed(otherUserMessage().copy(cid = "malformed"))

        verifyNothingSent()
    }

    @Test
    fun `does not mark a message when the state registry is not available`() {
        marker = MessagePlayedMarker(chatClient) { _, _ -> throw IllegalArgumentException("Not initialized") }

        marker.markPlayed(otherUserMessage())

        verifyNothingSent()
    }

    @Test
    fun `marks a message whose channel has no loaded state and lets the server apply the rules`() {
        marker = MessagePlayedMarker(chatClient) { _, _ -> null }
        val message = otherUserMessage()

        marker.markPlayed(message)

        verify(chatClient).sendMessageMark(message.id, MessageMark.TYPE_PLAYED)
    }

    @Test
    fun `sends one request while a request for the same message is in flight`() {
        val message = otherUserMessage()

        marker.markPlayed(message)
        marker.markPlayed(message)

        verify(chatClient, times(1)).sendMessageMark(message.id, MessageMark.TYPE_PLAYED)
    }

    @Test
    fun `marks another message while a request for a different message is in flight`() {
        val first = otherUserMessage()
        val second = otherUserMessage()

        marker.markPlayed(first)
        marker.markPlayed(second)

        verify(chatClient).sendMessageMark(first.id, MessageMark.TYPE_PLAYED)
        verify(chatClient).sendMessageMark(second.id, MessageMark.TYPE_PLAYED)
    }

    @Test
    fun `marks the message again after a failed request`() {
        val message = otherUserMessage()
        marker.markPlayed(message)
        completeRequest(Result.Failure(Error.GenericError("Network error")))

        marker.markPlayed(message)

        verify(chatClient, times(2)).sendMessageMark(message.id, MessageMark.TYPE_PLAYED)
    }

    @Test
    fun `does not mark a message again once its mark succeeded`() {
        // A screen can hold a copy of the message whose own marks never receive the new mark.
        val message = otherUserMessage()
        marker.markPlayed(message)
        completeRequest(Result.Success(randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = message.id)))

        marker.markPlayed(message)

        verify(chatClient, times(1)).sendMessageMark(message.id, MessageMark.TYPE_PLAYED)
    }

    @Test
    fun `reports the mark once the request succeeds`() {
        val message = otherUserMessage()
        var marked = 0
        marker.markPlayed(message) { marked++ }
        assertEquals(0, marked)

        completeRequest(Result.Success(randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = message.id)))

        assertEquals(1, marked)
    }

    @Test
    fun `does not report the mark when the request fails`() {
        var marked = 0
        marker.markPlayed(otherUserMessage()) { marked++ }

        completeRequest(Result.Failure(Error.GenericError("Network error")))

        assertEquals(0, marked)
    }

    @Test
    fun `reports the mark right away for a message the current user already played`() {
        val message = otherUserMessage().let {
            it.copy(ownMarks = listOf(randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = it.id)))
        }
        var marked = 0

        marker.markPlayed(message) { marked++ }

        assertEquals(1, marked)
        verifyNothingSent()
    }

    @Test
    fun `does not report a mark for the current user's own message`() {
        var marked = 0

        marker.markPlayed(otherUserMessage().copy(user = User(id = CURRENT_USER_ID))) { marked++ }

        assertEquals(0, marked)
    }

    private fun completeRequest(result: Result<MessageMark>) {
        val callback = argumentCaptor<Call.Callback<MessageMark>>()
        verify(call).enqueue(callback.capture())
        callback.lastValue.onResult(result)
    }

    private fun verifyNothingSent() {
        verify(chatClient, never()).sendMessageMark(any(), any())
    }

    private fun otherUserMessage(): Message = randomMessage(
        cid = CID,
        user = User(id = OTHER_USER_ID),
        ownMarks = emptyList(),
    )

    private companion object {
        private const val CURRENT_USER_ID = "current-user"
        private const val OTHER_USER_ID = "other-user"
        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "123"
        private const val CID = "$CHANNEL_TYPE:$CHANNEL_ID"
    }
}
