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

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import io.getstream.chat.android.client.internal.offline.repository.database.internal.SQLITE_MAX_VARIABLE_NUMBER
import io.getstream.chat.android.client.internal.offline.repository.database.internal.selectInChunks
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.internal.CHANNEL_ENTITY_TABLE_NAME
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.AttachmentEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.REACTION_ENTITY_TABLE_NAME
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.ReactionEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.ReactionKey
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import java.util.Date

/**
 * Keeps the messages the channel's truncation did not remove: those the server created at or after the channel's
 * `truncatedAt`, and those it has not created yet. A channel never truncated has no `truncatedAt` and keeps them all.
 */
private const val NOT_TRUNCATED_IN_CHANNEL =
    "(createdAt IS NULL OR createdAt >= IFNULL(" +
        "(SELECT c.truncatedAt FROM $CHANNEL_ENTITY_TABLE_NAME c WHERE c.cid = :cid), 0))"

/** [NOT_TRUNCATED_IN_CHANNEL] for rows of any channel, each checked against its own channel's `truncatedAt`. */
private const val NOT_TRUNCATED =
    "(createdAt IS NULL OR createdAt >= IFNULL(" +
        "(SELECT c.truncatedAt FROM $CHANNEL_ENTITY_TABLE_NAME c WHERE c.cid = $MESSAGE_ENTITY_TABLE_NAME.cid), 0))"

/**
 * Keeps the messages of the channel aliased `c` that can be its last one: those shown in the channel, neither
 * ephemeral nor an error, not hard deleted or deleted for the current user, and created after the date the channel
 * hides its messages before.
 */
private const val CAN_BE_LAST_IN_CHANNEL =
    "m.cid = c.cid AND m.deletedForMe = 0 AND m.hardDelete = 0 " +
        "AND m.type NOT IN ('${MessageType.EPHEMERAL}', '${MessageType.ERROR}') " +
        "AND (m.parentId IS NULL OR m.showInChannel = 1) " +
        "AND IFNULL(m.createdAt, IFNULL(m.createdLocallyAt, 0)) > IFNULL(c.hideMessagesBefore, -1)"

@Dao
@Suppress("TooManyFunctions")
internal interface MessageDao {

    /**
     * Selects, for each of the channels, the newest message the server created and the newest one it has not
     * created yet, of those that can be the last message of the channel and that its truncation did not remove.
     * Both are found through the index on the channel and the creation date.
     */
    @Query(
        "SELECT * FROM $MESSAGE_ENTITY_TABLE_NAME WHERE id IN (" +
            "SELECT (SELECT m.id FROM $MESSAGE_ENTITY_TABLE_NAME m WHERE $CAN_BE_LAST_IN_CHANNEL " +
            "AND m.createdAt >= IFNULL(c.truncatedAt, 0) ORDER BY m.createdAt DESC LIMIT 1) " +
            "FROM $CHANNEL_ENTITY_TABLE_NAME c WHERE c.cid IN (:cids) " +
            "UNION ALL " +
            "SELECT (SELECT m.id FROM $MESSAGE_ENTITY_TABLE_NAME m WHERE $CAN_BE_LAST_IN_CHANNEL " +
            "AND m.createdAt IS NULL ORDER BY m.createdLocallyAt DESC LIMIT 1) " +
            "FROM $CHANNEL_ENTITY_TABLE_NAME c WHERE c.cid IN (:cids))",
    )
    @Transaction
    suspend fun selectLastCandidatesForChannels(cids: List<String>): List<MessageEntity>

    @Transaction
    suspend fun insert(messageEntities: List<MessageEntity>) {
        upsertMessageInnerEntities(messageEntities.map(MessageEntity::messageInnerEntity))
        deleteAttachments(messageEntities.map { it.messageInnerEntity.id })
        insertAttachments(messageEntities.flatMap(MessageEntity::attachments))
        insertReactions(withoutPendingReactions(messageEntities.flatMap { it.latestReactions + it.ownReactions }))
    }

    /**
     * Drops the reactions whose stored row waits for a retry, so a server copy of the message saved before the retry
     * cannot overwrite (and lose) an offline reaction change. An IN_PROGRESS row's request is still in flight, so the
     * server copy still wins for it.
     */
    @Transaction
    suspend fun withoutPendingReactions(reactions: List<ReactionEntity>): List<ReactionEntity> {
        if (reactions.isEmpty()) return reactions
        val pendingKeys = reactions.map(ReactionEntity::messageId).distinct()
            .chunked(SQLITE_MAX_VARIABLE_NUMBER - 1)
            .flatMap { messageIds -> selectReactionKeysWithSyncStatus(messageIds, SyncStatus.SYNC_NEEDED.status) }
            .toSet()
        return reactions.filterNot { ReactionKey(it.messageId, it.userId, it.type) in pendingKeys }
    }

