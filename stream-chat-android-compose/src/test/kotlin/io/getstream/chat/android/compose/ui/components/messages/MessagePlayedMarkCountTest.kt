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

package io.getstream.chat.android.compose.ui.components.messages

import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date

internal class MessagePlayedMarkCountTest {

    @Test
    fun `own message played by members has their count`() {
        assertEquals(3, messageItem(playedCount = 3).playedMarkCount())
    }

    @Test
    fun `own message nobody played has no count`() {
        assertEquals(0, messageItem(playedCount = null).playedMarkCount())
    }

    @Test
    fun `another user's message has no count`() {
        assertEquals(0, messageItem(playedCount = 3, isMine = false).playedMarkCount())
    }

    @Test
    fun `message in a channel without played marks has no count`() {
        assertEquals(0, messageItem(playedCount = 3, playedMarksEnabled = false).playedMarkCount())
    }

    @Test
    fun `deleted message has no count`() {
        assertEquals(0, messageItem(playedCount = 3, deletedAt = Date()).playedMarkCount())
    }

    @Test
    fun `marks of another type do not count`() {
        val item = messageItem(playedCount = null).let {
            it.copy(
                message = it.message.copy(markGroups = mapOf("other" to MarkGroup(count = 3, latestBy = emptyList()))),
            )
        }

        assertEquals(0, item.playedMarkCount())
    }

    @Test
    fun `count text shows counts up to 99`() {
        assertEquals("1", playedCountText(1))
        assertEquals("99", playedCountText(99))
    }

    @Test
    fun `count text caps counts above 99`() {
        assertEquals("99+", playedCountText(100))
        assertEquals("99+", playedCountText(250))
    }

    private fun messageItem(
        playedCount: Int?,
        isMine: Boolean = true,
        playedMarksEnabled: Boolean = true,
        deletedAt: Date? = null,
    ) = MessageItemState(
        message = Message(
            id = "message-id",
            deletedAt = deletedAt,
            markGroups = playedCount
                ?.let { mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = it, latestBy = emptyList())) }
                .orEmpty(),
        ),
        isMine = isMine,
        ownCapabilities = emptySet(),
        playedMarksEnabled = playedMarksEnabled,
    )
}
