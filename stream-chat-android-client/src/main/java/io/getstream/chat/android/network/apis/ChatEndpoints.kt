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

@file:Suppress(
    "ArrayInDataClass",
    "EnumEntryName",
    "RemoveRedundantQualifierName",
    "UnusedImport",
)

package io.getstream.chat.android.network.apis

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

internal interface ChatEndpoints {

    /**
     * Get App Settings
     * This Method returns the application settings
     */
    @GET("/api/v2/app")
    suspend fun getApp(): io.getstream.chat.android.network.models.GetApplicationResponse

    /**
     * Query channels
     * Query channels with filter query
     */
    @POST("/api/v2/chat/channels")
    suspend fun queryChannels(
        @Query("connection_id") connectionId: String? = null,
        @Body queryChannelsRequest: io.getstream.chat.android.network.models.QueryChannelsRequest,
    ): io.getstream.chat.android.network.models.QueryChannelsResponse

    /**
     * Mark channel message delivery status
     * Mark the status of a channel message delivered.
     */
    @POST("/api/v2/chat/channels/delivered")
    suspend fun markDelivered(
        @Body markDeliveredRequest: io.getstream.chat.android.network.models.MarkDeliveredRequest,
    ): io.getstream.chat.android.network.models.MarkDeliveredResponse

    /**
     * Grouped query channels
     * Query channels grouped into predefined buckets. Only available for enterprise apps.
     */
    @POST("/api/v2/chat/channels/grouped")
    suspend fun groupedQueryChannels(
        @Query("connection_id") connectionId: String? = null,
        @Body groupedQueryChannelsRequest: io.getstream.chat.android.network.models.GroupedQueryChannelsRequest,
    ): io.getstream.chat.android.network.models.GroupedQueryChannelsResponse

    /**
     * Mark channels as read
     * Marks channels as read up to the specific message. If no channels is given, mark all channel as read
     */
    @POST("/api/v2/chat/channels/read")
    suspend fun markChannelsRead(
        @Body markChannelsReadRequest: io.getstream.chat.android.network.models.MarkChannelsReadRequest,
    ): io.getstream.chat.android.network.models.MarkReadResponse

    /**
     * Get or create channel
     * This Method creates a channel or returns an existing one with matching attributes
     */
    @POST("/api/v2/chat/channels/{type}/query")
    suspend fun getOrCreateDistinctChannel(
        @Path("type") type: String,
        @Query("connection_id") connectionId: String? = null,
        @Body channelGetOrCreateRequest: io.getstream.chat.android.network.models.ChannelGetOrCreateRequest,
    ): io.getstream.chat.android.network.models.ChannelStateResponse

    /**
     * Delete channel
     * Deletes channel
     */
    @DELETE("/api/v2/chat/channels/{type}/{id}")
    suspend fun deleteChannel(
        @Path("type") type: String,
        @Path("id") id: String,
        @Query("hard_delete") hardDelete: Boolean? = null,
    ): io.getstream.chat.android.network.models.DeleteChannelResponse

    /**
     * Partially update channel
     * Updates certain fields of the channel
     */
    @PATCH("/api/v2/chat/channels/{type}/{id}")
    suspend fun updateChannelPartial(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body updateChannelPartialRequest: io.getstream.chat.android.network.models.UpdateChannelPartialRequest,
    ): io.getstream.chat.android.network.models.UpdateChannelPartialResponse

    /**
     * Update channel
     * Change channel data
     */
    @POST("/api/v2/chat/channels/{type}/{id}")
    suspend fun updateChannel(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body updateChannelRequest: io.getstream.chat.android.network.models.UpdateChannelRequest,
    ): io.getstream.chat.android.network.models.UpdateChannelResponse

    /**
     * Delete draft
     * Deletes a draft
     */
    @DELETE("/api/v2/chat/channels/{type}/{id}/draft")
    suspend fun deleteDraft(
        @Path("type") type: String,
        @Path("id") id: String,
        @Query("parent_id") parentId: String? = null,
    ): io.getstream.chat.android.network.models.Response

    /**
     * Create a draft
     * Creates a draft
     */
    @POST("/api/v2/chat/channels/{type}/{id}/draft")
    suspend fun createDraft(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body createDraftRequest: io.getstream.chat.android.network.models.CreateDraftRequest,
    ): io.getstream.chat.android.network.models.CreateDraftResponse

