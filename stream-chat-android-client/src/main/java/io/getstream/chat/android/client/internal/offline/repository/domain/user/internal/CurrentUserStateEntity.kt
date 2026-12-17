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

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass
import io.getstream.chat.android.client.internal.offline.repository.domain.push.internal.PushPreferenceEntity
import java.util.Date

/**
 * What the server keeps only for the current user. One row. Not written yet.
 */
@Entity(tableName = CURRENT_USER_STATE_ENTITY_TABLE_NAME)
internal data class CurrentUserStateEntity(
    @PrimaryKey val userId: String,
    val totalUnreadCount: Int = 0,
    val unreadChannels: Int = 0,
    val unreadThreads: Int = 0,
    val groupedUnreadChannels: Map<String, Int> = emptyMap(),
    val mutes: List<UserMuteEntity> = emptyList(),
    val channelMutes: List<ChannelMuteEntity> = emptyList(),
    val blockedUserIds: List<String> = emptyList(),
    val banned: Boolean = false,
    val pushPreference: PushPreferenceEntity? = null,
)

@JsonClass(generateAdapter = true)
internal data class ChannelMuteEntity(
    val cid: String,
    val createdAt: Date,
    val updatedAt: Date,
    val expires: Date?,
)

internal const val CURRENT_USER_STATE_ENTITY_TABLE_NAME = "stream_chat_current_user_state"
