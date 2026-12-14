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

package io.getstream.chat.android.client.internal.offline.repository.domain.channel.internal

import io.getstream.chat.android.client.extensions.getCreatedAtOrDefault
import io.getstream.chat.android.client.extensions.internal.NEVER
import io.getstream.chat.android.client.extensions.internal.lastMessage
import io.getstream.chat.android.client.extensions.internal.withoutTruncatedMessages
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.userread.internal.ChannelUserReadEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.userread.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.userread.internal.toModel
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.toModel
import io.getstream.chat.android.client.persistance.repository.ChannelRepository
import io.getstream.chat.android.core.utils.date.after
import io.getstream.chat.android.core.utils.date.minOf
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.log.taggedLogger
import java.util.Date

/**
 * Repository to read and write [Channel] data.
 */
@SuppressWarnings("TooManyFunctions")
internal class DatabaseChannelRepository(
    private val store: ChatStore,
    private val channelDao: ChannelDao,
    private val getUser: suspend (userId: String) -> User,
    private val getMessage: suspend (messageId: String) -> Message?,
    private val getDraftMessage: suspend (cid: String) -> DraftMessage?,
    private val currentUserId: String,
    private val isLocalUnreadCountEnabled: Boolean = false,
    private val getMessages: suspend (messageIds: List<String>) -> List<Message> =
        { ids -> ids.mapNotNull { getMessage(it) } },
) : ChannelRepository {

    private val logger by taggedLogger("Chat:ChannelRepository")

    override suspend fun insertChannel(channel: Channel) {
        insertChannels(listOf(channel))
    }

    /**
     * Inserts many [Channel]s, each merged with the row stored for it. A channel equal to its stored row is not
     * written.
     *
     * @param channels collection of [Channel]
     */
    override suspend fun insertChannels(channels: Collection<Channel>) {
        if (channels.isEmpty()) return
        // Read and written in one store write, so a concurrent write of the same channel is not merged away.
        store.write {
            val storedByCid = selectEntities(channels.map(Channel::cid).distinct()).associateBy(ChannelEntity::cid)
            val storedLastMessages = channels
                .mapNotNull { channel -> storedByCid[channel.cid]?.lastMessageIdToCompareWith(channel) }
                .distinct()
                .takeUnless { it.isEmpty() }
                ?.let { ids -> getMessages(ids) }
                .orEmpty()
                .associateBy(Message::id)
            val toInsert = channels.mapNotNull { channel ->
                val stored = storedByCid[channel.cid]
                val entity = when (stored) {
                    null -> channel.withoutTruncatedMessages().toEntity()
                    else -> channel.mergedWith(stored, stored.lastMessageId?.let(storedLastMessages::get))
                }
                entity.takeIf { it != stored }
            }
            if (toInsert.isNotEmpty()) {
                logger.v { "[insertChannels] inserting ${toInsert.size} entities on DB" }
                channelDao.insertMany(toInsert)
            }
        }
    }

    /**
     * The id of the stored last message, when it has to be read to tell whether it or the last message of
     * [incoming] is the latest: not when they are the same message, or the incoming one is at least as recent as
     * the stored date.
     */
    private fun ChannelEntity.lastMessageIdToCompareWith(incoming: Channel): String? {
        val incomingLast = incoming.lastMessage
        val incomingIsLatest = incomingLast != null && (
            incomingLast.id == lastMessageId ||
                lastMessageAt?.let { incomingLast.getCreatedAtOrDefault(NEVER).before(it) } == false
            )
        return lastMessageId.takeUnless { incomingIsLatest }
    }

    /**
     * The row to store for this channel over the [stored] one. Fields that not every payload carries are kept
     * from the stored row: the earlier date messages are hidden before, the latest truncation with its user, the
     * reads of users the channel has none for, the config, the active member count, and the last message, read
     * as [storedLastMessage] when it could be the latest.
     */
    private suspend fun Channel.mergedWith(stored: ChannelEntity, storedLastMessage: Message?): ChannelEntity {
        val hideMessagesBefore = minOf(hiddenMessagesBefore, stored.hideMessagesBefore)
        val merged = copy(
            messages = (messages + listOfNotNull(storedLastMessage))
                .filter { it.after(hideMessagesBefore) }
                .distinctBy(Message::id),
            hiddenMessagesBefore = hideMessagesBefore,
            truncatedAt = listOfNotNull(truncatedAt, stored.truncatedAt).maxOrNull(),
            config = config.takeIf { hasOwnConfig } ?: stored.config?.toModel()?.config ?: config,
            activeMemberCount = activeMemberCount ?: stored.activeMemberCount,
        ).withoutTruncatedMessages()
        val reads = when (merged.isReadTrackedLocally()) {
            true -> merged.readsKeepingLocallyTracked(stored.reads.values.map { it.toModel(getUser) })
            else -> merged.read
        }.map(ChannelUserRead::toEntity).associateBy(ChannelUserReadEntity::userId)
        return merged.toEntity().copy(
            reads = (stored.reads + reads).toMutableMap(),
            truncatedByUserId = when {
                stored.truncatedAt after truncatedAt -> stored.truncatedByUserId
                truncatedAt after stored.truncatedAt -> truncatedBy?.id
                else -> truncatedBy?.id ?: stored.truncatedByUserId
            },
        )
    }

    private fun Channel.isReadTrackedLocally(): Boolean =
        isLocalUnreadCountEnabled && !config.readEventsEnabled

    /**
     * Keeps the stored current user read of read-events-disabled channels: it is tracked on-device and
     * must never be overwritten by server data (a recency check is not enough - server reads carry
     * lastReceivedEventDate = last_message_at, tying it). Other users' reads are merged by recency.
     */
    private fun Channel.readsKeepingLocallyTracked(storedReads: List<ChannelUserRead>): List<ChannelUserRead> {
        val mergedByUser = read.associateByTo(mutableMapOf(), ChannelUserRead::getUserId)
        storedReads.forEach { stored ->
            val incoming = mergedByUser[stored.getUserId()]
            mergedByUser[stored.getUserId()] = when {
                incoming == null -> stored
                stored.getUserId() == currentUserId -> stored.copy(
                    // Only the user info and the delivered fields are merged from the server,
                    // mirroring the in-memory merge in the channel state.
                    user = incoming.user,
                    lastDeliveredAt = incoming.lastDeliveredAt ?: stored.lastDeliveredAt,
                    lastDeliveredMessageId = incoming.lastDeliveredMessageId ?: stored.lastDeliveredMessageId,
                )
                stored.lastReceivedEventDate.after(incoming.lastReceivedEventDate) -> stored
                else -> incoming
            }
        }
        return mergedByUser.values.toList()
    }

    override suspend fun upsertChannelReads(cid: String, reads: List<ChannelUserRead>) {
        if (reads.isEmpty()) return
        store.write {
            val stored = channelDao.select(cid = cid) ?: return@write
            val merged = stored.reads + reads.map(ChannelUserRead::toEntity).associateBy(ChannelUserReadEntity::userId)
            if (merged != stored.reads) {
                logger.v { "[upsertChannelReads] cid: $cid, reads.size: ${reads.size}" }
                channelDao.insert(stored.copy(reads = merged.toMutableMap()))
            }
        }
    }

    /**
     * Deletes a [Channel] by the cid.
     *
     * @param cid String
     */
    override suspend fun deleteChannel(cid: String) {
        logger.v { "[deleteChannel] cid: $cid" }
        store.write { channelDao.delete(cid) }
    }

    /**
     * Select a channel by cid.
     *
     * @param cid String
     */
    override suspend fun selectChannel(cid: String): Channel? =
        channelDao.select(cid = cid)?.toModel(getUser, getMessage, getDraftMessage)

    override suspend fun selectChannelWithoutMessages(cid: String): Channel? =
        channelDao.select(cid = cid)?.toModel(getUser, getMessage = { null }, getDraftMessage = { null })

    override suspend fun selectChannelsWithoutMessages(cids: List<String>): List<Channel> =
        selectEntities(cids).map { it.toModel(getUser, getMessage = { null }, getDraftMessage = { null }) }

    /**
     * Select a list of channels by cid.
     *
     * @param channelCIDs List<String>
     */
    override suspend fun selectChannels(channelCIDs: List<String>): List<Channel> =
        selectEntities(channelCIDs).toModels()

    private suspend fun selectEntities(cids: List<String>): List<ChannelEntity> =
        cids.chunked(SQLITE_MAX_VARIABLE_NUMBER).flatMap { channelDao.select(it) }

    /** Maps the rows with their last messages read at once. */
    private suspend fun List<ChannelEntity>.toModels(): List<Channel> {
        val lastMessages = mapNotNull(ChannelEntity::lastMessageId)
            .takeUnless { it.isEmpty() }
            ?.let { ids -> getMessages(ids) }
            .orEmpty()
            .associateBy(Message::id)
        return map { it.toModel(getUser, lastMessages::get, getDraftMessage) }
    }

    /**
     * Selects all channels' cids.
     *
     * @return A list of channels' cids stored in the repository.
     */
    override suspend fun selectAllCids(): List<String> = channelDao.selectAllCids()

    /**
     * Read which channel cids need sync.
     */
    override suspend fun selectChannelCidsBySyncNeeded(limit: Int): List<String> {
        return channelDao.selectCidsBySyncNeeded(limit = limit)
    }

    /**
     * Read the cids of the channels with the given [syncStatus].
     */
    override suspend fun selectChannelCidsBySyncStatus(syncStatus: SyncStatus): List<String> {
        return channelDao.selectCidsBySyncNeeded(syncStatus = syncStatus)
    }

    /**
     * Read which channels need sync.
     */
    override suspend fun selectChannelsSyncNeeded(limit: Int): List<Channel> {
        return channelDao.selectSyncNeeded(limit = limit).toModels()
    }

    /**
     * Sets the Channel.deleteAt for a channel.
     *
     * @param cid String.
     * @param deletedAt Date.
     */
    override suspend fun setChannelDeletedAt(cid: String, deletedAt: Date) {
        store.write { channelDao.setDeletedAt(cid, deletedAt) }
    }

    /**
     * Sets the Channel.hidden for a channel.
     *
     * @param cid String.
     * @param hidden Date.
     * @param hideMessagesBefore Date.
     */
    override suspend fun setHiddenForChannel(cid: String, hidden: Boolean, hideMessagesBefore: Date) {
        store.write { channelDao.setHidden(cid, hidden, hideMessagesBefore) }
    }

    /**
     * Sets the Channel.hidden for a channel.
     *
     * @param cid String.
     * @param hidden Date.
     */
    override suspend fun setHiddenForChannel(cid: String, hidden: Boolean) {
        store.write { channelDao.setHidden(cid, hidden) }
    }

    /**
     * Reads the member list of a channel.
     *
     * @param cid String.
     */
    override suspend fun selectMembersForChannel(cid: String): List<Member> =
        selectChannelWithoutMessages(cid)?.members.orEmpty()

    /**
     * Updates the members of a [Channel]
     *
     * @param cid String.
     * @param members list of [Member]
     */
    override suspend fun updateMembersForChannel(cid: String, members: List<Member>) {
        selectChannel(cid)?.let {
            insertChannel(it.copy(members = (members + it.members).distinctBy(Member::getUserId)))
        }
    }

    /**
     * Updates the last message for a [Channel]
     *
     * @param cid String.
     * @param lastMessage [Message].
     */
    override suspend fun updateLastMessageForChannel(cid: String, lastMessage: Message) {
        selectChannel(cid)?.let {
            insertChannel(it.copy(messages = listOf(lastMessage)))
        }
    }

    private fun Message.after(date: Date?): Boolean =
        date?.let { (getCreatedAtOrDefault(NEVER)).after(it) } ?: true

    override suspend fun clear() {
        store.write { channelDao.deleteAll() }
    }

    private companion object {
        private const val SQLITE_MAX_VARIABLE_NUMBER = 999
    }
}