    /**
     * Hide channel
     * Marks channel as hidden for current user
     */
    @POST("/api/v2/chat/channels/{type}/{id}/hide")
    suspend fun hideChannel(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body hideChannelRequest: io.getstream.chat.android.network.models.HideChannelRequest,
    ): io.getstream.chat.android.network.models.HideChannelResponse

    /**
     * Partially channel member update
     *
     */
    @PATCH("/api/v2/chat/channels/{type}/{id}/member")
    suspend fun updateMemberPartial(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body updateMemberPartialRequest: io.getstream.chat.android.network.models.UpdateMemberPartialRequest,
    ): io.getstream.chat.android.network.models.UpdateMemberPartialResponse

    /**
     * Send new message
     * Sends new message to the specified channel
     */
    @POST("/api/v2/chat/channels/{type}/{id}/message")
    suspend fun sendMessage(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body sendMessageRequest: io.getstream.chat.android.network.models.SendMessageRequest,
    ): io.getstream.chat.android.network.models.SendMessageResponse

    /**
     * Get pinned messages
     * Returns pinned messages for the channel
     */
    @GET("/api/v2/chat/channels/{type}/{id}/pinned_messages")
    suspend fun getPinnedMessages(
        @Path("type") type: String,
        @Path("id") id: String,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
        @Query("id_gte") idGte: String? = null,
        @Query("id_gt") idGt: String? = null,
        @Query("id_lte") idLte: String? = null,
        @Query("id_lt") idLt: String? = null,
        @Query("pinned_at_after_or_equal") pinnedAtAfterOrEqual: java.util.Date? = null,
        @Query("pinned_at_after") pinnedAtAfter: java.util.Date? = null,
        @Query("pinned_at_before_or_equal") pinnedAtBeforeOrEqual: java.util.Date? = null,
        @Query("pinned_at_before") pinnedAtBefore: java.util.Date? = null,
        @Query("id_around") idAround: String? = null,
        @Query("pinned_at_around") pinnedAtAround: java.util.Date? = null,
        @Query("sort") sort: io.getstream.chat.android.network.infrastructure.JsonQuery<List<io.getstream.chat.android.network.models.SortParamRequest>>? = null,
        @Query("member_custom_include") memberCustomInclude: List<String>? = null,
    ): io.getstream.chat.android.network.models.GetPinnedMessagesResponse

    /**
     * Get or create channel
     * This Method creates a channel or returns an existing one with matching attributes
     */
    @POST("/api/v2/chat/channels/{type}/{id}/query")
    suspend fun getOrCreateChannel(
        @Path("type") type: String,
        @Path("id") id: String,
        @Query("connection_id") connectionId: String? = null,
        @Body channelGetOrCreateRequest: io.getstream.chat.android.network.models.ChannelGetOrCreateRequest,
    ): io.getstream.chat.android.network.models.ChannelStateResponse

    /**
     * Mark read
     * Marks channel as read up to the specific message
     */
    @POST("/api/v2/chat/channels/{type}/{id}/read")
    suspend fun markRead(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body markReadRequest: io.getstream.chat.android.network.models.MarkReadRequest,
    ): io.getstream.chat.android.network.models.MarkReadResponse

    /**
     * Show channel
     * Shows previously hidden channel
     */
    @POST("/api/v2/chat/channels/{type}/{id}/show")
    suspend fun showChannel(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body body: kotlin.collections.Map<kotlin.String, @JvmSuppressWildcards kotlin.Any> = emptyMap(),
    ): io.getstream.chat.android.network.models.ShowChannelResponse

    /**
     * Stop watching channel
     * Call this Method to stop receiving channel events
     */
    @POST("/api/v2/chat/channels/{type}/{id}/stop-watching")
    suspend fun stopWatchingChannel(
        @Path("type") type: String,
        @Path("id") id: String,
        @Query("connection_id") connectionId: String? = null,
        @Body body: kotlin.collections.Map<kotlin.String, @JvmSuppressWildcards kotlin.Any> = emptyMap(),
    ): io.getstream.chat.android.network.models.Response

    /**
     * Truncate channel
     * Truncates messages from a channel. Can be applied to the entire channel or scoped to specific members.
     */
    @POST("/api/v2/chat/channels/{type}/{id}/truncate")
    suspend fun truncateChannel(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body truncateChannelRequest: io.getstream.chat.android.network.models.TruncateChannelRequest,
    ): io.getstream.chat.android.network.models.TruncateChannelResponse

