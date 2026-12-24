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

import io.getstream.chat.android.compose.pages.ChannelInfoPage
import io.getstream.chat.android.compose.pages.ChannelListPage.BottomBar
import io.getstream.chat.android.compose.pages.ChannelListPage.ChannelList
import io.getstream.chat.android.compose.pages.ChannelListPage.ChannelList.Channel
import io.getstream.chat.android.compose.pages.ChannelListPage.ChannelMenu
import io.getstream.chat.android.compose.pages.ChannelListPage.GroupTabs
import io.getstream.chat.android.e2e.test.robots.ParticipantRobot
import io.getstream.chat.android.e2e.test.uiautomator.isDisplayed
import io.getstream.chat.android.e2e.test.uiautomator.waitDisplayed
import io.getstream.chat.android.e2e.test.uiautomator.waitForCount
import io.getstream.chat.android.e2e.test.uiautomator.waitForText
import io.getstream.chat.android.e2e.test.uiautomator.waitToDisappear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

fun UserRobot.assertChannelAvatar(): UserRobot {
    assertTrue(Channel.avatar.isDisplayed())
    return this
}

fun UserRobot.assertChannelUnreadCount(count: Int): UserRobot {
    assertTrue(Channel.unreadCount(count).waitDisplayed())
    return this
}

/** Asserts that the channel named [channelName] shows [count] and no dot. */
fun UserRobot.assertChannelUnreadCount(count: Int, channelName: String): UserRobot {
    assertTrue(ChannelList.channel(channelName).hasDescendant(Channel.unreadCount(count)).waitDisplayed())
    assertFalse(ChannelList.channel(channelName).hasDescendant(Channel.softUnreadIndicator).isDisplayed())
    return this
}

/** Asserts that the channel named [channelName] shows the dot of a channel marked unread as a whole, and no count. */
fun UserRobot.assertChannelIsMarkedUnread(channelName: String): UserRobot {
    assertTrue(ChannelList.channel(channelName).hasDescendant(Channel.softUnreadIndicator).waitDisplayed())
    assertFalse(ChannelList.channel(channelName).hasDescendant(Channel.anyUnreadCount).isDisplayed())
    return this
}

/** Asserts that the channel named [channelName] is shown with no dot and no count. */
fun UserRobot.assertChannelIsRead(channelName: String): UserRobot {
    val dot = ChannelList.channel(channelName).hasDescendant(Channel.softUnreadIndicator)
    val count = ChannelList.channel(channelName).hasDescendant(Channel.anyUnreadCount)
    assertTrue(ChannelList.channel(channelName).waitDisplayed())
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
        assertTrue(BottomBar.chatsTab.hasDescendant(Channel.unreadCount(count)).waitDisplayed())
    } else {
        assertTrue(BottomBar.chatsTab.waitDisplayed())
        assertFalse(BottomBar.chatsTab.hasDescendant(Channel.anyUnreadCount).waitToDisappear().isDisplayed())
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
    assertTrue(shown.waitDisplayed())
    assertFalse(hidden.isDisplayed())
    return this
}

fun UserRobot.assertChannelActionsSheetForGroupChannel(): UserRobot {
    assertTrue(ChannelMenu.viewInfo.waitDisplayed())
    assertTrue(ChannelMenu.leaveGroup.isDisplayed())
    assertTrue(ChannelMenu.deleteGroup.isDisplayed())
    return this
}

fun UserRobot.assertGroupChannelInfoScreen(): UserRobot {
    assertTrue(ChannelInfoPage.groupTitle.waitDisplayed())
    assertTrue(ChannelInfoPage.pinnedMessagesOption.isDisplayed())
    return this
}

fun UserRobot.assertMessageInChannelPreview(text: String, fromCurrentUser: Boolean? = null): UserRobot {
    val expectedPreview = when (fromCurrentUser) {
        true -> "You: $text"
        false -> "${ParticipantRobot.name}: $text"
        null -> text
    }
    assertEquals(
        expectedPreview,
        Channel.messagePreview.waitForText(expectedPreview, mustBeEqual = false).trimEnd(),
    )
    return this
}

fun UserRobot.assertFailedMessageDeliveryStatusInPreview(): UserRobot {
    assertTrue(Channel.deliveryStatusIsFailed.waitDisplayed())
    return this
}

fun UserRobot.assertChannelIsMuted(isMuted: Boolean): UserRobot {
    if (isMuted) {
        assertTrue(Channel.mutedIcon.waitDisplayed())
    } else {
        assertFalse(Channel.mutedIcon.waitToDisappear().isDisplayed())
    }
    return this
}

fun UserRobot.assertChannelListIsEmpty(): UserRobot {
    assertFalse(ChannelList.channels.waitToDisappear().isDisplayed())
    return this
}

fun UserRobot.assertChannelCount(count: Int): UserRobot {
    assertEquals(count, ChannelList.channels.waitForCount(count).size)
    return this
}

fun UserRobot.assertChannelWithName(name: String, isDisplayed: Boolean = true): UserRobot {
    if (isDisplayed) {
        assertTrue(Channel.name(name).waitDisplayed())
    } else {
        assertFalse(Channel.name(name).waitToDisappear().isDisplayed())
    }
    return this
}

/** Asserts the name of the channel at the top of the list. */
fun UserRobot.assertFirstChannelWithName(name: String): UserRobot {
    assertEquals(name, Channel.name.waitForText(name))
    return this
}

/** Asserts the unread channel count on a group tab. A count of 0 means the tab shows no badge. */
fun UserRobot.assertGroupUnreadBadge(group: String, count: Int): UserRobot {
    val badge = GroupTabs.unreadBadge(group)
    if (count > 0) {
        assertEquals(count.toString(), badge.waitForText(count.toString()))
    } else {
        assertTrue(GroupTabs.tab(group).waitDisplayed())
        assertFalse(badge.waitToDisappear().isDisplayed())
    }
    return this
}

fun UserRobot.assertMessagePreviewTimestamp(isDisplayed: Boolean = true): UserRobot {
    if (isDisplayed) {
        assertTrue(Channel.timestamp.waitDisplayed())
    } else {
        assertFalse(Channel.timestamp.waitToDisappear().isDisplayed())
    }
    return this
}
