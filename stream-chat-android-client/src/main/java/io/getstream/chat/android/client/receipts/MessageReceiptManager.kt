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

package io.getstream.chat.android.client.receipts

import io.getstream.chat.android.client.api.ChatApi
import io.getstream.chat.android.client.api.models.QueryChannelRequest
import io.getstream.chat.android.client.extensions.cidToTypeAndId
import io.getstream.chat.android.client.extensions.getCreatedAtOrDefault
import io.getstream.chat.android.client.extensions.internal.NEVER
import io.getstream.chat.android.client.extensions.internal.lastMessage
import io.getstream.chat.android.client.extensions.userRead
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.persistence.repository.MessageReceiptRepository
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import io.getstream.log.taggedLogger
import java.util.Date

/**
 * Manages message delivery receipts: creating and storing them in the repository
 * for later reporting to the server.
 *
 * @param now Function to provide the current date.
 * @param getRepositoryFacade Function to provide the [RepositoryFacade] tied to the currently logged in user.
 * @param getConfirmedUser Function to provide the current user once the server has returned it, used when the
 * repository has no current user, such as with offline support disabled.
 * @param getActiveChannel Function to provide the config, reads and own capabilities of the channel with the given cid
 * from memory, if it is held there.
 * @param messageReceiptRepository The [MessageReceiptRepository] to store the created receipts.
 * @param api The [ChatApi] to fetch data if needed.
 */