    /**
     * Mark unread
     * Marks channel as unread from a specific message
     */
    @POST("/api/v2/chat/channels/{type}/{id}/unread")
    suspend fun markUnread(
        @Path("type") type: String,
        @Path("id") id: String,
        @Body markUnreadRequest: io.getstream.chat.android.network.models.MarkUnreadRequest,
    ): io.getstream.chat.android.network.models.Response

    /**
     * Query draft messages
     * Queries draft messages for a user
     */
    @POST("/api/v2/chat/drafts/query")
    suspend fun queryDrafts(
        @Body queryDraftsRequest: io.getstream.chat.android.network.models.QueryDraftsRequest,
    ): io.getstream.chat.android.network.models.QueryDraftsResponse

    /**
     * Query members
     * Find and filter channel members
     */
    @GET("/api/v2/chat/members")
    suspend fun queryMembers(
        @Query("payload") payload: io.getstream.chat.android.network.infrastructure.JsonQuery<io.getstream.chat.android.network.models.QueryMembersPayload>? = null,
    ): io.getstream.chat.android.network.models.MembersResponse

    /**
     * Delete message
     * Deletes message
     */
    @DELETE("/api/v2/chat/messages/{id}")
    suspend fun deleteMessage(
        @Path("id") id: String,
        @Query("hard") hard: Boolean? = null,
        @Query("delete_for_me") deleteForMe: Boolean? = null,
    ): io.getstream.chat.android.network.models.DeleteMessageResponse

    /**
     * Get message
     * Returns message by ID
     */
    @GET("/api/v2/chat/messages/{id}")
    suspend fun getMessage(
        @Path("id") id: String,
    ): io.getstream.chat.android.network.models.GetMessageResponse

    /**
     * Update message
     * Updates message with new data
     */
    @POST("/api/v2/chat/messages/{id}")
    suspend fun updateMessage(
        @Path("id") id: String,
        @Body updateMessageRequest: io.getstream.chat.android.network.models.UpdateMessageRequest,
    ): io.getstream.chat.android.network.models.UpdateMessageResponse

    /**
     * Partially message update
     * Updates certain fields of the message
     */
    @PUT("/api/v2/chat/messages/{id}")
    suspend fun updateMessagePartial(
        @Path("id") id: String,
        @Body updateMessagePartialRequest: io.getstream.chat.android.network.models.UpdateMessagePartialRequest,
    ): io.getstream.chat.android.network.models.UpdateMessagePartialResponse

    /**
     * Run message command action
     * Executes message command action with given parameters
     */
    @POST("/api/v2/chat/messages/{id}/action")
    suspend fun runMessageAction(
        @Path("id") id: String,
        @Body messageActionRequest: io.getstream.chat.android.network.models.MessageActionRequest,
    ): io.getstream.chat.android.network.models.MessageActionResponse

    /**
     * Create message mark
     * Marks a message for the acting user, for example played when the user played a voice note. A mark is written once: a repeat returns created false and the stored mark, and nothing else happens. The message author's own mark is a no-op. A message the user deleted for themselves answers as a first write does, created true, without storing anything. A mark on a message whose author is shadow-banned is stored hidden: the marker keeps it, the author never sees it. Only members of channels whose type lists the mark type can mark, and only messages with a matching attachment; a thread reply is marked like any other message
     */
    @POST("/api/v2/chat/messages/{id}/marks")
    suspend fun createMessageMark(
        @Path("id") id: String,
        @Body createMessageMarkRequest: io.getstream.chat.android.network.models.CreateMessageMarkRequest,
    ): io.getstream.chat.android.network.models.CreateMessageMarkResponse

    /**
     * Query message marks
     * Lists the marks on a message one page at a time, newest first; the order cannot be changed. The message's mark_groups carry the count and the newest 100 markers per type, this endpoint lists every marker. Only the message author may list client-side; server-side, pass the author's user_id or no user_id. filter.type narrows the list to one mark type; without it every type the channel type lists is returned
     */
    @POST("/api/v2/chat/messages/{id}/marks/query")
    suspend fun queryMessageMarks(
        @Path("id") id: String,
        @Body queryMessageMarksRequest: io.getstream.chat.android.network.models.QueryMessageMarksRequest,
    ): io.getstream.chat.android.network.models.QueryMessageMarksResponse

