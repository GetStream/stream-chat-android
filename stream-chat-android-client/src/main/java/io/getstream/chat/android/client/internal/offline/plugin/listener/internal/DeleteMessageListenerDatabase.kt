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

import io.getstream.chat.android.client.errors.deleteFailureSyncStatus
import io.getstream.chat.android.client.errors.isMessageWindowExpiredError
import io.getstream.chat.android.client.extensions.internal.users
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.database.internal.writeOrRun
import io.getstream.chat.android.client.persistance.repository.MessageRepository
import io.getstream.chat.android.client.persistance.repository.UserRepository
import io.getstream.chat.android.client.plugin.listeners.DeleteMessageListener
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.utils.message.shouldDeleteRemote
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.result.Result
import java.util.Date

/**
 * Listener for requests of message deletion and for message deletion results responsible to
 * change database.
 */
internal class DeleteMessageListenerDatabase(
    private val store: ChatStore?,
    private val clientState: ClientState,
    private val messageRepository: MessageRepository,
    private val userRepository: UserRepository,
) : DeleteMessageListener {

    /**
     * Checks if message can be safely deleted.
     *
     * @param messageId The message id to be deleted.
     */
    override suspend fun onMessageDeletePrecondition(messageId: String): Result<Unit> = store.writeOrRun {
        val localMessage = messageRepository.selectMessage(messageId)
        val currentUserId = clientState.user.value?.id
        // We don't have the message locally, we must attempt to delete the message remotely
        if (localMessage == null) {
            return@writeOrRun Result.Success(Unit)
        }
        // Check if the message is local-only (if attempting remote delete should be skipped
        val shouldDeleteRemote = localMessage.shouldDeleteRemote(currentUserId)
        if (shouldDeleteRemote is Result.Failure) {
            // Delete the message ONLY locally
            messageRepository.deleteChannelMessage(localMessage)
        }
        shouldDeleteRemote
    }

    /**
     * Method called when a request to delete a message in the API happens
     *
     * @param messageId The message id to be deleted.
     * @param hard True if the message is hard deleted.
     */
    override suspend fun onMessageDeleteRequest(messageId: String, hard: Boolean) {
        store.writeOrRun {
            messageRepository.selectMessage(messageId)?.let { message ->
                val networkAvailable = clientState.isNetworkAvailable
                val messageToBeDeleted = message.copy(
                    deletedAt = Date(),
                    syncStatus = if (!networkAvailable) SyncStatus.SYNC_NEEDED else SyncStatus.IN_PROGRESS,
                )

                userRepository.insertUsers(messageToBeDeleted.users())
                messageRepository.insertDeletedMessage(messageToBeDeleted, hard)
            }
        }
    }

    /**
     * Method called when a request for message deletion return. Use it to update database, update messages or
     * to present an error to the user.
     *
     * @param result the result of the API call.
     */
    override suspend fun onMessageDeleteResult(originalMessageId: String, result: Result<Message>) {
        store.writeOrRun {
            when (result) {
                is Result.Success -> {
                    val deleted = result.value.copy(syncStatus = SyncStatus.COMPLETED)
                    if (deleted.deletedAt != null) {
                        // Replaces the delete date of this device with the server's, which later copies of the
                        // message are compared to.
                        val hard = messageRepository.selectIsHardDelete(originalMessageId)
                        messageRepository.insertDeletedMessage(deleted, hard)
                    } else {
                        messageRepository.insertMessage(deleted)
                        // The deleted copy stored on request blocks later inserts of this message, so the status
                        // goes alone.
                        messageRepository.updateMessageSyncStatus(originalMessageId, SyncStatus.COMPLETED)
                    }
                }
                is Result.Failure -> if (result.value.isMessageWindowExpiredError()) {
                    // The local delete only set deletedAt, so without it the copy is the server's again. It is
                    // written past the stored deleted copy, which blocks insertMessage.
                    messageRepository.selectMessage(originalMessageId)?.let { message ->
                        val restored = message.copy(deletedAt = null, syncStatus = SyncStatus.COMPLETED)
                        messageRepository.insertDeletedMessage(restored, hard = false)
                    }
                } else {
                    messageRepository.updateMessageSyncStatus(
                        originalMessageId,
                        result.value.deleteFailureSyncStatus(),
                    )
                }
            }
        }
    }
}
