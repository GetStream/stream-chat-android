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

import io.getstream.chat.android.compose.pages.UnifiedSearchPage
import io.getstream.chat.android.compose.robots.assertMessage
import io.getstream.chat.android.compose.robots.assertMessageListHeaderTitle
import io.getstream.chat.android.compose.robots.assertUnifiedSearchChannel
import io.getstream.chat.android.compose.robots.assertUnifiedSearchDirectMessage
import io.getstream.chat.android.compose.robots.assertUnifiedSearchMessage
import io.getstream.chat.android.compose.robots.assertUnifiedSearchSection
import io.getstream.chat.android.compose.robots.assertUnifiedSearchSectionError
import io.getstream.chat.android.compose.robots.assertUnifiedSearchUser
import io.getstream.chat.android.compose.sample.ui.InitTestActivity
import io.getstream.chat.android.e2e.test.mockserver.SearchAllSection
import io.getstream.chat.android.e2e.test.robots.ParticipantRobot
import io.qameta.allure.kotlin.Allure.step
import io.qameta.allure.kotlin.AllureId
import org.junit.Test

class UnifiedSearchTests : StreamTestCase() {

    override fun initTestActivity() = InitTestActivity.UserLogin
    override var useUnifiedSearch = true

    @AllureId("13889")
    @Test
    fun test_userSearchesPeopleChannelsAndMessages() {
        step("GIVEN a group channel and a direct message channel with the participant exist") {
            backendRobot.generateChannels(channelsCount = 1, withDirectMessageChannel = true)
        }
        step("AND user logs in") {
            userRobot.login().waitForChannelListToLoad()
        }
        step("AND participant sends a message with their name") {
            participantRobot.sendMessage(PARTICIPANT_MESSAGE)
        }
        step("WHEN user searches for the participant's name") {
            userRobot.searchAll(PARTICIPANT_QUERY)
        }
        step("THEN the participant is shown under people") {
            userRobot
                .assertUnifiedSearchSection(UnifiedSearchPage.peopleTitle)
                .assertUnifiedSearchUser(ParticipantRobot.name)
        }
        step("AND the direct message channel is shown under channels, found by the member's name") {
            userRobot
                .assertUnifiedSearchSection(UnifiedSearchPage.channelsTitle)
                .assertUnifiedSearchDirectMessage(ParticipantRobot.name)
        }
        step("AND the participant's message is shown under messages") {
            userRobot
                .scrollUnifiedSearchTo(UnifiedSearchPage.message(PARTICIPANT_MESSAGE))
                .assertUnifiedSearchSection(UnifiedSearchPage.messagesTitle)
                .assertUnifiedSearchMessage(PARTICIPANT_MESSAGE)
        }
    }

    @AllureId("13890")
    @Test
    fun test_userLoadsTheNextPageOfChannelsInSeeAll() {
        step("GIVEN more matching channels exist than one page holds") {
            backendRobot.generateChannels(channelsCount = SQUAD_NAMES.size, channelNames = SQUAD_NAMES)
        }
        step("AND user logs in") {
            userRobot.login().waitForChannelListToLoad()
        }
        step("AND user searches for the channels") {
            userRobot.searchAll(SQUAD_QUERY)
        }
        step("WHEN user opens all the channels") {
            userRobot.openUnifiedSearchSeeAll()
        }
        step("AND user scrolls to the end of the list") {
            userRobot.scrollUnifiedSearchListToChannel(LAST_SQUAD_NAME)
        }
        step("THEN the channel of the next page is shown") {
            userRobot.assertUnifiedSearchChannel(LAST_SQUAD_NAME)
        }
    }

    @AllureId("13891")
    @Test
    fun test_userSeesTheOtherSectionsWhenOneSectionFails() {
        step("GIVEN a group channel and a direct message channel with the participant exist") {
            backendRobot.generateChannels(channelsCount = 1, withDirectMessageChannel = true)
        }
        step("AND the message search fails") {
            backendRobot.failSearchAll(SearchAllSection.MESSAGES)
        }
        step("AND user logs in") {
            userRobot.login().waitForChannelListToLoad()
        }
        step("AND participant sends a message with their name") {
            participantRobot.sendMessage(PARTICIPANT_MESSAGE)
        }
        step("WHEN user searches for the participant's name") {
            userRobot.searchAll(PARTICIPANT_QUERY)
        }
        step("THEN people and channels are shown") {
            userRobot
                .assertUnifiedSearchUser(ParticipantRobot.name)
                .assertUnifiedSearchDirectMessage(ParticipantRobot.name)
        }
        step("AND the messages section shows that it failed") {
            userRobot
                .scrollUnifiedSearchTo(UnifiedSearchPage.sectionRetry)
                .assertUnifiedSearchSectionError()
        }
        step("WHEN the message search works again AND user retries the section") {
            backendRobot.failSearchAll()
            userRobot.tapOnUnifiedSearchSectionRetry()
        }
        step("THEN the participant's message is shown") {
            userRobot
                .assertUnifiedSearchSectionError(isDisplayed = false)
                .assertUnifiedSearchMessage(PARTICIPANT_MESSAGE)
        }
    }

