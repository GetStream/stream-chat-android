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

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Date

/**
 * A live location that is being shared. Not written yet.
 */
@Entity(tableName = LIVE_LOCATION_ENTITY_TABLE_NAME)
internal data class LiveLocationEntity(
    @PrimaryKey val messageId: String,
    val cid: String,
    val userId: String,
    val endAt: Date?,
    val latitude: Double,
    val longitude: Double,
    val deviceId: String,
    val createdAt: Date?,
    val updatedAt: Date?,
)

internal const val LIVE_LOCATION_ENTITY_TABLE_NAME = "stream_chat_live_location"