    /**
     * Send reaction
     * Sends reaction to specified message
     */
    @POST("/api/v2/chat/messages/{id}/reaction")
    suspend fun sendReaction(
        @Path("id") id: String,
        @Body sendReactionRequest: io.getstream.chat.android.network.models.SendReactionRequest,
    ): io.getstream.chat.android.network.models.SendReactionResponse

    /**
     * Delete reaction
     * Removes user reaction from the message
     */
    @DELETE("/api/v2/chat/messages/{id}/reaction/{type}")
    suspend fun deleteReaction(
        @Path("id") id: String,
        @Path("type") type: String,
    ): io.getstream.chat.android.network.models.DeleteReactionResponse

    /**
     * Get reactions
     * Returns list of reactions of specific message
     */
    @GET("/api/v2/chat/messages/{id}/reactions")
    suspend fun getReactions(
        @Path("id") id: String,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
    ): io.getstream.chat.android.network.models.GetReactionsResponse

    /**
     *
     * Get reactions on a message
     */
    @POST("/api/v2/chat/messages/{id}/reactions")
    suspend fun queryReactions(
        @Path("id") id: String,
        @Body queryReactionsRequest: io.getstream.chat.android.network.models.QueryReactionsRequest,
    ): io.getstream.chat.android.network.models.QueryReactionsResponse

    /**
     * Transcribe message
     * Transcribes the voice recordings of a message that have no transcript yet. Transcription runs in the background: the attachment's voice_transcript field gets status pending, then the transcript, each arriving with message.updated. A recording that already has a transcript, or is already being transcribed, is not transcribed again. The response returns the message with its transcripts as the request left them
     */
    @POST("/api/v2/chat/messages/{id}/transcribe")
    suspend fun transcribeMessage(
        @Path("id") id: String,
    ): io.getstream.chat.android.network.models.TranscribeMessageResponse

    /**
     * Translate message
     * Translates message to a given language using automated translation software
     */
    @POST("/api/v2/chat/messages/{id}/translate")
    suspend fun translateMessage(
        @Path("id") id: String,
        @Body translateMessageRequest: io.getstream.chat.android.network.models.TranslateMessageRequest,
    ): io.getstream.chat.android.network.models.TranslateMessageResponse

    /**
     * Cast vote
     * Cast a vote on a poll
     */
    @POST("/api/v2/chat/messages/{message_id}/polls/{poll_id}/vote")
    suspend fun castPollVote(
        @Path("message_id") messageId: String,
        @Path("poll_id") pollId: String,
        @Body castPollVoteRequest: io.getstream.chat.android.network.models.CastPollVoteRequest,
    ): io.getstream.chat.android.network.models.PollVoteResponse

    /**
     * Delete vote
     * Delete a vote from a poll
     */
    @DELETE("/api/v2/chat/messages/{message_id}/polls/{poll_id}/vote/{vote_id}")
    suspend fun deletePollVote(
        @Path("message_id") messageId: String,
        @Path("poll_id") pollId: String,
        @Path("vote_id") voteId: String,
    ): io.getstream.chat.android.network.models.PollVoteResponse

    /**
     * Delete reminder
     * Deletes a user's created reminder
     */
    @DELETE("/api/v2/chat/messages/{message_id}/reminders")
    suspend fun deleteReminder(
        @Path("message_id") messageId: String,
    ): io.getstream.chat.android.network.models.DeleteReminderResponse

    /**
     * Updates Reminder
     * Updates an existing reminder. remind_at and expires_at are both replaced on every call: omitting either one clears it
     */
    @PATCH("/api/v2/chat/messages/{message_id}/reminders")
    suspend fun updateReminder(
        @Path("message_id") messageId: String,
        @Body updateReminderRequest: io.getstream.chat.android.network.models.UpdateReminderRequest,
    ): io.getstream.chat.android.network.models.UpdateReminderResponse

    /**
     * Create reminder
     * Creates a new reminder. An optional expires_at hides the reminder from every read once it passes and stops it counting against the per-user reminder cap
     */
    @POST("/api/v2/chat/messages/{message_id}/reminders")
    suspend fun createReminder(
        @Path("message_id") messageId: String,
        @Body createReminderRequest: io.getstream.chat.android.network.models.CreateReminderRequest,
    ): io.getstream.chat.android.network.models.CreateReminderResponse

