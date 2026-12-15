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

import io.getstream.chat.android.models.SyncStatus
import java.util.Date

/** A [ChannelDao] that keeps its rows in memory and counts the rows written to it. */
internal class FakeChannelDao : ChannelDao {

    private val rows = linkedMapOf<String, ChannelEntity>()

    var writtenRows = 0
        private set

    val selectedChunkSizes = mutableListOf<Int>()

    override suspend fun insert(channelEntity: ChannelEntity) {
        insertMany(listOf(channelEntity))
    }

    override suspend fun insertMany(channelEntities: List<ChannelEntity>) {
        writtenRows += channelEntities.size
        channelEntities.forEach { rows[it.cid] = it }
    }

    override suspend fun selectAllCids(): List<String> = rows.keys.toList()

    override suspend fun selectCidsBySyncNeeded(syncStatus: SyncStatus, limit: Int): List<String> =
        selectSyncNeeded(syncStatus, limit).map(ChannelEntity::cid)

    override suspend fun selectSyncNeeded(syncStatus: SyncStatus, limit: Int): List<ChannelEntity> =
        rows.values.filter { it.syncStatus == syncStatus }.let { if (limit < 0) it else it.take(limit) }

    override suspend fun selectChunk(cids: List<String>): List<ChannelEntity> {
        selectedChunkSizes += cids.size
        return cids.mapNotNull(rows::get)
    }

    override suspend fun select(cid: String?): ChannelEntity? = rows[cid]

    override suspend fun delete(cid: String) {
        rows.remove(cid)
    }

    override suspend fun setDeletedAt(cid: String, deletedAt: Date) {
        rows[cid]?.let { rows[cid] = it.copy(deletedAt = deletedAt) }
    }

    override suspend fun setHidden(cid: String, hidden: Boolean, hideMessagesBefore: Date) {
        rows[cid]?.let { rows[cid] = it.copy(hidden = hidden, hideMessagesBefore = hideMessagesBefore) }
    }

    override suspend fun setHidden(cid: String, hidden: Boolean) {
        rows[cid]?.let { rows[cid] = it.copy(hidden = hidden) }
    }

    override suspend fun deleteAll() {
        rows.clear()
    }
}
