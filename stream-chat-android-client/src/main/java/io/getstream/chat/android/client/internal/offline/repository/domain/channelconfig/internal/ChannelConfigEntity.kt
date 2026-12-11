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

package io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.squareup.moshi.JsonClass
import java.util.Date

@JsonClass(generateAdapter = true)
@Entity(tableName = CHANNEL_CONFIG_INNER_ENTITY_TABLE_NAME)
internal data class ChannelConfigInnerEntity(
    @PrimaryKey
    val channelType: String,
    val createdAt: Date?,
    val updatedAt: Date?,
    val name: String,
    val isTypingEvents: Boolean,
    val isReadEvents: Boolean,
    val deliveryEventsEnabled: Boolean,
    val isConnectEvents: Boolean,
    val isSearch: Boolean,
    val isReactionsEnabled: Boolean,
    val isThreadEnabled: Boolean,
    val isMutes: Boolean,
    val uploadsEnabled: Boolean,
    val urlEnrichmentEnabled: Boolean,
    val customEventsEnabled: Boolean,
    val pushNotificationsEnabled: Boolean,
    val messageRetention: String,
    val maxMessageLength: Int,
    val automod: String,
    val automodBehavior: String,
    val blocklistBehavior: String,
    val messageRemindersEnabled: Boolean,
    val markMessagesPending: Boolean,
    val pushLevel: String? = null,
    val quotesEnabled: Boolean,
    val skipLastMsgUpdateForSystemMsgs: Boolean,
    val pollsEnabled: Boolean,
    val sharedLocationsEnabled: Boolean,
    val scheduledMessagesMaxPerChannel: Int?,
    val scheduledMessagesMaxPerUser: Int?,
    val scheduledMessagesMaxLeadTimeSeconds: Int?,
    val scheduledMessagesMinLeadTimeSeconds: Int?,
    val markTypes: List<String> = emptyList(),
    val voiceTranscription: Boolean,
    val messageEditWindow: Int = 0,
    val messageDeleteWindow: Int = 0,
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = COMMAND_INNER_ENTITY_TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = ChannelConfigInnerEntity::class,
            parentColumns = ["channelType"],
            childColumns = ["channelType"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.CASCADE,
        ),
    ],
)
internal data class CommandInnerEntity(
    val name: String,
    val description: String,
    val args: String,
    val set: String,
    @ColumnInfo(index = true)
    val channelType: String,
) {
    @PrimaryKey
    var id: Int = hashCode()
}

@JsonClass(generateAdapter = true)
internal data class ChannelConfigEntity(
    @Embedded val channelConfigInnerEntity: ChannelConfigInnerEntity,
    @Relation(parentColumn = "channelType", entityColumn = "channelType", entity = CommandInnerEntity::class)
    val commands: List<CommandInnerEntity>,
)

internal const val COMMAND_INNER_ENTITY_TABLE_NAME = "command_inner_entity"
internal const val CHANNEL_CONFIG_INNER_ENTITY_TABLE_NAME = "stream_chat_channel_config"
