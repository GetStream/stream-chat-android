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

package io.getstream.chat.android.client.persistance.repository

import io.getstream.chat.android.client.query.pagination.AnyChannelPaginationRequest
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.MemberInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import java.util.Date

/**
 * Repository to read and write [Message] data.
 */
@InternalStreamChatApi
@Suppress("TooManyFunctions")
public interface MessageRepository {

    /**
     * Select messages for a channel in a desired page.
     *
     * @param cid String.
     * @param pagination [AnyChannelPaginationRequest]
     */
    public suspend fun selectMessagesForChannel(
        cid: String,
        pagination: AnyChannelPaginationRequest?,
    ): List<Message>

    /**
     * Select messages for a thread in a desired page.
     *
     * @param messageId String.
     * @param limit limit of messages
     */
    public suspend fun selectMessagesForThread(
        messageId: String,
        limit: Int,
    ): List<Message>

    /**
     * Selects all messages from a given user.
     *
     * @param userId The user ID to filter messages.
     */
    public suspend fun selectAllUserMessages(userId: String): List<Message>

    /**
     * Selects all messages from a given user in a given channel.
     *
     * @param cid The channel ID to filter messages.
     * @param userId The user ID to filter messages.
     */
    public suspend fun selectAllChannelUserMessages(cid: String, userId: String): List<Message>

    /**
     * Replaces the [Message.member] snapshot on every message a given user authored in a given channel.
     *
     * Only that field is written, so a message being modified elsewhere at the same time is not overwritten.
     *
     * @param cid The channel ID to filter messages.
     * @param userId The user ID to filter messages.
     * @param member The member snapshot to store, or null to clear it.
     */
    public suspend fun updateChannelUserMessagesMember(cid: String, userId: String, member: MemberInfo?)

    /**
     * Selects messages by IDs.
     *
     * @param messageIds A list of [Message.id] as query specification.
     *
     * @return A list of messages found in repository.
     */
    public suspend fun selectMessages(messageIds: List<String>): List<Message>

    /**
     * Selects the last message of each of the channels with the given [cids] that has one: the newest message
     * shown in the channel.
     */
    public suspend fun selectLastMessagesForChannels(cids: List<String>): List<Message> =
        cids.mapNotNull { cid -> selectMessagesForChannel(cid, AnyChannelPaginationRequest(1)).lastOrNull() }

    /**
     * Reads the message with passed ID.
     *
     * @param messageId String.
     */
    public suspend fun selectMessage(messageId: String): Message?

    /**
     * Selects all messages with a poll with the passed ID.
     *
     * @param pollId The ID of the poll.
     *
     * @return A list of messages with the poll.
     */
    public suspend fun selectMessagesWithPoll(pollId: String): List<Message>

    /**
     * Inserts many messages.
     *
     * @param messages list of [Message]
     */
    public suspend fun insertMessages(messages: List<Message>)

    /**
     * Inserts a messages.
     *
     * @param message [Message]
     */
    public suspend fun insertMessage(message: Message)

    /**
     * Deletes all messages before a message with passed ID.
     *
     * @param cid of message - String.
     * @param hideMessagesBefore Boolean.
     */
    public suspend fun deleteChannelMessagesBefore(cid: String, hideMessagesBefore: Date)

    /**
     * Deletes all messages from a channel.
     *
     * @param cid of message - String.
     */
    public suspend fun deleteChannelMessages(cid: String)

    /**
     * Deletes message.
     *
     * @param message [Message]
     */
    public suspend fun deleteChannelMessage(message: Message)

    /**
     * Deletes the list of [Message] objects.
     *
     * @param messages List of [Message]s to delete.
     */
    public suspend fun deleteMessages(messages: List<Message>)

    /**
     * Inserts [message], deleted by the current user, and stores whether the request deleting it is a [hard] delete.
     */
    public suspend fun insertDeletedMessage(message: Message, hard: Boolean)

    /**
     * Whether the stored deletion of the message with [messageId] was requested as a hard delete.
     */
    public suspend fun selectIsHardDelete(messageId: String): Boolean

    /**
     * Selects all message ids of a [SyncStatus]
     *
     * @param syncStatus [SyncStatus]
     */
    public suspend fun selectMessageIdsBySyncState(syncStatus: SyncStatus): List<String>

