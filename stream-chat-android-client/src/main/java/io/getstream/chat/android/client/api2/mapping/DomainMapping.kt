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

package io.getstream.chat.android.client.api2.mapping

import io.getstream.chat.android.DeliveryReceipts
import io.getstream.chat.android.PrivacySettings
import io.getstream.chat.android.ReadReceipts
import io.getstream.chat.android.TypingIndicators
import io.getstream.chat.android.client.api2.model.dto.DownstreamFlagDto
import io.getstream.chat.android.client.extensions.enrichWithCid
import io.getstream.chat.android.client.extensions.internal.sortedByLastReply
import io.getstream.chat.android.client.extensions.internal.voiceTranscriptStatusOf
import io.getstream.chat.android.client.extensions.syncUnreadCountWithReads
import io.getstream.chat.android.core.internal.StreamHandsOff
import io.getstream.chat.android.models.Answer
import io.getstream.chat.android.models.App
import io.getstream.chat.android.models.AppSettings
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.BannedUser
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.ChannelTransformer
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.ChatPreferenceToggle
import io.getstream.chat.android.models.ChatPreferences
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Device
import io.getstream.chat.android.models.DeviceIdType
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.FileUploadConfig
import io.getstream.chat.android.models.Flag
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.MemberInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageCollection
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageModerationAction
import io.getstream.chat.android.models.MessageModerationDetails
import io.getstream.chat.android.models.MessageReminder
import io.getstream.chat.android.models.MessageReminderInfo
import io.getstream.chat.android.models.MessageTransformer
import io.getstream.chat.android.models.Moderation
import io.getstream.chat.android.models.ModerationAction
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.Option
import io.getstream.chat.android.models.PendingMessage
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.PollOption
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.PushProvider
import io.getstream.chat.android.models.PushSchedule
import io.getstream.chat.android.models.QueryPollAnswersResult
import io.getstream.chat.android.models.QueryPollVotesResult
import io.getstream.chat.android.models.QueryPollsResult
import io.getstream.chat.android.models.QueryRemindersResult
import io.getstream.chat.android.models.QueryScheduledMessagesResult
import io.getstream.chat.android.models.QuietHoursDay
import io.getstream.chat.android.models.QuietHoursRule
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.ReactionGroup
import io.getstream.chat.android.models.Role
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.ScheduledMessageFailure
import io.getstream.chat.android.models.ScheduledMessageStatus
import io.getstream.chat.android.models.SearchAllSectionError
import io.getstream.chat.android.models.SearchWarning
import io.getstream.chat.android.models.Thread
import io.getstream.chat.android.models.ThreadInfo
import io.getstream.chat.android.models.ThreadParticipant
import io.getstream.chat.android.models.TranscriptLanguage
import io.getstream.chat.android.models.UnreadChannel
import io.getstream.chat.android.models.UnreadChannelByType
import io.getstream.chat.android.models.UnreadCounts
import io.getstream.chat.android.models.UnreadThread
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserBlock
import io.getstream.chat.android.models.UserGroup
import io.getstream.chat.android.models.UserGroupMember
import io.getstream.chat.android.models.UserId
import io.getstream.chat.android.models.UserTransformer
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptError
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.models.VotingVisibility
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.chat.android.models.querysort.SortDirection
import io.getstream.chat.android.network.infrastructure.Serializer
import io.getstream.chat.android.network.models.Action
import io.getstream.chat.android.network.models.AppResponseFields
import io.getstream.chat.android.network.models.AttachmentTranscriptResponse
import io.getstream.chat.android.network.models.BanResponse
import io.getstream.chat.android.network.models.BlockUsersResponse
import io.getstream.chat.android.network.models.BlockedUserResponse
import io.getstream.chat.android.network.models.ChannelConfigWithInfo
import io.getstream.chat.android.network.models.ChannelMemberPartialResponse
import io.getstream.chat.android.network.models.ChannelMemberResponse
import io.getstream.chat.android.network.models.ChannelOwnCapability
import io.getstream.chat.android.network.models.ChannelPartialUpdateResponse
import io.getstream.chat.android.network.models.ChannelPushPreferencesResponse
import io.getstream.chat.android.network.models.ChannelResponse
import io.getstream.chat.android.network.models.ChannelStateResponse
import io.getstream.chat.android.network.models.ChannelStateResponseFields
import io.getstream.chat.android.network.models.ChatPreferencesResponse
import io.getstream.chat.android.network.models.DeleteChannelResponse
import io.getstream.chat.android.network.models.DeviceResponse
import io.getstream.chat.android.network.models.DraftResponse
import io.getstream.chat.android.network.models.EnrichedCollectionResponse
import io.getstream.chat.android.network.models.Field
import io.getstream.chat.android.network.models.FullUserResponse
import io.getstream.chat.android.network.models.GetApplicationResponse
import io.getstream.chat.android.network.models.GetMessageResponse
import io.getstream.chat.android.network.models.GetOGResponse
import io.getstream.chat.android.network.models.Images
import io.getstream.chat.android.network.models.MarkGroupResponse
import io.getstream.chat.android.network.models.MessageMarkResponse
import io.getstream.chat.android.network.models.MessageMarkWithUserResponse
import io.getstream.chat.android.network.models.MessageResponse
import io.getstream.chat.android.network.models.MessageWithChannelResponse
import io.getstream.chat.android.network.models.ModerationV2Response
import io.getstream.chat.android.network.models.OwnMarkResponse
import io.getstream.chat.android.network.models.OwnUserResponse
import io.getstream.chat.android.network.models.PendingMessageResponse
import io.getstream.chat.android.network.models.PollOptionResponseData
import io.getstream.chat.android.network.models.PollResponseData
import io.getstream.chat.android.network.models.PollVoteResponseData
import io.getstream.chat.android.network.models.PollVotesResponse
import io.getstream.chat.android.network.models.PrivacySettingsResponse
import io.getstream.chat.android.network.models.PushPreferencesResponse
import io.getstream.chat.android.network.models.PushScheduleResponse
import io.getstream.chat.android.network.models.QueryPollsResponse
import io.getstream.chat.android.network.models.QueryRemindersResponse
import io.getstream.chat.android.network.models.QueryScheduledMessagesResponse
import io.getstream.chat.android.network.models.QuietHoursRuleResponse
import io.getstream.chat.android.network.models.ReactionGroupResponse
import io.getstream.chat.android.network.models.ReactionResponse
import io.getstream.chat.android.network.models.ReadStateResponse
import io.getstream.chat.android.network.models.ReminderResponseData
import io.getstream.chat.android.network.models.ScheduledMessageContentResponse
import io.getstream.chat.android.network.models.ScheduledMessageFailureReason
import io.getstream.chat.android.network.models.ScheduledMessageResponse
import io.getstream.chat.android.network.models.SearchResultMessage
import io.getstream.chat.android.network.models.SharedLocationResponse
import io.getstream.chat.android.network.models.SharedLocationResponseData
import io.getstream.chat.android.network.models.SortParamRequest
import io.getstream.chat.android.network.models.ThreadResponse
import io.getstream.chat.android.network.models.ThreadStateResponse
import io.getstream.chat.android.network.models.TruncateChannelResponse
import io.getstream.chat.android.network.models.UnreadCountsChannel
import io.getstream.chat.android.network.models.UnreadCountsChannelType
import io.getstream.chat.android.network.models.UnreadCountsThread
import io.getstream.chat.android.network.models.UpdateChannelPartialResponse
import io.getstream.chat.android.network.models.UpdateChannelResponse
import io.getstream.chat.android.network.models.UserGroupResponse
import io.getstream.chat.android.network.models.UserMuteResponse
import io.getstream.chat.android.network.models.UserResponse
import io.getstream.chat.android.network.models.UserResponseCommonFields
import io.getstream.chat.android.network.models.UserResponsePrivacyFields
import io.getstream.chat.android.network.models.WrappedUnreadCountsResponse
import java.util.Date
import io.getstream.chat.android.models.ScheduledMessageFailure.ServerFailedPublishing.Reason as PublishingFailureReason
import io.getstream.chat.android.network.models.ChannelMute as ChannelMuteResponse
import io.getstream.chat.android.network.models.Command as CommandDto
import io.getstream.chat.android.network.models.FileUploadConfig as UploadConfigDto
import io.getstream.chat.android.network.models.Role as RoleDto
import io.getstream.chat.android.network.models.ScheduledMessageStatus as ScheduledMessageStatusDto
import io.getstream.chat.android.network.models.SearchAllSectionError as SearchAllSectionErrorResponse
import io.getstream.chat.android.network.models.SearchWarning as SearchWarningResponse
import io.getstream.chat.android.network.models.ThreadParticipant as ThreadParticipantDto
import io.getstream.chat.android.network.models.UserGroupMember as UserGroupMemberDto

/** `emoji_code` is sent as custom data rather than a declared field, in both directions. */
internal const val EMOJI_CODE_KEY = "emoji_code"

/** Drafts have no declared command fields, so both travel as custom data in both directions. */
internal const val DRAFT_COMMAND_KEY = "command"
internal const val DRAFT_ARGS_KEY = "args"

/** Kept in `Message.extraData` on receipt, but never sent back: the declared field carries the ids. */
internal const val MENTIONED_GROUP_IDS_KEY = "mentioned_group_ids"

/**
 * Older clients sent the user's own devices back as custom data. v1 responses leave that copy out of `custom` and v2
 * responses don't, so the user mappings drop it in both directions: it holds push tokens.
 */
internal const val USER_DEVICES_CUSTOM_KEY = "devices"

/**
 * A user-record field the backend leaves out of client-side responses. v1 still hides a custom value stored under it.
 */
internal const val REVOKE_TOKENS_ISSUED_BEFORE_KEY = "revoke_tokens_issued_before"

/**
 * Fields of the backend's user record that the generated user models leave out. v1 hides a custom value stored under
 * any field of that record, so the user hidden sets include these too.
 */
