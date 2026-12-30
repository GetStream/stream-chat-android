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

import app.cash.turbine.test
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.ChatClientConfig
import io.getstream.chat.android.client.api.state.GlobalState
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.api.state.ThreadState
import io.getstream.chat.android.client.api.state.loadOlderMessages
import io.getstream.chat.android.client.audio.AudioPlayer
import io.getstream.chat.android.client.audio.AudioState
import io.getstream.chat.android.client.audio.audioHash
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.errors.ChatErrorCode
import io.getstream.chat.android.client.internal.state.plugin.factory.StreamStatePluginFactory
import io.getstream.chat.android.client.internal.state.plugin.internal.StatePlugin
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.createDate
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.MessagesState
import io.getstream.chat.android.models.PollOption
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.randomAttachment
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomDate
import io.getstream.chat.android.randomInt
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMembers
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomMessageList
import io.getstream.chat.android.randomOption
import io.getstream.chat.android.randomPoll
import io.getstream.chat.android.randomPollVote
import io.getstream.chat.android.randomReaction
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.suspendableRandomMessageList
import io.getstream.chat.android.test.TestCall
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.chat.android.test.asCall
import io.getstream.chat.android.test.callFrom
import io.getstream.chat.android.ui.common.feature.messages.ChannelStateSource
import io.getstream.chat.android.ui.common.state.messages.Delete
import io.getstream.chat.android.ui.common.state.messages.list.DateSeparatorItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessageFocused
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessageListState
import io.getstream.chat.android.ui.common.state.messages.list.MessagePosition
import io.getstream.chat.android.ui.common.state.messages.list.Other
import io.getstream.chat.android.ui.common.state.messages.list.SystemMessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.Typing
import io.getstream.chat.android.ui.common.state.messages.list.TypingItemState
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import io.getstream.result.call.CoroutineCall
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.`should be equal to`
import org.amshove.kluent.`should be false`
import org.amshove.kluent.`should be true`
import org.amshove.kluent.`should not be null`
import org.amshove.kluent.shouldBeFalse
import org.amshove.kluent.shouldBeNull
import org.amshove.kluent.shouldBeTrue
import org.amshove.kluent.shouldNotBeNull
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.Answers
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argThat
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever
import java.io.IOException
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlin.reflect.KClass

@Suppress("LargeClass")
internal class MessageListControllerTests {

    @Test
    fun `Given no messages When no one is Typing Should return an empty message list`() = runTest {
        val messagesState = MutableStateFlow(emptyList<Message>())
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState)
            .get()

        val expectedResult = MessageListState(
            currentUser = user1,
            endOfNewMessagesReached = true,
        )

