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

package io.getstream.chat.android.state.plugin.state.channel.internal

import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomConfig
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.test.TestCoroutineExtension
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.`should be equal to`
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import java.util.Date

internal class ChannelMutableStateSoftUnreadTest {

    private lateinit var channelState: ChannelMutableState

    @BeforeEach
    fun setUp() {
        channelState = ChannelMutableState(
            channelType = CHANNEL_TYPE,
            channelId = CHANNEL_ID,
            userFlow = MutableStateFlow(currentUser),
            latestUsers = MutableStateFlow(mapOf(currentUser.id to currentUser)),
            activeLiveLocations = MutableStateFlow(emptyList()),
            baseMessageLimit = null,
            now = ChannelMutableStateSoftUnreadTest::currentTime,
        )
    }

    @Test
    fun `Given a marked channel with its last message read, When markChannelAsRead is called, Then the request is needed and the mark stays`() =
        runTest {
            channelState.setChannelConfig(randomConfig(readEventsEnabled = true))
            val lastMessage = visibleMessage()
            channelState.setMessages(listOf(lastMessage))
            channelState.upsertReads(
                listOf(
                    randomChannelUserRead(
                        user = currentUser,
                        unreadMessages = 0,
                        lastReadMessageId = lastMessage.id,
                        softUnread = true,
                    ),
                ),
            )

            val shouldMarkRead = channelState.markChannelAsRead()

            shouldMarkRead `should be equal to` true
            // A failed request must not lose it: the server's mark read clears it.
            channelState.read.value?.softUnread `should be equal to` true
        }

    @Test
    fun `Given a marked channel with no messages, When markChannelAsRead is called, Then the request is needed`() =
        runTest {
            channelState.setChannelConfig(randomConfig(readEventsEnabled = true))
            channelState.upsertReads(
                listOf(randomChannelUserRead(user = currentUser, unreadMessages = 0, softUnread = true)),
            )

            channelState.markChannelAsRead() `should be equal to` true
            channelState.read.value?.softUnread `should be equal to` true
        }

    @Test
    fun `Given a read channel with no messages, When markChannelAsRead is called, Then no request is needed`() =
        runTest {
            channelState.setChannelConfig(randomConfig(readEventsEnabled = true))
            channelState.upsertReads(listOf(randomChannelUserRead(user = currentUser, unreadMessages = 0)))

            channelState.markChannelAsRead() `should be equal to` false
        }

    @Test
    fun `Given a read channel with its last message read, When markChannelAsRead is called, Then no request is needed`() =
        runTest {
            channelState.setChannelConfig(randomConfig(readEventsEnabled = true))
            val lastMessage = visibleMessage()
            channelState.setMessages(listOf(lastMessage))
            channelState.upsertReads(
                listOf(
                    randomChannelUserRead(user = currentUser, unreadMessages = 0, lastReadMessageId = lastMessage.id),
                ),
            )

            channelState.markChannelAsRead() `should be equal to` false
        }

    @Test
    fun `Given a marked channel with read events off, When markChannelAsRead is called, Then no request is needed`() =
        runTest {
            channelState.setChannelConfig(randomConfig(readEventsEnabled = false))
            channelState.upsertReads(
                listOf(randomChannelUserRead(user = currentUser, unreadMessages = 0, softUnread = true)),
            )

            channelState.markChannelAsRead() `should be equal to` false
        }

    private fun visibleMessage() = randomMessage(
        cid = CID,
        parentId = null,
        createdLocallyAt = null,
        updatedLocallyAt = null,
        createdAt = Date(currentTime()),
        deletedAt = null,
        deletedForMe = false,
        shadowed = false,
    )

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()

        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "123"
        private const val CID = "messaging:123"

        private val currentUser = User(id = "tom", name = "Tom")

        private fun currentTime() = testCoroutines.dispatcher.scheduler.currentTime
    }
}
