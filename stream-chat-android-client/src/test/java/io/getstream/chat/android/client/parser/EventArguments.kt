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

package io.getstream.chat.android.client.parser

import io.getstream.chat.android.client.createAIIndicatorClearEventStringJson
import io.getstream.chat.android.client.createAIIndicatorStopEventStringJson
import io.getstream.chat.android.client.createAIIndicatorUpdatedEventStringJson
import io.getstream.chat.android.client.createAnswerCastedEventStringJson
import io.getstream.chat.android.client.createChannelDeletedEventStringJson
import io.getstream.chat.android.client.createChannelHiddenEventStringJson
import io.getstream.chat.android.client.createChannelTruncatedEventStringJson
import io.getstream.chat.android.client.createChannelTruncatedServerSideEventStringJson
import io.getstream.chat.android.client.createChannelUpdatedByUserEventStringJson
import io.getstream.chat.android.client.createChannelUpdatedEventStringJson
import io.getstream.chat.android.client.createChannelUserBannedEventStringJson
import io.getstream.chat.android.client.createChannelUserUnbannedEventStringJson
import io.getstream.chat.android.client.createChannelVisibleEventStringJson
import io.getstream.chat.android.client.createConnectedEventStringJson
import io.getstream.chat.android.client.createConnectionErrorEventStringJson
import io.getstream.chat.android.client.createDraftMessageDeletedEventStringJson
import io.getstream.chat.android.client.createDraftMessageUpdatedEventStringJson
import io.getstream.chat.android.client.createGlobalUserBannedEventStringJson
import io.getstream.chat.android.client.createGlobalUserUnbannedEventStringJson
import io.getstream.chat.android.client.createHealthEventStringJson
import io.getstream.chat.android.client.createMarkAllReadEventStringJson
import io.getstream.chat.android.client.createMemberAddedEventStringJson
import io.getstream.chat.android.client.createMemberRemovedEventStringJson
import io.getstream.chat.android.client.createMemberUpdatedEventStringJson
import io.getstream.chat.android.client.createMessageDeletedEventStringJson
import io.getstream.chat.android.client.createMessageDeletedServerSideEventStringJson
import io.getstream.chat.android.client.createMessageDeliveredEventStringJson
import io.getstream.chat.android.client.createMessageReadEventStringJson
import io.getstream.chat.android.client.createMessageUpdatedEventStringJson
import io.getstream.chat.android.client.createNewMessageEventStringJson
import io.getstream.chat.android.client.createNewMessageWithoutUnreadCountsEventStringJson
import io.getstream.chat.android.client.createNotificationAddedToChannelEventStringJson
import io.getstream.chat.android.client.createNotificationChannelDeletedEventStringJson
import io.getstream.chat.android.client.createNotificationChannelMutesUpdatedEventStringJson
import io.getstream.chat.android.client.createNotificationChannelPartialUpdatedEventStringJson
import io.getstream.chat.android.client.createNotificationChannelTruncatedEventStringJson
import io.getstream.chat.android.client.createNotificationInviteAcceptedEventStringJson
import io.getstream.chat.android.client.createNotificationInviteRejectedEventStringJson
import io.getstream.chat.android.client.createNotificationInvitedEventStringJson
import io.getstream.chat.android.client.createNotificationMarkReadEventStringJson
import io.getstream.chat.android.client.createNotificationMarkUnreadEventStringJson
import io.getstream.chat.android.client.createNotificationMessageNewEventStringJson
import io.getstream.chat.android.client.createNotificationMutesUpdatedEventStringJson
import io.getstream.chat.android.client.createNotificationReminderDueEventStringJson
import io.getstream.chat.android.client.createNotificationRemovedFromChannelEventStringJson
import io.getstream.chat.android.client.createNotificationSoftUnreadClearedEventStringJson
import io.getstream.chat.android.client.createNotificationThreadMessageNewEventStringJson
import io.getstream.chat.android.client.createPollClosedEventStringJson
import io.getstream.chat.android.client.createPollDeletedEventStringJson
import io.getstream.chat.android.client.createPollUpdatedEventStringJson
import io.getstream.chat.android.client.createReactionDeletedEventStringJson
import io.getstream.chat.android.client.createReactionNewEventStringJson
import io.getstream.chat.android.client.createReactionUpdateEventStringJson
import io.getstream.chat.android.client.createReminderCreatedEventStringJson
import io.getstream.chat.android.client.createReminderDeletedEventStringJson
import io.getstream.chat.android.client.createReminderUpdatedEventStringJson
import io.getstream.chat.android.client.createTypingStartEventStringJson
import io.getstream.chat.android.client.createTypingStopEventStringJson
import io.getstream.chat.android.client.createUnknownEventStringJson
import io.getstream.chat.android.client.createUserDeletedEventStringJson
import io.getstream.chat.android.client.createUserMessagesDeletedEventStringJson
import io.getstream.chat.android.client.createUserPresenceChangedEventStringJson
import io.getstream.chat.android.client.createUserStartWatchingEventStringJson
import io.getstream.chat.android.client.createUserStopWatchingEventStringJson
import io.getstream.chat.android.client.createUserUpdatedEventStringJson
import io.getstream.chat.android.client.createVoteCastedEventStringJson
import io.getstream.chat.android.client.createVoteChangedEventStringJson
import io.getstream.chat.android.client.createVoteRemovedEventStringJson
import io.getstream.chat.android.client.errors.ChatError
import io.getstream.chat.android.client.events.AIIndicatorClearEvent
import io.getstream.chat.android.client.events.AIIndicatorStopEvent
import io.getstream.chat.android.client.events.AIIndicatorUpdatedEvent
import io.getstream.chat.android.client.events.AnswerCastedEvent
import io.getstream.chat.android.client.events.ChannelDeletedEvent
import io.getstream.chat.android.client.events.ChannelHiddenEvent
import io.getstream.chat.android.client.events.ChannelTruncatedEvent
import io.getstream.chat.android.client.events.ChannelUpdatedByUserEvent
import io.getstream.chat.android.client.events.ChannelUpdatedEvent
import io.getstream.chat.android.client.events.ChannelUserBannedEvent
import io.getstream.chat.android.client.events.ChannelUserUnbannedEvent
import io.getstream.chat.android.client.events.ChannelVisibleEvent
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ConnectedEvent
import io.getstream.chat.android.client.events.ConnectionErrorEvent
import io.getstream.chat.android.client.events.DraftMessageDeletedEvent
import io.getstream.chat.android.client.events.DraftMessageUpdatedEvent
import io.getstream.chat.android.client.events.GlobalUserBannedEvent
import io.getstream.chat.android.client.events.GlobalUserUnbannedEvent
import io.getstream.chat.android.client.events.HealthEvent
import io.getstream.chat.android.client.events.MarkAllReadEvent
import io.getstream.chat.android.client.events.MemberAddedEvent
import io.getstream.chat.android.client.events.MemberRemovedEvent
import io.getstream.chat.android.client.events.MemberUpdatedEvent
import io.getstream.chat.android.client.events.MessageDeletedEvent
import io.getstream.chat.android.client.events.MessageDeliveredEvent
import io.getstream.chat.android.client.events.MessageReadEvent
import io.getstream.chat.android.client.events.MessageUpdatedEvent
import io.getstream.chat.android.client.events.NewMessageEvent
import io.getstream.chat.android.client.events.NotificationAddedToChannelEvent
import io.getstream.chat.android.client.events.NotificationChannelDeletedEvent
import io.getstream.chat.android.client.events.NotificationChannelMutesUpdatedEvent
import io.getstream.chat.android.client.events.NotificationChannelPartialUpdatedEvent
import io.getstream.chat.android.client.events.NotificationChannelTruncatedEvent
import io.getstream.chat.android.client.events.NotificationInviteAcceptedEvent
import io.getstream.chat.android.client.events.NotificationInviteRejectedEvent
import io.getstream.chat.android.client.events.NotificationInvitedEvent
import io.getstream.chat.android.client.events.NotificationMarkReadEvent
import io.getstream.chat.android.client.events.NotificationMarkUnreadEvent
import io.getstream.chat.android.client.events.NotificationMessageNewEvent
import io.getstream.chat.android.client.events.NotificationMutesUpdatedEvent
import io.getstream.chat.android.client.events.NotificationReminderDueEvent
import io.getstream.chat.android.client.events.NotificationRemovedFromChannelEvent
import io.getstream.chat.android.client.events.NotificationSoftUnreadClearedEvent
import io.getstream.chat.android.client.events.NotificationThreadMessageNewEvent
import io.getstream.chat.android.client.events.PollClosedEvent
import io.getstream.chat.android.client.events.PollDeletedEvent
import io.getstream.chat.android.client.events.PollUpdatedEvent
import io.getstream.chat.android.client.events.ReactionDeletedEvent
import io.getstream.chat.android.client.events.ReactionNewEvent
import io.getstream.chat.android.client.events.ReactionUpdateEvent
import io.getstream.chat.android.client.events.ReminderCreatedEvent
import io.getstream.chat.android.client.events.ReminderDeletedEvent
import io.getstream.chat.android.client.events.ReminderUpdatedEvent
import io.getstream.chat.android.client.events.TypingStartEvent
import io.getstream.chat.android.client.events.TypingStopEvent
import io.getstream.chat.android.client.events.UnknownEvent
import io.getstream.chat.android.client.events.UserDeletedEvent
import io.getstream.chat.android.client.events.UserMessagesDeletedEvent
import io.getstream.chat.android.client.events.UserPresenceChangedEvent
import io.getstream.chat.android.client.events.UserStartWatchingEvent
import io.getstream.chat.android.client.events.UserStopWatchingEvent
import io.getstream.chat.android.client.events.UserUpdatedEvent
import io.getstream.chat.android.client.events.VoteCastedEvent
import io.getstream.chat.android.client.events.VoteChangedEvent
import io.getstream.chat.android.client.events.VoteRemovedEvent
import io.getstream.chat.android.client.parser2.adapters.internal.StreamDateFormatter
import io.getstream.chat.android.models.Answer
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.EventType
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageReminder
import io.getstream.chat.android.models.Option
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.models.VotingVisibility
import org.junit.jupiter.params.provider.Arguments
import java.util.Date

