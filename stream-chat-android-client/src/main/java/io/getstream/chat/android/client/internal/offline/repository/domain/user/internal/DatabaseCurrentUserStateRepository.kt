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
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.PushPreference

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
 * Stores the [CurrentUserState] of [userId] in its one row.
 */
internal class DatabaseCurrentUserStateRepository(
    private val store: ChatStore,
    private val dao: CurrentUserStateDao,
    private val userId: String,
) {
    // What the row holds, or null when it is not known or there is no row.
    @Volatile
    private var stored: CurrentUserState? = null

    // What the running write leaves in the row. It becomes [stored] when the write commits.
    @Volatile
    private var written: Written? = null

    init {
        store.onCommit {
            written?.let { stored = it.state }
            written = null
        }
        store.onRollback { written = null }
    }

    /**
     * Stores the result of [state], which runs inside the write so it is not older than a write that ran before.
     * Nothing is written when the row holds it already.
     */
    suspend fun store(state: () -> CurrentUserState) {
        store.write {
            val next = state()
            val current = written.let { if (it != null) it.state else stored }
            if (next == current) return@write
            dao.insert(next.toEntity(userId))
            written = Written(next)
        }
    }

    suspend fun clear() {
        store.write {
            dao.deleteAll()
            written = Written(null)
        }
    }

    private class Written(val state: CurrentUserState?)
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
