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

import io.getstream.chat.android.compose.robots.UserRobot
import io.getstream.chat.android.compose.robots.assertChannelIsMarkedUnread
import io.getstream.chat.android.compose.robots.assertChannelIsRead
import io.getstream.chat.android.compose.robots.assertChannelUnreadCount
import io.getstream.chat.android.compose.robots.assertChatsTabUnreadBadge
import io.getstream.chat.android.compose.robots.assertMarkChannelOption
import io.getstream.chat.android.compose.robots.assertMessage
import io.getstream.chat.android.compose.robots.assertMessageListIsEmpty
import io.getstream.chat.android.compose.sample.ui.InitTestActivity
import io.getstream.chat.android.e2e.test.uiautomator.device
import io.getstream.chat.android.e2e.test.uiautomator.goToBackground
import io.getstream.chat.android.e2e.test.uiautomator.seconds
import io.qameta.allure.kotlin.Allure.step
import io.qameta.allure.kotlin.AllureId
import org.junit.Test

/** Covers soft unread: a whole channel marked unread without a message. It shows a dot instead of a count. */
class SoftUnreadTests : StreamTestCase() {

    override fun initTestActivity() = InitTestActivity.UserLogin

    private val alpha = "Alpha"
    private val beta = "Beta"
    private val sampleText = "Test"
    private val seededMessage = "Seeded"

    // MARK: Channel menu

    @AllureId("13955")
    @Test
    fun test_onlyDotIsShown_whenUserMarksChannelAsUnread() {
        step("GIVEN user opens the menu of a read channel") {
            seedChannels()
            userRobot
                .login()
                .assertChannelIsRead(beta)
                .assertChatsTabUnreadBadge(0)
                .openChannelMenu(beta)
                .assertMarkChannelOption(isMarkAsUnread = true)
        }
        step("WHEN user marks the channel as unread") {
            userRobot.tapOnMarkChannelAsUnread()
        }
        step("THEN the channel shows the dot without a count") {
            userRobot.assertChannelIsMarkedUnread(beta)
        }
        step("AND the other channel stays read") {
            userRobot.assertChannelIsRead(alpha)
        }
        step("AND the chats tab counts one unread channel") {
            userRobot.assertChatsTabUnreadBadge(1)
        }
    }

    @AllureId("13956")
    @Test
    fun test_dotDisappears_whenUserMarksChannelAsRead() {
        step("GIVEN user marked a channel as unread") {
            seedChannels()
            loginAndMarkChannelAsUnread(beta)
            userRobot.assertChatsTabUnreadBadge(1)
        }
        step("AND the channel menu offers to mark it as read") {
            userRobot
                .openChannelMenu(beta)
                .assertMarkChannelOption(isMarkAsUnread = false)
        }
        step("WHEN user marks the channel as read") {
            userRobot.tapOnMarkChannelAsRead()
        }
        step("THEN the channel shows no unread mark") {
            userRobot
                .assertChannelIsRead(beta)
                .assertChatsTabUnreadBadge(0)
        }
    }

    // MARK: Opening the channel

    @AllureId("13957")
    @Test
    fun test_dotDisappears_whenUserOpensMarkedChannel() {
        step("GIVEN user marked a channel as unread") {
            seedChannels()
            loginAndMarkChannelAsUnread(beta)
        }
        step("WHEN user opens the channel and goes back") {
            userRobot
                .openChannel(beta)
                .assertMessage(seededMessage)
                .goBackAfterReadRequest()
        }
        step("THEN the channel shows no unread mark") {
            userRobot.assertChannelIsRead(beta)
        }
    }

    @AllureId("13958")
    @Test
    fun test_dotDisappears_whenUserOpensMarkedChannelWithoutMessages() {
        step("GIVEN user marked a channel without messages as unread") {
            seedChannels(messagesCount = 0)
            loginAndMarkChannelAsUnread(beta)
        }
        step("WHEN user opens the channel and goes back") {
            userRobot
                .openChannel(beta)
                .assertMessageListIsEmpty()
                .goBackAfterReadRequest()
        }
        step("THEN the channel shows no unread mark") {
            userRobot.assertChannelIsRead(beta)
        }
    }

    @AllureId("13959")
    @Test
    fun test_channelMarkedAsUnreadWhileOpen_keepsTheDotUntilItIsReopened() {
        step("GIVEN user opens a channel") {
            seedChannels()
            userRobot
                .login()
                .openChannel(beta)
                .assertMessage(seededMessage)
                // Opening this read channel sends no read request. The app only checks for a mark once, shortly after the
                // list loads, so the mark has to come after that check.
                .sleep(1.seconds)
        }
        step("AND the channel is marked as unread on another device") {
            backendRobot.markChannelUnreadOnOtherDevice(beta)
        }
        step("WHEN user goes back to the channel list") {
            userRobot.moveToChannelListFromMessageList()
        }
        step("THEN the channel shows the dot") {
            userRobot.assertChannelIsMarkedUnread(beta)
        }
        step("WHEN user opens the channel again and goes back") {
            userRobot
                .openChannel(beta)
                .assertMessage(seededMessage)
                .goBackAfterReadRequest()
        }
        step("THEN the channel shows no unread mark") {
            userRobot.assertChannelIsRead(beta)
        }
    }

    // MARK: Events

