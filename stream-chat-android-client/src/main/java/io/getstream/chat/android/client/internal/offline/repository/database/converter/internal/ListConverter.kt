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
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.userread.internal.ChannelUserReadEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.AttachmentEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.scheduled.internal.ScheduledMessageChannelMemberEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.threads.internal.ThreadParticipantEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.ChannelMuteEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.UserDeviceEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.UserMuteEntity

@OptIn(ExperimentalStdlibApi::class)
internal class ListConverter {

    private val stringListAdapter = moshi.adapter<List<String>>()
    private val channelUserReadListAdapter = moshi.adapter<List<ChannelUserReadEntity>>()
    private val threadParticipantListAdapter = moshi.adapter<List<ThreadParticipantEntity>>()
    private val userMuteListAdapter = moshi.adapter<List<UserMuteEntity>>()
    private val userDeviceListAdapter = moshi.adapter<List<UserDeviceEntity>>()
    private val channelMuteListAdapter = moshi.adapter<List<ChannelMuteEntity>>()
    private val attachmentListAdapter = moshi.adapter<List<AttachmentEntity>>()
    private val scheduledMessageChannelMemberListAdapter = moshi.adapter<List<ScheduledMessageChannelMemberEntity>>()

    @TypeConverter
    fun toStringList(data: String?): List<String>? {
        if (data.isNullOrEmpty() || data == "null") {
            return emptyList()
        }
        return stringListAdapter.fromJson(data)
    }

    @TypeConverter
    fun fromStringList(strings: List<String>?): String? =
        stringListAdapter.toJson(strings)

    @TypeConverter
    fun toReadList(data: String?): List<ChannelUserReadEntity>? {
        if (data.isNullOrEmpty() || data == "null") {
            return emptyList()
        }
        return channelUserReadListAdapter.fromJson(data)
    }

    @TypeConverter
    fun fromReadList(entities: List<ChannelUserReadEntity>?): String? =
        channelUserReadListAdapter.toJson(entities)

    @TypeConverter
    fun toThreadParticipantList(data: String?): List<ThreadParticipantEntity>? {
        if (data.isNullOrEmpty() || data == "null") {
            return emptyList()
        }
        return threadParticipantListAdapter.fromJson(data)
    }

    @TypeConverter
    fun fromThreadParticipantList(entities: List<ThreadParticipantEntity>?): String? =
        threadParticipantListAdapter.toJson(entities)

    @TypeConverter
    fun toUserMuteList(data: String?): List<UserMuteEntity>? {
        if (data.isNullOrEmpty() || data == "null") {
            return emptyList()
        }
        return userMuteListAdapter.fromJson(data)
    }

    @TypeConverter
    fun fromUserMuteList(entities: List<UserMuteEntity>?): String? =
        userMuteListAdapter.toJson(entities)

    @TypeConverter
    fun toUserDeviceList(data: String?): List<UserDeviceEntity>? {
        if (data.isNullOrEmpty() || data == "null") {
            return emptyList()
        }
        return userDeviceListAdapter.fromJson(data)
    }

    @TypeConverter
    fun fromUserDeviceList(entities: List<UserDeviceEntity>?): String? =
        userDeviceListAdapter.toJson(entities)

    @TypeConverter
    fun toChannelMuteList(data: String?): List<ChannelMuteEntity>? {
        if (data.isNullOrEmpty() || data == "null") {
            return emptyList()
        }
        return channelMuteListAdapter.fromJson(data)
    }

    @TypeConverter
    fun fromChannelMuteList(entities: List<ChannelMuteEntity>?): String? =
        channelMuteListAdapter.toJson(entities)

    @TypeConverter
    fun toAttachmentList(data: String?): List<AttachmentEntity>? {
        if (data.isNullOrEmpty() || data == "null") {
            return emptyList()
        }
        return attachmentListAdapter.fromJson(data)
    }

    @TypeConverter
    fun fromAttachmentList(entities: List<AttachmentEntity>?): String? =
        attachmentListAdapter.toJson(entities)

    @TypeConverter
    fun toScheduledMessageChannelMemberList(data: String?): List<ScheduledMessageChannelMemberEntity>? {
        if (data.isNullOrEmpty() || data == "null") {
            return emptyList()
        }
        return scheduledMessageChannelMemberListAdapter.fromJson(data)
    }

    @TypeConverter
    fun fromScheduledMessageChannelMemberList(entities: List<ScheduledMessageChannelMemberEntity>?): String? =
        scheduledMessageChannelMemberListAdapter.toJson(entities)
}
