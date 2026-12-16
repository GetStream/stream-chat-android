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

package io.getstream.chat.android.ui.utils.extensions

import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.previewdata.PreviewChannelData
import io.getstream.chat.android.previewdata.PreviewUserData
import io.getstream.chat.android.ui.ChatUI
import io.getstream.chat.android.ui.helper.CurrentUserProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Date

internal class ChannelListPreviewMessageTest {

    @Before
    fun setUp() {
        ChatUI.currentUserProvider = CurrentUserProvider { PreviewUserData.user1 }
    }

    @Test
    fun `a deleted newest message is the preview`() {
        val deleted = message("deleted", createdAt = 2_000, deletedAt = 3_000)

        assertEquals(deleted, channel(message("older", createdAt = 1_000), deleted).getChannelListPreviewMessage())
    }

    @Test
    fun `a deleted message older than the newest one is not the preview`() {
        val newest = message("newest", createdAt = 2_000)
        val channel = channel(message("deleted", createdAt = 1_000, deletedAt = 3_000), newest)

        assertEquals(newest, channel.getChannelListPreviewMessage())
    }

    @Test
    fun `a deleted message is the preview of a channel with no other message`() {
        val deleted = message("deleted", createdAt = 1_000, deletedAt = 2_000)

        assertEquals(deleted, channel(deleted).getChannelListPreviewMessage())
    }

    @Test
    fun `a channel without messages has no preview`() {
        assertNull(channel().getChannelListPreviewMessage())
    }

    private fun channel(vararg messages: Message) =
        PreviewChannelData.channelWithMessages.copy(messages = messages.toList())

    private fun message(id: String, createdAt: Long, deletedAt: Long? = null) = Message(
        id = id,
        text = id,
        createdAt = Date(createdAt),
        deletedAt = deletedAt?.let(::Date),
        type = MessageType.REGULAR,
        user = PreviewUserData.user2,
    )
}
