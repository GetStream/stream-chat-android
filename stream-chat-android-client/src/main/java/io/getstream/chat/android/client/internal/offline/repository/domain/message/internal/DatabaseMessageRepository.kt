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

import androidx.collection.LruCache
import io.getstream.chat.android.client.api.models.Pagination
import io.getstream.chat.android.client.extensions.internal.hasOutdatedMemberInfo
import io.getstream.chat.android.client.extensions.internal.withRefreshedMemberInfo
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.persistance.repository.MessageRepository
import io.getstream.chat.android.client.query.pagination.AnyChannelPaginationRequest
import io.getstream.chat.android.client.utils.message.LocalOnlyMessageTypes
import io.getstream.chat.android.client.utils.message.LocalOnlySyncStatuses
import io.getstream.chat.android.client.utils.message.isDeleted
import io.getstream.chat.android.client.utils.message.isLocalOnly
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.MemberInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import java.util.Collections
import java.util.Date
import java.util.concurrent.ConcurrentHashMap

@Suppress("LongParameterList", "TooManyFunctions")
internal class DatabaseMessageRepository(
    private val store: ChatStore,
    private val messageDao: MessageDao,
    private val replyMessageDao: ReplyMessageDao,
    private val pollDao: PollDao,
    private val getUser: suspend (userId: String) -> User,
    private val currentUser: User,
    private val ignoredChannelTypes: Set<String>,
    cacheSize: Int = 1000,
) : MessageRepository {
    // the message cache, specifically caches messages on which we're receiving events
    // (saving a few trips to the db when you get 10 likes on 1 message)

    private val messageCache: LruCache<String, Message> = LruCache(cacheSize)
    private val replyMessageCache: LruCache<String, Message> = LruCache(cacheSize)

    // The messages whose row was removed. Later inserts of them are skipped, as no stored row tells they are deleted.
    private val removedMessageIds: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    // The messages the running write removed. They move to removedMessageIds when the write commits.
    private val writeRemovedMessageIds: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    init {
        store.onCommit {
            removedMessageIds.addAll(writeRemovedMessageIds)
            writeRemovedMessageIds.clear()
        }
        // A cached message that was never stored would make the next write of the same message be skipped.
        store.onRollback {
            messageCache.evictAll()
            replyMessageCache.evictAll()
            writeRemovedMessageIds.clear()
        }
    }

    /**
     * Select messages for a channel in a desired page.
     *
     * @param cid String.
     * @param pagination [AnyChannelPaginationRequest]
     */
    override suspend fun selectMessagesForChannel(
        cid: String,
        pagination: AnyChannelPaginationRequest?,
    ): List<Message> =
        selectMessagesEntitiesForChannel(cid, pagination)
            .map { it.toMessage() }

    /**
     * Select messages for a thread in a desired page.
     *
     * @param messageId String.
     * @param limit limit of messages
     */
    override suspend fun selectMessagesForThread(messageId: String, limit: Int): List<Message> =
        messageDao.messagesForThread(messageId, limit)
            .map { it.toMessage() }

    override suspend fun selectAllUserMessages(userId: String): List<Message> =
        messageDao.selectByUserId(userId)
            .map { it.toMessage() }

    override suspend fun selectAllChannelUserMessages(cid: String, userId: String): List<Message> =
        messageDao.selectByCidAndUserId(cid, userId)
            .map { it.toMessage() }

    override suspend fun updateChannelUserMessagesMember(cid: String, userId: String, member: MemberInfo?) {
        val entity = member?.toEntity()
        // The caches are read before the database, so they follow the edit straight away.
        patchCachedMember(messageCache, cid, userId, member)
        patchCachedMember(replyMessageCache, cid, userId, member)
        // One write, so no other write runs between the two updates.
        store.write {
            messageDao.updateMemberByCidAndUserId(cid, userId, entity)
            replyMessageDao.updateMemberByCidAndUserId(cid, userId, entity)
        }
    }

    private fun patchCachedMember(
        cache: LruCache<String, Message>,
        cid: String,
        userId: String,
        member: MemberInfo?,
    ) {
        cache.snapshot().values
            .filter { message -> message.cid == cid && message.hasOutdatedMemberInfo(userId, member) }
            .forEach { message -> cache.put(message.id, message.withRefreshedMemberInfo(userId, member)) }
    }

    private suspend fun selectRepliedMessage(messageId: String): Message? =
        replyMessageCache[messageId] ?: replyMessageDao.selectById(messageId)?.toModel(getUser, ::getPoll)

    /**
     * Selects messages by IDs.
     *
     * @param messageIds A list of [Message.id] as query specification.
     *
     * @return A list of messages found in repository.
     */
    override suspend fun selectMessages(messageIds: List<String>): List<Message> {
        return messageIds.map { it to messageCache[it] }
            .partition { it.second != null }
            .let { (cachedMessages, missingMessages) ->
                cachedMessages.mapNotNull { it.second } +
                    (
                        missingMessages.map { it.first }
                            .takeUnless { it.isEmpty() }
                            ?.let { fetchMessagesFromDB(it) }
                            ?: emptyList()
                        )
            }
    }

    /**
     * Reads the message with passed ID.
     *
     * @param messageId String.
     */
    override suspend fun selectMessage(messageId: String): Message? =
        messageCache[messageId] ?: fetchMessageFromDB(messageId)

    /**
     * Inserts many messages.
     *
     * @param messages list of [Message]
     */
    override suspend fun insertMessages(messages: List<Message>) {
        if (messages.isEmpty()) return
        val inWrite = store.isInWrite()
        val validMessages = messages
            .filter { message -> message.isStorable() }
            .filterNot { message -> isRemoved(message.id, inWrite) }
            // The cache is written before the database, so a deleted copy there is stored or about to be.
            .filterNot { message -> messageCache.get(message.id)?.blocks(message) == true }

        val messagesToInsert = validMessages
            .filter { messageCache.get(it.id) != it }
            .map(Message::toEntity)
        val replyMessages = validMessages
            .mapNotNull { message -> message.replyTo }

        val replyMessagesToInsert = replyMessages
            .filter { replyMessageCache.get(it.id) != it }
            .map(Message::toReplyEntity)

        val polls = (replyMessages + messages).mapNotNull { it.poll?.toEntity() }

        replyMessages.forEach { replyMessageCache.put(it.id, it) }
        validMessages.forEach { messageCache.put(it.id, it) }
        if (polls.isEmpty() && replyMessagesToInsert.isEmpty() && messagesToInsert.isEmpty()) return
        store.write {
            // Read inside the write, so a delete that committed while this insert waited for its turn is seen.
            val storedDeletes = messageDao.selectDeletes(messagesToInsert.map { it.messageInnerEntity.id })
                .associateBy(StoredDelete::id)
            val (skippedMessages, storableMessages) = messagesToInsert.partition {
                val message = it.messageInnerEntity
                storedDeletes[message.id]?.blocks(message) == true || isRemoved(message.id, inWrite = true)
            }
            val skippedIds = skippedMessages.map { it.messageInnerEntity.id }
            skippedIds.forEach { messageCache.remove(it) }
            // Caches the stored deleted copies, so the next copies of these messages are skipped before the write.
            skippedIds.filter(storedDeletes::containsKey).takeUnless { it.isEmpty() }?.let { fetchMessagesFromDB(it) }
            if (polls.isNotEmpty()) pollDao.insertPolls(polls)
            replyMessagesToInsert.takeUnless { it.isEmpty() }
                ?.let { replyMessageDao.insert(it) }
            storableMessages.takeUnless { it.isEmpty() }
                ?.let { messageDao.insert(it) }
        }
    }

    private fun isRemoved(messageId: String, inWrite: Boolean): Boolean =
        messageId in removedMessageIds || (inWrite && messageId in writeRemovedMessageIds)

    private fun Message.blocks(copy: Message): Boolean =
        isDeleted() && !isRestoredBy(copy.isDeleted(), copy.updatedAt, deletedAt, syncStatus)

    private fun StoredDelete.blocks(copy: MessageInnerEntity): Boolean =
        !isRestoredBy(copy.deletedAt != null || copy.deletedForMe, copy.updatedAt, deletedAt, syncStatus)

    // A delete the server has gives way to the copy the server restored after it. Any other copy is older than
    // the delete, and one still waiting to be sent is not known to the server yet.
    private fun isRestoredBy(
        copyDeleted: Boolean,
        copyUpdatedAt: Date?,
        deletedAt: Date?,
        deleteStatus: SyncStatus,
    ): Boolean = !copyDeleted &&
        deleteStatus == SyncStatus.COMPLETED &&
        deletedAt != null &&
        copyUpdatedAt?.after(deletedAt) == true

    /**
     * Inserts a messages.
     *
     * @param message [Message]
     */
    override suspend fun insertMessage(message: Message) {
        insertMessages(listOf(message))
    }

    // Unlike insertMessages, this stores a message already deleted or cached unchanged, and returns once it is
    // written, so the retry that reads the hard flag cannot run before it.
    override suspend fun insertDeletedMessage(message: Message, hard: Boolean) {
        if (!message.isStorable() || isRemoved(message.id, store.isInWrite())) return
        val entity = message.toEntity()
            .let { it.copy(messageInnerEntity = it.messageInnerEntity.copy(hardDelete = hard)) }
        messageCache.put(message.id, message)
        store.write { messageDao.insert(listOf(entity)) }
    }

    private fun Message.isStorable(): Boolean =
        cid.isNotEmpty() && cid.substringBefore(":") !in ignoredChannelTypes

    override suspend fun selectIsHardDelete(messageId: String): Boolean =
        messageDao.selectHardDelete(messageId) == true

    override suspend fun insertDraftMessage(message: DraftMessage) = store.write {
        message.replyMessage?.let { insertMessage(it) }
        messageDao.replaceDraftMessage(message.toEntity())
    }

    override suspend fun insertPendingDraftMessage(message: DraftMessage) = store.write {
        message.replyMessage?.let { insertMessage(it) }
        messageDao.replaceDraftMessage(message.toEntity().copy(syncStatus = SyncStatus.SYNC_NEEDED))
    }

    override suspend fun markDraftMessageDeleted(message: DraftMessage) = store.write {
        messageDao.replaceDraftMessage(
            message.toEntity().copy(syncStatus = SyncStatus.SYNC_NEEDED, deletedLocally = true),
        )
    }

    override suspend fun deleteDraftMessage(message: DraftMessage) = store.write {
        messageDao.deleteDraftMessage(message.id)
    }

    override suspend fun moveChannelDraftMessage(fromCid: String, toCid: String) = store.write {
        messageDao.moveChannelDraftMessage(fromCid, toCid)
    }

    override suspend fun deleteDraftMessage(cid: String, parentId: String?) = store.write {
        when (parentId) {
            null -> messageDao.deleteDraftMessageByCid(cid)
            else -> messageDao.deleteDraftMessageByParentId(parentId)
        }
    }

    override suspend fun selectDraftMessages(): List<DraftMessage> = messageDao.selectDraftMessages()
        .map { it.toModel(::selectMessage, getUser) }

    override suspend fun selectPendingDraftMessages(): List<DraftMessage> =
        messageDao.selectDraftMessagesBySyncStatus(SyncStatus.SYNC_NEEDED)
            .filterNot(DraftMessageEntity::deletedLocally)
            .map { it.toModel(::selectMessage, getUser) }

    override suspend fun selectDeletedDraftMessages(): List<DraftMessage> =
        messageDao.selectDraftMessagesBySyncStatus(SyncStatus.SYNC_NEEDED)
            .filter(DraftMessageEntity::deletedLocally)
            .map { it.toModel(::selectMessage, getUser) }

    override suspend fun selectDraftMessagesByCid(cid: String): DraftMessage? = messageDao.selectDraftMessageByCid(cid)
        ?.toModel(::selectMessage, getUser)

    override suspend fun selectDraftMessageByParentId(parentId: String): DraftMessage? =
        messageDao.selectDraftMessageByParentId(parentId)?.toModel(::selectMessage, getUser)

    /**
     * Deletes all messages before a message with passed ID.
     *
     * @param cid of message - String.
     * @param hideMessagesBefore Boolean.
     */
    override suspend fun deleteChannelMessagesBefore(cid: String, hideMessagesBefore: Date) {
        messageCache.evictAll()
        replyMessageCache.evictAll()
        store.write { messageDao.deleteChannelMessagesBefore(cid, hideMessagesBefore) }
    }

    override suspend fun deleteChannelMessages(cid: String) {
        messageCache.evictAll()
        replyMessageCache.evictAll()
        store.write { messageDao.deleteMessages(cid) }
    }

    /**
     * Deletes message.
     *
     * @param message [Message]
     */
    override suspend fun deleteChannelMessage(message: Message) {
        messageCache.remove(message.id)
        store.write {
            writeRemovedMessageIds.add(message.id)
            messageDao.deleteMessage(message.cid, message.id)
        }
    }

    override suspend fun deleteMessages(messages: List<Message>) {
        val ids = messages.map { it.id }
        ids.forEach {
            messageCache.remove(it)
            replyMessageCache.remove(it)
        }
        store.write {
            writeRemovedMessageIds.addAll(ids)
            messageDao.deleteMessages(ids)
        }
    }

    /**
     * Selects all message ids of a [SyncStatus]
     *
     * @param syncStatus [SyncStatus]
     */
    override suspend fun selectMessageIdsBySyncState(syncStatus: SyncStatus): List<String> {
        return messageDao.selectIdsBySyncStatus(syncStatus)
    }

    // Bypasses insertMessages, which drops every insert of a stored deleted message, its own deletion's outcome too.
    override suspend fun updateMessageSyncStatus(messageId: String, syncStatus: SyncStatus) {
        store.write { messageDao.updateSyncStatus(messageId, syncStatus) }
        messageCache[messageId]?.let { messageCache.put(messageId, it.copy(syncStatus = syncStatus)) }
    }

    override suspend fun markDeletesInProgressAsCompleted(deletedBefore: Date) {
        store.write {
            messageDao.replaceSyncStatusOfDeletes(SyncStatus.IN_PROGRESS, SyncStatus.COMPLETED, deletedBefore)
        }
        messageCache.snapshot().values
            .filter { it.syncStatus == SyncStatus.IN_PROGRESS }
            .filter { it.deletedForMe || it.deletedAt?.before(deletedBefore) == true }
            .forEach { messageCache.put(it.id, it.copy(syncStatus = SyncStatus.COMPLETED)) }
    }

    /**
     * Selects all message of a [SyncStatus]
     *
     * @param syncStatus [SyncStatus]
     */
    override suspend fun selectMessageBySyncState(syncStatus: SyncStatus): List<Message> {
        return messageDao.selectBySyncStatus(syncStatus).map { it.toMessage() }
    }

    override suspend fun selectMessagesWithPoll(pollId: String): List<Message> =
        messageDao.selectMessagesWithPoll(pollId).map { it.toMessage() }

    override suspend fun evictMessage(messageId: String) {
        messageCache.remove(messageId)
        replyMessageCache.remove(messageId)
    }

    override suspend fun evictMessages() {
        messageCache.evictAll()
        replyMessageCache.evictAll()
    }

    override suspend fun deletePoll(pollId: String) = store.write {
        pollDao.deletePoll(pollId)
    }

    override suspend fun clear() {
        messageCache.evictAll()
        replyMessageCache.evictAll()
        store.write {
            messageDao.deleteAll()
            messageDao.deleteAllDrafts()
            replyMessageDao.deleteAll()
        }
    }

    override suspend fun selectLocalOnlyMessagesForChannel(cid: String): List<Message> {
        val stored = messageDao.selectBySyncStatusOrTypeForChannel(
            cid = cid,
            syncStatuses = LocalOnlySyncStatuses.map(SyncStatus::status),
            types = LocalOnlyMessageTypes.toList(),
        ).map { entity -> messageCache[entity.messageInnerEntity.id] ?: entity.toMessage() }
        // The cache is written before the database, so a message sent moments ago may only be there
        val unwritten = messageCache.snapshot().values.filter { it.cid == cid && it.createdAt == null }
        return (stored + unwritten)
            .distinctBy(Message::id)
            .filter { it.cid == cid && it.isLocalOnly() }
            .sortedBy { it.createdAt ?: it.createdLocallyAt }
    }

    private suspend fun selectMessagesEntitiesForChannel(
        cid: String,
        pagination: AnyChannelPaginationRequest?,
    ): List<MessageEntity> {
        val messageFilterDirection = pagination?.messageFilterDirection
        return if (messageFilterDirection != null) {
            // handle the differences between gt, gte, lt and lte
            val message = messageDao.select(pagination.messageFilterValue)
            if (message?.messageInnerEntity?.createdAt == null) return listOf()
            val messageLimit = pagination.messageLimit
            val messageTime = message.messageInnerEntity.createdAt

            when (messageFilterDirection) {
                Pagination.GREATER_THAN_OR_EQUAL -> {
                    messageDao.messagesForChannelEqualOrNewerThan(cid, messageLimit, messageTime)
                }

                Pagination.GREATER_THAN -> {
                    messageDao.messagesForChannelNewerThan(cid, messageLimit, messageTime)
                }

                Pagination.LESS_THAN_OR_EQUAL -> {
                    messageDao.messagesForChannelEqualOrOlderThan(cid, messageLimit, messageTime)
                }

                Pagination.LESS_THAN -> {
                    messageDao.messagesForChannelOlderThan(cid, messageLimit, messageTime)
                }

                Pagination.AROUND_ID -> emptyList()
            }
        } else {
            messageDao.messagesForChannel(cid, pagination?.messageLimit ?: DEFAULT_MESSAGE_LIMIT)
        }
    }

    /** Fetches messages from [MessageDao] and cache values in [LruCache]. */
    private suspend fun fetchMessagesFromDB(messageIds: List<String>): List<Message> =
        messageDao.select(messageIds)
            .map { entity ->
                entity.toMessage()
                    .also { messageCache.put(it.id, it) }
            }

    private suspend fun fetchMessageFromDB(messageId: String): Message? =
        messageDao.select(messageId)
            ?.toMessage()
            ?.also { messageCache.put(it.id, it) }

    private suspend fun MessageEntity.toMessage(): Message =
        this.toModel(getUser, ::selectRepliedMessage, ::getPoll).filterReactions()

    private suspend fun getPoll(pollId: String): Poll? =
        pollDao.getPoll(pollId)?.toModel(getUser)

    /**
     * Workaround to remove reactions which should not be displayed in the UI. This filtering
     * should be done in `MessageDao`.
     */
    private fun Message.filterReactions(): Message = copy(
        ownReactions = ownReactions
            .filter { it.deletedAt == null }
            .filter { currentUser == null || it.userId == currentUser.id },
        latestReactions = latestReactions.filter { it.deletedAt == null },
    )

    private companion object {
        private const val DEFAULT_MESSAGE_LIMIT = 100
    }
}
