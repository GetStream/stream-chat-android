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

import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.database.internal.testChatStore
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

internal class DatabaseMessageRepositoryDeletedIdsTest {

    private val messageDao: MessageDao = mock {
        onBlocking { selectDeletes(any()) } doReturn emptyList()
    }
    private val store: ChatStore = testChatStore()
    private val sut = repository()

    @Test
    fun `a deleted message inserted in a rolled back write is stored by a later insert`() = runTest {
        val message = deletedMessage()
        rolledBackWrite { sut.insertMessage(message) }

        sut.insertMessage(message)

        verifyInserted(message, times = 2)
    }

    @Test
    fun `a deleted message that was stored is not inserted again`() = runTest {
        val message = deletedMessage()
        sut.insertMessage(message)

        sut.insertMessage(message.copy(text = "edited elsewhere"))

        verify(messageDao, times(1)).insert(any<List<MessageEntity>>())
    }

    @Test
    fun `a deleted message inserted twice in one write is stored once`() = runTest {
        val message = deletedMessage()

        store.write {
            sut.insertMessage(message)
            sut.insertMessage(message.copy(text = "edited elsewhere"))
        }

        verify(messageDao, times(1)).insert(any<List<MessageEntity>>())
    }

    @Test
    fun `a message deleted in a write is still read as deleted after a later insert in that write`() = runTest {
        val message = deletedMessage()

        val read = store.write {
            sut.insertDeletedMessage(message, hard = false)
            sut.insertMessage(message.copy(text = "edited elsewhere"))
            sut.selectMessage(message.id)
        }

        read shouldBeEqualTo message
    }

    @Test
    fun `a message whose stored delete was rolled back is stored by a later insert`() = runTest {
        val message = deletedMessage()
        rolledBackWrite { sut.insertDeletedMessage(message, hard = true) }

        sut.insertMessage(message.copy(text = "edited elsewhere"))

        verify(messageDao, times(2)).insert(any<List<MessageEntity>>())
    }

    @Test
    fun `a message whose removal was rolled back is stored by a later insert`() = runTest {
        val message = storedMessage()
        rolledBackWrite { sut.deleteChannelMessage(message) }

        sut.insertMessage(message)

        verifyInserted(message)
    }

    @Test
    fun `a removed message is not inserted again`() = runTest {
        val message = storedMessage()
        sut.deleteChannelMessage(message)

        sut.insertMessage(message)

        verify(messageDao, never()).insert(any<List<MessageEntity>>())
        verify(messageDao, never()).selectDeletes(any())
    }

    @Test
    fun `a message removed in a write is not inserted again in that write`() = runTest {
        val message = storedMessage()

        store.write {
            sut.deleteChannelMessage(message)
            sut.insertMessage(message)
        }

        verify(messageDao, never()).insert(any<List<MessageEntity>>())
        verify(messageDao, never()).selectDeletes(any())
    }

    @Test
    fun `messages whose removal was rolled back are stored by a later insert`() = runTest {
        val messages = listOf(storedMessage(), storedMessage())
        rolledBackWrite { sut.deleteMessages(messages) }

        sut.insertMessages(messages)

        verify(messageDao).insert(argThat<List<MessageEntity>> { size == 2 })
    }

    @Test
    fun `removed messages are not inserted again`() = runTest {
        val messages = listOf(storedMessage(), storedMessage())
        sut.deleteMessages(messages)

        sut.insertMessages(messages)

        verify(messageDao, never()).insert(any<List<MessageEntity>>())
    }

    @Test
    fun `a message whose stored row is deleted is not inserted`() = runTest {
        val message = deletedMessage()
        val other = storedMessage()
        whenever(messageDao.selectDeletes(listOf(message.id, other.id))) doReturn listOf(message.storedDelete())
        whenever(messageDao.select(listOf(message.id))) doReturn listOf(message.toEntity())

        sut.insertMessages(listOf(message.copy(deletedAt = null), other))

        verifyInserted(other)
    }

    @Test
    fun `the next copy of a message skipped for its stored delete is skipped without a write`() = runTest {
        val message = deletedMessage()
        whenever(messageDao.selectDeletes(listOf(message.id))) doReturn listOf(message.storedDelete())
        whenever(messageDao.select(listOf(message.id))) doReturn listOf(message.toEntity())
        sut.insertMessage(message.copy(deletedAt = null))

        sut.insertMessage(message.copy(deletedAt = null))

        verify(messageDao, times(1)).selectDeletes(any())
        verify(messageDao, never()).insert(any<List<MessageEntity>>())
    }

    @Test
    fun `a deleted message read in a write is not inserted after the write`() = runTest {
        val message = deletedMessage()
        whenever(messageDao.select(message.id)) doReturn message.toEntity()
        store.write { sut.selectMessage(message.id) }

        sut.insertMessage(message.copy(text = "edited elsewhere"))

        verify(messageDao, never()).insert(any<List<MessageEntity>>())
    }