private val streamDateFormatter = StreamDateFormatter()

@Suppress("LargeClass")
internal object EventArguments {
    private val date = Date(1593411268000)
    private const val dateString = "2020-06-29T06:14:28.000Z"
    private const val connectionId = "6cfffec7-40df-40ac-901a-6ea6c5b7fb83"
    private const val channelType = "channelType"
    private const val channelId = "channelId"
    private const val cid = "channelType:channelId"
    private const val parentMessageId = "parentMessageId"
    private const val watcherCount = 3
    private const val unreadChannels = 5
    private const val unreadMessages = 1
    private const val totalUnreadCount = 4
    private val groupedUnreadChannels = mapOf("direct" to 2, "support" to 5)
    private val user = User(
        id = "bender",
        role = "user",
        language = "en",
        invisible = false,
        banned = false,
        online = true,
        createdAt = date,
        updatedAt = date,
        lastActive = date,
        unreadChannels = 2,
        totalUnreadCount = 26,
        name = "Bender",
        image = "https://api.adorable.io/avatars/285/bender.png",
        extraData = mutableMapOf(),
    )

    // User events carry only the common user fields, so none of the own-user state is set.
    private val commonFieldsUser = user.copy(invisible = null, unreadChannels = 0, totalUnreadCount = 0)
    private val privacyFieldsUser = commonFieldsUser.copy(invisible = false)

