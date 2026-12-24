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

package io.getstream.chat.android.compose.pages

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.pages.MessageListPage.MessageList.Message
import io.getstream.chat.android.compose.uiautomator.appContext

class ChannelListPage {

    class Header {

        companion object {
            val userAvatar = By.res("Stream_UserAvatar")
            val searchField = By.res("Stream_SearchInput")
            val createChannelButton = "Stream_CreateChannelIcon"
        }
    }

    class ChannelList {

        companion object {
            val channels = By.res("Stream_ChannelItem")
            val channelList = By.res("Stream_ChannelList")

            fun channel(name: String): BySelector = By.res("Stream_ChannelItem").hasDescendant(Channel.name(name))
        }

        class Channel {

            companion object {
                val avatar = By.res("Stream_ChannelAvatar")
                val initialsAvatar = By.res("Stream_InitialsAvatar")
                val name = By.res("Stream_ChannelName")

                // A new selector each time, since `BySelector.text` changes the selector it is called on.
                fun name(text: String): BySelector = By.res("Stream_ChannelName").text(text)
                val messagePreview = By.res("Stream_MessagePreview")
                val deliveryStatusIsRead = Message.deliveryStatusIsRead
                val deliveryStatusIsPending = Message.deliveryStatusIsPending
                val deliveryStatusIsSent = Message.deliveryStatusIsSent
                val deliveryStatusIsFailed = Message.deliveryStatusIsFailed
                val readCount = By.res("Stream_MessageReadCount")
                val unreadCountIndicator get() = By.res("Stream_UnreadCountIndicator")
                val timestamp = By.res("Stream_Timestamp")
                val typingIndicator = By.res("Stream_ChannelListTypingIndicator")
                val mutedIcon = By.res("Stream_ChannelMutedIcon")

                /** The dot of a channel marked unread as a whole. */
                val softUnreadIndicator: BySelector
                    get() = By.desc(appContext.getString(R.string.stream_compose_channel_item_marked_unread))

                /** The unread badge with [count]. */
                fun unreadCount(count: Int): BySelector = unreadCountIndicator.text(count.toString())
            }
        }
    }

    class BottomBar {

        companion object {
            val chatsTab get() = By.res("Stream_BottomBarChatsTab")
        }
    }

    /** The tabs of the grouped channel list in `GroupedChannelsActivity`. */
    class GroupTabs {

        companion object {
            val markAllReadButton = By.res("Stream_MarkAllReadButton")

            fun tab(group: String): BySelector = By.res("Stream_GroupTab_$group")
            fun unreadBadge(group: String): BySelector = By.res("Stream_GroupTabBadge_$group")
        }
    }

    class ChannelMenu {

        companion object {
            val markAsUnread = By.res("Stream_ContextMenu_Mark as Unread")
            val markAsRead = By.res("Stream_ContextMenu_Mark as Read")
        }
    }
}