    @Test
    fun `a deleted message read in a write is not inserted in that write`() = runTest {
        val message = deletedMessage()
        whenever(messageDao.select(message.id)) doReturn message.toEntity()

        store.write {
            sut.selectMessage(message.id)
            sut.insertMessage(message.copy(text = "edited elsewhere"))
        }

        verify(messageDao, never()).insert(any<List<MessageEntity>>())
    }

    @Test
    fun `a deleted message read outside a write is not inserted`() = runTest {
        val message = deletedMessage()
        whenever(messageDao.select(message.id)) doReturn message.toEntity()
        whenever(messageDao.selectDeletes(listOf(message.id))) doReturn listOf(message.storedDelete())
        whenever(messageDao.select(listOf(message.id))) doReturn listOf(message.toEntity())
        sut.selectMessage(message.id)

        rolledBackWrite { sut.insertMessage(message.copy(text = "edited elsewhere")) }
        sut.insertMessage(message.copy(text = "edited elsewhere"))

        verify(messageDao, never()).insert(any<List<MessageEntity>>())
    }

    @Test
    fun `a deleted message waiting to be stored is stored after another write carried it`() = runTest {
        val message = deletedMessage()
        val running = CompletableDeferred<Unit>()
        launch {
            store.write {
                running.await()
                sut.insertMessages(listOf(message, storedMessage()))
            }
        }
        runCurrent()
        launch { sut.insertMessage(message) }
        runCurrent()

        running.complete(Unit)
        advanceUntilIdle()

        verifyInserted(message)
    }

    @Test
    fun `a message that is not deleted is stored again when it changes`() = runTest {
        val message = storedMessage()
        sut.insertMessage(message)

        sut.insertMessage(message.copy(text = "edited"))

        verifyInserted(message, times = 2)
    }

    @Test
    fun `an insert that waited for a removal to be stored does not bring the message back`() = runTest {
        val message = storedMessage()
        val removal = CompletableDeferred<Unit>()
        whenever(messageDao.deleteMessage(any(), any())) doSuspendableAnswer { removal.await() }
        launch { sut.deleteChannelMessage(message) }
        runCurrent()
        launch { sut.insertMessage(message) }
        runCurrent()

        removal.complete(Unit)
        advanceUntilIdle()

        verify(messageDao, never()).insert(any<List<MessageEntity>>())
        sut.selectMessage(message.id).shouldBeNull()
    }

    @Test
    fun `an insert that waited for a delete to be stored does not replace it`() = runTest {
        val message = deletedMessage()
        val delete = CompletableDeferred<Unit>()
        var stored = false
        whenever(messageDao.insert(any<List<MessageEntity>>())) doSuspendableAnswer {
            delete.await()
            stored = true
        }
        whenever(messageDao.selectDeletes(any())) doAnswer {
            if (stored) listOf(message.storedDelete()) else emptyList()
        }
        whenever(messageDao.select(listOf(message.id))) doReturn listOf(message.toEntity())
        launch { sut.insertDeletedMessage(message, hard = false) }
        runCurrent()
        // Another repository, so the copy is not skipped as cached before it waits.
        launch { repository().insertMessage(message.copy(deletedAt = null)) }
        runCurrent()

        delete.complete(Unit)
        advanceUntilIdle()

        verifyInserted(message)
    }

    @Test
    fun `an insert that waited for a removal that was rolled back stores the message`() = runTest {
        val message = storedMessage()
        val removal = CompletableDeferred<Unit>()
        whenever(messageDao.deleteMessage(any(), any())) doSuspendableAnswer {
            removal.await()
            error("failed write")
        }
        launch { runCatching { sut.deleteChannelMessage(message) } }
        runCurrent()
        launch { sut.insertMessage(message) }
        runCurrent()

        removal.complete(Unit)
        advanceUntilIdle()

        verifyInserted(message)
    }

    private fun repository() = DatabaseMessageRepository(
        store = store,
        messageDao = messageDao,
        replyMessageDao = mock { onBlocking { selectByIds(any()) } doReturn emptyList() },
        pollDao = mock<PollDao>(),
        getUser = { randomUser(id = it) },
        currentUser = randomUser(),
        ignoredChannelTypes = emptySet(),
    )

    private suspend fun rolledBackWrite(block: suspend () -> Unit) {
        runCatching {
            store.write {
                block()
                error("failed write")
            }
        }
    }

    private suspend fun verifyInserted(message: Message, times: Int = 1) {
        verify(messageDao, times(times)).insert(
            argThat<List<MessageEntity>> { single().messageInnerEntity.id == message.id },
        )
    }

    private fun deletedMessage(): Message = storedMessage().copy(deletedAt = Date(1_000))

    private fun Message.storedDelete() = StoredDelete(id, deletedAt, syncStatus)

    // Updated before the delete, so a copy that is not deleted is older than it.
    private fun storedMessage(): Message = randomMessage(
        syncStatus = SyncStatus.COMPLETED,
        updatedAt = Date(500),
        deletedAt = null,
        deletedForMe = false,
        replyTo = null,
        poll = null,
    )
}