    /**
     * Reactions, polls and members embedded in an event are parsed by the generated models, so their
     * users are the shape the wire sends for anyone but the connected user: no unread counts, devices,
     * mutes or `invisible`.
     */
    private val nestedUser = User(
        id = "bender",
        role = "user",
        language = "en",
        banned = false,
        online = true,
        createdAt = date,
        updatedAt = date,
        lastActive = date,
        name = "Bender",
        image = "https://api.adorable.io/avatars/285/bender.png",
    )

    private val member = Member(
        nestedUser,
        channelRole = "channel_member",
        createdAt = date,
        updatedAt = date,
        banned = true,
        shadowBanned = true,
        notificationsMuted = true,
        // The hand-written member DTO left user_id undeclared, so it stays in extraData.
        extraData = mapOf("user_id" to "bender"),
    )

    private val giphyCommand = Command(
        name = "giphy",
        description = "Post a random gif to the channel",
        args = "[text]",
        set = "fun_set",
    )

    private val config = Config(
        createdAt = date,
        updatedAt = date,
        name = "team",
        typingEventsEnabled = true,
        readEventsEnabled = true,
        connectEventsEnabled = true,
        searchEnabled = true,
        isReactionsEnabled = true,
        isThreadEnabled = true,
        muteEnabled = true,
        uploadsEnabled = true,
        urlEnrichmentEnabled = true,
        customEventsEnabled = true,
        pushNotificationsEnabled = true,
        messageRetention = "infinite",
        maxMessageLength = 5000,
        automod = "disabled",
        automodBehavior = "flag",
        blocklistBehavior = "flag",
        commands = mutableListOf(giphyCommand),
    )

    private val channel = Channel(
        id = channelId,
        type = channelType,
        createdAt = date,
        updatedAt = date,
        createdBy = commonFieldsUser,
        frozen = false,
        members = listOf(member),
        memberCount = 1,
        config = config,
        lastMessageAt = date,
    )

    private val channelInfo = ChannelInfo(
        cid = channel.cid,
        memberCount = channel.memberCount,
        id = channel.id,
        type = channel.type,
        name = "Channel Name",
        image = "https://domain.io/avatars/285/channel.png",
    )

    private val messageAttachment = Attachment(
        type = "image",
        imageUrl = "https://example.com/image.png",
        thumbUrl = "https://example.com/thumb.png",
        fileSize = 1234,
        mimeType = "image/png",
    )

    private val messageReaction = Reaction(
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        type = "like",
        score = 1,
        user = nestedUser,
        userId = "bender",
        createdAt = date,
        updatedAt = date,
    )

    private val message = Message(
        id = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        text = "Hello",
        html = "<p>Hello</p>",
        user = user,
        createdAt = date,
        updatedAt = date,
        cid = channel.cid,
        type = "regular",
        channelInfo = channelInfo,
        attachments = listOf(messageAttachment),
        latestReactions = listOf(messageReaction),
        ownReactions = listOf(messageReaction),
        reactionCounts = mapOf("like" to 1),
        reactionScores = mapOf("like" to 1),
        mentionedUsers = listOf(user),
        replyCount = 1,
        threadParticipants = listOf(user),
    )

    /** The channel as the wire sends it: `disabled` always present, kept in extra data like the hand-written DTO. */
    private val wireChannel = channel.copy(extraData = channel.extraData + ("disabled" to false))

    /** The message as reaction events send it: common-field users and no nested channel. */
    private val reactionEventMessage = message.copy(
        user = nestedUser,
        mentionedUsers = listOf(nestedUser),
        threadParticipants = listOf(nestedUser),
        channelInfo = null,
    )

    /** A message inside a channel event: it carries no channel of its own, so its channel info is the event's. */
    private val channelEventMessage = message.copy(
        user = nestedUser,
        mentionedUsers = listOf(nestedUser),
        threadParticipants = listOf(nestedUser),
        channelInfo = ChannelInfo(cid = cid, id = channelId, type = channelType, memberCount = 1),
    )