    @AllureId("13960")
    @Test
    fun test_dotBecomesCount_whenParticipantSendsMessage() {
        step("GIVEN user marked a channel as unread") {
            seedChannels()
            loginAndMarkChannelAsUnread(beta)
        }
        step("WHEN participant sends a message to the channel") {
            participantRobot.sendMessage(sampleText, channelName = beta)
        }
        step("THEN the channel shows the count instead of the dot") {
            userRobot.assertChannelUnreadCount(1, channelName = beta)
        }
    }

    @AllureId("13961")
    @Test
    fun test_dotDisappears_whenUserSendsMessageOnOtherDevice() {
        step("GIVEN user marked a channel as unread") {
            seedChannels()
            loginAndMarkChannelAsUnread(beta)
        }
        step("WHEN user sends a message to the channel on another device") {
            backendRobot.sendMessageOnOtherDevice(sampleText, channelName = beta)
        }
        step("THEN the channel shows no unread mark") {
            userRobot
                .assertChannelIsRead(beta)
                .assertChatsTabUnreadBadge(0)
        }
    }

    @AllureId("13962")
    @Test
    fun test_dotDisappears_whenUserReactsOnOtherDevice() {
        step("GIVEN user marked a channel as unread") {
            seedChannels()
            loginAndMarkChannelAsUnread(beta)
        }
        step("WHEN user reacts to a message of the channel on another device") {
            backendRobot.addReactionOnOtherDevice(beta)
        }
        step("THEN the channel shows no unread mark") {
            userRobot
                .assertChannelIsRead(beta)
                .assertChatsTabUnreadBadge(0)
        }
    }

    @AllureId("13963")
    @Test
    fun test_dotFollowsTheMark_whenUserMarksChannelOnOtherDevice() {
        step("GIVEN user is in the channel list") {
            seedChannels()
            userRobot.login().assertChannelIsRead(beta)
        }
        step("WHEN user marks the channel as unread on another device") {
            backendRobot.markChannelUnreadOnOtherDevice(beta)
        }
        step("THEN the channel shows the dot") {
            userRobot.assertChannelIsMarkedUnread(beta)
        }
        step("WHEN user marks the channel as read on another device") {
            backendRobot.markChannelReadOnOtherDevice(beta)
        }
        step("THEN the channel shows no unread mark") {
            userRobot.assertChannelIsRead(beta)
        }
    }

    @AllureId("13964")
    @Test
    fun test_dotDisappears_whenChannelIsTruncated() {
        step("GIVEN user marked a channel as unread") {
            seedChannels()
            // The server truncates the first seeded channel.
            loginAndMarkChannelAsUnread(alpha)
        }
        step("WHEN the channel is truncated") {
            backendRobot.truncateChannel(withMessage = false)
        }
        step("THEN the channel shows no unread mark") {
            userRobot
                .assertChannelIsRead(alpha)
                .assertChatsTabUnreadBadge(0)
        }
    }

    // MARK: Relaunch

    @AllureId("13965")
    @Test
    fun test_storedChannelShowsTheDot_afterAppRelaunch() {
        step("GIVEN user marked a channel as unread") {
            seedChannels()
            loginAndMarkChannelAsUnread(beta)
        }
        step("AND the channel list takes long to load, so the app shows its stored channels") {
            backendRobot.delayChannelList()
        }
        step("WHEN user relaunches the app") {
            relaunchApp()
            userRobot.login()
        }
        step("THEN the channel still shows the dot") {
            userRobot
                .assertChannelIsMarkedUnread(beta)
                .assertChannelIsRead(alpha)
        }
    }

    @AllureId("13966")
    @Test
    fun test_storedChannelLosesTheDot_whenUserReactsOnOtherDeviceWhileAppIsClosed() {
        step("GIVEN user marked a channel as unread") {
            seedChannels()
            loginAndMarkChannelAsUnread(beta)
        }
        step("AND the channel list takes long to load, so the app shows its stored channels") {
            backendRobot.delayChannelList()
        }
        step("AND user leaves the app and its connection closes") {
            device.goToBackground()
            backendRobot.waitForWebSocketDisconnection()
        }
        step("AND user reacts to a message of the channel on another device") {
            backendRobot.addReactionOnOtherDevice(beta)
        }
        step("WHEN user relaunches the app") {
            relaunchApp()
            userRobot.login()
        }
        step("THEN the channel shows no unread mark") {
            userRobot.assertChannelIsRead(beta)
        }
    }

    /** Seeds two channels that the app user has read up to the last message. */
    private fun seedChannels(messagesCount: Int = 1) {
        backendRobot.generateChannels(
            channelsCount = 2,
            messagesCount = messagesCount,
            messagesText = seededMessage,
            channelNames = listOf(alpha, beta),
            channelDaysAgo = listOf(10, 20),
        )
        backendRobot
            .markChannelReadOnOtherDevice(alpha)
            .markChannelReadOnOtherDevice(beta)
    }

    /**
     * Goes back to the channel list once the app has sent the read request of the open channel. It sends the request
     * 200 ms after the list loads, and drops it when the screen closes before that.
     */
    private fun UserRobot.goBackAfterReadRequest(): UserRobot = sleep(1.seconds).moveToChannelListFromMessageList()

    private fun loginAndMarkChannelAsUnread(channelName: String) {
        userRobot
            .login()
            .openChannelMenu(channelName)
            .tapOnMarkChannelAsUnread()
            .assertChannelIsMarkedUnread(channelName)
    }
}
