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

package io.getstream.chat.android.client.internal.offline.repository.domain.message.internal

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.DeleteMessageListenerDatabase
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.persistance.repository.UserRepository
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldNotContain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.util.Date

/** A delete the server refused after the delete window, over a real database. */
@RunWith(AndroidJUnit4::class)
internal class DatabaseMessageRepositoryWindowExpiredDeleteTest {

    private lateinit var database: ChatDatabase
    private lateinit var messageDao: MessageDao
    private lateinit var store: ChatStore
    private lateinit var repository: DatabaseMessageRepository
    private lateinit var sut: DeleteMessageListenerDatabase

    private val windowExpired = Error.NetworkError(message = "expired", serverErrorCode = 142, statusCode = 403)

    @Before
    fun setUp() {
        database = createRoomDB()
        messageDao = database.messageDao()
        store = ChatStore { block -> database.withTransaction { block() } }
        repository = repository()
        val clientState = mock<ClientState> { on { isNetworkAvailable } doReturn true }
        val userRepository = mock<UserRepository>()
        sut = DeleteMessageListenerDatabase(store, clientState, repository, userRepository)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a delete refused after the window stores the message as it was, and is not retried`() = runTest {
        listOf(false, true).forEach { hard ->
            val message = message()
            repository.insertMessage(message)
            sut.onMessageDeleteRequest(message.id, hard)

            sut.onMessageDeleteResult(message.id, Result.Failure(windowExpired))

            val row = checkNotNull(messageDao.select(message.id)).messageInnerEntity
            row.deletedAt shouldBeEqualTo null
            row.hardDelete shouldBeEqualTo false
            row.syncStatus shouldBeEqualTo SyncStatus.COMPLETED
            repository.selectMessage(message.id)?.deletedAt shouldBeEqualTo null
            repository.selectMessageIdsBySyncState(SyncStatus.SYNC_NEEDED) shouldNotContain message.id
        }
    }

    @Test
    fun `a later copy of a message whose delete was refused is stored`() = runTest {
        val message = message()
        repository.insertMessage(message)
        sut.onMessageDeleteRequest(message.id, hard = false)
        sut.onMessageDeleteResult(message.id, Result.Failure(windowExpired))

        repository().insertMessage(message.copy(text = "edited by a moderator"))

        checkNotNull(messageDao.select(message.id)).messageInnerEntity.text shouldBeEqualTo "edited by a moderator"
    }

    @Test
    fun `a delete refused for another reason stays deleted and is retried`() = runTest {
        val message = message()
        repository.insertMessage(message)
        sut.onMessageDeleteRequest(message.id, hard = false)

        sut.onMessageDeleteResult(
            message.id,
            Result.Failure(Error.NetworkError(message = "forbidden", serverErrorCode = 17, statusCode = 403)),
        )

        val row = checkNotNull(messageDao.select(message.id)).messageInnerEntity
        (row.deletedAt != null) shouldBeEqualTo true
        row.syncStatus shouldBeEqualTo SyncStatus.SYNC_NEEDED
    }

    private fun repository() = DatabaseMessageRepository(
        store = store,
        messageDao = messageDao,
        replyMessageDao = database.replyMessageDao(),
        pollDao = database.pollDao(),
        getUser = { randomUser(id = it) },
        currentUser = randomUser(),
        ignoredChannelTypes = emptySet(),
    )

    private fun message(): Message = randomMessage(
        cid = "messaging:general",
        syncStatus = SyncStatus.COMPLETED,
        createdAt = Date(100),
        updatedAt = Date(500),
        deletedAt = null,
        deletedForMe = false,
        replyTo = null,
        poll = null,
    )
}
