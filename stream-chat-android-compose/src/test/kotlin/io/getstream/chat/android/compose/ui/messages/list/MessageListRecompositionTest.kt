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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChatComponentFactory
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.MessageContainerParams
import io.getstream.chat.android.compose.ui.theme.MessageItemParams
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import io.getstream.chat.android.previewdata.PreviewUserData
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessageListState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class MessageListRecompositionTest : MockedChatClientTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `a new list state recomposes only the messages that changed`() {
        val threadClicks = mutableListOf<Message>()
        assertOnlyChangedMessageRecomposes { state ->
            // A caller-supplied factory, as the screen passes: the default one hides a recreated item lambda.
            MessageList(
                currentState = state,
                messageItemParams = { item -> MessageItemParams(item, onThreadClick = { threadClicks += it }) },
            )
        }
    }

    private fun assertOnlyChangedMessageRecomposes(content: @Composable (MessageListState) -> Unit) {
        val currentUser = PreviewUserData.user1
        val messages = List(3) { index ->
            Message(
                id = "message-$index",
                text = "Message $index",
                user = currentUser,
                createdAt = Date(BASE_TIME + index * MINUTE),
            )
        }
        var state by mutableStateOf(listState(messages, currentUser))
        val compositions = mutableMapOf<String, Int>()
        val factory = object : ChatComponentFactory {
            @Composable
            override fun MessageContainer(params: MessageContainerParams) {
                SideEffect { compositions.merge(params.messageItem.message.id, 1, Int::plus) }
                super.MessageContainer(params)
            }
        }
        composeTestRule.setContent {
            ChatTheme(componentFactory = factory) {
                content(state)
            }
        }
        composeTestRule.waitForIdle()
        val initial = compositions.toMap()
        assertEquals(messages.map(Message::id).toSet(), initial.keys)

        // Equal but new instances for the unchanged messages, as the controller emits them.
        state = listState(
            messages.map { if (it.id == "message-1") it.copy(text = "Edited") else it.copy() },
            currentUser,
        )
        composeTestRule.waitForIdle()

        assertEquals(initial["message-0"], compositions["message-0"])
        assertEquals(initial["message-2"], compositions["message-2"])
        assertTrue(compositions.getValue("message-1") > initial.getValue("message-1"))
    }

    private fun listState(messages: List<Message>, currentUser: User) = MessageListState(
        messageItems = messages.reversed().map { message ->
            MessageItemState(
                message = message,
                currentUser = currentUser,
                isMine = true,
                ownCapabilities = emptySet(),
            )
        },
        endOfNewMessagesReached = true,
        endOfOldMessagesReached = true,
        currentUser = currentUser,
    )

    private companion object {
        const val BASE_TIME = 1_700_000_000_000L
        const val MINUTE = 60_000L
    }
}
