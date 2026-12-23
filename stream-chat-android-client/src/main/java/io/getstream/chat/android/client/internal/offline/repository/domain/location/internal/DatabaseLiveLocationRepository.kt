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

package io.getstream.chat.android.client.internal.offline.repository.domain.location.internal

import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.models.Location
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Holds the live locations that are being shared.
 */
internal interface LiveLocationRepository {

    /**
     * Calls [listener] with the live locations once they are first read and after every change of them, and now when
     * they are known. It replaces the listener set before.
     */
    fun onChanged(listener: (List<Location>) -> Unit)

    /** Stores the result of [change] applied to the live locations held. */
    suspend fun update(change: (List<Location>) -> List<Location>)

    suspend fun clear()
}

/**
 * Keeps the live locations in their table. A change is reported when the write that made it commits.
 */
internal class DatabaseLiveLocationRepository(
    private val store: ChatStore,
    private val dao: LiveLocationDao,
) : LiveLocationRepository {

    // What the table holds, or null while it was not read.
    @Volatile
    private var stored: List<Location>? = null

    // What the running write leaves in the table. It becomes [stored] when the write commits.
    @Volatile
    private var written: List<Location>? = null

    @Volatile
    private var listener: (List<Location>) -> Unit = {}

    init {
        store.onCommit {
            val committed = written
            written = null
            if (committed != null && committed != stored) {
                stored = committed
                listener(committed)
            }
        }
        store.onRollback { written = null }
    }

    override fun onChanged(listener: (List<Location>) -> Unit) {
        this.listener = listener
        stored?.let(listener)
    }

    override suspend fun update(change: (List<Location>) -> List<Location>) {
        store.write {
            val current = written ?: stored ?: dao.selectAll().map(LiveLocationEntity::toModel)
            val next = change(current)
            if (next != current) {
                dao.deleteAll()
                dao.insert(next.map(Location::toEntity))
            }
            written = next
        }
    }

    override suspend fun clear() {
        store.write {
            dao.deleteAll()
            written = emptyList()
        }
    }
}

/**
 * Keeps the live locations in memory, for repositories without a database.
 */
internal class InMemoryLiveLocationRepository : LiveLocationRepository {

    private val mutex = Mutex()

    @Volatile
    private var locations: List<Location>? = null

    @Volatile
    private var listener: (List<Location>) -> Unit = {}

    override fun onChanged(listener: (List<Location>) -> Unit) {
        this.listener = listener
        locations?.let(listener)
    }

    override suspend fun update(change: (List<Location>) -> List<Location>) {
        mutex.withLock { set(change(locations.orEmpty())) }
    }

    override suspend fun clear() {
        mutex.withLock { set(emptyList()) }
    }

    private fun set(next: List<Location>) {
        if (next == locations) return
        locations = next
        listener(next)
    }
}

private fun LiveLocationEntity.toModel(): Location = Location(
    cid = cid,
    messageId = messageId,
    userId = userId,
    endAt = endAt,
    latitude = latitude,
    longitude = longitude,
    deviceId = deviceId,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun Location.toEntity(): LiveLocationEntity = LiveLocationEntity(
    messageId = messageId,
    cid = cid,
    userId = userId,
    endAt = endAt,
    latitude = latitude,
    longitude = longitude,
    deviceId = deviceId,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
