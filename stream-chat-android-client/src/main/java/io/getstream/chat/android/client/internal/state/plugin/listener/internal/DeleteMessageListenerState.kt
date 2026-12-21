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
import io.getstream.chat.android.client.errors.deleteFailureSyncStatus
import io.getstream.chat.android.client.errors.isMessageWindowExpiredError
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.plugin.listeners.DeleteMessageListener
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.utils.message.shouldDeleteRemote
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.result.Result
import java.util.Date

/**
 * Listener for requests of message deletion and for message deletion results responsible to
 * change SDK state
 */
internal class DeleteMessageListenerState(
    private val logic: LogicRegistry,
    private val clientState: ClientState,
    private val globalState: GlobalState,
) : DeleteMessageListener {

    /**
     * Checks if message can be safely deleted.
     *
     * @param messageId The message id to be deleted.
     */
    override suspend fun onMessageDeletePrecondition(messageId: String): Result<Unit> {
        val localMessage = logic.getMessageById(messageId)
        val currentUserId = clientState.user.value?.id
        // We don't have the message locally, we must attempt to delete the message remotely
        if (localMessage == null) {
            return Result.Success(Unit)
        }
        // Check if the message is local-only (if attempting remote delete should be skipped)
        val shouldDeleteRemote = localMessage.shouldDeleteRemote(currentUserId)
        if (shouldDeleteRemote is Result.Failure) {
            // Delete the message ONLY locally
            deleteMessage(localMessage)
        }
        return shouldDeleteRemote
    }

    /**
     * Method called when a request to delete a message in the API happens
     *
     * @param messageId The message id to be deleted.
     * @param hard True if the message is hard deleted.
     */
    override suspend fun onMessageDeleteRequest(messageId: String, hard: Boolean) {
        val channelLogic: ChannelLogic? = logic.channelFromMessageId(messageId)

        channelLogic?.getMessage(messageId)?.let { message ->
            val networkAvailable = clientState.isNetworkAvailable
            val messageToBeDeleted = message.copy(
                deletedAt = Date(),
                syncStatus = if (!networkAvailable) SyncStatus.SYNC_NEEDED else SyncStatus.IN_PROGRESS,
            )

            updateMessage(messageToBeDeleted)
        }
    }

    /**
     * Method called when a request for message deletion return. Use it to update database, update messages or
     * to present an error to the user.
     *
     * @param result the result of the API call.
     */
    override suspend fun onMessageDeleteResult(originalMessageId: String, result: Result<Message>) {
        when (result) {
            is Result.Success -> {
                updateMessage(result.value.copy(syncStatus = SyncStatus.COMPLETED))
            }

            is Result.Failure -> {
                logic.channelFromMessageId(originalMessageId)
                    ?.getMessage(originalMessageId)
                    ?.let { originalMessage ->
                        if (result.value.isMessageWindowExpiredError()) {
                            // The local delete only set deletedAt, so without it the copy is the server's again.
                            restoreMessage(originalMessage.copy(deletedAt = null, syncStatus = SyncStatus.COMPLETED))
                        } else {
                            val failureMessage = originalMessage.copy(
                                syncStatus = result.value.deleteFailureSyncStatus(),
                                updatedLocallyAt = Date(),
                            )

                            updateMessage(failureMessage)
                        }
                    }
            }
        }
    }

    private fun updateMessage(message: Message) {
        logic.channelFromMessage(message)?.upsertMessage(message)
        logic.getActiveQueryThreadsLogic().forEach { it.upsertMessage(message) }
        logic.threadFromMessage(message)?.upsertMessage(message)
        logic.getActiveQueryChannelsLogic().forEach { it.refreshChannelState(message.cid) }
    }

    private fun restoreMessage(message: Message) {
        logic.channelFromMessage(message)?.restoreMessage(message)
        logic.getActiveQueryThreadsLogic().forEach { it.upsertMessage(message) }
        logic.threadFromMessage(message)?.restoreMessage(message)
        logic.getActiveQueryChannelsLogic().forEach { it.refreshChannelState(message.cid) }
    }

    private fun deleteMessage(message: Message) {
        logic.channelFromMessage(message)?.deleteMessage(message)
        logic.getActiveQueryThreadsLogic().forEach { it.deleteMessage(message) }
        logic.threadFromMessage(message)?.deleteMessage(message)
        logic.getActiveQueryChannelsLogic().forEach { it.refreshChannelState(message.cid) }
    }
}
