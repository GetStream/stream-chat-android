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

package io.getstream.chat.android.client.internal.offline.repository.domain.user.internal

import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.push.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.push.internal.toModel
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.PushPreference
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the server keeps only for the current user.
 */
internal data class CurrentUserState(
    val totalUnreadCount: Int = 0,
    val unreadChannels: Int = 0,
    val unreadThreads: Int = 0,
    val groupedUnreadChannels: Map<String, Int> = emptyMap(),
    val mutes: List<Mute> = emptyList(),
    val channelMutes: List<ChannelMute> = emptyList(),
    val blockedUserIds: List<String> = emptyList(),
    val banned: Boolean = false,
    val pushPreference: PushPreference? = null,
)

/**
 * Holds the [CurrentUserState] of one user.
 */
internal interface CurrentUserStateRepository {

    /**
     * Calls [listener] with the state once it is first read and after every change of it, and now when it is known.
     * It replaces the listener set before.
     */
    fun onChanged(listener: (CurrentUserState) -> Unit)

    /**
     * Stores the result of [change] applied to the state held. [complete] fills in the users and channels of a state
     * read back from where it is kept, which holds their ids only.
     */
    suspend fun update(
        complete: suspend (CurrentUserState) -> CurrentUserState,
        change: suspend (CurrentUserState) -> CurrentUserState,
    )

    suspend fun clear()
}

/**
 * Keeps the [CurrentUserState] of [userId] in its one row. A change is reported when the write that made it commits.
 */
internal class DatabaseCurrentUserStateRepository(
    private val store: ChatStore,
    private val dao: CurrentUserStateDao,
    private val userId: String,
) : CurrentUserStateRepository {

    // What the row holds, or null while it was not read.
    @Volatile
    private var stored: CurrentUserState? = null

    // What the running write leaves in the row. It becomes [stored] when the write commits.
    @Volatile
    private var written: CurrentUserState? = null

    @Volatile
    private var listener: (CurrentUserState) -> Unit = {}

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

    override fun onChanged(listener: (CurrentUserState) -> Unit) {
        this.listener = listener
        stored?.let(listener)
    }

    override suspend fun update(
        complete: suspend (CurrentUserState) -> CurrentUserState,
        change: suspend (CurrentUserState) -> CurrentUserState,
    ) {
        store.write {
            val current = written ?: stored ?: complete(dao.select(userId)?.toModel() ?: CurrentUserState())
            val next = change(current)
            if (next != current) dao.insert(next.toEntity(userId))
            written = next
        }
    }

    override suspend fun clear() {
        store.write {
            dao.deleteAll()
            written = CurrentUserState()
        }
    }
}

/**
 * Keeps the [CurrentUserState] in memory, for repositories without a database.
 */
internal class InMemoryCurrentUserStateRepository : CurrentUserStateRepository {

    private val mutex = Mutex()

    @Volatile
    private var state: CurrentUserState? = null

    @Volatile
    private var listener: (CurrentUserState) -> Unit = {}

    override fun onChanged(listener: (CurrentUserState) -> Unit) {
        this.listener = listener
        state?.let(listener)
    }

    override suspend fun update(
        complete: suspend (CurrentUserState) -> CurrentUserState,
        change: suspend (CurrentUserState) -> CurrentUserState,
    ) {
        mutex.withLock { set(change(state ?: CurrentUserState())) }
    }

    override suspend fun clear() {
        mutex.withLock { set(CurrentUserState()) }
    }

    private fun set(next: CurrentUserState) {
        if (next == state) return
        state = next
        listener(next)
    }
}

internal fun CurrentUserState.toEntity(userId: String): CurrentUserStateEntity = CurrentUserStateEntity(
    userId = userId,
    totalUnreadCount = totalUnreadCount,
    unreadChannels = unreadChannels,
    unreadThreads = unreadThreads,
    groupedUnreadChannels = groupedUnreadChannels,
    mutes = mutes.map(Mute::toEntity),
    // A mute without its channel cannot be told from another, so it is not stored.
    channelMutes = channelMutes.mapNotNull { mute ->
        mute.channel?.let { ChannelMuteEntity(it.cid, mute.createdAt, mute.updatedAt, mute.expires) }
    },
    blockedUserIds = blockedUserIds,
    banned = banned,
    pushPreference = pushPreference?.toEntity(),
)

/** The users and channels of the mutes hold their id only. */
internal fun CurrentUserStateEntity.toModel(): CurrentUserState = CurrentUserState(
    totalUnreadCount = totalUnreadCount,
    unreadChannels = unreadChannels,
    unreadThreads = unreadThreads,
    groupedUnreadChannels = groupedUnreadChannels,
    mutes = mutes.map(UserMuteEntity::toModel),
    channelMutes = channelMutes.map { mute ->
        val channel = Channel(type = mute.cid.substringBefore(":"), id = mute.cid.substringAfter(":"))
        ChannelMute(user = null, channel, mute.createdAt, mute.updatedAt, mute.expires)
    },
    blockedUserIds = blockedUserIds,
    banned = banned,
    pushPreference = pushPreference?.toModel(),
)
