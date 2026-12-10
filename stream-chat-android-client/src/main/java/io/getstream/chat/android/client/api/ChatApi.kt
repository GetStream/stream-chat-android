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

package io.getstream.chat.android.client.api

import androidx.annotation.CheckResult
import io.getstream.chat.android.client.api.models.GetThreadOptions
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination
import io.getstream.chat.android.client.api.models.QueryChannelRequest
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryChannelsResult
import io.getstream.chat.android.client.api.models.QueryThreadsRequest
import io.getstream.chat.android.client.api.models.QueryUsersRequest
import io.getstream.chat.android.client.api.models.SendActionRequest
import io.getstream.chat.android.client.api.models.UpdatePollRequest
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.parser2.SyncedEvents
import io.getstream.chat.android.client.scheduled.ScheduleMessageResult
import io.getstream.chat.android.client.utils.ProgressCallback
import io.getstream.chat.android.models.Answer
import io.getstream.chat.android.models.AppSettings
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.BannedUser
import io.getstream.chat.android.models.BannedUsersSort
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.ChatPreferences
import io.getstream.chat.android.models.CreatePollParams
import io.getstream.chat.android.models.Device
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.DraftsSort
import io.getstream.chat.android.models.FilterObject
import io.getstream.chat.android.models.Flag
import io.getstream.chat.android.models.GroupedChannels
import io.getstream.chat.android.models.GroupedChannelsGroupQuery
import io.getstream.chat.android.models.GuestUser
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.MemberData
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageReminder
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.PendingMessage
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.PollOption
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.PushSchedule
import io.getstream.chat.android.models.QueryDraftsResult
import io.getstream.chat.android.models.QueryMessageMarksResult
import io.getstream.chat.android.models.QueryPollAnswersResult
import io.getstream.chat.android.models.QueryPollVotesResult
import io.getstream.chat.android.models.QueryPollsResult
import io.getstream.chat.android.models.QueryReactionsResult
import io.getstream.chat.android.models.QueryRemindersResult
import io.getstream.chat.android.models.QueryScheduledMessagesResult
import io.getstream.chat.android.models.QueryThreadsResult
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.Role
import io.getstream.chat.android.models.RoleType
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.ScheduledMessageQueryStatus
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.SearchAllResult
import io.getstream.chat.android.models.SearchMessagesResult
import io.getstream.chat.android.models.Thread
import io.getstream.chat.android.models.ThreadInfo
import io.getstream.chat.android.models.UnreadCounts
import io.getstream.chat.android.models.UploadedFile
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserBlock
import io.getstream.chat.android.models.UserGroup
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.result.call.Call
import okhttp3.ResponseBody
import java.io.File
import java.util.Date

@Suppress("TooManyFunctions", "LongParameterList")
internal interface ChatApi {

    fun setConnection(userId: String, connectionId: String)

    fun appSettings(): Call<AppSettings>

    /**
     * @param transform Whether to run the file through the configured file transformer before uploading it.
     * Pass false when [file] has already been transformed.
     */
    @CheckResult
    fun sendFile(
        channelType: String,
        channelId: String,
        file: File,
        messageId: String?,
        callback: ProgressCallback? = null,
        transform: Boolean = true,
    ): Call<UploadedFile>

    /**
     * @param transform Whether to run the file through the configured file transformer before uploading it.
     * Pass false when [file] has already been transformed.
     */
    @CheckResult
    fun sendImage(
        channelType: String,
        channelId: String,
        file: File,
        messageId: String?,
        callback: ProgressCallback? = null,
        transform: Boolean = true,
    ): Call<UploadedFile>

    @CheckResult
    fun deleteFile(channelType: String, channelId: String, url: String): Call<Unit>

    @CheckResult
    fun deleteImage(channelType: String, channelId: String, url: String): Call<Unit>

    @CheckResult
    fun uploadFile(
        file: File,
        progressCallback: ProgressCallback?,
    ): Call<UploadedFile>

    @CheckResult
    fun deleteFile(
        url: String,
    ): Call<Unit>

    @CheckResult
    fun uploadImage(
        file: File,
        progressCallback: ProgressCallback?,
    ): Call<UploadedFile>

    @CheckResult
    fun deleteImage(
        url: String,
    ): Call<Unit>

    @CheckResult
    fun addDevice(device: Device): Call<Unit>

    @CheckResult
    fun deleteDevice(id: String): Call<Unit>