    /**
     * Get replies
     * Returns replies (thread) of the message
     */
    @GET("/api/v2/chat/messages/{parent_id}/replies")
    suspend fun getReplies(
        @Path("parent_id") parentId: String,
        @Query("limit") limit: Int? = null,
        @Query("id_gte") idGte: String? = null,
        @Query("id_gt") idGt: String? = null,
        @Query("id_lte") idLte: String? = null,
        @Query("id_lt") idLt: String? = null,
        @Query("id_around") idAround: String? = null,
        @Query("sort") sort: io.getstream.chat.android.network.infrastructure.JsonQuery<List<io.getstream.chat.android.network.models.SortParamRequest>>? = null,
        @Query("member_custom_include") memberCustomInclude: List<String>? = null,
    ): io.getstream.chat.android.network.models.GetRepliesResponse

    /**
     * Mute channel
     * Mutes channel for user
     */
    @POST("/api/v2/chat/moderation/mute/channel")
    suspend fun muteChannel(
        @Body muteChannelRequest: io.getstream.chat.android.network.models.MuteChannelRequest,
    ): io.getstream.chat.android.network.models.MuteChannelResponse

    /**
     * Unmute channel
     * Unmutes channel for user
     */
    @POST("/api/v2/chat/moderation/unmute/channel")
    suspend fun unmuteChannel(
        @Body unmuteChannelRequest: io.getstream.chat.android.network.models.UnmuteChannelRequest,
    ): io.getstream.chat.android.network.models.UnmuteResponse

    /**
     * Query Banned Users
     * Find and filter channel scoped or global user bans
     */
    @GET("/api/v2/chat/query_banned_users")
    suspend fun queryBannedUsers(
        @Query("payload") payload: io.getstream.chat.android.network.infrastructure.JsonQuery<io.getstream.chat.android.network.models.QueryBannedUsersPayload>? = null,
    ): io.getstream.chat.android.network.models.QueryBannedUsersResponse

    /**
     * Query reminders
     * Queries reminders
     */
    @POST("/api/v2/chat/reminders/query")
    suspend fun queryReminders(
        @Body queryRemindersRequest: io.getstream.chat.android.network.models.QueryRemindersRequest,
    ): io.getstream.chat.android.network.models.QueryRemindersResponse

    /**
     * Query scheduled messages
     * Lists the scheduled messages of one user across channels: pending ones first, then failed ones, each by scheduled_at. Client-side requests return the caller's own; server-side requests require user_id
     */
    @POST("/api/v2/chat/scheduled_messages/query")
    suspend fun queryScheduledMessages(
        @Body queryScheduledMessagesRequest: io.getstream.chat.android.network.models.QueryScheduledMessagesRequest,
    ): io.getstream.chat.android.network.models.QueryScheduledMessagesResponse

    /**
     * Delete a scheduled message
     * Cancels a scheduled message so it is never sent, or removes a failed one. Returns 409 while the message is being sent
     */
    @DELETE("/api/v2/chat/scheduled_messages/{id}")
    suspend fun deleteScheduledMessage(
        @Path("id") id: String,
    ): io.getstream.chat.android.network.models.DeleteScheduledMessageResponse

    /**
     * Update a scheduled message
     * Replaces the message and/or the send time of a scheduled message. The scheduling checks run again, and the message is then sent, under the caller's auth mode. A request that changes only scheduled_at keeps the auth mode the message was scheduled with. Returns 409 while the message is being sent
     */
    @PATCH("/api/v2/chat/scheduled_messages/{id}")
    suspend fun updateScheduledMessage(
        @Path("id") id: String,
        @Body updateScheduledMessageRequest: io.getstream.chat.android.network.models.UpdateScheduledMessageRequest,
    ): io.getstream.chat.android.network.models.UpdateScheduledMessageResponse

    /**
     * Send a scheduled message now
     * Moves the send time of a scheduled message to now and queues the send. Every send check runs when it is sent. Returns 409 while the message is being sent
     */
    @POST("/api/v2/chat/scheduled_messages/{id}/send_now")
    suspend fun sendScheduledMessageNow(
        @Path("id") id: String,
    ): io.getstream.chat.android.network.models.SendScheduledMessageNowResponse

    /**
     * Search messages
     * Search messages across channels
     */
    @GET("/api/v2/chat/search")
    suspend fun search(
        @Query("payload") payload: io.getstream.chat.android.network.infrastructure.JsonQuery<io.getstream.chat.android.network.models.SearchPayload>? = null,
    ): io.getstream.chat.android.network.models.SearchResponse

