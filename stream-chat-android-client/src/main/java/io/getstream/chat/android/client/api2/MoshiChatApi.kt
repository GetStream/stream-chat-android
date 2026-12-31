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

package io.getstream.chat.android.client.api2

import io.getstream.chat.android.client.EVENT_PARENT_ID_KEY
import io.getstream.chat.android.client.api.ChatApi
import io.getstream.chat.android.client.api.ErrorCall
import io.getstream.chat.android.client.api.models.GetThreadOptions
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination.AfterDate
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination.AfterMessage
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination.AroundDate
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination.AroundMessage
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination.BeforeDate
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination.BeforeMessage
import io.getstream.chat.android.client.api.models.PredefinedFilter
import io.getstream.chat.android.client.api.models.QueryChannelRequest
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryChannelsResult
import io.getstream.chat.android.client.api.models.QueryThreadsRequest
import io.getstream.chat.android.client.api.models.QueryUsersRequest
import io.getstream.chat.android.client.api.models.UpdatePollRequest
import io.getstream.chat.android.client.api2.endpoint.ChannelApi
import io.getstream.chat.android.client.api2.endpoint.FileDownloadApi
import io.getstream.chat.android.client.api2.endpoint.ModerationV1Api
import io.getstream.chat.android.client.api2.endpoint.SyncApi
import io.getstream.chat.android.client.api2.mapping.DomainMapping
import io.getstream.chat.android.client.api2.mapping.DtoMapping
import io.getstream.chat.android.client.api2.mapping.toFilterDomainWithFields
import io.getstream.chat.android.client.api2.model.requests.BanUserRequest
import io.getstream.chat.android.client.api2.model.requests.FlagMessageRequest
import io.getstream.chat.android.client.api2.model.requests.FlagRequest
import io.getstream.chat.android.client.api2.model.requests.FlagUserRequest
import io.getstream.chat.android.client.api2.model.requests.MuteUserRequest
import io.getstream.chat.android.client.call.RetrofitCall
import io.getstream.chat.android.client.call.endpointCall
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.extensions.enrichWithCid
import io.getstream.chat.android.client.extensions.syncUnreadCountWithReads
import io.getstream.chat.android.client.helpers.CallPostponeHelper
import io.getstream.chat.android.client.parser.ChatParser
import io.getstream.chat.android.client.parser.toMap
import io.getstream.chat.android.client.parser2.SyncedEvents
import io.getstream.chat.android.client.parser2.V2EventParser
import io.getstream.chat.android.client.scheduled.ScheduleMessageResult
import io.getstream.chat.android.client.scope.UserScope
import io.getstream.chat.android.client.uploader.FileTransformer
import io.getstream.chat.android.client.uploader.FileUploadContext
import io.getstream.chat.android.client.uploader.FileUploader
import io.getstream.chat.android.client.utils.ProgressCallback
import io.getstream.chat.android.core.internal.coroutines.DispatcherProvider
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
import io.getstream.chat.android.models.GroupedChannelsGroup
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
import io.getstream.chat.android.models.SearchAllSection
import io.getstream.chat.android.models.SearchMessagesResult
import io.getstream.chat.android.models.SearchWarning
import io.getstream.chat.android.models.Thread
import io.getstream.chat.android.models.ThreadInfo
import io.getstream.chat.android.models.UnreadCounts
import io.getstream.chat.android.models.UploadedFile
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserBlock
import io.getstream.chat.android.models.UserGroup
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.models.VotingVisibility
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.chat.android.network.apis.ChatEndpoints
import io.getstream.chat.android.network.infrastructure.ExactDate
import io.getstream.chat.android.network.infrastructure.JsonQuery
import io.getstream.chat.android.network.models.AddUserGroupMembersRequest
import io.getstream.chat.android.network.models.AddUserGroupMembersResponse
import io.getstream.chat.android.network.models.BlockUsersRequest
import io.getstream.chat.android.network.models.CastPollVoteRequest
import io.getstream.chat.android.network.models.ChannelMemberRequest
import io.getstream.chat.android.network.models.ChannelStateResponseFields
import io.getstream.chat.android.network.models.CreateDeviceRequest
import io.getstream.chat.android.network.models.CreateDraftRequest
import io.getstream.chat.android.network.models.CreateGuestRequest
import io.getstream.chat.android.network.models.CreateMessageMarkRequest
import io.getstream.chat.android.network.models.CreatePollOptionRequest
import io.getstream.chat.android.network.models.CreatePollRequest
import io.getstream.chat.android.network.models.CreateReminderRequest
import io.getstream.chat.android.network.models.CreateUserGroupRequest
import io.getstream.chat.android.network.models.CreateUserGroupResponse
import io.getstream.chat.android.network.models.DeliveredMessagePayload
import io.getstream.chat.android.network.models.EventRequest
import io.getstream.chat.android.network.models.GetUserGroupResponse
import io.getstream.chat.android.network.models.HideChannelRequest
import io.getstream.chat.android.network.models.ListUserGroupsResponse
import io.getstream.chat.android.network.models.MarkChannelsReadRequest
import io.getstream.chat.android.network.models.MarkDeliveredRequest
import io.getstream.chat.android.network.models.MarkReadRequest
import io.getstream.chat.android.network.models.MarkUnreadRequest
import io.getstream.chat.android.network.models.MessageActionRequest
import io.getstream.chat.android.network.models.MessageActionResponse
import io.getstream.chat.android.network.models.MessageRequest
import io.getstream.chat.android.network.models.MessageResponse
import io.getstream.chat.android.network.models.MuteChannelRequest
import io.getstream.chat.android.network.models.PollOptionInput
import io.getstream.chat.android.network.models.PollOptionRequest
import io.getstream.chat.android.network.models.PollVoteResponse
import io.getstream.chat.android.network.models.PushPreferenceInput
import io.getstream.chat.android.network.models.PushProviderName
import io.getstream.chat.android.network.models.QueryBannedUsersPayload
import io.getstream.chat.android.network.models.QueryDraftsRequest
import io.getstream.chat.android.network.models.QueryMembersPayload
import io.getstream.chat.android.network.models.QueryMessageMarksFilter
import io.getstream.chat.android.network.models.QueryMessageMarksRequest
import io.getstream.chat.android.network.models.QueryPollVotesRequest
import io.getstream.chat.android.network.models.QueryPollsRequest
import io.getstream.chat.android.network.models.QueryReactionsRequest
import io.getstream.chat.android.network.models.QueryRemindersRequest
import io.getstream.chat.android.network.models.QueryScheduledMessagesRequest
import io.getstream.chat.android.network.models.RemoveUserGroupMembersRequest
import io.getstream.chat.android.network.models.RemoveUserGroupMembersResponse
import io.getstream.chat.android.network.models.ScheduledMessagesFilter
import io.getstream.chat.android.network.models.SearchUserGroupsResponse
import io.getstream.chat.android.network.models.SendEventRequest
import io.getstream.chat.android.network.models.SendMessageRequest
import io.getstream.chat.android.network.models.SendReactionRequest
import io.getstream.chat.android.network.models.SortParamRequest
import io.getstream.chat.android.network.models.SortParamType
import io.getstream.chat.android.network.models.SyncRequest
import io.getstream.chat.android.network.models.TranslateMessageRequest
import io.getstream.chat.android.network.models.TruncateChannelRequest
import io.getstream.chat.android.network.models.UnblockUsersRequest
import io.getstream.chat.android.network.models.UnmuteChannelRequest
import io.getstream.chat.android.network.models.UpdateChannelPartialRequest
import io.getstream.chat.android.network.models.UpdateChannelRequest
import io.getstream.chat.android.network.models.UpdateLiveLocationRequest
import io.getstream.chat.android.network.models.UpdateMemberPartialRequest
import io.getstream.chat.android.network.models.UpdateMemberPartialResponse
import io.getstream.chat.android.network.models.UpdateMessagePartialRequest
import io.getstream.chat.android.network.models.UpdateMessagePartialResponse
import io.getstream.chat.android.network.models.UpdateMessageRequest
import io.getstream.chat.android.network.models.UpdatePollOptionRequest
import io.getstream.chat.android.network.models.UpdatePollPartialRequest
import io.getstream.chat.android.network.models.UpdateReminderRequest
import io.getstream.chat.android.network.models.UpdateScheduledMessageRequest
import io.getstream.chat.android.network.models.UpdateThreadPartialRequest
import io.getstream.chat.android.network.models.UpdateUserGroupRequest
import io.getstream.chat.android.network.models.UpdateUserGroupResponse
import io.getstream.chat.android.network.models.UpdateUserPartialRequest
import io.getstream.chat.android.network.models.UpdateUsersPartialRequest
import io.getstream.chat.android.network.models.UpdateUsersRequest
import io.getstream.chat.android.network.models.UpsertPushPreferencesRequest
import io.getstream.chat.android.network.models.UpsertPushPreferencesResponse
import io.getstream.chat.android.network.models.UserGroupResponse
import io.getstream.chat.android.network.models.UserRequest
import io.getstream.chat.android.network.models.VoteData
import io.getstream.log.taggedLogger
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import io.getstream.result.call.CoroutineCall
import io.getstream.result.call.flatMap
import io.getstream.result.call.map
import io.getstream.result.call.toUnitCall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import java.io.File
import java.util.Date
import io.getstream.chat.android.client.api.models.SendActionRequest as DomainSendActionRequest
import io.getstream.chat.android.network.models.ScheduledMessageQueryStatus as ScheduledMessageQueryStatusDto
import io.getstream.chat.android.network.models.SearchAllSectionError as SearchAllSectionErrorDto
import io.getstream.chat.android.network.models.SearchAllWarning as SearchAllWarningDto
import io.getstream.chat.android.network.models.UpdatePollRequest as UpdatePollRequestDto
import io.getstream.chat.android.network.models.VotingVisibility as VotingVisibilityDto

