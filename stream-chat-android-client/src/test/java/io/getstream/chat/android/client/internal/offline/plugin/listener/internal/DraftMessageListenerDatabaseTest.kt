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

package io.getstream.chat.android.client.internal.offline.plugin.listener.internal

import io.getstream.chat.android.client.internal.offline.repository.database.internal.testChatStore
import io.getstream.chat.android.client.persistance.repository.MessageRepository
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.QueryDraftsResult
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomString
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.util.Date

internal class DraftMessageListenerDatabaseTest {

    private val messageRepository: MessageRepository = mock()
    private val listener = DraftMessageListenerDatabase(testChatStore(), messageRepository)
    private val listenerWithoutRetries =
        DraftMessageListenerDatabase(testChatStore(), messageRepository, retriesFailedDrafts = false)

    @BeforeEach
    fun setup() {
        Mockito.reset(messageRepository)
    }

    @Test
    fun `onCreateDraftMessageRequest should persist the draft as pending before the request completes`() = runTest {
        val draftMessage = randomDraftMessage()

        listener.onCreateDraftMessageRequest(
            channelType = randomString(),
            channelId = randomString(),
            message = draftMessage,
        )

        verify(messageRepository).insertPendingDraftMessage(draftMessage)
    }

    @Test
    fun `onCreateDraftMessageResult should store the server copy as synced on success`() = runTest {
        val draftMessage = randomDraftMessage()
        val serverCopy = draftMessage.copy(createdAt = Date())

        listener.onCreateDraftMessageResult(
            result = Result.Success(serverCopy),
            channelType = randomString(),
            channelId = randomString(),
            message = draftMessage,
        )

        verify(messageRepository).insertDraftMessage(serverCopy)
    }

    @Test
    fun `onCreateDraftMessageResult should keep the draft pending on a temporary error`() = runTest {
        val draftMessage = randomDraftMessage()

        listener.onCreateDraftMessageResult(
            result = Result.Failure(temporaryError()),
            channelType = randomString(),
            channelId = randomString(),
            message = draftMessage,
        )

        verify(messageRepository, never()).insertDraftMessage(any())
    }

    @Test
    fun `onCreateDraftMessageResult should store the local draft as synced on a permanent error`() = runTest {
        val draftMessage = randomDraftMessage()

        listener.onCreateDraftMessageResult(
            result = Result.Failure(permanentError()),
            channelType = randomString(),
            channelId = randomString(),
            message = draftMessage,
        )

        verify(messageRepository).insertDraftMessage(draftMessage)
    }

    @Test
    fun `onDeleteDraftMessagesRequest should hide the draft before the request completes`() = runTest {
        val draftMessage = randomDraftMessage()

        listener.onDeleteDraftMessagesRequest(
            channelType = randomString(),
            channelId = randomString(),
            message = draftMessage,
        )

        verify(messageRepository).markDraftMessageDeleted(draftMessage)
    }

    @Test
    fun `onDeleteDraftMessagesResult should delete the hidden draft on success`() = runTest {
        val draftMessage = randomDraftMessage()

        listener.onDeleteDraftMessagesResult(
            result = Result.Success(Unit),
            channelType = randomString(),
            channelId = randomString(),
            message = draftMessage,
        )

        verify(messageRepository).deleteDraftMessage(draftMessage)
    }

    @Test
    fun `onDeleteDraftMessagesResult should delete the hidden draft when the server has no draft`() = runTest {
        val draftMessage = randomDraftMessage()

        listener.onDeleteDraftMessagesResult(
            result = Result.Failure(permanentError()),
            channelType = randomString(),
            channelId = randomString(),
            message = draftMessage,
        )

        verify(messageRepository).deleteDraftMessage(draftMessage)
    }

    @Test
    fun `onDeleteDraftMessagesResult should keep the deletion pending on a temporary error`() = runTest {
        val draftMessage = randomDraftMessage()

        listener.onDeleteDraftMessagesResult(
            result = Result.Failure(temporaryError()),
            channelType = randomString(),
            channelId = randomString(),
            message = draftMessage,
        )

        verify(messageRepository, never()).deleteDraftMessage(any())
    }

    @Test
    fun `onCreateDraftMessageResult should store nothing when the draft was saved again meanwhile`() = runTest {
        val first = randomDraftMessage()
        val second = first.copy(text = randomString())
        listener.onCreateDraftMessageRequest(randomString(), randomString(), first)
        listener.onCreateDraftMessageRequest(randomString(), randomString(), second)

        listener.onCreateDraftMessageResult(Result.Success(first), randomString(), randomString(), first)
        verify(messageRepository, never()).insertDraftMessage(any())

        listener.onCreateDraftMessageResult(Result.Success(second), randomString(), randomString(), second)
        verify(messageRepository).insertDraftMessage(second)
    }

    @Test
    fun `onCreateDraftMessageResult should store nothing when the result of a later save came first`() = runTest {
        val first = randomDraftMessage()
        val second = first.copy(text = randomString())
        listener.onCreateDraftMessageRequest(randomString(), randomString(), first)
        listener.onCreateDraftMessageRequest(randomString(), randomString(), second)
        listener.onCreateDraftMessageResult(Result.Failure(temporaryError()), randomString(), randomString(), second)

        listener.onCreateDraftMessageResult(Result.Success(first), randomString(), randomString(), first)

        verify(messageRepository, never()).insertDraftMessage(any())
    }

    @Test
    fun `onCreateDraftMessageResult should store nothing on a permanent error when the draft was saved again`() =
        runTest {
            val first = randomDraftMessage()
            val second = first.copy(text = randomString())
            listener.onCreateDraftMessageRequest(randomString(), randomString(), first)
            listener.onCreateDraftMessageRequest(randomString(), randomString(), second)

            listener.onCreateDraftMessageResult(
                Result.Failure(permanentError()),
                randomString(),
                randomString(),
                first,
            )

            verify(messageRepository, never()).insertDraftMessage(any())
        }

