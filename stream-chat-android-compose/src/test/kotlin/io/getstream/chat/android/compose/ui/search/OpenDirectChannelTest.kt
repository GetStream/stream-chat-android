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

package io.getstream.chat.android.compose.ui.search

import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomGenericError
import io.getstream.chat.android.randomUser
import io.getstream.result.Result
import org.junit.Assert.assertEquals
import org.junit.Test

internal class OpenDirectChannelTest {

    private val user = randomUser()
    private val openedChannels = mutableListOf<Channel>()
    private val startedChats = mutableListOf<User>()
    private var failures = 0

    @Test
    fun `a found conversation is opened`() {
        val channel = randomChannel()

        open(Result.Success(listOf(channel)))

        assertEquals(listOf(channel), openedChannels)
        assertEquals(emptyList<User>(), startedChats)
        assertEquals(0, failures)
    }

    @Test
    fun `no conversation starts one`() {
        open(Result.Success(emptyList()))

        assertEquals(emptyList<Channel>(), openedChannels)
        assertEquals(listOf(user), startedChats)
        assertEquals(0, failures)
    }

    @Test
    fun `a found conversation is opened when no chat can be started`() {
        val channel = randomChannel()

        open(Result.Success(listOf(channel)), canStartChat = false)

        assertEquals(listOf(channel), openedChannels)
        assertEquals(0, failures)
    }

    @Test
    fun `no conversation does nothing when no chat can be started`() {
        open(Result.Success(emptyList()), canStartChat = false)

        assertEquals(emptyList<Channel>(), openedChannels)
        assertEquals(emptyList<User>(), startedChats)
        assertEquals(0, failures)
    }

    @Test
    fun `a failed lookup neither opens nor starts a conversation`() {
        open(Result.Failure(randomGenericError()))

        assertEquals(emptyList<Channel>(), openedChannels)
        assertEquals(emptyList<User>(), startedChats)
        assertEquals(1, failures)
    }

    private fun open(result: Result<List<Channel>>, canStartChat: Boolean = true) {
        openDirectChannel(
            result = result,
            user = user,
            onChannelClick = openedChannels::add,
            onStartChatClick = if (canStartChat) { user -> startedChats += user } else null,
            onLookupFailed = { failures++ },
        )
    }
}