    @CheckResult
    fun getDevices(): Call<List<Device>>

    @CheckResult
    fun setUserPushPreference(level: PushPreferenceLevel): Call<PushPreference>

    @CheckResult
    fun snoozeUserPushNotifications(until: Date): Call<PushPreference>

    @CheckResult
    fun setUserPushSchedule(schedule: PushSchedule): Call<PushPreference>

    @CheckResult
    fun removeUserPushSchedule(): Call<PushPreference>

    @CheckResult
    fun setChannelPushPreference(cid: String, level: PushPreferenceLevel): Call<PushPreference>

    @CheckResult
    fun snoozeChannelPushNotifications(cid: String, until: Date): Call<PushPreference>

    @CheckResult
    fun setUserChatPreferences(preferences: ChatPreferences): Call<PushPreference>

    @CheckResult
    fun setChannelChatPreferences(cid: String, preferences: ChatPreferences): Call<PushPreference>

    @CheckResult
    fun createUserGroup(
        name: String,
        id: String? = null,
        description: String? = null,
        teamId: String? = null,
        memberIds: List<String>? = null,
    ): Call<UserGroup>

    @CheckResult
    fun queryUserGroups(
        limit: Int? = null,
        idGt: String? = null,
        createdAtGt: String? = null,
        teamId: String? = null,
    ): Call<List<UserGroup>>

    @CheckResult
    fun searchUserGroups(
        query: String,
        limit: Int? = null,
        teamId: String? = null,
        nameGt: String? = null,
        idGt: String? = null,
    ): Call<List<UserGroup>>

    @CheckResult
    fun getUserGroup(
        id: String,
        teamId: String? = null,
    ): Call<UserGroup>

    @CheckResult
    fun updateUserGroup(
        id: String,
        name: String? = null,
        description: String? = null,
        teamId: String? = null,
    ): Call<UserGroup>

    @CheckResult
    fun deleteUserGroup(
        id: String,
        teamId: String? = null,
    ): Call<Unit>

    @CheckResult
    fun addUserGroupMembers(
        id: String,
        memberIds: List<String>,
        asAdmin: Boolean? = null,
        teamId: String? = null,
    ): Call<UserGroup>

    @CheckResult
    fun removeUserGroupMembers(
        id: String,
        memberIds: List<String>,
        teamId: String? = null,
    ): Call<UserGroup>

    @CheckResult
    fun searchRoles(
        query: String,
        limit: Int? = null,
        roleType: RoleType? = null,
        includeGlobalRoles: Boolean? = null,
        nameGt: String? = null,
    ): Call<List<Role>>

    @CheckResult
    fun searchMessages(
        channelFilter: FilterObject,
        messageFilter: FilterObject,
        offset: Int?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Message>?,
    ): Call<SearchMessagesResult>

    @CheckResult
    fun searchAll(
        query: String,
        entities: Set<SearchAllEntity>?,
        limit: Int?,
        next: Map<SearchAllEntity, String>?,
        channelsMatchMemberNames: Boolean,
        messagesIncludeMembers: Boolean,
    ): Call<SearchAllResult>

    @CheckResult
    fun getRepliesMore(
        messageId: String,
        firstId: String,
        limit: Int,
    ): Call<List<Message>>

    @CheckResult
    fun getReplies(messageId: String, limit: Int): Call<List<Message>>

    @CheckResult
    fun getNewerReplies(
        parentId: String,
        limit: Int,
        lastId: String?,
    ): Call<List<Message>>

    @CheckResult
    fun getRepliesAround(
        parentId: String,
        aroundId: String,
        limit: Int,
    ): Call<List<Message>>

    @CheckResult
    fun getReactions(
        messageId: String,
        offset: Int,
        limit: Int,
    ): Call<List<Reaction>>

    @CheckResult
    fun queryReactions(
        messageId: String,
        filter: FilterObject?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Reaction>?,
    ): Call<QueryReactionsResult>

    @CheckResult
    fun sendReaction(reaction: Reaction, enforceUnique: Boolean, skipPush: Boolean): Call<Reaction>

    @CheckResult
    fun deleteReaction(messageId: String, reactionType: String): Call<Message>

    @CheckResult
    fun sendMessageMark(messageId: String, type: String): Call<MessageMark>

    @CheckResult
    fun queryMessageMarks(
        messageId: String,
        type: String?,
        limit: Int?,
        next: String?,
    ): Call<QueryMessageMarksResult>