    @Test
    fun `onCreateDraftMessageResult should store nothing when the draft was deleted meanwhile`() = runTest {
        val draftMessage = randomDraftMessage()
        listener.onCreateDraftMessageRequest(randomString(), randomString(), draftMessage)
        listener.onDeleteDraftMessagesRequest(randomString(), randomString(), draftMessage)

        listener.onCreateDraftMessageResult(Result.Success(draftMessage), randomString(), randomString(), draftMessage)

        verify(messageRepository, never()).insertDraftMessage(any())
    }

    @Test
    fun `onCreateDraftMessageResult should store nothing after a deletion when drafts are not retried`() = runTest {
        val draftMessage = randomDraftMessage()
        val serverCopy = draftMessage.copy(createdAt = Date())
        listenerWithoutRetries.onCreateDraftMessageRequest(randomString(), randomString(), draftMessage)
        listenerWithoutRetries.onDeleteDraftMessagesRequest(randomString(), randomString(), draftMessage)

        listenerWithoutRetries
            .onCreateDraftMessageResult(Result.Success(serverCopy), randomString(), randomString(), draftMessage)

        verify(messageRepository, never()).insertDraftMessage(serverCopy)
    }

    @Test
    fun `onCreateDraftMessageResult should store the server copy when every earlier change has returned`() = runTest {
        val first = randomDraftMessage()
        val second = first.copy(text = randomString())
        listener.onCreateDraftMessageRequest(randomString(), randomString(), first)
        listener.onCreateDraftMessageRequest(randomString(), randomString(), second)
        listener.onCreateDraftMessageResult(Result.Success(second), randomString(), randomString(), second)
        listener.onCreateDraftMessageResult(Result.Success(first), randomString(), randomString(), first)
        val third = first.copy(text = randomString())
        listener.onCreateDraftMessageRequest(randomString(), randomString(), third)

        listener.onCreateDraftMessageResult(Result.Success(third), randomString(), randomString(), third)

        verify(messageRepository).insertDraftMessage(third)
        verify(messageRepository, never()).insertDraftMessage(first)
    }

    @Test
    fun `onDeleteDraftMessagesResult should keep the draft that was saved after the deletion`() = runTest {
        val deleted = randomDraftMessage()
        val saved = deleted.copy(text = randomString())
        listener.onDeleteDraftMessagesRequest(randomString(), randomString(), deleted)
        listener.onCreateDraftMessageRequest(randomString(), randomString(), saved)

        listener.onDeleteDraftMessagesResult(Result.Success(Unit), randomString(), randomString(), deleted)

        verify(messageRepository, never()).deleteDraftMessage(any())
    }

    @Test
    fun `onCreateDraftMessageResult should store the server copy of a draft of another channel or thread`() = runTest {
        val draftMessage = randomDraftMessage(parentId = null)
        listener.onCreateDraftMessageRequest(randomString(), randomString(), draftMessage)
        listener.onCreateDraftMessageRequest(randomString(), randomString(), draftMessage.copy(cid = randomCID()))
        listener.onCreateDraftMessageRequest(randomString(), randomString(), draftMessage.copy(parentId = randomString()))

        listener.onCreateDraftMessageResult(Result.Success(draftMessage), randomString(), randomString(), draftMessage)

        verify(messageRepository).insertDraftMessage(draftMessage)
    }

    @Test
    fun `onCreateDraftMessageRequest should persist the draft as synced when drafts are not retried`() = runTest {
        val draftMessage = randomDraftMessage()

        listenerWithoutRetries.onCreateDraftMessageRequest(randomString(), randomString(), draftMessage)

        verify(messageRepository).insertDraftMessage(draftMessage)
        verify(messageRepository, never()).insertPendingDraftMessage(any())
    }

    @Test
    fun `onDeleteDraftMessagesRequest should delete the draft when drafts are not retried`() = runTest {
        val draftMessage = randomDraftMessage()

        listenerWithoutRetries.onDeleteDraftMessagesRequest(randomString(), randomString(), draftMessage)

        verify(messageRepository).deleteDraftMessage(draftMessage.cid, draftMessage.parentId)
        verify(messageRepository, never()).markDraftMessageDeleted(any())
    }

    @Test
    fun `onQueryDraftMessagesResult should store the drafts that have no local change waiting on success`() = runTest {
        val draftMessages = listOf(randomDraftMessage(), randomDraftMessage())

        listener.onQueryDraftMessagesResult(
            Result.Success(QueryDraftsResult(draftMessages, null)),
            Filters.neutral(),
            2,
            null,
            QuerySortByField.ascByName("created_at"),
        )

        draftMessages.forEach { message ->
            verify(messageRepository).insertDraftMessageUnlessPending(message)
        }
        verify(messageRepository, never()).insertDraftMessage(any())
    }

    @Test
    fun `onQueryDraftMessagesResult should not update state on error`() = runTest {
        listener.onQueryDraftMessagesResult(
            Result.Failure(Error.GenericError("")),
            Filters.neutral(),
            2,
            null,
            QuerySortByField.ascByName("created_at"),
        )

        verify(messageRepository, never()).insertDraftMessageUnlessPending(any())
        verify(messageRepository, never()).insertDraftMessage(any())
    }

    private fun permanentError() = Error.NetworkError(message = randomString(), serverErrorCode = 4, statusCode = 404)

    private fun temporaryError() = Error.NetworkError(message = randomString(), serverErrorCode = -1, statusCode = 500)
}
