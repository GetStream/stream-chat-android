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

package io.getstream.chat.android.client.internal.offline.repository.domain.message.internal

import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.AttachmentEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.toModel
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.toReplyEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.channelinfo.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.channelinfo.internal.toModel
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.toEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.toModel
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.MemberInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageReminderInfo
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import java.util.Date

@Suppress("DEPRECATION", "LongMethod")
internal suspend fun MessageEntity.toModel(
    getUser: suspend (userId: String) -> User,
    getReply: suspend (messageId: String) -> Message?,
    getPoll: suspend (pollId: String) -> Poll?,
): Message = with(messageInnerEntity) {
    Message(
        id = id,
        cid = cid,
        user = getUser(userId),
        text = text,
        html = html,
        attachments = attachments.map(AttachmentEntity::toModel),
        type = type,
        replyCount = replyCount,
        deletedReplyCount = deletedReplyCount,
        createdAt = createdAt,
        createdLocallyAt = createdLocallyAt,
        updatedAt = updatedAt,
        updatedLocallyAt = updatedLocallyAt,
        deletedAt = deletedAt,
        parentId = parentId,
        command = command,
        extraData = extraData,
        reactionCounts = reactionCounts,
        reactionScores = reactionScores.toMutableMap(),
        reactionGroups = reactionGroups.mapValues { it.value.toModel() },
        syncStatus = syncStatus.correctedForMissingCreationDate(createdAt),
        shadowed = shadowed,
        i18n = i18n,
        latestReactions = (latestReactions.map { it.toModel(getUser) }),
        ownReactions = (ownReactions.map { it.toModel(getUser) }),
        mentionedUsers = remoteMentionedUserIds.map { getUser(it) },
        mentionedUsersIds = mentionedUsersId,
        mentionedHere = mentionedHere,
        mentionedChannel = mentionedChannel,
        mentionedGroups = mentionedGroups,
        mentionedRoles = mentionedRoles,
        replyTo = replyToId?.let { getReply(it) },
        replyMessageId = replyToId,
        threadParticipants = threadParticipantsIds.map { getUser(it) },
        showInChannel = showInChannel,
        silent = silent,
        channelInfo = channelInfo?.toModel(),
        pinned = pinned,
        pinnedAt = pinnedAt,
        pinExpires = pinExpires,
        pinnedBy = pinnedByUserId?.let { getUser(it) },
        skipEnrichUrl = skipEnrichUrl,
        skipPushNotification = skipPushNotification,
        moderationDetails = moderationDetails?.toModel(),
        moderation = moderation?.toDomain(),
        messageTextUpdatedAt = messageTextUpdatedAt,
        restrictedVisibility = restrictedVisibility,
        poll = pollId?.let { getPoll(it) },
        reminder = reminder?.toModel(),
        sharedLocation = sharedLocation?.toModel(),
        channelRole = member?.channelRole,
        member = member?.toModel(),
        mentionedChannelMembers = mentionedChannelMembers.toMemberInfoModels(),
        deletedForMe = deletedForMe,
        markGroups = markGroups.mapValues { it.value.toModel(messageId = id) },
        ownMarks = ownMarks.map { it.toModel(messageId = id) },
    )
}

