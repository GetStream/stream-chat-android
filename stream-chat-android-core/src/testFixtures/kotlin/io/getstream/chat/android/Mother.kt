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

package io.getstream.chat.android

import io.getstream.chat.android.models.Answer
import io.getstream.chat.android.models.App
import io.getstream.chat.android.models.AppSettings
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.BannedUser
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ChannelConfig
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.CreatePollParams
import io.getstream.chat.android.models.Device
import io.getstream.chat.android.models.DeviceIdType
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.FileUploadConfig
import io.getstream.chat.android.models.Flag
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.MemberData
import io.getstream.chat.android.models.MemberInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageCollection
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageModerationAction
import io.getstream.chat.android.models.MessageModerationDetails
import io.getstream.chat.android.models.MessageReminder
import io.getstream.chat.android.models.MessageReminderInfo
import io.getstream.chat.android.models.Moderation
import io.getstream.chat.android.models.ModerationAction
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.Option
import io.getstream.chat.android.models.PendingMessage
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.PollOption
import io.getstream.chat.android.models.PushProvider
import io.getstream.chat.android.models.QueryDraftsResult
import io.getstream.chat.android.models.QueryRemindersResult
import io.getstream.chat.android.models.QueryScheduledMessagesResult
import io.getstream.chat.android.models.QueryThreadsResult
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.ReactionGroup
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.ScheduledMessageFailure
import io.getstream.chat.android.models.ScheduledMessageStatus
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.Thread
import io.getstream.chat.android.models.ThreadInfo
import io.getstream.chat.android.models.ThreadParticipant
import io.getstream.chat.android.models.TranscriptLanguage
import io.getstream.chat.android.models.UnreadChannel
import io.getstream.chat.android.models.UnreadChannelByType
import io.getstream.chat.android.models.UnreadCounts
import io.getstream.chat.android.models.UnreadThread
import io.getstream.chat.android.models.UploadedFile
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserBlock
import io.getstream.chat.android.models.UserGroup
import io.getstream.chat.android.models.UserGroupMember
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptError
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.models.VotingVisibility
import io.getstream.result.Error
import java.io.File
import java.util.Calendar
import java.util.Date
import java.util.UUID
import kotlin.random.Random

private val charPool: CharArray = (('a'..'z') + ('A'..'Z') + ('0'..'9')).toCharArray()

public fun positiveRandomInt(maxInt: Int = Int.MAX_VALUE - 1): Int =
    Random.nextInt(1, maxInt + 1)

public fun positiveRandomLong(maxLong: Long = Long.MAX_VALUE - 1): Long =
    Random.nextLong(1, maxLong + 1)

public fun randomFloat(): Float = Random.nextFloat()
public fun randomDouble(): Double = Random.nextDouble()
public fun randomInt(): Int = Random.nextInt()
public fun randomIntBetween(min: Int, max: Int): Int = Random.nextInt(min, max + 1)
public fun randomLong(): Long = Random.nextLong()
public fun randomLongBetween(min: Long, max: Long = Long.MAX_VALUE - 1): Long = Random.nextLong(min, max + 1)
public fun randomBoolean(): Boolean = Random.nextBoolean()
public fun randomString(size: Int = 20): String = buildString(capacity = size) {
    repeat(size) {
        append(charPool.random())
    }
}
public fun randomStringOrNull(): String? = randomString().takeIf { randomBoolean() }

public fun randomCID(): String = "${randomString()}:${randomString()}"
public fun randomFile(extension: String = randomString(3)): File {
    return File("${randomString()}.$extension")
}

public fun randomUploadedFile(
    file: String = randomString(),
    thumbUrl: String = randomString(),
    extraData: Map<String, Any> = randomExtraData(),
): UploadedFile = UploadedFile(
    file = file,
    thumbUrl = thumbUrl,
    extraData = extraData,
)

