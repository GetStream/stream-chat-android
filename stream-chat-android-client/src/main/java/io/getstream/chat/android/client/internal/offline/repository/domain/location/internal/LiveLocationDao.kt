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

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface LiveLocationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(locations: List<LiveLocationEntity>)

    @Query("SELECT * FROM $LIVE_LOCATION_ENTITY_TABLE_NAME ORDER BY messageId")
    suspend fun selectAll(): List<LiveLocationEntity>

    @Query("DELETE FROM $LIVE_LOCATION_ENTITY_TABLE_NAME")
    suspend fun deleteAll()
}