    private val reaction = Reaction(
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        type = "type",
        score = 3,
        user = nestedUser,
        userId = "bender",
        createdAt = date,
        updatedAt = date,
    )

    private val poll = Poll(
        id = "poll-id",
        name = "Test Poll",
        description = "A test poll",
        options = listOf(Option(id = "option-1", text = "Option 1")),
        votingVisibility = VotingVisibility.PUBLIC,
        enforceUniqueVote = true,
        maxVotesAllowed = 1,
        allowUserSuggestedOptions = false,
        allowAnswers = true,
        voteCount = 1,
        voteCountsByOption = mapOf("option-1" to 1),
        votes = emptyList(),
        ownVotes = emptyList(),
        createdAt = date,
        updatedAt = date,
        closed = false,
        answersCount = 0,
        answers = emptyList(),
        createdBy = nestedUser,
    )

    private val vote = Vote(
        id = "vote-id",
        pollId = "poll-id",
        optionId = "option-1",
        createdAt = date,
        updatedAt = date,
        user = nestedUser,
    )

    private val answer = Answer(
        id = "answer-id",
        pollId = "poll-id",
        text = "My answer",
        createdAt = date,
        updatedAt = date,
        user = nestedUser,
    )

    private val draftMessage = DraftMessage(
        id = "draft-message-id",
        cid = cid,
        text = "Draft text",
        command = "giphy",
        args = "cat",
        extraData = mapOf("flair" to "gold"),
        createdAt = date,
    )

    private val reminder = MessageReminder(
        remindAt = date,
        cid = cid,
        channel = null,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        message = null,
        createdAt = date,
        updatedAt = date,
    )

    private val chatError = ChatError(
        code = 4,
        message = "Token expired",
        statusCode = 401,
        duration = "0.5ms",
        moreInfo = "https://getstream.io/chat/docs/",
    )

    private val channelDeletedEvent = ChannelDeletedEvent(
        type = EventType.CHANNEL_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
        user = commonFieldsUser,
    )

    private val channelHiddenEvent = ChannelHiddenEvent(
        type = EventType.CHANNEL_HIDDEN,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        user = commonFieldsUser,
        channel = wireChannel,
        clearHistory = true,
    )

    private val channelTruncatedEvent = ChannelTruncatedEvent(
        type = EventType.CHANNEL_TRUNCATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
        user = commonFieldsUser,
        message = null,
    )
    private val channelTruncatedServerSideEvent = ChannelTruncatedEvent(
        type = EventType.CHANNEL_TRUNCATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
        user = null,
        message = null,
    )
    private val channelUpdatedEvent = ChannelUpdatedEvent(
        type = EventType.CHANNEL_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = channelEventMessage,
        channel = wireChannel,
    )
    private val channelUpdatedByUserEvent = ChannelUpdatedByUserEvent(
        type = EventType.CHANNEL_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        user = commonFieldsUser,
        channel = wireChannel,
        message = channelEventMessage,
    )
    private val channelVisibleEvent = ChannelVisibleEvent(
        type = EventType.CHANNEL_VISIBLE,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
        user = commonFieldsUser,
    )
    private val memberAddedEvent = MemberAddedEvent(
        type = EventType.MEMBER_ADDED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        member = member,
        channelMemberCount = wireChannel.memberCount,
    )
    private val memberRemovedEvent = MemberRemovedEvent(
        type = EventType.MEMBER_REMOVED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        member = member,
        channelMemberCount = wireChannel.memberCount,
    )
    private val memberUpdatedEvent = MemberUpdatedEvent(
        type = EventType.MEMBER_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        member = member,
    )

    /** The message as message events send it: common-field users and no nested channel. */
    private val messageEventMessage = message.copy(
        user = nestedUser,
        mentionedUsers = listOf(nestedUser),
        threadParticipants = listOf(nestedUser),
        channelInfo = null,
    )

