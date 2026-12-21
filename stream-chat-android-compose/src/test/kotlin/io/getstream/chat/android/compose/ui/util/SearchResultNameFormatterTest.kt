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

package io.getstream.chat.android.compose.ui.util

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.compose.state.channels.list.ItemState
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class SearchResultNameFormatterTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `the title names the channel of the message`() {
        assertEquals("Maya Ross in Design", title(channelName = "Design"))
    }

    @Test
    fun `the title of a message whose channel has an empty name is the sender only`() {
        assertEquals("Maya Ross", title(channelName = ""))
    }

    @Test
    fun `the title of a message whose channel has a blank name is the sender only`() {
        assertEquals("Maya Ross", title(channelName = " "))
    }

    @Test
    fun `the title of a message without a channel name is the sender only`() {
        assertEquals("Maya Ross", title(channelName = null))
    }

    private fun title(channelName: String?): String {
        val message = Message(
            id = "message",
            user = User(id = "maya", name = "Maya Ross"),
            channelInfo = ChannelInfo(cid = "messaging:design", name = channelName, memberCount = 5),
        )
        var title = ""
        composeTestRule.setContent {
            ChatTheme {
                title = ChatTheme.searchResultNameFormatter
                    .formatMessageTitle(ItemState.SearchResultItemState(message = message), currentUser = null)
                    .text
            }
        }
        composeTestRule.waitForIdle()
        return title
    }
}