internal val USER_RECORD_ONLY_KEYS =
    setOf("ban_expires", "invisible", "last_engaged_at", "privacy_settings", REVOKE_TOKENS_ISSUED_BEFORE_KEY)

/**
 * The fields [UserResponse] declares. A v1 response leaves a custom value stored under any of these names out of
 * `custom` (its encoder skips custom keys that collide with a declared field), so the v2 mapping hides them too. Apps
 * have stored such copies by sending the whole user back as custom data, e.g. `banned`.
 */
internal val USER_HIDDEN_CUSTOM_KEYS = setOf(
    "avg_response_time",
    "banned",
    "blocked_user_ids",
    "created_at",
    "deactivated_at",
    "deleted_at",
    "id",
    "image",
    "language",
    "last_active",
    "name",
    "online",
    "role",
    "teams",
    "teams_role",
    "updated_at",
) + USER_RECORD_ONLY_KEYS

/** The [FullUserResponse] counterpart of [USER_HIDDEN_CUSTOM_KEYS]. */
internal val FULL_USER_HIDDEN_CUSTOM_KEYS = setOf(
    "avg_response_time",
    "ban_expires",
    "banned",
    "blocked_user_ids",
    "channel_mutes",
    "created_at",
    "deactivated_at",
    "deleted_at",
    "devices",
    "id",
    "image",
    "invisible",
    "language",
    "last_active",
    "latest_hidden_channels",
    "mutes",
    "name",
    "online",
    "privacy_settings",
    "role",
    "shadow_banned",
    "teams",
    "teams_role",
    "total_unread_count",
    "unread_channels",
    "unread_count",
    "unread_threads",
    "updated_at",
) + USER_RECORD_ONLY_KEYS

/** The [ChannelResponse] counterpart of [USER_HIDDEN_CUSTOM_KEYS]. */
internal val CHANNEL_HIDDEN_CUSTOM_KEYS = setOf(
    "active_member_count",
    "auto_translation_enabled",
    "auto_translation_language",
    "blocked",
    "cid",
    "config",
    "cooldown",
    "created_at",
    "created_by",
    "deleted_at",
    "disabled",
    "filter_tags",
    "fork",
    "frozen",
    "hidden",
    "hide_messages_before",
    "id",
    "last_message_at",
    "member_count",
    "members",
    "message_count",
    "mute_expires_at",
    "muted",
    "own_capabilities",
    "team",
    "truncated_at",
    "truncated_by",
    "type",
    "updated_at",
)

/** The [OwnUserResponse] counterpart of [USER_HIDDEN_CUSTOM_KEYS]. */
internal val OWN_USER_HIDDEN_CUSTOM_KEYS = setOf(
    "avg_response_time",
    "banned",
    "blocked_user_ids",
    "channel_mutes",
    "created_at",
    "deactivated_at",
    "deleted_at",
    "devices",
    "id",
    "image",
    "invisible",
    "language",
    "last_active",
    "latest_hidden_channels",
    "mutes",
    "name",
    "online",
    "privacy_settings",
    "push_preferences",
    "role",
    "teams",
    "teams_role",
    "total_unread_count",
    "total_unread_count_by_team",
    "unread_channels",
    "unread_count",
    "unread_threads",
    "updated_at",
) + USER_RECORD_ONLY_KEYS

/**
 * The [UserResponsePrivacyFields] counterpart of [USER_HIDDEN_CUSTOM_KEYS], also used for [UserResponseCommonFields],
 * whose fields are a subset.
 */
internal val EVENT_USER_HIDDEN_CUSTOM_KEYS = setOf(
    "avg_response_time",
    "banned",
    "blocked_user_ids",
    "created_at",
    "deactivated_at",
    "deleted_at",
    "id",
    "image",
    "invisible",
    "language",
    "last_active",
    "name",
    "online",
    "privacy_settings",
    "role",
    "teams",
    "teams_role",
    "updated_at",
) + USER_RECORD_ONLY_KEYS

/** The [ChannelMemberResponse] counterpart of [USER_HIDDEN_CUSTOM_KEYS]. */
internal val MEMBER_HIDDEN_CUSTOM_KEYS = setOf(
    "archived_at",
    "ban_expires",
    "ban_from_future_channels",
    "banned",
    "channel_role",
    "created_at",
    "deleted_at",
    "deleted_messages",
    "future_channel_ban_expires",
    "invite_accepted_at",
    "invite_rejected_at",
    "invited",
    "is_moderator",
    "notifications_muted",
    "pinned_at",
    "role",
    "shadow_banned",
    "status",
    "updated_at",
    "user",
    "user_id",
)

/**
 * The [MessageResponse] counterpart of [USER_HIDDEN_CUSTOM_KEYS], plus `channel`, which the search and get message
 * responses declare and v1 hides too. `collections` and `collection_refs` stay visible: apps could store their own
 * custom data under these names before the message declared them.
 */
internal val MESSAGE_HIDDEN_CUSTOM_KEYS = setOf(
    "attachments",
    "channel",
    "cid",
    "command",
    "created_at",
    "deleted_at",
    "deleted_for_me",
    "deleted_reply_count",
    "draft",
    "html",
    "i18n",
    "id",
    "image_labels",
    "latest_reactions",
    "mark_groups",
    "member",
    "mentioned_channel",
    "mentioned_channel_members",
    "mentioned_group_ids",
    "mentioned_groups",
    "mentioned_here",
    "mentioned_roles",
    "mentioned_users",
    "message_text_updated_at",
    "mml",
    "moderation",
    "own_marks",
    "own_reactions",
    "parent_id",
    "pin_expires",
    "pinned",
    "pinned_at",
    "pinned_by",
    "poll",
    "poll_id",
    "quoted_message",
    "quoted_message_id",
    "reaction_counts",
    "reaction_groups",
    "reaction_scores",
    "reminder",
    "reply_count",
    "restricted_visibility",
    "shadowed",
    "shared_location",
    "show_in_channel",
    "silent",
    "text",
    "thread_participants",
    "type",
    "updated_at",
    "user",
)

/** V1 moderation is injected into the message custom data, not declared on the payload. */
internal const val MODERATION_DETAILS_KEY = "moderation_details"

