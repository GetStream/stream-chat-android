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

package io.getstream.chat.android.compose.robots

import io.getstream.chat.android.compose.pages.ChannelListPage.BottomBar
import io.getstream.chat.android.compose.pages.ChannelListPage.ChannelList
import io.getstream.chat.android.compose.pages.ChannelListPage.ChannelList.Channel
import io.getstream.chat.android.compose.pages.ChannelListPage.ChannelMenu
import io.getstream.chat.android.compose.pages.ChannelListPage.GroupTabs
import io.getstream.chat.android.compose.uiautomator.isDisplayed
import io.getstream.chat.android.compose.uiautomator.wait
import io.getstream.chat.android.compose.uiautomator.waitToAppear
import io.getstream.chat.android.compose.uiautomator.waitToDisappear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

fun UserRobot.assertChannelAvatar(): UserRobot {
    assertTrue(Channel.avatar.isDisplayed())
    return this
}

/** Asserts that the channel named [channelName] shows [count] and no dot. */
fun UserRobot.assertChannelUnreadCount(count: Int, channelName: String): UserRobot {
    assertTrue(ChannelList.channel(channelName).hasDescendant(Channel.unreadCount(count)).wait().isDisplayed())
    assertFalse(ChannelList.channel(channelName).hasDescendant(Channel.softUnreadIndicator).isDisplayed())
    return this
}

/** Asserts that the channel named [channelName] shows the dot of a channel marked unread as a whole, and no count. */
fun UserRobot.assertChannelIsMarkedUnread(channelName: String): UserRobot {
    assertTrue(ChannelList.channel(channelName).hasDescendant(Channel.softUnreadIndicator).wait().isDisplayed())
    assertFalse(ChannelList.channel(channelName).hasDescendant(Channel.unreadCountIndicator).isDisplayed())
    return this
}

/** Asserts that the channel named [channelName] is shown with no dot and no count. */
fun UserRobot.assertChannelIsRead(channelName: String): UserRobot {
    val dot = ChannelList.channel(channelName).hasDescendant(Channel.softUnreadIndicator)
    val count = ChannelList.channel(channelName).hasDescendant(Channel.unreadCountIndicator)
    assertTrue(ChannelList.channel(channelName).wait().isDisplayed())
    // Checked together at the end, because the dot can replace the count, and the count can replace the dot.
    dot.waitToDisappear()
    count.waitToDisappear()
    assertFalse(dot.isDisplayed())
    assertFalse(count.isDisplayed())
    return this
}

/** Asserts the unread channel count on the chats tab. A count of 0 means the tab shows no badge. */
fun UserRobot.assertChatsTabUnreadBadge(count: Int): UserRobot {
    if (count > 0) {
        assertTrue(BottomBar.chatsTab.hasDescendant(Channel.unreadCount(count)).wait().isDisplayed())
    } else {
        assertTrue(BottomBar.chatsTab.wait().isDisplayed())
        assertFalse(
            BottomBar.chatsTab.hasDescendant(Channel.unreadCountIndicator).waitToDisappear().isDisplayed(),
        )
    }
    return this
}

/** Asserts that the open channel menu offers only one of "Mark as Unread" and "Mark as Read". */
fun UserRobot.assertMarkChannelOption(isMarkAsUnread: Boolean): UserRobot {
    val (shown, hidden) = if (isMarkAsUnread) {
        ChannelMenu.markAsUnread to ChannelMenu.markAsRead
    } else {
        ChannelMenu.markAsRead to ChannelMenu.markAsUnread
    }
    assertTrue(shown.wait().isDisplayed())
    assertFalse(hidden.isDisplayed())
    return this
}

/** Asserts the unread channel count on a group tab. A count of 0 means the tab shows no badge. */
fun UserRobot.assertGroupUnreadBadge(group: String, count: Int): UserRobot {
    val badge = GroupTabs.unreadBadge(group)
    if (count > 0) {
        assertTrue(badge.text(count.toString()).wait().isDisplayed())
    } else {
        assertTrue(GroupTabs.tab(group).wait().isDisplayed())
        assertFalse(badge.waitToDisappear().isDisplayed())
    }
    return this
}

fun UserRobot.assertMessageInChannelPreview(text: String, fromCurrentUser: Boolean? = null): UserRobot {
    val expectedPreview = if (fromCurrentUser == true) "You: $text" else text
    assertEquals(expectedPreview, Channel.messagePreview.waitToAppear().text.trimEnd())
    return this
}

fun UserRobot.assertChannelWithName(name: String, isDisplayed: Boolean = true): UserRobot {
    if (isDisplayed) {
        assertTrue(Channel.name(name).wait().isDisplayed())
    } else {
        assertFalse(Channel.name(name).waitToDisappear().isDisplayed())
    }
    return this
}

fun UserRobot.assertMessagePreviewTimestamp(isDisplayed: Boolean = true): UserRobot {
    if (isDisplayed) {
        assertTrue(Channel.timestamp.waitToAppear().isDisplayed())
    } else {
        assertFalse(Channel.timestamp.waitToDisappear().isDisplayed())
    }
    return this
}
