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

package io.getstream.chat.android.compose.ui.messages.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.util.extensions.toSet
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessageListState
import io.getstream.chat.android.ui.common.state.messages.list.MyOwn
import io.getstream.chat.android.ui.common.state.messages.list.Other
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class MessagesAutoScrollTest : MockedChatClientTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var messagesLazyListState: MessagesLazyListState
    private lateinit var scope: CoroutineScope
    private val currentUser = User(id = "me")
    private val otherUser = User(id = "other")
    private var nextMessageIndex = 0
    private var scrolledToBottomCalls = 0
    private var state by mutableStateOf(MessageListState())

    @Before
    fun prepare() {
        whenever(mockClientState.user) doReturn MutableStateFlow(randomUser())
        whenever(mockClientState.connectionState) doReturn MutableStateFlow(ConnectionState.Connected)
    }

    @Test
    fun `a burst from another user at the bottom keeps the newest message in view`() {
        setMessages(messageCount = LONG_LIST_SIZE)

        receive(count = 5, from = otherUser)

        assertNewestMessageInView()
    }

    @Test
    fun `repeated bursts from another user at the bottom keep the newest message in view`() {
        setMessages(messageCount = LONG_LIST_SIZE)

        repeat(times = 4) { receive(count = 3, from = otherUser) }

        assertNewestMessageInView()
    }

    @Test
    fun `a burst of thread replies at the bottom keeps the newest reply in view`() {
        setMessages(messageCount = LONG_LIST_SIZE, parentMessageId = "parent")

        repeat(times = 3) { receive(count = 3, from = otherUser) }

        assertNewestMessageInView()
    }

    @Test
    fun `each burst from another user at the bottom reports the list as scrolled to the bottom`() {
        setMessages(messageCount = LONG_LIST_SIZE)
        val callsBefore = scrolledToBottomCalls

        repeat(times = 3) { receive(count = 3, from = otherUser) }

        assertEquals(callsBefore + 3, scrolledToBottomCalls)
    }

    @Test
    fun `a burst from another user while scrolled up does not report the list as scrolled to the bottom`() {
        setMessages(messageCount = LONG_LIST_SIZE)
        scrollTo(index = SCROLLED_UP_INDEX)
        val callsBefore = scrolledToBottomCalls

        receive(count = 5, from = otherUser)

        assertEquals(callsBefore, scrolledToBottomCalls)
    }

    @Test
    fun `a single message from another user near the bottom scrolls it into view`() {
        setMessages(messageCount = LONG_LIST_SIZE)
        scrollTo(index = 1)

        receive(count = 1, from = otherUser)

        assertNewestMessageInView()
    }

    @Test
    fun `a burst from another user while scrolled up keeps the position`() {
        setMessages(messageCount = LONG_LIST_SIZE)
        scrollTo(index = SCROLLED_UP_INDEX)
        val anchor = firstVisiblePosition()

        receive(count = 5, from = otherUser)

        assertEquals(anchor, positionOf(anchor.first))
    }

    @Test
    fun `an own message while scrolled up scrolls to the bottom`() {
        setMessages(messageCount = LONG_LIST_SIZE)
        scrollTo(index = SCROLLED_UP_INDEX)

        receive(count = 1, from = currentUser)

        assertNewestMessageInView()
    }

    @Test
    fun `a newer page reaching the newest messages keeps the position`() {
        setMessages(messageCount = LONG_LIST_SIZE, endOfNewMessagesReached = false)
        val anchor = firstVisiblePosition()

        receive(count = 5, from = otherUser, endOfNewMessagesReached = true)

        assertEquals(anchor, positionOf(anchor.first))
    }

    private fun messageItem(user: User) = nextMessageIndex++.let { index ->
        MessageItemState(
            message = Message(id = "m$index", text = "Message $index", user = user),
            isMine = user == currentUser,
            currentUser = currentUser,
            ownCapabilities = ChannelCapabilities.toSet(),
        )
    }

    private fun receive(count: Int, from: User, endOfNewMessagesReached: Boolean = true) {
        composeTestRule.runOnIdle {
            val newItems = List(count) { messageItem(from) }.reversed()
            val ts = (newItems.first() as MessageItemState).message.id.removePrefix("m").toLong()
            state = state.copy(
                messageItems = newItems + state.messageItems,
                endOfNewMessagesReached = endOfNewMessagesReached,
                newMessageState = if (from == currentUser) MyOwn(ts) else Other(ts),
            )
        }
        composeTestRule.waitForIdle()
    }

    private fun setMessages(
        messageCount: Int,
        endOfNewMessagesReached: Boolean = true,
        parentMessageId: String? = null,
    ) {
        state = MessageListState(
            messageItems = List(messageCount) { messageItem(otherUser) }.reversed(),
            endOfNewMessagesReached = endOfNewMessagesReached,
            parentMessageId = parentMessageId,
        )
        composeTestRule.setContent {
            ChatTheme {
                messagesLazyListState = MessagesLazyListState(rememberLazyListState())
                scope = rememberCoroutineScope()
                Box(modifier = Modifier.size(width = 300.dp, height = 600.dp)) {
                    Messages(
                        messagesState = state,
                        messagesLazyListState = messagesLazyListState,
                        onMessagesStartReached = {},
                        onLastVisibleMessageChanged = {},
                        onScrolledToBottom = { scrolledToBottomCalls++ },
                        onMessagesEndReached = {},
                        onScrollToBottom = {},
                        itemModifier = { _, _ -> Modifier },
                        itemContent = { Box(modifier = Modifier.fillMaxWidth().height(ITEM_HEIGHT_DP.dp)) },
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun scrollTo(index: Int) {
        composeTestRule.runOnIdle {
            scope.launch { messagesLazyListState.lazyListState.scrollToItem(index) }
        }
        composeTestRule.waitForIdle()
    }

    private fun firstVisiblePosition(): Pair<Any, Int> = composeTestRule.runOnIdle {
        val lazyListState = messagesLazyListState.lazyListState
        val item = lazyListState.layoutInfo.visibleItemsInfo.first { it.index == lazyListState.firstVisibleItemIndex }
        item.key to item.offset
    }

    private fun positionOf(key: Any): Pair<Any, Int>? = composeTestRule.runOnIdle {
        messagesLazyListState.lazyListState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == key }
            ?.let { it.key to it.offset }
    }

    private fun assertNewestMessageInView() {
        composeTestRule.runOnIdle {
            val lazyListState = messagesLazyListState.lazyListState
            assertFalse(lazyListState.canScrollBackward)
            assertEquals(state.messageItems.first().id, lazyListState.layoutInfo.visibleItemsInfo.first().key)
        }
    }

    private companion object {
        const val LONG_LIST_SIZE = 50
        const val ITEM_HEIGHT_DP = 50
        const val SCROLLED_UP_INDEX = 10
    }
}