@Suppress("TooManyFunctions", "LargeClass")
internal class DomainMapping(
    val currentUserIdProvider: () -> UserId?,
    private val channelTransformer: ChannelTransformer,
    private val messageTransformer: MessageTransformer,
    private val userTransformer: UserTransformer,
    private val hidesStoredDeclaredCustom: Boolean = false,
) {

    /**
     * Transforms [GetApplicationResponse] to [AppSettings].
     */
    internal fun GetApplicationResponse.toDomain(): AppSettings = AppSettings(app.toDomain())

    private fun AppResponseFields.toDomain(): App = App(
        name = name,
        fileUploadConfig = fileUploadConfig.toDomain(),
        imageUploadConfig = imageUploadConfig.toDomain(),
    )

    private fun UploadConfigDto.toDomain(): FileUploadConfig = FileUploadConfig(
        allowedFileExtensions = allowedFileExtensions,
        allowedMimeTypes = allowedMimeTypes,
        blockedFileExtensions = blockedFileExtensions,
        blockedMimeTypes = blockedMimeTypes,
        sizeLimitInBytes = sizeLimit.toLong().takeUnless { it <= 0 } ?: AppSettings.DEFAULT_SIZE_LIMIT_IN_BYTES,
    )

    /**
     * Transforms [ChannelResponse] into [Channel]. Channel-level wire fields only: the type carries
     * no `messages`, `watchers`, `read`, `pinned_messages`, `membership` or `active_live_locations`,
     * so those stay empty. `name` and `image` are custom data on the wire.
     */
    internal fun ChannelResponse.toDomain(): Channel =
        Channel(
            id = id,
            type = type,
            name = custom["name"] as? String ?: "",
            image = custom["image"] as? String ?: "",
            filterTags = filterTags.orEmpty(),
            frozen = frozen,
            createdAt = createdAt,
            deletedAt = deletedAt,
            updatedAt = updatedAt,
            memberCount = memberCount ?: 0,
            members = members.orEmpty().map { it.toDomain() },
            hidden = hidden,
            hiddenMessagesBefore = hideMessagesBefore,
            truncatedAt = truncatedAt,
            disabled = disabled,
            blocked = blocked,
            config = config?.toDomain() ?: Config(),
            createdBy = createdBy?.toDomain() ?: User(),
            team = team.orEmpty(),
            cooldown = cooldown ?: 0,
            ownCapabilities = ownCapabilities.orEmpty().mapTo(mutableSetOf(), ChannelOwnCapability::value),
            messageCount = messageCount,
            activeMemberCount = activeMemberCount,
            lastMessageAt = lastMessageAt,
            truncatedBy = truncatedBy?.toDomain(),
            autoTranslationEnabled = autoTranslationEnabled ?: false,
            autoTranslationLanguages = autoTranslationLanguage.toTranslationLanguages(),
            extraData = custom.withDeclaredHidingStored(
                CHANNEL_HIDDEN_CUSTOM_KEYS,
                "auto_translation_enabled" to autoTranslationEnabled,
                "auto_translation_language" to autoTranslationLanguage,
                "blocked" to blocked,
                "disabled" to disabled,
                "hidden" to hidden,
                "hide_messages_before" to hideMessagesBefore,
                "mute_expires_at" to muteExpiresAt,
                "muted" to muted,
                "truncated_at" to truncatedAt,
                "truncated_by" to truncatedBy,
            ).mapNotNull { (key, value) -> value?.let { key to it } }
                .toMap()
                .minus(listOf("name", "image"))
                .toMutableMap(),
        ).syncUnreadCountWithReads(currentUserIdProvider())
            .let(channelTransformer::transform)

    /**
     * Transforms [ChannelPartialUpdateResponse] into a [Channel] holding only the fields it carries. Like for a full
     * channel, `name` and `image` come from the custom data, `disabled` is also kept in [Channel.extraData] and the
     * channel transformer is applied, so the fields it carries replace local values that were transformed too.
     */
    internal fun ChannelPartialUpdateResponse.toDomain(): Channel =
        Channel(
            id = id,
            type = type,
            name = custom["name"] as? String ?: "",
            image = custom["image"] as? String ?: "",
            frozen = frozen,
            disabled = disabled,
            createdAt = createdAt,
            updatedAt = updatedAt,
            lastMessageAt = lastMessageAt,
            team = team.orEmpty(),
            extraData = custom.withDeclared("disabled" to disabled)
                .mapNotNull { (key, value) -> value?.let { key to it } }
                .toMap()
                .minus(listOf("name", "image"))
                .toMutableMap(),
        ).let(channelTransformer::transform)

    internal fun ChannelResponse.toChannelInfo(): ChannelInfo =
        ChannelInfo(
            cid = cid,
            id = id,
            memberCount = memberCount ?: 0,
            name = custom["name"] as? String,
            type = type,
            image = custom["image"] as? String,
        )

    /**
     * Transforms [UpdateChannelResponse] into [Channel], or null when it carries no channel. The members come from the
     * top level: the backend empties the ones nested in the channel.
     */
    internal fun UpdateChannelResponse.toDomain(): Channel? =
        channel?.toDomain()?.copy(members = members.map { it.toDomain() })

    /**
     * Transforms [UpdateChannelPartialResponse] into [Channel], or null when it carries no channel. The members come
     * from the top level: the backend empties the ones nested in the channel.
     */
    internal fun UpdateChannelPartialResponse.toDomain(): Channel? =
        channel?.toDomain()?.copy(members = members.map { it.toDomain() })

    /**
     * Transforms [TruncateChannelResponse] into [Channel], or null when it carries no channel.
     */
    internal fun TruncateChannelResponse.toDomain(): Channel? = channel?.toDomain()

    /**
     * Transforms [DeleteChannelResponse] into [Channel], or null when it carries no channel.
     */
    internal fun DeleteChannelResponse.toDomain(): Channel? = channel?.toDomain()

    internal fun DraftResponse.toDomain(fallbackChannelInfo: ChannelInfo? = null): DraftMessage =
        DraftMessage(
            attachments = message.attachments?.map { it.toDomain() }.orEmpty(),
            cid = channelCid,
            id = message.id,
            parentId = parentMessage?.id ?: parentId,
            replyMessage = quotedMessage?.toDomain(fallbackChannelInfo),
            showInChannel = message.showInChannel ?: false,
            mentionedUsersIds = message.mentionedUsers?.map { it.id }.orEmpty(),
            mentionedUsers = message.mentionedUsers?.map { it.toDomain() }.orEmpty(),
            silent = message.silent ?: false,
            text = message.text,
            collectionRefs = message.collectionRefs.orEmpty(),
            command = message.custom[DRAFT_COMMAND_KEY] as? String,
            args = message.custom[DRAFT_ARGS_KEY] as? String,
            createdAt = createdAt,
            extraData = message.custom
                .filterKeys { it != DRAFT_COMMAND_KEY && it != DRAFT_ARGS_KEY }
                .mapNotNull { (key, value) -> value?.let { key to it } }
                .toMap(),
        )

    /**
     * Transforms the generated [PendingMessageResponse] into a [PendingMessage], or null when it carries no message.
     * The metadata is server-side only (never sent to client-side callers), so it stays empty.
     */
    internal fun PendingMessageResponse.toDomain(cid: String, fallbackChannelInfo: ChannelInfo?): PendingMessage? =
        message?.let {
            PendingMessage(message = it.toDomain(fallbackChannelInfo).enrichWithCid(cid), metadata = emptyMap())
        }

    /**
     * The [ChannelStateResponseFields] of a single channel query: the same state without the request duration.
     */
    internal fun ChannelStateResponse.toStateFields(): ChannelStateResponseFields = ChannelStateResponseFields(
        members = members,
        messages = messages,
        pinnedMessages = pinnedMessages,
        threads = threads,
        hidden = hidden,
        hideMessagesBefore = hideMessagesBefore,
        watcherCount = watcherCount,
        activeLiveLocations = activeLiveLocations,
        pendingMessages = pendingMessages,
        read = read,
        scheduledMessages = scheduledMessages,
        watchers = watchers,
        channel = channel,
        draft = draft,
        membership = membership,
        pushPreferences = pushPreferences,
    )

    /**
     * Maps the reactions of one message, dropping any that the response attributes to another message.
     */
    @StreamHandsOff(
        reason = "Backend response is including wrong reactions for the message, so we need to filter them manually.",
    )
    private fun List<ReactionResponse>.toReactions(messageId: String): List<Reaction> =
        filter { it.messageId == messageId }
            .map { it.toDomain() }

    internal fun MessageResponse.toDomain(fallbackChannelInfo: ChannelInfo? = null): Message =
        Message(
            attachments = attachments.map { it.toDomain() },
            channelInfo = fallbackChannelInfo,
            cid = cid,
            command = command,
            createdAt = createdAt,
            deletedAt = deletedAt,
            html = html,
            i18n = i18n.orEmpty(),
            id = id,
            latestReactions = latestReactions.toReactions(messageId = id),
            mentionedUsers = mentionedUsers.map { it.toDomain() },
            mentionedHere = mentionedHere,
            mentionedChannel = mentionedChannel,
            mentionedGroups = mentionedGroups.orEmpty().map { it.toDomain() },
            mentionedRoles = mentionedRoles.orEmpty(),
            ownReactions = ownReactions.toReactions(messageId = id),
            parentId = parentId,
            pinExpires = pinExpires,
            pinned = pinned,
            pinnedAt = pinnedAt,
            pinnedBy = pinnedBy?.toDomain(),
            reactionCounts = reactionCounts.toMutableMap(),
            reactionScores = reactionScores.toMutableMap(),
            reactionGroups = reactionGroups.orEmpty().mapValues { it.value.toDomain(it.key) },
            replyCount = replyCount,
            deletedReplyCount = deletedReplyCount,
            replyMessageId = quotedMessageId,
            replyTo = quotedMessage?.toDomain(fallbackChannelInfo),
            shadowed = shadowed,
            showInChannel = showInChannel ?: false,
            silent = silent,
            text = text,
            threadParticipants = threadParticipants.orEmpty().map { it.toDomain() },
            type = type,
            updatedAt = lastUpdateTime(),
            user = user.toDomain(),
            moderationDetails = moderationDetailsFromCustom(),
            moderation = moderation?.toDomain(),
            messageTextUpdatedAt = messageTextUpdatedAt,
            poll = poll?.toDomain(),
            restrictedVisibility = restrictedVisibility,
            reminder = reminder?.toReminderInfoDomain(),
            sharedLocation = sharedLocation?.toDomain(),
            channelRole = member?.channelRole,
            member = member?.toDomain(),
            // Moshi writes a JSON null into the map despite the non-null value type, so a null
            // entry would throw rather than be skipped.
            mentionedChannelMembers = mentionedChannelMembers.orEmpty()
                .mapNotNull { (userId, memberInfo) -> memberInfo?.let { userId to it.toDomain() } }
                .toMap(),
            deletedForMe = deletedForMe ?: false,
            markGroups = markGroups.orEmpty().mapValues { (type, group) -> group.toDomain(type, messageId = id) },
            ownMarks = ownMarks.orEmpty().map { it.toDomain(messageId = id) },
            collectionRefs = collectionRefs.orEmpty(),
            collections = collections.orEmpty().toMessageCollections(),
            extraData = messageExtraData(),
        ).let(messageTransformer::transform)

    /**
     * Transforms the generated [SearchResultMessage] into a domain [Message], with the channel info of the channel
     * the result carries, its members included.
     */
    internal fun SearchResultMessage.toDomain(): Message = toMessageResponse().toDomain(
        channel?.let { channel ->
            channel.toChannelInfo().copy(members = channel.members.orEmpty().map { it.toDomain() })
        },
    )

    /**
     * The [MessageResponse] this search result extends: every field but the channel, so the result maps through the
     * same message mapper.
     */
    internal fun SearchResultMessage.toMessageResponse(): MessageResponse = MessageResponse(
        cid = cid,
        createdAt = createdAt,
        deletedReplyCount = deletedReplyCount,
        html = html,
        id = id,
        mentionedChannel = mentionedChannel,
        mentionedHere = mentionedHere,
        pinned = pinned,
        replyCount = replyCount,
        shadowed = shadowed,
        silent = silent,
        text = text,
        type = type,
        updatedAt = updatedAt,
        attachments = attachments,
        latestReactions = latestReactions,
        mentionedUsers = mentionedUsers,
        ownReactions = ownReactions,
        restrictedVisibility = restrictedVisibility,
        custom = custom,
        reactionCounts = reactionCounts,
        reactionScores = reactionScores,
        user = user,
        command = command,
        deletedAt = deletedAt,
        deletedForMe = deletedForMe,
        messageTextUpdatedAt = messageTextUpdatedAt,
        mml = mml,
        parentId = parentId,
        pinExpires = pinExpires,
        pinnedAt = pinnedAt,
        pollId = pollId,
        quotedMessageId = quotedMessageId,
        showInChannel = showInChannel,
        mentionedGroupIds = mentionedGroupIds,
        mentionedGroups = mentionedGroups,
        mentionedRoles = mentionedRoles,
        threadParticipants = threadParticipants,
        draft = draft,
        i18n = i18n,
        imageLabels = imageLabels,
        member = member,
        mentionedChannelMembers = mentionedChannelMembers,
        moderation = moderation,
        pinnedBy = pinnedBy,
        poll = poll,
        quotedMessage = quotedMessage,
        reactionGroups = reactionGroups,
        reminder = reminder,
        sharedLocation = sharedLocation,
        ownMarks = ownMarks,
        markGroups = markGroups,
        collectionRefs = collectionRefs,
        collections = collections,
    )

    /**
     * Transforms the generated [GetMessageResponse] into a [PendingMessage]. Its metadata stays empty: the backend
     * only sends it to server-side callers.
     */
    internal fun GetMessageResponse.toPendingMessage(): PendingMessage =
        PendingMessage(message = message.toDomain(), metadata = emptyMap())

    /**
     * Transforms the generated [MessageWithChannelResponse] into a domain [Message], with the channel info of the
     * channel it carries.
     */
    internal fun MessageWithChannelResponse.toDomain(): Message = toMessageResponse().toDomain(channel.toChannelInfo())

    /**
     * The [MessageResponse] this response extends: every field but the channel, so it maps through the same message
     * mapper.
     */
    internal fun MessageWithChannelResponse.toMessageResponse(): MessageResponse = MessageResponse(
        cid = cid,
        createdAt = createdAt,
        deletedReplyCount = deletedReplyCount,
        html = html,
        id = id,
        mentionedChannel = mentionedChannel,
        mentionedHere = mentionedHere,
        pinned = pinned,
        replyCount = replyCount,
        shadowed = shadowed,
        silent = silent,
        text = text,
        type = type,
        updatedAt = updatedAt,
        attachments = attachments,
        latestReactions = latestReactions,
        mentionedUsers = mentionedUsers,
        ownReactions = ownReactions,
        restrictedVisibility = restrictedVisibility,
        custom = custom,
        reactionCounts = reactionCounts,
        reactionScores = reactionScores,
        user = user,
        command = command,
        deletedAt = deletedAt,
        deletedForMe = deletedForMe,
        messageTextUpdatedAt = messageTextUpdatedAt,
        mml = mml,
        parentId = parentId,
        pinExpires = pinExpires,
        pinnedAt = pinnedAt,
        pollId = pollId,
        quotedMessageId = quotedMessageId,
        showInChannel = showInChannel,
        mentionedGroupIds = mentionedGroupIds,
        mentionedGroups = mentionedGroups,
        mentionedRoles = mentionedRoles,
        threadParticipants = threadParticipants,
        draft = draft,
        i18n = i18n,
        imageLabels = imageLabels,
        member = member,
        mentionedChannelMembers = mentionedChannelMembers,
        moderation = moderation,
        pinnedBy = pinnedBy,
        poll = poll,
        quotedMessage = quotedMessage,
        reactionGroups = reactionGroups,
        reminder = reminder,
        sharedLocation = sharedLocation,
        ownMarks = ownMarks,
        markGroups = markGroups,
        collectionRefs = collectionRefs,
        collections = collections,
    )

    // V1 moderation is injected into the message custom data by the auto-mod bounce path rather than
    // declared on the payload, so it has to be read back out of `custom`.
    private fun MessageResponse.moderationDetailsFromCustom(): MessageModerationDetails? =
        messageModerationDetails(custom)

    /** The [Message.moderationDetails] a v2 message carries in its [custom] data. */
    internal fun messageModerationDetails(custom: Map<String, Any?>): MessageModerationDetails? {
        val raw = custom[MODERATION_DETAILS_KEY] as? Map<*, *> ?: return null
        return MessageModerationDetails(
            originalText = raw["original_text"] as? String ?: "",
            action = MessageModerationAction.fromRawValue(raw["action"] as? String ?: ""),
            errorMsg = raw["error_msg"] as? String ?: "",
        )
    }

    private fun MessageResponse.messageExtraData(): MutableMap<String, Any> =
        messageExtraData(custom, draft, imageLabels, mentionedGroupIds, mml, pollId, restrictedVisibility)

    /** The [Message.extraData] of a v2 message: its [custom] data with the declared fields v1 also kept there. */
    @Suppress("LongParameterList")
    internal fun messageExtraData(
        custom: Map<String, Any?>,
        draft: DraftResponse?,
        imageLabels: Map<String, List<String>>?,
        mentionedGroupIds: List<String>?,
        mml: String?,
        pollId: String?,
        restrictedVisibility: List<String>,
    ): MutableMap<String, Any> =
        custom.withDeclaredHidingStored(
            MESSAGE_HIDDEN_CUSTOM_KEYS,
            "draft" to draft,
            "image_labels" to imageLabels,
            MENTIONED_GROUP_IDS_KEY to mentionedGroupIds,
            "mml" to mml,
            "poll_id" to pollId,
            "restricted_visibility" to restrictedVisibility,
        ).mapNotNull { (key, value) -> value?.let { key to it } }
            .toMap()
            .minus(MODERATION_DETAILS_KEY)
            .toMutableMap()

    /** Maps the collections of a message by reference, without the null entries Moshi can leave in the map. */
    internal fun Map<String, EnrichedCollectionResponse?>.toMessageCollections(): Map<String, MessageCollection> =
        mapNotNull { (ref, collection) -> collection?.let { ref to it.toDomain() } }.toMap()

    private fun EnrichedCollectionResponse.toDomain(): MessageCollection = MessageCollection(
        name = name,
        id = id,
        status = MessageCollection.Status(status.value),
        createdAt = createdAt,
        updatedAt = updatedAt,
        extraData = custom.orEmpty().mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
    )

    private fun MessageResponse.lastUpdateTime(): Date = listOfNotNull(
        updatedAt,
        poll?.updatedAt,
    ).maxBy { it.time }

    internal fun ReminderResponseData.toReminderInfoDomain(): MessageReminderInfo = MessageReminderInfo(
        remindAt = remindAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    internal fun SharedLocationResponseData.toDomain(): Location =
        Location(
            cid = channelCid,
            messageId = messageId,
            userId = userId,
            latitude = latitude,
            longitude = longitude,
            deviceId = createdByDeviceId,
            endAt = endAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    /**
     * Transforms the own-user payload the connection and mute-notification events carry. It is the same
     * domain [User] as any other user, with the own-user-only counters and mutes filled in.
     */
    internal fun OwnUserResponse.toDomain(): User =
        User(
            id = id,
            name = name ?: "",
            image = image ?: "",
            role = role,
            invisible = invisible,
            privacySettings = privacySettings?.toDomain(),
            language = language,
            banned = banned,
            devices = devices.map { it.toDomain() },
            online = online,
            createdAt = createdAt,
            deactivatedAt = deactivatedAt,
            updatedAt = updatedAt,
            lastActive = lastActive,
            totalUnreadCount = totalUnreadCount,
            unreadChannels = unreadChannels,
            unreadThreads = unreadThreads,
            mutes = mutes.map { it.toDomain() },
            teams = teams,
            teamsRole = teamsRole.orEmpty(),
            channelMutes = channelMutes.map { it.toDomain() },
            blockedUserIds = blockedUserIds,
            avgResponseTime = avgResponseTime?.toLong(),
            pushPreference = pushPreferences?.toDomain(),
            extraData = custom.minus(USER_DEVICES_CUSTOM_KEY).withDeclaredHidingStored(
                OWN_USER_HIDDEN_CUSTOM_KEYS,
                "deleted_at" to deletedAt,
                "latest_hidden_channels" to latestHiddenChannels,
                "total_unread_count_by_team" to totalUnreadCountByTeam,
            ).mapNotNull { (key, value) -> value?.let { key to it } }.toMap().toMutableMap(),
        ).let(userTransformer::transform)

    /** Transforms the user shape most user events carry: common fields only, no own-user state. */
    internal fun UserResponseCommonFields.toDomain(): User = toUser().let(userTransformer::transform)

    /** Transforms the user shape `user.updated` carries: the common fields plus privacy state. */
    internal fun UserResponsePrivacyFields.toDomain(): User =
        UserResponseCommonFields(
            banned = banned,
            createdAt = createdAt,
            id = id,
            language = language,
            online = online,
            role = role,
            updatedAt = updatedAt,
            blockedUserIds = blockedUserIds,
            teams = teams,
            custom = custom,
            avgResponseTime = avgResponseTime,
            deactivatedAt = deactivatedAt,
            deletedAt = deletedAt,
            image = image,
            lastActive = lastActive,
            name = name,
            teamsRole = teamsRole,
        ).toUser()
            .copy(invisible = invisible, privacySettings = privacySettings?.toDomain())
            .let(userTransformer::transform)

    private fun UserResponseCommonFields.toUser(): User = User(
        id = id,
        name = name.orEmpty(),
        image = image.orEmpty(),
        role = role,
        language = language,
        banned = banned,
        online = online,
        createdAt = createdAt,
        deactivatedAt = deactivatedAt,
        updatedAt = updatedAt,
        lastActive = lastActive,
        teams = teams,
        teamsRole = teamsRole.orEmpty(),
        blockedUserIds = blockedUserIds,
        avgResponseTime = avgResponseTime?.toLong(),
        extraData = userExtraData(custom, EVENT_USER_HIDDEN_CUSTOM_KEYS, deletedAt),
    )

    /**
     * The [User.extraData] of a v2 user: its [custom] data with the declared fields v1 also kept there.
     * [hiddenKeys] are the declared fields of that kind of user, whose stored values the custom data hides.
     */
    internal fun userExtraData(
        custom: Map<String, Any?>,
        hiddenKeys: Set<String>,
        deletedAt: Date?,
    ): Map<String, Any> = custom.minus(USER_DEVICES_CUSTOM_KEY).withDeclaredHidingStored(
        hiddenKeys,
        "deleted_at" to deletedAt,
    ).mapNotNull { (key, value) -> value?.let { key to it } }.toMap().toMutableMap()

    /**
     * Transforms [FullUserResponse] to [User].
     */
    internal fun FullUserResponse.toDomain(): User =
        User(
            id = id,
            name = name.orEmpty(),
            image = image.orEmpty(),
            role = role,
            invisible = invisible,
            privacySettings = privacySettings?.toDomain(),
            language = language,
            banned = banned,
            devices = devices.map { it.toDomain() },
            online = online,
            createdAt = createdAt,
            deactivatedAt = deactivatedAt,
            updatedAt = updatedAt,
            lastActive = lastActive,
            totalUnreadCount = totalUnreadCount,
            unreadChannels = unreadChannels,
            unreadThreads = unreadThreads,
            mutes = mutes.map { it.toDomain() },
            teams = teams,
            teamsRole = teamsRole.orEmpty(),
            channelMutes = channelMutes.map { it.toDomain() },
            blockedUserIds = blockedUserIds,
            avgResponseTime = avgResponseTime?.toLong(),
            extraData = custom.minus(USER_DEVICES_CUSTOM_KEY).withDeclaredHidingStored(
                FULL_USER_HIDDEN_CUSTOM_KEYS,
                "ban_expires" to banExpires,
                "deleted_at" to deletedAt,
                "shadow_banned" to shadowBanned,
            ).mapNotNull { (key, value) -> value?.let { key to it } }.toMap().toMutableMap(),
        ).let(userTransformer::transform)

    /**
     * Transforms [UserMuteResponse] to [Mute].
     */
    internal fun UserMuteResponse.toDomain(): Mute =
        Mute(
            user = user?.toDomain(),
            target = target?.toDomain(),
            createdAt = createdAt,
            updatedAt = updatedAt,
            expires = expires,
        )

    /**
     * Transforms [ChannelMuteResponse] to [ChannelMute].
     */
    internal fun ChannelMuteResponse.toDomain(): ChannelMute =
        ChannelMute(
            user = user?.toDomain(),
            channel = channel?.toDomain(),
            createdAt = createdAt,
            updatedAt = updatedAt,
            expires = expires,
        )

    /**
     * Transforms [ReactionResponse] into [Reaction].
     *
     * `emoji_code` is custom data on the backend rather than a declared field, so it arrives inside
     * [ReactionResponse.custom] and is promoted here, staying out of [Reaction.extraData].
     */
    internal fun ReactionResponse.toDomain(): Reaction = Reaction(
        createdAt = createdAt,
        messageId = messageId,
        score = score,
        type = type,
        updatedAt = updatedAt,
        user = user.toDomain(),
        userId = userId,
        emojiCode = reactionEmojiCode(custom),
        extraData = reactionExtraData(custom),
    )

    /** The [Reaction.emojiCode] a v2 reaction carries in its [custom] data. */
    internal fun reactionEmojiCode(custom: Map<String, Any?>): String? = custom[EMOJI_CODE_KEY] as? String

    /** The [Reaction.extraData] of a v2 reaction: its [custom] data without the emoji code. */
    internal fun reactionExtraData(custom: Map<String, Any?>): Map<String, Any> = custom
        .filterKeys { it != EMOJI_CODE_KEY }
        .mapNotNull { (key, value) -> value?.let { key to it } }
        .toMap()

    /**
     * Transforms [MarkGroupResponse] to the [MarkGroup] of the marks of [type] on the message with [messageId].
     */
    private fun MarkGroupResponse.toDomain(type: String, messageId: String): MarkGroup = MarkGroup(
        count = count,
        latestBy = latestBy.map { marker ->
            MessageMark(type = type, messageId = messageId, userId = marker.userId, createdAt = marker.createdAt)
        },
    )

    /**
     * Transforms [OwnMarkResponse] to the current user's [MessageMark] on the message with [messageId].
     */
    private fun OwnMarkResponse.toDomain(messageId: String): MessageMark = MessageMark(
        type = type,
        messageId = messageId,
        userId = currentUserIdProvider().orEmpty(),
        createdAt = createdAt,
    )

    /**
     * Transforms [MessageMarkResponse] to [MessageMark].
     */
    internal fun MessageMarkResponse.toDomain(): MessageMark = MessageMark(
        type = type,
        messageId = messageId,
        userId = userId,
        createdAt = createdAt,
    )

    /**
     * Transforms [MessageMarkWithUserResponse] to [MessageMark].
     */
    internal fun MessageMarkWithUserResponse.toDomain(): MessageMark = MessageMark(
        type = type,
        messageId = messageId,
        userId = userId,
        createdAt = createdAt,
        user = user.toDomain(),
    )

    /**
     * Transforms [ReactionGroupResponse] to [ReactionGroup].
     */
    internal fun ReactionGroupResponse.toDomain(type: String): ReactionGroup =
        ReactionGroup(
            type = type,
            count = count,
            sumScore = sumScores,
            firstReactionAt = firstReactionAt,
            lastReactionAt = lastReactionAt,
        )

    internal fun ChannelMemberResponse.toDomain(): Member =
        Member(
            user = user?.toDomain() ?: userTransformer.transform(User(id = userId)),
            createdAt = createdAt,
            updatedAt = updatedAt,
            isInvited = invited,
            inviteAcceptedAt = inviteAcceptedAt,
            inviteRejectedAt = inviteRejectedAt,
            shadowBanned = shadowBanned,
            banned = banned,
            channelRole = channelRole,
            notificationsMuted = notificationsMuted,
            status = status,
            banExpires = banExpires,
            pinnedAt = pinnedAt,
            archivedAt = archivedAt,
            deletedAt = deletedAt,
            extraData = custom.hoistingNestedMemberCustom().withDeclaredHidingStored(
                MEMBER_HIDDEN_CUSTOM_KEYS,
                "deleted_at" to deletedAt,
                "deleted_messages" to deletedMessages,
                "is_moderator" to isModerator,
                "role" to role,
                "user_id" to userId,
            ).mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
        )

    internal fun UserResponse.toDomain(): User =
        User(
            id = id,
            role = role,
            name = name.orEmpty(),
            image = image.orEmpty(),
            language = language,
            banned = banned,
            online = online,
            createdAt = createdAt,
            updatedAt = updatedAt,
            lastActive = lastActive,
            deactivatedAt = deactivatedAt,
            teams = teams,
            teamsRole = teamsRole.orEmpty(),
            blockedUserIds = blockedUserIds,
            avgResponseTime = avgResponseTime?.toLong(),
            extraData = userExtraData(custom, USER_HIDDEN_CUSTOM_KEYS, deletedAt),
        ).let(userTransformer::transform)

    /**
     * The v1 adapters also keep some declared fields in `custom`, so the domain has always carried them in `extraData`,
     * in their wire shape. v2 sends them as typed fields: each present one is added here where `custom` lacks it, so
     * both lanes map to the same domain object. v2 can also return a custom value stored under a declared name; see
     * [withDeclaredHidingStored].
     */
    private fun Map<String, Any?>.withDeclared(vararg fields: Pair<String, Any?>): Map<String, Any?> {
        val missing = fields.filter { (key, value) -> key !in this && value.isPresent() }
        if (missing.isEmpty()) return this
        return this + missing.map { (key, value) -> key to wireValueAdapter.toJsonValue(value).withDoubles() }
    }

    /**
     * [withDeclared] for users, channels, members and messages, whose declared fields apps have long sent back as
     * custom data. A v1 response leaves out a custom value stored under a declared name, while v2 returns it under
     * `custom`: with [hidesStoredDeclaredCustom] set, the [hidden] names give way to the fields, present or not, as on
     * v1. The v1 lane keeps the default, since its custom data carries the fields' own wire values.
     */
    private fun Map<String, Any?>.withDeclaredHidingStored(
        hidden: Set<String>,
        vararg fields: Pair<String, Any?>,
    ): Map<String, Any?> {
        val custom = if (hidesStoredDeclaredCustom && keys.any { it in hidden }) this - hidden else this
        return custom.withDeclared(*fields)
    }

    /**
     * Member custom data written under a `custom` key is stored as a literal `custom` entry. v2 REST responses hoist
     * it into the map itself, the v2 socket doesn't: with [hidesStoredDeclaredCustom] set, it is hoisted here the way
     * the backend does it for REST, the nested entries winning on a collision.
     */
    private fun Map<String, Any?>.hoistingNestedMemberCustom(): Map<String, Any?> {
        val nested = this["custom"] as? Map<*, *>
        if (!hidesStoredDeclaredCustom || nested == null) return this
        return (this - "custom") + nested.entries.associate { (key, value) -> key.toString() to value }
    }

    /**
     * The backend stores several translation languages in one comma-separated string, and reads it with whitespace
     * trimmed and empty or duplicate entries dropped, keeping the order.
     */
    private fun String?.toTranslationLanguages(): Set<String> =
        orEmpty().split(',').map(String::trim).filterTo(LinkedHashSet(), String::isNotEmpty)

    private fun Any?.isPresent(): Boolean = when (this) {
        null -> false
        is Collection<*> -> isNotEmpty()
        is Map<*, *> -> isNotEmpty()
        else -> true
    }

    private val wireValueAdapter by lazy { Serializer.moshi.adapter(Any::class.java) }

    /** Numbers as the doubles the v1 adapters give custom data. */
    private fun Any?.withDoubles(): Any? = when (this) {
        is Number -> toDouble()
        is List<*> -> map { it.withDoubles() }
        is Map<*, *> -> mapValues { (_, value) -> value.withDoubles() }
        else -> this
    }

    /**
     * Transforms [ChannelMemberPartialResponse] to [MemberInfo].
     *
     * The member custom fields ride at the object root, so the adapter collects them into `custom`.
     */
    internal fun ChannelMemberPartialResponse.toDomain(): MemberInfo =
        MemberInfo(
            channelRole = channelRole,
            notificationsMuted = notificationsMuted,
            extraData = custom.orEmpty().mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
        )

    internal fun SharedLocationResponse.toDomain(): Location =
        Location(
            cid = channelCid,
            messageId = messageId,
            userId = userId,
            latitude = latitude,
            longitude = longitude,
            deviceId = createdByDeviceId,
            endAt = endAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    /**
     * Transforms [PollResponseData] into [Poll]
     */
    internal fun PollResponseData.toDomain(): Poll {
        val ownUserId = currentUserIdProvider() ?: ownVotes.firstOrNull()?.user?.id
        val allVotes = latestVotesByOption.values
            .flatten()
            .filter { it.isAnswer != true }
            .map { it.toDomain() }
        val resolvedOwnVotes = (
            ownVotes
                .filter { it.isAnswer != true }
                .map { it.toDomain() } +
                allVotes.filter { it.user?.id == ownUserId }
            )
            .associateBy { it.id }
            .values
            .toList()

        return Poll(
            id = id,
            name = name,
            description = description,
            options = options.map { it.toOption() },
            votingVisibility = votingVisibility.value.toVotingVisibility(),
            enforceUniqueVote = enforceUniqueVote,
            maxVotesAllowed = maxVotesAllowed,
            allowUserSuggestedOptions = allowUserSuggestedOptions,
            allowAnswers = allowAnswers,
            voteCount = voteCount,
            voteCountsByOption = voteCountsByOption,
            votes = allVotes,
            ownVotes = resolvedOwnVotes,
            createdAt = createdAt,
            updatedAt = updatedAt,
            closed = isClosed ?: false,
            answersCount = answersCount,
            // The user's own answer may be older than the latest ones; keep it so it can be edited
            answers = (latestAnswers + ownVotes.filter { it.isAnswer == true })
                .distinctBy { it.id }
                .map { it.toAnswerDomain() },
            createdBy = createdBy?.toDomain(),
            extraData = custom.mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
            nameI18n = nameI18n.orEmpty(),
            descriptionI18n = descriptionI18n.orEmpty(),
        )
    }

    /**
     * Transforms [PollVoteResponseData] into [Vote]
     */
    internal fun PollVoteResponseData.toDomain(): Vote = Vote(
        id = id,
        pollId = pollId,
        optionId = optionId,
        createdAt = createdAt,
        updatedAt = updatedAt,
        user = user?.toDomain(),
    )

    /**
     * Transforms [PollVoteResponseData] into [Answer]
     */
    internal fun PollVoteResponseData.toAnswerDomain(): Answer = Answer(
        id = id,
        pollId = pollId,
        text = answerText ?: "",
        createdAt = createdAt,
        updatedAt = updatedAt,
        user = user?.toDomain(),
        textI18n = answerTextI18n.orEmpty(),
    )

    /**
     * Transforms [PollVotesResponse] into [QueryPollVotesResult]
     */
    internal fun PollVotesResponse.toDomain(): QueryPollVotesResult = QueryPollVotesResult(
        votes = votes.map { it.toDomain() },
        next = next,
    )

    /**
     * Transforms [PollVotesResponse] holding answers into [QueryPollAnswersResult]
     */
    internal fun PollVotesResponse.toAnswersDomain(): QueryPollAnswersResult = QueryPollAnswersResult(
        answers = votes.map { it.toAnswerDomain() },
        next = next,
    )

    /**
     * Transforms [QueryPollsResponse] into [QueryPollsResult]
     */
    internal fun QueryPollsResponse.toDomain(): QueryPollsResult = QueryPollsResult(
        polls = polls.map { it.toDomain() },
        next = next,
    )

    /**
     * Transforms [PollOptionResponseData] to [Option].
     *
     * Not named `toDomain` because that name maps to [PollOption] instead.
     */
    internal fun PollOptionResponseData.toOption(): Option = Option(
        id = id,
        text = text,
        extraData = custom.mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
        textI18n = textI18n.orEmpty(),
    )

    /**
     * Transforms [PollOptionResponseData] into [PollOption]
     */
    internal fun PollOptionResponseData.toDomain(): PollOption = PollOption(
        id = id,
        text = text,
        extraData = custom.mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
    )

    /**
     * Transforms String to VotingVisibility
     *
     * @return VotingVisibility
     */
    internal fun String?.toVotingVisibility(): VotingVisibility = when (this) {
        null,
        "public",
        -> VotingVisibility.PUBLIC

        "anonymous" -> VotingVisibility.ANONYMOUS
        else -> throw IllegalArgumentException("Unknown voting visibility: $this")
    }

    /**
     * Transform [ReadStateResponse] to [ChannelUserRead].
     *
     * @param lastReceivedEventDate the last received event date.
     */
    internal fun ReadStateResponse.toDomain(
        lastReceivedEventDate: Date,
    ): ChannelUserRead =
        ChannelUserRead(
            user = user.toDomain(),
            lastReceivedEventDate = lastReceivedEventDate,
            lastRead = lastRead,
            unreadMessages = unreadMessages,
            lastReadMessageId = lastReadMessageId,
            lastDeliveredAt = lastDeliveredAt,
            lastDeliveredMessageId = lastDeliveredMessageId,
            softUnread = softUnread == true,
        )

    /**
     * Transforms the generated attachment model to [Attachment].
     *
     * The spec does not declare `file_size`, `image`, `mime_type` and `name`, so the backend stores them as
     * custom data and they arrive in `custom`. They are read back into their own fields and removed, otherwise
     * an attachment loses its size, name and mime type and carries them under their wire names in `extraData`
     * instead.
     */
    internal fun io.getstream.chat.android.network.models.Attachment.toDomain(): Attachment = v2Attachment(
        assetUrl = assetUrl,
        authorName = authorName,
        authorLink = authorLink,
        fallback = fallback,
        imageUrl = imageUrl,
        ogScrapeUrl = ogScrapeUrl,
        text = text,
        thumbUrl = thumbUrl,
        title = title,
        titleLink = titleLink,
        type = type,
        originalHeight = originalHeight,
        originalWidth = originalWidth,
        custom = custom,
        actions = actions,
        authorIcon = authorIcon,
        color = color,
        fields = fields,
        footer = footer,
        footerIcon = footerIcon,
        giphy = giphy,
        pretext = pretext,
        voiceTranscript = voiceTranscript,
    )

    /**
     * Builds the domain [Attachment] from a v2 attachment's fields. The direct parser builds v2 attachments through it
     * too, so both paths agree.
     */
    @Suppress("LongParameterList")
    internal fun v2Attachment(
        assetUrl: String?,
        authorName: String?,
        authorLink: String?,
        fallback: String?,
        imageUrl: String?,
        ogScrapeUrl: String?,
        text: String?,
        thumbUrl: String?,
        title: String?,
        titleLink: String?,
        type: String?,
        originalHeight: Int?,
        originalWidth: Int?,
        custom: Map<String, Any?>,
        actions: List<Action>?,
        authorIcon: String?,
        color: String?,
        fields: List<Field>?,
        footer: String?,
        footerIcon: String?,
        giphy: Images?,
        pretext: String?,
        voiceTranscript: AttachmentTranscriptResponse?,
    ): Attachment {
        val undeclared = custom.takeUndeclaredAttachmentFields()
        return Attachment(
            assetUrl = assetUrl,
            authorName = authorName,
            authorLink = authorLink,
            fallback = fallback,
            fileSize = undeclared.fileSize,
            image = undeclared.image,
            imageUrl = imageUrl,
            mimeType = undeclared.mimeType,
            name = undeclared.name,
            ogUrl = ogScrapeUrl,
            text = text,
            thumbUrl = thumbUrl,
            title = title,
            titleLink = titleLink,
            type = type,
            originalHeight = originalHeight,
            originalWidth = originalWidth,
            extraData = undeclared.remaining.withDeclared(
                "actions" to actions,
                "author_icon" to authorIcon,
                "color" to color,
                "fields" to fields,
                "footer" to footer,
                "footer_icon" to footerIcon,
                "giphy" to giphy,
                "pretext" to pretext,
            ).mapNotNull { (key, value) -> value?.let { key to it } }
                .toMap().toMutableMap(),
            voiceTranscript = voiceTranscript?.toDomain(),
        )
    }

    private fun AttachmentTranscriptResponse.toDomain(): VoiceTranscript = VoiceTranscript(
        status = voiceTranscriptStatusOf(status, error),
        text = text,
        languages = languages?.map { TranscriptLanguage(code = it.code) }.orEmpty(),
        error = error?.let(::VoiceTranscriptError),
    )

    /**
     * The four fields the spec declares on no attachment shape. They arrive in the custom data: they have to
     * be read back out and removed, or an attachment loses its size, name and mime type and carries them under
     * their wire names in `extraData` instead.
     */
    private class UndeclaredAttachmentFields(
        val fileSize: Int,
        val image: String?,
        val mimeType: String?,
        val name: String?,
        val remaining: Map<String, Any?>,
    )

    private fun Map<String, Any?>.takeUndeclaredAttachmentFields(): UndeclaredAttachmentFields {
        val remaining = toMutableMap()
        return UndeclaredAttachmentFields(
            // An undeclared number arrives untyped, so it is a Double and needs converting, not casting.
            fileSize = (remaining.remove("file_size") as? Number)?.toInt() ?: 0,
            image = remaining.remove("image") as? String,
            mimeType = remaining.remove("mime_type") as? String,
            name = remaining.remove("name") as? String,
            remaining = remaining,
        )
    }

    internal fun GetOGResponse.toDomain(): Attachment {
        // The model declares `author_icon`, `color`, `footer`, `footer_icon`, `pretext`, `actions`,
        // `fields` and `giphy`, none of which the hand-written DTO declared, so they no longer reach
        // `extraData`. A scrape cannot produce any of them: the response is built from a fresh attachment
        // that only ever receives title, title_link, author_name, author_link, text, image_url, thumb_url,
        // type, asset_url and og_scrape_url. `giphy` in particular has a single producer, the giphy slash
        // command writing to a message attachment, so the slice adopting the shared Attachment model owns
        // it and must keep `extraData["giphy"]` populated or `Attachment.giphyInfo()` stops finding urls.
        //
        // The spec does not declare file_size/image/mime_type/name either, so if the wire ever sends them
        // they arrive in `custom`. Read them back out and remove them, or they would also sit in extraData
        // under their wire names, which the hand-written DTO never did.
        val undeclared = custom.takeUndeclaredAttachmentFields()
        return Attachment(
            assetUrl = assetUrl,
            authorName = authorName,
            authorLink = authorLink,
            fallback = fallback,
            fileSize = undeclared.fileSize,
            image = undeclared.image,
            imageUrl = imageUrl,
            mimeType = undeclared.mimeType,
            name = undeclared.name,
            ogUrl = ogScrapeUrl,
            text = text,
            thumbUrl = thumbUrl,
            title = title,
            titleLink = titleLink,
            type = type,
            originalHeight = originalHeight,
            originalWidth = originalWidth,
            extraData = undeclared.remaining
                .mapNotNull { (key, value) -> value?.let { key to it } }
                .toMap(),
        )
    }

    /**
     * Transforms [BanResponse] to [BannedUser], or to null when the ban carries no user.
     *
     * A ban always names the user it targets, so a null one means the response cannot be mapped rather
     * than that the ban has no target.
     */
    internal fun BanResponse.toDomain(): BannedUser? {
        return BannedUser(
            user = user?.toDomain() ?: return null,
            bannedBy = bannedBy?.toDomain(),
            channel = channel?.toDomain(),
            createdAt = createdAt,
            expires = expires,
            shadow = shadow ?: false,
            reason = reason,
        )
    }

    /**
     * Transforms [CommandDto] to [Command].
     */
    internal fun CommandDto.toDomain(): Command = Command(
        name = name,
        description = description,
        args = args,
        set = set,
    )

    /**
     * Transforms [ChannelConfigWithInfo] to [Config].
     */
    internal fun ChannelConfigWithInfo.toDomain(): Config = Config(
        createdAt = createdAt,
        updatedAt = updatedAt,
        name = name,
        typingEventsEnabled = typingEvents,
        readEventsEnabled = readEvents,
        deliveryEventsEnabled = deliveryEvents,
        connectEventsEnabled = connectEvents,
        searchEnabled = search,
        isReactionsEnabled = reactions,
        isThreadEnabled = replies,
        muteEnabled = mutes,
        uploadsEnabled = uploads,
        urlEnrichmentEnabled = urlEnrichment,
        customEventsEnabled = customEvents,
        pushNotificationsEnabled = pushNotifications,
        skipLastMsgUpdateForSystemMsgs = skipLastMsgUpdateForSystemMsgs,
        pollsEnabled = polls,
        messageRetention = messageRetention,
        maxMessageLength = maxMessageLength,
        automod = automod.value,
        automodBehavior = automodBehavior.value,
        blocklistBehavior = blocklistBehavior?.value.orEmpty(),
        commands = commands.map { it.toDomain() },
        messageRemindersEnabled = userMessageReminders,
        sharedLocationsEnabled = sharedLocations,
        markMessagesPending = markMessagesPending,
        pushLevel = pushLevel?.value,
        quotesEnabled = quotes,
        scheduledMessagesMaxPerChannel = scheduledMessagesMaxPerChannel,
        scheduledMessagesMaxPerUser = scheduledMessagesMaxPerUser,
        scheduledMessagesMaxLeadTimeSeconds = scheduledMessagesMaxLeadTimeSeconds,
        scheduledMessagesMinLeadTimeSeconds = scheduledMessagesMinLeadTimeSeconds,
        markTypes = markTypes.orEmpty(),
        voiceTranscription = voiceTranscription,
        messageEditWindow = messageEditWindow,
        messageDeleteWindow = messageDeleteWindow,
    )

    /**
     * Transforms [DeviceResponse] to [Device].
     */
    internal fun DeviceResponse.toDomain(): Device = Device(
        token = id,
        pushProvider = PushProvider.fromKey(pushProvider.value),
        providerName = pushProviderName,
        // A null id type already means a registration token.
        idType = idType?.takeUnless { it == "token" }?.let(::DeviceIdType),
    )

    /**
     * Transforms [DownstreamFlagDto] to [Flag].
     */
    internal fun DownstreamFlagDto.toDomain(): Flag {
        return Flag(
            user = user.toDomain(),
            targetUser = target_user?.toDomain(),
            targetMessageId = target_message_id.orEmpty(),
            reviewedBy = reviewed_by.orEmpty(),
            createdByAutomod = created_by_automod,
            createdAt = created_at,
            updatedAt = updated_at,
            reviewedAt = reviewed_at,
            approvedAt = approved_at,
            rejectedAt = rejected_at,
        )
    }

    /**
     * Maps the network [ModerationV2Response] to the domain model [Moderation].
     */
    internal fun ModerationV2Response.toDomain() = Moderation(
        action = ModerationAction.fromValue(action),
        originalText = originalText,
        textHarms = textHarms.orEmpty(),
        imageHarms = imageHarms.orEmpty(),
        blocklistMatched = blocklistMatched ?: blocklistsMatched?.firstOrNull(),
        semanticFilterMatched = semanticFilterMatched,
        platformCircumvented = platformCircumvented ?: false,
        blocklistsMatched = blocklistsMatched.orEmpty(),
    )

    /**
     * Transforms [PrivacySettingsResponse] to [PrivacySettings].
     */
    internal fun PrivacySettingsResponse.toDomain(): PrivacySettings = PrivacySettings(
        typingIndicators = typingIndicators?.let { TypingIndicators(enabled = it.enabled) },
        deliveryReceipts = deliveryReceipts?.let { DeliveryReceipts(enabled = it.enabled) },
        readReceipts = readReceipts?.let { ReadReceipts(enabled = it.enabled) },
    )

    /**
     * Transforms [SearchWarningResponse] to [SearchWarning].
     */
    internal fun SearchWarningResponse.toDomain(): SearchWarning = SearchWarning(
        // Always sent today, since the warning only exists when the channel limit is hit, but the
        // schema marks both optional.
        channelSearchCids = channelSearchCids.orEmpty(),
        channelSearchCount = channelSearchCount ?: 0,
        warningCode = warningCode,
        warningDescription = warningDescription,
    )

    /**
     * Transforms [SearchAllSectionErrorResponse] to [SearchAllSectionError].
     */
    internal fun SearchAllSectionErrorResponse.toDomain(): SearchAllSectionError = SearchAllSectionError(
        code = SearchAllSectionError.Code(code.value),
        message = message,
    )

    /**
     * Transforms [ThreadStateResponse] into [Thread], or null when it lacks the parent message or the last
     * message date the domain thread requires.
     */
    internal fun ThreadStateResponse.toDomain(): Thread? {
        val parent = parentMessage ?: return null
        val lastMessage = lastMessageAt ?: return null
        val channelInfo = channel?.toChannelInfo()
        return Thread(
            activeParticipantCount = activeParticipantCount,
            cid = channelCid,
            channel = channel?.toDomain(),
            parentMessageId = parentMessageId,
            parentMessage = parent.toDomain(channelInfo),
            createdByUserId = createdByUserId,
            createdBy = createdBy?.toDomain(),
            participantCount = participantCount,
            threadParticipants = threadParticipants.orEmpty().map { it.toDomain() }.sortedByLastReply(),
            lastMessageAt = lastMessage,
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = deletedAt,
            title = title,
            latestReplies = latestReplies.map { it.toDomain(channelInfo) },
            read = read.orEmpty().map { it.toDomain(lastReceivedEventDate = lastMessage) },
            draft = draft?.toDomain(channelInfo),
            extraData = custom.mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
        )
    }

    /**
     * Transforms [ThreadResponse] into [ThreadInfo]
     */
    internal fun ThreadResponse.toDomain(): ThreadInfo =
        ThreadInfo(
            activeParticipantCount = activeParticipantCount,
            cid = channelCid,
            createdAt = createdAt,
            createdBy = createdBy?.toDomain(),
            createdByUserId = createdByUserId,
            deletedAt = deletedAt,
            lastMessageAt = lastMessageAt,
            parentMessage = parentMessage?.toDomain(channel?.toChannelInfo()),
            parentMessageId = parentMessageId,
            participantCount = participantCount,
            replyCount = replyCount,
            title = title,
            updatedAt = updatedAt,
            channel = channel?.toDomain(),
            threadParticipants = threadParticipants.orEmpty().map { it.toDomain() }.sortedByLastReply(),
            extraData = custom.mapNotNull { (key, value) -> value?.let { key to it } }.toMap(),
        )

    /**
     * Transforms [ThreadParticipantDto] into [ThreadParticipant]
     */
    internal fun ThreadParticipantDto.toDomain(): ThreadParticipant = ThreadParticipant(
        user = user?.toDomain() ?: userTransformer.transform(User(id = userId.orEmpty())),
        lastThreadMessageAt = lastThreadMessageAt,
    )

    /**
     * Transforms [BlockedUserResponse] into [UserBlock]
     */
    internal fun BlockedUserResponse.toDomain(): UserBlock = UserBlock(
        blockedBy = userId,
        userId = blockedUserId,
        blockedAt = createdAt,
        blockedUser = blockedUser.takeIf { it.id == blockedUserId }?.toDomain(),
    )

    /**
     * Transforms a list of [BlockedUserResponse] into a list of [UserBlock]
     */
    internal fun List<BlockedUserResponse>.toDomain(): List<UserBlock> = map { it.toDomain() }

    /**
     * Transforms [BlockUsersResponse] into [UserBlock].
     */
    internal fun BlockUsersResponse.toDomain(): UserBlock = UserBlock(
        blockedBy = blockedByUserId,
        userId = blockedUserId,
        blockedAt = createdAt,
    )

    /**
     * Transforms the generated [ReminderResponseData] into a domain [MessageReminder].
     */
    internal fun ReminderResponseData.toDomain(): MessageReminder = MessageReminder(
        remindAt = remindAt,
        cid = channelCid,
        channel = channel?.toDomain(),
        messageId = messageId,
        message = message?.toDomain(),
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    /**
     * Transforms a network [QueryRemindersResponse] model to a domain [QueryRemindersResult].
     */
    internal fun QueryRemindersResponse.toDomain(): QueryRemindersResult = QueryRemindersResult(
        reminders = reminders.map { it.toDomain() },
        next = next,
    )

    /**
     * Transforms the generated [ScheduledMessageResponse] into a domain [ScheduledMessage]. Its content becomes a
     * [Message] with the ID, channel, author and update date of the scheduled message, created at its scheduled date,
     * and the declared fields a message request sends back from [Message.extraData] kept there, so the message can be
     * passed back to an edit as it is. [Message.replyTo] is the quoted message, when the server sends it: it does not
     * when the quoted message is gone, the user can't see it, or the server could not read it.
     */
    internal fun ScheduledMessageResponse.toDomain(): ScheduledMessage = ScheduledMessage(
        id = id,
        cid = cid,
        channel = channel?.let {
            ChannelInfo(
                cid = it.cid,
                id = it.id,
                type = it.type,
                memberCount = it.memberCount ?: 0,
                name = it.name,
                image = it.image,
                members = it.members.map { member -> member.toDomain() },
            )
        },
        message = message.toDomain(
            id = id,
            cid = cid,
            user = user.toDomain(),
            createdAt = scheduledAt,
            updatedAt = updatedAt,
        ),
        scheduledAt = scheduledAt,
        status = status.toDomain(),
        failure = if (status == ScheduledMessageStatusDto.Failed) {
            ScheduledMessageFailure.ServerFailedPublishing(failureReason?.toDomain())
        } else {
            null
        },
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun ScheduledMessageContentResponse.toDomain(
        id: String,
        cid: String,
        user: User,
        createdAt: Date,
        updatedAt: Date,
    ): Message = Message(
        id = id,
        cid = cid,
        text = text,
        html = html.orEmpty(),
        type = type.orEmpty(),
        parentId = parentId,
        showInChannel = showInChannel ?: false,
        replyMessageId = quotedMessageId,
        replyTo = quotedMessage?.toDomain(),
        attachments = attachments.orEmpty().map { it.toDomain() },
        mentionedUsersIds = mentionedUsers.orEmpty(),
        mentionedHere = mentionedHere ?: false,
        mentionedChannel = mentionedChannel ?: false,
        mentionedGroups = mentionedGroupIds.orEmpty().map { UserGroup(id = it, name = "") },
        mentionedRoles = mentionedRoles.orEmpty(),
        pinned = pinned ?: false,
        pinExpires = pinExpires,
        silent = silent ?: false,
        restrictedVisibility = restrictedVisibility.orEmpty(),
        sharedLocation = sharedLocation?.let {
            Location(
                cid = cid,
                messageId = id,
                userId = user.id,
                endAt = it.endAt,
                latitude = it.latitude ?: 0.0,
                longitude = it.longitude ?: 0.0,
                deviceId = it.createdByDeviceId,
            )
        },
        collectionRefs = collectionRefs.orEmpty(),
        user = user,
        createdAt = createdAt,
        updatedAt = updatedAt,
        extraData = messageExtraData(
            custom = custom,
            draft = null,
            imageLabels = null,
            mentionedGroupIds = mentionedGroupIds,
            mml = mml,
            pollId = pollId,
            restrictedVisibility = restrictedVisibility.orEmpty(),
        ),
    ).let(messageTransformer::transform)

    private fun ScheduledMessageStatusDto.toDomain(): ScheduledMessageStatus = when (this) {
        ScheduledMessageStatusDto.Scheduled -> ScheduledMessageStatus.Scheduled
        ScheduledMessageStatusDto.Sending -> ScheduledMessageStatus.Sending
        ScheduledMessageStatusDto.Failed -> ScheduledMessageStatus.Failed
        ScheduledMessageStatusDto.Sent -> ScheduledMessageStatus.Sent
        ScheduledMessageStatusDto.Canceled -> ScheduledMessageStatus.Canceled
        is ScheduledMessageStatusDto.Unknown -> ScheduledMessageStatus.Unknown(value)
    }

    private fun ScheduledMessageFailureReason.toDomain(): ScheduledMessageFailure.ServerFailedPublishing.Reason =
        when (this) {
            ScheduledMessageFailureReason.Banned -> PublishingFailureReason.Banned
            ScheduledMessageFailureReason.ChannelDeleted -> PublishingFailureReason.ChannelDeleted
            ScheduledMessageFailureReason.ChannelFrozen -> PublishingFailureReason.ChannelFrozen
            ScheduledMessageFailureReason.Expired -> PublishingFailureReason.Expired
            ScheduledMessageFailureReason.HookRejected -> PublishingFailureReason.HookRejected
            ScheduledMessageFailureReason.InternalError -> PublishingFailureReason.InternalError
            ScheduledMessageFailureReason.InvalidMessage -> PublishingFailureReason.InvalidMessage
            ScheduledMessageFailureReason.ModerationBlocked -> PublishingFailureReason.ModerationBlocked
            ScheduledMessageFailureReason.NoPermission -> PublishingFailureReason.NoPermission
            ScheduledMessageFailureReason.PendingNotSupported -> PublishingFailureReason.PendingNotSupported
            ScheduledMessageFailureReason.UserDeleted -> PublishingFailureReason.UserDeleted
            is ScheduledMessageFailureReason.Unknown -> PublishingFailureReason.Unknown(value)
        }

    /**
     * Transforms the generated [QueryScheduledMessagesResponse] into a domain [QueryScheduledMessagesResult].
     */
    internal fun QueryScheduledMessagesResponse.toDomain(): QueryScheduledMessagesResult =
        QueryScheduledMessagesResult(
            scheduledMessages = scheduledMessages.map { it.toDomain() },
            next = next,
        )

    internal fun WrappedUnreadCountsResponse.toDomain(): UnreadCounts = UnreadCounts(
        messagesCount = totalUnreadCount,
        threadsCount = totalUnreadThreadsCount,
        messagesCountByTeam = totalUnreadCountByTeam.orEmpty(),
        channels = channels.map { it.toDomain() },
        threads = threads.map { it.toDomain() },
        channelsByType = channelType.map { it.toDomain() },
    )

    internal fun UnreadCountsChannel.toDomain(): UnreadChannel = UnreadChannel(
        cid = channelId,
        messagesCount = unreadCount,
        lastRead = lastRead,
        softUnread = softUnread == true,
    )

    internal fun UnreadCountsThread.toDomain(): UnreadThread = UnreadThread(
        parentMessageId = parentMessageId,
        messagesCount = unreadCount,
        lastRead = lastRead,
        lastReadMessageId = lastReadMessageId,
    )

    internal fun UnreadCountsChannelType.toDomain(): UnreadChannelByType = UnreadChannelByType(
        channelType = channelType,
        channelsCount = channelCount,
        messagesCount = unreadCount,
    )

    internal fun PushPreferencesResponse.toDomain(): PushPreference = PushPreference(
        level = PushPreferenceLevel.fromValue(chatLevel),
        disabledUntil = disabledUntil,
        chatPreferences = chatPreferences?.toDomain(),
        schedule = schedule?.toDomain(),
    )

    internal fun PushScheduleResponse.toDomain(): PushSchedule = PushSchedule(
        timezone = timezone,
        quietHours = quietHours.map { it.toDomain() },
    )

    internal fun QuietHoursRuleResponse.toDomain(): QuietHoursRule = QuietHoursRule(
        start = start,
        end = end,
        days = days.orEmpty().mapNotNull(QuietHoursDay::fromValue),
    )

    internal fun ChannelPushPreferencesResponse.toDomain(): PushPreference = PushPreference(
        level = PushPreferenceLevel.fromValue(chatLevel),
        disabledUntil = disabledUntil,
        chatPreferences = chatPreferences?.toDomain(),
    )

    internal fun ChatPreferencesResponse.toDomain(): ChatPreferences = ChatPreferences(
        directMentions = ChatPreferenceToggle.fromValue(directMentions),
        roleMentions = ChatPreferenceToggle.fromValue(roleMentions),
        groupMentions = ChatPreferenceToggle.fromValue(groupMentions),
        hereMentions = ChatPreferenceToggle.fromValue(hereMentions),
        channelMentions = ChatPreferenceToggle.fromValue(channelMentions),
        threadReplies = ChatPreferenceToggle.fromValue(threadReplies),
        defaultPreference = ChatPreferenceToggle.fromValue(defaultPreference),
    )

    internal fun List<SortParamRequest>?.toSortDomain(): QuerySorter<Channel>? {
        if (isNullOrEmpty()) return null
        return fold(QuerySortByField()) { sort, sortParam ->
            val fieldName = sortParam.field ?: return null
            when (sortParam.direction) {
                SortDirection.ASC.value -> sort.asc(fieldName)
                SortDirection.DESC.value -> sort.desc(fieldName)
                else -> return null
            }
        }
    }

    /**
     * Computes the default `predefined_filter.sort` the server would apply when no sort was sent.
     * Mirrors the backend's behaviour: `{ last_updated: -1 }` by default, swapping to
     * `{ last_message_at: -1 }` when `last_message_at` is referenced as a filter condition.
     */
    internal fun defaultPredefinedFilterSort(filterFields: Set<String>): QuerySorter<Channel> {
        val field = if (FIELD_LAST_MESSAGE_AT in filterFields) FIELD_LAST_MESSAGE_AT else FIELD_LAST_UPDATED
        return QuerySortByField<Channel>().desc(field)
    }

    internal fun UserGroupResponse.toDomain(): UserGroup = UserGroup(
        id = id,
        name = name,
        description = description,
        team = teamId.orEmpty(),
        members = members.orEmpty().map { it.toDomain() },
        createdBy = createdBy,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    internal fun UserGroupMemberDto.toDomain(): UserGroupMember = UserGroupMember(
        groupId = groupId,
        userId = userId,
        isAdmin = isAdmin,
        createdAt = createdAt,
    )

    internal fun RoleDto.toDomain(): Role = Role(
        name = name,
        custom = custom,
        scopes = scopes,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private companion object {
        private const val FIELD_LAST_MESSAGE_AT = "last_message_at"
        private const val FIELD_LAST_UPDATED = "last_updated"
    }
}
