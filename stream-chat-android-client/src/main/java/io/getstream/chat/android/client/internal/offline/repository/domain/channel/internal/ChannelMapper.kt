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

import io.getstream.chat.android.client.extensions.getCreatedAtOrNull
import io.getstream.chat.android.client.extensions.internal.lastMessage
import io.getstream.chat.android.client.extensions.internal.survivesTruncationAt
import io.getstream.chat.android.client.extensions.syncUnreadCountWithReads
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.member.internal.MemberEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.member.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.member.internal.toModel
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.userread.internal.ChannelUserReadEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.userread.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.userread.internal.toModel
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal.toModel
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.toModel
import io.getstream.chat.android.core.utils.date.max
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelConfig
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User

internal fun Channel.toEntity(): ChannelEntity {
    return ChannelEntity(
        type = type,
        channelId = id,
        name = name,
        image = image,
        cooldown = cooldown,
        filterTags = filterTags,
        frozen = frozen,
        disabled = disabled,
        blocked = blocked,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        extraData = extraData,
        syncStatus = syncStatus,
        hidden = hidden,
        hideMessagesBefore = hiddenMessagesBefore,
        truncatedAt = truncatedAt,
        members = members.map(Member::toEntity).associateBy(MemberEntity::userId).toMutableMap(),
        memberCount = memberCount,
        reads = read.map(ChannelUserRead::toEntity).associateBy(ChannelUserReadEntity::userId).toMutableMap(),
        lastMessageId = lastMessage?.id,
        lastMessageAt = max(lastMessageAt, lastMessage?.getCreatedAtOrNull()),
        createdByUserId = createdBy.id,
        watcherIds = watchers.map(User::id),
        watcherCount = watcherCount,
        team = team,
        ownCapabilities = ownCapabilities,
        membership = membership?.toEntity(),
        messageCount = messageCount,
        truncatedByUserId = truncatedBy?.id,
        autoTranslationEnabled = autoTranslationEnabled,
        autoTranslationLanguages = autoTranslationLanguages.toList(),
        activeMemberCount = activeMemberCount,
        config = config.takeIf { hasOwnConfig }?.let { ChannelConfig(type, it).toEntity() },
    )
}

internal suspend fun ChannelEntity.toModel(
    getUser: suspend (userId: String) -> User,
    getMessage: suspend (messageId: String) -> Message?,
    getDraftMessage: suspend (cid: String) -> DraftMessage?,
): Channel = Channel(
    cooldown = cooldown,
    type = type,
    id = channelId,
    name = name,
    image = image,
    filterTags = filterTags,
    frozen = frozen,
    disabled = disabled,
    blocked = blocked,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    extraData = extraData.toMutableMap(),
    syncStatus = syncStatus,
    hidden = hidden,
    hiddenMessagesBefore = hideMessagesBefore,
    truncatedAt = truncatedAt,
    members = members.values.map { it.toModel(getUser) },
    memberCount = memberCount,
    messages = listOfNotNull(
        lastMessageId?.let { getMessage(it) }?.takeIf { truncatedAt == null || it.survivesTruncationAt(truncatedAt) },
    ),
    read = reads.values.map { it.toModel(getUser) },
    createdBy = getUser(createdByUserId),
    watchers = watcherIds.map { getUser(it) },
    watcherCount = watcherCount,
    team = team,
    lastMessageAt = lastMessageAt,
    ownCapabilities = ownCapabilities,
    membership = membership?.toModel(getUser),
    draftMessage = getDraftMessage(channelId),
    messageCount = messageCount,
    truncatedBy = truncatedByUserId?.let { getUser(it) },
    autoTranslationEnabled = autoTranslationEnabled,
    autoTranslationLanguages = autoTranslationLanguages.toSet(),
    activeMemberCount = activeMemberCount,
    config = config?.toModel()?.config ?: Config(),
).syncUnreadCountWithReads()

private val NO_CONFIG = Config()

/**
 * Whether the channel carries a config of its own, rather than the default of a channel built without one.
 */
internal val Channel.hasOwnConfig: Boolean
    get() = config != NO_CONFIG