    /**
     * Search messages, users, and channels
     * Runs one free-text query across messages, users and channels and returns one envelope with a section per requested entity. The server picks the match operator, sort and scope for every section: messages are matched as full text in the channels the caller can read, users by name or username prefix, and channels by name prefix among the channels the caller is a member of. Each section carries its own opaque `next` cursor when more results exist; a section that fails is reported in its `error` field while the other sections return normally.
     */
    @POST("/api/v2/chat/search/all")
    suspend fun searchAll(
        @Query("connection_id") connectionId: String? = null,
        @Body searchAllRequest: io.getstream.chat.android.network.models.SearchAllRequest,
    ): io.getstream.chat.android.network.models.SearchAllResponse

    /**
     * Query Threads
     * Returns the list of threads for specific user
     */
    @POST("/api/v2/chat/threads")
    suspend fun queryThreads(
        @Query("connection_id") connectionId: String? = null,
        @Body queryThreadsRequest: io.getstream.chat.android.network.models.QueryThreadsRequest,
    ): io.getstream.chat.android.network.models.QueryThreadsResponse

    /**
     * Get Thread
     * Return a specific thread
     */
    @GET("/api/v2/chat/threads/{message_id}")
    suspend fun getThread(
        @Path("message_id") messageId: String,
        @Query("watch") watch: Boolean? = null,
        @Query("connection_id") connectionId: String? = null,
        @Query("reply_limit") replyLimit: Int? = null,
        @Query("participant_limit") participantLimit: Int? = null,
        @Query("member_limit") memberLimit: Int? = null,
    ): io.getstream.chat.android.network.models.GetThreadResponse

    /**
     * Partially update thread
     * Updates certain fields of the thread
     */
    @PATCH("/api/v2/chat/threads/{message_id}")
    suspend fun updateThreadPartial(
        @Path("message_id") messageId: String,
        @Body updateThreadPartialRequest: io.getstream.chat.android.network.models.UpdateThreadPartialRequest,
    ): io.getstream.chat.android.network.models.UpdateThreadPartialResponse

    /**
     * Unread counts
     * Fetch unread counts for a single user
     */
    @GET("/api/v2/chat/unread")
    suspend fun unreadCounts(
        @Query("include_large_channels") includeLargeChannels: Boolean? = null,
    ): io.getstream.chat.android.network.models.WrappedUnreadCountsResponse

    /**
     * Delete device
     * Deletes one device
     */
    @DELETE("/api/v2/devices")
    suspend fun deleteDevice(
        @Query("id") id: String,
    ): io.getstream.chat.android.network.models.Response

    /**
     * List devices
     * Returns all available devices
     */
    @GET("/api/v2/devices")
    suspend fun listDevices(): io.getstream.chat.android.network.models.ListDevicesResponse

    /**
     * Create device
     * Adds a new device to a user, if the same device already exists the call will have no effect
     */
    @POST("/api/v2/devices")
    suspend fun createDevice(
        @Body createDeviceRequest: io.getstream.chat.android.network.models.CreateDeviceRequest,
    ): io.getstream.chat.android.network.models.Response

    /**
     * Create Guest
     *
     */
    @POST("/api/v2/guest")
    suspend fun createGuest(
        @Body createGuestRequest: io.getstream.chat.android.network.models.CreateGuestRequest,
    ): io.getstream.chat.android.network.models.CreateGuestResponse

    /**
     * Get OG
     * Get an OpenGraph attachment for a link
     */
    @GET("/api/v2/og")
    suspend fun getOG(
        @Query("url") url: String,
    ): io.getstream.chat.android.network.models.GetOGResponse

    /**
     * Create poll
     * Creates a new poll
     */
    @POST("/api/v2/polls")
    suspend fun createPoll(
        @Body createPollRequest: io.getstream.chat.android.network.models.CreatePollRequest,
    ): io.getstream.chat.android.network.models.PollResponse

    /**
     * Update poll
     * Updates a poll
     */
    @PUT("/api/v2/polls")
    suspend fun updatePoll(
        @Body updatePollRequest: io.getstream.chat.android.network.models.UpdatePollRequest,
    ): io.getstream.chat.android.network.models.PollResponse

    /**
     * Query polls
     * Queries polls
     */
    @POST("/api/v2/polls/query")
    suspend fun queryPolls(
        @Body queryPollsRequest: io.getstream.chat.android.network.models.QueryPollsRequest,
    ): io.getstream.chat.android.network.models.QueryPollsResponse

    /**
     * Delete poll
     * Deletes a poll
     */
    @DELETE("/api/v2/polls/{poll_id}")
    suspend fun deletePoll(
        @Path("poll_id") pollId: String,
    ): io.getstream.chat.android.network.models.Response

