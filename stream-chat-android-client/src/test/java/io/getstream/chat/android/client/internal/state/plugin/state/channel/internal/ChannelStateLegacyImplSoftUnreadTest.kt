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

package io.getstream.chat.android.client.internal.state.plugin.state.channel.internal

import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomConfig
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.test.TestCoroutineExtension
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension

internal class ChannelStateLegacyImplSoftUnreadTest {

    private lateinit var channelState: ChannelStateLegacyImpl

    @BeforeEach
    fun setUp() {
        channelState = ChannelStateLegacyImpl(
            channelType = "messaging",
            channelId = "123",
            userFlow = MutableStateFlow(currentUser),
            latestUsers = MutableStateFlow(mapOf(currentUser.id to currentUser)),
            activeLiveLocations = MutableStateFlow(emptyList()),
            baseMessageLimit = null,
            now = { testCoroutines.dispatcher.scheduler.currentTime },
        )
        channelState.setChannelConfig(randomConfig(readEventsEnabled = true))
    }

    @Test
    fun `markChannelAsRead returns Remote for a marked channel and leaves the mark to the server`() =
        runTest {
            val lastMessage = randomMessage(parentId = null, shadowed = false)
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

            val result = channelState.markChannelAsRead()

            assertEquals(MarkReadResult.RemoteRequired, result)
            // A failed request must not lose it: the server's mark read clears it.
            assertEquals(true, channelState.read.value?.softUnread)
        }

    @Test
    fun `markChannelAsRead returns Remote for a marked channel with no messages`() = runTest {
        channelState.setMessages(emptyList())
        channelState.upsertReads(
            listOf(randomChannelUserRead(user = currentUser, unreadMessages = 0, softUnread = true)),
        )

        val result = channelState.markChannelAsRead()

        assertEquals(MarkReadResult.RemoteRequired, result)
    }

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()

        private val currentUser = User(id = "tom", name = "Tom")
    }
}