    private val messageDeletedEvent = MessageDeletedEvent(
        type = EventType.MESSAGE_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = messageEventMessage,
        hardDelete = false,
        channelMessageCount = 1,
        deletedForMe = false,
    )
    private val messageDeletedServerSideEvent = MessageDeletedEvent(
        type = EventType.MESSAGE_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = null,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = messageEventMessage,
        hardDelete = true,
        channelMessageCount = 1,
        deletedForMe = true,
    )
    private val messageReadEvent = MessageReadEvent(
        type = EventType.MESSAGE_READ,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        lastReadMessageId = message.id,
        team = null,
    )
    private val messageUpdatedEvent = MessageUpdatedEvent(
        type = EventType.MESSAGE_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = messageEventMessage,
    )
    private val notificationAddedToChannelEvent = NotificationAddedToChannelEvent(
        type = EventType.NOTIFICATION_ADDED_TO_CHANNEL,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
        member = member,
        totalUnreadCount = totalUnreadCount,
        unreadChannels = unreadChannels,
    )
    private val notificationChannelDeletedEvent = NotificationChannelDeletedEvent(
        type = EventType.NOTIFICATION_CHANNEL_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
        groupedUnreadChannels = groupedUnreadChannels,
    )
    private val notificationChannelPartialUpdatedEvent = NotificationChannelPartialUpdatedEvent(
        type = EventType.NOTIFICATION_CHANNEL_PARTIAL_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = Channel(
            id = channelId,
            type = channelType,
            name = "Channel name",
            image = "https://example.com/channel.png",
            frozen = true,
            createdAt = date,
            updatedAt = date,
            lastMessageAt = date,
            team = "team1",
            extraData = mutableMapOf("group" to "current", "disabled" to false),
        ),
    )
    private val notificationChannelTruncatedEvent = NotificationChannelTruncatedEvent(
        type = EventType.NOTIFICATION_CHANNEL_TRUNCATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
    )
    private val notificationInviteAcceptedEvent = NotificationInviteAcceptedEvent(
        type = EventType.NOTIFICATION_INVITE_ACCEPTED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        user = commonFieldsUser,
        member = member,
        channel = wireChannel,
    )
    private val notificationInviteRejectedEvent = NotificationInviteRejectedEvent(
        type = EventType.NOTIFICATION_INVITE_REJECTED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        user = commonFieldsUser,
        member = member,
        channel = wireChannel,
        channelMemberCount = wireChannel.memberCount,
    )
    private val notificationInvitedEvent = NotificationInvitedEvent(
        type = EventType.NOTIFICATION_INVITED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        user = commonFieldsUser,
        member = member,
    )
    private val notificationMarkReadEvent = NotificationMarkReadEvent(
        type = EventType.NOTIFICATION_MARK_READ,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        totalUnreadCount = totalUnreadCount,
        unreadChannels = unreadChannels,
        lastReadMessageId = message.id,
        groupedUnreadChannels = groupedUnreadChannels,
    )
    private val notificationMarkUnreadEvent = NotificationMarkUnreadEvent(
        type = EventType.NOTIFICATION_MARK_UNREAD,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        totalUnreadCount = totalUnreadCount,
        unreadChannels = unreadChannels,
        unreadMessages = unreadMessages,
        firstUnreadMessageId = message.id,
        lastReadMessageAt = date,
        lastReadMessageId = parentMessageId,
        groupedUnreadChannels = groupedUnreadChannels,
    )
    private val notificationSoftUnreadClearedEvent = NotificationSoftUnreadClearedEvent(
        type = EventType.NOTIFICATION_SOFT_UNREAD_CLEARED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        totalUnreadCount = totalUnreadCount,
        unreadChannels = unreadChannels,
        unreadThreads = 1,
    )
    private val notificationMessageNewEvent = NotificationMessageNewEvent(
        type = EventType.NOTIFICATION_MESSAGE_NEW,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
        message = message.copy(
            user = nestedUser,
            mentionedUsers = listOf(nestedUser),
            threadParticipants = listOf(nestedUser),
            channelInfo = ChannelInfo(cid = cid, id = channelId, type = channelType, memberCount = 1),
        ),
        totalUnreadCount = totalUnreadCount,
        unreadChannels = unreadChannels,
        groupedUnreadChannels = groupedUnreadChannels,
    )
    private val notificationRemovedFromChannelEvent = NotificationRemovedFromChannelEvent(
        type = EventType.NOTIFICATION_REMOVED_FROM_CHANNEL,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        channel = wireChannel,
        member = member,
    )
    private val reactionDeletedEvent = ReactionDeletedEvent(
        type = EventType.REACTION_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = reactionEventMessage,
        reaction = reaction,
    )
    private val reactionNewEvent = ReactionNewEvent(
        type = EventType.REACTION_NEW,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = reactionEventMessage,
        reaction = reaction,
    )
    private val reactionUpdateEvent = ReactionUpdateEvent(
        type = EventType.REACTION_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = reactionEventMessage,
        reaction = reaction,
    )
    private val typingStartEvent = TypingStartEvent(
        type = EventType.TYPING_START,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        parentId = parentMessageId,
    )
    private val typingStopEvent = TypingStopEvent(
        type = EventType.TYPING_STOP,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        parentId = parentMessageId,
    )

    private val channelUserBannedEvent = ChannelUserBannedEvent(
        type = EventType.USER_BANNED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        user = commonFieldsUser,
        expiration = date,
        shadow = false,
    )
    private val globalUserBannedEvent = GlobalUserBannedEvent(
        type = EventType.USER_BANNED,
        user = commonFieldsUser,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
    )
    private val userDeletedEvent = UserDeletedEvent(
        type = EventType.USER_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
    )
    private val userPresenceChangedEvent = UserPresenceChangedEvent(
        type = EventType.USER_PRESENCE_CHANGED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
    )
    private val userStartWatchingEvent = UserStartWatchingEvent(
        type = EventType.USER_WATCHING_START,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        watcherCount = watcherCount,
        channelType = channelType,
        channelId = channelId,
        user = commonFieldsUser,
    )
    private val userStopWatchingEvent = UserStopWatchingEvent(
        type = EventType.USER_WATCHING_STOP,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        watcherCount = watcherCount,
        channelType = channelType,
        channelId = channelId,
        user = commonFieldsUser,
    )
    private val channelUserUnbannedEvent = ChannelUserUnbannedEvent(
        type = EventType.USER_UNBANNED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
    )
    private val globalUserUnbannedEvent = GlobalUserUnbannedEvent(
        type = EventType.USER_UNBANNED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
    )
    private val userUpdatedEvent = UserUpdatedEvent(
        type = EventType.USER_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = privacyFieldsUser,
    )
    private val healthEvent = HealthEvent(
        type = EventType.HEALTH_CHECK,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        connectionId = connectionId,
    )