internal class MessageReceiptManager(
    private val now: () -> Date,
    private val getRepositoryFacade: () -> RepositoryFacade,
    private val getConfirmedUser: () -> User?,
    private val getActiveChannel: (cid: String) -> Channel?,
    private val messageReceiptRepository: MessageReceiptRepository,
    private val api: ChatApi,
) {

    private val repositoryFacade: RepositoryFacade
        get() = getRepositoryFacade()

    private val logger by taggedLogger("Chat:MessageReceiptManager")

    /**
     * Request to mark the given channels as delivered
     * if delivery receipts are enabled for the current user.
     *
     * A channel can have a message marked as delivered only if:
     * - Delivery events are enabled in the channel config
     * - The current user has the mark-delivered capability, or the channel has no capabilities yet
     *
     * A delivery message candidate is the last non-deleted message in the channel that:
     * - It was not sent by the current user
     * - Is not shadow banned
     * - Was not sent by a muted user
     * - Is not yet marked as read by the current user
     * - Is not yet marked as delivered by the current user
     */
    suspend fun markChannelsAsDelivered(channels: List<Channel>) {
        val currentUser = retrieveCurrentUser() ?: run {
            logger.w { "[markChannelsAsDelivered] Current user not found" }
            return
        }

        if (!currentUser.isDeliveryReceiptsEnabled) return

        val deliveredMessageCandidates = channels.mapNotNull { channel ->
            channel.lastMessage?.takeIf { lastNonDeletedMessage ->
                canMarkMessageAsDelivered(currentUser, channel, lastNonDeletedMessage)
            }
        }
        markMessagesAsDelivered(messages = deliveredMessageCandidates)
    }

    /**
     * Request to mark the given message as delivered
     * if delivery receipts are enabled for the current user.
     *
     * @see [markChannelsAsDelivered] for the conditions to mark a message as delivered.
     */
    suspend fun markMessageAsDelivered(message: Message): Boolean {
        val currentUser = retrieveCurrentUser() ?: run {
            logger.w { "[markMessageAsDelivered] Current user not found" }
            return false
        }

        if (!currentUser.isDeliveryReceiptsEnabled) return false

        val channel = retrieveChannel(message.cid) ?: run {
            logger.w { "[markMessageAsDelivered] Channel ${message.cid} not found" }
            return false
        }

        if (canMarkMessageAsDelivered(currentUser, channel, message)) {
            return markMessagesAsDelivered(messages = listOf(message))
        }

        return false
    }

    /**
     * Request to mark the message with the given id as delivered.
     *
     * @see [markChannelsAsDelivered] for the conditions to mark a message as delivered.
     */
    suspend fun markMessageAsDelivered(messageId: String): Boolean {
        val message = retrieveMessage(messageId) ?: run {
            logger.w { "[markMessageAsDelivered] Message $messageId not found" }
            return false
        }

        return markMessageAsDelivered(message)
    }

    private suspend fun retrieveCurrentUser(): User? =
        repositoryFacade.selectUser(userId = "me") ?: getConfirmedUser()

    private suspend fun retrieveChannel(cid: String): Channel? =
        repositoryFacade.selectChannelWithoutMessages(cid)
            // Until the channel is loaded its state has the default config, which would let receipts through for
            // channels with delivery events disabled. Only a config from the server has a creation date.
            ?: getActiveChannel(cid)?.takeIf { channel -> channel.config.createdAt != null }
            ?: run {
                val (channelType, channelId) = cid.cidToTypeAndId()
                // The read state is only returned with the channel state, and only when at least one member is loaded.
                // The current user's read is always included, so a single member is enough.
                val request = QueryChannelRequest()
                    .withMessages(limit = 0)
                    .withMembers(limit = 1, offset = 0)
                api.queryChannel(channelType, channelId, request)
                    .await().getOrNull()
            }

    private suspend fun retrieveMessage(id: String): Message? =
        repositoryFacade.selectMessage(id) ?: run {
            api.getMessage(id)
                .await().getOrNull()
        }

    private suspend fun markMessagesAsDelivered(messages: List<Message>): Boolean {
        if (messages.isEmpty()) {
            logger.w { "[markMessagesAsDelivered] No receipts to send" }
            return false
        }

        logger.d { "[markMessagesAsDelivered] Processing delivery receipts for ${messages.size} messages…" }

        val receipts = messages.map { message -> message.toDeliveryReceipt() }
        messageReceiptRepository.upsertMessageReceipts(receipts)

        logger.d { "[markMessagesAsDelivered] ${messages.size} delivery receipts upserted" }

        return true
    }

    private fun canMarkMessageAsDelivered(
        currentUser: User,
        channel: Channel,
        message: Message,
    ): Boolean {
        // Check if delivery events are enabled for the channel
        if (!channel.config.deliveryEventsEnabled) {
            logger.w { "[canMarkMessageAsDelivered] Delivery events disabled for channel ${channel.cid}" }
            return false
        }

        // No capabilities means the channel was not loaded from the server yet, so the server decides
        val capabilities = channel.ownCapabilities
        if (capabilities.isNotEmpty() && ChannelCapabilities.MARK_DELIVERED !in capabilities) {
            logger.w { "[canMarkMessageAsDelivered] No mark-delivered capability for channel ${channel.cid}" }
            return false
        }

        // Do not send delivery receipts for messages sent by the current user
        if (message.user.id == currentUser.id) {
            logger.w {
                "[canMarkMessageAsDelivered] Message ${message.id} was sent by the current user ${currentUser.id}"
            }
            return false
        }

        // Do not send delivery receipts for shadowed messages
        if (message.shadowed) {
            logger.w { "[canMarkMessageAsDelivered] Message ${message.id} is shadowed" }
            return false
        }

        // Do not send delivery receipts for messages sent by muted users
        if (currentUser.mutes.any { mute -> mute.target?.id == message.user.id }) {
            logger.w { "[canMarkMessageAsDelivered] Message ${message.id} was sent by a muted user ${message.user.id}" }
            return false
        }

        // Do not send delivery receipts for thread replies (which are not sent in channel)
        if (message.parentId != null && !message.showInChannel) {
            logger.w { "[canMarkMessageAsDelivered] Message ${message.id} is a reply and not shown in channel" }
            return false
        }

        val userRead = channel.userRead(currentUser.id) ?: run {
            logger.w {
                "[canMarkMessageAsDelivered] No read state for user ${currentUser.id} in channel ${channel.cid}"
            }
            return false
        }

        val createdAt = message.getCreatedAtOrDefault(NEVER)

        // Check if the last message is already marked as read
        if (createdAt <= userRead.lastRead) {
            logger.w { "[canMarkMessageAsDelivered] Message ${message.id} is already marked as read" }
            return false
        }

        // Check if the last message is already marked as delivered
        if (createdAt <= (userRead.lastDeliveredAt ?: NEVER)) {
            logger.w { "[canMarkMessageAsDelivered] Message ${message.id} is already marked as delivered" }
            return false
        }

        return true
    }

    private fun Message.toDeliveryReceipt() = MessageReceipt(
        messageId = id,
        cid = cid,
        createdAt = now(),
    )
}