@Suppress("DEPRECATION")
internal fun Message.toEntity(): MessageEntity = MessageEntity(
    messageInnerEntity = MessageInnerEntity(
        id = id,
        cid = cid,
        userId = user.id,
        text = text,
        html = html,
        syncStatus = syncStatus,
        type = type,
        replyCount = replyCount,
        deletedReplyCount = deletedReplyCount,
        createdAt = createdAt,
        createdLocallyAt = createdLocallyAt,
        updatedAt = updatedAt,
        updatedLocallyAt = updatedLocallyAt,
        deletedAt = deletedAt,
        parentId = parentId,
        command = command,
        extraData = extraData,
        reactionCounts = reactionCounts,
        reactionScores = reactionScores,
        reactionGroups = reactionGroups.mapValues { it.value.toEntity() },
        shadowed = shadowed,
        i18n = i18n,
        remoteMentionedUserIds = mentionedUsers.map(User::id),
        mentionedUsersId = mentionedUsersIds,
        mentionedHere = mentionedHere,
        mentionedChannel = mentionedChannel,
        mentionedGroups = mentionedGroups,
        mentionedRoles = mentionedRoles,
        replyToId = replyTo?.id ?: replyMessageId,
        threadParticipantsIds = threadParticipants.map(User::id),
        showInChannel = showInChannel,
        silent = silent,
        channelInfo = channelInfo?.toEntity(),
        pinned = pinned,
        pinnedAt = pinnedAt,
        pinExpires = pinExpires,
        pinnedByUserId = pinnedBy?.id,
        skipPushNotification = skipPushNotification,
        skipEnrichUrl = skipEnrichUrl,
        moderationDetails = moderationDetails?.toEntity(),
        moderation = moderation?.toEntity(),
        messageTextUpdatedAt = messageTextUpdatedAt,
        pollId = poll?.id,
        reminder = reminder?.toEntity(),
        restrictedVisibility = restrictedVisibility,
        sharedLocation = sharedLocation?.toEntity(),
        member = memberInfoToEntity(),
        mentionedChannelMembers = mentionedChannelMembers.toMemberInfoEntities(),
        deletedForMe = deletedForMe,
        markGroups = markGroups.mapValues { it.value.toEntity() },
        ownMarks = ownMarks.map(MessageMark::toEntity),
        // A message with no date is ordered by when it is stored.
        sortAt = createdLocallyAt ?: createdAt ?: Date(),
    ),
    attachments = attachments.mapIndexed { index, attachment -> attachment.toEntity(id, index) },
    latestReactions = latestReactions.map(Reaction::toEntity),
    ownReactions = ownReactions.map(Reaction::toEntity),
)

@Suppress("DEPRECATION")
internal suspend fun ReplyMessageEntity.toModel(
    getUser: suspend (userId: String) -> User,
    getPoll: suspend (pollId: String) -> Poll?,
): Message {
    val entity = this
    return this.replyMessageInnerEntity.run {
        Message(
            id = id,
            cid = cid,
            user = getUser(userId),
            text = text,
            html = html,
            attachments = entity.attachments.map { it.toModel() },
            type = type,
            replyCount = replyCount,
            deletedReplyCount = deletedReplyCount,
            createdAt = createdAt,
            createdLocallyAt = createdLocallyAt,
            updatedAt = updatedAt,
            updatedLocallyAt = updatedLocallyAt,
            deletedAt = deletedAt,
            parentId = parentId,
            command = command,
            syncStatus = syncStatus.correctedForMissingCreationDate(createdAt),
            shadowed = shadowed,
            i18n = i18n,
            latestReactions = mutableListOf(),
            ownReactions = mutableListOf(),
            mentionedUsers = remoteMentionedUserIds.map { getUser(it) },
            mentionedUsersIds = mentionedUsersId,
            mentionedHere = mentionedHere,
            mentionedChannel = mentionedChannel,
            mentionedGroups = mentionedGroups,
            mentionedRoles = mentionedRoles,
            replyTo = null,
            replyMessageId = null,
            threadParticipants = threadParticipantsIds.map { getUser(it) },
            showInChannel = showInChannel,
            silent = silent,
            extraData = extraData,
            pinned = pinned,
            pinnedAt = pinnedAt,
            pinExpires = pinExpires,
            pinnedBy = pinnedByUserId?.let { getUser(it) },
            moderationDetails = moderationDetails?.toModel(),
            messageTextUpdatedAt = messageTextUpdatedAt,
            poll = pollId?.let { getPoll(it) },
            restrictedVisibility = restrictedVisibility,
            channelInfo = channelInfo?.toModel(),
            reminder = reminder?.toModel(),
            channelRole = member?.channelRole,
            member = member?.toModel(),
            mentionedChannelMembers = mentionedChannelMembers.toMemberInfoModels(),
        )
    }
}

