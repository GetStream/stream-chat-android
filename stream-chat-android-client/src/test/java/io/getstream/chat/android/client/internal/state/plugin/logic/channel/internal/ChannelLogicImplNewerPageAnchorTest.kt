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

package io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal

import io.getstream.chat.android.client.api.models.Pagination
import io.getstream.chat.android.client.api.models.QueryChannelRequest
import io.getstream.chat.android.client.internal.state.plugin.state.channel.internal.ChannelStateImpl
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.result.Result
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import java.util.Date

/** A newer page request must be anchored on a message the server knows, whichever id the list passes. */
internal class ChannelLogicImplNewerPageAnchorTest {

    private lateinit var state: ChannelStateImpl
    private lateinit var sut: ChannelLogicImpl

    private val olderServerMessage = serverMessage(id = "server-1", createdAt = Date(1_000))
    private val newestServerMessage = serverMessage(id = "server-2", createdAt = Date(2_000))

    @BeforeEach
    fun setUp() {
        val channelLogic = ChannelLogicImplWithRealState(
            CHANNEL_TYPE,
            CHANNEL_ID,
            CURRENT_USER_ID,
            testCoroutines.scope,
        )
        state = channelLogic.state
        sut = channelLogic.logic
    }

    @Test
    fun `given a jump to an older message, when a message is sent, the pending message is not used as the anchor`() {
        jumpToOlderMessages()
        val pending = ownMessage(id = "pending", syncStatus = SyncStatus.IN_PROGRESS)
        sut.upsertMessage(pending)

        // The list passes its newest item, which is the pending message
        state.messages.value.last().id shouldBeEqualTo pending.id
        sut.newerPageAnchorId(pending.id) shouldBeEqualTo newestServerMessage.id
    }

    @Test
    fun `given a failed message at the end of the list, the newest server message is used as the anchor`() {
        jumpToOlderMessages()
        val failed = ownMessage(id = "failed", syncStatus = SyncStatus.FAILED_PERMANENTLY)
        sut.upsertMessage(failed)

        sut.newerPageAnchorId(failed.id) shouldBeEqualTo newestServerMessage.id
    }

    @Test
    fun `given a synced own message after the window, the newest fetched message is used as the anchor`() {
        jumpToOlderMessages()
        val synced = ownMessage(id = "synced", syncStatus = SyncStatus.COMPLETED).copy(createdAt = Date(2_500))
        sut.upsertMessage(synced)
        val pending = ownMessage(id = "pending", syncStatus = SyncStatus.IN_PROGRESS)
        sut.upsertMessage(pending)

        sut.newerPageAnchorId(pending.id) shouldBeEqualTo newestServerMessage.id
    }

    @Test
    fun `given a server message as the anchor, it is used as given`() {
        jumpToOlderMessages()

        sut.newerPageAnchorId(olderServerMessage.id) shouldBeEqualTo olderServerMessage.id
    }

    @Test
    fun `given an anchor that is not in the state, it is used as given`() {
        jumpToOlderMessages()

        sut.newerPageAnchorId("unknown") shouldBeEqualTo "unknown"
    }

    @Test
    fun `given no newest fetched message, the newest server message in the list is used as the anchor`() {
        jumpToOlderMessages()
        state.paginationManager.setNewestMessage(null)
        val pending = ownMessage(id = "pending", syncStatus = SyncStatus.SYNC_NEEDED)
        sut.upsertMessage(pending)

        sut.newerPageAnchorId(pending.id) shouldBeEqualTo newestServerMessage.id
    }

    @Test
    fun `given the newest fetched message is deleted, the newest remaining server message is used as the anchor`() {
        jumpToOlderMessages()
        state.deleteMessage(newestServerMessage.id)
        val pending = ownMessage(id = "pending", syncStatus = SyncStatus.SYNC_NEEDED)
        sut.upsertMessage(pending)

        sut.newerPageAnchorId(pending.id) shouldBeEqualTo olderServerMessage.id
    }

    @Test
    fun `given the newest fetched message is deleted after an own message synced, the window's newest is the anchor`() {
        jumpToOlderMessages()
        sut.upsertMessage(ownMessage(id = "synced", syncStatus = SyncStatus.COMPLETED).copy(createdAt = Date(2_500)))
        state.deleteMessage(newestServerMessage.id)
        val pending = ownMessage(id = "pending", syncStatus = SyncStatus.SYNC_NEEDED)
        sut.upsertMessage(pending)

        sut.newerPageAnchorId(pending.id) shouldBeEqualTo olderServerMessage.id
    }

    @Test
    fun `given only local only messages, there is no anchor`() {
        val pending = ownMessage(id = "pending", syncStatus = SyncStatus.SYNC_NEEDED)
        sut.upsertMessage(pending)

        sut.newerPageAnchorId(pending.id) shouldBeEqualTo null
    }

    private fun jumpToOlderMessages() {
        val query = QueryChannelRequest().withMessages(Pagination.AROUND_ID, olderServerMessage.id, LIMIT)
        val channel = randomChannel(
            type = CHANNEL_TYPE,
            id = CHANNEL_ID,
            messages = listOf(olderServerMessage, newestServerMessage),
            pendingMessages = emptyList(),
        )
        sut.onQueryChannelResult(query, Result.Success(channel))
    }

    private fun serverMessage(id: String, createdAt: Date): Message = randomMessage(
        id = id,
        cid = "$CHANNEL_TYPE:$CHANNEL_ID",
        parentId = null,
        type = MessageType.REGULAR,
        syncStatus = SyncStatus.COMPLETED,
        createdAt = createdAt,
        createdLocallyAt = null,
        deletedAt = null,
    )

    private fun ownMessage(id: String, syncStatus: SyncStatus): Message = randomMessage(
        id = id,
        cid = "$CHANNEL_TYPE:$CHANNEL_ID",
        parentId = null,
        type = MessageType.REGULAR,
        syncStatus = syncStatus,
        createdAt = null,
        createdLocallyAt = Date(3_000),
        deletedAt = null,
        user = User(id = CURRENT_USER_ID),
    )

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()

        private const val CHANNEL_TYPE = "messaging"
        private const val CHANNEL_ID = "123"
        private const val CURRENT_USER_ID = "user"
        private const val LIMIT = 30
    }
}
