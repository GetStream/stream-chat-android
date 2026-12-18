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

package io.getstream.chat.android.client.internal.state.plugin.listener.internal

import io.getstream.chat.android.client.api.state.GlobalState
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.thread.internal.ThreadLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.QueryChannelsLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.querythreads.internal.QueryThreadsLogic
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.ModerationAction
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomModeration
import io.getstream.chat.android.randomUser
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

internal class DeleteMessageListenerStateTest {

    private val channelLogic: ChannelLogic = mock()
    private val threadsLogic: QueryThreadsLogic = mock()
    private val activeThreadsLogic = listOf(threadsLogic)
    private val queryChannelsLogic: QueryChannelsLogic = mock()

    private val clientState: ClientState = mock {
        on(it.user) doReturn MutableStateFlow(randomUser())
    }
    private val globalState: GlobalState = mock()
    private val logicRegistry: LogicRegistry = mock {
        on(it.channel(any(), any())) doReturn channelLogic
        on(it.channelFromMessageId(any())) doReturn channelLogic
        on(it.channelFromMessage(any())) doReturn channelLogic
        on(it.getActiveQueryThreadsLogic()) doReturn activeThreadsLogic
        on(it.getActiveQueryChannelsLogic()) doReturn listOf(queryChannelsLogic)
    }

    private val deleteMessageListenerState: DeleteMessageListenerState =
        DeleteMessageListenerState(logicRegistry, clientState, globalState)

    @Test
    fun `when internet is available, the message should be updated as in progress before the request`() = runTest {
        val testMessage = randomMessage(
            cid = randomCID(),
            syncStatus = SyncStatus.SYNC_NEEDED,
        )

        whenever(clientState.isNetworkAvailable) doReturn true
        whenever(channelLogic.getMessage(any())) doReturn testMessage
        whenever(threadsLogic.getMessage(any())) doReturn testMessage

        deleteMessageListenerState.onMessageDeleteRequest(testMessage.id, hard = false)

        verify(channelLogic).upsertMessage(
            argThat { message ->
                // The same ID, but not the status was correctly updated
                message.id == testMessage.id && message.syncStatus == SyncStatus.IN_PROGRESS
            },
        )
        verify(threadsLogic).upsertMessage(
            argThat { message ->
                // The same ID, but not the status was correctly updated
                message.id == testMessage.id && message.syncStatus == SyncStatus.IN_PROGRESS
            },
        )
    }

    @Test
    fun `when internet is not available, the message should be updated as sync needed before the request`() = runTest {
        val testMessage = randomMessage(
            cid = randomCID(),
            syncStatus = SyncStatus.IN_PROGRESS,
        )

        whenever(clientState.isNetworkAvailable) doReturn false
        whenever(channelLogic.getMessage(any())) doReturn testMessage
        whenever(threadsLogic.getMessage(any())) doReturn testMessage

        deleteMessageListenerState.onMessageDeleteRequest(testMessage.id, hard = false)

        verify(channelLogic).upsertMessage(
            argThat { message ->
                // The same ID, but not the status was correctly updated
                message.id == testMessage.id && message.syncStatus == SyncStatus.SYNC_NEEDED
            },
        )
        verify(threadsLogic).upsertMessage(
            argThat { message ->
                // The same ID, but not the status was correctly updated
                message.id == testMessage.id && message.syncStatus == SyncStatus.SYNC_NEEDED
            },
        )
    }

    @Test
    fun `when request is successful, the message should be updated as completed after request`() = runTest {
        val testMessage = randomMessage(
            cid = randomCID(),
            syncStatus = SyncStatus.IN_PROGRESS,
        )

        whenever(clientState.isNetworkAvailable) doReturn true
        whenever(channelLogic.getMessage(any())) doReturn testMessage
        whenever(threadsLogic.getMessage(any())) doReturn testMessage

        deleteMessageListenerState.onMessageDeleteResult(testMessage.id, Result.Success(testMessage))

        verify(channelLogic).upsertMessage(
            argThat { message ->
                // The same ID, but not the status was correctly updated
                message.id == testMessage.id && message.syncStatus == SyncStatus.COMPLETED
            },
        )
        verify(threadsLogic).upsertMessage(
            argThat { message ->
                // The same ID, but not the status was correctly updated
                message.id == testMessage.id && message.syncStatus == SyncStatus.COMPLETED
            },
        )
    }

    @Test
    fun `when the delete window has passed, the message is restored as completed and not retried`() = runTest {
        val deletedMessage = randomMessage(
            cid = randomCID(),
            deletedAt = Date(),
            syncStatus = SyncStatus.IN_PROGRESS,
        )
        val threadLogic: ThreadLogic = mock()
        whenever(logicRegistry.threadFromMessage(any())) doReturn threadLogic
        whenever(channelLogic.getMessage(any())) doReturn deletedMessage
        val windowExpired = Error.NetworkError(message = "expired", serverErrorCode = 142, statusCode = 403)

        deleteMessageListenerState.onMessageDeleteResult(deletedMessage.id, Result.Failure(windowExpired))

        val restored = deletedMessage.copy(deletedAt = null, syncStatus = SyncStatus.COMPLETED)
        verify(channelLogic).restoreMessage(restored)
        verify(threadLogic).restoreMessage(restored)
        verify(threadsLogic).upsertMessage(restored)
        verify(channelLogic, never()).upsertMessage(any())
    }