    @CheckResult
    fun deleteMessage(
        messageId: String,
        hard: Boolean,
        deleteForMe: Boolean,
    ): Call<Message>

    @CheckResult
    fun sendAction(request: SendActionRequest): Call<Message>

    @CheckResult
    fun getMessage(messageId: String): Call<Message>

    @CheckResult
    fun getPendingMessage(messageId: String): Call<PendingMessage>

    @CheckResult
    fun sendMessage(
        channelType: String,
        channelId: String,
        message: Message,
    ): Call<Message>

    @CheckResult
    fun createDraftMessage(
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ): Call<DraftMessage>

    @CheckResult
    fun deleteDraftMessage(
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ): Call<Unit>

    @CheckResult
    fun queryDrafts(
        filter: FilterObject,
        limit: Int?,
        next: String?,
        sort: QuerySorter<DraftsSort>,
    ): Call<QueryDraftsResult>

    /**
     * Mutes the channel for the current user.
     *
     * @return The channel mutes the server returns for the request.
     */
    @CheckResult
    fun muteChannel(
        channelType: String,
        channelId: String,
        expiration: Int?,
    ): Call<List<ChannelMute>>

    @CheckResult
    fun unmuteChannel(
        channelType: String,
        channelId: String,
    ): Call<Unit>

    @CheckResult
    fun updateMessage(
        message: Message,
    ): Call<Message>

    @CheckResult
    fun partialUpdateMessage(
        messageId: String,
        set: Map<String, Any>,
        unset: List<String>,
        skipEnrichUrl: Boolean = false,
    ): Call<Message>

    @CheckResult
    fun stopWatching(
        channelType: String,
        channelId: String,
    ): Call<Unit>

    @CheckResult
    fun getPinnedMessages(
        channelType: String,
        channelId: String,
        limit: Int,
        sort: QuerySorter<Message>,
        pagination: PinnedMessagesPagination,
    ): Call<List<Message>>

    @CheckResult
    fun queryChannels(query: QueryChannelsRequest): Call<QueryChannelsResult>

    /**
     * Queries channels grouped into server-defined groups.
     *
     * Supports per-group request options (limit, next/prev cursors) and returns per-group
     * pagination cursors. Pagination (`next` or `prev` on any group) is only allowed when
     * exactly one group is requested.
     *
     * @param limit Default max channels per group when a group does not specify its own limit.
     * `null` uses the server default.
     * @param groups Optional per-group configuration keyed by group name. `null` returns the
     * server-defined default set.
     * @param sort The order of the channels in every group, or `null` for the server default.
     * @param watch Whether to start watching the returned channels for real-time events.
     * @param presence Whether to receive presence events for the members of the returned channels.
     *
     * @return A [Call] containing a [GroupedChannels] with per-group channels and cursors.
     */
    @CheckResult
    fun queryGroupedChannels(
        limit: Int?,
        groups: Map<String, GroupedChannelsGroupQuery>?,
        sort: QuerySorter<Channel>?,
        watch: Boolean,
        presence: Boolean,
    ): Call<GroupedChannels>

    @CheckResult
    fun updateUsers(users: List<User>): Call<List<User>>

    @CheckResult
    fun blockUser(userId: String): Call<UserBlock>

    @CheckResult
    fun unblockUser(userId: String): Call<Unit>

    @CheckResult
    fun queryBlockedUsers(): Call<List<UserBlock>>

    @CheckResult
    fun partialUpdateUser(
        id: String,
        set: Map<String, Any>,
        unset: List<String>,
    ): Call<List<User>>

    fun queryChannel(
        channelType: String,
        channelId: String = "",
        query: QueryChannelRequest,
    ): Call<Channel>

    @CheckResult
    fun updateChannel(
        channelType: String,
        channelId: String,
        extraData: Map<String, Any>,
        updateMessage: Message?,
    ): Call<Channel>

    @CheckResult
    fun updateChannelPartial(
        channelType: String,
        channelId: String,
        set: Map<String, Any>,
        unset: List<String>,
    ): Call<Channel>

    @CheckResult
    fun enableSlowMode(
        channelType: String,
        channelId: String,
        cooldownTimeInSeconds: Int,
    ): Call<Channel>

    @CheckResult
    fun disableSlowMode(
        channelType: String,
        channelId: String,
    ): Call<Channel>

