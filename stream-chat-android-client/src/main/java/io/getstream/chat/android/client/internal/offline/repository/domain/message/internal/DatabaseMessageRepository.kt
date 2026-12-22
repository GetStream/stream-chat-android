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

import io.getstream.chat.android.client.api.models.Pagination
import io.getstream.chat.android.client.extensions.internal.NEVER
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.persistance.repository.MessageRepository
import io.getstream.chat.android.client.query.pagination.AnyChannelPaginationRequest
import io.getstream.chat.android.client.utils.message.LocalOnlyMessageTypes
import io.getstream.chat.android.client.utils.message.LocalOnlySyncStatuses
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
    private val messageLimits: Map<String, Int> = emptyMap(),
) : MessageRepository, DraftMessageChanges {

    // The messages stored in each limited channel since its rows were last trimmed.
    private val storedSinceTrim = ConcurrentHashMap<String, Int>()

    // The messages whose row was removed. Later inserts of them are skipped, as no stored row tells they are deleted.
    private val removedMessageIds: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    // The messages the running write removed. They move to removedMessageIds when the write commits.
    private val writeRemovedMessageIds: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    // The messages the stored drafts quote, each with the cid of its draft. A draft read back takes its quote from here
    // when that message has no row.
    private val draftReplyMessages = ConcurrentHashMap<String, Pair<String, Message>>()

    // The entries of draftReplyMessages the running write removed or moved, as they were before it.
    private val writeDraftReplyMessages = ConcurrentHashMap<String, Pair<String, Message>>()

    // Whether the running write changed the stored draft messages.
    @Volatile
    private var writeChangedDrafts = false

    @Volatile
    private var draftMessagesListener: () -> Unit = {}

    init {
        store.onCommit {
            removedMessageIds.addAll(writeRemovedMessageIds)
            writeRemovedMessageIds.clear()
            writeDraftReplyMessages.clear()
            if (writeChangedDrafts) {
                writeChangedDrafts = false
                draftMessagesListener()
            }
        }
        store.onRollback {
            writeRemovedMessageIds.clear()
            draftReplyMessages.putAll(writeDraftReplyMessages)
            writeDraftReplyMessages.clear()
            writeChangedDrafts = false
        }
    }

    override fun onDraftMessagesChanged(listener: () -> Unit) {
        draftMessagesListener = listener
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
            .toMessages()

    /**
     * Select messages for a thread in a desired page.
     *
     * @param messageId String.
     * @param limit limit of messages
     */
    override suspend fun selectMessagesForThread(messageId: String, limit: Int): List<Message> =
        messageDao.messagesForThread(messageId, limit)
            .toMessages()

    override suspend fun selectAllUserMessages(userId: String): List<Message> =
        messageDao.selectByUserId(userId)
            .toMessages()

    override suspend fun selectAllChannelUserMessages(cid: String, userId: String): List<Message> =
        messageDao.selectByCidAndUserId(cid, userId)
            .toMessages()

    override suspend fun updateChannelUserMessagesMember(cid: String, userId: String, member: MemberInfo?) {
        val entity = member?.toEntity()
        // One write, so no other write runs between the two updates.
        store.write {
            messageDao.updateMemberByCidAndUserId(cid, userId, entity)
            replyMessageDao.updateMemberByCidAndUserId(cid, userId, entity)
        }
    }

    private suspend fun selectRepliedMessage(messageId: String): Message? =
        replyMessageDao.selectById(messageId)?.toModel(getUser, ::getPoll)

    /**
     * Selects messages by IDs.
     *
     * @param messageIds A list of [Message.id] as query specification.
     *
     * @return A list of messages found in repository.
     */
    override suspend fun selectMessages(messageIds: List<String>): List<Message> =
        messageDao.select(messageIds).toMessages()

    override suspend fun selectLastMessagesForChannels(cids: List<String>): List<Message> =
        cids.chunked(LAST_MESSAGES_CHUNK_SIZE)
            .flatMap { messageDao.selectLastCandidatesForChannels(it) }
            .groupBy { it.messageInnerEntity.cid }
            .map { (_, candidates) ->
                candidates.maxBy { it.messageInnerEntity.run { createdAt ?: createdLocallyAt ?: NEVER } }
            }
            .toMessages()

    /**
     * Reads the message with passed ID.
     *
     * @param messageId String.
     */
    override suspend fun selectMessage(messageId: String): Message? =
        messageDao.select(messageId)?.toMessage()

    /**
     * Inserts many messages.
     *
     * @param messages list of [Message]
     */
    override suspend fun insertMessages(messages: List<Message>) {
        if (messages.isEmpty()) return
        val inWrite = store.isInWrite()
        val validMessages = messages.filter { message -> message.isStorable() && !isRemoved(message.id, inWrite) }
        val polls = (validMessages.mapNotNull { message -> message.replyTo } + messages)
            .mapNotNull { it.poll?.toEntity() }
        if (validMessages.isEmpty() && polls.isEmpty()) return
        store.write {
            // Read inside the write, so a write that committed while this insert waited for its turn is seen.
            val storedMessages = messageDao.select(validMessages.map(Message::id))
                .associateBy { it.messageInnerEntity.id }
            val changedMessages = validMessages
                .filterNot { message -> isRemoved(message.id, inWrite = true) }
                .map { message -> message to message.toEntity() }
                .filterNot { (_, entity) ->
                    storedMessages[entity.messageInnerEntity.id]?.messageInnerEntity
                        ?.blocks(entity.messageInnerEntity) == true
                }
                .withoutStored(storedMessages)
            if (polls.isNotEmpty()) pollDao.insertPolls(polls)
            // A quoted message is stored with the message quoting it, so an unchanged message stores neither.
            changedMessages.mapNotNull { (message, _) -> message.replyTo?.toReplyEntity() }
                .takeUnless { it.isEmpty() }
                ?.let { replyMessageDao.insert(it) }
            changedMessages.map { (_, entity) -> entity }
                .takeUnless { it.isEmpty() }
                ?.let { messageDao.insert(it) }
            if (messageLimits.isNotEmpty()) trimLimitedChannels(changedMessages.map { (message, _) -> message.cid })
        }
    }

    /**
     * Keeps the stored messages of a channel type in [messageLimits] near its limit, [insertedCids] being the channel
     * of each message just stored. A channel is trimmed once per [TRIM_INTERVAL] messages, not on every one.
     */
    private suspend fun trimLimitedChannels(insertedCids: List<String>) {
        insertedCids.groupingBy { it }.eachCount().forEach { (cid, count) ->
            val limit = messageLimits[cid.substringBefore(":")] ?: return@forEach
            val stored = (storedSinceTrim[cid] ?: 0) + count
            if (stored < TRIM_INTERVAL) {
                storedSinceTrim[cid] = stored
            } else {
                storedSinceTrim.remove(cid)
                messageDao.deleteChannelMessagesExceptLatest(cid, keep = limit)
            }
        }
    }

    /** Drops the messages stored as they are, with their quoted message. */
    private suspend fun List<Pair<Message, MessageEntity>>.withoutStored(
        storedMessages: Map<String, MessageEntity>,
    ): List<Pair<Message, MessageEntity>> {
        val storedIndices = indices.filterTo(mutableSetOf()) { index ->
            val entity = this[index].second
            storedMessages[entity.messageInnerEntity.id]?.let { entity.isStoredAs(it) } == true
        }
        val quotes = storedIndices.mapNotNull { index -> this[index].first.replyTo?.toReplyEntity() }
            .associateBy { it.replyMessageInnerEntity.id }
        val storedQuotes = when {
            quotes.isEmpty() -> emptyMap()
            else -> replyMessageDao.selectByIds(quotes.keys.toList()).associateBy { it.replyMessageInnerEntity.id }
        }
        val changedQuoteIds = quotes
            .filter { (id, quote) -> storedQuotes[id]?.let { quote.isStoredAs(it) } != true }
            .keys
        return filterIndexed { index, (message, _) ->
            index !in storedIndices || message.replyTo?.id in changedQuoteIds
        }
    }

    // The stored row has every reaction the message was given, a copy only the latest ones and the user's own.
    private fun MessageEntity.isStoredAs(stored: MessageEntity): Boolean =
        messageInnerEntity == stored.messageInnerEntity &&
            attachments.toSet() == stored.attachments.toSet() &&
            stored.latestReactions.toSet().containsAll(latestReactions + ownReactions)

    private fun ReplyMessageEntity.isStoredAs(stored: ReplyMessageEntity): Boolean =
        replyMessageInnerEntity == stored.replyMessageInnerEntity &&
            attachments.toSet() == stored.attachments.toSet()

    private fun isRemoved(messageId: String, inWrite: Boolean): Boolean =
        messageId in removedMessageIds || (inWrite && messageId in writeRemovedMessageIds)

    private fun MessageInnerEntity.blocks(copy: MessageInnerEntity): Boolean =
        (deletedAt != null || deletedForMe) &&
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

    // Unlike insertMessages, this stores a message already deleted or stored unchanged, so its hard flag is written.
    override suspend fun insertDeletedMessage(message: Message, hard: Boolean) {
        if (!message.isStorable() || isRemoved(message.id, store.isInWrite())) return
        val entity = message.toEntity()
            .let { it.copy(messageInnerEntity = it.messageInnerEntity.copy(hardDelete = hard)) }
        store.write { messageDao.insert(listOf(entity)) }
    }

    private fun Message.isStorable(): Boolean =
        cid.isNotEmpty() && cid.substringBefore(":") !in ignoredChannelTypes

    override suspend fun selectIsHardDelete(messageId: String): Boolean =
        messageDao.selectHardDelete(messageId) == true

    override suspend fun insertDraftMessage(message: DraftMessage) = store.write {
        message.replyMessage?.let { insertDraftReplyMessage(it, message.cid) }
        messageDao.replaceDraftMessage(message.toEntity())
        writeChangedDrafts = true
    }

    override suspend fun insertDraftMessageUnlessPending(message: DraftMessage) = store.write {
        val isPending = when (val parentId = message.parentId) {
            null -> messageDao.hasChannelDraftMessage(message.cid, SyncStatus.SYNC_NEEDED)
            else -> messageDao.hasThreadDraftMessage(parentId, SyncStatus.SYNC_NEEDED)
        }
        if (!isPending) insertDraftMessage(message)
    }

    override suspend fun insertPendingDraftMessage(message: DraftMessage) = store.write {
        message.replyMessage?.let { insertDraftReplyMessage(it, message.cid) }
        messageDao.replaceDraftMessage(message.toEntity().copy(syncStatus = SyncStatus.SYNC_NEEDED))
        writeChangedDrafts = true
    }

    override suspend fun markDraftMessageDeleted(message: DraftMessage) = store.write {
        messageDao.replaceDraftMessage(
            message.toEntity().copy(syncStatus = SyncStatus.SYNC_NEEDED, deletedLocally = true),
        )
        writeChangedDrafts = true
    }

    override suspend fun deleteDraftMessage(message: DraftMessage) = store.write {
        messageDao.deleteDraftMessage(message.id)
        writeChangedDrafts = true
    }

    override suspend fun moveChannelDraftMessage(fromCid: String, toCid: String) = store.write {
        changeDraftReplyMessages { kept -> if (kept.first == fromCid) toCid to kept.second else kept }
        messageDao.moveChannelDraftMessage(fromCid, toCid)
        writeChangedDrafts = true
    }

    override suspend fun deleteDraftMessage(cid: String, parentId: String?) = store.write {
        when (parentId) {
            null -> messageDao.deleteDraftMessageByCid(cid)
            else -> messageDao.deleteDraftMessageByParentId(parentId)
        }
        writeChangedDrafts = true
    }

    private suspend fun insertDraftReplyMessage(message: Message, draftCid: String) {
        draftReplyMessages[message.id] = draftCid to message
        insertMessage(message)
    }

    /** Replaces each kept quote by what [change] returns for it, or removes it for null, until the write rolls back. */
    private fun changeDraftReplyMessages(change: (Pair<String, Message>) -> Pair<String, Message>?) {
        draftReplyMessages.forEach { (messageId, kept) ->
            val changed = change(kept)
            if (changed == kept) return@forEach
            writeDraftReplyMessages.putIfAbsent(messageId, kept)
            if (changed == null) draftReplyMessages.remove(messageId) else draftReplyMessages[messageId] = changed
        }
    }

    private suspend fun selectDraftReplyMessage(messageId: String): Message? =
        selectMessage(messageId)
            ?: draftReplyMessages[messageId]?.second?.takeUnless { isRemoved(messageId, store.isInWrite()) }

    override suspend fun selectDraftMessages(): List<DraftMessage> = messageDao.selectDraftMessages()
        .map { it.toModel(::selectDraftReplyMessage, getUser) }

    override suspend fun selectPendingDraftMessages(): List<DraftMessage> =
        messageDao.selectDraftMessagesBySyncStatus(SyncStatus.SYNC_NEEDED)
            .filterNot(DraftMessageEntity::deletedLocally)
            .map { it.toModel(::selectDraftReplyMessage, getUser) }

    override suspend fun selectDeletedDraftMessages(): List<DraftMessage> =
        messageDao.selectDraftMessagesBySyncStatus(SyncStatus.SYNC_NEEDED)
            .filter(DraftMessageEntity::deletedLocally)
            .map { it.toModel(::selectDraftReplyMessage, getUser) }

    override suspend fun selectDraftMessagesByCid(cid: String): DraftMessage? = messageDao.selectDraftMessageByCid(cid)
        ?.toModel(::selectDraftReplyMessage, getUser)

    override suspend fun selectDraftMessageByParentId(parentId: String): DraftMessage? =
        messageDao.selectDraftMessageByParentId(parentId)?.toModel(::selectDraftReplyMessage, getUser)

    /**
     * Deletes all messages before a message with passed ID.
     *
     * @param cid of message - String.
     * @param hideMessagesBefore Boolean.
     */
    override suspend fun deleteChannelMessagesBefore(cid: String, hideMessagesBefore: Date) {
        store.write {
            changeDraftReplyMessages { kept ->
                val (draftCid, message) = kept
                kept.takeUnless { draftCid == cid && message.createdAt?.before(hideMessagesBefore) == true }
            }
            messageDao.deleteChannelMessagesBefore(cid, hideMessagesBefore)
            writeChangedDrafts = true
        }
    }

    override suspend fun deleteChannelMessages(cid: String) {
        store.write {
            changeDraftReplyMessages { kept -> kept.takeUnless { it.first == cid } }
            messageDao.deleteMessages(cid)
            writeChangedDrafts = true
        }
    }

    /**
     * Deletes message.
     *
     * @param message [Message]
     */
    override suspend fun deleteChannelMessage(message: Message) {
        store.write {
            writeRemovedMessageIds.add(message.id)
            messageDao.deleteMessage(message.cid, message.id)
            writeChangedDrafts = true
        }
    }

    override suspend fun deleteMessages(messages: List<Message>) {
        val ids = messages.map { it.id }
        store.write {
            writeRemovedMessageIds.addAll(ids)
            messageDao.deleteMessages(ids)
            writeChangedDrafts = true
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
    }

    override suspend fun markDeletesInProgressAsCompleted(deletedBefore: Date) {
        store.write {
            messageDao.replaceSyncStatusOfDeletes(SyncStatus.IN_PROGRESS, SyncStatus.COMPLETED, deletedBefore)
        }
    }

    /**
     * Selects all message of a [SyncStatus]
     *
     * @param syncStatus [SyncStatus]
     */
    override suspend fun selectMessageBySyncState(syncStatus: SyncStatus): List<Message> {
        return messageDao.selectBySyncStatus(syncStatus).toMessages()
    }

    override suspend fun selectMessagesWithPoll(pollId: String): List<Message> =
        messageDao.selectMessagesWithPoll(pollId).toMessages()

    override suspend fun evictMessage(messageId: String) { /* Nothing is kept in memory. */ }

    override suspend fun evictMessages() { /* Nothing is kept in memory. */ }

    override suspend fun deletePoll(pollId: String) = store.write {
        pollDao.deletePoll(pollId)
    }

    override suspend fun clear() {
        store.write {
            messageDao.deleteAll()
            messageDao.deleteAllDrafts()
            writeChangedDrafts = true
            draftReplyMessages.clear()
            replyMessageDao.deleteAll()
        }
    }

    override suspend fun selectLocalOnlyMessagesForChannel(cid: String): List<Message> =
        messageDao.selectBySyncStatusOrTypeForChannel(
            cid = cid,
            syncStatuses = LocalOnlySyncStatuses.map(SyncStatus::status),
            types = LocalOnlyMessageTypes.toList(),
        ).toMessages()

    private suspend fun selectMessagesEntitiesForChannel(
        cid: String,
        pagination: AnyChannelPaginationRequest?,
    ): List<MessageEntity> {
        val messageFilterDirection = pagination?.messageFilterDirection
        return if (messageFilterDirection != null) {
            // handle the differences between gt, gte, lt and lte
            val sortAt = messageDao.select(pagination.messageFilterValue)?.messageInnerEntity?.sortAt
                ?: return listOf()
            val messageLimit = pagination.messageLimit

            when (messageFilterDirection) {
                Pagination.GREATER_THAN_OR_EQUAL -> {
                    messageDao.messagesForChannelEqualOrNewerThan(cid, messageLimit, sortAt)
                }

                Pagination.GREATER_THAN -> {
                    messageDao.messagesForChannelNewerThan(cid, messageLimit, sortAt)
                }

                Pagination.LESS_THAN_OR_EQUAL -> {
                    messageDao.messagesForChannelEqualOrOlderThan(cid, messageLimit, sortAt)
                }

                Pagination.LESS_THAN -> {
                    messageDao.messagesForChannelOlderThan(cid, messageLimit, sortAt)
                }

                Pagination.AROUND_ID -> emptyList()
            }
        } else {
            messageDao.messagesForChannel(cid, pagination?.messageLimit ?: DEFAULT_MESSAGE_LIMIT)
        }
    }

    private suspend fun MessageEntity.toMessage(): Message =
        this.toModel(getUser, ::selectRepliedMessage, ::getPoll).filterReactions()

    /** Reads the quoted messages of the whole list at once. */
    private suspend fun List<MessageEntity>.toMessages(): List<Message> {
        val quotedIds = mapNotNull { it.messageInnerEntity.replyToId }.distinct()
        val quoted = when {
            quotedIds.isEmpty() -> emptyMap()
            else -> replyMessageDao.selectByIds(quotedIds)
                .associate { it.replyMessageInnerEntity.id to it.toModel(getUser, ::getPoll) }
        }
        return map { it.toModel(getUser, { id -> quoted[id] }, ::getPoll).filterReactions() }
    }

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
        // The cids are bound twice in the query.
        private const val LAST_MESSAGES_CHUNK_SIZE = 499
        private const val DEFAULT_MESSAGE_LIMIT = 100
        private const val TRIM_INTERVAL = 30
    }
}

/** Tells when the stored draft messages change. */
internal interface DraftMessageChanges {

    /** Calls [listener] after every write that changed the stored draft messages, in place of the one set before. */
    fun onDraftMessagesChanged(listener: () -> Unit)
}
