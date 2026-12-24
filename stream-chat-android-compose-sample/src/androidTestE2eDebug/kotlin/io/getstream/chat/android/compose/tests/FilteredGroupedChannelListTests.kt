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

package io.getstream.chat.android.compose.tests

import io.getstream.chat.android.compose.robots.assertChannelIsMarkedUnread
import io.getstream.chat.android.compose.robots.assertGroupUnreadBadge
import io.getstream.chat.android.compose.sample.ui.InitTestActivity
import io.qameta.allure.kotlin.Allure.step
import io.qameta.allure.kotlin.AllureId
import org.junit.Test

/**
 * The groups of `GroupedChannelsActivity` are queried with per-group filters and a recent cutoff of 7 days:
 * the all group shows the new channels and the recent current ones, and the current group only its recent channels.
 * The old group has no filter.
 */
class FilteredGroupedChannelListTests : StreamTestCase() {

    override fun initTestActivity() = InitTestActivity.FilteredGroupedChannels

    @AllureId("13969")
    @Test
    fun test_filteredBadgeLeavesOutMarkedChannelItsFilterHides() {
        step("GIVEN backend has channels in the new, current and old groups") {
            // The old group has no filter, so its channel is loaded and watched, although it is older than the cutoff.
            backendRobot.generateChannels(
                channelsCount = 4,
                channelNames = listOf("new-1", "current-1", "current-2", "old-1"),
                channelGroups = listOf("new", "current", "current", "old"),
                channelDaysAgo = listOf(1, 1, 10, 10),
            )
        }
        step("AND user opens the old tab") {
            userRobot.login().waitForChannelListToLoad().openGroupTab("old")
        }
        step("WHEN user marks a current channel older than the cutoff and the old channel as unread on another device") {
            // The old channel goes last: once its dot shows, the app has handled both marks.
            backendRobot
                .markChannelUnreadOnOtherDevice("current-2")
                .markChannelUnreadOnOtherDevice("old-1")
        }
        step("THEN the channel shows the dot and the old tab counts it") {
            userRobot
                .assertChannelIsMarkedUnread("old-1")
                .assertGroupUnreadBadge("old", 1)
        }
        step("AND the all and current tabs, whose filters hide the marked channels, show no badge") {
            userRobot
                .assertGroupUnreadBadge("all", 0)
                .assertGroupUnreadBadge("current", 0)
        }
    }

    @AllureId("13970")
    @Test
    fun test_filteredBadgesCountMarkedChannels_andClear_whenUserMarksAllRead() {
        // GroupedChannelsActivity asks for pages of 10, so the last channel is not loaded in the current tab, which
        // stays closed. The open all tab can load its next page.
        val channelNames = List(12) { "current-${it + 1}" }
        step("GIVEN backend has more recent current channels than one page") {
            backendRobot.generateChannels(
                channelsCount = channelNames.size,
                channelNames = channelNames,
                channelGroups = channelNames.map { "current" },
                channelDaysAgo = channelNames.map { 1 },
            )
        }
        step("AND user marked the last one as unread on another device") {
            backendRobot.markChannelUnreadOnOtherDevice(channelNames.last())
        }
        step("WHEN user opens the grouped channel list") {
            userRobot.login().waitForChannelListToLoad()
        }
        step("THEN the filtered tabs count the marked channel") {
            userRobot
                .assertGroupUnreadBadge("all", 1)
                .assertGroupUnreadBadge("current", 1)
        }
        step("WHEN user marks a loaded channel as unread on another device") {
            backendRobot.markChannelUnreadOnOtherDevice(channelNames.first())
        }
        step("THEN the channel shows the dot and the filtered tabs count both") {
            userRobot
                .assertChannelIsMarkedUnread(channelNames.first())
                .assertGroupUnreadBadge("all", 2)
                .assertGroupUnreadBadge("current", 2)
        }
        step("WHEN user marks all channels read") {
            userRobot.tapOnMarkAllRead()
        }
        step("THEN the filtered tabs show no badge") {
            userRobot
                .assertGroupUnreadBadge("all", 0)
                .assertGroupUnreadBadge("current", 0)
        }
    }
}
