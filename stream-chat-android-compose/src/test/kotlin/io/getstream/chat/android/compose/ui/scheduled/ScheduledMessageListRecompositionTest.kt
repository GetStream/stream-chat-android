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

package io.getstream.chat.android.compose.ui.scheduled

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.compose.ui.theme.ChannelAvatarParams
import io.getstream.chat.android.compose.ui.theme.ChatComponentFactory
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.ScheduledMessageStatus
import io.getstream.chat.android.ui.common.state.scheduled.ScheduledMessageItemState
import io.getstream.chat.android.ui.common.state.scheduled.ScheduledMessageListState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class ScheduledMessageListRecompositionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `a new list state recomposes only the scheduled messages that changed`() {
        val messages = List(3) { index -> Message(id = "message-$index", cid = cid(index), text = "Message $index") }
        var state by mutableStateOf(listState(messages))
        val compositions = mutableMapOf<String, Int>()
        val factory = object : ChatComponentFactory {
            // Each scheduled message draws one channel avatar, so this counts the item's recompositions.
            @Composable
            override fun ChannelAvatar(params: ChannelAvatarParams) {
                SideEffect { compositions.merge(params.channel.cid, 1, Int::plus) }
                super.ChannelAvatar(params)
            }
        }
        composeTestRule.setContent {
            ChatTheme(componentFactory = factory) {
                ScheduledMessageListContent(state = state, currentUser = null, onItemClick = {}, onRetryClick = {})
            }
        }
        composeTestRule.waitForIdle()
        val initial = compositions.toMap()
        assertEquals(List(3, ::cid).toSet(), initial.keys)

        // Equal but new instances for the unchanged messages, as the controller emits them.
        state = listState(messages.map { if (it.id == "message-1") it.copy(text = "Edited") else it.copy() })
        composeTestRule.waitForIdle()

        assertEquals(initial[cid(0)], compositions[cid(0)])
        assertEquals(initial[cid(2)], compositions[cid(2)])
        assertTrue(compositions.getValue(cid(1)) > initial.getValue(cid(1)))
    }

    private fun listState(messages: List<Message>) = ScheduledMessageListState(
        items = messages.map { message ->
            val channel = Channel(type = "messaging", id = message.cid.substringAfter(':'), name = message.cid)
            ScheduledMessageItemState(
                scheduledMessage = ScheduledMessage(
                    id = message.id,
                    cid = message.cid,
                    channel = null,
                    message = message,
                    scheduledAt = SCHEDULED_AT,
                    status = ScheduledMessageStatus.Scheduled,
                    failure = null,
                    createdAt = SCHEDULED_AT,
                    updatedAt = SCHEDULED_AT,
                ),
                channel = channel,
                quotedMessage = null,
                actions = emptyList(),
            )
        },
        isLoading = false,
    )

    private fun cid(index: Int) = "messaging:channel-$index"

    private companion object {
        val SCHEDULED_AT = Date(1_900_000_000_000L)
    }
}