    @Test
    fun `when request fails, the message should be updated as sync needed after request`() = runTest {
        val testMessage = randomMessage(
            cid = randomCID(),
            syncStatus = SyncStatus.IN_PROGRESS,
        )

        whenever(clientState.isNetworkAvailable) doReturn true
        whenever(channelLogic.getMessage(any())) doReturn testMessage
        whenever(threadsLogic.getMessage(any())) doReturn testMessage

        deleteMessageListenerState.onMessageDeleteResult(testMessage.id, Result.Failure(Error.GenericError("")))

        verify(channelLogic).upsertMessage(
            argThat { message ->
                // The same ID, but not the status was correctly updated
                message.id == testMessage.id && message.syncStatus == SyncStatus.SYNC_NEEDED
            },
        )
        verify(threadsLogic).upsertMessage(
            argThat { message ->
                // The same ID, but not the status was correctly updated
                message.id == testMessage.id && message.syncStatus == SyncStatus.SYNC_NEEDED
            },
        )
    }

    @Test
    fun `when the message is already gone, the message should be updated as completed after request`() = runTest {
        val testMessage = randomMessage(cid = randomCID(), syncStatus = SyncStatus.IN_PROGRESS)
        whenever(channelLogic.getMessage(any())) doReturn testMessage
        whenever(threadsLogic.getMessage(any())) doReturn testMessage

        deleteMessageListenerState.onMessageDeleteResult(testMessage.id, Result.Failure(Error.NetworkError(message = "message has been deleted", serverErrorCode = 16, statusCode = 404)))

        verify(channelLogic).upsertMessage(argThat { syncStatus == SyncStatus.COMPLETED })
        verify(threadsLogic).upsertMessage(argThat { syncStatus == SyncStatus.COMPLETED })
    }

    @Test
    fun `onMessageDeletePrecondition when message not found locally should return Success`() = runTest {
        whenever(logicRegistry.getMessageById(any())) doReturn null

        val result = deleteMessageListenerState.onMessageDeletePrecondition("unknown-message-id")

        assertTrue(result is Result.Success)
    }

    @Test
    fun `onMessageDeletePrecondition when message has moderation bounce should return Failure and delete locally`() =
        runTest {
            val currentUser = randomUser()
            val testMessage = randomMessage(
                id = "msg-1",
                cid = randomCID(),
                user = currentUser,
                type = MessageType.ERROR,
                moderation = randomModeration(action = ModerationAction.bounce),
            )

            whenever(clientState.user) doReturn MutableStateFlow(currentUser)
            whenever(logicRegistry.channelFromMessage(any())) doReturn channelLogic
            whenever(logicRegistry.getActiveQueryThreadsLogic()) doReturn activeThreadsLogic
            whenever(logicRegistry.threadFromMessage(any())) doReturn null
            whenever(logicRegistry.getMessageById(any())) doReturn testMessage

            val result = deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

            assertTrue(result is Result.Failure)
            verify(channelLogic).deleteMessage(argThat { id == testMessage.id })
            verify(threadsLogic).deleteMessage(argThat { id == testMessage.id })
        }

    @Test
    fun `onMessageDeletePrecondition when message is error type should return Failure and delete locally`() = runTest {
        val testMessage = randomMessage(
            id = "msg-1",
            cid = randomCID(),
            type = MessageType.ERROR,
            syncStatus = SyncStatus.COMPLETED,
        )

        whenever(logicRegistry.channelFromMessage(any())) doReturn channelLogic
        whenever(logicRegistry.getActiveQueryThreadsLogic()) doReturn activeThreadsLogic
        whenever(logicRegistry.threadFromMessage(any())) doReturn null
        whenever(logicRegistry.getMessageById(any())) doReturn testMessage

        val result = deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

        assertTrue(result is Result.Failure)
        verify(channelLogic).deleteMessage(argThat { id == testMessage.id })
    }

    @Test
    fun `onMessageDeletePrecondition when message is ephemeral type should return Failure and delete locally`() =
        runTest {
            val testMessage = randomMessage(
                id = "msg-1",
                cid = randomCID(),
                type = MessageType.EPHEMERAL,
                syncStatus = SyncStatus.COMPLETED,
            )

            whenever(logicRegistry.channelFromMessage(any())) doReturn channelLogic
            whenever(logicRegistry.getActiveQueryThreadsLogic()) doReturn activeThreadsLogic
            whenever(logicRegistry.threadFromMessage(any())) doReturn null
            whenever(logicRegistry.getMessageById(any())) doReturn testMessage

            val result = deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

            assertTrue(result is Result.Failure)
            verify(channelLogic).deleteMessage(argThat { id == testMessage.id })
        }