    // The own-user payload declares language, unread_count and unread_threads, which the per-event
    // user shape does not carry.
    private val ownUser = user.copy(language = "en")

    private val connectedEvent = ConnectedEvent(
        type = EventType.HEALTH_CHECK,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        me = ownUser,
        connectionId = connectionId,
    )
    private val notificationChannelMutesUpdatedEvent = NotificationChannelMutesUpdatedEvent(
        type = EventType.NOTIFICATION_CHANNEL_MUTES_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        me = ownUser,
    )
    private val notificationMutesUpdatedEvent = NotificationMutesUpdatedEvent(
        type = EventType.NOTIFICATION_MUTES_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        me = ownUser,
    )

    /** The message as message.new sends it: common-field users, channel info built from the event. */
    private val newMessageEventMessage = message.copy(
        user = nestedUser,
        mentionedUsers = listOf(nestedUser),
        threadParticipants = listOf(nestedUser),
        channelInfo = ChannelInfo(cid = cid, id = channelId, type = channelType, memberCount = 0),
    )

    private val newMessageEvent = NewMessageEvent(
        type = EventType.MESSAGE_NEW,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = newMessageEventMessage,
        watcherCount = watcherCount,
        totalUnreadCount = totalUnreadCount,
        unreadChannels = unreadChannels,
        channelMessageCount = 1,
        groupedUnreadChannels = groupedUnreadChannels,
    )
    private val newMessageWithoutUnreadCountsEvent = NewMessageEvent(
        type = EventType.MESSAGE_NEW,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = newMessageEventMessage,
        watcherCount = watcherCount,
        channelMessageCount = 1,
    )
    private val unknownEvent = UnknownEvent(
        type = EventType.UNKNOWN,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = null,
        rawData = mapOf("type" to EventType.UNKNOWN, "created_at" to dateString),
    )
    private val otherUnknownEvent = UnknownEvent(
        type = "some.unknown.type",
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = null,
        rawData = mapOf("type" to "some.unknown.type", "created_at" to dateString),
    )
    private val markAllReadEvent = MarkAllReadEvent(
        type = EventType.NOTIFICATION_MARK_READ,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        groupedUnreadChannels = groupedUnreadChannels,
    )
    private val connectionErrorEvent = ConnectionErrorEvent(
        type = EventType.CONNECTION_ERROR,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        connectionId = connectionId,
        error = chatError,
    )
    private val draftMessageUpdatedEvent = DraftMessageUpdatedEvent(
        type = EventType.DRAFT_MESSAGE_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        draftMessage = draftMessage,
    )
    private val draftMessageDeletedEvent = DraftMessageDeletedEvent(
        type = EventType.DRAFT_MESSAGE_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        draftMessage = draftMessage,
    )
    private val messageDeliveredEvent = MessageDeliveredEvent(
        type = EventType.MESSAGE_DELIVERED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        lastDeliveredAt = date,
        lastDeliveredMessageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
    )
    private val notificationThreadMessageNewEvent = NotificationThreadMessageNewEvent(
        type = EventType.NOTIFICATION_THREAD_MESSAGE_NEW,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        message = message.copy(
            user = nestedUser,
            mentionedUsers = listOf(nestedUser),
            threadParticipants = listOf(nestedUser),
            channelInfo = ChannelInfo(cid = cid, id = channelId, type = channelType, memberCount = 1),
        ),
        channel = wireChannel,
        unreadThreads = 1,
        unreadThreadMessages = 2,
    )
    private val pollUpdatedEvent = PollUpdatedEvent(
        type = EventType.POLL_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        poll = poll,
    )
    private val pollDeletedEvent = PollDeletedEvent(
        type = EventType.POLL_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        poll = poll,
    )
    private val pollClosedEvent = PollClosedEvent(
        type = EventType.POLL_CLOSED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        poll = poll,
    )
    private val voteCastedEvent = VoteCastedEvent(
        type = EventType.POLL_VOTE_CASTED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        poll = poll,
        newVote = vote,
    )
    private val answerCastedEvent = AnswerCastedEvent(
        type = EventType.POLL_VOTE_CASTED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        poll = poll,
        newAnswer = answer,
    )
    private val voteChangedEvent = VoteChangedEvent(
        type = EventType.POLL_VOTE_CHANGED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        poll = poll,
        newVote = vote,
    )
    private val voteRemovedEvent = VoteRemovedEvent(
        type = EventType.POLL_VOTE_REMOVED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        poll = poll,
        removedVote = vote,
    )
    private val reminderCreatedEvent = ReminderCreatedEvent(
        type = EventType.REMINDER_CREATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        userId = "bender",
        reminder = reminder,
    )
    private val reminderUpdatedEvent = ReminderUpdatedEvent(
        type = EventType.REMINDER_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        userId = "bender",
        reminder = reminder,
    )
    private val reminderDeletedEvent = ReminderDeletedEvent(
        type = EventType.REMINDER_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        userId = "bender",
        reminder = reminder,
    )
    private val notificationReminderDueEvent = NotificationReminderDueEvent(
        type = EventType.NOTIFICATION_REMINDER_DUE,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        userId = "bender",
        reminder = reminder,
    )
    private val aiIndicatorUpdatedEvent = AIIndicatorUpdatedEvent(
        type = EventType.AI_TYPING_INDICATOR_UPDATED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        aiState = "AI_STATE_THINKING",
        messageId = "09afcd85-9dbb-4da8-8d85-5a6b4268d755",
        aiMessage = "Thinking about it",
    )
    private val aiIndicatorClearEvent = AIIndicatorClearEvent(
        type = EventType.AI_TYPING_INDICATOR_CLEAR,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
    )
    private val aiIndicatorStopEvent = AIIndicatorStopEvent(
        type = EventType.AI_TYPING_INDICATOR_STOP,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
    )
    private val userMessagesDeletedEvent = UserMessagesDeletedEvent(
        type = EventType.USER_MESSAGES_DELETED,
        createdAt = date,
        rawCreatedAt = streamDateFormatter.format(date),
        user = commonFieldsUser,
        cid = cid,
        channelType = channelType,
        channelId = channelId,
        hardDelete = false,
    )