    /**
     * Sets the [SyncStatus] of the stored message with [messageId], leaving the rest of it as it is.
     */
    public suspend fun updateMessageSyncStatus(messageId: String, syncStatus: SyncStatus)

    /**
     * Moves the messages in [SyncStatus.IN_PROGRESS] that were deleted before [deletedBefore], or deleted for the
     * current user, to [SyncStatus.COMPLETED].
     */
    public suspend fun markDeletesInProgressAsCompleted(deletedBefore: Date)

    /**
     * Selects all message of a [SyncStatus]
     *
     * @param syncStatus [SyncStatus]
     */
    public suspend fun selectMessageBySyncState(syncStatus: SyncStatus): List<Message>

    /**
     * Insert a draft message.
     *
     * @param message [DraftMessage] to be inserted.
     */

    public suspend fun insertDraftMessage(message: DraftMessage)

    /**
     * Stores [message] as a local change that has not reached the server yet. [insertDraftMessage] stores the draft as
     * synced again.
     */
    public suspend fun insertPendingDraftMessage(message: DraftMessage) { /* No-Op */ }

    /**
     * Stores [message] as [insertDraftMessage] does, unless a local change of the draft of its channel or thread has
     * not reached the server yet. For drafts that come with what the server has now, which must not replace a change
     * it has not received.
     */
    public suspend fun insertDraftMessageUnlessPending(message: DraftMessage) { insertDraftMessage(message) }

    /**
     * Hides the draft of the channel or thread of [message] until its deletion reaches the server, when
     * [deleteDraftMessage] removes it.
     */
    public suspend fun markDraftMessageDeleted(message: DraftMessage) { /* No-Op */ }

    /**
     * Moves the channel draft of [fromCid] to [toCid], keeping whether it still has to reach the server.
     */
    public suspend fun moveChannelDraftMessage(fromCid: String, toCid: String) { /* No-Op */ }

    /**
     * Selects the drafts saved locally that have not reached the server yet.
     */
    public suspend fun selectPendingDraftMessages(): List<DraftMessage> = emptyList()

    /**
     * Selects the drafts deleted locally whose deletion has not reached the server yet.
     */
    public suspend fun selectDeletedDraftMessages(): List<DraftMessage> = emptyList()

    /**
     * Selects all draft messages.
     */
    public suspend fun selectDraftMessages(): List<DraftMessage>

    /**
     * Selects a draft message by its channel ID.
     */
    public suspend fun selectDraftMessagesByCid(cid: String): DraftMessage?

    /**
     * Selects a draft message by its parent message ID.
     */
    public suspend fun selectDraftMessageByParentId(parentId: String): DraftMessage?

    /**
     * Delete a draft message.
     */
    public suspend fun deleteDraftMessage(message: DraftMessage)

    /**
     * Deletes the draft message of a channel, or of a thread when [parentId] is not null. Used when the draft is only
     * identified by the channel/thread it belongs to, as happens with the `draft.deleted` event.
     */
    public suspend fun deleteDraftMessage(cid: String, parentId: String?)

    /**
     * Drops the messages the repository keeps in memory, if it keeps any. The stored messages stay.
     */
    public suspend fun evictMessages()

    /**
     * Drops the message the repository keeps in memory, if it keeps any. The stored message stays.
     *
     * @param messageId String.
     */
    public suspend fun evictMessage(messageId: String)

    /**
     * Deletes a Poll by its ID.
     *
     * @param pollId The ID of the Poll to delete.
     */
    public suspend fun deletePoll(pollId: String)

    /**
     * Clear messages of this repository.
     */
    public suspend fun clear()

    /**
     * Returns all messages for [cid] that are local-only: syncStatus is one of
     * SYNC_NEEDED, IN_PROGRESS, AWAITING_ATTACHMENTS, FAILED_PERMANENTLY, or type is
     * "ephemeral" or "error", including just-sent messages not yet written to storage.
     * Used by the preservation mechanism before a server response replaces the active message window.
     *
     * @param cid The channel ID (format "type:id").
     * @return List of local-only messages, oldest first.
     */
    public suspend fun selectLocalOnlyMessagesForChannel(cid: String): List<Message>
}