    /**
     * Get poll
     * Retrieves a poll
     */
    @GET("/api/v2/polls/{poll_id}")
    suspend fun getPoll(
        @Path("poll_id") pollId: String,
    ): io.getstream.chat.android.network.models.PollResponse

    /**
     * Partial update poll
     * Updates a poll partially
     */
    @PATCH("/api/v2/polls/{poll_id}")
    suspend fun updatePollPartial(
        @Path("poll_id") pollId: String,
        @Body updatePollPartialRequest: io.getstream.chat.android.network.models.UpdatePollPartialRequest,
    ): io.getstream.chat.android.network.models.PollResponse

    /**
     * Create poll option
     * Creates a poll option
     */
    @POST("/api/v2/polls/{poll_id}/options")
    suspend fun createPollOption(
        @Path("poll_id") pollId: String,
        @Body createPollOptionRequest: io.getstream.chat.android.network.models.CreatePollOptionRequest,
    ): io.getstream.chat.android.network.models.PollOptionResponse

    /**
     * Update poll option
     * Updates a poll option
     */
    @PUT("/api/v2/polls/{poll_id}/options")
    suspend fun updatePollOption(
        @Path("poll_id") pollId: String,
        @Body updatePollOptionRequest: io.getstream.chat.android.network.models.UpdatePollOptionRequest,
    ): io.getstream.chat.android.network.models.PollOptionResponse

    /**
     * Delete poll option
     * Deletes a poll option
     */
    @DELETE("/api/v2/polls/{poll_id}/options/{option_id}")
    suspend fun deletePollOption(
        @Path("poll_id") pollId: String,
        @Path("option_id") optionId: String,
    ): io.getstream.chat.android.network.models.Response

    /**
     * Query votes
     * Queries votes
     */
    @POST("/api/v2/polls/{poll_id}/votes")
    suspend fun queryPollVotes(
        @Path("poll_id") pollId: String,
        @Body queryPollVotesRequest: io.getstream.chat.android.network.models.QueryPollVotesRequest,
    ): io.getstream.chat.android.network.models.PollVotesResponse

    /**
     * Push notification preferences
     * Upserts the push preferences for a user and or channel member. Set to all, mentions or none
     */
    @POST("/api/v2/push_preferences")
    suspend fun updatePushNotificationPreferences(
        @Body upsertPushPreferencesRequest: io.getstream.chat.android.network.models.UpsertPushPreferencesRequest,
    ): io.getstream.chat.android.network.models.UpsertPushPreferencesResponse

    /**
     * Search roles
     * Searches mentionable roles (user-assignable + channel-assignable, built-in and custom) by name prefix for autocomplete
     */
    @GET("/api/v2/roles/search")
    suspend fun searchRoles(
        @Query("query") query: String,
        @Query("limit") limit: Int? = null,
        @Query("name_gt") nameGt: String? = null,
        @Query("role_type") roleType: String? = null,
        @Query("include_global_roles") includeGlobalRoles: Boolean? = null,
    ): io.getstream.chat.android.network.models.SearchRolesResponse

    /**
     * List user groups
     * Lists user groups with cursor-based pagination
     */
    @GET("/api/v2/usergroups")
    suspend fun listUserGroups(
        @Query("limit") limit: Int? = null,
        @Query("id_gt") idGt: String? = null,
        @Query("created_at_gt") createdAtGt: String? = null,
        @Query("team_id") teamId: String? = null,
    ): io.getstream.chat.android.network.models.ListUserGroupsResponse

    /**
     * Create user group
     * Creates a new user group, optionally with initial members
     */
    @POST("/api/v2/usergroups")
    suspend fun createUserGroup(
        @Body createUserGroupRequest: io.getstream.chat.android.network.models.CreateUserGroupRequest,
    ): io.getstream.chat.android.network.models.CreateUserGroupResponse

    /**
     * Search user groups
     * Searches user groups by name prefix for autocomplete
     */
    @GET("/api/v2/usergroups/search")
    suspend fun searchUserGroups(
        @Query("query") query: String,
        @Query("limit") limit: Int? = null,
        @Query("name_gt") nameGt: String? = null,
        @Query("id_gt") idGt: String? = null,
        @Query("team_id") teamId: String? = null,
    ): io.getstream.chat.android.network.models.SearchUserGroupsResponse

