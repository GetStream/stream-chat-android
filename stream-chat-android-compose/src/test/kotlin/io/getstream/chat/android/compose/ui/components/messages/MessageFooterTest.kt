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

import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import io.getstream.chat.android.compose.ui.PIXEL_2_HDPI
import io.getstream.chat.android.compose.ui.PaparazziComposeTest
import io.getstream.chat.android.compose.util.extensions.toSet
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.previewdata.PreviewUserData
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import org.junit.Rule
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

internal class MessageFooterTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(
        deviceConfig = PIXEL_2_HDPI,
        renderingMode = SessionParams.RenderingMode.SHRINK,
    )

    @Test
    fun `own message footer`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-1",
                        text = "Hello!",
                        createdAt = FixedDate,
                        user = PreviewUserData.user1,
                    ),
                    isMine = true,
                    showMessageFooter = true,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `own edited message footer`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-own-edited",
                        text = "Edited message",
                        createdAt = FixedDate,
                        messageTextUpdatedAt = FixedDate,
                        user = PreviewUserData.user1,
                    ),
                    isMine = true,
                    showMessageFooter = true,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `other user message footer`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-2",
                        text = "Hey there!",
                        createdAt = FixedDate,
                        user = PreviewUserData.user2,
                    ),
                    isMine = false,
                    showMessageFooter = true,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `edited message footer`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-4",
                        text = "Edited message",
                        createdAt = FixedDate,
                        messageTextUpdatedAt = FixedDate,
                        user = PreviewUserData.user2,
                    ),
                    isMine = false,
                    showMessageFooter = true,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `edited and deleted message footer`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-edited-deleted",
                        text = "Edited and deleted message",
                        createdAt = FixedDate,
                        messageTextUpdatedAt = FixedDate,
                        deletedAt = FixedDate,
                        user = PreviewUserData.user2,
                    ),
                    isMine = false,
                    showMessageFooter = true,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `thread start with no replies`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-5",
                        text = "Thread start",
                        createdAt = FixedDate,
                        replyCount = 0,
                        threadParticipants = listOf(PreviewUserData.user1),
                    ),
                    isMine = false,
                    isInThread = false,
                    showMessageFooter = false,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `thread start with replies`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-6",
                        text = "Thread with replies",
                        createdAt = FixedDate,
                        replyCount = 5,
                        threadParticipants = listOf(PreviewUserData.user1, PreviewUserData.user2),
                    ),
                    isMine = false,
                    isInThread = false,
                    showMessageFooter = false,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `thread start with footer`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-7",
                        text = "Thread start with footer",
                        createdAt = FixedDate,
                        replyCount = 3,
                        threadParticipants = listOf(PreviewUserData.user3),
                        user = PreviewUserData.user2,
                    ),
                    isMine = false,
                    isInThread = false,
                    showMessageFooter = true,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `outgoing thread start with replies`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = MessageItemState(
                    message = Message(
                        id = "msg-8",
                        text = "Outgoing thread with replies",
                        createdAt = FixedDate,
                        replyCount = 5,
                        threadParticipants = listOf(PreviewUserData.user1, PreviewUserData.user2),
                    ),
                    isMine = true,
                    isInThread = false,
                    showMessageFooter = false,
                    ownCapabilities = ChannelCapabilities.toSet(),
                ),
            )
        }
    }

    @Test
    fun `own message played in a direct channel`() {
        snapshotWithDarkModeRow {
            MessageFooter(messageItem = playedMessageItem(playedCount = 1, channelMemberCount = 2))
        }
    }

    @Test
    fun `own message played in a group channel`() {
        snapshotWithDarkModeRow {
            MessageFooter(messageItem = playedMessageItem(playedCount = 3, channelMemberCount = 5))
        }
    }

    @Test
    fun `own message played by more than 99 members`() {
        snapshotWithDarkModeRow {
            MessageFooter(messageItem = playedMessageItem(playedCount = 150, channelMemberCount = 200))
        }
    }

    @Test
    fun `own edited message played`() {
        snapshotWithDarkModeRow {
            MessageFooter(messageItem = playedMessageItem(playedCount = 3, channelMemberCount = 5, edited = true))
        }
    }

    @Test
    fun `own message played in a channel without played marks`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = playedMessageItem(playedCount = 3, channelMemberCount = 5, playedMarksEnabled = false),
            )
        }
    }

    @Test
    fun `earlier own message played in a group`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = playedMessageItem(playedCount = 3, channelMemberCount = 5, showMessageFooter = false),
            )
        }
    }

    @Test
    fun `earlier own edited message played in a group`() {
        snapshotWithDarkModeRow {
            MessageFooter(
                messageItem = playedMessageItem(
                    playedCount = 3,
                    channelMemberCount = 5,
                    showMessageFooter = false,
                    edited = true,
                ),
            )
        }
    }

    private fun playedMessageItem(
        playedCount: Int,
        channelMemberCount: Int,
        showMessageFooter: Boolean = true,
        edited: Boolean = false,
        playedMarksEnabled: Boolean = true,
    ) = MessageItemState(
        message = Message(
            id = "msg-played",
            text = "Voice message",
            createdAt = FixedDate,
            messageTextUpdatedAt = FixedDate.takeIf { edited },
            user = PreviewUserData.user1,
            markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = playedCount, latestBy = emptyList())),
        ),
        isMine = true,
        showMessageFooter = showMessageFooter,
        ownCapabilities = ChannelCapabilities.toSet(),
        playedMarksEnabled = playedMarksEnabled,
        channelMemberCount = channelMemberCount,
    )
}

private val FixedDate: Date = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
    set(2022, 1, 1, 10, 30, 0)
    set(Calendar.MILLISECOND, 0)
}.time
