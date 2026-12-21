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

import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.test.TestCoroutineExtension
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import java.util.Date

@ExperimentalCoroutinesApi
internal class ChannelStateLegacyImplRestoreTest {

    private lateinit var channelState: ChannelStateLegacyImpl

    @BeforeEach
    fun setUp() {
        channelState = ChannelStateLegacyImpl(
            channelType = CHANNEL_TYPE,
            channelId = CHANNEL_ID,
            userFlow = MutableStateFlow(currentUser),
            latestUsers = MutableStateFlow(mapOf(currentUser.id to currentUser)),
            activeLiveLocations = MutableStateFlow(emptyList()),
            baseMessageLimit = null,
            now = { testCoroutines.dispatcher.scheduler.currentTime },
        )
    }

    @Test
    fun `a restored message replaces its deleted copy, which an upsert keeps`() = runTest {
        val message = randomMessage(
            id = "message_1",
            cid = CID,
            user = currentUser,
            type = MessageType.REGULAR,
            syncStatus = SyncStatus.COMPLETED,
            createdAt = Date(1_000),
            deletedAt = null,
            parentId = null,
        )
        val deleted = message.copy(deletedAt = Date(2_000), syncStatus = SyncStatus.IN_PROGRESS)
        channelState.upsertMessages(listOf(deleted))
        channelState.upsertMessages(listOf(message))
        assertEquals(deleted, channelState.messageList.value.single { it.id == message.id })

        channelState.restoreMessage(message)

        assertEquals(message, channelState.messageList.value.single { it.id == message.id })
    }

    @Test
    fun `a message that is not loaded is not added by a restore`() = runTest {
        channelState.restoreMessage(randomMessage(cid = CID))

        assertEquals(emptyList<Any>(), channelState.messageList.value)
    }

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()

        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "123"
        private const val CID = "messaging:123"

        private val currentUser = User(id = "tom", name = "Tom")
    }
}