    @Query(
        "SELECT messageId, userId, type FROM $REACTION_ENTITY_TABLE_NAME " +
            "WHERE messageId IN (:messageIds) AND syncStatus = :syncStatus",
    )
    suspend fun selectReactionKeysWithSyncStatus(messageIds: List<String>, syncStatus: Int): List<ReactionKey>

    @Transaction
    fun deleteAttachments(messageIds: List<String>) {
        messageIds.chunked(SQLITE_MAX_VARIABLE_NUMBER).forEach(::deleteAttachmentsChunked)
    }

    @Query("DELETE FROM attachment_inner_entity WHERE messageId in (:messageIds)")
    fun deleteAttachmentsChunked(messageIds: List<String>)

    @Transaction
    suspend fun insert(messageEntity: MessageEntity) = insert(listOf(messageEntity))

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessageInnerEntity(messageInnerEntity: MessageInnerEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessageInnerEntities(messageInnerEntities: List<MessageInnerEntity>): List<Long>

    @Update(onConflict = OnConflictStrategy.REPLACE)
    fun updateMessageInnerEntity(messageInnerEntity: MessageInnerEntity)

    @Transaction
    suspend fun upsertMessageInnerEntity(messageInnerEntity: MessageInnerEntity) {
        val rowId = insertMessageInnerEntity(messageInnerEntity)
        if (rowId == -1L) {
            updateMessageInnerEntity(messageInnerEntity)
        }
    }

    @Transaction
    suspend fun upsertMessageInnerEntities(messageInnerEntities: List<MessageInnerEntity>) {
        val rowIds = insertMessageInnerEntities(messageInnerEntities)
        val entitiesToUpdate = rowIds.mapIndexedNotNull { index, rowId ->
            if (rowId == -1L) messageInnerEntities[index] else null
        }
        entitiesToUpdate.forEach { updateMessageInnerEntity(it) }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachments(attachmentEntities: List<AttachmentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReactions(reactions: List<ReactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraftMessages(draftMessage: DraftMessageEntity)

    /**
     * Stores [draftMessage] as the only draft of its channel or thread. A channel or thread has one draft, but its ID
     * can change when another client saves it, so the rows with an older ID are removed.
     */
    @Transaction
    suspend fun replaceDraftMessage(draftMessage: DraftMessageEntity) {
        when (val parentId = draftMessage.parentId) {
            null -> deleteDraftMessageByCid(draftMessage.cid)
            else -> deleteDraftMessageByParentId(parentId)
        }
        insertDraftMessages(draftMessage)
    }

    @Query("SELECT * FROM $DRAFT_MESSAGE_ENTITY_TABLE_NAME WHERE deletedLocally = 0")
    suspend fun selectDraftMessages(): List<DraftMessageEntity>

    @Query("SELECT * FROM $DRAFT_MESSAGE_ENTITY_TABLE_NAME WHERE syncStatus = :syncStatus")
    suspend fun selectDraftMessagesBySyncStatus(syncStatus: SyncStatus): List<DraftMessageEntity>

    @Query(
        "SELECT * FROM $DRAFT_MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid AND parentId IS NULL AND deletedLocally = 0",
    )
    suspend fun selectDraftMessageByCid(cid: String): DraftMessageEntity?

    @Query("SELECT * FROM $DRAFT_MESSAGE_ENTITY_TABLE_NAME WHERE parentId = :parentId AND deletedLocally = 0")
    suspend fun selectDraftMessageByParentId(parentId: String): DraftMessageEntity?

    @Query("DELETE FROM $DRAFT_MESSAGE_ENTITY_TABLE_NAME WHERE id = :messageId")
    suspend fun deleteDraftMessage(messageId: String)

    @Query("UPDATE $DRAFT_MESSAGE_ENTITY_TABLE_NAME SET cid = :toCid WHERE cid = :fromCid AND parentId IS NULL")
    suspend fun moveChannelDraftMessage(fromCid: String, toCid: String)

    @Query("DELETE FROM $DRAFT_MESSAGE_ENTITY_TABLE_NAME WHERE cid = :cid AND parentId IS NULL")
    suspend fun deleteDraftMessageByCid(cid: String)

    @Query("DELETE FROM $DRAFT_MESSAGE_ENTITY_TABLE_NAME WHERE parentId = :parentId")
    suspend fun deleteDraftMessageByParentId(parentId: String)

    @Query(
        "SELECT * from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND $NOT_TRUNCATED_IN_CHANNEL " +
            "AND (createdAt > :dateFilter OR createdLocallyAt > :dateFilter) " +
            "ORDER BY CASE WHEN createdAt " +
            "IS NULL THEN createdLocallyAt " +
            "ELSE createdAt " +
            "END ASC LIMIT :limit",
    )
    @Transaction
    suspend fun messagesForChannelNewerThan(
        cid: String,
        limit: Int = 100,
        dateFilter: Date,
    ): List<MessageEntity>

    @Query(
        "SELECT * from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND $NOT_TRUNCATED_IN_CHANNEL " +
            "AND (createdAt >= :dateFilter OR createdLocallyAt >= :dateFilter) " +
            "ORDER BY CASE WHEN createdAt " +
            "IS NULL THEN createdLocallyAt " +
            "ELSE createdAt " +
            "END ASC LIMIT :limit",
    )
    @Transaction
    suspend fun messagesForChannelEqualOrNewerThan(
        cid: String,
        limit: Int = 100,
        dateFilter: Date,
    ): List<MessageEntity>

    @Query(
        "SELECT * from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND $NOT_TRUNCATED_IN_CHANNEL " +
            "AND (createdAt < :dateFilter OR createdLocallyAt < :dateFilter) " +
            "ORDER BY CASE WHEN createdAt " +
            "IS NULL THEN createdLocallyAt " +
            "ELSE createdAt " +
            "END DESC LIMIT :limit",
    )
    @Transaction
    suspend fun messagesForChannelOlderThan(
        cid: String,
        limit: Int = 100,
        dateFilter: Date,
    ): List<MessageEntity>

    @Query(
        "SELECT * from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND $NOT_TRUNCATED_IN_CHANNEL " +
            "AND (createdAt <= :dateFilter OR createdLocallyAt <= :dateFilter) " +
            "ORDER BY CASE WHEN createdAt " +
            "IS NULL THEN createdLocallyAt " +
            "ELSE createdAt " +
            "END DESC LIMIT :limit",
    )
    @Transaction
    suspend fun messagesForChannelEqualOrOlderThan(
        cid: String,
        limit: Int = 100,
        dateFilter: Date,
    ): List<MessageEntity>

    @Query(
        "SELECT * from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND $NOT_TRUNCATED_IN_CHANNEL " +
            "ORDER BY CASE WHEN createdAt " +
            "IS NULL THEN createdLocallyAt " +
            "ELSE createdAt " +
            "END DESC LIMIT :limit",
    )
    @Transaction
    suspend fun messagesForChannel(cid: String, limit: Int = 100): List<MessageEntity>

    @Query(
        "SELECT * from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE (parentId = :messageId OR id = :messageId) " +
            "AND $NOT_TRUNCATED " +
            "ORDER BY CASE WHEN createdAt " +
            "IS NULL THEN createdLocallyAt " +
            "ELSE createdAt " +
            "END DESC LIMIT :limit",
    )
    @Transaction
    suspend fun messagesForThread(messageId: String, limit: Int = 100): List<MessageEntity>

    @Query(
        "DELETE from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND createdAt < :deleteMessagesBefore",
    )
    suspend fun deleteChannelMessagesBefore(cid: String, deleteMessagesBefore: Date)

    /**
     * Deletes the messages of [cid] the server has, except the [keep] latest ones shown in the channel and the
     * thread replies to those.
     */
    @Query(
        "WITH kept AS (" +
            "SELECT id FROM $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid AND (parentId IS NULL OR showInChannel = 1) " +
            "ORDER BY sortAt DESC LIMIT :keep" +
            ") " +
            "DELETE FROM $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND syncStatus = :completed " +
            "AND id NOT IN (SELECT id FROM kept) " +
            "AND (parentId IS NULL OR parentId NOT IN (SELECT id FROM kept))",
    )
    suspend fun deleteChannelMessagesExceptLatest(
        cid: String,
        keep: Int,
        completed: SyncStatus = SyncStatus.COMPLETED,
    )

    @Query(
        "DELETE from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND id = :messageId",
    )
    suspend fun deleteMessage(cid: String, messageId: String)

    @Query(
        "DELETE from $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid",
    )
    suspend fun deleteMessages(cid: String)

    @Query("DELETE from $MESSAGE_ENTITY_TABLE_NAME WHERE id IN (:ids)")
    suspend fun deleteMessages(ids: List<String>)

    @Transaction
    suspend fun select(ids: List<String>): List<MessageEntity> {
        return ids.selectInChunks { messageIds -> selectChunked(messageIds) }
    }

    @Query("SELECT * FROM $MESSAGE_ENTITY_TABLE_NAME WHERE id IN (:ids)")
    @Transaction
    suspend fun selectChunked(ids: List<String>): List<MessageEntity>

    @Query("SELECT * FROM $MESSAGE_ENTITY_TABLE_NAME WHERE id IN (:id)")
    @Transaction
    suspend fun select(id: String): MessageEntity?

    @Transaction
    suspend fun selectWaitForAttachments(): List<MessageEntity> {
        return selectBySyncStatus(SyncStatus.AWAITING_ATTACHMENTS)
    }

    @Query(
        "SELECT * FROM $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE syncStatus = :syncStatus " +
            "ORDER BY CASE WHEN createdAt IS NULL THEN createdLocallyAt ELSE createdAt END ASC " +
            "LIMIT :limit",
    )
    @Transaction
    suspend fun selectBySyncStatus(syncStatus: SyncStatus, limit: Int = NO_LIMIT): List<MessageEntity>

    @Query("SELECT * FROM $MESSAGE_ENTITY_TABLE_NAME WHERE userId = :userId")
    suspend fun selectByUserId(userId: String): List<MessageEntity>

    @Query("SELECT * FROM $MESSAGE_ENTITY_TABLE_NAME WHERE cid = :cid AND userId = :userId")
    suspend fun selectByCidAndUserId(cid: String, userId: String): List<MessageEntity>

    @Query("UPDATE $MESSAGE_ENTITY_TABLE_NAME SET member = :member WHERE cid = :cid AND userId = :userId")
    suspend fun updateMemberByCidAndUserId(cid: String, userId: String, member: MemberInfoEntity?)

    @Query("SELECT hardDelete FROM $MESSAGE_ENTITY_TABLE_NAME WHERE id = :id")
    suspend fun selectHardDelete(id: String): Boolean?

    @Query("UPDATE $MESSAGE_ENTITY_TABLE_NAME SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun updateSyncStatus(id: String, syncStatus: SyncStatus)

    /**
     * Moves the messages in [from] that were deleted before [deletedBefore], or deleted for the current user, to [to].
     */
    @Query(
        "UPDATE $MESSAGE_ENTITY_TABLE_NAME SET syncStatus = :to " +
            "WHERE syncStatus = :from " +
            "AND (deletedForMe = 1 OR (deletedAt IS NOT NULL AND deletedAt < :deletedBefore))",
    )
    suspend fun replaceSyncStatusOfDeletes(from: SyncStatus, to: SyncStatus, deletedBefore: Date)

    @Query(
        "SELECT id FROM $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE syncStatus = :syncStatus " +
            "ORDER BY CASE WHEN createdAt IS NULL THEN createdLocallyAt ELSE createdAt END ASC " +
            "LIMIT :limit",
    )
    suspend fun selectIdsBySyncStatus(syncStatus: SyncStatus, limit: Int = NO_LIMIT): List<String>

    @Query("SELECT * FROM $MESSAGE_ENTITY_TABLE_NAME WHERE pollId = :pollId")
    suspend fun selectMessagesWithPoll(pollId: String): List<MessageEntity>

    @Query("DELETE FROM $MESSAGE_ENTITY_TABLE_NAME")
    suspend fun deleteAll()

    @Query(
        "SELECT * FROM $MESSAGE_ENTITY_TABLE_NAME " +
            "WHERE cid = :cid " +
            "AND (syncStatus IN (:syncStatuses) OR type IN (:types) OR createdAt IS NULL) " +
            "AND $NOT_TRUNCATED_IN_CHANNEL " +
            "ORDER BY CASE WHEN createdAt IS NULL THEN createdLocallyAt ELSE createdAt END ASC",
    )
    @Transaction
    suspend fun selectBySyncStatusOrTypeForChannel(
        cid: String,
        syncStatuses: List<Int>,
        types: List<String>,
    ): List<MessageEntity>

    @Query("DELETE FROM $DRAFT_MESSAGE_ENTITY_TABLE_NAME")
    suspend fun deleteAllDrafts()

    private companion object {
        private const val NO_LIMIT: Int = -1
    }
}
