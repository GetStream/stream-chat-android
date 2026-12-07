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
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date

/** The inserts of a message whose stored row is deleted, over a real database. */
@RunWith(AndroidJUnit4::class)
internal class DatabaseMessageRepositoryStoredDeleteTest {

    private lateinit var database: ChatDatabase
    private lateinit var messageDao: MessageDao
    private lateinit var store: ChatStore
    private lateinit var sut: DatabaseMessageRepository

    private val deletedAt = Date(1_000)

    @Before
    fun setUp() {
        database = createRoomDB()
        messageDao = database.messageDao()
        store = ChatStore { block -> database.withTransaction { block() } }
        sut = repository()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a copy that is not deleted does not replace a stored deleted message`() = runTest {
        val deleted = message(deletedAt = deletedAt)
        sut.insertMessage(deleted)

        repository().insertMessage(deleted.copy(deletedAt = null, text = "stale"))

        storedRow(deleted).deletedAt shouldBeEqualTo deletedAt
        storedRow(deleted).text shouldBeEqualTo deleted.text
    }

    @Test
    fun `a copy that is not deleted does not replace a stored message deleted for the user`() = runTest {
        val deleted = message(deletedForMe = true)
        sut.insertMessage(deleted)

        repository().insertMessage(deleted.copy(deletedForMe = false, text = "stale"))

        storedRow(deleted).deletedForMe shouldBeEqualTo true
        storedRow(deleted).text shouldBeEqualTo deleted.text
    }

    @Test
    fun `a later copy of a message stored with a hard delete does not clear the hard delete`() = runTest {
        val deleted = message(deletedAt = deletedAt)
        sut.insertDeletedMessage(deleted, hard = true)

        repository().insertMessage(deleted.copy(text = "edited elsewhere"))

        sut.selectIsHardDelete(deleted.id) shouldBeEqualTo true
    }

    @Test
    fun `a copy inserted in the write that stored the delete does not replace it`() = runTest {
        val deleted = message(deletedAt = deletedAt)
        val other = repository()

        store.write {
            sut.insertDeletedMessage(deleted, hard = false)
            other.insertMessage(deleted.copy(deletedAt = null, text = "stale"))
        }

        storedRow(deleted).deletedAt shouldBeEqualTo deletedAt
    }

    @Test
    fun `a copy that was skipped is not read back`() = runTest {
        val deleted = message(deletedAt = deletedAt)
        sut.insertMessage(deleted)
        val other = repository()

        other.insertMessage(deleted.copy(deletedAt = null, text = "stale"))

        other.selectMessage(deleted.id)?.deletedAt shouldBeEqualTo deletedAt
    }

    @Test
    fun `a deleted message whose write was rolled back does not stop a later insert`() = runTest {
        val deleted = message(deletedAt = deletedAt)
        rolledBackWrite { sut.insertMessage(deleted) }

        sut.insertMessage(deleted.copy(deletedAt = null))

        storedRow(deleted).deletedAt shouldBeEqualTo null
    }

    @Test
    fun `a rolled back write keeps the deletes stored before it`() = runTest {
        val stored = message(deletedAt = deletedAt)
        val failed = message(deletedAt = deletedAt)
        sut.insertMessage(stored)
        rolledBackWrite { sut.insertMessage(failed) }

        sut.insertMessages(listOf(stored.copy(deletedAt = null), failed.copy(deletedAt = null)))

        storedRow(stored).deletedAt shouldBeEqualTo deletedAt
        storedRow(failed).deletedAt shouldBeEqualTo null
    }

    @Test
    fun `a stored message is replaced by its deleted copy`() = runTest {
        val message = message()
        sut.insertMessage(message)

        sut.insertMessage(message.copy(deletedAt = deletedAt))

        storedRow(message).deletedAt shouldBeEqualTo deletedAt
    }

    @Test
    fun `a deleted message removed with the messages of its channel is stored by a later insert`() = runTest {
        val deleted = message(deletedAt = deletedAt)
        sut.insertDeletedMessage(deleted, hard = false)
        sut.deleteChannelMessages(deleted.cid)

        sut.insertMessage(deleted)

        storedRow(deleted).deletedAt shouldBeEqualTo deletedAt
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

    private suspend fun storedRow(message: Message): MessageInnerEntity =
        checkNotNull(messageDao.select(message.id)).messageInnerEntity

    private suspend fun rolledBackWrite(block: suspend () -> Unit) {
        runCatching {
            store.write {
                block()
                error("failed write")
            }
        }
    }

    private fun message(deletedAt: Date? = null, deletedForMe: Boolean = false): Message = randomMessage(
        cid = "messaging:general",
        syncStatus = SyncStatus.COMPLETED,
        deletedAt = deletedAt,
        deletedForMe = deletedForMe,
        replyTo = null,
        poll = null,
    )
}