    /**
     * Delete user group
     * Deletes a user group and all its members
     */
    @DELETE("/api/v2/usergroups/{id}")
    suspend fun deleteUserGroup(
        @Path("id") id: String,
        @Query("team_id") teamId: String? = null,
    ): io.getstream.chat.android.network.models.Response

    /**
     * Get user group
     * Gets a user group by ID, including its members
     */
    @GET("/api/v2/usergroups/{id}")
    suspend fun getUserGroup(
        @Path("id") id: String,
        @Query("team_id") teamId: String? = null,
    ): io.getstream.chat.android.network.models.GetUserGroupResponse

    /**
     * Update user group
     * Updates a user group's name and/or description. team_id is immutable.
     */
    @PUT("/api/v2/usergroups/{id}")
    suspend fun updateUserGroup(
        @Path("id") id: String,
        @Body updateUserGroupRequest: io.getstream.chat.android.network.models.UpdateUserGroupRequest,
    ): io.getstream.chat.android.network.models.UpdateUserGroupResponse

    /**
     * Add user group members
     * Adds members to a user group. All user IDs must exist. The operation is all-or-nothing.
     */
    @POST("/api/v2/usergroups/{id}/members")
    suspend fun addUserGroupMembers(
        @Path("id") id: String,
        @Body addUserGroupMembersRequest: io.getstream.chat.android.network.models.AddUserGroupMembersRequest,
    ): io.getstream.chat.android.network.models.AddUserGroupMembersResponse

    /**
     * Remove user group members
     * Removes members from a user group. Users already not in the group are silently ignored.
     */
    @POST("/api/v2/usergroups/{id}/members/delete")
    suspend fun removeUserGroupMembers(
        @Path("id") id: String,
        @Body removeUserGroupMembersRequest: io.getstream.chat.android.network.models.RemoveUserGroupMembersRequest,
    ): io.getstream.chat.android.network.models.RemoveUserGroupMembersResponse

    /**
     * Query users
     * Find and filter users
     */
    @GET("/api/v2/users")
    suspend fun queryUsers(
        @Query("connection_id") connectionId: String? = null,
        @Query("payload") payload: io.getstream.chat.android.network.infrastructure.JsonQuery<io.getstream.chat.android.network.models.QueryUsersPayload>? = null,
    ): io.getstream.chat.android.network.models.QueryUsersResponse

    /**
     * Partially update user
     * Updates certain fields of the user
     */
    @PATCH("/api/v2/users")
    suspend fun updateUsersPartial(
        @Body updateUsersPartialRequest: io.getstream.chat.android.network.models.UpdateUsersPartialRequest,
    ): io.getstream.chat.android.network.models.UpdateUsersResponse

    /**
     * Upsert users
     * Update or create users in bulk
     */
    @POST("/api/v2/users")
    suspend fun updateUsers(
        @Body updateUsersRequest: io.getstream.chat.android.network.models.UpdateUsersRequest,
    ): io.getstream.chat.android.network.models.UpdateUsersResponse

    /**
     * Get list of blocked Users
     * Get list of blocked Users
     */
    @GET("/api/v2/users/block")
    suspend fun getBlockedUsers(): io.getstream.chat.android.network.models.GetBlockedUsersResponse

    /**
     * Block user
     * Block users
     */
    @POST("/api/v2/users/block")
    suspend fun blockUsers(
        @Body blockUsersRequest: io.getstream.chat.android.network.models.BlockUsersRequest,
    ): io.getstream.chat.android.network.models.BlockUsersResponse

    /**
     * Get user live locations
     * Retrieves all active live locations for a user
     */
    @GET("/api/v2/users/live_locations")
    suspend fun getUserLiveLocations(): io.getstream.chat.android.network.models.SharedLocationsResponse

    /**
     * Update live location
     * Updates an existing live location with new coordinates or expiration time
     */
    @PUT("/api/v2/users/live_locations")
    suspend fun updateLiveLocation(
        @Body updateLiveLocationRequest: io.getstream.chat.android.network.models.UpdateLiveLocationRequest,
    ): io.getstream.chat.android.network.models.SharedLocationResponse

    /**
     * Unblock user
     * Unblock users
     */
    @POST("/api/v2/users/unblock")
    suspend fun unblockUsers(
        @Body unblockUsersRequest: io.getstream.chat.android.network.models.UnblockUsersRequest,
    ): io.getstream.chat.android.network.models.UnblockUsersResponse
}