@Suppress("DEPRECATION")
internal fun Message.toReplyEntity(): ReplyMessageEntity =
    ReplyMessageEntity(
        replyMessageInnerEntity = ReplyMessageInnerEntity(
            id = id,
            cid = cid,
            userId = user.id,
            text = text,
            html = html,
            syncStatus = syncStatus,
            type = type,
            replyCount = replyCount,
            deletedReplyCount = deletedReplyCount,
            createdAt = createdAt,
            createdLocallyAt = createdLocallyAt,
            updatedAt = updatedAt,
            updatedLocallyAt = updatedLocallyAt,
            deletedAt = deletedAt,
            parentId = parentId,
            command = command,
            shadowed = shadowed,
            i18n = i18n,
            remoteMentionedUserIds = mentionedUsers.map(User::id),
            mentionedUsersId = mentionedUsersIds,
            mentionedHere = mentionedHere,
            mentionedChannel = mentionedChannel,
            mentionedGroups = mentionedGroups,
            mentionedRoles = mentionedRoles,
            threadParticipantsIds = threadParticipants.map(User::id),
            showInChannel = showInChannel,
            silent = silent,
            extraData = extraData,
            pinned = pinned,
            pinnedAt = pinnedAt,
            pinExpires = pinExpires,
            pinnedByUserId = pinnedBy?.id,
            channelInfo = channelInfo?.toEntity(),
            moderationDetails = moderationDetails?.toEntity(),
            messageTextUpdatedAt = messageTextUpdatedAt,
            pollId = poll?.id,
            reminder = reminder?.toEntity(),
            restrictedVisibility = restrictedVisibility,
            member = memberInfoToEntity(),
            mentionedChannelMembers = mentionedChannelMembers.toMemberInfoEntities(),
        ),
        attachments = attachments.mapIndexed { index, attachment -> attachment.toReplyEntity(id, index) },
    )

internal fun DraftMessage.toEntity(): DraftMessageEntity = DraftMessageEntity(
    id = id,
    cid = cid,
    parentId = parentId,
    attachments = attachments.mapIndexed { index, attachment -> attachment.toEntity(id, index) },
    mentionedUsersIds = mentionedUsersIds,
    silent = silent,
    showInChannel = showInChannel,
    replyMessageId = replyMessage?.id,
    text = text,
    command = command,
    args = args,
    extraData = extraData,
    createdAt = createdAt,
)

internal suspend fun DraftMessageEntity.toModel(
    getMessage: suspend (messageId: String) -> Message?,
    getUser: suspend (userId: String) -> User,
): DraftMessage = DraftMessage(
    id = id,
    cid = cid,
    parentId = parentId,
    // The ID only keys the attachment rows of the messages table: it is not part of the content.
    attachments = attachments.map { entity ->
        entity.toModel().let { it.copy(extraData = it.extraData - AttachmentEntity.EXTRA_DATA_ID_KEY) }
    },
    mentionedUsersIds = mentionedUsersIds,
    silent = silent,
    showInChannel = showInChannel,
    replyMessage = replyMessageId?.let { getMessage(it) },
    text = text,
    command = command,
    args = args,
    extraData = extraData,
    createdAt = createdAt,
    // A user that is not stored comes back as a bare User(id); leaving it out keeps its mention as an id only.
    mentionedUsers = mentionedUsersIds.map { getUser(it) }.filterNot { it == User(id = it.id) },
)

internal fun MessageReminderInfo.toEntity(): ReminderInfoEntity = ReminderInfoEntity(
    remindAt = remindAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun ReminderInfoEntity.toModel(): MessageReminderInfo = MessageReminderInfo(
    remindAt = remindAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun MemberInfo.toEntity(): MemberInfoEntity = MemberInfoEntity(
    channelRole = channelRole,
    notificationsMuted = notificationsMuted,
    extraData = extraData,
)

internal fun MemberInfoEntity.toModel(): MemberInfo = MemberInfo(
    channelRole = channelRole,
    notificationsMuted = notificationsMuted,
    extraData = extraData,
)

/**
 * Maps [Message.member] to its entity, falling back to the deprecated [Message.channelRole] when only that one is set.
 * Without the fallback a message built with the deprecated field would silently lose its role on the way to the store.
 */
@Suppress("DEPRECATION")
private fun Message.memberInfoToEntity(): MemberInfoEntity? =
    member?.toEntity() ?: channelRole?.let { MemberInfoEntity(channelRole = it) }

private fun Map<String, MemberInfoEntity>?.toMemberInfoModels(): Map<String, MemberInfo> =
    orEmpty().mapValues { (_, entity) -> entity.toModel() }

/** Null rather than an empty map, so a message without projected mentions stores nothing at all. */
private fun Map<String, MemberInfo>.toMemberInfoEntities(): Map<String, MemberInfoEntity>? =
    takeIf { it.isNotEmpty() }?.mapValues { (_, memberInfo) -> memberInfo.toEntity() }

/**
 * A message the server confirmed always carries its creation date, so a completed row without one was
 * written from a local copy and never actually delivered.
 */
private fun SyncStatus.correctedForMissingCreationDate(createdAt: Date?): SyncStatus =
    if (this == SyncStatus.COMPLETED && createdAt == null) SyncStatus.FAILED_PERMANENTLY else this