    private val events: List<ChatEvent> = listOf(
        channelTruncatedEvent,
        channelTruncatedServerSideEvent,
        channelUpdatedEvent,
        channelUpdatedByUserEvent,
        channelVisibleEvent,
        memberAddedEvent,
        memberRemovedEvent,
        memberUpdatedEvent,
        messageDeletedEvent,
        messageDeletedServerSideEvent,
        messageReadEvent,
        messageUpdatedEvent,
        notificationAddedToChannelEvent,
        notificationChannelDeletedEvent,
        notificationChannelPartialUpdatedEvent,
        notificationChannelTruncatedEvent,
        notificationInviteAcceptedEvent,
        notificationInviteRejectedEvent,
        notificationInvitedEvent,
        notificationMarkReadEvent,
        notificationMarkUnreadEvent,
        notificationSoftUnreadClearedEvent,
        notificationMessageNewEvent,
        notificationRemovedFromChannelEvent,
        reactionDeletedEvent,
        reactionNewEvent,
        reactionUpdateEvent,
        typingStartEvent,
        typingStopEvent,
        channelUserBannedEvent,
        globalUserBannedEvent,
        userDeletedEvent,
        userPresenceChangedEvent,
        userStartWatchingEvent,
        userStopWatchingEvent,
        channelUserUnbannedEvent,
        globalUserUnbannedEvent,
        userUpdatedEvent,
        channelDeletedEvent,
        channelHiddenEvent,
        notificationChannelMutesUpdatedEvent,
        notificationMutesUpdatedEvent,
        newMessageEvent,
        newMessageWithoutUnreadCountsEvent,
        markAllReadEvent,
        connectionErrorEvent,
        draftMessageUpdatedEvent,
        draftMessageDeletedEvent,
        messageDeliveredEvent,
        notificationThreadMessageNewEvent,
        pollUpdatedEvent,
        pollDeletedEvent,
        pollClosedEvent,
        voteCastedEvent,
        answerCastedEvent,
        voteChangedEvent,
        voteRemovedEvent,
        reminderCreatedEvent,
        reminderUpdatedEvent,
        reminderDeletedEvent,
        notificationReminderDueEvent,
        aiIndicatorUpdatedEvent,
        aiIndicatorClearEvent,
        aiIndicatorStopEvent,
        userMessagesDeletedEvent,
    )

