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

package io.getstream.chat.android.client.internal.offline.repository

import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.database.internal.WriteRecorder
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.DatabaseChannelConfigRepository
import io.getstream.chat.android.client.internal.offline.repository.domain.queryChannels.internal.DatabaseQueryChannelsRepository
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.DatabaseReactionRepository
import io.getstream.chat.android.client.internal.offline.repository.domain.scheduled.internal.DatabaseScheduledMessageRepository
import io.getstream.chat.android.client.internal.offline.repository.domain.syncState.internal.DatabaseSyncStateRepository
import io.getstream.chat.android.client.scheduled.randomLocalScheduledMessage
import io.getstream.chat.android.client.sync.SyncState
import io.getstream.chat.android.client.test.randomQueryChannelsSpec
import io.getstream.chat.android.randomChannelConfig
import io.getstream.chat.android.randomDate
import io.getstream.chat.android.randomReaction
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.stubbing.Answer

internal class RepositoryStoreWritesTest {

    private val recorder = WriteRecorder()

    /** The number of the write each DAO call ran in, or null for a call outside a write. */
    private val writes = mutableListOf<Int?>()
    private val recordWrite = Answer<Any> {
        writes += recorder.writes.takeIf { recorder.isWriting }
        Unit
    }

    @Test
    fun `the query channels repository stores and clears in one write each`() = runTest {
        val repository = DatabaseQueryChannelsRepository(recorder.store, mock(defaultAnswer = recordWrite))

        repository.insertQueryChannels(randomQueryChannelsSpec())
        repository.clear()

        writes shouldBeEqualTo listOf(1, 2)
    }

    @Test
    fun `the channel config repository stores and clears in one write each`() = runTest {
        val repository = DatabaseChannelConfigRepository(recorder.store, mock(defaultAnswer = recordWrite))

        repository.insertChannelConfig(randomChannelConfig())
        repository.insertChannelConfigs(listOf(randomChannelConfig()))
        repository.clear()

        writes shouldBeEqualTo listOf(1, 2, 3)
    }

    @Test
    fun `a channel config stays in memory when its write is rolled back`() = runTest {
        val failingStore = ChatStore { block ->
            block()
            error("rolled back")
        }
        val repository = DatabaseChannelConfigRepository(failingStore, mock())
        val config = randomChannelConfig()

        runCatching { repository.insertChannelConfig(config) }

        repository.selectChannelConfig(config.type) shouldBeEqualTo config
    }

    @Test
    fun `the reaction repository stores, updates, deletes and clears in one write each`() = runTest {
        val repository = reactionRepository()
        val reaction = randomReaction()

        repository.insertReaction(reaction)
        repository.updateReactionsForMessageByDeletedDate(reaction.userId, reaction.messageId, randomDate())
        repository.deleteReaction(reaction)
        repository.clear()

        writes shouldBeEqualTo listOf(1, 2, 3, 4)
    }

    @Test
    fun `a reaction without a message id is refused before a write starts`() = runTest {
        val result = runCatching { reactionRepository().insertReaction(randomReaction(messageId = "")) }

        result.exceptionOrNull() shouldBeInstanceOf IllegalArgumentException::class
        recorder.writes shouldBeEqualTo 0
    }

    @Test
    fun `the sync state repository stores and clears in one write each`() = runTest {
        val repository = DatabaseSyncStateRepository(recorder.store, mock(defaultAnswer = recordWrite))

        repository.insertSyncState(SyncState(userId = randomString()))
        repository.clear()

        writes shouldBeEqualTo listOf(1, 2)
    }

    @Test
    fun `the scheduled message repository stores, deletes and clears in one write each`() = runTest {
        val repository = DatabaseScheduledMessageRepository(
            store = recorder.store,
            scheduledMessageDao = mock(defaultAnswer = recordWrite),
            getUser = { randomUser() },
            getMessage = { null },
        )
        val message = randomLocalScheduledMessage()

        repository.insertScheduledMessage(message)
        repository.deleteScheduledMessage(message.id)
        repository.clear()

        writes shouldBeEqualTo listOf(1, 2, 3)
    }

    private fun reactionRepository() =
        DatabaseReactionRepository(recorder.store, mock(defaultAnswer = recordWrite)) { randomUser() }
}
