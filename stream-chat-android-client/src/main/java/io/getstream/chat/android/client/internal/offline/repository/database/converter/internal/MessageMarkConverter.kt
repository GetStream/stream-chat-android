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

package io.getstream.chat.android.client.internal.offline.repository.database.converter.internal

import androidx.room.TypeConverter
import com.squareup.moshi.adapter
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.MarkGroupEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.MessageMarkEntity

internal class MessageMarkConverter {

    @OptIn(ExperimentalStdlibApi::class)
    private val markGroupMapAdapter = moshi.adapter<Map<String, MarkGroupEntity>>()

    @OptIn(ExperimentalStdlibApi::class)
    private val markListAdapter = moshi.adapter<List<MessageMarkEntity>>()

    @TypeConverter
    fun markGroupMapToString(groups: Map<String, MarkGroupEntity>?): String? = groups?.let(markGroupMapAdapter::toJson)

    @TypeConverter
    fun stringToMarkGroupMap(data: String?): Map<String, MarkGroupEntity>? {
        if (data.isNullOrEmpty() || data == "null") return emptyMap()
        return markGroupMapAdapter.fromJson(data)
    }

    @TypeConverter
    fun markListToString(marks: List<MessageMarkEntity>?): String? = marks?.let(markListAdapter::toJson)

    @TypeConverter
    fun stringToMarkList(data: String?): List<MessageMarkEntity>? {
        if (data.isNullOrEmpty() || data == "null") return emptyList()
        return markListAdapter.fromJson(data)
    }
}