    @Suppress("LongMethod")
    private fun eventArgumentsList() = listOf(
        Arguments.of(createChannelTruncatedEventStringJson(), channelTruncatedEvent),
        Arguments.of(createChannelTruncatedServerSideEventStringJson(), channelTruncatedServerSideEvent),
        Arguments.of(createChannelUpdatedEventStringJson(), channelUpdatedEvent),
        Arguments.of(createChannelUpdatedByUserEventStringJson(), channelUpdatedByUserEvent),
        Arguments.of(createChannelVisibleEventStringJson(), channelVisibleEvent),
        Arguments.of(createMemberAddedEventStringJson(), memberAddedEvent),
        Arguments.of(createMemberRemovedEventStringJson(), memberRemovedEvent),
        Arguments.of(createMemberUpdatedEventStringJson(), memberUpdatedEvent),
        Arguments.of(createMessageDeletedEventStringJson(), messageDeletedEvent),
        Arguments.of(createMessageDeletedServerSideEventStringJson(), messageDeletedServerSideEvent),
        Arguments.of(createMessageReadEventStringJson(), messageReadEvent),
        Arguments.of(createMessageUpdatedEventStringJson(), messageUpdatedEvent),
        Arguments.of(createNotificationAddedToChannelEventStringJson(), notificationAddedToChannelEvent),
        Arguments.of(createNotificationChannelDeletedEventStringJson(), notificationChannelDeletedEvent),
        Arguments.of(createNotificationChannelPartialUpdatedEventStringJson(), notificationChannelPartialUpdatedEvent),
        Arguments.of(createNotificationChannelTruncatedEventStringJson(), notificationChannelTruncatedEvent),
        Arguments.of(createNotificationInviteAcceptedEventStringJson(), notificationInviteAcceptedEvent),
        Arguments.of(createNotificationInviteRejectedEventStringJson(), notificationInviteRejectedEvent),
        Arguments.of(createNotificationInvitedEventStringJson(), notificationInvitedEvent),
        Arguments.of(createNotificationMarkReadEventStringJson(), notificationMarkReadEvent),
        Arguments.of(createNotificationMarkUnreadEventStringJson(), notificationMarkUnreadEvent),
        Arguments.of(createNotificationSoftUnreadClearedEventStringJson(), notificationSoftUnreadClearedEvent),
        Arguments.of(createNotificationMessageNewEventStringJson(), notificationMessageNewEvent),
        Arguments.of(createNotificationRemovedFromChannelEventStringJson(), notificationRemovedFromChannelEvent),
        Arguments.of(createReactionDeletedEventStringJson(), reactionDeletedEvent),
        Arguments.of(createReactionNewEventStringJson(), reactionNewEvent),
        Arguments.of(createReactionUpdateEventStringJson(), reactionUpdateEvent),
        Arguments.of(createTypingStartEventStringJson(), typingStartEvent),
        Arguments.of(createTypingStopEventStringJson(), typingStopEvent),
        Arguments.of(createChannelUserBannedEventStringJson(), channelUserBannedEvent),
        Arguments.of(createGlobalUserBannedEventStringJson(), globalUserBannedEvent),
        Arguments.of(createUserDeletedEventStringJson(), userDeletedEvent),
        Arguments.of(createUserPresenceChangedEventStringJson(), userPresenceChangedEvent),
        Arguments.of(createUserStartWatchingEventStringJson(), userStartWatchingEvent),
        Arguments.of(createUserStopWatchingEventStringJson(), userStopWatchingEvent),
        Arguments.of(createChannelUserUnbannedEventStringJson(), channelUserUnbannedEvent),
        Arguments.of(createGlobalUserUnbannedEventStringJson(), globalUserUnbannedEvent),
        Arguments.of(createUserUpdatedEventStringJson(), userUpdatedEvent),
        Arguments.of(createConnectedEventStringJson(), connectedEvent),
        Arguments.of(createConnectedEventStringJson(null), healthEvent),
        Arguments.of(createChannelDeletedEventStringJson(), channelDeletedEvent),
        Arguments.of(createChannelHiddenEventStringJson(), channelHiddenEvent),
        Arguments.of(createHealthEventStringJson(), healthEvent),
        Arguments.of(createNotificationChannelMutesUpdatedEventStringJson(), notificationChannelMutesUpdatedEvent),
        Arguments.of(createNotificationMutesUpdatedEventStringJson(), notificationMutesUpdatedEvent),
        Arguments.of(createNewMessageEventStringJson(), newMessageEvent),
        Arguments.of(createNewMessageWithoutUnreadCountsEventStringJson(), newMessageWithoutUnreadCountsEvent),
        Arguments.of(createUnknownEventStringJson(), unknownEvent),
        Arguments.of(createUnknownEventStringJson("some.unknown.type"), otherUnknownEvent),
        Arguments.of(createMarkAllReadEventStringJson(), markAllReadEvent),
        Arguments.of(createConnectionErrorEventStringJson(), connectionErrorEvent),
        Arguments.of(createDraftMessageUpdatedEventStringJson(), draftMessageUpdatedEvent),
        Arguments.of(createDraftMessageDeletedEventStringJson(), draftMessageDeletedEvent),
        Arguments.of(createMessageDeliveredEventStringJson(), messageDeliveredEvent),
        Arguments.of(createNotificationThreadMessageNewEventStringJson(), notificationThreadMessageNewEvent),
        Arguments.of(createPollUpdatedEventStringJson(), pollUpdatedEvent),
        Arguments.of(createPollDeletedEventStringJson(), pollDeletedEvent),
        Arguments.of(createPollClosedEventStringJson(), pollClosedEvent),
        Arguments.of(createVoteCastedEventStringJson(), voteCastedEvent),
        Arguments.of(createAnswerCastedEventStringJson(), answerCastedEvent),
        Arguments.of(createVoteChangedEventStringJson(), voteChangedEvent),
        Arguments.of(createVoteRemovedEventStringJson(), voteRemovedEvent),
        Arguments.of(createReminderCreatedEventStringJson(), reminderCreatedEvent),
        Arguments.of(createReminderUpdatedEventStringJson(), reminderUpdatedEvent),
        Arguments.of(createReminderDeletedEventStringJson(), reminderDeletedEvent),
        Arguments.of(createNotificationReminderDueEventStringJson(), notificationReminderDueEvent),
        Arguments.of(createAIIndicatorUpdatedEventStringJson(), aiIndicatorUpdatedEvent),
        Arguments.of(createAIIndicatorClearEventStringJson(), aiIndicatorClearEvent),
        Arguments.of(createAIIndicatorStopEventStringJson(), aiIndicatorStopEvent),
        Arguments.of(createUserMessagesDeletedEventStringJson(), userMessagesDeletedEvent),
    )

    fun randomEvent(): ChatEvent = events.random()

    @JvmStatic
    fun eventAdapterArgumentsList() = eventArgumentsList()

    @JvmStatic
    fun chatParserEventArgumentsList() = eventArgumentsList()
}