@Suppress("TooManyFunctions", "LargeClass")
internal class MoshiChatApi
@Suppress("LongParameterList")
constructor(
    private val domainMapping: DomainMapping,
    private val v1DomainMapping: DomainMapping,
    private val dtoMapping: DtoMapping,
    private val fileUploader: FileUploader,
    private val fileTransformer: FileTransformer,
    private val channelApi: ChannelApi,
    private val v2EventParser: V2EventParser,
    private val moderationV1Api: ModerationV1Api,
    private val syncApi: SyncApi,
    private val fileDownloadApi: FileDownloadApi,
    private val chatEndpoints: ChatEndpoints,
    private val anonymousChatEndpoints: ChatEndpoints,
    private val parser: ChatParser,
    private val coroutineScope: CoroutineScope,
    private val userScope: UserScope,
) : ChatApi {

    private val logger by taggedLogger("Chat:MoshiChatApi")

    private val callPostponeHelper: CallPostponeHelper by lazy {
        CallPostponeHelper(
            awaitConnection = {
                _connectionId.first { id -> id.isNotEmpty() }
            },
            userScope = userScope,
        )
    }

    @Volatile
    private var userId: String = ""
        get() {
            if (field == "") {
                logger.e { "userId accessed before being set. Did you forget to call ChatClient.connectUser()?" }
            }
            return field
        }

    private val _connectionId: MutableStateFlow<String> = MutableStateFlow("")

    private val connectionId: String
        get() {
            if (_connectionId.value == "") {
                logger.e { "connectionId accessed before being set. Did you forget to call ChatClient.connectUser()?" }
            }
            return _connectionId.value
        }

    override fun setConnection(userId: String, connectionId: String) {
        logger.d { "[setConnection] userId: '$userId', connectionId: '$connectionId'" }
        this.userId = userId
        this._connectionId.value = connectionId
    }

    override fun releaseConnection() {
        this._connectionId.value = ""
    }

    override fun appSettings(): Call<AppSettings> =
        endpoint { getApp() }.mapDomain { it.toDomain() }

    override fun sendMessage(
        channelType: String,
        channelId: String,
        message: Message,
    ): Call<Message> = endpoint {
        sendMessage(
            type = channelType,
            id = channelId,
            sendMessageRequest = SendMessageRequest(
                message = with(dtoMapping) { message.toMessageRequest() },
                skipPush = message.skipPushNotification,
                skipEnrichUrl = message.skipEnrichUrl,
            ),
        )
    }.mapDomain { response ->
        response.message.toDomain()
    }

    override fun createDraftMessage(
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ): Call<DraftMessage> = endpoint {
        createDraft(
            type = channelType,
            id = channelId,
            createDraftRequest = CreateDraftRequest(message = with(dtoMapping) { message.toMessageRequest() }),
        )
    }.mapDomain { response ->
        response.draft.toDomain()
    }

    override fun deleteDraftMessage(
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ): Call<Unit> = endpoint {
        deleteDraft(type = channelType, id = channelId, parentId = message.parentId)
    }.toUnitCall()

    override fun queryDrafts(
        filter: FilterObject,
        limit: Int?,
        next: String?,
        sort: QuerySorter<DraftsSort>,
    ): Call<QueryDraftsResult> =
        endpoint {
            queryDrafts(
                queryDraftsRequest = QueryDraftsRequest(
                    filter = filter.toMap(),
                    limit = limit,
                    next = next,
                    sort = sort.toSortParams(),
                ),
            )
        }.mapDomain { response ->
            QueryDraftsResult(
                drafts = response.drafts.map { it.toDomain() },
                next = response.next,
            )
        }

    override fun updateMessage(
        message: Message,
    ): Call<Message> {
        return endpoint {
            updateMessage(
                id = message.id,
                updateMessageRequest = UpdateMessageRequest(
                    message = with(dtoMapping) { message.toMessageRequest() }
                        // The server keeps the references when the field is left out. An empty list removes them.
                        .let { it.copy(collectionRefs = it.collectionRefs.orEmpty()) },
                    skipEnrichUrl = message.skipEnrichUrl,
                    skipPush = message.skipPushNotification,
                ),
            )
        }.mapDomain { response ->
            response.message.toDomain()
        }
    }

    override fun partialUpdateMessage(
        messageId: String,
        set: Map<String, Any>,
        unset: List<String>,
        skipEnrichUrl: Boolean,
    ): Call<Message> {
        return endpoint {
            updateMessagePartial(
                id = messageId,
                updateMessagePartialRequest = UpdateMessagePartialRequest(
                    set = set.toDto(),
                    unset = unset,
                    skipEnrichUrl = skipEnrichUrl,
                ),
            )
        }.mapMessage(UpdateMessagePartialResponse::message)
    }

    private fun Map<String, Any>.toDto(): Map<String, Any> = with(dtoMapping) {
        mapValues {
            when {
                it.value is Collection<*> -> (it.value as Collection<*>).map {
                    when (it) {
                        is Attachment -> it.toAttachmentRequest()
                        else -> it
                    }
                }

                else -> it.value
            }
        }
    }

    override fun getMessage(messageId: String): Call<Message> {
        return endpoint {
            getMessage(
                id = messageId,
            )
        }.mapDomain { response ->
            response.message.toDomain()
        }
    }

    override fun getPendingMessage(messageId: String): Call<PendingMessage> {
        return endpoint { getMessage(messageId) }.mapDomain { it.toPendingMessage() }
    }

    override fun deleteMessage(
        messageId: String,
        hard: Boolean,
        deleteForMe: Boolean,
    ): Call<Message> {
        return endpoint {
            deleteMessage(
                id = messageId,
                hard = if (hard) true else null,
                deleteForMe = if (deleteForMe) true else null,
            )
        }.mapDomain { response ->
            response.message.toDomain()
        }
    }

    override fun getReactions(
        messageId: String,
        offset: Int,
        limit: Int,
    ): Call<List<Reaction>> {
        return endpoint {
            getReactions(
                id = messageId,
                offset = offset,
                limit = limit,
            )
        }.mapDomain { response ->
            response.reactions.map {
                it.toDomain()
            }
        }
    }

    override fun queryReactions(
        messageId: String,
        filter: FilterObject?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Reaction>?,
    ): Call<QueryReactionsResult> {
        val body = QueryReactionsRequest(
            filter = filter?.toMap(),
            limit = limit,
            next = next,
            sort = sort?.toSortParams(),
        )
        return endpoint { queryReactions(messageId, body) }.mapDomain {
            QueryReactionsResult(
                reactions = it.reactions.map { reaction -> reaction.toDomain() },
                next = it.next,
            )
        }
    }

    override fun sendReaction(reaction: Reaction, enforceUnique: Boolean, skipPush: Boolean): Call<Reaction> {
        return endpoint {
            sendReaction(
                id = reaction.messageId,
                sendReactionRequest = SendReactionRequest(
                    reaction = with(dtoMapping) { reaction.toDto() },
                    enforceUnique = enforceUnique,
                    skipPush = skipPush,
                ),
            )
        }.mapDomain { response ->
            response.reaction.toDomain()
        }
    }

    override fun sendMessageMark(messageId: String, type: String): Call<MessageMark> {
        return endpoint {
            createMessageMark(id = messageId, createMessageMarkRequest = CreateMessageMarkRequest(type = type))
        }.mapDomain { response ->
            response.mark.toDomain()
        }
    }

    override fun queryMessageMarks(
        messageId: String,
        type: String?,
        limit: Int?,
        next: String?,
    ): Call<QueryMessageMarksResult> {
        val body = QueryMessageMarksRequest(
            limit = limit,
            next = next,
            filter = type?.let { QueryMessageMarksFilter(type = it) },
        )
        return endpoint { queryMessageMarks(messageId, body) }.mapDomain { response ->
            QueryMessageMarksResult(
                marks = response.marks.map { mark -> mark.toDomain() },
                next = response.next,
            )
        }
    }

    override fun deleteReaction(
        messageId: String,
        reactionType: String,
    ): Call<Message> {
        return endpoint {
            deleteReaction(
                id = messageId,
                type = reactionType,
            )
        }.mapDomain { response ->
            response.message.toDomain()
        }
    }

    override fun addDevice(device: Device): Call<Unit> {
        val request = CreateDeviceRequest(
            id = device.token,
            pushProvider = PushProviderName.fromString(device.pushProvider.key),
            pushProviderName = device.providerName,
            idType = device.idType?.let { CreateDeviceRequest.IdType.fromString(it.value) },
        )
        return endpoint { createDevice(createDeviceRequest = request) }.toUnitCall()
    }

    override fun deleteDevice(id: String): Call<Unit> {
        return endpoint { deleteDevice(id = id) }.toUnitCall()
    }

    override fun getDevices(): Call<List<Device>> {
        return endpoint { listDevices() }.mapDomain { response ->
            response.devices.map { it.toDomain() }
        }
    }

    override fun setUserPushPreference(level: PushPreferenceLevel): Call<PushPreference> {
        val input = PushPreferenceInput(
            channelCid = null,
            chatLevel = PushPreferenceInput.ChatLevel.fromString(level.value),
            disabledUntil = null,
            removeDisable = true,
        )
        val request = UpsertPushPreferencesRequest(listOf(input))
        return upsertPushPreferences(request)
            .parseUserPushPreferencesResponse()
    }

    override fun snoozeUserPushNotifications(until: Date): Call<PushPreference> {
        val input = PushPreferenceInput(
            channelCid = null,
            chatLevel = null,
            disabledUntil = until,
            removeDisable = null,
        )
        val request = UpsertPushPreferencesRequest(listOf(input))
        return upsertPushPreferences(request)
            .parseUserPushPreferencesResponse()
    }

    override fun setUserPushSchedule(schedule: PushSchedule): Call<PushPreference> {
        // remove_schedule together with schedule replaces the stored schedule instead of merging into it
        val input = PushPreferenceInput(
            channelCid = null,
            removeSchedule = true,
            schedule = with(dtoMapping) { schedule.toPushScheduleInput() },
        )
        return upsertPushPreferences(UpsertPushPreferencesRequest(listOf(input)))
            .parseUserPushPreferencesResponse()
    }

    override fun removeUserPushSchedule(): Call<PushPreference> {
        val input = PushPreferenceInput(
            channelCid = null,
            removeSchedule = true,
        )
        return upsertPushPreferences(UpsertPushPreferencesRequest(listOf(input)))
            .parseUserPushPreferencesResponse()
    }

    override fun setChannelPushPreference(cid: String, level: PushPreferenceLevel): Call<PushPreference> {
        val input = PushPreferenceInput(
            channelCid = cid,
            chatLevel = PushPreferenceInput.ChatLevel.fromString(level.value),
            disabledUntil = null,
            removeDisable = true,
        )
        val request = UpsertPushPreferencesRequest(listOf(input))
        return upsertPushPreferences(request)
            .parseChannelPushPreferencesResponse(cid)
    }

    override fun snoozeChannelPushNotifications(cid: String, until: Date): Call<PushPreference> {
        val input = PushPreferenceInput(
            channelCid = cid,
            chatLevel = null,
            disabledUntil = until,
            removeDisable = null,
        )
        val request = UpsertPushPreferencesRequest(listOf(input))
        return upsertPushPreferences(request)
            .parseChannelPushPreferencesResponse(cid)
    }

    override fun setUserChatPreferences(preferences: ChatPreferences): Call<PushPreference> {
        val input = PushPreferenceInput(
            channelCid = null,
            chatLevel = null,
            disabledUntil = null,
            removeDisable = null,
            chatPreferences = with(dtoMapping) { preferences.toChatPreferencesInput() },
        )
        return upsertPushPreferences(UpsertPushPreferencesRequest(listOf(input)))
            .parseUserPushPreferencesResponse()
    }

    override fun setChannelChatPreferences(cid: String, preferences: ChatPreferences): Call<PushPreference> {
        val input = PushPreferenceInput(
            channelCid = cid,
            chatLevel = null,
            disabledUntil = null,
            removeDisable = null,
            chatPreferences = with(dtoMapping) { preferences.toChatPreferencesInput() },
        )
        return upsertPushPreferences(UpsertPushPreferencesRequest(listOf(input)))
            .parseChannelPushPreferencesResponse(cid)
    }

    override fun createUserGroup(
        name: String,
        id: String?,
        description: String?,
        teamId: String?,
        memberIds: List<String>?,
    ): Call<UserGroup> {
        val body = CreateUserGroupRequest(
            id = id,
            name = name,
            description = description,
            teamId = teamId,
            memberIds = memberIds,
        )
        return endpoint { createUserGroup(createUserGroupRequest = body) }
            .mapUserGroup(CreateUserGroupResponse::userGroup)
    }

    override fun queryUserGroups(
        limit: Int?,
        idGt: String?,
        createdAtGt: String?,
        teamId: String?,
    ): Call<List<UserGroup>> {
        return endpoint { listUserGroups(limit = limit, idGt = idGt, createdAtGt = createdAtGt, teamId = teamId) }
            .mapUserGroups(ListUserGroupsResponse::userGroups)
    }

    override fun searchUserGroups(
        query: String,
        limit: Int?,
        teamId: String?,
        nameGt: String?,
        idGt: String?,
    ): Call<List<UserGroup>> {
        return endpoint {
            searchUserGroups(query = query, limit = limit, nameGt = nameGt, idGt = idGt, teamId = teamId)
        }.mapUserGroups(SearchUserGroupsResponse::userGroups)
    }

    override fun getUserGroup(id: String, teamId: String?): Call<UserGroup> {
        return endpoint { getUserGroup(id = id, teamId = teamId) }.mapUserGroup(GetUserGroupResponse::userGroup)
    }

    override fun updateUserGroup(
        id: String,
        name: String?,
        description: String?,
        teamId: String?,
    ): Call<UserGroup> {
        val body = UpdateUserGroupRequest(
            name = name,
            description = description,
            teamId = teamId,
        )
        return endpoint { updateUserGroup(id = id, updateUserGroupRequest = body) }
            .mapUserGroup(UpdateUserGroupResponse::userGroup)
    }

    override fun deleteUserGroup(id: String, teamId: String?): Call<Unit> {
        return endpoint { deleteUserGroup(id = id, teamId = teamId) }.toUnitCall()
    }

    override fun addUserGroupMembers(
        id: String,
        memberIds: List<String>,
        asAdmin: Boolean?,
        teamId: String?,
    ): Call<UserGroup> {
        val body = AddUserGroupMembersRequest(
            memberIds = memberIds,
            asAdmin = asAdmin,
            teamId = teamId,
        )
        return endpoint { addUserGroupMembers(id = id, addUserGroupMembersRequest = body) }
            .mapUserGroup(AddUserGroupMembersResponse::userGroup)
    }

    override fun removeUserGroupMembers(
        id: String,
        memberIds: List<String>,
        teamId: String?,
    ): Call<UserGroup> {
        val body = RemoveUserGroupMembersRequest(
            memberIds = memberIds,
            teamId = teamId,
        )
        return endpoint { removeUserGroupMembers(id = id, removeUserGroupMembersRequest = body) }
            .mapUserGroup(RemoveUserGroupMembersResponse::userGroup)
    }

    private fun <T : Any> Call<T>.mapUserGroup(extract: (T) -> UserGroupResponse?) =
        flatMap { response ->
            CoroutineCall(coroutineScope) {
                when (val userGroup = extract(response)) {
                    null -> Result.Failure(
                        Error.GenericError("UserGroup response is missing the user_group field"),
                    )
                    else -> Result.Success(with(domainMapping) { userGroup.toDomain() })
                }
            }
        }

    private fun <T : Any> Call<T>.mapMessage(extract: (T) -> MessageResponse?): Call<Message> =
        flatMapDomain { response ->
            extract(response)
                ?.let { message -> CoroutineCall(coroutineScope) { Result.Success(message.toDomain()) } }
                ?: ErrorCall(coroutineScope, Error.GenericError(MISSING_MESSAGE))
        }

    private fun <T : Any> Call<T>.mapUserGroups(extract: (T) -> List<UserGroupResponse>) =
        map { response -> with(domainMapping) { extract(response).map { it.toDomain() } } }

    override fun searchRoles(
        query: String,
        limit: Int?,
        roleType: RoleType?,
        includeGlobalRoles: Boolean?,
        nameGt: String?,
    ): Call<List<Role>> {
        return endpoint {
            searchRoles(
                query = query,
                limit = limit,
                nameGt = nameGt,
                roleType = roleType?.value,
                includeGlobalRoles = includeGlobalRoles,
            )
        }.map { response ->
            with(domainMapping) { response.roles.map { it.toDomain() } }
        }
    }

    override fun muteCurrentUser(): Call<Mute> {
        return muteUser(
            userId = userId,
            timeout = null,
        )
    }

    override fun unmuteCurrentUser(): Call<Unit> {
        return unmuteUser(userId)
    }

    override fun muteUser(
        userId: String,
        timeout: Int?,
    ): Call<Mute> {
        return moderationV1Api.muteUser(
            body = MuteUserRequest(
                target_id = userId,
                user_id = this.userId,
                timeout = timeout,
            ),
        ).mapV1Domain { response ->
            response.mute.toDomain()
        }
    }

    override fun unmuteUser(userId: String): Call<Unit> {
        return moderationV1Api.unmuteUser(
            body = MuteUserRequest(
                target_id = userId,
                user_id = this.userId,
                timeout = null,
            ),
        ).toUnitCall()
    }

    override fun muteChannel(
        channelType: String,
        channelId: String,
        expiration: Int?,
    ): Call<List<ChannelMute>> {
        val request = MuteChannelRequest(channelCids = listOf("$channelType:$channelId"), expiration = expiration)
        return endpoint { muteChannel(muteChannelRequest = request) }
            .mapDomain { response ->
                response.channelMutes?.map { it.toDomain() } ?: listOfNotNull(response.channelMute?.toDomain())
            }
    }

    override fun unmuteChannel(
        channelType: String,
        channelId: String,
    ): Call<Unit> {
        val request = UnmuteChannelRequest(channelCids = listOf("$channelType:$channelId"))
        return endpoint { unmuteChannel(unmuteChannelRequest = request) }.toUnitCall()
    }

    override fun sendFile(
        channelType: String,
        channelId: String,
        file: File,
        messageId: String?,
        callback: ProgressCallback?,
        transform: Boolean,
    ): Call<UploadedFile> = CoroutineCall(coroutineScope) {
        val transformedFile = if (transform) fileTransformer.transform(file) else file
        // Read userId only after the (potentially slow) file transform, so a connection established in the
        // meantime is picked up.
        val uploadContext = FileUploadContext(
            channelType = channelType,
            channelId = channelId,
            userId = userId,
            messageId = messageId,
        )
        fileUploader.sendFile(uploadContext, transformedFile, callback)
            .notifyProgressCallback(callback)
    }

    override fun sendImage(
        channelType: String,
        channelId: String,
        file: File,
        messageId: String?,
        callback: ProgressCallback?,
        transform: Boolean,
    ): Call<UploadedFile> = CoroutineCall(coroutineScope) {
        val transformedFile = if (transform) fileTransformer.transform(file) else file
        // Read userId only after the (potentially slow) file transform, so a connection established in the
        // meantime is picked up.
        val uploadContext = FileUploadContext(
            channelType = channelType,
            channelId = channelId,
            userId = userId,
            messageId = messageId,
        )
        fileUploader.sendImage(uploadContext, transformedFile, callback)
            .notifyProgressCallback(callback)
    }

    private fun Result<UploadedFile>.notifyProgressCallback(callback: ProgressCallback?): Result<UploadedFile> =
        also { result ->
            callback?.let { cb ->
                result
                    .onSuccess { uploadedFile -> cb.onSuccess(url = uploadedFile.file) }
                    .onError(cb::onError)
            }
        }

    override fun deleteFile(channelType: String, channelId: String, url: String): Call<Unit> {
        return CoroutineCall(coroutineScope) {
            fileUploader.deleteFile(
                channelType = channelType,
                channelId = channelId,
                userId = userId,
                url = url,
            )
        }
    }

    override fun deleteImage(channelType: String, channelId: String, url: String): Call<Unit> {
        return CoroutineCall(coroutineScope) {
            fileUploader.deleteImage(
                channelType = channelType,
                channelId = channelId,
                userId = userId,
                url = url,
            )
        }
    }

    override fun uploadFile(
        file: File,
        progressCallback: ProgressCallback?,
    ): Call<UploadedFile> = CoroutineCall(coroutineScope) {
        fileTransformer.transform(file)
            .let { transformedFile ->
                fileUploader.uploadFile(
                    file = transformedFile,
                    progressCallback = progressCallback,
                )
            }.onSuccess { uploadedFile ->
                progressCallback?.onSuccess(url = uploadedFile.file)
            }
            .onError { error ->
                progressCallback?.onError(error)
            }
    }

    override fun deleteFile(
        url: String,
    ): Call<Unit> =
        CoroutineCall(coroutineScope) {
            fileUploader.deleteFile(url = url)
        }

    override fun uploadImage(
        file: File,
        progressCallback: ProgressCallback?,
    ): Call<UploadedFile> = CoroutineCall(coroutineScope) {
        fileTransformer.transform(file)
            .let { transformedFile ->
                fileUploader.uploadImage(
                    file = transformedFile,
                    progressCallback = progressCallback,
                )
            }.onSuccess { uploadedFile ->
                progressCallback?.onSuccess(url = uploadedFile.file)
            }
            .onError { error ->
                progressCallback?.onError(error)
            }
    }

    override fun deleteImage(
        url: String,
    ): Call<Unit> =
        CoroutineCall(coroutineScope) {
            fileUploader.deleteImage(url = url)
        }

    override fun flagUser(
        userId: String,
        reason: String?,
        customData: Map<String, String>,
    ): Call<Flag> =
        flag(
            FlagUserRequest(
                targetUserId = userId,
                reason = reason,
                custom = customData,
            ),
        )

    override fun unflagUser(userId: String): Call<Flag> =
        unflag(mutableMapOf("target_user_id" to userId))

    override fun flagMessage(
        messageId: String,
        reason: String?,
        customData: Map<String, String>,
    ): Call<Flag> =
        flag(
            FlagMessageRequest(
                targetMessageId = messageId,
                reason = reason,
                custom = customData,
            ),
        )

    override fun unflagMessage(messageId: String): Call<Flag> =
        unflag(mutableMapOf("target_message_id" to messageId))

    private fun flag(body: FlagRequest): Call<Flag> {
        return moderationV1Api.flag(body = body).mapV1Domain { response ->
            response.flag.toDomain()
        }
    }

    private fun unflag(body: Map<String, String>): Call<Flag> {
        return moderationV1Api.unflag(body = body).mapV1Domain { response ->
            response.flag.toDomain()
        }
    }

    override fun banUser(
        targetId: String,
        timeout: Int?,
        reason: String?,
        channelType: String,
        channelId: String,
        shadow: Boolean,
    ): Call<Unit> {
        return moderationV1Api.banUser(
            body = BanUserRequest(
                target_user_id = targetId,
                timeout = timeout,
                reason = reason,
                type = channelType,
                id = channelId,
                shadow = shadow,
            ),
        ).toUnitCall()
    }

    override fun unbanUser(
        targetId: String,
        channelType: String,
        channelId: String,
        shadow: Boolean,
    ): Call<Unit> {
        return moderationV1Api.unbanUser(
            targetUserId = targetId,
            channelId = channelId,
            channelType = channelType,
            shadow = shadow,
        ).toUnitCall()
    }

    override fun queryBannedUsers(
        filter: FilterObject,
        sort: QuerySorter<BannedUsersSort>,
        offset: Int?,
        limit: Int?,
        createdAtAfter: Date?,
        createdAtAfterOrEqual: Date?,
        createdAtBefore: Date?,
        createdAtBeforeOrEqual: Date?,
    ): Call<List<BannedUser>> {
        val payload = QueryBannedUsersPayload(
            filterConditions = filter.toMap(),
            sort = sort.toSortParams(),
            offset = offset,
            limit = limit,
            createdAtAfter = createdAtAfter,
            createdAtAfterOrEqual = createdAtAfterOrEqual,
            createdAtBefore = createdAtBefore,
            createdAtBeforeOrEqual = createdAtBeforeOrEqual,
        )
        return endpoint { queryBannedUsers(payload = JsonQuery(payload)) }.flatMapDomain { response ->
            val bans = response.bans.mapNotNull { it.toDomain() }
            if (bans.size == response.bans.size) {
                CoroutineCall(coroutineScope) { Result.Success(bans) }
            } else {
                // A ban always names the user it targets, so a missing one means the response cannot be mapped.
                val error = Error.GenericError("A ban in the query banned users response carried no user")
                ErrorCall(coroutineScope, error)
            }
        }
    }

    override fun enableSlowMode(
        channelType: String,
        channelId: String,
        cooldownTimeInSeconds: Int,
    ): Call<Channel> = updateCooldown(
        channelType = channelType,
        channelId = channelId,
        cooldownTimeInSeconds = cooldownTimeInSeconds,
    )

    override fun disableSlowMode(
        channelType: String,
        channelId: String,
    ): Call<Channel> = updateCooldown(
        channelType = channelType,
        channelId = channelId,
        cooldownTimeInSeconds = 0,
    )

    private fun updateCooldown(
        channelType: String,
        channelId: String,
        cooldownTimeInSeconds: Int,
    ): Call<Channel> {
        val request = UpdateChannelPartialRequest(set = mapOf("cooldown" to cooldownTimeInSeconds))
        return endpoint {
            updateChannelPartial(type = channelType, id = channelId, updateChannelPartialRequest = request)
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun stopWatching(channelType: String, channelId: String): Call<Unit> = postponeCall {
        endpoint {
            stopWatchingChannel(type = channelType, id = channelId, connectionId = connectionId)
        }.toUnitCall()
    }

    override fun getPinnedMessages(
        channelType: String,
        channelId: String,
        limit: Int,
        sort: QuerySorter<Message>,
        pagination: PinnedMessagesPagination,
    ): Call<List<Message>> {
        val sortParams = JsonQuery(sort.toSortParams())
        return endpoint {
            val type = channelType
            val id = channelId
            when (pagination) {
                is AroundMessage ->
                    getPinnedMessages(type, id, limit, idAround = pagination.messageId, sort = sortParams)
                is BeforeMessage -> if (pagination.inclusive) {
                    getPinnedMessages(type, id, limit, idLte = pagination.messageId, sort = sortParams)
                } else {
                    getPinnedMessages(type, id, limit, idLt = pagination.messageId, sort = sortParams)
                }
                is AfterMessage -> if (pagination.inclusive) {
                    getPinnedMessages(type, id, limit, idGte = pagination.messageId, sort = sortParams)
                } else {
                    getPinnedMessages(type, id, limit, idGt = pagination.messageId, sort = sortParams)
                }
                is AroundDate ->
                    getPinnedMessages(type, id, limit, pinnedAtAround = pagination.date, sort = sortParams)
                is BeforeDate -> if (pagination.inclusive) {
                    getPinnedMessages(type, id, limit, pinnedAtBeforeOrEqual = pagination.date, sort = sortParams)
                } else {
                    getPinnedMessages(type, id, limit, pinnedAtBefore = pagination.date, sort = sortParams)
                }
                is AfterDate -> if (pagination.inclusive) {
                    getPinnedMessages(type, id, limit, pinnedAtAfterOrEqual = pagination.date, sort = sortParams)
                } else {
                    getPinnedMessages(type, id, limit, pinnedAtAfter = pagination.date, sort = sortParams)
                }
            }
        }.mapDomain { response ->
            response.messages.map {
                it.toDomain()
            }
        }
    }

    override fun updateChannel(
        channelType: String,
        channelId: String,
        extraData: Map<String, Any>,
        updateMessage: Message?,
    ): Call<Channel> {
        return endpoint {
            updateChannel(
                type = channelType,
                id = channelId,
                updateChannelRequest = with(dtoMapping) {
                    UpdateChannelRequest(
                        data = extraData.toChannelInputRequest(),
                        message = updateMessage?.toMessageRequest(),
                    )
                },
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun updateChannelPartial(
        channelType: String,
        channelId: String,
        set: Map<String, Any>,
        unset: List<String>,
    ): Call<Channel> {
        return endpoint {
            updateChannelPartial(
                type = channelType,
                id = channelId,
                updateChannelPartialRequest = UpdateChannelPartialRequest(set = set, unset = unset),
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun showChannel(
        channelType: String,
        channelId: String,
    ): Call<Unit> {
        return endpoint { showChannel(type = channelType, id = channelId) }.toUnitCall()
    }

    override fun hideChannel(
        channelType: String,
        channelId: String,
        clearHistory: Boolean,
    ): Call<Unit> {
        return endpoint {
            hideChannel(
                type = channelType,
                id = channelId,
                hideChannelRequest = HideChannelRequest(clearHistory),
            )
        }.toUnitCall()
    }

    override fun truncateChannel(
        channelType: String,
        channelId: String,
        systemMessage: Message?,
        hardDelete: Boolean,
        skipPush: Boolean,
    ): Call<Channel> {
        return endpoint {
            truncateChannel(
                type = channelType,
                id = channelId,
                truncateChannelRequest = with(dtoMapping) {
                    TruncateChannelRequest(
                        hardDelete = hardDelete,
                        skipPush = skipPush,
                        message = systemMessage?.toMessageRequest(),
                    )
                },
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun rejectInvite(channelType: String, channelId: String): Call<Channel> {
        return endpoint {
            updateChannel(
                type = channelType,
                id = channelId,
                updateChannelRequest = UpdateChannelRequest(rejectInvite = true),
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun acceptInvite(
        channelType: String,
        channelId: String,
        message: String?,
    ): Call<Channel> {
        return endpoint {
            updateChannel(
                type = channelType,
                id = channelId,
                updateChannelRequest = UpdateChannelRequest(
                    acceptInvite = true,
                    message = message?.let { MessageRequest(text = it) },
                ),
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun deleteChannel(channelType: String, channelId: String): Call<Channel> {
        return endpoint {
            deleteChannel(
                type = channelType,
                id = channelId,
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun getUnreadCounts(): Call<UnreadCounts> = endpoint { unreadCounts() }
        .mapDomain { it.toDomain() }

    override fun markRead(channelType: String, channelId: String, messageId: String): Call<Unit> {
        return endpoint {
            markRead(
                type = channelType,
                id = channelId,
                markReadRequest = MarkReadRequest(messageId = messageId),
            )
        }.toUnitCall()
    }

    override fun markDelivered(messages: List<Message>): Call<Unit> =
        endpoint {
            markDelivered(
                markDeliveredRequest = MarkDeliveredRequest(
                    latestDeliveredMessages = messages.map { DeliveredMessagePayload(cid = it.cid, id = it.id) },
                ),
            )
        }.toUnitCall()

    override fun markThreadRead(channelType: String, channelId: String, threadId: String): Call<Unit> {
        return endpoint {
            markRead(
                type = channelType,
                id = channelId,
                markReadRequest = MarkReadRequest(threadId = threadId),
            )
        }.toUnitCall()
    }

    override fun markUnread(
        channelType: String,
        channelId: String,
        messageId: String?,
        messageTimestamp: Date?,
        threadId: String?,
    ): Call<Unit> {
        val request = MarkUnreadRequest(
            messageId = messageId,
            messageTimestamp = messageTimestamp,
            threadId = threadId,
        )
        return endpoint { markUnread(channelType, channelId, request) }.toUnitCall()
    }

    override fun markAllRead(): Call<Unit> {
        return endpoint { markChannelsRead(markChannelsReadRequest = MarkChannelsReadRequest()) }.toUnitCall()
    }

    override fun addMembers(
        channelType: String,
        channelId: String,
        members: List<MemberData>,
        systemMessage: Message?,
        hideHistory: Boolean?,
        hideHistoryBefore: Date?,
        skipPush: Boolean?,
    ): Call<Channel> {
        return endpoint {
            updateChannel(
                type = channelType,
                id = channelId,
                updateChannelRequest = with(dtoMapping) {
                    UpdateChannelRequest(
                        addMembers = members.map { it.toChannelMemberRequest() },
                        message = systemMessage?.toMessageRequest(),
                        hideHistory = hideHistory,
                        hideHistoryBefore = hideHistoryBefore,
                        skipPush = skipPush,
                    )
                },
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun removeMembers(
        channelType: String,
        channelId: String,
        members: List<String>,
        systemMessage: Message?,
        skipPush: Boolean?,
    ): Call<Channel> {
        return endpoint {
            updateChannel(
                type = channelType,
                id = channelId,
                updateChannelRequest = with(dtoMapping) {
                    UpdateChannelRequest(
                        removeMembers = members,
                        message = systemMessage?.toMessageRequest(),
                        skipPush = skipPush,
                    )
                },
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun inviteMembers(
        channelType: String,
        channelId: String,
        members: List<String>,
        systemMessage: Message?,
        skipPush: Boolean?,
    ): Call<Channel> {
        return endpoint {
            updateChannel(
                type = channelType,
                id = channelId,
                updateChannelRequest = with(dtoMapping) {
                    UpdateChannelRequest(
                        invites = members.map { ChannelMemberRequest(userId = it) },
                        message = systemMessage?.toMessageRequest(),
                        skipPush = skipPush,
                    )
                },
            )
        }.flatMapDomain { it.toDomain().toChannelCall() }
    }

    override fun partialUpdateMember(
        channelType: String,
        channelId: String,
        set: Map<String, Any>,
        unset: List<String>,
    ): Call<Member> {
        return endpoint {
            updateMemberPartial(
                type = channelType,
                id = channelId,
                updateMemberPartialRequest = UpdateMemberPartialRequest(set = set, unset = unset),
            )
        }.flatMapDomain { toMemberCall(it) }
    }

    /**
     * Succeeds with [this] channel, or fails the call when the response carried none.
     */
    private fun Channel?.toChannelCall(): Call<Channel> = this
        ?.let { channel -> CoroutineCall(coroutineScope) { Result.Success(channel) } }
        ?: ErrorCall(coroutineScope, Error.GenericError("The response carried no channel"))

    /**
     * Maps each channel state, or fails the call when one carries no channel: a channel state always has one, so the
     * response cannot be mapped without it.
     */
    private fun <R : Any> DomainMapping.channelsCall(
        states: List<ChannelStateResponseFields>,
        transform: (List<Channel>) -> R,
    ): Call<R> {
        val channels = states.mapNotNull { flattenChannelState(it) }
        return if (channels.size == states.size) {
            CoroutineCall(coroutineScope) { Result.Success(transform(channels)) }
        } else {
            ErrorCall(coroutineScope, Error.GenericError(MISSING_CHANNEL_IN_STATE))
        }
    }

    private fun DomainMapping.flattenChannelState(state: ChannelStateResponseFields): Channel? {
        val response = state.channel ?: return null
        val channelInfo = response.toChannelInfo()
        val channel = response.toDomain()
        return channel.copy(
            watcherCount = state.watcherCount ?: 0,
            read = state.read.orEmpty().map {
                it.toDomain(lastReceivedEventDate = channel.lastMessageAt ?: it.lastRead)
            },
            members = state.members.map { it.toDomain() },
            membership = state.membership?.toDomain(),
            messages = state.messages.map { it.toDomain(channelInfo).enrichWithCid(channel.cid) },
            pendingMessages = state.pendingMessages.orEmpty().mapNotNull { it.toDomain(channel.cid, channelInfo) },
            pinnedMessages = state.pinnedMessages.map { it.toDomain(channelInfo).enrichWithCid(channel.cid) },
            pushPreference = state.pushPreferences?.toDomain(),
            watchers = state.watchers.orEmpty().map { it.toDomain() },
            hidden = state.hidden,
            hiddenMessagesBefore = state.hideMessagesBefore,
            draftMessage = state.draft?.toDomain(),
            activeLiveLocations = state.activeLiveLocations.orEmpty().map { it.toDomain() },
            scheduledMessages = state.scheduledMessages?.map { it.toDomain() },
        ).syncUnreadCountWithReads(currentUserIdProvider())
    }

    override fun getNewerReplies(
        parentId: String,
        limit: Int,
        lastId: String?,
    ): Call<List<Message>> = endpoint {
        getReplies(
            parentId = parentId,
            limit = limit,
            idGt = lastId,
            sort = JsonQuery(listOf(SortParamRequest(field = "created_at", direction = 1))),
        )
    }.mapDomain { response ->
        response.messages.map {
            it.toDomain()
        }
    }

    override fun getRepliesAround(
        parentId: String,
        aroundId: String,
        limit: Int,
    ): Call<List<Message>> = endpoint {
        getReplies(
            parentId = parentId,
            limit = limit,
            idAround = aroundId,
        )
    }.mapDomain { response ->
        response.messages.map {
            it.toDomain()
        }
    }

    override fun getReplies(messageId: String, limit: Int): Call<List<Message>> {
        return endpoint {
            getReplies(
                parentId = messageId,
                limit = limit,
            )
        }.mapDomain { response ->
            response.messages.map {
                it.toDomain()
            }
        }
    }

    override fun getRepliesMore(messageId: String, firstId: String, limit: Int): Call<List<Message>> {
        return endpoint {
            getReplies(
                parentId = messageId,
                limit = limit,
                idLt = firstId,
            )
        }.mapDomain { response ->
            response.messages.map {
                it.toDomain()
            }
        }
    }

    override fun sendAction(request: DomainSendActionRequest): Call<Message> {
        return endpoint {
            runMessageAction(
                id = request.messageId,
                messageActionRequest = MessageActionRequest(
                    formData = request.formData.entries.associate { (k, v) -> k.toString() to v.toString() },
                ),
            )
        }.mapMessage(MessageActionResponse::message)
    }

    override fun updateUsers(users: List<User>): Call<List<User>> {
        val request = with(dtoMapping) { UpdateUsersRequest(users.associateBy({ it.id }, { it.toUserRequest() })) }
        return endpoint { updateUsers(updateUsersRequest = request) }.mapDomain { response ->
            response.users.values.map {
                it.toDomain()
            }
        }
    }

    override fun blockUser(userId: String): Call<UserBlock> {
        return endpoint {
            blockUsers(
                blockUsersRequest = BlockUsersRequest(userId),
            )
        }.mapDomain { response ->
            response.toDomain()
        }
    }

    override fun queryBlockedUsers(): Call<List<UserBlock>> =
        endpoint { getBlockedUsers() }.mapDomain {
            it.blocks.toDomain()
        }

    override fun unblockUser(userId: String): Call<Unit> {
        return endpoint { unblockUsers(unblockUsersRequest = UnblockUsersRequest(userId)) }.toUnitCall()
    }

    override fun partialUpdateUser(id: String, set: Map<String, Any>, unset: List<String>): Call<List<User>> {
        val user = UpdateUserPartialRequest(id = id, set = set, unset = unset)
        val request = UpdateUsersPartialRequest(users = listOf(user))
        return endpoint { updateUsersPartial(updateUsersPartialRequest = request) }.mapDomain { response ->
            response.users.values.map { it.toDomain() }
        }
    }

    override fun getGuestUser(userId: String, userName: String): Call<GuestUser> {
        val request = CreateGuestRequest(user = UserRequest(id = userId, name = userName))
        return endpointCall(parser, coroutineScope) { anonymousChatEndpoints.createGuest(createGuestRequest = request) }
            .mapDomain { response ->
                GuestUser(
                    response.user.toDomain(),
                    response.accessToken,
                )
            }
    }

    override fun translate(messageId: String, language: String): Call<Message> {
        val request = TranslateMessageRequest(TranslateMessageRequest.Language.fromString(language))
        return endpoint { translateMessage(id = messageId, translateMessageRequest = request) }.mapDomain { response ->
            response.message.toDomain()
        }
    }

    override fun transcribeMessage(messageId: String): Call<Message> =
        endpoint { transcribeMessage(id = messageId) }.mapDomain { it.message.toDomain() }

    override fun og(url: String): Call<Attachment> =
        endpoint { getOG(url = url) }.mapDomain { it.toDomain() }

    override fun searchMessages(
        channelFilter: FilterObject,
        messageFilter: FilterObject,
        offset: Int?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Message>?,
    ): Call<SearchMessagesResult> {
        val newRequest = io.getstream.chat.android.network.models.SearchPayload(
            filterConditions = channelFilter.toMap(),
            messageFilterConditions = messageFilter.toMap(),
            offset = offset,
            limit = limit,
            next = next,
            sort = sort?.toSortParams(),
        )
        return endpoint { search(payload = JsonQuery(newRequest)) }
            .mapDomain { response ->
                SearchMessagesResult(
                    messages = searchResultMessages(response.results),
                    next = response.next,
                    previous = response.previous,
                    resultsWarning = response.resultsWarning?.toDomain(),
                )
            }
    }

    override fun searchAll(
        query: String,
        entities: Set<SearchAllEntity>?,
        limit: Int?,
        next: Map<SearchAllEntity, String>?,
        channelsMatchMemberNames: Boolean,
        messagesIncludeMembers: Boolean,
    ): Call<SearchAllResult> {
        val request = io.getstream.chat.android.network.models.SearchAllRequest(
            query = query,
            entities = entities?.map(SearchAllEntity::value),
            limit = limit,
            next = next?.mapKeys { (entity, _) -> entity.value },
            channelsMatchMemberNames = channelsMatchMemberNames,
            messagesIncludeMembers = messagesIncludeMembers,
        )
        return endpoint { searchAll(searchAllRequest = request) }
            .flatMapDomain { response ->
                channelsCall(response.channels?.channels.orEmpty()) { mappedChannels ->
                    SearchAllResult(
                        messages = response.messages?.let { section ->
                            searchAllSection(
                                items = searchResultMessages(section.results.orEmpty()),
                                next = section.next,
                                error = section.error,
                                warning = section.warning,
                                resultsWarning = section.resultsWarning?.toDomain(),
                            )
                        },
                        users = response.users?.let { section ->
                            searchAllSection(
                                items = section.users.orEmpty().map { it.toDomain() },
                                next = section.next,
                                error = section.error,
                                warning = section.warning,
                            )
                        },
                        channels = response.channels?.let { section ->
                            searchAllSection(
                                items = mappedChannels,
                                next = section.next,
                                error = section.error,
                                warning = section.warning,
                            )
                        },
                    )
                }
            }
    }

    private fun DomainMapping.searchResultMessages(
        results: List<io.getstream.chat.android.network.models.SearchResult>,
    ): List<Message> = results.mapNotNull { it.message?.toDomain() }.map { message ->
        (message.cid.takeUnless(CharSequence::isBlank) ?: message.channelInfo?.cid)
            ?.let(message::enrichWithCid)
            ?: message
    }

    private fun <T> DomainMapping.searchAllSection(
        items: List<T>,
        next: String?,
        error: SearchAllSectionErrorDto?,
        warning: SearchAllWarningDto?,
        resultsWarning: SearchWarning? = null,
    ): SearchAllSection<T> = SearchAllSection(
        items = items,
        next = next,
        error = error?.toDomain(),
        isCursorRejected = warning?.code == SearchAllWarningDto.Code.CursorRejected,
        resultsWarning = resultsWarning,
    )

    override fun queryChannels(query: QueryChannelsRequest): Call<QueryChannelsResult> {
        val request = io.getstream.chat.android.network.models.QueryChannelsRequest(
            filterConditions = if (query.predefinedFilter != null) null else query.filter.toMap(),
            sort = if (query.predefinedFilter != null) null else query.querySort.toSortParams(),
            predefinedFilter = query.predefinedFilter,
            filterValues = query.filterValues,
            sortValues = query.sortValues,
            offset = query.offset,
            limit = query.limit,
            messageLimit = query.messageLimit,
            memberLimit = query.memberLimit,
            state = query.state,
            watch = query.watch,
            presence = query.presence,
            includeScheduledMessages = query.includeScheduledMessages.takeIf { it },
            includeActiveMemberCount = query.includeActiveMemberCount.takeIf { it },
        )

        val lazyQueryChannelsCall = {
            endpoint {
                queryChannels(
                    connectionId = connectionId,
                    queryChannelsRequest = request,
                )
            }.flatMapDomain { response ->
                channelsCall(response.channels) { channels ->
                    QueryChannelsResult(
                        channels = channels,
                        predefinedFilter = response.predefinedFilter?.let {
                            val (filter, filterFields) = it.filter.toFilterDomainWithFields()
                                ?: return@let null
                            val sort = it.sort.toSortDomain()
                                ?: defaultPredefinedFilterSort(filterFields)
                            PredefinedFilter(filter, sort)
                        },
                    )
                }
            }
        }

        val isConnectionRequired = query.watch || query.presence
        return if (connectionId.isBlank() && isConnectionRequired) {
            logger.i { "[queryChannels] postponing because an active connection is required" }
            postponeCall(lazyQueryChannelsCall)
        } else {
            lazyQueryChannelsCall()
        }
    }

    override fun queryGroupedChannels(
        limit: Int?,
        groups: Map<String, GroupedChannelsGroupQuery>?,
        sort: QuerySorter<Channel>?,
        watch: Boolean,
        presence: Boolean,
    ): Call<GroupedChannels> {
        val body = io.getstream.chat.android.network.models.GroupedQueryChannelsRequest(
            limit = limit,
            groups = groups?.mapValues { (_, query) ->
                io.getstream.chat.android.network.models.GroupedChannelsGroupRequest(
                    limit = query.limit,
                    next = query.next,
                    prev = query.prev,
                    filterConditions = query.filter?.toMap(),
                )
            },
            watch = watch,
            presence = presence,
            sort = sort?.toSortParams(),
        )
        val lazyCall = {
            endpoint {
                groupedQueryChannels(
                    connectionId = connectionId,
                    groupedQueryChannelsRequest = body,
                )
            }.flatMapDomain { response ->
                val groups = response.groups.mapValues { (key, bucket) ->
                    GroupedChannelsGroup(
                        groupKey = key,
                        channels = bucket.channels.map { state ->
                            flattenChannelState(state) ?: return@flatMapDomain ErrorCall(
                                coroutineScope,
                                Error.GenericError(MISSING_CHANNEL_IN_STATE),
                            )
                        },
                        unreadChannels = bucket.unreadChannels ?: 0,
                        next = bucket.next,
                        prev = bucket.prev,
                    )
                }
                CoroutineCall(coroutineScope) { Result.Success(GroupedChannels(groups = groups)) }
            }
        }
        val isConnectionRequired = watch || presence
        return if (isConnectionRequired && connectionId.isBlank()) {
            logger.i { "[queryGroupedChannels] postponing because an active connection is required" }
            postponeCall(lazyCall)
        } else {
            lazyCall()
        }
    }

    override fun queryChannel(channelType: String, channelId: String, query: QueryChannelRequest): Call<Channel> {
        val request = with(dtoMapping) { query.toChannelGetOrCreateRequest() }

        val lazyQueryChannelCall = {
            endpoint {
                if (channelId.isEmpty()) {
                    getOrCreateDistinctChannel(
                        type = channelType,
                        connectionId = connectionId,
                        channelGetOrCreateRequest = request,
                    )
                } else {
                    getOrCreateChannel(
                        type = channelType,
                        id = channelId,
                        connectionId = connectionId,
                        channelGetOrCreateRequest = request,
                    )
                }
            }.flatMapDomain { response -> channelsCall(listOf(response.toStateFields())) { it.single() } }
        }

        val isConnectionRequired = query.watch || query.presence
        return if (connectionId.isBlank() && isConnectionRequired) {
            logger.i { "[queryChannel] postponing because an active connection is required" }
            postponeCall(lazyQueryChannelCall)
        } else {
            lazyQueryChannelCall()
        }
    }

    override fun queryUsers(queryUsers: QueryUsersRequest): Call<List<User>> {
        val request = io.getstream.chat.android.network.models.QueryUsersPayload(
            filterConditions = queryUsers.filter.toMap(),
            offset = queryUsers.offset,
            limit = queryUsers.limit,
            sort = queryUsers.querySort.toSortParams(),
            presence = queryUsers.presence,
        )
        val lazyQueryUsersCall = {
            endpoint { queryUsers(connectionId = connectionId, payload = JsonQuery(request)) }.mapDomain { response ->
                response.users.map {
                    it.toDomain()
                }
            }
        }

        return if (connectionId.isBlank() && queryUsers.presence) {
            postponeCall(lazyQueryUsersCall)
        } else {
            lazyQueryUsersCall()
        }
    }

    override fun queryMembers(
        channelType: String,
        channelId: String,
        offset: Int,
        limit: Int,
        filter: FilterObject,
        sort: QuerySorter<Member>,
        members: List<Member>,
    ): Call<List<Member>> {
        val request = with(dtoMapping) {
            QueryMembersPayload(
                type = channelType,
                id = channelId,
                filterConditions = filter.toMap(),
                offset = offset,
                limit = limit,
                sort = sort.toSortParams(),
                members = members.map { it.toChannelMemberRequest() },
            )
        }

        return endpoint { queryMembers(payload = JsonQuery(request)) }
            .mapDomain { response ->
                response.members.map {
                    it.toDomain()
                }
            }
    }

    override fun sendEvent(
        eventType: String,
        channelType: String,
        channelId: String,
        extraData: Map<Any, Any>,
    ): Call<ChatEvent> {
        val custom = extraData.entries.associate { (key, value) -> key.toString() to value }

        // The endpoint reads a thread's parent, which typing events carry, only from the declared field.
        val parentId = custom[EVENT_PARENT_ID_KEY] as? String
        return channelApi.sendEvent(
            channelType = channelType,
            channelId = channelId,
            request = SendEventRequest(
                event = EventRequest(
                    type = eventType,
                    parentId = parentId,
                    custom = if (parentId != null) custom - EVENT_PARENT_ID_KEY else custom,
                ),
            ),
        ).readOffMain(UNREADABLE_SENT_EVENT) { v2EventParser.parseSentEvent(it.string()) }
    }

    override fun getSyncHistory(channelIds: List<String>, lastSyncAt: String, watch: Boolean): Call<SyncedEvents> {
        val cursor = ExactDate.parseOrNull(lastSyncAt)
            ?: return ErrorCall(coroutineScope, Error.GenericError("Unreadable last_sync_at: $lastSyncAt"))
        val lazySyncHistoryCall = {
            syncApi.sync(
                request = SyncRequest(lastSyncAt = cursor, channelCids = channelIds),
                watch = watch,
                connectionId = connectionId,
            ).readOffMain(UNREADABLE_SYNC_EVENTS) { v2EventParser.parseSyncEvents(it.source()) }
        }
        return if (watch && connectionId.isBlank()) {
            logger.i { "[getSyncHistory] postponing because an active connection is required" }
            postponeCall(lazySyncHistoryCall)
        } else {
            lazySyncHistoryCall()
        }
    }

    override fun downloadFile(fileUrl: String): Call<ResponseBody> {
        return fileDownloadApi.downloadFile(fileUrl)
    }

    /**
     * Queries a list of threads for the current user.
     *
     * @param query The [QueryThreadsRequest] model holding the data relevant for the `queryThreads` call.
     */
    override fun queryThreads(
        query: QueryThreadsRequest,
    ): Call<QueryThreadsResult> {
        val lazyQueryThreads = {
            endpoint {
                queryThreads(
                    connectionId,
                    io.getstream.chat.android.network.models.QueryThreadsRequest(
                        filter = query.filter?.toMap(),
                        sort = query.sort.toSortParams(),
                        watch = query.watch,
                        limit = query.limit,
                        memberLimit = query.memberLimit,
                        next = query.next,
                        participantLimit = query.participantLimit,
                        prev = query.prev,
                        replyLimit = query.replyLimit,
                    ),
                )
            }.flatMapDomain { response ->
                val threads = response.threads.mapNotNull { it.toDomain() }
                if (threads.size == response.threads.size) {
                    CoroutineCall(coroutineScope) {
                        val result = QueryThreadsResult(threads = threads, prev = response.prev, next = response.next)
                        Result.Success(result)
                    }
                } else {
                    ErrorCall(coroutineScope, Error.GenericError(MISSING_THREAD_FIELDS))
                }
            }
        }
        return if (connectionId.isBlank() && query.watch) {
            logger.i { "[queryThreads] postponing because an active connection is required" }
            postponeCall(lazyQueryThreads)
        } else {
            lazyQueryThreads()
        }
    }

    /**
     * Get a thread by message id.
     *
     * @param messageId The message id of the thread to retrieve.
     * @param options The options for the request.
     */
    override fun getThread(messageId: String, options: GetThreadOptions): Call<Thread> {
        val lazyGetThread = {
            endpoint {
                getThread(
                    messageId = messageId,
                    watch = options.watch,
                    connectionId = connectionId,
                    replyLimit = options.replyLimit,
                    participantLimit = options.participantLimit,
                    memberLimit = options.memberLimit,
                )
            }.flatMapDomain { response ->
                response.thread.toDomain()
                    ?.let { thread -> CoroutineCall(coroutineScope) { Result.Success(thread) } }
                    ?: ErrorCall(coroutineScope, Error.GenericError(MISSING_THREAD_FIELDS))
            }
        }
        return if (connectionId.isBlank() && options.watch) {
            logger.i { "[getThread] postponing because an active connection is required" }
            postponeCall(lazyGetThread)
        } else {
            lazyGetThread()
        }
    }

    /**
     * Partially update a thread.
     *
     * @param messageId The message id of the thread to update.
     * @param set The fields to set.
     * @param unset The fields to unset.
     */
    override fun partialUpdateThread(messageId: String, set: Map<String, Any>, unset: List<String>): Call<ThreadInfo> {
        return endpoint {
            updateThreadPartial(
                messageId = messageId,
                updateThreadPartialRequest = UpdateThreadPartialRequest(
                    set = set,
                    unset = unset,
                ),
            )
        }.mapDomain { response ->
            response.thread.toDomain()
        }
    }

    override fun castPollVote(
        messageId: String,
        pollId: String,
        optionId: String,
    ): Call<Vote> = castVote(
        messageId = messageId,
        pollId = pollId,
        vote = VoteData(optionId = optionId),
    )

    override fun castPollAnswer(
        messageId: String,
        pollId: String,
        answer: String,
    ): Call<Vote> = castVote(
        messageId = messageId,
        pollId = pollId,
        vote = VoteData(answerText = answer),
    )

    private fun castVote(
        messageId: String,
        pollId: String,
        vote: VoteData,
    ): Call<Vote> =
        endpoint {
            castPollVote(messageId = messageId, pollId = pollId, castPollVoteRequest = CastPollVoteRequest(vote))
        }.flatMapDomain { toVoteCall(it) }

    override fun removePollVote(messageId: String, pollId: String, voteId: String): Call<Vote> =
        endpoint { deletePollVote(messageId = messageId, pollId = pollId, voteId = voteId) }
            .flatMapDomain { toVoteCall(it) }

    override fun partialUpdatePoll(pollId: String, set: Map<String, Any>, unset: List<String>): Call<Poll> {
        val request = UpdatePollPartialRequest(set = set, unset = unset)
        return endpoint { updatePollPartial(pollId = pollId, updatePollPartialRequest = request) }
            .mapDomain { it.poll.toDomain() }
    }

    override fun closePoll(pollId: String): Call<Poll> {
        val set = mapOf("is_closed" to true)
        return partialUpdatePoll(pollId, set, emptyList())
    }

    override fun createPollOption(pollId: String, option: PollOption): Call<PollOption> {
        val body = CreatePollOptionRequest(
            text = option.text,
            custom = option.extraData,
        )
        return endpoint { createPollOption(pollId = pollId, createPollOptionRequest = body) }
            .mapDomain { it.pollOption.toDomain() }
    }

    override fun updatePollOption(pollId: String, option: PollOption): Call<PollOption> {
        val optionId = option.id ?: return ErrorCall(
            coroutineScope,
            Error.GenericError("Cannot update a poll option without an id"),
        )
        val body = UpdatePollOptionRequest(
            id = optionId,
            text = option.text,
            custom = option.extraData,
        )
        return endpoint { updatePollOption(pollId = pollId, updatePollOptionRequest = body) }
            .mapDomain { it.pollOption.toDomain() }
    }

    override fun deletePollOption(pollId: String, optionId: String): Call<Unit> {
        return endpoint { deletePollOption(pollId = pollId, optionId = optionId) }.toUnitCall()
    }

    override fun queryPollVotes(
        pollId: String,
        filter: FilterObject?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Vote>?,
    ): Call<QueryPollVotesResult> {
        val request = QueryPollVotesRequest(
            filter = filter?.toMap(),
            limit = limit,
            next = next,
            sort = sort?.toSortParams(),
        )
        return endpoint { queryPollVotes(pollId = pollId, queryPollVotesRequest = request) }.mapDomain { it.toDomain() }
    }

    override fun queryPollAnswers(
        pollId: String,
        filter: FilterObject?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Answer>?,
    ): Call<QueryPollAnswersResult> {
        val request = QueryPollVotesRequest(
            // Merged flat; is_answer overrides any caller-supplied value.
            filter = filter?.toMap().orEmpty() + ("is_answer" to true),
            limit = limit,
            next = next,
            sort = sort?.toSortParams(),
        )
        return endpoint { queryPollVotes(pollId = pollId, queryPollVotesRequest = request) }
            .mapDomain { it.toAnswersDomain() }
    }

    override fun queryPolls(
        filter: FilterObject?,
        limit: Int?,
        next: String?,
        sort: QuerySorter<Poll>?,
    ): Call<QueryPollsResult> {
        val request = QueryPollsRequest(
            filter = filter?.toMap(),
            limit = limit,
            next = next,
            sort = sort?.toSortParams(),
        )
        return endpoint { queryPolls(queryPollsRequest = request) }.mapDomain { it.toDomain() }
    }

    override fun createPoll(createPollParams: CreatePollParams): Call<Poll> {
        val body = CreatePollRequest(
            allowAnswers = createPollParams.allowAnswers,
            allowUserSuggestedOptions = createPollParams.allowUserSuggestedOptions,
            description = createPollParams.description,
            enforceUniqueVote = createPollParams.enforceUniqueVote,
            maxVotesAllowed = createPollParams.maxVotesAllowed,
            name = createPollParams.name,
            options = createPollParams.optionsWithExtraData.map {
                PollOptionInput(
                    text = it.text,
                    custom = it.extraData,
                )
            },
            votingVisibility = when (createPollParams.votingVisibility) {
                VotingVisibility.PUBLIC -> VotingVisibilityDto.Public
                VotingVisibility.ANONYMOUS -> VotingVisibilityDto.Anonymous
            },
            custom = createPollParams.extraData,
        )
        return endpoint { createPoll(createPollRequest = body) }.mapDomain { it.poll.toDomain() }
    }

    override fun updatePoll(request: UpdatePollRequest): Call<Poll> {
        val options = request.options?.map { option ->
            val optionId = option.id ?: return ErrorCall(
                coroutineScope,
                Error.GenericError("Cannot update a poll option without an id"),
            )
            PollOptionRequest(
                id = optionId,
                text = option.text,
                custom = option.extraData,
            )
        }
        val body = UpdatePollRequestDto(
            allowAnswers = request.allowAnswers,
            allowUserSuggestedOptions = request.allowUserSuggestedOptions,
            description = request.description,
            enforceUniqueVote = request.enforceUniqueVote,
            id = request.id,
            isClosed = request.isClosed,
            maxVotesAllowed = request.maxVotesAllowed,
            name = request.name,
            options = options,
            votingVisibility = when (request.votingVisibility) {
                VotingVisibility.PUBLIC -> VotingVisibilityDto.Public
                VotingVisibility.ANONYMOUS -> VotingVisibilityDto.Anonymous
            },
            custom = request.extraData,
        )
        return endpoint { updatePoll(updatePollRequest = body) }.mapDomain { it.poll.toDomain() }
    }

    override fun getPoll(pollId: String): Call<Poll> {
        return endpoint { getPoll(pollId = pollId) }.mapDomain { it.poll.toDomain() }
    }

    override fun deletePoll(pollId: String): Call<Unit> {
        return endpoint { deletePoll(pollId = pollId) }.toUnitCall()
    }

    override fun createReminder(messageId: String, remindAt: Date?): Call<MessageReminder> {
        return endpoint {
            createReminder(messageId = messageId, createReminderRequest = CreateReminderRequest(remindAt = remindAt))
        }.mapDomain { it.reminder.toDomain() }
    }

    override fun updateReminder(messageId: String, remindAt: Date?): Call<MessageReminder> {
        return endpoint {
            updateReminder(messageId = messageId, updateReminderRequest = UpdateReminderRequest(remindAt = remindAt))
        }.mapDomain { it.reminder.toDomain() }
    }

    override fun deleteReminder(messageId: String): Call<Unit> {
        return endpoint { deleteReminder(messageId = messageId) }.toUnitCall()
    }

    override fun queryReminders(
        filter: FilterObject,
        limit: Int,
        next: String?,
        sort: QuerySorter<MessageReminder>,
    ): Call<QueryRemindersResult> {
        val body = QueryRemindersRequest(
            filter = filter.toMap(),
            limit = limit,
            next = next,
            sort = sort.toSortParams(),
        )
        return endpoint { queryReminders(queryRemindersRequest = body) }.mapDomain { it.toDomain() }
    }

    override fun scheduleMessage(
        channelType: String,
        channelId: String,
        message: Message,
        scheduledAt: Date,
    ): Call<ScheduleMessageResult> = endpoint {
        sendMessage(
            type = channelType,
            id = channelId,
            sendMessageRequest = SendMessageRequest(
                message = with(dtoMapping) { message.toMessageRequest() },
                skipPush = message.skipPushNotification,
                skipEnrichUrl = message.skipEnrichUrl,
                scheduledAt = scheduledAt,
            ),
        )
    }.mapDomain { response ->
        ScheduleMessageResult(
            message = response.message.toDomain().enrichWithCid("$channelType:$channelId"),
            scheduledMessage = response.scheduledMessage?.toDomain(),
        )
    }

    override fun queryScheduledMessages(
        cid: String?,
        statuses: Set<ScheduledMessageQueryStatus>,
        limit: Int,
        next: String?,
    ): Call<QueryScheduledMessagesResult> {
        val status = statuses.takeIf { it.isNotEmpty() }?.map { ScheduledMessageQueryStatusDto.fromString(it.value) }
        val body = QueryScheduledMessagesRequest(
            limit = limit,
            next = next,
            filter = if (cid != null || status != null) ScheduledMessagesFilter(cid = cid, status = status) else null,
        )
        return endpoint { queryScheduledMessages(queryScheduledMessagesRequest = body) }.mapDomain { it.toDomain() }
    }

    override fun updateScheduledMessage(id: String, message: Message?, scheduledAt: Date?): Call<ScheduledMessage> {
        val body = UpdateScheduledMessageRequest(
            scheduledAt = scheduledAt,
            message = message?.let { with(dtoMapping) { it.toMessageRequest() } },
        )
        return endpoint { updateScheduledMessage(id = id, updateScheduledMessageRequest = body) }
            .mapDomain { it.scheduledMessage.toDomain() }
    }

    override fun deleteScheduledMessage(id: String): Call<Unit> {
        return endpoint { deleteScheduledMessage(id) }.toUnitCall()
    }

    override fun sendScheduledMessageNow(id: String): Call<ScheduledMessage> {
        return endpoint { sendScheduledMessageNow(id) }.mapDomain { it.scheduledMessage.toDomain() }
    }

    override fun queryActiveLocations(): Call<List<Location>> =
        endpoint { getUserLiveLocations() }.mapDomain {
            it.activeLiveLocations.map {
                it.toDomain()
            }
        }

    override fun updateLiveLocation(location: Location): Call<Location> =
        endpoint {
            updateLiveLocation(
                UpdateLiveLocationRequest(
                    messageId = location.messageId,
                    latitude = location.latitude,
                    longitude = location.longitude,
                ),
            )
        }.mapDomain { response ->
            response.toDomain()
        }

    override fun stopLiveLocation(location: Location): Call<Location> =
        endpoint {
            updateLiveLocation(
                UpdateLiveLocationRequest(
                    messageId = location.messageId,
                    endAt = location.endAt,
                ),
            )
        }.mapDomain { response ->
            response.toDomain()
        }

    override fun warmUp() {
        syncApi.warmUp().enqueue()
    }

    private fun <T : Any> postponeCall(call: () -> Call<T>): Call<T> {
        return callPostponeHelper.postponeCall(call)
    }

    private fun <T : Any> endpoint(request: suspend ChatEndpoints.() -> T): Call<T> =
        endpointCall(parser, coroutineScope) { chatEndpoints.request() }

    private fun <T : Any, R : Any> Call<T>.mapDomain(transform: DomainMapping.(T) -> R): Call<R> =
        map { domainMapping.transform(it) }

    private fun upsertPushPreferences(request: UpsertPushPreferencesRequest) =
        endpoint { updatePushNotificationPreferences(upsertPushPreferencesRequest = request) }

    private fun Call<UpsertPushPreferencesResponse>.parseUserPushPreferencesResponse() = flatMapDomain {
        val currentUserId = currentUserIdProvider().orEmpty()
        val preference = it.userPreferences[currentUserId]
        if (preference != null) {
            val result = Result.Success(preference.toDomain())
            CoroutineCall(coroutineScope) { result }
        } else {
            // this should never happen as the server should always return the preference for the current user
            val error = Error.GenericError(
                "Push preferences response for user $currentUserId did not contain user preference",
            )
            ErrorCall(coroutineScope, error)
        }
    }

    private fun Call<UpsertPushPreferencesResponse>.parseChannelPushPreferencesResponse(
        cid: String,
    ) = flatMapDomain {
        val currentUserId = currentUserIdProvider().orEmpty()
        val preference = it.userChannelPreferences[currentUserId]?.get(cid)
        if (preference != null) {
            val result = Result.Success(preference.toDomain())
            CoroutineCall(coroutineScope) { result }
        } else {
            // this should never happen as the server should always return the preference for the current user and cid
            val error = Error.GenericError(
                "Push preferences response for user $currentUserId did not contain channel preference for $cid",
            )
            ErrorCall(coroutineScope, error)
        }
    }

    /**
     * The member is optional in the response schema, so a missing one is surfaced as a failure rather
     * than crashing the mapping.
     */
    private fun DomainMapping.toMemberCall(response: UpdateMemberPartialResponse): Call<Member> {
        val member = response.channelMember
        return if (member != null) {
            CoroutineCall(coroutineScope) { Result.Success(member.toDomain()) }
        } else {
            val error = Error.GenericError("The updated member is missing from the response")
            ErrorCall(coroutineScope, error)
        }
    }

    /**
     * The vote is optional in the response schema, so a missing one is surfaced as a failure rather
     * than crashing the mapping.
     */
    private fun DomainMapping.toVoteCall(response: PollVoteResponse): Call<Vote> {
        val vote = response.vote
        return if (vote != null) {
            CoroutineCall(coroutineScope) { Result.Success(vote.toDomain()) }
        } else {
            val error = Error.GenericError("The vote is missing from the response")
            ErrorCall(coroutineScope, error)
        }
    }

    /**
     * Reads a raw v2 body with [read] off the main thread the response callback runs on. A body [read] can't make sense
     * of, or returns null for, fails with [error].
     */
    private fun <R : Any> RetrofitCall<ResponseBody>.readOffMain(error: String, read: (ResponseBody) -> R?): Call<R> =
        flatMap { body ->
            CoroutineCall(coroutineScope) {
                withContext(DispatcherProvider.IO) {
                    runCatching { body.use(read) }.fold(
                        onSuccess = { value ->
                            value?.let { Result.Success(it) } ?: Result.Failure(Error.GenericError(error))
                        },
                        onFailure = { Result.Failure(Error.ThrowableError(error, it)) },
                    )
                }
            }
        }

    private fun <T : Any, R : Any> Call<T>.flatMapDomain(transform: DomainMapping.(T) -> Call<R>): Call<R> =
        flatMap { domainMapping.transform(it) }

    /** [mapDomain] for the endpoints still on v1. */
    private fun <T : Any, R : Any> RetrofitCall<T>.mapV1Domain(transform: DomainMapping.(T) -> R): Call<R> =
        map { v1DomainMapping.transform(it) }
}

internal fun QuerySorter<*>.toSortParams(): List<SortParamRequest> =
    toDto().map {
        SortParamRequest(
            field = it[QuerySorter.KEY_FIELD_NAME] as? String,
            direction = (it[QuerySorter.KEY_DIRECTION] as? Number)?.toInt(),
            // Built-in sorters don't emit a type; forward it when a custom sorter does.
            type = (it[QuerySorter.KEY_TYPE] as? String)?.let(SortParamType::fromString),
        )
    }

// A thread always has a parent message and a last message date, so a thread missing either cannot be mapped.
private const val MISSING_THREAD_FIELDS = "A thread in the response carried no parent message or last message date"
private const val MISSING_MESSAGE = "The response carried no message"
private const val UNREADABLE_SENT_EVENT = "The sent event's response couldn't be read"
private const val UNREADABLE_SYNC_EVENTS = "The synced events couldn't be read"

private const val MISSING_CHANNEL_IN_STATE = "A channel state in the response carried no channel"