    fun getUnreadCounts(): Call<UnreadCounts>

    @CheckResult
    fun markRead(
        channelType: String,
        channelId: String,
        messageId: String = "",
    ): Call<Unit>

    @CheckResult
    fun markDelivered(
        messages: List<Message>,
    ): Call<Unit>

    @CheckResult
    fun markThreadRead(
        channelType: String,
        channelId: String,
        threadId: String,
    ): Call<Unit>

    @CheckResult
    fun markUnread(
        channelType: String,
        channelId: String,
        messageId: String? = null,
        messageTimestamp: Date? = null,
        threadId: String? = null,
    ): Call<Unit>

    @CheckResult
    fun showChannel(channelType: String, channelId: String): Call<Unit>

    @CheckResult
    fun hideChannel(
        channelType: String,
        channelId: String,
        clearHistory: Boolean,
    ): Call<Unit>

    @CheckResult
    fun truncateChannel(
        channelType: String,
        channelId: String,
        systemMessage: Message?,
        hardDelete: Boolean,
        skipPush: Boolean,
    ): Call<Channel>

    @CheckResult
    fun rejectInvite(channelType: String, channelId: String): Call<Channel>

    @CheckResult
    fun muteCurrentUser(): Call<Mute>

    @CheckResult
    fun unmuteCurrentUser(): Call<Unit>

    @CheckResult
    fun acceptInvite(
        channelType: String,
        channelId: String,
        message: String?,
    ): Call<Channel>

    @CheckResult
    fun deleteChannel(channelType: String, channelId: String): Call<Channel>

    @CheckResult
    fun markAllRead(): Call<Unit>

    @CheckResult
    fun getGuestUser(userId: String, userName: String): Call<GuestUser>

    @CheckResult
    fun queryUsers(queryUsers: QueryUsersRequest): Call<List<User>>

    @CheckResult
    fun addMembers(
        channelType: String,
        channelId: String,
        members: List<MemberData>,
        systemMessage: Message?,
        hideHistory: Boolean?,
        hideHistoryBefore: Date?,
        skipPush: Boolean?,
    ): Call<Channel>

    @CheckResult
    fun removeMembers(
        channelType: String,
        channelId: String,
        members: List<String>,
        systemMessage: Message?,
        skipPush: Boolean?,
    ): Call<Channel>

    @CheckResult
    fun inviteMembers(
        channelType: String,
        channelId: String,
        members: List<String>,
        systemMessage: Message?,
        skipPush: Boolean?,
    ): Call<Channel>

    @CheckResult
    fun partialUpdateMember(
        channelType: String,
        channelId: String,
        set: Map<String, Any>,
        unset: List<String>,
    ): Call<Member>

    @CheckResult
    fun queryMembers(
        channelType: String,
        channelId: String,
        offset: Int,
        limit: Int,
        filter: FilterObject,
        sort: QuerySorter<Member>,
        members: List<Member>,
    ): Call<List<Member>>

    @CheckResult
    fun muteUser(
        userId: String,
        timeout: Int?,
    ): Call<Mute>

    @CheckResult
    fun unmuteUser(
        userId: String,
    ): Call<Unit>

    @CheckResult
    fun flagUser(
        userId: String,
        reason: String?,
        customData: Map<String, String>,
    ): Call<Flag>

    @CheckResult
    fun unflagUser(userId: String): Call<Flag>

    @CheckResult
    fun flagMessage(
        messageId: String,
        reason: String?,
        customData: Map<String, String>,
    ): Call<Flag>

    @CheckResult
    fun unflagMessage(messageId: String): Call<Flag>

    @CheckResult
    fun banUser(
        targetId: String,
        timeout: Int?,
        reason: String?,
        channelType: String,
        channelId: String,
        shadow: Boolean,
    ): Call<Unit>

    @CheckResult
    fun unbanUser(
        targetId: String,
        channelType: String,
        channelId: String,
        shadow: Boolean,
    ): Call<Unit>

    @CheckResult
    fun queryBannedUsers(
        filter: FilterObject,
        sort: QuerySorter<BannedUsersSort>,
        offset: Int?,
        limit: Int?,
        createdAtAfter: Date?,
        createdAtAfterOrEqual: Date?,
        createdAtBefore: Date?,
        createdAtBeforeOrEqual: Date?,
    ): Call<List<BannedUser>>