    @Test
    fun `onMessageDeletePrecondition when message has SYNC_NEEDED should return Success`() =
        runTest {
            val testMessage = randomMessage(
                id = "msg-1",
                cid = randomCID(),
                type = MessageType.REGULAR,
                syncStatus = SyncStatus.SYNC_NEEDED,
            )

            whenever(logicRegistry.getMessageById(any())) doReturn testMessage

            val result = deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

            assertTrue(result is Result.Success)
        }

    @Test
    fun `onMessageDeletePrecondition when message has FAILED_PERMANENTLY should return Failure and delete locally`() =
        runTest {
            val testMessage = randomMessage(
                id = "msg-1",
                cid = randomCID(),
                type = MessageType.REGULAR,
                syncStatus = SyncStatus.FAILED_PERMANENTLY,
            )

            whenever(logicRegistry.channelFromMessage(any())) doReturn channelLogic
            whenever(logicRegistry.getActiveQueryThreadsLogic()) doReturn activeThreadsLogic
            whenever(logicRegistry.threadFromMessage(any())) doReturn null
            whenever(logicRegistry.getMessageById(any())) doReturn testMessage

            val result = deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

            assertTrue(result is Result.Failure)
            verify(channelLogic).deleteMessage(argThat { id == testMessage.id })
        }

    @Test
    fun `onMessageDeletePrecondition when thread-only reply is local-only should delete it from the thread`() =
        runTest {
            val threadLogic: ThreadLogic = mock()
            val testMessage = randomMessage(
                id = "msg-1",
                cid = randomCID(),
                parentId = "parent-1",
                showInChannel = false,
                type = MessageType.REGULAR,
                syncStatus = SyncStatus.FAILED_PERMANENTLY,
            )

            whenever(logicRegistry.getMessageById(any())) doReturn testMessage
            whenever(logicRegistry.channelFromMessage(any())) doReturn null
            whenever(logicRegistry.threadFromMessage(any())) doReturn threadLogic

            val result = deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

            assertTrue(result is Result.Failure)
            verify(threadLogic).deleteMessage(argThat { id == testMessage.id })
            verify(channelLogic, never()).deleteMessage(any())
        }

    @Test
    fun `onMessageDeletePrecondition when message is COMPLETED regular should return Success`() = runTest {
        val testMessage = randomMessage(
            id = "msg-1",
            cid = randomCID(),
            type = MessageType.REGULAR,
            syncStatus = SyncStatus.COMPLETED,
        )

        whenever(logicRegistry.getMessageById(any())) doReturn testMessage

        val result = deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

        assertTrue(result is Result.Success)
    }

    @Test
    fun `when a message is deleted only locally, the channel lists should be refreshed`() = runTest {
        val testMessage = randomMessage(cid = randomCID(), type = MessageType.ERROR)
        whenever(logicRegistry.getMessageById(any())) doReturn testMessage

        deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

        verify(queryChannelsLogic).refreshChannelState(testMessage.cid)
    }

    @Test
    fun `when a message is deleted remotely, the channel lists should not be refreshed before the request`() =
        runTest {
            val testMessage = randomMessage(
                cid = randomCID(),
                type = MessageType.REGULAR,
                syncStatus = SyncStatus.COMPLETED,
            )
            whenever(logicRegistry.getMessageById(any())) doReturn testMessage

            deleteMessageListenerState.onMessageDeletePrecondition(testMessage.id)

            verify(queryChannelsLogic, never()).refreshChannelState(any())
        }

    @Test
    fun `when the delete request starts, the channel lists should be refreshed`() = runTest {
        val testMessage = randomMessage(cid = randomCID())
        whenever(clientState.isNetworkAvailable) doReturn true
        whenever(channelLogic.getMessage(any())) doReturn testMessage

        deleteMessageListenerState.onMessageDeleteRequest(testMessage.id, hard = false)

        verify(queryChannelsLogic).refreshChannelState(testMessage.cid)
    }

    @Test
    fun `when the delete request succeeds, the channel lists should be refreshed`() = runTest {
        val testMessage = randomMessage(cid = randomCID())

        deleteMessageListenerState.onMessageDeleteResult(testMessage.id, Result.Success(testMessage))

        verify(queryChannelsLogic).refreshChannelState(testMessage.cid)
    }

    @Test
    fun `when the delete request fails, the channel lists should be refreshed`() = runTest {
        val testMessage = randomMessage(cid = randomCID())
        whenever(channelLogic.getMessage(any())) doReturn testMessage

        deleteMessageListenerState.onMessageDeleteResult(testMessage.id, Result.Failure(Error.GenericError("")))

        verify(queryChannelsLogic).refreshChannelState(testMessage.cid)
    }
}