public fun randomMute(
    user: User = randomUser(),
    target: User = randomUser(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
    expires: Date? = randomDateOrNull(),
): Mute = Mute(
    user = user,
    target = target,
    createdAt = createdAt,
    updatedAt = updatedAt,
    expires = expires,
)

public fun randomFlag(
    user: User = randomUser(),
    targetUser: User = randomUser(),
    targetMessageId: String = randomString(),
    reviewedBy: String = randomString(),
    createdByAutomod: Boolean = randomBoolean(),
    createdAt: Date? = randomDateOrNull(),
    updatedAt: Date = randomDate(),
    reviewedAt: Date? = randomDateOrNull(),
    approvedAt: Date? = randomDateOrNull(),
    rejectedAt: Date? = randomDateOrNull(),
): Flag = Flag(
    user = user,
    targetUser = targetUser,
    targetMessageId = targetMessageId,
    reviewedBy = reviewedBy,
    createdByAutomod = createdByAutomod,
    createdAt = createdAt,
    updatedAt = updatedAt,
    reviewedAt = reviewedAt,
    approvedAt = approvedAt,
    rejectedAt = rejectedAt,
)

public fun randomBannedUser(
    user: User = randomUser(),
    bannedBy: User? = randomUser(),
    channel: Channel? = randomChannel(),
    createdAt: Date = randomDate(),
    expires: Date? = randomDateOrNull(),
    shadow: Boolean = randomBoolean(),
    reason: String? = randomString(),
): BannedUser = BannedUser(
    user = user,
    bannedBy = bannedBy,
    channel = channel,
    createdAt = createdAt,
    expires = expires,
    shadow = shadow,
    reason = reason,
)

public fun randomUserBlock(
    blockedBy: String = randomString(),
    userId: String = randomString(),
    blockedAt: Date = randomDate(),
): UserBlock = UserBlock(
    blockedBy = blockedBy,
    userId = userId,
    blockedAt = blockedAt,
)

public fun randomUser(
    id: String = randomString(),
    name: String = randomString(),
    image: String = randomString(),
    role: String = randomString(),
    invisible: Boolean = randomBoolean(),
    language: String = randomString(),
    banned: Boolean = randomBoolean(),
    devices: List<Device> = mutableListOf(),
    online: Boolean = randomBoolean(),
    createdAt: Date? = randomDateOrNull(),
    deactivatedAt: Date? = randomDateOrNull(),
    updatedAt: Date? = randomDateOrNull(),
    lastActive: Date? = randomDateOrNull(),
    totalUnreadCount: Int = positiveRandomInt(),
    unreadChannels: Int = positiveRandomInt(),
    mutes: List<Mute> = mutableListOf(),
    teams: List<String> = listOf(),
    teamRoles: Map<String, String> = emptyMap(),
    channelMutes: List<ChannelMute> = emptyList(),
    blockedUserIds: List<String> = emptyList(),
    privacySettings: PrivacySettings? = null,
    extraData: MutableMap<String, Any> = mutableMapOf(),
): User = User(
    id = id,
    role = role,
    name = name,
    image = image,
    invisible = invisible,
    language = language,
    banned = banned,
    devices = devices,
    online = online,
    createdAt = createdAt,
    deactivatedAt = deactivatedAt,
    updatedAt = updatedAt,
    lastActive = lastActive,
    totalUnreadCount = totalUnreadCount,
    unreadChannels = unreadChannels,
    mutes = mutes,
    teams = teams,
    teamsRole = teamRoles,
    channelMutes = channelMutes,
    blockedUserIds = blockedUserIds,
    privacySettings = privacySettings,
    extraData = extraData,
)

public fun randomPrivacySettings(
    typingIndicators: TypingIndicators = TypingIndicators(enabled = randomBoolean()),
    deliveryReceipts: DeliveryReceipts = DeliveryReceipts(enabled = randomBoolean()),
    readReceipts: ReadReceipts = ReadReceipts(enabled = randomBoolean()),
): PrivacySettings = PrivacySettings(
    typingIndicators = typingIndicators,
    deliveryReceipts = deliveryReceipts,
    readReceipts = readReceipts,
)

public fun randomReaction(
    messageId: String = randomString(),
    type: String = randomString(),
    score: Int = randomInt(),
    user: User? = randomUser(),
    userId: String = randomString(),
    createdAt: Date? = randomDate(),
    updatedAt: Date? = randomDate(),
    deletedAt: Date? = randomDate(),
    syncStatus: SyncStatus = randomSyncStatus(),
    extraData: MutableMap<String, Any> = mutableMapOf(),
    enforceUnique: Boolean = randomBoolean(),
    emojiCode: String? = randomString(),
): Reaction = Reaction(
    messageId = messageId,
    type = type,
    score = score,
    user = user,
    userId = userId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncStatus = syncStatus,
    extraData = extraData,
    enforceUnique = enforceUnique,
    emojiCode = emojiCode,
)

public fun randomDraftMessageOrNull(): DraftMessage? = randomDraftMessage().takeIf { randomBoolean() }
public fun randomDraftMessage(
    id: String = randomString(),
    cid: String = randomCID(),
    text: String = randomString(),
    parentId: String? = randomString(),
    attachments: List<Attachment> = listOf(),
    mentionedUsers: List<User> = listOf(),
    extraData: Map<String, Any> = mapOf(),
    silent: Boolean = randomBoolean(),
    showInChannel: Boolean = randomBoolean(),
    replyMessage: Message? = randomMessage(),
    command: String? = null,
    args: String? = null,
    createdAt: Date? = null,
    collectionRefs: List<String> = listOf(),
): DraftMessage = DraftMessage(
    id = id,
    cid = cid,
    text = text,
    parentId = parentId,
    attachments = attachments,
    mentionedUsersIds = mentionedUsers.map(User::id).toMutableList(),
    extraData = extraData,
    silent = silent,
    showInChannel = showInChannel,
    replyMessage = replyMessage,
    command = command,
    args = args,
    createdAt = createdAt,
    mentionedUsers = mentionedUsers,
    collectionRefs = collectionRefs,
)

public fun randomQueryDraftsResult(
    drafts: List<DraftMessage> = listOf(randomDraftMessage()),
    next: String? = randomString(),
): QueryDraftsResult = QueryDraftsResult(
    drafts = drafts,
    next = next,
)

public fun randomUserGroup(
    id: String = randomString(),
    name: String = randomString(),
    description: String? = randomString(),
    team: String = randomString(),
    members: List<UserGroupMember> = emptyList(),
    createdBy: String? = randomString(),
    createdAt: Date? = randomDate(),
    updatedAt: Date? = randomDate(),
): UserGroup = UserGroup(
    id = id,
    name = name,
    description = description,
    team = team,
    members = members,
    createdBy = createdBy,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

public fun randomUserGroupMember(
    groupId: String = randomString(),
    userId: String = randomString(),
    isAdmin: Boolean = randomBoolean(),
    createdAt: Date? = randomDate(),
): UserGroupMember = UserGroupMember(
    groupId = groupId,
    userId = userId,
    isAdmin = isAdmin,
    createdAt = createdAt,
)

public fun randomMessage(
    id: String = randomString(),
    cid: String = randomCID(),
    text: String = randomString(),
    html: String = randomString(),
    parentId: String? = randomString(),
    command: String? = randomString(),
    attachments: List<Attachment> = listOf(),
    mentionedUsers: List<User> = listOf(),
    replyCount: Int = randomInt(),
    deletedReplyCount: Int = randomInt(),
    reactionCounts: Map<String, Int> = mapOf(),
    reactionScores: Map<String, Int> = mapOf(),
    reactionGroups: Map<String, ReactionGroup> = mapOf(),
    syncStatus: SyncStatus = randomSyncStatus(),
    type: String = randomString(),
    latestReactions: List<Reaction> = listOf(),
    ownReactions: List<Reaction> = listOf(),
    createdAt: Date? = randomDate(),
    updatedAt: Date? = randomDate(),
    messageTextUpdatedAt: Date? = randomDate(),
    deletedAt: Date? = randomDateOrNull(),
    updatedLocallyAt: Date? = randomDate(),
    createdLocallyAt: Date? = randomDate(),
    user: User = randomUser(),
    extraData: Map<String, Any> = mapOf(),
    silent: Boolean = randomBoolean(),
    replyTo: Message? = null,
    showInChannel: Boolean = randomBoolean(),
    shadowed: Boolean = false,
    channelInfo: ChannelInfo? = randomChannelInfo(),
    replyMessageId: String? = randomString(),
    pinned: Boolean = randomBoolean(),
    pinnedAt: Date? = randomDate(),
    pinExpires: Date? = randomDate(),
    pinnedBy: User? = randomUser(),
    threadParticipants: List<User> = emptyList(),
    restrictedVisibility: List<String> = emptyList(),
    poll: Poll? = null,
    sharedLocation: Location? = randomLocation(
        cid = cid,
        messageId = id,
        userId = user.id,
    ),
    moderationDetails: MessageModerationDetails? = null,
    moderation: Moderation? = null,
    i18n: Map<String, String> = emptyMap(),
    reminder: MessageReminderInfo? = randomMessageReminderInfo(),
    channelRole: String? = null,
    member: MemberInfo? = null,
    mentionedChannelMembers: Map<String, MemberInfo> = emptyMap(),
    deletedForMe: Boolean = randomBoolean(),
    mentionedHere: Boolean = randomBoolean(),
    mentionedChannel: Boolean = randomBoolean(),
    mentionedRoles: List<String> = emptyList(),
    mentionedGroups: List<UserGroup> = emptyList(),
    markGroups: Map<String, MarkGroup> = emptyMap(),
    ownMarks: List<MessageMark> = emptyList(),
    collectionRefs: List<String> = emptyList(),
    collections: Map<String, MessageCollection> = emptyMap(),
): Message = Message(
    id = id,
    cid = cid,
    text = text,
    html = html,
    parentId = parentId,
    command = command,
    attachments = attachments,
    mentionedUsersIds = mentionedUsers.map(User::id).toMutableList(),
    mentionedUsers = mentionedUsers,
    replyCount = replyCount,
    deletedReplyCount = deletedReplyCount,
    reactionCounts = reactionCounts,
    reactionScores = reactionScores,
    reactionGroups = reactionGroups,
    syncStatus = syncStatus,
    type = type,
    latestReactions = latestReactions,
    ownReactions = ownReactions,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    updatedLocallyAt = updatedLocallyAt,
    createdLocallyAt = createdLocallyAt,
    user = user,
    extraData = extraData,
    silent = silent,
    replyTo = replyTo,
    showInChannel = showInChannel,
    shadowed = shadowed,
    channelInfo = channelInfo,
    replyMessageId = replyMessageId,
    pinned = pinned,
    pinnedAt = pinnedAt,
    pinExpires = pinExpires,
    pinnedBy = pinnedBy,
    threadParticipants = threadParticipants,
    messageTextUpdatedAt = messageTextUpdatedAt,
    restrictedVisibility = restrictedVisibility,
    poll = poll,
    sharedLocation = sharedLocation,
    moderationDetails = moderationDetails,
    moderation = moderation,
    i18n = i18n,
    reminder = reminder,
    channelRole = channelRole,
    member = member,
    mentionedChannelMembers = mentionedChannelMembers,
    deletedForMe = deletedForMe,
    mentionedHere = mentionedHere,
    mentionedChannel = mentionedChannel,
    mentionedRoles = mentionedRoles,
    mentionedGroups = mentionedGroups,
    markGroups = markGroups,
    ownMarks = ownMarks,
    collectionRefs = collectionRefs,
    collections = collections,
)

public fun randomMessageCollection(
    name: String = randomString(),
    id: String = randomString(),
    status: MessageCollection.Status = MessageCollection.Status.OK,
    createdAt: Date? = randomDate(),
    updatedAt: Date? = randomDate(),
    extraData: Map<String, Any> = mapOf(randomString() to randomString()),
): MessageCollection = MessageCollection(
    name = name,
    id = id,
    status = status,
    createdAt = createdAt,
    updatedAt = updatedAt,
    extraData = extraData,
)

public fun randomMessageMark(
    type: String = randomString(),
    messageId: String = randomString(),
    userId: String = randomString(),
    createdAt: Date = randomDate(),
    user: User? = null,
): MessageMark = MessageMark(
    type = type,
    messageId = messageId,
    userId = userId,
    createdAt = createdAt,
    user = user,
)

public fun randomPendingMessage(
    message: Message = randomMessage(),
    metadata: Map<String, String> = randomPendingMessageMetadata(),
): PendingMessage = PendingMessage(
    message = message,
    metadata = metadata,
)

public fun randomChannelMute(
    user: User? = randomUser(),
    channel: Channel? = randomChannel(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
    expires: Date? = randomDateOrNull(),
): ChannelMute = ChannelMute(
    user = user,
    channel = channel,
    createdAt = createdAt,
    updatedAt = updatedAt,
    expires = expires,
)

public fun randomChannel(
    id: String = randomString(),
    name: String = randomString(),
    type: String = randomString(),
    watcherCount: Int = randomInt(),
    filterTags: List<String> = listOf(randomString()),
    frozen: Boolean = randomBoolean(),
    createdAt: Date? = randomDate(),
    deletedAt: Date? = randomDate(),
    updatedAt: Date? = randomDate(),
    lastMessageAt: Date? = randomDateOrNull(),
    syncStatus: SyncStatus = randomSyncStatus(),
    memberCount: Int = randomInt(),
    messages: List<Message> = mutableListOf(),
    members: List<Member> = mutableListOf(),
    watchers: List<User> = mutableListOf(),
    read: List<ChannelUserRead> = mutableListOf(),
    unreadCount: Int = randomInt(),
    config: Config = Config(),
    createdBy: User = randomUser(),
    team: String = randomString(),
    hidden: Boolean? = randomBoolean(),
    hiddenMessagesBefore: Date? = randomDate(),
    truncatedAt: Date? = randomDateOrNull(),
    disabled: Boolean = randomBoolean(),
    blocked: Boolean? = randomBoolean(),
    pendingMessages: List<PendingMessage> = randomPendingMessageList(),
    ownCapabilities: Set<String> = randomChannelCapabilities(),
    extraData: Map<String, Any> = emptyMap(),
    membership: Member? = randomMember(),
    isInsideSearch: Boolean = randomBoolean(),
    draftMessage: DraftMessage? = randomDraftMessageOrNull(),
    activeLiveLocations: List<Location> = emptyList(),
    messageCount: Int? = positiveRandomInt().takeIf { randomBoolean() },
    activeMemberCount: Int? = positiveRandomInt().takeIf { randomBoolean() },
): Channel = Channel(
    id = id,
    name = name,
    type = type,
    watcherCount = watcherCount,
    filterTags = filterTags,
    frozen = frozen,
    createdAt = createdAt,
    deletedAt = deletedAt,
    updatedAt = updatedAt,
    lastMessageAt = lastMessageAt,
    syncStatus = syncStatus,
    memberCount = memberCount,
    messages = messages,
    members = members,
    watchers = watchers,
    read = read,
    config = config,
    createdBy = createdBy,
    unreadCount = unreadCount,
    team = team,
    hidden = hidden,
    hiddenMessagesBefore = hiddenMessagesBefore,
    truncatedAt = truncatedAt,
    disabled = disabled,
    blocked = blocked,
    pendingMessages = pendingMessages,
    ownCapabilities = ownCapabilities,
    extraData = extraData,
    membership = membership,
    isInsideSearch = isInsideSearch,
    draftMessage = draftMessage,
    activeLiveLocations = activeLiveLocations,
    messageCount = messageCount,
    activeMemberCount = activeMemberCount,
)

public fun randomChannelUserRead(
    user: User = randomUser(),
    lastReceivedEventDate: Date = randomDate(),
    unreadMessages: Int = positiveRandomInt(),
    lastRead: Date = randomDate(),
    lastReadMessageId: String? = randomStringOrNull(),
    lastDeliveredAt: Date? = randomDateOrNull(),
    lastDeliveredMessageId: String? = randomStringOrNull(),
    softUnread: Boolean = false,
): ChannelUserRead = ChannelUserRead(
    user = user,
    lastReceivedEventDate = lastReceivedEventDate,
    unreadMessages = unreadMessages,
    lastRead = lastRead,
    lastReadMessageId = lastReadMessageId,
    lastDeliveredAt = lastDeliveredAt,
    lastDeliveredMessageId = lastDeliveredMessageId,
    softUnread = softUnread,
)

public suspend fun suspendableRandomMessageList(
    size: Int = 10,
    creationFunction: suspend (Int) -> Message = { randomMessage() },
): List<Message> {
    val result = ArrayList<Message>(size)
    for (i in 0 until size) {
        result.add(creationFunction(i))
    }
    return result
}

public fun randomMessageList(
    size: Int = 10,
    creationFunction: (Int) -> Message = { randomMessage() },
): List<Message> = List(size, creationFunction)

public fun randomPendingMessageList(size: Int = 5): List<PendingMessage> = List(size) {
    randomPendingMessage()
}

public fun randomCommands(size: Int = 10): List<Command> = List(size) { randomCommand() }
public fun randomMembers(
    size: Int = positiveRandomInt(10),
    creationFunction: (Int) -> Member = { randomMember() },
): List<Member> = List(size, creationFunction)

public fun randomCommand(
    name: String = randomString(),
    description: String = randomString(),
    args: String = randomString(),
    set: String = randomString(),
): Command = Command(name, description, args, set)

public fun randomConfig(
    createdAt: Date? = randomDate(),
    updatedAt: Date? = randomDate(),
    name: String = randomString(),
    typingEventsEnabled: Boolean = randomBoolean(),
    readEventsEnabled: Boolean = randomBoolean(),
    deliveryEventsEnabled: Boolean = randomBoolean(),
    connectEventsEnabled: Boolean = randomBoolean(),
    searchEnabled: Boolean = randomBoolean(),
    isReactionsEnabled: Boolean = randomBoolean(),
    isRepliesEnabled: Boolean = randomBoolean(),
    muteEnabled: Boolean = randomBoolean(),
    uploadsEnabled: Boolean = randomBoolean(),
    urlEnrichmentEnabled: Boolean = randomBoolean(),
    customEventsEnabled: Boolean = randomBoolean(),
    pushNotificationsEnabled: Boolean = randomBoolean(),
    messageRetention: String = randomString(),
    maxMessageLength: Int = randomInt(),
    automod: String = randomString(),
    automodBehavior: String = randomString(),
    blocklistBehavior: String = randomString(),
    commands: List<Command> = emptyList(),
    pollsEnabled: Boolean = randomBoolean(),
    pushLevel: String? = randomString(),
    skipLastMsgUpdateForSystemMsgs: Boolean = randomBoolean(),
    sharedLocationsEnabled: Boolean = randomBoolean(),
    quotesEnabled: Boolean = randomBoolean(),
    scheduledMessagesMaxPerChannel: Int? = null,
    scheduledMessagesMaxPerUser: Int? = null,
    scheduledMessagesMaxLeadTimeSeconds: Int? = null,
    scheduledMessagesMinLeadTimeSeconds: Int? = null,
    voiceTranscription: Boolean = randomBoolean(),
    messageEditWindow: Int = 0,
    messageDeleteWindow: Int = 0,
): Config = Config(
    createdAt = createdAt,
    updatedAt = updatedAt,
    name = name,
    typingEventsEnabled = typingEventsEnabled,
    readEventsEnabled = readEventsEnabled,
    deliveryEventsEnabled = deliveryEventsEnabled,
    connectEventsEnabled = connectEventsEnabled,
    searchEnabled = searchEnabled,
    isReactionsEnabled = isReactionsEnabled,
    isThreadEnabled = isRepliesEnabled,
    muteEnabled = muteEnabled,
    uploadsEnabled = uploadsEnabled,
    urlEnrichmentEnabled = urlEnrichmentEnabled,
    customEventsEnabled = customEventsEnabled,
    pushNotificationsEnabled = pushNotificationsEnabled,
    messageRetention = messageRetention,
    maxMessageLength = maxMessageLength,
    automod = automod,
    automodBehavior = automodBehavior,
    blocklistBehavior = blocklistBehavior,
    commands = commands,
    pollsEnabled = pollsEnabled,
    pushLevel = pushLevel,
    skipLastMsgUpdateForSystemMsgs = skipLastMsgUpdateForSystemMsgs,
    sharedLocationsEnabled = sharedLocationsEnabled,
    quotesEnabled = quotesEnabled,
    scheduledMessagesMaxPerChannel = scheduledMessagesMaxPerChannel,
    scheduledMessagesMaxPerUser = scheduledMessagesMaxPerUser,
    scheduledMessagesMaxLeadTimeSeconds = scheduledMessagesMaxLeadTimeSeconds,
    scheduledMessagesMinLeadTimeSeconds = scheduledMessagesMinLeadTimeSeconds,
    voiceTranscription = voiceTranscription,
    messageEditWindow = messageEditWindow,
    messageDeleteWindow = messageDeleteWindow,
)

public fun randomChannelConfig(type: String = randomString(), config: Config = randomConfig()): ChannelConfig =
    ChannelConfig(type = type, config = config)

public fun randomSyncStatus(exclude: List<SyncStatus> = emptyList()): SyncStatus =
    (SyncStatus.entries - exclude - SyncStatus.AWAITING_ATTACHMENTS).random()

public fun randomAttachment(
    authorName: String? = randomString(),
    authorLink: String? = randomString(),
    titleLink: String? = randomString(),
    thumbUrl: String? = randomString(),
    imageUrl: String? = randomString(),
    assetUrl: String? = randomString(),
    ogUrl: String? = randomString(),
    mimeType: String? = randomString(),
    fileSize: Int = randomIntBetween(
        min = 1 * 1024 * 1024,
        max = 100 * 1024 * 1024,
    ),
    title: String? = randomString(),
    text: String? = randomString(),
    type: String? = randomString(),
    image: String? = randomString(),
    name: String? = randomString(),
    fallback: String? = randomString(),
    originalHeight: Int? = randomInt(),
    originalWidth: Int? = randomInt(),
    upload: File? = randomFile(),
    uploadState: Attachment.UploadState? = Attachment.UploadState.Success,
    extraData: Map<String, Any> = randomExtraData(),
    voiceTranscript: VoiceTranscript? = null,
): Attachment {
    return Attachment(
        authorName = authorName,
        authorLink = authorLink,
        titleLink = titleLink,
        thumbUrl = thumbUrl,
        imageUrl = imageUrl,
        assetUrl = assetUrl,
        ogUrl = ogUrl,
        mimeType = mimeType,
        fileSize = fileSize,
        title = title,
        text = text,
        type = type,
        image = image,
        name = name,
        fallback = fallback,
        originalHeight = originalHeight,
        originalWidth = originalWidth,
        upload = upload,
        uploadState = uploadState,
        extraData = extraData,
        voiceTranscript = voiceTranscript,
    )
}

public fun randomVoiceTranscript(
    status: VoiceTranscriptStatus = VoiceTranscriptStatus.COMPLETED,
    text: String? = randomString(),
    languages: List<TranscriptLanguage> = listOf(TranscriptLanguage(code = randomString())),
    error: VoiceTranscriptError? = null,
): VoiceTranscript = VoiceTranscript(status = status, text = text, languages = languages, error = error)

public fun randomMediaAttachment(): Attachment = randomAttachment(
    type = listOf(
        AttachmentType.IMAGE,
        AttachmentType.VIDEO,
        AttachmentType.AUDIO_RECORDING,
    ).random(),
    titleLink = null,
    ogUrl = null,
    uploadState = Attachment.UploadState.Success,
    extraData = mapOf("uploadId" to randomString()),
)

public fun randomMember(
    user: User = randomUser(),
    createdAt: Date? = randomDate(),
    updatedAt: Date? = randomDate(),
    isInvited: Boolean? = randomBoolean(),
    inviteAcceptedAt: Date? = randomDate(),
    inviteRejectedAt: Date? = randomDate(),
    shadowBanned: Boolean = randomBoolean(),
    banned: Boolean = false,
    channelRole: String = randomString(),
    banExpires: Date? = null,
    pinnedAt: Date? = null,
    archivedAt: Date? = null,
): Member = Member(
    user = user,
    createdAt = createdAt,
    updatedAt = updatedAt,
    isInvited = isInvited,
    inviteAcceptedAt = inviteAcceptedAt,
    inviteRejectedAt = inviteRejectedAt,
    shadowBanned = shadowBanned,
    banned = banned,
    channelRole = channelRole,
    banExpires = banExpires,
    pinnedAt = pinnedAt,
    archivedAt = archivedAt,
)

public fun randomMemberInfo(
    channelRole: String? = randomString(),
    notificationsMuted: Boolean = randomBoolean(),
    extraData: Map<String, Any> = randomExtraData(),
): MemberInfo = MemberInfo(
    channelRole = channelRole,
    notificationsMuted = notificationsMuted,
    extraData = extraData,
)

public fun randomMemberData(
    userId: String = randomString(),
    extraData: Map<String, Any> = randomExtraData(),
): MemberData = MemberData(
    userId = userId,
    extraData = extraData,
)

public fun randomChannelInfo(
    cid: String? = randomString(),
    id: String? = randomString(),
    type: String = randomString(),
    memberCount: Int = randomInt(),
    name: String? = randomString(),
): ChannelInfo = ChannelInfo(
    cid = cid,
    id = id,
    type = type,
    memberCount = memberCount,
    name = name,
)

public fun randomFiles(
    size: Int = positiveRandomInt(10),
    creationFunction: (Int) -> File = { randomFile() },
): List<File> = (1..size).map(creationFunction)

/**
 * The window generated dates are drawn from.
 *
 * The upper bound is the last instant the SDK can serialise: the ISO-8601 formatter writes a four digit year, so
 * anything past year 9999 is written as a different date, or as one that cannot be read back at all.
 *
 * The lower bound keeps generated dates in the future, which callers rely on: production code that holds on to future
 * dates only, live locations for one, drops a date that sits behind the clock, leaving a test asserting on an empty
 * result. Use `randomDateBefore(Date())` for a date in the past.
 */
private const val MIN_GENERATED_DATE_MILLIS: Long = 32_503_680_000_000L // 3000-01-01T00:00:00.000Z
private const val MAX_GENERATED_DATE_MILLIS: Long = 253_402_300_799_999L // 9999-12-31T23:59:59.999Z

public fun randomDateOrNull(): Date? = randomDate().takeIf { randomBoolean() }
public fun randomDate(): Date = Date(randomLongBetween(MIN_GENERATED_DATE_MILLIS, MAX_GENERATED_DATE_MILLIS))
public fun randomDateBefore(date: Date): Date = Date(date.time - positiveRandomInt())
public fun randomDateAfter(date: Date): Date = Date(randomLongBetween(date.time, MAX_GENERATED_DATE_MILLIS))

public fun createDate(
    year: Int = positiveRandomInt(),
    month: Int = positiveRandomInt(),
    date: Int = positiveRandomInt(),
    hourOfDay: Int = 0,
    minute: Int = 0,
    seconds: Int = 0,
): Date {
    val calendar = Calendar.getInstance()
    calendar.set(year, month, date, hourOfDay, minute, seconds)
    return calendar.time
}

public fun randomAttachmentsWithFile(
    size: Int = positiveRandomInt(10),
    createAttachment: (Int) -> Attachment = {
        Attachment(
            upload = randomFile(),
            extraData = mapOf("uploadId" to "upload_id_${UUID.randomUUID()}"),
        )
    },
): List<Attachment> = (1..size).map(createAttachment)

public fun randomValue(): Any {
    return when (Random.nextInt(0, 5)) {
        0 -> randomString()
        1 -> randomInt()
        2 -> randomLong()
        3 -> randomBoolean()
        4 -> randomDate()
        else -> randomString()
    }
}

public fun randomExtraData(maxPossibleEntries: Int = 10): Map<String, Any> {
    val size = positiveRandomInt(maxPossibleEntries)
    return (1..size).associate { randomString() to randomValue() }
}

public fun randomPendingMessageMetadata(maxPossibleEntries: Int = 5): Map<String, String> {
    val size = positiveRandomInt(maxPossibleEntries)
    return (1..size).associate { randomString() to randomString() }
}

public fun randomImageFile(): File = randomFile(extension = "jpg")

public fun randomDevice(
    token: String = randomString(),
    pushProvider: PushProvider = PushProvider.entries.random(),
    providerName: String? = randomString().takeIf { randomBoolean() },
    idType: DeviceIdType? = null,
): Device =
    Device(
        token = token,
        pushProvider = pushProvider,
        providerName = providerName,
        idType = idType,
    )

public fun randomChatNetworkError(
    serverErrorCode: Int = randomInt(),
    description: String = randomString(),
    statusCode: Int = randomInt(),
    cause: Throwable? = null,
): Error.NetworkError = Error.NetworkError(
    message = description,
    serverErrorCode = serverErrorCode,
    statusCode = statusCode,
    cause = cause,
)

public fun randomGenericError(
    description: String = randomString(),
): Error.GenericError = Error.GenericError(
    message = description,
)

public fun randomReactionGroup(
    type: String = randomString(),
    sumScore: Int = randomInt(),
    count: Int = randomInt(),
    firstReactionAt: Date = randomDate(),
    lastReactionAt: Date = randomDate(),
): ReactionGroup = ReactionGroup(
    type = type,
    sumScore = sumScore,
    count = count,
    firstReactionAt = firstReactionAt,
    lastReactionAt = lastReactionAt,
)

public fun allChannelCapabilities(): Set<String> = setOf(
    ChannelCapabilities.BAN_CHANNEL_MEMBERS,
    ChannelCapabilities.CONNECT_EVENTS,
    ChannelCapabilities.DELETE_ANY_MESSAGE,
    ChannelCapabilities.DELETE_CHANNEL,
    ChannelCapabilities.DELETE_OWN_MESSAGE,
    ChannelCapabilities.FLAG_MESSAGE,
    ChannelCapabilities.FREEZE_CHANNEL,
    ChannelCapabilities.LEAVE_CHANNEL,
    ChannelCapabilities.JOIN_CHANNEL,
    ChannelCapabilities.MUTE_CHANNEL,
    ChannelCapabilities.PIN_MESSAGE,
    ChannelCapabilities.QUOTE_MESSAGE,
    ChannelCapabilities.READ_EVENTS,
    ChannelCapabilities.MARK_READ,
    ChannelCapabilities.MARK_DELIVERED,
    ChannelCapabilities.SEARCH_MESSAGES,
    ChannelCapabilities.SEND_CUSTOM_EVENTS,
    ChannelCapabilities.SEND_LINKS,
    ChannelCapabilities.SEND_MESSAGE,
    ChannelCapabilities.SEND_REACTION,
    ChannelCapabilities.SEND_REPLY,
    ChannelCapabilities.SET_CHANNEL_COOLDOWN,
    ChannelCapabilities.UPDATE_ANY_MESSAGE,
    ChannelCapabilities.UPDATE_CHANNEL,
    ChannelCapabilities.UPDATE_CHANNEL_MEMBERS,
    ChannelCapabilities.UPDATE_OWN_MESSAGE,
    ChannelCapabilities.UPLOAD_FILE,
    ChannelCapabilities.TYPING_EVENTS,
    ChannelCapabilities.SLOW_MODE,
    ChannelCapabilities.SKIP_SLOW_MODE,
    ChannelCapabilities.JOIN_CALL,
    ChannelCapabilities.CREATE_CALL,
    ChannelCapabilities.CAST_POLL_VOTE,
    ChannelCapabilities.SEND_POLL,
)

public fun randomChannelCapabilities(
    exclude: Set<String> = emptySet(),
    include: Set<String> = emptySet(),
): Set<String> =
    allChannelCapabilities()
        .minus(exclude)
        .shuffled()
        .let { it.take(positiveRandomInt(it.size)) }
        .toSet() + include

public fun randomPollConfig(
    name: String = randomString(),
    description: String = randomString(),
    options: List<String> = listOf(randomString()),
    votingVisibility: VotingVisibility = VotingVisibility.PUBLIC,
    enforceUniqueVote: Boolean = randomBoolean(),
    maxVotesAllowed: Int? = positiveRandomInt(),
    allowUserSuggestedOptions: Boolean = randomBoolean(),
    allowAnswers: Boolean = randomBoolean(),
): CreatePollParams = CreatePollParams(
    name = name,
    description = description,
    options = options.map { PollOption(text = it) },
    votingVisibility = votingVisibility,
    enforceUniqueVote = enforceUniqueVote,
    maxVotesAllowed = maxVotesAllowed,
    allowUserSuggestedOptions = allowUserSuggestedOptions,
    allowAnswers = allowAnswers,
)

public fun randomPoll(
    id: String = randomString(),
    name: String = randomString(),
    description: String = randomString(),
    votingVisibility: VotingVisibility = VotingVisibility.PUBLIC,
    enforceUniqueVote: Boolean = randomBoolean(),
    maxVotesAllowed: Int? = positiveRandomInt(),
    voteCount: Int = positiveRandomInt(),
    voteCountsByOption: Map<String, Int> = emptyMap(),
    allowUserSuggestedOptions: Boolean = randomBoolean(),
    allowAnswers: Boolean = randomBoolean(),
    options: List<Option> = listOf(randomOption()),
    votes: List<Vote> = emptyList(),
    ownVotes: List<Vote> = emptyList(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
    closed: Boolean = randomBoolean(),
    answersCount: Int = positiveRandomInt(),
    answers: List<Answer> = emptyList(),
    createdBy: User = randomUser(),
    extraData: Map<String, Any> = randomExtraData(1),
    nameI18n: Map<String, String> = emptyMap(),
    descriptionI18n: Map<String, String> = emptyMap(),
): Poll = Poll(
    id = id,
    name = name,
    description = description,
    votingVisibility = votingVisibility,
    enforceUniqueVote = enforceUniqueVote,
    maxVotesAllowed = maxVotesAllowed,
    voteCount = voteCount,
    voteCountsByOption = voteCountsByOption,
    allowUserSuggestedOptions = allowUserSuggestedOptions,
    allowAnswers = allowAnswers,
    options = options,
    votes = votes,
    ownVotes = ownVotes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    closed = closed,
    answersCount = answersCount,
    answers = answers,
    extraData = extraData,
    createdBy = createdBy,
    nameI18n = nameI18n,
    descriptionI18n = descriptionI18n,
)

public fun randomOption(
    id: String = randomString(),
    text: String = randomString(),
    textI18n: Map<String, String> = emptyMap(),
): Option = Option(
    id = id,
    text = text,
    textI18n = textI18n,
)

public fun randomVote(
    id: String = randomString(),
    pollId: String = randomString(),
    optionId: String = randomString(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
    user: User? = randomUser(),
): Vote = Vote(
    id = id,
    pollId = pollId,
    optionId = optionId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    user = user,
)

public fun randomPollOption(
    id: String? = randomString(),
    text: String = randomString(),
    extraData: Map<String, Any> = randomExtraData(1),
): PollOption = PollOption(
    id = id,
    text = text,
    extraData = extraData,
)

public fun randomPollVote(
    id: String = randomString(),
    pollId: String = randomString(),
    user: User = randomUser(),
    optionId: String = randomString(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
): Vote = Vote(
    id = id,
    pollId = pollId,
    user = user,
    optionId = optionId,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

public fun randomPollAnswer(
    id: String = randomString(),
    pollId: String = randomString(),
    text: String = randomString(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
    user: User? = randomUser(),
    textI18n: Map<String, String> = emptyMap(),
): Answer = Answer(
    id = id,
    pollId = pollId,
    text = text,
    createdAt = createdAt,
    updatedAt = updatedAt,
    user = user,
    textI18n = textI18n,
)

public fun randomQueryThreadsResult(
    threads: List<Thread> = List(positiveRandomInt(5)) { randomThread() },
    prev: String? = randomString(),
    next: String? = randomString(),
): QueryThreadsResult = QueryThreadsResult(
    threads = threads,
    prev = prev,
    next = next,
)

public fun randomThread(
    activeParticipantCount: Int = positiveRandomInt(),
    cid: String = randomCID(),
    channel: Channel = randomChannel(),
    parentMessageId: String = randomString(),
    parentMessage: Message = randomMessage(id = parentMessageId),
    createdByUserId: String = randomString(),
    createdBy: User = randomUser(id = createdByUserId),
    participantCount: Int = positiveRandomInt(),
    threadParticipants: List<ThreadParticipant> = List(positiveRandomInt(5)) { randomThreadParticipant() },
    lastMessageAt: Date = randomDate(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
    deletedAt: Date? = randomDateOrNull(),
    title: String = randomString(),
    latestReplies: List<Message> = List(positiveRandomInt(5)) { randomMessage() },
    read: List<ChannelUserRead> = List(positiveRandomInt(5)) { randomChannelUserRead() },
    draftMessage: DraftMessage? = randomDraftMessageOrNull(),
): Thread = Thread(
    activeParticipantCount = activeParticipantCount,
    cid = cid,
    channel = channel,
    parentMessageId = parentMessageId,
    parentMessage = parentMessage,
    createdByUserId = createdByUserId,
    createdBy = createdBy,
    participantCount = participantCount,
    threadParticipants = threadParticipants,
    lastMessageAt = lastMessageAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    title = title,
    latestReplies = latestReplies,
    read = read,
    draft = draftMessage,
)

public fun randomThreadInfo(
    activeParticipantCount: Int = positiveRandomInt(),
    cid: String = randomCID(),
    parentMessageId: String = randomString(),
    parentMessage: Message = randomMessage(id = parentMessageId),
    createdByUserId: String = randomString(),
    createdBy: User = randomUser(id = createdByUserId),
    participantCount: Int = positiveRandomInt(),
    lastMessageAt: Date = randomDate(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
    deletedAt: Date? = randomDateOrNull(),
    replyCount: Int = positiveRandomInt(),
    title: String = randomString(),
    channel: Channel? = null,
    threadParticipants: List<ThreadParticipant> = emptyList(),
): ThreadInfo = ThreadInfo(
    activeParticipantCount = activeParticipantCount,
    cid = cid,
    parentMessageId = parentMessageId,
    parentMessage = parentMessage,
    createdByUserId = createdByUserId,
    createdBy = createdBy,
    participantCount = participantCount,
    lastMessageAt = lastMessageAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    replyCount = replyCount,
    title = title,
    channel = channel,
    threadParticipants = threadParticipants,
)

/**
 * Creates a random [ThreadParticipant] fixture.
 *
 * @param user The participant user.
 * @param lastThreadMessageAt Timestamp of the participant's latest thread reply, if available.
 */
public fun randomThreadParticipant(
    user: User = randomUser(),
    lastThreadMessageAt: Date? = randomDateOrNull(),
): ThreadParticipant = ThreadParticipant(
    user = user,
    lastThreadMessageAt = lastThreadMessageAt,
)

public fun randomAppSettings(
    app: App = randomApp(),
): AppSettings = AppSettings(
    app = app,
)

public fun randomApp(
    name: String = randomString(),
    fileUploadConfig: FileUploadConfig = randomFileUploadConfig(),
    imageUploadConfig: FileUploadConfig = randomFileUploadConfig(),
): App = App(
    name = name,
    fileUploadConfig = fileUploadConfig,
    imageUploadConfig = imageUploadConfig,
)

public fun randomFileUploadConfig(
    allowedFileExtensions: List<String> = listOf(randomString()),
    allowedMimeTypes: List<String> = listOf(randomString()),
    blockedFileExtensions: List<String> = listOf(randomString()),
    blockedMimeTypes: List<String> = listOf(randomString()),
    sizeLimitInBytes: Long = positiveRandomLong(),
): FileUploadConfig = FileUploadConfig(
    allowedFileExtensions = allowedFileExtensions,
    allowedMimeTypes = allowedMimeTypes,
    blockedFileExtensions = blockedFileExtensions,
    blockedMimeTypes = blockedMimeTypes,
    sizeLimitInBytes = sizeLimitInBytes,
)

public fun randomMessageModerationDetails(
    originalText: String = randomString(),
    action: MessageModerationAction = MessageModerationAction(randomString()),
    errorMsg: String = randomString(),
): MessageModerationDetails = MessageModerationDetails(
    originalText = originalText,
    action = action,
    errorMsg = errorMsg,
)

public fun randomModeration(
    action: ModerationAction = ModerationAction(randomString()),
    originalText: String = randomString(),
    textHarms: List<String> = emptyList(),
    imageHarms: List<String> = emptyList(),
    blocklistMatched: String = randomString(),
    semanticFilterMatched: String = randomString(),
    platformCircumvented: Boolean = randomBoolean(),
    blocklistsMatched: List<String> = listOf(randomString()),
): Moderation = Moderation(
    action = action,
    originalText = originalText,
    textHarms = textHarms,
    imageHarms = imageHarms,
    blocklistMatched = blocklistMatched,
    semanticFilterMatched = semanticFilterMatched,
    platformCircumvented = platformCircumvented,
    blocklistsMatched = blocklistsMatched,
)

public fun randomMessageReminder(
    remindAt: Date? = randomDate(),
    messageId: String = randomString(),
    message: Message = randomMessage(id = messageId),
    cid: String = randomCID(),
    channel: Channel = randomChannel(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
): MessageReminder = MessageReminder(
    remindAt = remindAt,
    cid = cid,
    channel = channel,
    messageId = messageId,
    message = message,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

public fun randomScheduledMessage(
    id: String = randomString(),
    cid: String = randomCID(),
    message: Message = randomMessage(id = id, cid = cid),
    scheduledAt: Date = randomDate(),
    status: ScheduledMessageStatus = ScheduledMessageStatus.Scheduled,
    failure: ScheduledMessageFailure? = null,
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
): ScheduledMessage = ScheduledMessage(
    id = id,
    cid = cid,
    channel = null,
    message = message,
    scheduledAt = scheduledAt,
    status = status,
    failure = failure,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

public fun randomQueryScheduledMessagesResult(
    scheduledMessages: List<ScheduledMessage> = List(positiveRandomInt(5)) { randomScheduledMessage() },
    next: String? = randomString(),
): QueryScheduledMessagesResult = QueryScheduledMessagesResult(
    scheduledMessages = scheduledMessages,
    next = next,
)

public fun randomQueryMessageRemindersResult(
    reminders: List<MessageReminder> = List(positiveRandomInt(5)) { randomMessageReminder() },
    next: String? = randomString(),
): QueryRemindersResult = QueryRemindersResult(
    reminders = reminders,
    next = next,
)

public fun randomMessageReminderInfo(
    remindAt: Date? = randomDateOrNull(),
    createdAt: Date = randomDate(),
    updatedAt: Date = randomDate(),
): MessageReminderInfo = MessageReminderInfo(
    remindAt = remindAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

public fun randomLocation(
    cid: String = randomCID(),
    messageId: String = randomString(),
    userId: String = randomString(),
    endAt: Date? = randomDate(),
    latitude: Double = randomDouble(),
    longitude: Double = randomDouble(),
    deviceId: String = randomString(),
): Location = Location(
    cid = cid,
    messageId = messageId,
    userId = userId,
    endAt = endAt,
    latitude = latitude,
    longitude = longitude,
    deviceId = deviceId,
)

public fun randomUnreadCounts(
    messagesCount: Int = positiveRandomInt(),
    threadsCount: Int = positiveRandomInt(),
    messagesCountByTeam: Map<String, Int> = emptyMap(),
    channels: List<UnreadChannel> = emptyList(),
    threads: List<UnreadThread> = emptyList(),
    channelsByType: List<UnreadChannelByType> = emptyList(),
): UnreadCounts = UnreadCounts(
    messagesCount = messagesCount,
    threadsCount = threadsCount,
    messagesCountByTeam = messagesCountByTeam,
    channels = channels,
    threads = threads,
    channelsByType = channelsByType,
)

public fun randomMessagesCountByTeam(
    teamId: String = randomString(),
    unreadCount: Int = randomInt(),
): Pair<String, Int> = teamId to unreadCount

public fun randomUnreadChannel(
    cid: String = randomCID(),
    messagesCount: Int = positiveRandomInt(),
    lastRead: Date = randomDate(),
): UnreadChannel = UnreadChannel(
    cid = cid,
    messagesCount = messagesCount,
    lastRead = lastRead,
)

public fun randomUnreadThread(
    parentMessageId: String = randomCID(),
    messagesCount: Int = positiveRandomInt(),
    lastRead: Date = randomDate(),
    lastReadMessageId: String = randomString(),
): UnreadThread = UnreadThread(
    parentMessageId = parentMessageId,
    messagesCount = messagesCount,
    lastRead = lastRead,
    lastReadMessageId = lastReadMessageId,
)

public fun randomUnreadChannelByType(
    channelType: String = randomString(),
    channelsCount: Int = positiveRandomInt(),
    messagesCount: Int = positiveRandomInt(),
): UnreadChannelByType = UnreadChannelByType(
    channelType = channelType,
    channelsCount = channelsCount,
    messagesCount = messagesCount,
)

public fun randomConnectionState(): ConnectionState =
    ConnectionState.values.random()

public fun randomAttachmentType(): String =
    attachmentTypes().random()

public fun attachmentTypes(): List<String> = listOf(
    AttachmentType.IMAGE,
    AttachmentType.GIPHY,
    AttachmentType.VIDEO,
    AttachmentType.AUDIO,
    AttachmentType.FILE,
    AttachmentType.AUDIO_RECORDING,
    AttachmentType.UNKNOWN,
)