    @AllureId("13892")
    @Test
    fun test_userOpensPersonFromSearch() {
        step("GIVEN a group channel and a direct message channel with the participant exist, each with a message") {
            backendRobot.generateChannels(
                channelsCount = 1,
                messagesCount = 1,
                messagesText = CHANNEL_MESSAGE,
                withDirectMessageChannel = true,
            )
        }
        step("AND user logs in") {
            userRobot.login().waitForChannelListToLoad()
        }
        step("AND user searches for the participant's name") {
            userRobot.searchAll(PARTICIPANT_QUERY)
        }
        step("WHEN user taps the participant") {
            userRobot.tapOnUnifiedSearchUser(ParticipantRobot.name)
        }
        step("THEN the direct message channel with the participant opens and shows its message") {
            userRobot
                .waitForMessageListToLoad()
                .assertMessageListHeaderTitle(ParticipantRobot.name)
                .assertMessage(CHANNEL_MESSAGE)
        }
    }

    @AllureId("13893")
    @Test
    fun test_userOpensChannelFromSearch() {
        step("GIVEN channels exist, one with a searchable name") {
            backendRobot.generateChannels(channelsCount = 3, channelNames = listOf(CHANNEL_NAME))
        }
        step("AND user logs in") {
            userRobot.login().waitForChannelListToLoad()
        }
        step("AND user searches for the channel by its name") {
            userRobot.searchAll(CHANNEL_NAME_QUERY)
        }
        step("WHEN user taps the channel") {
            userRobot.tapOnUnifiedSearchChannel(CHANNEL_NAME)
        }
        step("THEN the channel opens") {
            userRobot
                .waitForMessageListToLoad()
                .assertMessageListHeaderTitle(CHANNEL_NAME)
        }
    }

    @AllureId("13894")
    @Test
    fun test_userOpensMessageFromSearch() {
        step("GIVEN channels exist, one with a searchable name") {
            backendRobot.generateChannels(channelsCount = 3, channelNames = listOf(CHANNEL_NAME))
        }
        step("AND user logs in") {
            userRobot.login().waitForChannelListToLoad()
        }
        step("AND participant sends a message to that channel") {
            participantRobot.sendMessage(SEARCHED_MESSAGE, channelName = CHANNEL_NAME)
        }
        step("AND user searches for the message") {
            userRobot.searchAll(SEARCHED_MESSAGE_QUERY)
        }
        step("WHEN user taps the message") {
            userRobot.tapOnUnifiedSearchMessage(SEARCHED_MESSAGE)
        }
        step("THEN the channel of the message opens and shows the message") {
            userRobot
                .waitForMessageListToLoad()
                .assertMessageListHeaderTitle(CHANNEL_NAME)
                .assertMessage(SEARCHED_MESSAGE)
        }
    }

    private companion object {
        const val PARTICIPANT_QUERY = "Dooku"
        const val PARTICIPANT_MESSAGE = "Dooku is here"

        /** One word: the mock server takes the seeded message text as a query parameter without encoding. */
        const val CHANNEL_MESSAGE = "Hello"
        const val CHANNEL_NAME = "Blue Team"
        const val CHANNEL_NAME_QUERY = "Blue"
        const val SEARCHED_MESSAGE = "Meet at the hangar"
        const val SEARCHED_MESSAGE_QUERY = "hangar"
        const val SQUAD_QUERY = "Squad"

        /**
         * More channels than the first page of a section holds (10). The mock server lists the channels in reverse
         * order, so the first name comes last and arrives with the next page.
         */
        val SQUAD_NAMES = (1..15).map { "Squad %02d".format(it) }
        val LAST_SQUAD_NAME = SQUAD_NAMES.first()
    }
}