    @CheckResult
    fun sendEvent(
        eventType: String,
        channelType: String,
        channelId: String,
        extraData: Map<Any, Any>,
    ): Call<ChatEvent>

    @CheckResult
    fun translate(messageId: String, language: String): Call<Message>

    @CheckResult
    fun transcribeMessage(messageId: String): Call<Message>

    @CheckResult
    fun og(url: String): Call<Attachment>

    @CheckResult
    fun getSyncHistory(channelIds: List<String>, lastSyncAt: String, watch: Boolean): Call<SyncedEvents>

    @CheckResult
    fun downloadFile(fileUrl: String): Call<ResponseBody>

    /**
     * Query threads matching [query] request.
     *
     * @param query [QueryThreadsRequest] with query parameters to get matching users.
     */
    @CheckResult
    fun queryThreads(query: QueryThreadsRequest): Call<QueryThreadsResult>

    /**
     * Get a thread by [messageId].
     *
     * @param messageId The message id of the thread.
     * @param options The options for the request.
     */
    @CheckResult
    fun getThread(messageId: String, options: GetThreadOptions): Call<Thread>

    @CheckResult
    fun partialUpdateThread(
        messageId: String,
        set: Map<String, Any>,
        unset: List<String>,
    ): Call<ThreadInfo>

    @CheckResult
    fun createPoll(createPollParams: CreatePollParams): Call<Poll>

    @CheckResult
    fun updatePoll(request: UpdatePollRequest): Call<Poll>

    @CheckResult
    fun getPoll(pollId: String): Call<Poll>

    @CheckResult
    fun createPollOption(pollId: String, option: PollOption): Call<PollOption>

    @CheckResult
    fun updatePollOption(pollId: String, option: PollOption): Call<PollOption>

    @CheckResult
    fun deletePollOption(pollId: String, optionId: String): Call<Unit>

    @CheckResult
    fun queryPollVotes(
        pollId: String,
        filter: FilterObject?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Vote>?,
    ): Call<QueryPollVotesResult>

    @CheckResult
    fun queryPollAnswers(
        pollId: String,
        filter: FilterObject?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Answer>?,
    ): Call<QueryPollAnswersResult>

    @CheckResult
    fun queryPolls(
        filter: FilterObject?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Poll>?,
    ): Call<QueryPollsResult>

    @CheckResult
    fun castPollVote(messageId: String, pollId: String, optionId: String): Call<Vote>

    @CheckResult
    fun castPollAnswer(messageId: String, pollId: String, answer: String): Call<Vote>

    @CheckResult
    fun removePollVote(messageId: String, pollId: String, voteId: String): Call<Vote>

    @CheckResult
    fun partialUpdatePoll(pollId: String, set: Map<String, Any>, unset: List<String>): Call<Poll>

    @CheckResult
    fun closePoll(pollId: String): Call<Poll>

    @CheckResult
    fun deletePoll(pollId: String): Call<Unit>

    @CheckResult
    fun createReminder(messageId: String, remindAt: Date?): Call<MessageReminder>

    @CheckResult
    fun updateReminder(messageId: String, remindAt: Date?): Call<MessageReminder>

    @CheckResult
    fun deleteReminder(messageId: String): Call<Unit>

    @CheckResult
    fun queryReminders(
        filter: FilterObject,
        limit: Int,
        next: String?,
        sort: QuerySorter<MessageReminder>,
    ): Call<QueryRemindersResult>

    @CheckResult
    fun scheduleMessage(
        channelType: String,
        channelId: String,
        message: Message,
        scheduledAt: Date,
    ): Call<ScheduleMessageResult>

    @CheckResult
    fun queryScheduledMessages(
        cid: String?,
        statuses: Set<ScheduledMessageQueryStatus>,
        limit: Int,
        next: String?,
    ): Call<QueryScheduledMessagesResult>

    @CheckResult
    fun updateScheduledMessage(id: String, message: Message?, scheduledAt: Date?): Call<ScheduledMessage>

    @CheckResult
    fun deleteScheduledMessage(id: String): Call<Unit>

    @CheckResult
    fun sendScheduledMessageNow(id: String): Call<ScheduledMessage>

    @CheckResult
    fun queryActiveLocations(): Call<List<Location>>

    @CheckResult
    fun updateLiveLocation(location: Location): Call<Location>

    @CheckResult
    fun stopLiveLocation(location: Location): Call<Location>

    fun warmUp()

    fun releaseConnection()
}
