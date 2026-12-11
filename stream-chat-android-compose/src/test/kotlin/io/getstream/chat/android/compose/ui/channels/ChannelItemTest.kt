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

package io.getstream.chat.android.compose.ui.channels

import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import io.getstream.chat.android.compose.state.channels.list.ItemState
import io.getstream.chat.android.compose.ui.PIXEL_2_HDPI
import io.getstream.chat.android.compose.ui.PaparazziComposeTest
import io.getstream.chat.android.compose.ui.channels.list.ChannelItem
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemDeletedLastMessage
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemDraftMessage
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemLastMessageDeliveredStatus
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemLastMessagePendingStatus
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemLastMessageSeenStatus
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemLastMessageSentStatus
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemMuted
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemMutedPinned
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemMutedPinnedMixed
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemMutedPinnedTrailingBottom
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemMutedTrailingBottom
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemNoMessages
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemOnlyDeletedMessage
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemPinned
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemPinnedTrailingBottom
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemSoftUnread
import io.getstream.chat.android.compose.ui.channels.list.ChannelItemUnreadMessages
import io.getstream.chat.android.previewdata.PreviewChannelData
import io.getstream.chat.android.previewdata.PreviewMessageData
import io.getstream.chat.android.previewdata.PreviewPollData
import io.getstream.chat.android.previewdata.PreviewUserData
import org.junit.Rule
import org.junit.Test

internal class ChannelItemTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(
        deviceConfig = PIXEL_2_HDPI,
        renderingMode = SessionParams.RenderingMode.SHRINK,
    )

    @Test
    fun `no messages`() {
        snapshotWithDarkMode {
            ChannelItemNoMessages()
        }
    }

    @Test
    fun `muted channel`() {
        snapshotWithDarkMode {
            ChannelItemMuted()
        }
    }

    @Test
    fun `muted channel trailing bottom`() {
        snapshotWithDarkMode {
            ChannelItemMutedTrailingBottom()
        }
    }

    @Test
    fun `pinned channel`() {
        snapshotWithDarkMode {
            ChannelItemPinned()
        }
    }

    @Test
    fun `pinned channel trailing bottom`() {
        snapshotWithDarkMode {
            ChannelItemPinnedTrailingBottom()
        }
    }

    @Test
    fun `muted and pinned channel`() {
        snapshotWithDarkMode {
            ChannelItemMutedPinned()
        }
    }

    @Test
    fun `muted and pinned channel trailing bottom`() {
        snapshotWithDarkMode {
            ChannelItemMutedPinnedTrailingBottom()
        }
    }

    @Test
    fun `muted and pinned channel mixed positions`() {
        snapshotWithDarkMode {
            ChannelItemMutedPinnedMixed()
        }
    }

    @Test
    fun `unread messages`() {
        snapshotWithDarkMode {
            ChannelItemUnreadMessages()
        }
    }

    @Test
    fun `soft unread`() {
        snapshotWithDarkMode {
            ChannelItemSoftUnread()
        }
    }

    @Test
    fun `last message pending status`() {
        snapshotWithDarkMode {
            ChannelItemLastMessagePendingStatus()
        }
    }

    @Test
    fun `last message sent status`() {
        snapshotWithDarkMode {
            ChannelItemLastMessageSentStatus()
        }
    }

    @Test
    fun `last message delivered status`() {
        snapshotWithDarkMode {
            ChannelItemLastMessageDeliveredStatus()
        }
    }

    @Test
    fun `last message seen status`() {
        snapshotWithDarkMode {
            ChannelItemLastMessageSeenStatus()
        }
    }

    @Test
    fun `draft message`() {
        snapshotWithDarkMode {
            ChannelItemDraftMessage()
        }
    }

    @Test
    fun `deleted last message`() {
        snapshotWithDarkMode {
            ChannelItemDeletedLastMessage()
        }
    }

    @Test
    fun `only deleted message`() {
        snapshotWithDarkMode {
            ChannelItemOnlyDeletedMessage()
        }
    }

    @Test
    fun `translated poll last message`() {
        val poll = PreviewPollData.poll1.copy(
            nameI18n = mapOf("language" to "en", "it_text" to "Dove andiamo in vacanza?"),
        )
        snapshotWithDarkMode {
            ChannelItem(
                channelItem = ItemState.ChannelItemState(
                    channel = PreviewChannelData.channelWithMessages.copy(
                        messages = listOf(
                            PreviewMessageData.messageWithPoll.copy(poll = poll, user = PreviewUserData.user2),
                        ),
                    ),
                ),
                currentUser = PreviewUserData.user1.copy(language = "it"),
                onChannelClick = {},
                onChannelLongClick = {},
            )
        }
    }
}