        controller.messageListState.value `should be equal to` expectedResult
    }

    @Test
    fun `Given other users are typing When there are no messages Should return only the typing indicator`() = runTest {
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(
                typingUsers = listOf(user2),
            )
            .get()

        val expectedResult = MessageListState(
            currentUser = user1,
            endOfNewMessagesReached = true,
            messageItems = listOf(
                TypingItemState(listOf(user2)),
            ),
            newMessageState = Typing,
        )

        controller.messageListState.value `should be equal to` expectedResult
    }

    @Test
    fun `the message list is still observed when a disconnect cancels entering the initial thread`() = runTest {
        val parentMessage = randomMessage(cid = CID, parentId = null)
        val messagesState = MutableStateFlow(randomMessageList())
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState)
            .givenGetReplies()
            .givenUncachedMessage(parentMessage)
            .givenDisconnectAndReconnectWhileResolvingThreadState()
            .get(parentMessageId = parentMessage.id)

        messagesState.value = messagesState.value + randomMessage(id = "new-message-id")

        controller.messageListState.value.messageItems
            .any { (it as? MessageItemState)?.message?.id == "new-message-id" }
            .shouldBeTrue()
    }

    @Test
    fun `the initial message is not focused in the channel when a disconnect cancels entering its thread`() = runTest {
        val parentMessage = randomMessage(cid = CID, parentId = null)
        val reply = randomMessage(id = "reply-id")
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = MutableStateFlow(listOf(reply)))
            .givenGetReplies()
            .givenUncachedMessage(parentMessage)
            .givenDisconnectAndReconnectWhileResolvingThreadState()
            .get(parentMessageId = parentMessage.id, messageId = reply.id)

        val replyItem = controller.messageListState.value.messageItems
            .filterIsInstance<MessageItemState>()
            .first { it.message.id == reply.id }
        replyItem.focusState `should be equal to` null
    }

    @Test
    fun `Given other users are typing When there are messages Should add typing indicator to end`() = runTest {
        val messagesState = MutableStateFlow(randomMessageList())
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(
                messagesState = messagesState,
                typingUsers = listOf(user2),
            )
            .get(dateSeparatorHandler = { _, _ -> false })

        val expectedLastItem = TypingItemState(listOf(user2))
        val lastItem = controller.messageListState.value.messageItems.last()

        lastItem `should be equal to` expectedLastItem
    }

    // test message grouping
    @Test
    fun `Given regular message followed and preceded by current user message When grouping messages Should add middle position to message`() =
        runTest {
            val now = java.util.Date()
            val messages = randomMessageList(3) {
                randomMessage(user = user1, createdAt = now, createdLocallyAt = now)
            }
            val messagesState = MutableStateFlow(messages)
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState(messagesState = messagesState)
                .get(dateSeparatorHandler = { _, _ -> false })

            val expectedPosition = MessagePosition.MIDDLE
            val messagePosition = (controller.messageListState.value.messageItems[1] as MessageItemState).groupPosition

            messagePosition `should be equal to` expectedPosition
        }

    @Test
    fun `Given regular message followed and preceded by other user message When grouping messages Should add none position to the regular message`() =
        runTest {
            val messages = listOf(
                randomMessage(user = user1), // First message from user1
                randomMessage(user = user2), // Second message from user2
                randomMessage(user = user1), // Third message from user1
            )
            val messagesState = MutableStateFlow(messages)
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState(messagesState = messagesState)
                .get(dateSeparatorHandler = { _, _ -> false })

            val expectedPosition = MessagePosition.NONE
            val messagePosition = (controller.messageListState.value.messageItems[1] as MessageItemState).groupPosition

            messagePosition `should be equal to` expectedPosition
        }

    @Test
    fun `Given regular message followed by system message When grouping messages Should add none position to the regular message`() =
        runTest {
            val messages = listOf(
                randomMessage(user = user1, type = MessageType.REGULAR),
                randomMessage(user = user2, type = MessageType.REGULAR), // Regular message from user2
                randomMessage(user = user1, type = MessageType.SYSTEM), // System message from user1
            )
            val messagesState = MutableStateFlow(messages)
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState(messagesState = messagesState)
                .get(dateSeparatorHandler = { _, _ -> false })

            val expectedPosition = MessagePosition.NONE
            val messagePosition = (controller.messageListState.value.messageItems[1] as MessageItemState).groupPosition

            messagePosition `should be equal to` expectedPosition
        }

    // test date separators
    @Test
    fun `Given date separators with time difference Should add 3 date separators`() = runTest {
        var message = 0
        val messages = randomMessageList(3) {
            message++
            randomMessage(createdAt = createDate(2022, 5, message))
        }
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState)
            .get()

        val dateSeparatorCount = controller.messageListState.value.messageItems.count { it is DateSeparatorItemState }

        dateSeparatorCount `should be equal to` 3
    }

    @Test
    fun `Given handler returns no date separators Should not add date separators`() = runTest {
        var message = 0
        val messages = randomMessageList(3) {
            message++
            randomMessage(createdAt = createDate(2022, 5, message))
        }
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState)
            .get(dateSeparatorHandler = { _, _ -> false })

        val dateSeparatorCount = controller.messageListState.value.messageItems.count { it is DateSeparatorItemState }

        dateSeparatorCount `should be equal to` 0
    }

    @Test
    fun `When grouping messages Should include all deleted messages`() = runTest {
        var message = 0
        val messages = randomMessageList {
            message++
            randomMessage(deletedAt = if (message % 2 == 0) randomDate() else null)
        }
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState)
            .get()

        val messagesCount = controller.messageListState.value.messageItems.count { it is MessageItemState }
        messagesCount `should be equal to` 10
    }

    @Test
    fun `When read events are disabled in the channel config Should propagate it to message items`() = runTest {
        val messagesState = MutableStateFlow(listOf(randomMessage()))
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState, config = Config(readEventsEnabled = false))
            .get()

        val messageItem = controller.messageListState.value.messageItems.filterIsInstance<MessageItemState>().first()
        messageItem.readEventsEnabled `should be equal to` false
    }

    @Test
    fun `When delivery events are disabled in the channel config Should propagate it to message items`() = runTest {
        val messagesState = MutableStateFlow(listOf(randomMessage()))
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState, config = Config(deliveryEventsEnabled = false))
            .get()

        val messageItem = controller.messageListState.value.messageItems.filterIsInstance<MessageItemState>().first()
        messageItem.deliveryEventsEnabled `should be equal to` false
    }

    @Test
    fun `When the channel type lists played marks Should enable them on message items`() = runTest {
        val messagesState = MutableStateFlow(listOf(randomMessage()))
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(
                messagesState = messagesState,
                config = Config(markTypes = listOf(MessageMark.TYPE_PLAYED)),
            )
            .get()

        val messageItem = controller.messageListState.value.messageItems.filterIsInstance<MessageItemState>().first()
        messageItem.playedMarksEnabled `should be equal to` true
    }

    @Test
    fun `When the channel type does not list played marks Should disable them on message items`() = runTest {
        val messagesState = MutableStateFlow(listOf(randomMessage()))
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState, config = Config(markTypes = listOf("other")))
            .get()

        val messageItem = controller.messageListState.value.messageItems.filterIsInstance<MessageItemState>().first()
        messageItem.playedMarksEnabled `should be equal to` false
    }

    @Test
    fun `When the channel has members Should propagate the member count to message items`() = runTest {
        val messagesState = MutableStateFlow(listOf(randomMessage()))
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState(messagesState = messagesState, membersCountState = MutableStateFlow(2))
            .get()

        val messageItem = controller.messageListState.value.messageItems.filterIsInstance<MessageItemState>().first()
        messageItem.channelMemberCount `should be equal to` 2
    }

    // footer visibility
    @Test
    fun `When footer visibility is with time difference When message is after specified time Show message footer`() =
        runTest {
            var message = 0
            val messages = randomMessageList(3) {
                message++
                randomMessage(createdAt = createDate(2022, 5, message))
            }
            val messagesState = MutableStateFlow(messages)
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState(messagesState = messagesState)
                .get(dateSeparatorHandler = { _, _ -> false })

            val dateSeparatorCount =
                controller.messageListState.value.messageItems.count { it is MessageItemState && it.showMessageFooter }

            dateSeparatorCount `should be equal to` 3
        }

    @Test
    fun `When repetitive markLastMessageRead calls appear only single API call should be sent`() = runTest {
        val chatClient: ChatClient = mock()
        val messages = arrayListOf(
            gateMessage(id = "1"),
            gateMessage(id = "2"),
            gateMessage(id = "3"),
        )
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(10)
        controller.markLastMessageRead()
        delay(10)
        controller.markLastMessageRead()
        delay(10)
        controller.markLastMessageRead()
        delay(10)
        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(1)).markRead(any(), any())
    }

    @Test
    fun `Given a channel not created yet When marking the last message read Should not invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(gateMessage(id = "1", user = user1)),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get(channelStateSource = uncreatedChannelStateSource())

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, never()).markRead(any(), any())
    }

    @Test
    fun `When current user's last message is COMPLETED markLastMessageRead should invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(gateMessage(id = "1", user = user1)),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        controller.lastSeenMessageId `should be equal to` "1"
    }

    @Test
    fun `When current user's last message is not COMPLETED markLastMessageRead should not invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(gateMessage(id = "1", user = user1, syncStatus = SyncStatus.IN_PROGRESS)),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(0)).markRead(any(), any())
        controller.lastSeenMessageId.shouldBeNull()
    }

    @Test
    fun `When an empty channel is not soft unread markLastMessageRead should not invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(read = MutableStateFlow(randomChannelUserRead(unreadMessages = 0)))
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(0)).markRead(any(), any())
    }

    @Test
    fun `When an empty channel is soft unread markLastMessageRead should invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(read = MutableStateFlow(randomChannelUserRead(unreadMessages = 0, softUnread = true)))
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
    }

    @Test
    fun `When a soft unread channel is still loading markLastMessageRead should not invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(
                read = MutableStateFlow(randomChannelUserRead(unreadMessages = 0, softUnread = true)),
                isLoadingMessages = true,
            )
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(0)).markRead(any(), any())
    }

    @Test
    fun `When a soft unread channel holds only our own ephemeral message markLastMessageRead should invoke markRead`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messagesState = MutableStateFlow(
                listOf(gateMessage(id = "1", user = user1, type = MessageType.EPHEMERAL)),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenMarkRead()
                .givenChannelState(
                    messagesState = messagesState,
                    read = MutableStateFlow(randomChannelUserRead(unreadMessages = 0, softUnread = true)),
                )
                .get()

            controller.markLastMessageRead()
            delay(1000)

            verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        }

    @Test
    fun `When a seen channel turns soft unread markLastMessageRead should not invoke markRead again`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messagesState = MutableStateFlow(listOf(gateMessage(id = "1")))
            val read = MutableStateFlow(randomChannelUserRead(unreadMessages = 0))
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenMarkRead()
                .givenChannelState(messagesState = messagesState, read = read)
                .get()

            controller.markLastMessageRead()
            delay(1000)
            read.value = read.value.copy(softUnread = true)
            controller.markLastMessageRead()
            delay(1000)

            // The mark set while the list shows the last message stays until a new message is seen or the channel is
            // opened again, so a list update does not clear it without the user doing anything.
            verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        }

    @Test
    fun `When the channel holds only our own rejected error echo markLastMessageRead should not invoke markRead`() =
        runTest {
            // A send into a frozen channel returns 201 with a type "error" echo which is stored
            // as COMPLETED, while the server keeps it out of its read state.
            val chatClient: ChatClient = mock()
            val messagesState = MutableStateFlow(
                listOf(gateMessage(id = "1", user = user1, type = MessageType.ERROR)),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenMarkRead()
                .givenChannelState(messagesState = messagesState)
                .get()

            controller.markLastMessageRead()
            delay(1000)

            verify(chatClient, times(0)).markRead(any(), any())
            controller.lastSeenMessageId.shouldBeNull()
        }

    @Test
    fun `When the channel holds only our own ephemeral message markLastMessageRead should not invoke markRead`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messagesState = MutableStateFlow(
                listOf(gateMessage(id = "1", user = user1, type = MessageType.EPHEMERAL)),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenMarkRead()
                .givenChannelState(messagesState = messagesState)
                .get()

            controller.markLastMessageRead()
            delay(1000)

            verify(chatClient, times(0)).markRead(any(), any())
            controller.lastSeenMessageId.shouldBeNull()
        }

    @Test
    fun `When a server-side message precedes our own error echo markLastMessageRead should invoke markRead`() = runTest {
        // The server has messages of its own to mark read, so it resolves the read state itself.
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(
                gateMessage(id = "1", user = user2),
                gateMessage(id = "2", user = user1, type = MessageType.ERROR),
            ),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        controller.lastSeenMessageId `should be equal to` "2"
    }

    @Test
    fun `When the channel holds only a silent message markLastMessageRead should not invoke markRead`() = runTest {
        // A silent message does not mark a channel unread, so the server has nothing to resolve.
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(gateMessage(id = "1", user = user2, silent = true)),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(0)).markRead(any(), any())
        controller.lastSeenMessageId.shouldBeNull()
    }

    @Test
    fun `When the channel holds only a shadowed message markLastMessageRead should not invoke markRead`() = runTest {
        // Defensive only: the server clears shadowed for the author, and ChannelStateImpl drops
        // other users' shadowed messages, so this state does not reach the list today.
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(gateMessage(id = "1", user = user1, shadowed = true)),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(0)).markRead(any(), any())
        controller.lastSeenMessageId.shouldBeNull()
    }

    @Test
    fun `When the channel holds only a deleted message markLastMessageRead should not invoke markRead`() = runTest {
        // The server drops a deleted message from its read state, so it has nothing to resolve.
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(gateMessage(id = "1", user = user2, deletedAt = randomDate())),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(0)).markRead(any(), any())
        controller.lastSeenMessageId.shouldBeNull()
    }

    @Test
    fun `When a message is deleted for the current user only markLastMessageRead should invoke markRead`() = runTest {
        // Deleted for me leaves the message in place for everyone else, so the server can still
        // resolve the read state.
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(gateMessage(id = "1", user = user2, deletedForMe = true)),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        controller.lastSeenMessageId `should be equal to` "1"
    }

    @Test
    fun `When a silent message follows a tracked one markLastMessageRead should invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(
                gateMessage(id = "1", user = user2),
                gateMessage(id = "2", user = user2, silent = true),
            ),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        controller.lastSeenMessageId `should be equal to` "2"
    }

    @Test
    fun `When the message list is empty markLastMessageRead should not invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = MutableStateFlow(emptyList()))
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(0)).markRead(any(), any())
        controller.lastSeenMessageId.shouldBeNull()
    }

    @Test
    fun `When an error message is followed by a synced one markLastMessageRead should invoke markRead`() = runTest {
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(
                gateMessage(id = "1", user = user1, type = MessageType.ERROR),
                gateMessage(id = "2", user = user1),
            ),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        controller.lastSeenMessageId `should be equal to` "2"
    }

    @Test
    fun `When peer's last message is not COMPLETED markLastMessageRead should still invoke markRead`() = runTest {
        // syncStatus is local-only and not on the wire. Peer messages inherit the data
        // class default — the gate must not block them on that.
        val chatClient: ChatClient = mock()
        val messagesState = MutableStateFlow(
            listOf(gateMessage(id = "1", user = user2, syncStatus = SyncStatus.IN_PROGRESS)),
        )
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(messagesState = messagesState)
            .get()

        controller.markLastMessageRead()
        delay(1000)

        verify(chatClient, times(1)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        controller.lastSeenMessageId `should be equal to` "1"
    }

    @Test
    fun `When channelData changes the updated Channel instance must be emitted`() = runTest {
        val chatClient: ChatClient = mock()
        val channelData = ChannelData(
            type = CHANNEL_TYPE,
            id = CHANNEL_ID,
        )
        val channelDataState = MutableStateFlow(channelData)
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(channelDataState = channelDataState)
            .get()

        delay(1000)

        channelDataState.value = channelData.copy(
            name = "channel_name",
            image = "http://new.image.jpg",
        )

        delay(1000)

        val channel = controller.channel.value
        channel.id `should be equal to` CHANNEL_ID
        channel.type `should be equal to` CHANNEL_TYPE
        channel.name `should be equal to` "channel_name"
        channel.image `should be equal to` "http://new.image.jpg"
    }

    @Test
    fun `When watcherCount changes the updated Channel instance must be emitted`() = runTest {
        val chatClient: ChatClient = mock()
        val watchersCountState = MutableStateFlow(2)
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(watchersCountState = watchersCountState)
            .get()

        delay(1000)

        watchersCountState.value = 4

        delay(1000)

        val channel = controller.channel.value
        channel.watcherCount `should be equal to` watchersCountState.value
    }

    @Test
    fun `When memberCount changes the updated Channel instance must be emitted`() = runTest {
        val chatClient: ChatClient = mock()
        val channelData = ChannelData(
            type = CHANNEL_TYPE,
            id = CHANNEL_ID,
            memberCount = 2,
        )
        val membersState = MutableStateFlow(listOf(randomMember(), randomMember()))
        val channelDataState = MutableStateFlow(channelData)
        val membersCountState = MutableStateFlow(2)
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(
                channelDataState = channelDataState,
                membersState = membersState,
                membersCountState = membersCountState,
            )
            .get()

        delay(1000)

        controller.channel.value.members.size `should be equal to` 2

        delay(1000)

        membersState.value = listOf(randomMember(), randomMember(), randomMember(), randomMember())

        delay(1000)

        controller.channel.value.members.size `should be equal to` 4

        membersCountState.value = 4

        delay(1000)

        controller.channel.value.members.size `should be equal to` 4
    }

    @Test
    fun `When member gets banned the updated Channel instance must be emitted`() = runTest {
        val chatClient: ChatClient = mock()
        val members = randomMembers(size = 2) {
            randomMember(banned = false, banExpires = null)
        }
        val channelData = ChannelData(
            type = CHANNEL_TYPE,
            id = CHANNEL_ID,
            memberCount = members.size,
        )

        val membersState = MutableStateFlow(members)
        val channelDataState = MutableStateFlow(channelData)
        val membersCountState = MutableStateFlow(members.size)
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(
                channelDataState = channelDataState,
                membersState = membersState,
                membersCountState = membersCountState,
            )
            .get()

        delay(1000)

        controller.channel.value.members.size `should be equal to` members.size
        controller.channel.value.members.forEach {
            it.banned.shouldBeFalse()
            it.banExpires.shouldBeNull()
        }

        delay(1000)

        membersState.value = members.map {
            it.copy(banned = true, banExpires = randomDate())
        }

        delay(1000)

        controller.channel.value.members.size `should be equal to` members.size
        controller.channel.value.members.forEach {
            it.banned.shouldBeTrue()
            it.banExpires.shouldNotBeNull()
        }
    }

    @Test
    fun `When system message arrives, markRead should be invoked for that channel`() = runTest {
        /* Given */
        val chatClient: ChatClient = mock()
        val members = randomMembers(size = 2) {
            randomMember(user = if (it % 2 == 0) user1 else user2)
        }
        val channelData = ChannelData(
            type = CHANNEL_TYPE,
            id = CHANNEL_ID,
            memberCount = members.size,
            createdBy = user1,
        )

        val messages = suspendableRandomMessageList(2) {
            nowMessage(author = user1, type = "regular", text = "regular_$it").also {
                delay(100L)
            }
        }
        val membersState = MutableStateFlow(members)
        val channelDataState = MutableStateFlow(channelData)
        val membersCountState = MutableStateFlow(members.size)
        val messagesState = MutableStateFlow(emptyList<Message>())
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(
                channelDataState = channelDataState,
                membersState = membersState,
                membersCountState = membersCountState,
                messagesState = messagesState,
            )
            .get()

        /* When */

        // 1 ==> simulate channel entering
        messagesState.emit(messages)
        controller.updateLastSeenMessage(messages.last())
        // wait for 1 sec to let controller.debouncer trigger markRead for the last message
        delay(1000)

        // 2 ==> simulate new system message arrival
        val newMessage = nowMessage(author = user1, type = "system", text = "system_${messages.size}")
        messagesState.emit(messages + newMessage)
        controller.updateLastSeenMessage(newMessage)
        // wait for 1 sec to let controller.debouncer trigger markRead for new system message
        delay(1000)

        /* Then */
        verify(chatClient, times(2)).markRead(eq(CHANNEL_TYPE), eq(CHANNEL_ID))
        controller.lastSeenMessageId `should be equal to` newMessage.id
    }

    @Test
    fun `When new message arrives, newMessageState should remain the same`() = runTest {
        /* Given */
        val chatClient: ChatClient = mock()
        val members = randomMembers(size = 2) {
            randomMember(user = if (it % 2 == 0) user1 else user2)
        }
        val channelData = ChannelData(
            type = CHANNEL_TYPE,
            id = CHANNEL_ID,
            memberCount = members.size,
            createdBy = user1,
        )

        val messages = suspendableRandomMessageList(2) {
            nowMessage(author = user1, type = "regular", text = "regular_$it").also {
                delay(100L)
            }
        }
        val membersState = MutableStateFlow(members)
        val channelDataState = MutableStateFlow(channelData)
        val membersCountState = MutableStateFlow(members.size)
        val messagesState = MutableStateFlow(emptyList<Message>())
        val typingState = MutableStateFlow(TypingEvent(CHANNEL_ID, emptyList()))
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelQuery()
            .givenMarkRead()
            .givenChannelState(
                channelDataState = channelDataState,
                membersState = membersState,
                membersCountState = membersCountState,
                messagesState = messagesState,
                typingState = typingState,
            )
            .get()

        /* When */

        // 1 ==> simulate channel entering
        messagesState.emit(messages)
        controller.updateLastSeenMessage(messages.last())

        // wait for 1 sec
        delay(1000)

        // 2 ==> simulate typing start event
        typingState.emit(TypingEvent(CHANNEL_ID, listOf(user2)))

        // 3 ==> simulate new system message arrival
        val newMessage = nowMessage(author = user2, type = "regular", text = "Last message")
        messagesState.emit(messages + newMessage)
        controller.updateLastSeenMessage(newMessage)

        // 4 ==> simulate typing stop event
        typingState.emit(TypingEvent(CHANNEL_ID, emptyList()))

        // wait for 1 sec
        delay(1000)

        /* Then */
        controller.messageListState.value.newMessageState `should be equal to` Other(newMessage.createdAt?.time)
    }

    @Test
    fun `When showSystemMessages is true, Then system messages should be shown`() = runTest {
        val messages = listOf(randomMessage(user = user1, type = MessageType.SYSTEM, deletedAt = null))
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .get(dateSeparatorHandler = { _, _ -> false }, showSystemMessages = true)

        val expectedMessageItems = messages.map(::SystemMessageItemState)
        controller.messageListState.value.messageItems `should be equal to` expectedMessageItems
    }

    @Test
    fun `When showSystemMessages is false, Then system messages should be hidden`() = runTest {
        val messages = listOf(
            randomMessage(user = user1, type = MessageType.SYSTEM, deletedAt = null, deletedForMe = false),
        )
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .get(dateSeparatorHandler = { _, _ -> false }, showSystemMessages = false)

        val expectedMessageItems = emptyList<MessageItemState>()
        controller.messageListState.value.messageItems `should be equal to` expectedMessageItems
    }

    @Test
    fun `When scroll to first unread message is called, and message is already loaded, Then message is focused`() =
        runTest {
            val user = randomUser()
            val messages = listOf(
                randomMessage(id = "last_read_message_id"),
                randomMessage(id = "first_unread_message_id"),
            )
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user,
                    lastReadMessageId = "last_read_message_id",
                ),
            )
            val messagesState = MutableStateFlow(messages)
            val controller = Fixture()
                .givenCurrentUser(user)
                .givenChannelState(
                    messagesState = messagesState,
                    read = channelRead,
                )
                .get(dateSeparatorHandler = { _, _ -> false })
            controller.scrollToFirstUnreadMessage()
            val items = controller.messageListState.value.messageItems
            val lastReadMessage = items.first() as MessageItemState
            val firstUnreadMessage = items.last() as MessageItemState
            lastReadMessage.message.id `should be equal to` "last_read_message_id"
            lastReadMessage.focusState `should be equal to` null
            firstUnreadMessage.message.id `should be equal to` "first_unread_message_id"
            firstUnreadMessage.focusState `should be equal to` MessageFocused
        }

    @Test
    fun `Show unread label, when unread message is loaded`() =
        runTest {
            val user = randomUser()
            val firstMessage = randomMessage(id = "last_read_message_id", deletedAt = null, deletedForMe = false)
            val messages = listOf(
                firstMessage,
                randomMessage(id = "first_unread_message_id", deletedAt = null, deletedForMe = false),
            )
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user,
                    lastReadMessageId = firstMessage.id,
                    unreadMessages = 1,
                ),
            )
            val messagesState = MutableStateFlow(messages)
            val controller = Fixture()
                .givenCurrentUser(user)
                .givenChannelState(
                    messagesState = messagesState,
                    read = channelRead,
                )
                .get()

            val unreadLabel = controller.unreadLabelState.value
            unreadLabel.`should not be null`()
            unreadLabel.lastReadMessageId `should be equal to` firstMessage.id
            unreadLabel.buttonVisibility.`should be true`()
        }

    @Test
    fun `Show unread label, when the read state arrives before the messages are loaded`() =
        runTest {
            val chatClient: ChatClient = mock()
            val messagesState = MutableStateFlow(emptyList<Message>())
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = "last_read_message_id",
                    unreadMessages = 2,
                ),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenMarkRead()
                .givenChannelState(
                    messagesState = messagesState,
                    read = channelRead,
                )
                .get()
            // The read state is processed while the message list is still empty,
            // so no label can be calculated yet.
            delay(1000)
            controller.unreadLabelState.value `should be equal to` null

            messagesState.value = listOf(
                randomMessage(
                    id = "last_read_message_id",
                    user = user1,
                    deletedAt = null,
                    deletedForMe = false,
                    silent = false,
                ),
                randomMessage(id = "unread_1", user = user2, deletedAt = null, deletedForMe = false, silent = false),
                randomMessage(
                    id = "unread_2",
                    user = user2,
                    syncStatus = SyncStatus.COMPLETED,
                    deletedAt = null,
                    deletedForMe = false,
                    silent = false,
                ),
            )
            controller.markLastMessageRead()
            delay(1000)

            controller.unreadLabelState.value.`should not be null`().unreadCount `should be equal to` 2
        }

    @Test
    fun `Keep unread label, when marking read zeroes the read state`() =
        runTest {
            val chatClient: ChatClient = mock()
            val lastReadMessage = randomMessage(
                id = "last_read_message_id",
                deletedAt = null,
                deletedForMe = false,
                silent = false,
            )
            val messages = listOf(
                lastReadMessage,
                randomMessage(
                    id = "first_unread_message_id",
                    user = user2,
                    syncStatus = SyncStatus.COMPLETED,
                    deletedAt = null,
                    deletedForMe = false,
                    silent = false,
                ),
            )
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    unreadMessages = 1,
                ),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenChannelState(
                    messagesState = MutableStateFlow(messages),
                    read = channelRead,
                )
                .get()

            // The state plugin zeroes the read state optimistically when marking read;
            // the label must already be computed when the mark-read call goes out.
            var labelWhenMarkingRead: MessageListController.UnreadLabel? = null
            whenever(chatClient.markRead(any(), any())) doAnswer {
                labelWhenMarkingRead = controller.unreadLabelState.value
                channelRead.value = channelRead.value.copy(
                    unreadMessages = 0,
                    lastRead = Date(),
                    lastReceivedEventDate = Date(),
                )
                Unit.asCall()
            }
            controller.markLastMessageRead()
            delay(1000)

            verify(chatClient, times(1)).markRead(any(), any())
            labelWhenMarkingRead.`should not be null`().unreadCount `should be equal to` 1
            controller.unreadLabelState.value.`should not be null`().unreadCount `should be equal to` 1
        }

    @Test
    fun `Update unread count, when marking unread keeps the last read message of the label`() =
        runTest {
            val chatClient: ChatClient = mock()
            val lastReadMessage = completedMessage(id = "last_read_message_id", user = user1, createdAt = Date(1_000))
            val firstUnreadMessage = completedMessage(id = "first_unread_message_id", user = user2, createdAt = Date(2_000))
            val secondUnreadMessage = completedMessage(id = "second_unread_message_id", user = user2, createdAt = Date(3_000))
            val messagesState = MutableStateFlow(listOf(lastReadMessage, firstUnreadMessage))
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    lastRead = Date(1_500),
                    unreadMessages = 1,
                ),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenChannelState(messagesState = messagesState, read = channelRead)
                .get()
            whenever(chatClient.markRead(any(), any())) doAnswer {
                channelRead.value = channelRead.value.copy(
                    lastReadMessageId = firstUnreadMessage.id,
                    lastRead = Date(2_500),
                    unreadMessages = 0,
                )
                Unit.asCall()
            }

            // The label is computed while only the first message from the other user is there.
            controller.markLastMessageRead()
            delay(1000)
            controller.unreadLabelState.value.`should not be null`().unreadCount `should be equal to` 1

            // The second message arrives, then the user marks the first one as unread, which puts
            // the read state back on the same last read message, read at its creation time.
            messagesState.value = listOf(lastReadMessage, firstUnreadMessage, secondUnreadMessage)
            channelRead.value = channelRead.value.copy(
                lastReadMessageId = lastReadMessage.id,
                lastRead = lastReadMessage.createdAt!!,
                unreadMessages = 2,
            )
            delay(1000)

            val unreadLabel = controller.unreadLabelState.value.`should not be null`()
            unreadLabel.lastReadMessageId `should be equal to` lastReadMessage.id
            unreadLabel.unreadCount `should be equal to` 2
        }

    @Test
    fun `Keep unread label hidden, when a message arrives after hiding it`() =
        runTest {
            val lastReadMessage = completedMessage(id = "last_read_message_id", user = user1, createdAt = Date(1_000))
            val unreadMessage = completedMessage(id = "unread_message_id", user = user2, createdAt = Date(2_000))
            val messagesState = MutableStateFlow(listOf(lastReadMessage, unreadMessage))
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    lastRead = Date(1_500),
                    unreadMessages = 1,
                ),
            )
            val controller = Fixture()
                .givenCurrentUser(user1)
                .givenChannelState(messagesState = messagesState, read = channelRead)
                .get()
            delay(1000)
            controller.unreadLabelState.value.`should not be null`()

            controller.hideUnreadSeparator()
            messagesState.value += completedMessage(id = "new_message_id", user = user2, createdAt = Date(3_000))
            channelRead.value = channelRead.value.copy(unreadMessages = 2)
            delay(1000)

            controller.unreadLabelState.value.shouldBeNull()
        }

    @Test
    fun `Keep unread count, when messages arrive after marking read`() =
        runTest {
            val chatClient: ChatClient = mock()
            val lastReadMessage = completedMessage(id = "last_read_message_id", user = user1, createdAt = Date(1_000))
            val unreadMessages = List(3) { index ->
                completedMessage(id = "unread_message_id_$index", user = user2, createdAt = Date(2_000L + index))
            }
            val messagesState = MutableStateFlow(listOf(lastReadMessage) + unreadMessages)
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    lastRead = Date(1_500),
                    unreadMessages = 3,
                ),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenChannelState(messagesState = messagesState, read = channelRead)
                .get()
            // The state plugin zeroes the count optimistically, keeping the rest of the read state.
            whenever(chatClient.markRead(any(), any())) doAnswer {
                channelRead.value = channelRead.value.copy(unreadMessages = 0)
                Unit.asCall()
            }

            controller.markLastMessageRead()
            delay(1000)
            controller.unreadLabelState.value.`should not be null`().unreadCount `should be equal to` 3

            // Messages arrive before the server moves the read state.
            messagesState.value += List(2) { index ->
                completedMessage(id = "new_message_id_$index", user = user2, createdAt = Date(3_000L + index))
            }
            channelRead.value = channelRead.value.copy(unreadMessages = 2)
            delay(1000)

            controller.unreadLabelState.value.`should not be null`().unreadCount `should be equal to` 3
        }

    @Test
    fun `Show no unread label, when messages arrive while the channel is open`() =
        runTest {
            val chatClient: ChatClient = mock()
            val lastReadMessage = completedMessage(id = "last_read_message_id", user = user2, createdAt = Date(1_000))
            val messagesState = MutableStateFlow(listOf(lastReadMessage))
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    lastRead = Date(1_500),
                    unreadMessages = 0,
                ),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenChannelState(messagesState = messagesState, read = channelRead)
                .get()
            // Marking read moves the read state to the newest message, as the server does.
            whenever(chatClient.markRead(any(), any())) doAnswer {
                val newestMessage = messagesState.value.last()
                channelRead.value = channelRead.value.copy(
                    lastReadMessageId = newestMessage.id,
                    lastRead = Date(newestMessage.createdAt!!.time + 500),
                    unreadMessages = 0,
                )
                Unit.asCall()
            }
            delay(1000)

            repeat(2) { index ->
                // A message from another user arrives and raises the count, then the list reads it.
                messagesState.value += completedMessage(
                    id = "new_message_id_$index",
                    user = user2,
                    createdAt = Date(2_000L + index * 1_000),
                )
                channelRead.value = channelRead.value.copy(unreadMessages = 1)
                delay(1000)
                controller.markLastMessageRead()
                delay(1000)

                controller.unreadLabelState.value.shouldBeNull()
            }
            verify(chatClient, times(2)).markRead(any(), any())
        }

    @Test
    fun `Show no unread label, when the server read arrives together with a newer message`() =
        runTest {
            val chatClient: ChatClient = mock()
            val lastReadMessage = completedMessage(id = "last_read_message_id", user = user2, createdAt = Date(1_000))
            val messagesState = MutableStateFlow(listOf(lastReadMessage))
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    lastRead = Date(1_500),
                    unreadMessages = 0,
                ),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenMarkRead()
                .givenChannelState(messagesState = messagesState, read = channelRead)
                .get()
            delay(1000)
            val seenMessage = completedMessage(id = "seen_message_id", user = user2, createdAt = Date(2_000))
            messagesState.value += seenMessage
            channelRead.value = channelRead.value.copy(unreadMessages = 1)
            controller.markLastMessageRead()
            delay(1000)

            // The server marks read up to a message the list has not shown yet, and its read state comes in
            // together with the message after it.
            val markedMessage = completedMessage(id = "marked_message_id", user = user2, createdAt = Date(3_000))
            messagesState.value += listOf(
                markedMessage,
                completedMessage(id = "new_message_id", user = user2, createdAt = Date(4_000)),
            )
            channelRead.value = channelRead.value.copy(
                lastReadMessageId = markedMessage.id,
                lastRead = Date(3_500),
                unreadMessages = 1,
            )
            delay(1000)

            controller.unreadLabelState.value.shouldBeNull()
        }

    @Test
    fun `Show unread label, when a message after the last marked read is marked unread`() =
        runTest {
            val lastReadMessage = completedMessage(id = "last_read_message_id", user = user2, createdAt = Date(1_000))
            val messagesState = MutableStateFlow(listOf(lastReadMessage))
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    lastRead = Date(1_500),
                    unreadMessages = 0,
                ),
            )
            val controller = Fixture()
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenMarkRead()
                .givenMarkMessageUnread()
                .givenChannelState(messagesState = messagesState, read = channelRead)
                .get()
            delay(1000)
            val seenMessage = completedMessage(id = "seen_message_id", user = user2, createdAt = Date(2_000))
            messagesState.value += seenMessage
            controller.markLastMessageRead()
            delay(1000)
            val newMessage = completedMessage(id = "new_message_id", user = user2, createdAt = Date(3_000))
            messagesState.value += newMessage

            controller.markUnread(newMessage)
            channelRead.value = channelRead.value.copy(
                lastReadMessageId = seenMessage.id,
                lastRead = Date(2_500),
                unreadMessages = 1,
            )
            delay(1000)

            controller.unreadLabelState.value.`should not be null`().lastReadMessageId `should be equal to` seenMessage.id
        }

    @Test
    fun `Show unread label, when a cached read with nothing unread is followed by the server read`() =
        runTest {
            val chatClient: ChatClient = mock()
            val lastReadMessage = completedMessage(id = "last_read_message_id", user = user2, createdAt = Date(1_000))
            val messagesState = MutableStateFlow(listOf(lastReadMessage))
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    lastRead = Date(1_500),
                    unreadMessages = 0,
                ),
            )
            val loadedFromServer = MutableStateFlow(false)
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenMarkRead()
                .givenChannelState(
                    messagesState = messagesState,
                    read = channelRead,
                    loadedFromServer = loadedFromServer,
                )
                .get()
            delay(1000)

            // The server response brings two messages at the same read position.
            channelRead.value = channelRead.value.copy(unreadMessages = 2)
            messagesState.value = listOf(
                lastReadMessage,
                completedMessage(id = "unread_1", user = user2, createdAt = Date(2_000)),
                completedMessage(id = "unread_2", user = user2, createdAt = Date(3_000)),
            )
            loadedFromServer.value = true
            controller.markLastMessageRead()
            delay(1000)

            controller.unreadLabelState.value.`should not be null`().unreadCount `should be equal to` 2
        }

    @Test
    fun `Show no unread label, when a message arrives after the server confirms the cached read`() =
        runTest {
            val chatClient: ChatClient = mock()
            val lastReadMessage = completedMessage(id = "last_read_message_id", user = user2, createdAt = Date(1_000))
            val messagesState = MutableStateFlow(listOf(lastReadMessage))
            val channelRead = MutableStateFlow(
                randomChannelUserRead(
                    user = user1,
                    lastReadMessageId = lastReadMessage.id,
                    lastRead = Date(1_500),
                    unreadMessages = 0,
                ),
            )
            val loadedFromServer = MutableStateFlow(false)
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser(user1)
                .givenChannelQuery()
                .givenChannelState(
                    messagesState = messagesState,
                    read = channelRead,
                    loadedFromServer = loadedFromServer,
                )
                .get()
            delay(1000)

            // The server response leaves the read state as it was.
            loadedFromServer.value = true
            delay(1000)
            messagesState.value += completedMessage(id = "new_message_id", user = user2, createdAt = Date(2_000))
            channelRead.value = channelRead.value.copy(unreadMessages = 1)
            delay(1000)

            controller.unreadLabelState.value.shouldBeNull()
        }

    private fun completedMessage(id: String, user: User, createdAt: Date) = randomMessage(
        id = id,
        user = user,
        createdAt = createdAt,
        syncStatus = SyncStatus.COMPLETED,
        deletedAt = null,
        deletedForMe = false,
        silent = false,
    )

    @Test
    fun `Show unread label, when message is marked as unread`() =
        runTest {
            val user = randomUser()
            val lastReadMessage = randomMessage(id = "last_read_message_id")
            val messages = listOf(
                lastReadMessage,
                randomMessage(id = "first_unread_message_id"),
            )
            val channelUserRead = MutableStateFlow<ChannelUserRead?>(null)
            val messagesState = MutableStateFlow(messages)
            val controller = Fixture()
                .givenCurrentUser(user)
                .givenChannelState(
                    messagesState = messagesState,
                    read = channelUserRead,
                )
                .givenMarkMessageUnread()
                .get()

            controller.markUnread(lastReadMessage)
            channelUserRead.emit(
                randomChannelUserRead(
                    user = user,
                    lastReadMessageId = lastReadMessage.id,
                    unreadMessages = 1,
                ),
            )

            val unreadLabel = controller.unreadLabelState.value
            unreadLabel.`should not be null`()
            unreadLabel.lastReadMessageId `should be equal to` lastReadMessage.id
            unreadLabel.buttonVisibility.`should be false`()
        }

    @Test
    fun `Show unread label, when read state update arrives after markUnread succeeds`() = runTest {
        val user = randomUser()
        val messageA = randomMessage(id = "message_a")
        val messageB = randomMessage(id = "message_b")
        val messageC = randomMessage(id = "message_c")
        val messages = listOf(messageA, messageB, messageC)
        // Channel starts fully read: read state points to the last message
        val channelUserRead = MutableStateFlow(
            randomChannelUserRead(
                user = user,
                lastReadMessageId = messageC.id,
                unreadMessages = 0,
            ),
        )
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture()
            .givenCurrentUser(user)
            .givenChannelState(messagesState = messagesState, read = channelUserRead)
            .givenMarkMessageUnread()
            .get()

        // Verify no unread label initially
        controller.unreadLabelState.value.shouldBeNull()

        // User marks messageB as unread: API succeeds but the server event hasn't arrived yet
        controller.markUnread(messageB)

        // The stale read state (still pointing to messageC) should not produce a label
        controller.unreadLabelState.value.shouldBeNull()

        // Now the server event arrives and updates the read state
        channelUserRead.emit(
            randomChannelUserRead(
                user = user,
                lastReadMessageId = messageA.id,
                unreadMessages = 2,
            ),
        )

        // The unread label should now be visible
        val unreadLabel = controller.unreadLabelState.value
        unreadLabel.`should not be null`()
        unreadLabel.lastReadMessageId `should be equal to` messageA.id
    }

    @Test
    fun `When deleting message with playing audio, audio is stopped before deletion`() = runTest {
        val messageId = randomString()
        val audioRecording = randomAttachment(type = AttachmentType.AUDIO_RECORDING)
        val messages = listOf(
            randomMessage(id = messageId, attachments = listOf(audioRecording)),
        )
        val messagesState = MutableStateFlow(messages)
        val audioPlayer = mock<AudioPlayer>().apply {
            whenever(currentState) doReturn AudioState.PLAYING
            whenever(currentPlayingId) doReturn audioRecording.audioHash
        }
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenAudioPlayer(audioPlayer)
            .givenDeleteMessage(callFrom { messages.first() })
            .get()
        controller.deleteMessage(messages.first())
        verify(audioPlayer).pause()
    }

    @Test
    fun `When deleting message with a playing audio file, audio is stopped before deletion`() = runTest {
        val messageId = randomString()
        val audioFile = randomAttachment(type = AttachmentType.AUDIO)
        val messages = listOf(
            randomMessage(id = messageId, attachments = listOf(audioFile)),
        )
        val messagesState = MutableStateFlow(messages)
        val audioPlayer = mock<AudioPlayer>().apply {
            whenever(currentState) doReturn AudioState.PLAYING
            whenever(currentPlayingId) doReturn audioFile.audioHash
        }
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenAudioPlayer(audioPlayer)
            .givenDeleteMessage(callFrom { messages.first() })
            .get()
        controller.deleteMessage(messages.first())
        verify(audioPlayer).pause()
    }

    @Test
    fun `When deleting message with not playing audio, audio is not stopped before deletion`() = runTest {
        val messageId = randomString()
        val audioRecording = randomAttachment(type = AttachmentType.AUDIO_RECORDING)
        val messages = listOf(randomMessage(id = messageId, attachments = listOf(audioRecording)))
        val messagesState = MutableStateFlow(messages)

        val audioPlayer = mock<AudioPlayer>().apply {
            whenever(currentState) doReturn AudioState.IDLE
            whenever(currentPlayingId) doReturn audioRecording.audioHash
        }

        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenAudioPlayer(audioPlayer)
            .givenDeleteMessage(callFrom { messages.first() })
            .get()
        controller.deleteMessage(messages.first())
        verify(audioPlayer, times(0)).pause()
    }

    @Test
    fun `When deleting message with audio attachment, and different audio is playing, audio is not stopped before deletion`() =
        runTest {
            val messageId = randomString()
            val audioRecording = randomAttachment(type = AttachmentType.AUDIO_RECORDING)
            val messages = listOf(randomMessage(id = messageId, attachments = listOf(audioRecording)))
            val messagesState = MutableStateFlow(messages)

            val audioPlayer = mock<AudioPlayer>().apply {
                whenever(currentState) doReturn AudioState.PLAYING
                whenever(currentPlayingId) doReturn randomAttachment().audioHash
            }

            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelState(messagesState = messagesState)
                .givenAudioPlayer(audioPlayer)
                .givenDeleteMessage(callFrom { messages.first() })
                .get()
            controller.deleteMessage(messages.first())
            verify(audioPlayer, times(0)).pause()
        }

    @Test
    fun `When deleting message without attachments, audio is not stopped before deletion`() = runTest {
        val messageId = randomString()
        val messages = listOf(randomMessage(id = messageId))
        val messagesState = MutableStateFlow(messages)
        val audioPlayer = mock<AudioPlayer>().apply {
            whenever(currentState) doReturn AudioState.PLAYING
            whenever(currentPlayingId) doReturn randomInt()
        }
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenAudioPlayer(audioPlayer)
            .givenDeleteMessage(callFrom { messages.first() })
            .get()
        controller.deleteMessage(messages.first())
        verify(audioPlayer, times(0)).pause()
    }

    @Test
    fun `When Delete is picked after the delete window, the event is emitted and no confirmation is shown`() =
        runTest {
            val message = randomMessage(
                user = user1,
                type = MessageType.REGULAR,
                syncStatus = SyncStatus.COMPLETED,
                createdAt = Date(System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)),
                moderation = null,
                moderationDetails = null,
            )
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelState(
                    channelDataState = MutableStateFlow(
                        ChannelData(
                            type = CHANNEL_TYPE,
                            id = CHANNEL_ID,
                            ownCapabilities = setOf(ChannelCapabilities.DELETE_OWN_MESSAGE),
                        ),
                    ),
                    config = Config(messageDeleteWindow = 60),
                )
                .get()

            controller.performMessageAction(Delete(message))

            controller.messageActions.value.none { it is Delete } `should be equal to` true
            (controller.errorEvents.value is MessageListController.ErrorEvent.MessageDeleteWindowExpiredError) `should be equal to`
                true
        }

    @Test
    fun `When Delete is picked inside the delete window, the confirmation is shown`() = runTest {
        val message = randomMessage(
            user = user1,
            type = MessageType.REGULAR,
            syncStatus = SyncStatus.COMPLETED,
            createdAt = Date(),
            moderation = null,
            moderationDetails = null,
        )
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState(config = Config(messageDeleteWindow = 60))
            .get()

        controller.performMessageAction(Delete(message))

        controller.messageActions.value `should be equal to` setOf(Delete(message))
        controller.errorEvents.value.shouldBeNull()
    }

    @Test
    fun `When the server refuses a delete after the delete window, the event is emitted`() = runTest {
        val message = randomMessage(syncStatus = SyncStatus.COMPLETED, createdAt = Date())
        val windowExpired = Error.NetworkError(message = "expired", serverErrorCode = 142, statusCode = 403)
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState()
            .givenAudioPlayer(mock())
            .givenDeleteMessage(windowExpired.asCall())
            .get()

        controller.deleteMessage(message)

        controller.errorEvents.value `should be equal to`
            MessageListController.ErrorEvent.MessageDeleteWindowExpiredError(windowExpired)
    }

    @Test
    fun `When calling pauseAudioRecordingAttachments, audioPlayer is invoked`() = runTest {
        val audioPlayer = mock<AudioPlayer>()
        val messagesState = MutableStateFlow(emptyList<Message>())
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenAudioPlayer(audioPlayer)
            .get()
        controller.pauseAudioRecordingAttachments()
        verify(audioPlayer).pause()
    }

    @Test
    fun `When calling castVote, ChannelClient castPollVote is invoked`() = runTest {
        val messageId = randomString()
        val pollId = randomString()
        val option = randomOption()
        val messagesState = MutableStateFlow(emptyList<Message>())
        val chatClient = mock<ChatClient>()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenCastVote(callFrom { randomPollVote() })
            .get()
        controller.castVote(messageId, pollId, option)

        verify(chatClient).castPollVote(messageId, pollId, option.id)
    }

    @Test
    fun `When pinMessage fails without a network, no errorEvent is emitted`() = runTest {
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState()
            .givenNetworkAvailable(false)
            .givenPinMessage(TestCall(Result.Failure(networkFailure())))
            .get()

        controller.pinMessage(randomMessage())

        controller.errorEvents.value.shouldBeNull()
    }

    @Test
    fun `When pinMessage fails with a network, errorEvent is emitted`() = runTest {
        val error = networkFailure()
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState()
            .givenNetworkAvailable(true)
            .givenPinMessage(TestCall(Result.Failure(error)))
            .get()

        controller.pinMessage(randomMessage())

        controller.errorEvents.value `should be equal to` MessageListController.ErrorEvent.PinMessageError(error)
    }

    @Test
    fun `When unpinMessage fails without a network, no errorEvent is emitted`() = runTest {
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelState()
            .givenNetworkAvailable(false)
            .givenUnpinMessage(TestCall(Result.Failure(networkFailure())))
            .get()

        controller.unpinMessage(randomMessage())

        controller.errorEvents.value.shouldBeNull()
    }

    private fun networkFailure() = Error.NetworkError(
        message = "offline",
        serverErrorCode = ChatErrorCode.NETWORK_FAILED.code,
        statusCode = -1,
        cause = IOException("offline"),
    )

    @Test
    fun `When castVote fails, errorEvent is emitted`() = runTest {
        val messageId = randomString()
        val pollId = randomString()
        val option = randomOption()
        val messagesState = MutableStateFlow(emptyList<Message>())
        val error = Error.GenericError("error")
        val chatClient = mock<ChatClient>()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenCastVote(TestCall(Result.Failure(error)))
            .get()
        controller.castVote(messageId, pollId, option)

        val expectedEvent = MessageListController.ErrorEvent.PollCastingVoteError(error)
        controller.errorEvents.value `should be equal to` expectedEvent
    }

    @Test
    fun `When calling removeVote, ChannelClient removePollVote is invoked`() = runTest {
        val messageId = randomString()
        val pollId = randomString()
        val vote = randomPollVote()
        val messagesState = MutableStateFlow(emptyList<Message>())
        val chatClient = mock<ChatClient>()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenRemoveVote(callFrom { randomPollVote() })
            .get()
        controller.removeVote(messageId, pollId, vote)

        verify(chatClient).removePollVote(messageId, pollId, vote.id)
    }

    @Test
    fun `When removeVote fails, errorEvent is emitted`() = runTest {
        val messageId = randomString()
        val pollId = randomString()
        val vote = randomPollVote()
        val messagesState = MutableStateFlow(emptyList<Message>())
        val error = Error.GenericError("error")
        val chatClient = mock<ChatClient>()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenRemoveVote(TestCall(Result.Failure(error)))
            .get()
        controller.removeVote(messageId, pollId, vote)

        val expectedEvent = MessageListController.ErrorEvent.PollRemovingVoteError(error)
        controller.errorEvents.value `should be equal to` expectedEvent
    }

    @Test
    fun `When calling addPollOption, ChatClient createPollOption is invoked`() = runTest {
        val poll = randomPoll()
        val optionText = randomString()
        val chatClient = mock<ChatClient>()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelState(messagesState = MutableStateFlow(emptyList()))
            .givenCreatePollOption(callFrom { PollOption(text = optionText) })
            .get()
        controller.addPollOption(poll = poll, option = optionText)

        verify(chatClient).createPollOption(poll.id, PollOption(text = optionText))
    }

    @Test
    fun `When toggleOriginalText, the message translation is toggled`() = runTest {
        val messageId = randomString()
        val message = randomMessage(
            id = messageId,
            text = "Original text",
            i18n = mapOf("fr" to "Texte original"),
        )
        val user = randomUser(language = "fr")
        val controller = Fixture()
            .givenCurrentUser(user)
            .givenChannelState(messagesState = MutableStateFlow(listOf(message)))
            .get(dateSeparatorHandler = { _, _ -> false })
        controller.messageListState.test {
            // Verify messageItem.showOriginalText is false initially
            val initialState = awaitItem()
            val initialMessageItem = initialState.messageItems.first() as MessageItemState
            Assertions.assertFalse(initialMessageItem.showOriginalText)
            // Toggle original text
            controller.toggleOriginalText(messageId)
            // Verify messageItem.showOriginalText is true after toggling
            val toggledState = awaitItem()
            val toggledMessageItem = toggledState.messageItems.first() as MessageItemState
            Assertions.assertTrue(toggledMessageItem.showOriginalText)
            // Toggle original text again
            controller.toggleOriginalText(messageId)
            // Verify messageItem.showOriginalText is false after toggling again
            val toggledBackState = awaitItem()
            val toggledBackMessageItem = toggledBackState.messageItems.first() as MessageItemState
            Assertions.assertFalse(toggledBackMessageItem.showOriginalText)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When hideUnreadSeparator is called, unread label state is set to null`() = runTest {
        val user = randomUser()
        val firstMessage = randomMessage(id = "last_read_message_id", deletedAt = null, deletedForMe = false)
        val messages = listOf(
            firstMessage,
            randomMessage(id = "first_unread_message_id", deletedAt = null, deletedForMe = false),
        )
        val channelRead = MutableStateFlow(
            randomChannelUserRead(
                user = user,
                lastReadMessageId = firstMessage.id,
                unreadMessages = 1,
            ),
        )
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture()
            .givenCurrentUser(user)
            .givenChannelState(
                messagesState = messagesState,
                read = channelRead,
            )
            .get()

        // Verify unread label is initially visible
        val unreadLabel = controller.unreadLabelState.value
        unreadLabel.shouldNotBeNull()

        // Hide the unread label
        controller.hideUnreadSeparator()

        // Verify unread label state is now null
        controller.unreadLabelState.value.shouldBeNull()
    }

    @Test
    fun `When disableUnreadLabelButton is called, buttonVisibility stays false across read updates`() = runTest {
        val user = randomUser()
        val firstMessage = randomMessage(id = "last_read_message_id", deletedAt = null, deletedForMe = false)
        val secondMessage = randomMessage(id = "first_unread_message_id", deletedAt = null, deletedForMe = false)
        val messages = listOf(firstMessage, secondMessage)
        val channelRead = MutableStateFlow(
            randomChannelUserRead(
                user = user,
                lastReadMessageId = firstMessage.id,
                unreadMessages = 1,
            ),
        )
        val messagesState = MutableStateFlow(messages)
        val controller = Fixture()
            .givenCurrentUser(user)
            .givenChannelState(
                messagesState = messagesState,
                read = channelRead,
            )
            .get()

        // Sanity: the unread label is published with the button visible.
        controller.unreadLabelState.value.shouldNotBeNull()
        controller.unreadLabelState.value?.buttonVisibility?.`should be true`()

        controller.disableUnreadLabelButton()

        // The simulated auto-read after a scroll: lastReadMessageId moves forward.
        channelRead.emit(
            randomChannelUserRead(
                user = user,
                lastReadMessageId = secondMessage.id,
                unreadMessages = 0,
            ),
        )

        // The recomputed label must keep buttonVisibility false; otherwise the pill returns
        // immediately after the user dismisses or scrolls.
        val unreadLabelAfterRead = controller.unreadLabelState.value
        unreadLabelAfterRead.shouldNotBeNull()
        unreadLabelAfterRead.buttonVisibility.`should be false`()
    }

    @Test
    fun `When reactToMessage is called with skipPush set to true, sendReaction is invoked with skipPush true`() =
        runTest {
            val messageId = randomString()
            val reactionType = "love"
            val reaction = randomReaction(messageId = messageId, type = reactionType)
            val message = randomMessage(id = messageId, ownReactions = emptyList())
            val messagesState = MutableStateFlow(listOf(message))
            val chatClient = mock<ChatClient>()
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelState(messagesState = messagesState)
                .givenSendReaction(callFrom { reaction })
                .get()

            controller.reactToMessage(reaction, message, skipPush = true)

            verify(chatClient).sendReaction(
                enforceUnique = false,
                reaction = reaction,
                cid = CID,
                skipPush = true,
            )
        }

    @Test
    fun `When reactToMessage is called with default skipPush value, sendReaction is invoked with skipPush false`() =
        runTest {
            val messageId = randomString()
            val reactionType = "love"
            val reaction = randomReaction(messageId = messageId, type = reactionType)
            val message = randomMessage(id = messageId, ownReactions = emptyList())
            val messagesState = MutableStateFlow(listOf(message))
            val chatClient = mock<ChatClient>()
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelState(messagesState = messagesState)
                .givenSendReaction(callFrom { reaction })
                .get()

            controller.reactToMessage(reaction, message)

            verify(chatClient).sendReaction(
                enforceUnique = false,
                reaction = reaction,
                cid = CID,
                skipPush = false,
            )
        }

    @Test
    fun `When reactToMessage is called for existing reaction, deleteReaction is invoked`() = runTest {
        val messageId = randomString()
        val reactionType = "love"
        val reaction = randomReaction(messageId = messageId, type = reactionType)
        val existingReaction = randomReaction(messageId = messageId, type = reactionType)
        val message = randomMessage(id = messageId, ownReactions = listOf(existingReaction))
        val messagesState = MutableStateFlow(listOf(message))
        val chatClient = mock<ChatClient>()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenDeleteReaction(callFrom { message })
            .get()

        controller.reactToMessage(reaction, message)

        verify(chatClient).deleteReaction(
            messageId = messageId,
            reactionType = reactionType,
            cid = CID,
        )
    }

    @Test
    fun `When reactToMessage fails to send reaction, error is logged but no exception is thrown`() = runTest {
        val messageId = randomString()
        val reactionType = "love"
        val reaction = randomReaction(messageId = messageId, type = reactionType)
        val message = randomMessage(id = messageId, ownReactions = emptyList())
        val messagesState = MutableStateFlow(listOf(message))
        val error = Error.GenericError("Failed to send reaction")
        val chatClient = mock<ChatClient>()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenSendReaction(TestCall(Result.Failure(error)))
            .get()

        // Should not throw exception
        controller.reactToMessage(reaction, message)

        verify(chatClient).sendReaction(
            enforceUnique = false,
            reaction = reaction,
            cid = CID,
            skipPush = false,
        )
    }

    @Test
    fun `When reactToMessage fails to delete reaction, error is logged but no exception is thrown`() = runTest {
        val messageId = randomString()
        val reactionType = "love"
        val reaction = randomReaction(messageId = messageId, type = reactionType)
        val existingReaction = randomReaction(messageId = messageId, type = reactionType)
        val message = randomMessage(id = messageId, ownReactions = listOf(existingReaction))
        val messagesState = MutableStateFlow(listOf(message))
        val error = Error.GenericError("Failed to delete reaction")
        val chatClient = mock<ChatClient>()
        val controller = Fixture(chatClient = chatClient)
            .givenCurrentUser()
            .givenChannelState(messagesState = messagesState)
            .givenDeleteReaction(TestCall(Result.Failure(error)))
            .get()

        // Should not throw exception
        controller.reactToMessage(reaction, message)

        verify(chatClient).deleteReaction(
            messageId = messageId,
            reactionType = reactionType,
            cid = CID,
        )
    }

    @Test
    fun `Given thread mode When users type in the channel and in the thread Should report only the thread typers`() =
        runTest {
            val parentMessage = randomMessage()
            val channelTyper = randomUser()
            val threadTyper = randomUser()
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = emptyList(),
                typing = MutableStateFlow(TypingEvent(CHANNEL_ID, listOf(threadTyper))),
            )
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState(typingState = MutableStateFlow(TypingEvent(CHANNEL_ID, listOf(channelTyper))))
                .givenThreadState(threadState)
                .givenGetReplies()
                .get()
            controller.typingUsers.value `should be equal to` listOf(channelTyper)

            controller.enterThreadMode(parentMessage)

            controller.typingUsers.value `should be equal to` listOf(threadTyper)
        }

    @Test
    fun `Given the newest thread page is not loaded When the bottom end is reached Should load newer replies`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val replies = randomMessageList(3)
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = replies,
                endOfNewerMessages = MutableStateFlow(false),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .givenGetNewerReplies()
                .get()
            controller.enterThreadMode(parentMessage)

            controller.loadNewerMessages(baseMessageId = randomString())

            verify(chatClient).getNewerReplies(
                parentId = parentMessage.id,
                limit = MessageListController.DEFAULT_MESSAGES_LIMIT,
                lastId = replies.last().id,
            )
        }

    @Test
    fun `Given the newest thread page is loaded When the bottom end is reached Should not load newer replies`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = randomMessageList(3),
                endOfNewerMessages = MutableStateFlow(true),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .givenGetNewerReplies()
                .get()
            controller.enterThreadMode(parentMessage)

            controller.loadNewerMessages(baseMessageId = randomString())

            verify(chatClient, never()).getNewerReplies(any(), any(), anyOrNull())
        }

    @Test
    fun `Given the newest channel page is loaded When scrolling to the bottom Should scroll without loading`() =
        runTest {
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .get()
            var scrolled = false

            controller.scrollToBottom { scrolled = true }

            scrolled.shouldBeTrue()
        }

    @Test
    fun `Given a jump page without the newest replies When scrolling to the bottom Should load them before scrolling`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = randomMessageList(3),
                endOfNewerMessages = MutableStateFlow(false),
                isJumpPage = true,
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .get()
            controller.enterThreadMode(parentMessage)
            clearInvocations(chatClient)
            var scrolled = false

            controller.scrollToBottom { scrolled = true }

            verify(chatClient).getReplies(parentMessage.id, MessageListController.DEFAULT_MESSAGES_LIMIT)
            scrolled.shouldBeTrue()
        }

    @Test
    fun `Given no jump page and replies left to load When scrolling to the bottom Should scroll without loading`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = randomMessageList(3),
                endOfNewerMessages = MutableStateFlow(false),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .get()
            controller.enterThreadMode(parentMessage)
            clearInvocations(chatClient)
            var scrolled = false

            controller.scrollToBottom { scrolled = true }

            verify(chatClient, never()).getReplies(any(), any())
            scrolled.shouldBeTrue()
        }

    @Test
    fun `Given a jump page When loading the newest replies fails on scroll to the bottom Should still scroll`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = randomMessageList(3),
                endOfNewerMessages = MutableStateFlow(false),
                isJumpPage = true,
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .get()
            controller.enterThreadMode(parentMessage)
            whenever(chatClient.getReplies(any(), any())) doReturn Error.GenericError("").asCall<List<Message>>()
            var scrolled = false

            controller.scrollToBottom { scrolled = true }

            scrolled.shouldBeTrue()
        }

    @Test
    fun `Given the older-to-newer order after a jump When the top is reached Should load older replies`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val replies = randomMessageList(3)
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = replies,
                isJumpPage = true,
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetNewerReplies()
                .givenGetRepliesMore()
                .get(threadLoadOrderOlderToNewer = true)
            controller.enterThreadMode(parentMessage)

            controller.loadOlderMessages()

            verify(chatClient).getRepliesMore(
                messageId = parentMessage.id,
                firstId = replies.first().id,
                limit = MessageListController.DEFAULT_MESSAGES_LIMIT,
            )
        }

    @Test
    fun `Given the older-to-newer order without a jump When the top is reached Should not load older replies`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = randomMessageList(3),
                oldestInThread = null,
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetNewerReplies()
                .givenGetRepliesMore()
                .get(threadLoadOrderOlderToNewer = true)
            controller.enterThreadMode(parentMessage)

            controller.loadOlderMessages()

            verify(chatClient, never()).getRepliesMore(any(), any(), any())
        }

    @Test
    fun `Given a channel not created yet When loading older messages Should not query the channel`() = runTest {
        val controller = Fixture()
            .givenCurrentUser()
            .givenChannelQuery()
            .givenChannelState()
            .get(channelStateSource = uncreatedChannelStateSource())
        val page: Call<Channel> = mock()

        withOlderMessagesPage(page) {
            controller.loadOlderMessages()
        }

        verifyBlocking(page, never()) { await() }
        controller.messageListState.value.isLoadingOlderMessages.shouldBeFalse()
    }

    @Test
    fun `Given the older page fails When loading older messages Should report the failure as the loading ends`() =
        runTest {
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .get()

            withOlderMessagesPage(Error.GenericError("").asCall()) {
                controller.loadOlderMessages()
            }

            controller.messageListState.value.isLoadingOlderMessages.shouldBeFalse()
            controller.messageListState.value.loadingOlderMessagesError.shouldBeTrue()
        }

    @Test
    fun `Given the older page loads after a failure When loading older messages Should clear the failure`() =
        runTest {
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .get()
            withOlderMessagesPage(Error.GenericError("").asCall()) {
                controller.loadOlderMessages()
            }

            withOlderMessagesPage(Channel().asCall()) {
                controller.loadOlderMessages()
            }

            controller.messageListState.value.loadingOlderMessagesError.shouldBeFalse()
        }

    @Test
    fun `Given the channel state ends the load first When the older page is pending Should keep loading`() =
        runTest {
            val loadingOlderMessages = MutableStateFlow(false)
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState(loadingOlderMessages = loadingOlderMessages)
                .get()
            val result = CompletableDeferred<Result<Channel>>()
            val pendingPage = CoroutineCall(testCoroutines.scope) { result.await() }

            withOlderMessagesPage(pendingPage) {
                controller.loadOlderMessages()
                loadingOlderMessages.value = true
                loadingOlderMessages.value = false

                controller.messageListState.value.isLoadingOlderMessages.shouldBeTrue()
                controller.messageListState.value.loadingOlderMessagesError.shouldBeFalse()

                result.complete(Result.Failure(Error.GenericError("")))
            }

            controller.messageListState.value.isLoadingOlderMessages.shouldBeFalse()
            controller.messageListState.value.loadingOlderMessagesError.shouldBeTrue()
        }

    @Test
    fun `Given the older thread page fails When loading older replies Should report the failure as the loading ends`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(mockThreadState(parentMessage = parentMessage, messages = randomMessageList(3)))
                .givenGetReplies()
                .get()
            whenever(chatClient.getRepliesMore(any(), any(), any())) doReturn
                Error.GenericError("").asCall<List<Message>>()
            controller.enterThreadMode(parentMessage)

            controller.loadOlderMessages()

            controller.threadListState.value.isLoadingOlderMessages.shouldBeFalse()
            controller.threadListState.value.loadingOlderMessagesError.shouldBeTrue()
        }

    @Test
    fun `Given the older thread page is pending When switching to another thread Should not report its failure`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(mockThreadState(parentMessage = parentMessage, messages = randomMessageList(3)))
                .givenGetReplies()
                .get()
            var callback: Call.Callback<List<Message>>? = null
            val call = mock<Call<List<Message>>> {
                on { enqueue(any()) } doAnswer { callback = it.getArgument(0) }
            }
            whenever(chatClient.getRepliesMore(any(), any(), any())) doReturn call
            controller.enterThreadMode(parentMessage)
            controller.loadOlderMessages()

            controller.enterThreadMode(randomMessage())
            callback.shouldNotBeNull().onResult(Result.Failure(Error.GenericError("")))

            controller.threadListState.value.isLoadingOlderMessages.shouldBeFalse()
            controller.threadListState.value.loadingOlderMessagesError.shouldBeFalse()
        }

    @Test
    fun `Given the newest thread page is loaded When scrolling to the bottom Should scroll without loading`() =
        runTest {
            val chatClient = mock<ChatClient>()
            val parentMessage = randomMessage()
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = randomMessageList(3),
                endOfNewerMessages = MutableStateFlow(true),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .get()
            controller.enterThreadMode(parentMessage)
            clearInvocations(chatClient)
            var scrolled = false

            controller.scrollToBottom { scrolled = true }

            verify(chatClient, never()).getReplies(any(), any())
            scrolled.shouldBeTrue()
        }

    @Test
    fun `Given a thread When the newer end of the thread changes Should mirror it in the thread list state`() =
        runTest {
            val parentMessage = randomMessage()
            val endOfNewerMessages = MutableStateFlow(false)
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = randomMessageList(3),
                endOfNewerMessages = endOfNewerMessages,
            )
            val controller = Fixture()
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .get()
            controller.enterThreadMode(parentMessage)

            controller.threadListState.value.endOfNewMessagesReached.shouldBeFalse()

            endOfNewerMessages.value = true

            controller.threadListState.value.endOfNewMessagesReached.shouldBeTrue()
        }

    @Test
    fun `Given a thread message is not loaded When scrolling to it Should load the replies page around it`() =
        runTest {
            val chatClient = mockChatClientWithCoroutineScopes()
            val parentMessage = randomMessage()
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = randomMessageList(3),
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .givenGetRepliesAround()
                .get()
            controller.enterThreadMode(parentMessage)
            val targetMessageId = randomString()

            controller.scrollToMessage(messageId = targetMessageId, parentMessageId = parentMessage.id)

            verify(chatClient).getRepliesAround(
                parentId = parentMessage.id,
                aroundId = targetMessageId,
                limit = MessageListController.DEFAULT_MESSAGES_LIMIT,
            )
        }

    @Test
    fun `Given a thread message is loaded When scrolling to it Should not load the replies page around it`() =
        runTest {
            val chatClient = mockChatClientWithCoroutineScopes()
            val parentMessage = randomMessage()
            val replies = randomMessageList(3)
            val threadState = mockThreadState(
                parentMessage = parentMessage,
                messages = replies,
            )
            val controller = Fixture(chatClient = chatClient)
                .givenCurrentUser()
                .givenChannelQuery()
                .givenChannelState()
                .givenThreadState(threadState)
                .givenGetReplies()
                .givenGetRepliesAround()
                .get()
            controller.enterThreadMode(parentMessage)

            controller.scrollToMessage(messageId = replies.first().id, parentMessageId = parentMessage.id)

            verify(chatClient, never()).getRepliesAround(any(), any(), any())
        }

    /**
     * A [ChatClient] mock whose scope-returning members (like the internal scope inheritance used
     * by the ChatClient state extensions) return a real [CoroutineScope] instead of null, so
     * extension functions that build calls on top of the client can run against the mock.
     */
    private fun mockChatClientWithCoroutineScopes(): ChatClient = mock(
        defaultAnswer = { invocation ->
            if (invocation.method.returnType == CoroutineScope::class.java) {
                CoroutineScope(Dispatchers.Unconfined)
            } else {
                Answers.RETURNS_DEFAULTS.answer(invocation)
            }
        },
    )

    private fun mockThreadState(
        parentMessage: Message,
        messages: List<Message>,
        endOfNewerMessages: MutableStateFlow<Boolean> = MutableStateFlow(false),
        isJumpPage: Boolean = false,
        oldestInThread: Message? = messages.firstOrNull(),
        typing: MutableStateFlow<TypingEvent> = MutableStateFlow(TypingEvent(CHANNEL_ID, emptyList())),
    ): ThreadState = mock {
        on { it.parentId } doReturn parentMessage.id
        on { it.messages } doReturn MutableStateFlow(messages)
        on { it.loading } doReturn MutableStateFlow(false)
        on { it.endOfOlderMessages } doReturn MutableStateFlow(false)
        on { it.endOfNewerMessages } doReturn endOfNewerMessages
        on { it.oldestInThread } doReturn MutableStateFlow(oldestInThread)
        on { it.isJumpPage } doReturn isJumpPage
        on { it.newestInThread } doReturn MutableStateFlow(messages.lastOrNull())
        on { it.typing } doReturn typing
    }

    private class Fixture(
        private val chatClient: ChatClient = mock(),
        private val cid: String = CID,
        chatClientConfig: ChatClientConfig = ChatClientConfig(),
    ) {
        private val clientState: ClientState = mock()
        private val stateRegistry: StateRegistry = mock()
        private val globalState: GlobalState = mock()
        private val channelState: ChannelState = mock()
        private val statePlugin: StatePlugin = mock()

        init {
            val statePluginFactory: StreamStatePluginFactory = mock()
            whenever(statePlugin.resolveDependency(eq(StateRegistry::class))) doReturn stateRegistry
            whenever(statePluginFactory.resolveDependency(eq(ChatClientConfig::class))) doReturn chatClientConfig
            whenever(chatClient.plugins) doReturn listOf(statePlugin)
            whenever(chatClient.pluginFactories) doReturn listOf(statePluginFactory)
            whenever(chatClient.clientState) doReturn clientState
            whenever(statePlugin.resolveDependency(eq(GlobalState::class))) doReturn globalState
        }

        fun givenCurrentUser(currentUser: User = user1) = apply {
            whenever(clientState.user) doReturn MutableStateFlow(currentUser)
            whenever(clientState.initializationState) doReturn MutableStateFlow(InitializationState.COMPLETE)
            whenever(chatClient.awaitInitializationState(any())) doReturn InitializationState.COMPLETE
        }

        fun givenUncachedMessage(message: Message) = apply {
            // The logic registry is internal to the client module: an empty mock makes both cache lookups miss.
            whenever(statePlugin.resolveDependency(argThat<KClass<Any>> { simpleName == "LogicRegistry" })) doAnswer {
                Mockito.mock(it.getArgument<KClass<*>>(0).java)
            }
            whenever(chatClient.inheritScope(any())) doReturn testCoroutines.scope
            whenever(chatClient.getMessage(message.id)) doReturn message.asCall()
        }

        fun givenDisconnectAndReconnectWhileResolvingThreadState() = apply {
            val initializationState = MutableStateFlow(InitializationState.COMPLETE)
            whenever(clientState.initializationState) doReturn initializationState
            var resolutions = 0
            whenever(chatClient.awaitInitializationState(any())) doAnswer {
                // The two cache lookups of the parent message resolve first; the thread state lookup then sees
                // the disconnect, and every later lookup sees the reconnected client.
                resolutions++
                initializationState.value = when (resolutions) {
                    3 -> InitializationState.NOT_INITIALIZED
                    else -> InitializationState.COMPLETE
                }
                initializationState.value
            }
        }

        fun givenChannelQuery(channel: Channel = Channel()) = apply {
            whenever(chatClient.queryChannel(any(), any(), any(), any())) doReturn channel.asCall()
        }

        fun givenNetworkAvailable(isAvailable: Boolean) = apply {
            whenever(clientState.isNetworkAvailable) doReturn isAvailable
        }

        fun givenPinMessage(call: Call<Message>) = apply {
            whenever(chatClient.pinMessage(any(), anyOrNull<Date>())) doReturn call
        }

        fun givenUnpinMessage(call: Call<Message>) = apply {
            whenever(chatClient.unpinMessage(any())) doReturn call
        }

        fun givenMarkRead() = apply {
            whenever(chatClient.markRead(any(), any())) doReturn Unit.asCall()
        }

        fun givenMarkMessageRead() = apply {
            whenever(chatClient.markMessageRead(any(), any(), any())) doReturn Unit.asCall()
        }

        fun givenMarkMessageUnread() = apply {
            whenever(chatClient.markUnread(any(), any(), any<String>())) doReturn Unit.asCall()
        }

        fun givenDeleteMessage(message: Call<Message>) = apply {
            whenever(chatClient.deleteMessage(any(), any())) doReturn message
        }

        fun givenChannelState(
            channelDataState: StateFlow<ChannelData> = MutableStateFlow(
                ChannelData(
                    type = CHANNEL_TYPE,
                    id = CHANNEL_ID,
                ),
            ),
            messagesState: StateFlow<List<Message>> = MutableStateFlow(emptyList()),
            pinnedMessagesState: StateFlow<List<Message>> = MutableStateFlow(emptyList()),
            membersState: StateFlow<List<Member>> = MutableStateFlow(emptyList()),
            membersCountState: StateFlow<Int> = MutableStateFlow(0),
            watchersState: StateFlow<List<User>> = MutableStateFlow(emptyList()),
            watchersCountState: StateFlow<Int> = MutableStateFlow(0),
            typingUsers: List<User> = listOf(),
            typingState: StateFlow<TypingEvent> = MutableStateFlow(TypingEvent(cid, typingUsers)),
            read: StateFlow<ChannelUserRead?> = MutableStateFlow(randomChannelUserRead(lastReadMessageId = null)),
            config: Config = Config(),
            loadingOlderMessages: StateFlow<Boolean> = MutableStateFlow(false),
            loadedFromServer: StateFlow<Boolean> = MutableStateFlow(true),
            isLoadingMessages: Boolean = false,
        ) = apply {
            whenever(channelState.cid) doReturn CID
            whenever(channelState.channelData) doReturn channelDataState
            whenever(channelState.channelConfig) doReturn MutableStateFlow(config)
            whenever(channelState.members) doReturn membersState
            whenever(channelState.membersCount) doReturn membersCountState
            whenever(channelState.watchers) doReturn watchersState
            whenever(channelState.watcherCount) doReturn watchersCountState
            whenever(channelState.messages) doReturn messagesState
            whenever(channelState.pinnedMessages) doReturn pinnedMessagesState
            whenever(channelState.messagesState) doReturn if (isLoadingMessages) {
                MutableStateFlow(MessagesState.Loading)
            } else {
                messagesState.map { messages ->
                    MessagesState.Result(messages)
                }.stateIn(testCoroutines.scope, SharingStarted.Eagerly, MessagesState.Result(emptyList()))
            }
            whenever(channelState.typing) doReturn typingState
            whenever(channelState.reads) doReturn MutableStateFlow(listOf())
            whenever(channelState.read) doReturn read
            whenever(channelState.loadedFromServer) doReturn loadedFromServer
            whenever(channelState.endOfOlderMessages) doReturn MutableStateFlow(false)
            whenever(channelState.endOfNewerMessages) doReturn MutableStateFlow(true)
            whenever(channelState.unreadCount) doReturn MutableStateFlow(0)
            whenever(channelState.insideSearch) doReturn MutableStateFlow(false)
            whenever(channelState.loadingNewerMessages) doReturn MutableStateFlow(false)
            whenever(channelState.loadingOlderMessages) doReturn loadingOlderMessages
            whenever(channelState.hidden) doReturn MutableStateFlow(false)
            whenever(channelState.toChannel()) doAnswer {
                channelState.convertToChannel()
            }
            whenever(stateRegistry.channel(any(), any())) doReturn channelState
        }

        fun givenThreadState(threadState: ThreadState) = apply {
            whenever(stateRegistry.thread(any())) doReturn threadState
        }

        fun givenGetReplies(replies: List<Message> = emptyList()) = apply {
            whenever(chatClient.getReplies(any(), any())) doReturn replies.asCall()
        }

        fun givenGetNewerReplies(replies: List<Message> = emptyList()) = apply {
            whenever(chatClient.getNewerReplies(any(), any(), anyOrNull())) doReturn replies.asCall()
        }

        fun givenGetRepliesMore(replies: List<Message> = emptyList()) = apply {
            whenever(chatClient.getRepliesMore(any(), any(), any())) doReturn replies.asCall()
        }

        fun givenGetRepliesAround(replies: List<Message> = emptyList()) = apply {
            whenever(chatClient.getRepliesAround(any(), any(), any())) doReturn replies.asCall()
        }

        fun givenAudioPlayer(audioPlayer: AudioPlayer) = apply {
            whenever(chatClient.audioPlayer) doReturn audioPlayer
        }

        fun givenCastVote(vote: Call<Vote>) = apply {
            whenever(chatClient.castPollVote(any(), any(), optionId = any())) doReturn vote
        }

        fun givenRemoveVote(vote: Call<Vote>) = apply {
            whenever(chatClient.removePollVote(any(), any(), voteId = any())) doReturn vote
        }

        fun givenCreatePollOption(option: Call<PollOption>) = apply {
            whenever(chatClient.createPollOption(any(), any())) doReturn option
        }

        fun givenSendReaction(reaction: Call<Reaction>) = apply {
            whenever(chatClient.sendReaction(any(), any(), any(), any())) doReturn reaction
        }

        fun givenDeleteReaction(message: Call<Message>) = apply {
            whenever(chatClient.deleteReaction(any(), any(), any())) doReturn message
        }

        fun get(
            dateSeparatorHandler: DateSeparatorHandler = DateSeparatorHandler.getDefaultDateSeparatorHandler(),
            showSystemMessages: Boolean = true,
            threadLoadOrderOlderToNewer: Boolean = false,
            parentMessageId: String? = null,
            messageId: String? = null,
            channelStateSource: ChannelStateSource? = null,
        ): MessageListController {
            return MessageListController(
                cid = cid,
                chatClient = chatClient,
                parentMessageId = parentMessageId,
                messageId = messageId,
                clipboardHandler = mock(),
                dateSeparatorHandler = dateSeparatorHandler,
                showSystemMessages = showSystemMessages,
                threadLoadOrderOlderToNewer = threadLoadOrderOlderToNewer,
                channelState = MutableStateFlow(channelState),
                channelStateSource = channelStateSource,
            )
        }
    }

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()

        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "123"
        private const val CID = "messaging:123"

        private val user1 = User(id = "Jc", name = "Jc Miñarro")
        private val user2 = User(id = "NotJc", name = "Not Jc Miñarro")

        /**
         * Runs [block] with `ChatClient.loadOlderMessages` returning [page]. The extension resolves the state
         * plugin's internal channel logic, which these tests can't provide.
         */
        private inline fun withOlderMessagesPage(page: Call<Channel>, block: () -> Unit) {
            Mockito.mockStatic(
                Class.forName("io.getstream.chat.android.client.api.state.ChatClientExtensions"),
                Answers.CALLS_REAL_METHODS,
            ).use { extensions ->
                extensions.`when`<Call<Channel>> { any<ChatClient>().loadOlderMessages(any(), any()) }
                    .thenReturn(page)
                block()
            }
        }

        private fun uncreatedChannelStateSource(): ChannelStateSource = mock {
            on { isChannelCreated } doReturn MutableStateFlow(false)
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun nowDate() = Date(testCoroutines.dispatcher.scheduler.currentTime)

        /**
         * A message for the mark-read gate, tracked by the server's read state unless a field is
         * overridden. [randomMessage] randomises `silent`, `deletedAt` and `deletedForMe`, so every
         * field the gate reads is pinned here and each test overrides only the one it covers.
         */
        private fun gateMessage(
            id: String = randomString(),
            user: User = randomUser(),
            type: String = MessageType.REGULAR,
            syncStatus: SyncStatus = SyncStatus.COMPLETED,
            silent: Boolean = false,
            shadowed: Boolean = false,
            deletedAt: Date? = null,
            deletedForMe: Boolean = false,
        ) = randomMessage(
            id = id,
            user = user,
            type = type,
            syncStatus = syncStatus,
            silent = silent,
            shadowed = shadowed,
            deletedAt = deletedAt,
            deletedForMe = deletedForMe,
        )

        private fun nowMessage(
            author: User,
            type: String,
            text: String = randomString(),
            syncStatus: SyncStatus = SyncStatus.COMPLETED,
        ): Message {
            val nowDate = nowDate()
            return randomMessage(
                user = author,
                type = type,
                text = text,
                syncStatus = syncStatus,
                // randomMessage randomises silent and deletedAt, which the mark-read gate keys on.
                silent = false,
                createdAt = nowDate,
                updatedAt = nowDate,
                deletedAt = null,
                createdLocallyAt = null,
                updatedLocallyAt = null,
            )
        }

        private fun ChannelState.convertToChannel(): Channel {
            val channelData = channelData.value

            val messages = messages.value
            val members = members.value
            val watchers = watchers.value
            val reads = reads.value
            val watcherCount = watcherCount.value
            val insideSearch = insideSearch.value

            val channel = channelData.toChannel(
                messages,
                emptyList(),
                members,
                reads,
                watchers,
                watcherCount,
                insideSearch,
            )
            return channel.copy(
                config = channelConfig.value,
                hidden = hidden.value,
                isInsideSearch = insideSearch,
            )
        }
    }
}
