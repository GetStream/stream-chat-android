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

import io.getstream.chat.android.client.Mother
import io.getstream.chat.android.client.Mother.toChannelStateResponse
import io.getstream.chat.android.client.api.models.Pagination
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination
import io.getstream.chat.android.client.api.models.PredefinedFilter
import io.getstream.chat.android.client.api.models.QueryChannelRequest
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api2.endpoint.ChannelApi
import io.getstream.chat.android.client.api2.endpoint.FileDownloadApi
import io.getstream.chat.android.client.api2.endpoint.ModerationV1Api
import io.getstream.chat.android.client.api2.endpoint.SyncApi
import io.getstream.chat.android.client.api2.mapping.DomainMapping
import io.getstream.chat.android.client.api2.mapping.DtoMapping
import io.getstream.chat.android.client.api2.model.requests.BanUserRequest
import io.getstream.chat.android.client.api2.model.requests.FlagMessageRequest
import io.getstream.chat.android.client.api2.model.requests.FlagUserRequest
import io.getstream.chat.android.client.api2.model.requests.MuteUserRequest
import io.getstream.chat.android.client.api2.model.response.FlagResponse
import io.getstream.chat.android.client.api2.model.response.MuteUserResponse
import io.getstream.chat.android.client.call.RetrofitCall
import io.getstream.chat.android.client.events.AIIndicatorUpdatedEvent
import io.getstream.chat.android.client.events.TypingStartEvent
import io.getstream.chat.android.client.events.UnknownEvent
import io.getstream.chat.android.client.parser.toMap
import io.getstream.chat.android.client.parser2.ParserFactory
import io.getstream.chat.android.client.parser2.V2EventParser
import io.getstream.chat.android.client.parser2.toJson
import io.getstream.chat.android.client.scope.UserTestScope
import io.getstream.chat.android.client.uploader.FileTransformer
import io.getstream.chat.android.client.uploader.FileUploadContext
import io.getstream.chat.android.client.uploader.FileUploader
import io.getstream.chat.android.client.uploader.NoOpFileTransformer
import io.getstream.chat.android.client.utils.ProgressCallback
import io.getstream.chat.android.client.utils.RetroError
import io.getstream.chat.android.client.utils.RetroSuccess
import io.getstream.chat.android.client.utils.verifyNetworkError
import io.getstream.chat.android.client.utils.verifySuccess
import io.getstream.chat.android.models.Answer
import io.getstream.chat.android.models.BannedUsersSort
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChatPreferenceToggle
import io.getstream.chat.android.models.ChatPreferences
import io.getstream.chat.android.models.DeviceIdType
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.DraftsSort
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.GroupedChannelsGroupQuery
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.MemberData
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageReminder
import io.getstream.chat.android.models.NoOpChannelTransformer
import io.getstream.chat.android.models.NoOpMessageTransformer
import io.getstream.chat.android.models.NoOpUserTransformer
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.PollOption
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.PushProvider
import io.getstream.chat.android.models.PushSchedule
import io.getstream.chat.android.models.QuietHoursDay
import io.getstream.chat.android.models.QuietHoursRule
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.RoleType
import io.getstream.chat.android.models.ScheduledMessageQueryStatus
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.SearchAllResult
import io.getstream.chat.android.models.SearchAllSection
import io.getstream.chat.android.models.SearchAllSectionError
import io.getstream.chat.android.models.UnreadCounts
import io.getstream.chat.android.models.UploadedFile
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.models.VotingVisibility
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.models.querysort.QuerySortByField.Companion.ascByName
import io.getstream.chat.android.models.querysort.QuerySortByField.Companion.descByName
import io.getstream.chat.android.network.apis.ChatEndpoints
import io.getstream.chat.android.network.infrastructure.ExactDate
import io.getstream.chat.android.network.infrastructure.JsonQuery
import io.getstream.chat.android.network.infrastructure.Serializer
import io.getstream.chat.android.network.models.AddUserGroupMembersRequest
import io.getstream.chat.android.network.models.BlockUsersRequest
import io.getstream.chat.android.network.models.CastPollVoteRequest
import io.getstream.chat.android.network.models.ChannelGetOrCreateRequest
import io.getstream.chat.android.network.models.ChannelInput
import io.getstream.chat.android.network.models.ChannelMemberRequest
import io.getstream.chat.android.network.models.ChannelPushPreferencesResponse
import io.getstream.chat.android.network.models.ChannelStateResponseFields
import io.getstream.chat.android.network.models.ChatPreferencesInput
import io.getstream.chat.android.network.models.ChatPreferencesResponse
import io.getstream.chat.android.network.models.CreateDeviceRequest
import io.getstream.chat.android.network.models.CreateDraftRequest
import io.getstream.chat.android.network.models.CreateDraftResponse
import io.getstream.chat.android.network.models.CreateGuestRequest
import io.getstream.chat.android.network.models.CreateGuestResponse
import io.getstream.chat.android.network.models.CreateMessageMarkRequest
import io.getstream.chat.android.network.models.CreatePollOptionRequest
import io.getstream.chat.android.network.models.CreatePollRequest
import io.getstream.chat.android.network.models.CreateReminderRequest
import io.getstream.chat.android.network.models.CreateUserGroupRequest
import io.getstream.chat.android.network.models.DeleteScheduledMessageResponse
import io.getstream.chat.android.network.models.DeliveredMessagePayload
import io.getstream.chat.android.network.models.EventRequest
import io.getstream.chat.android.network.models.GetPinnedMessagesResponse
import io.getstream.chat.android.network.models.GroupedChannelsBucket
import io.getstream.chat.android.network.models.GroupedChannelsGroupRequest
import io.getstream.chat.android.network.models.GroupedQueryChannelsRequest
import io.getstream.chat.android.network.models.GroupedQueryChannelsResponse
import io.getstream.chat.android.network.models.HideChannelRequest
import io.getstream.chat.android.network.models.MarkChannelsReadRequest
import io.getstream.chat.android.network.models.MarkDeliveredRequest
import io.getstream.chat.android.network.models.MarkReadRequest
import io.getstream.chat.android.network.models.MarkUnreadRequest
import io.getstream.chat.android.network.models.MessageActionRequest
import io.getstream.chat.android.network.models.MessagePaginationParams
import io.getstream.chat.android.network.models.MessageRequest
import io.getstream.chat.android.network.models.MuteChannelRequest
import io.getstream.chat.android.network.models.PaginationParams
import io.getstream.chat.android.network.models.ParsedPredefinedFilterResponse
import io.getstream.chat.android.network.models.PollOptionInput
import io.getstream.chat.android.network.models.PollOptionRequest
import io.getstream.chat.android.network.models.PushPreferenceInput
import io.getstream.chat.android.network.models.PushPreferencesResponse
import io.getstream.chat.android.network.models.PushProviderName
import io.getstream.chat.android.network.models.PushScheduleInput
import io.getstream.chat.android.network.models.PushScheduleResponse
import io.getstream.chat.android.network.models.QueryBannedUsersPayload
import io.getstream.chat.android.network.models.QueryChannelsResponse
import io.getstream.chat.android.network.models.QueryDraftsRequest
import io.getstream.chat.android.network.models.QueryMembersPayload
import io.getstream.chat.android.network.models.QueryMessageMarksFilter
import io.getstream.chat.android.network.models.QueryMessageMarksRequest
import io.getstream.chat.android.network.models.QueryMessageMarksResponse
import io.getstream.chat.android.network.models.QueryPollVotesRequest
import io.getstream.chat.android.network.models.QueryPollsRequest
import io.getstream.chat.android.network.models.QueryReactionsRequest
import io.getstream.chat.android.network.models.QueryRemindersRequest
import io.getstream.chat.android.network.models.QueryScheduledMessagesRequest
import io.getstream.chat.android.network.models.QueryScheduledMessagesResponse
import io.getstream.chat.android.network.models.QueryUsersResponse
import io.getstream.chat.android.network.models.QuietHoursRuleInput
import io.getstream.chat.android.network.models.QuietHoursRuleResponse
import io.getstream.chat.android.network.models.RemoveUserGroupMembersRequest
import io.getstream.chat.android.network.models.Response
import io.getstream.chat.android.network.models.ScheduledMessageResponse
import io.getstream.chat.android.network.models.ScheduledMessagesFilter
import io.getstream.chat.android.network.models.SendEventRequest
import io.getstream.chat.android.network.models.SendMessageRequest
import io.getstream.chat.android.network.models.SendMessageResponse
import io.getstream.chat.android.network.models.SendScheduledMessageNowResponse
import io.getstream.chat.android.network.models.SharedLocationResponse
import io.getstream.chat.android.network.models.SharedLocationResponseData
import io.getstream.chat.android.network.models.SortParamRequest
import io.getstream.chat.android.network.models.SyncRequest
import io.getstream.chat.android.network.models.TranslateMessageRequest
import io.getstream.chat.android.network.models.TruncateChannelRequest
import io.getstream.chat.android.network.models.TruncateChannelResponse
import io.getstream.chat.android.network.models.UnblockUsersRequest
import io.getstream.chat.android.network.models.UnmuteChannelRequest
import io.getstream.chat.android.network.models.UpdateChannelPartialRequest
import io.getstream.chat.android.network.models.UpdateChannelPartialResponse
import io.getstream.chat.android.network.models.UpdateChannelRequest
import io.getstream.chat.android.network.models.UpdateChannelResponse
import io.getstream.chat.android.network.models.UpdateLiveLocationRequest
import io.getstream.chat.android.network.models.UpdateMemberPartialRequest
import io.getstream.chat.android.network.models.UpdateMemberPartialResponse
import io.getstream.chat.android.network.models.UpdateMessagePartialRequest
import io.getstream.chat.android.network.models.UpdateMessageRequest
import io.getstream.chat.android.network.models.UpdateMessageResponse
import io.getstream.chat.android.network.models.UpdatePollOptionRequest
import io.getstream.chat.android.network.models.UpdatePollPartialRequest
import io.getstream.chat.android.network.models.UpdateReminderRequest
import io.getstream.chat.android.network.models.UpdateScheduledMessageRequest
import io.getstream.chat.android.network.models.UpdateScheduledMessageResponse
import io.getstream.chat.android.network.models.UpdateThreadPartialRequest
import io.getstream.chat.android.network.models.UpdateUserGroupRequest
import io.getstream.chat.android.network.models.UpdateUserPartialRequest
import io.getstream.chat.android.network.models.UpdateUsersPartialRequest
import io.getstream.chat.android.network.models.UpdateUsersRequest
import io.getstream.chat.android.network.models.UpsertPushPreferencesRequest
import io.getstream.chat.android.network.models.UpsertPushPreferencesResponse
import io.getstream.chat.android.network.models.UserRequest
import io.getstream.chat.android.network.models.VoteData
import io.getstream.chat.android.network.models.WrappedUnreadCountsResponse
import io.getstream.chat.android.positiveRandomInt
import io.getstream.chat.android.randomBoolean
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomChatNetworkError
import io.getstream.chat.android.randomDate
import io.getstream.chat.android.randomDevice
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomExtraData
import io.getstream.chat.android.randomFile
import io.getstream.chat.android.randomInt
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMemberData
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomMessageCollection
import io.getstream.chat.android.randomMessageList
import io.getstream.chat.android.randomPollConfig
import io.getstream.chat.android.randomPollOption
import io.getstream.chat.android.randomReaction
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUploadedFile
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.amshove.kluent.`should be equal to`
import org.amshove.kluent.`should be instance of`
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeNull
import org.amshove.kluent.shouldNotBeNull
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.check
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever
import org.mockito.kotlin.wheneverBlocking
import org.mockito.stubbing.OngoingStubbing
import java.util.Date
import kotlin.reflect.KClass
import io.getstream.chat.android.network.models.ScheduledMessageQueryStatus as ScheduledMessageQueryStatusDto
import io.getstream.chat.android.network.models.SearchAllChannelsSection as SearchAllChannelsSectionDto
import io.getstream.chat.android.network.models.SearchAllMessagesSection as SearchAllMessagesSectionDto
import io.getstream.chat.android.network.models.SearchAllRequest as SearchAllRequestDto
import io.getstream.chat.android.network.models.SearchAllResponse as SearchAllResponseDto
import io.getstream.chat.android.network.models.SearchAllSectionError as SearchAllSectionErrorDto
import io.getstream.chat.android.network.models.SearchAllUsersSection as SearchAllUsersSectionDto
import io.getstream.chat.android.network.models.SearchAllWarning as SearchAllWarningDto
import io.getstream.chat.android.network.models.SearchResult as SearchResultDto
import io.getstream.chat.android.network.models.UpdatePollRequest as UpdatePollRequestDto
import io.getstream.chat.android.network.models.VotingVisibility as VotingVisibilityDto

@Suppress("LargeClass")
internal class MoshiChatApiTest {

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#appSettingsInput")
    fun testAppSettings(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getApp() }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.appSettings().await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getApp() }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendMessageInput")
    fun testSendMessage(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.sendMessage(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.sendMessage(randomString(), randomString(), randomMessage()).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { sendMessage(any(), any(), any()) }
    }

    @Test
    fun `scheduleMessage sends the date and maps a message sent right away to the channel`() = runTest {
        // given
        val api = mock<ChatEndpoints>()
        val response = SendMessageResponse(duration = "1ms", message = Mother.randomMessageResponse(cid = ""))
        wheneverBlocking { api.sendMessage(any(), any(), any()) }.thenRespond(response)
        val sut = Fixture().withChatEndpoints(api).get()
        val scheduledAt = randomDate()
        // when
        val result = sut.scheduleMessage("messaging", "123", randomMessage(), scheduledAt).await()
        // then
        val value = result.getOrThrow()
        value.message.cid shouldBeEqualTo "messaging:123"
        value.scheduledMessage.shouldBeNull()
        verifyBlocking(api) { sendMessage(eq("messaging"), eq("123"), argThat { this.scheduledAt == scheduledAt }) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#createDraftMessageInput")
    fun testCreateDraftMessage(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createDraft(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.createDraftMessage(randomString(), randomString(), randomDraftMessage()).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { createDraft(any(), any(), any()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteDraftMessageInput")
    fun testDeleteDraftMessage(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteDraft(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        val channelType = randomString()
        val channelId = randomString()
        val draft = randomDraftMessage(parentId = randomString())
        // when
        val result = sut.deleteDraftMessage(channelType, channelId, draft).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deleteDraft(channelType, channelId, draft.parentId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryDraftMessageInput")
    fun testQueryDrafts(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryDrafts(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val filter = Filters.neutral()
        val limit = positiveRandomInt()
        val next = randomString()
        val sort = QuerySortByField.descByName<DraftsSort>("created_at")
        val result = sut.queryDrafts(filter, limit, next, sort).await()
        // then
        val expectedBody = QueryDraftsRequest(
            filter = filter.toMap(),
            limit = limit,
            next = next,
            sort = listOf(SortParamRequest(field = "created_at", direction = -1)),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryDrafts(expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updateMessageInput")
    fun testUpdateMessage(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateMessage(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val message = randomMessage()
        val result = sut.updateMessage(message).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateMessage(eq(message.id), any()) }
    }

    @Test
    fun `An edit without collection references sends an empty list, which removes them on the server`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateMessage(any(), any()) }
            .thenRespond(UpdateMessageResponse(duration = "1ms", message = Mother.randomMessageResponse()))
        val sut = Fixture().withChatEndpoints(api).get()

        sut.updateMessage(randomMessage(collectionRefs = emptyList())).await()

        val request = argumentCaptor<UpdateMessageRequest>()
        verifyBlocking(api) { updateMessage(any(), request.capture()) }
        toJson(request.firstValue).contains("\"collection_refs\":[]") shouldBeEqualTo true
    }

    @Test
    fun `An edit sends the collection references without their resolved data`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateMessage(any(), any()) }
            .thenRespond(UpdateMessageResponse(duration = "1ms", message = Mother.randomMessageResponse()))
        val sut = Fixture().withChatEndpoints(api).get()
        val message = randomMessage(
            collectionRefs = listOf("movies:dune"),
            collections = mapOf("movies:dune" to randomMessageCollection(extraData = mapOf("title" to "Dune"))),
        )

        sut.updateMessage(message).await()

        val request = argumentCaptor<UpdateMessageRequest>()
        verifyBlocking(api) { updateMessage(any(), request.capture()) }
        request.firstValue.message.collectionRefs shouldBeEqualTo listOf("movies:dune")
        toJson(request.firstValue).contains("Dune") shouldBeEqualTo false
    }

    @Test
    fun `A new message without collection references leaves them out`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.sendMessage(any(), any(), any()) }
            .thenRespond(SendMessageResponse(duration = "1ms", message = Mother.randomMessageResponse()))
        val sut = Fixture().withChatEndpoints(api).get()

        sut.sendMessage("messaging", "123", randomMessage(collectionRefs = emptyList())).await()

        val request = argumentCaptor<SendMessageRequest>()
        verifyBlocking(api) { sendMessage(any(), any(), request.capture()) }
        toJson(request.firstValue).contains("collection_refs") shouldBeEqualTo false
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#partialUpdateMessageInput")
    fun testPartialUpdateMessage(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateMessagePartial(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val set = emptyMap<String, Any>()
        val unset = emptyList<String>()
        val skipEnrichUrl = randomBoolean()
        val result = sut.partialUpdateMessage(messageId, set, unset, skipEnrichUrl).await()
        // then
        val expectedRequest = UpdateMessagePartialRequest(
            set = set,
            unset = unset,
            skipEnrichUrl = skipEnrichUrl,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateMessagePartial(messageId, expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getMessageInput")
    fun testGetMessage(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getMessage(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val result = sut.getMessage(messageId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getMessage(messageId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getPendingMessageInput")
    fun testGetPendingMessage(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getMessage(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val result = sut.getPendingMessage(messageId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getMessage(messageId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteMessageInput")
    fun testDeleteMessage(
        hard: Boolean,
        deleteForMe: Boolean,
        outcome: Any,
        expected: KClass<*>,
    ) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteMessage(id = any(), hard = anyOrNull(), deleteForMe = anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val result = sut.deleteMessage(messageId, hard, deleteForMe).await()
        // then
        val expectedHard = if (hard) true else null
        val expectedDeleteForMe = if (deleteForMe) true else null
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deleteMessage(messageId, expectedHard, expectedDeleteForMe) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getReactionsInput")
    fun testGetReactions(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getReactions(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val offset = randomInt()
        val limit = randomInt()
        val result = sut.getReactions(messageId, offset, limit).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getReactions(id = messageId, limit = limit, offset = offset) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryReactionsInput")
    fun testQueryReactions(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryReactions(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val filter = Filters.neutral()
        val limit = randomInt()
        val next = randomString()
        val sort = QuerySortByField<Reaction>()
        val result = sut.queryReactions(messageId, filter, limit, next, sort).await()
        // then
        val expectedRequest = QueryReactionsRequest(
            filter = filter.toMap(),
            limit = limit,
            next = next,
            sort = sort.toSortParams(),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryReactions(messageId, expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendMessageMarkInput")
    fun testSendMessageMark(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createMessageMark(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val result = sut.sendMessageMark(messageId, MessageMark.TYPE_PLAYED).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            createMessageMark(messageId, CreateMessageMarkRequest(type = MessageMark.TYPE_PLAYED))
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryMessageMarksInput")
    fun testQueryMessageMarks(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryMessageMarks(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val limit = randomInt()
        val next = randomString()
        val result = sut.queryMessageMarks(messageId, MessageMark.TYPE_PLAYED, limit, next).await()
        // then
        val expectedRequest = QueryMessageMarksRequest(
            limit = limit,
            next = next,
            filter = QueryMessageMarksFilter(type = MessageMark.TYPE_PLAYED),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryMessageMarks(messageId, expectedRequest) }
    }

    @Test
    fun `queryMessageMarks without a type sends no filter`() = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryMessageMarks(any(), any()) }.thenRespond(QueryMessageMarksResponse(duration = "1ms"))
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        sut.queryMessageMarks(messageId, type = null, limit = null, next = null).await()
        // then
        verifyBlocking(api, times(1)) { queryMessageMarks(messageId, QueryMessageMarksRequest()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendReactionInput")
    fun testSendReaction(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.sendReaction(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val reaction = randomReaction()
        val enforceUnique = randomBoolean()
        val skipPush = randomBoolean()
        val result = sut.sendReaction(reaction, enforceUnique, skipPush).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { sendReaction(eq(reaction.messageId), any()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteReactionInput")
    fun testDeleteReaction(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteReaction(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val reactionType = randomString()
        val result = sut.deleteReaction(messageId, reactionType).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deleteReaction(messageId, reactionType) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#addDeviceInput")
    fun testAddDevice(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createDevice(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val device = randomDevice()
        val result = sut.addDevice(device).await()
        // then
        val expectedRequest = CreateDeviceRequest(
            id = device.token,
            pushProvider = PushProviderName.fromString(device.pushProvider.key),
            pushProviderName = device.providerName,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { createDevice(expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#addDeviceInput")
    fun testAddFidDevice(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createDevice(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val device = randomDevice(pushProvider = PushProvider.FIREBASE, idType = DeviceIdType.FID)
        val result = sut.addDevice(device).await()
        // then
        val expectedRequest = CreateDeviceRequest(
            id = device.token,
            pushProvider = PushProviderName.fromString(device.pushProvider.key),
            pushProviderName = device.providerName,
            idType = CreateDeviceRequest.IdType.Fid,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { createDevice(expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteDeviceInput")
    fun testDeleteDevice(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteDevice(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val id = randomString()
        val result = sut.deleteDevice(id).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deleteDevice(id) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getDevicesInput")
    fun testGetDevices(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.listDevices() }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.getDevices().await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { listDevices() }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#muteCurrentUserInput")
    fun testMuteCurrentUser(call: RetrofitCall<MuteUserResponse>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.muteUser(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.muteCurrentUser().await()
        // then
        val expectedRequest = MuteUserRequest(
            target_id = userId,
            user_id = userId,
            timeout = null,
        )
        result `should be instance of` expected
        verify(api, times(1)).muteUser(expectedRequest)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#muteUserInput")
    fun testMuteUser(call: RetrofitCall<MuteUserResponse>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.muteUser(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val targetId = randomString()
        val timeout = randomInt()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.muteUser(targetId, timeout).await()
        // then
        val expectedRequest = MuteUserRequest(
            target_id = targetId,
            user_id = userId,
            timeout = timeout,
        )
        result `should be instance of` expected
        verify(api, times(1)).muteUser(expectedRequest)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#unmuteCurrentUserInput")
    fun testUnmuteCurrentUser(call: RetrofitCall<Response>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.unmuteUser(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.unmuteCurrentUser().await()
        // then
        val expectedRequest = MuteUserRequest(
            target_id = userId,
            user_id = userId,
            timeout = null,
        )
        result `should be instance of` expected
        verify(api, times(1)).unmuteUser(expectedRequest)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#unmuteUserInput")
    fun testUnmuteUser(call: RetrofitCall<Response>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.unmuteUser(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val targetId = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.unmuteUser(targetId).await()
        // then
        val expectedRequest = MuteUserRequest(
            target_id = targetId,
            user_id = userId,
            timeout = null,
        )
        result `should be instance of` expected
        verify(api, times(1)).unmuteUser(expectedRequest)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#muteChannelInput")
    fun testMuteChannel(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.muteChannel(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val expiration = positiveRandomInt()
        val result = sut.muteChannel(channelType, channelId, expiration).await()
        // then
        val expectedRequest = MuteChannelRequest(
            channelCids = listOf("$channelType:$channelId"),
            expiration = expiration,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { muteChannel(expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#unmuteChannelInput")
    fun testUnmuteChannel(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.unmuteChannel(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val result = sut.unmuteChannel(channelType, channelId).await()
        // then
        val expectedRequest = UnmuteChannelRequest(channelCids = listOf("$channelType:$channelId"))
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { unmuteChannel(expectedRequest) }
    }

    @Test
    fun testSendFileWithoutTransform() = runTest {
        // given
        val fileUploader = mock<FileUploader>()
        whenever(fileUploader.sendFile(any(), any(), anyOrNull())).doReturn(Result.Success(UploadedFile(randomString())))
        val fileTransformer = spy<NoOpFileTransformer>()
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()
        val file = randomFile()
        // when
        sut.sendFile(randomString(), randomString(), file, messageId = null, transform = false).await()
        // then
        verify(fileUploader, times(1)).sendFile(any(), eq(file), isNull())
        verify(fileTransformer, never()).transform(any())
    }

    @Test
    fun testSendImageWithoutTransform() = runTest {
        // given
        val fileUploader = mock<FileUploader>()
        whenever(fileUploader.sendImage(any(), any(), anyOrNull())).doReturn(Result.Success(UploadedFile(randomString())))
        val fileTransformer = spy<NoOpFileTransformer>()
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()
        val file = randomFile()
        // when
        sut.sendImage(randomString(), randomString(), file, messageId = null, transform = false).await()
        // then
        verify(fileUploader, times(1)).sendImage(any(), eq(file), isNull())
        verify(fileTransformer, never()).transform(any())
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendFileInput")
    fun testSendFileWithCallback(fileUploaderResult: Result<UploadedFile>, expected: KClass<*>) = runTest {
        // given
        val fileUploader = mock<FileUploader>()
        whenever(fileUploader.sendFile(any(), any(), anyOrNull())).doReturn(fileUploaderResult)
        val fileTransformer = spy<NoOpFileTransformer>()
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val file = randomFile()
        val callback = mock<ProgressCallback>()
        val messageId = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.sendFile(channelType, channelId, file, messageId, callback).await()
        // then
        result `should be instance of` expected
        val contextCaptor = argumentCaptor<FileUploadContext>()
        verify(fileUploader, times(1)).sendFile(contextCaptor.capture(), eq(file), eq(callback))
        val uploadContext = contextCaptor.firstValue
        uploadContext.channelType `should be equal to` channelType
        uploadContext.channelId `should be equal to` channelId
        uploadContext.userId `should be equal to` userId
        uploadContext.messageId `should be equal to` messageId
        verify(fileUploader, never()).sendFile(any(), any(), any(), any())
        verify(fileUploader, never()).sendFile(any(), any(), any(), any(), any())
        verify(fileTransformer, times(1)).transform(file)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendFileInput")
    fun testSendFileWithoutCallback(fileUploaderResult: Result<UploadedFile>, expected: KClass<*>) = runTest {
        // given
        val fileUploader = mock<FileUploader>()
        whenever(fileUploader.sendFile(any(), any(), anyOrNull())).doReturn(fileUploaderResult)
        val fileTransformer = spy<NoOpFileTransformer>()
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val file = randomFile()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.sendFile(channelType, channelId, file, messageId = null).await()
        // then
        result `should be instance of` expected
        val contextCaptor = argumentCaptor<FileUploadContext>()
        verify(fileUploader, times(1)).sendFile(contextCaptor.capture(), eq(file), isNull())
        val uploadContext = contextCaptor.firstValue
        uploadContext.channelType `should be equal to` channelType
        uploadContext.channelId `should be equal to` channelId
        uploadContext.userId `should be equal to` userId
        uploadContext.messageId.shouldBeNull()
        verify(fileUploader, never()).sendFile(any(), any(), any(), any())
        verify(fileUploader, never()).sendFile(any(), any(), any(), any(), any())
        verify(fileTransformer, times(1)).transform(file)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendImageInput")
    fun testSendImageWithCallback(fileUploaderResult: Result<UploadedFile>, expected: KClass<*>) = runTest {
        // given
        val fileUploader = mock<FileUploader>()
        whenever(fileUploader.sendImage(any(), any(), anyOrNull())).doReturn(fileUploaderResult)
        val fileTransformer = spy<NoOpFileTransformer>()
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val file = randomFile()
        val callback = mock<ProgressCallback>()
        val messageId = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.sendImage(channelType, channelId, file, messageId, callback).await()
        // then
        result `should be instance of` expected
        val contextCaptor = argumentCaptor<FileUploadContext>()
        verify(fileUploader, times(1)).sendImage(contextCaptor.capture(), eq(file), eq(callback))
        val uploadContext = contextCaptor.firstValue
        uploadContext.channelType `should be equal to` channelType
        uploadContext.channelId `should be equal to` channelId
        uploadContext.userId `should be equal to` userId
        uploadContext.messageId `should be equal to` messageId
        verify(fileUploader, never()).sendImage(any(), any(), any(), any())
        verify(fileUploader, never()).sendImage(any(), any(), any(), any(), any())
        verify(fileTransformer, times(1)).transform(file)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendImageInput")
    fun testSendImageWithoutCallback(fileUploaderResult: Result<UploadedFile>, expected: KClass<*>) = runTest {
        // given
        val fileUploader = mock<FileUploader>()
        whenever(fileUploader.sendImage(any(), any(), anyOrNull())).doReturn(fileUploaderResult)
        val fileTransformer = spy<NoOpFileTransformer>()
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val file = randomFile()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.sendImage(channelType, channelId, file, messageId = null).await()
        // then
        result `should be instance of` expected
        val contextCaptor = argumentCaptor<FileUploadContext>()
        verify(fileUploader, times(1)).sendImage(contextCaptor.capture(), eq(file), isNull())
        val uploadContext = contextCaptor.firstValue
        uploadContext.channelType `should be equal to` channelType
        uploadContext.channelId `should be equal to` channelId
        uploadContext.userId `should be equal to` userId
        uploadContext.messageId.shouldBeNull()
        verify(fileUploader, never()).sendImage(any(), any(), any(), any())
        verify(fileUploader, never()).sendImage(any(), any(), any(), any(), any())
        verify(fileTransformer, times(1)).transform(file)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteFileInput")
    fun testDeleteFile(fileUploaderResult: Result<Unit>, expected: KClass<*>) = runTest {
        // given
        val fileUploader = mock<FileUploader>()
        whenever(fileUploader.deleteFile(any(), any(), any(), any())).doReturn(fileUploaderResult)
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val url = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.deleteFile(channelType, channelId, url).await()
        // then
        result `should be instance of` expected
        verify(fileUploader, times(1)).deleteFile(channelType, channelId, userId, url)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteImageInput")
    fun testDeleteImage(fileUploaderResult: Result<Unit>, expected: KClass<*>) = runTest {
        // given
        val fileUploader = mock<FileUploader>()
        whenever(fileUploader.deleteImage(any(), any(), any(), any())).doReturn(fileUploaderResult)
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val url = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.deleteImage(channelType, channelId, url).await()
        // then
        result `should be instance of` expected
        verify(fileUploader, times(1)).deleteImage(channelType, channelId, userId, url)
    }

    @Test
    fun testUploadStandaloneFileSuccessWithProgress() = runTest {
        val file = randomFile()
        val progressCallback = mock<ProgressCallback>()
        val uploadedFile = randomUploadedFile()
        val fileUploader = mock<FileUploader> {
            on { uploadFile(file, progressCallback) } doReturn Result.Success(uploadedFile)
        }
        val fileTransformer = mock<FileTransformer> {
            on { transform(file) } doReturn file
        }
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()

        val result = sut.uploadFile(file, progressCallback).await()

        verifySuccess(result, equalsTo = uploadedFile)
        verify(progressCallback).onSuccess(uploadedFile.file)
    }

    @Test
    fun testUploadStandaloneFileErrorWithProgress() = runTest {
        val file = randomFile()
        val progressCallback = mock<ProgressCallback>()
        val error = randomChatNetworkError()
        val fileUploader = mock<FileUploader> {
            on { uploadFile(file, progressCallback) } doReturn Result.Failure(error)
        }
        val fileTransformer = mock<FileTransformer> {
            on { transform(file) } doReturn file
        }
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()

        val result = sut.uploadFile(file, progressCallback).await()

        verifyNetworkError(result, statusCode = error.statusCode)
        verify(progressCallback).onError(error)
    }

    @Test
    fun testUploadStandaloneFileSuccessWithoutProgress() = runTest {
        val file = randomFile()
        val uploadedFile = randomUploadedFile()
        val fileUploader = mock<FileUploader> {
            on { uploadFile(file, progressCallback = null) } doReturn Result.Success(uploadedFile)
        }
        val fileTransformer = mock<FileTransformer> {
            on { transform(file) } doReturn file
        }
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()

        val result = sut.uploadFile(file, progressCallback = null).await()

        verifySuccess(result, equalsTo = uploadedFile)
    }

    @Test
    fun testDeleteStandaloneFile() = runTest {
        val url = randomString()
        val fileUploader = mock<FileUploader> {
            on { deleteFile(url) } doReturn Result.Success(Unit)
        }
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .get()

        val result = sut.deleteFile(url).await()

        verifySuccess(result, equalsTo = Unit)
    }

    @Test
    fun testUploadStandaloneImageSuccessWithProgress() = runTest {
        val file = randomFile()
        val progressCallback = mock<ProgressCallback>()
        val uploadedFile = randomUploadedFile()
        val fileUploader = mock<FileUploader> {
            on { uploadImage(file, progressCallback) } doReturn Result.Success(uploadedFile)
        }
        val fileTransformer = mock<FileTransformer> {
            on { transform(file) } doReturn file
        }
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()

        val result = sut.uploadImage(file, progressCallback).await()

        verifySuccess(result, equalsTo = uploadedFile)
        verify(progressCallback).onSuccess(uploadedFile.file)
    }

    @Test
    fun testUploadStandaloneImageErrorWithProgress() = runTest {
        val file = randomFile()
        val progressCallback = mock<ProgressCallback>()
        val error = randomChatNetworkError()
        val fileUploader = mock<FileUploader> {
            on { uploadImage(file, progressCallback) } doReturn Result.Failure(error)
        }
        val fileTransformer = mock<FileTransformer> {
            on { transform(file) } doReturn file
        }
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()

        val result = sut.uploadImage(file, progressCallback).await()

        verifyNetworkError(result, statusCode = error.statusCode)
        verify(progressCallback).onError(error)
    }

    @Test
    fun testUploadStandaloneImageSuccessWithoutProgress() = runTest {
        val file = randomFile()
        val uploadedFile = randomUploadedFile()
        val fileUploader = mock<FileUploader> {
            on { uploadImage(file, progressCallback = null) } doReturn Result.Success(uploadedFile)
        }
        val fileTransformer = mock<FileTransformer> {
            on { transform(file) } doReturn file
        }
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .withFileTransformer(fileTransformer)
            .get()

        val result = sut.uploadImage(file, progressCallback = null).await()

        verifySuccess(result, equalsTo = uploadedFile)
    }

    @Test
    fun testDeleteStandaloneImage() = runTest {
        val url = randomString()
        val fileUploader = mock<FileUploader> {
            on { deleteImage(url) } doReturn Result.Success(Unit)
        }
        val sut = Fixture()
            .withFileUploader(fileUploader)
            .get()

        val result = sut.deleteImage(url).await()

        verifySuccess(result, equalsTo = Unit)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#flagUserInput")
    fun testFlagUser(call: RetrofitCall<FlagResponse>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.flag(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val userId = randomString()
        val reason = randomString()
        val customData = emptyMap<String, String>()
        val result = sut.flagUser(userId, reason, customData).await()
        // then
        val expectedRequest = FlagUserRequest(
            targetUserId = userId,
            reason = reason,
            custom = customData,
        )
        result `should be instance of` expected
        verify(api, times(1)).flag(expectedRequest)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#flagMessageInput")
    fun testFlagMessage(call: RetrofitCall<FlagResponse>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.flag(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val messageId = randomString()
        val reason = randomString()
        val customData = emptyMap<String, String>()
        val result = sut.flagMessage(messageId, reason, customData).await()
        // then
        val expectedRequest = FlagMessageRequest(
            targetMessageId = messageId,
            reason = reason,
            custom = customData,
        )
        result `should be instance of` expected
        verify(api, times(1)).flag(expectedRequest)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#unflagUserInput")
    fun testUnflagUser(call: RetrofitCall<FlagResponse>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.unflag(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val userId = randomString()
        val result = sut.unflagUser(userId).await()
        // then
        val expectedBody = mapOf("target_user_id" to userId)
        result `should be instance of` expected
        verify(api, times(1)).unflag(expectedBody)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#unflagMessageInput")
    fun testUnflagMessage(call: RetrofitCall<FlagResponse>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.unflag(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val messageId = randomString()
        val result = sut.unflagMessage(messageId).await()
        // then
        val expectedBody = mapOf("target_message_id" to messageId)
        result `should be instance of` expected
        verify(api, times(1)).unflag(expectedBody)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#banUserInput")
    fun testBanUser(call: RetrofitCall<Response>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.banUser(any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val targetId = randomString()
        val timeout = randomInt()
        val reason = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val shadow = randomBoolean()
        val result = sut.banUser(targetId, timeout, reason, channelType, channelId, shadow).await()
        // then
        val expectedBody = BanUserRequest(
            target_user_id = targetId,
            timeout = timeout,
            reason = reason,
            type = channelType,
            id = channelId,
            shadow = shadow,
        )
        result `should be instance of` expected
        verify(api, times(1)).banUser(expectedBody)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#unbanUserInput")
    fun testUnbanUser(call: RetrofitCall<Response>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ModerationV1Api>()
        whenever(api.unbanUser(any(), any(), any(), any())).doReturn(call)
        val sut = Fixture()
            .withModerationV1Api(api)
            .get()
        // when
        val targetId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val shadow = randomBoolean()
        val result = sut.unbanUser(targetId, channelType, channelId, shadow).await()
        // then
        result `should be instance of` expected
        verify(api, times(1)).unbanUser(targetId, channelType, channelId, shadow)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryBannedUsersInput")
    fun testQueryBannedUsers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryBannedUsers(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val filter = Filters.neutral()
        val sort = QuerySortByField.ascByName<BannedUsersSort>("created_at")
        val offset = randomInt()
        val limit = randomInt()
        val createdAtAfter = randomDate()
        val createdAtAfterOrEqual = randomDate()
        val createdAtBefore = randomDate()
        val createdAtBeforeOrEqual = randomDate()
        val result = sut.queryBannedUsers(
            filter = filter,
            sort = sort,
            offset = offset,
            limit = limit,
            createdAtAfter = createdAtAfter,
            createdAtAfterOrEqual = createdAtAfterOrEqual,
            createdAtBefore = createdAtBefore,
            createdAtBeforeOrEqual = createdAtBeforeOrEqual,
        ).await()
        // then
        val expectedPayload = QueryBannedUsersPayload(
            filterConditions = filter.toMap(),
            sort = listOf(SortParamRequest(field = "created_at", direction = 1)),
            offset = offset,
            limit = limit,
            createdAtAfter = createdAtAfter,
            createdAtAfterOrEqual = createdAtAfterOrEqual,
            createdAtBefore = createdAtBefore,
            createdAtBeforeOrEqual = createdAtBeforeOrEqual,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryBannedUsers(JsonQuery(expectedPayload)) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#enableSlowModeInput")
    fun testEnableSlowMode(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannelPartial(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val cooldown = randomInt()
        val result = sut.enableSlowMode(channelType, channelId, cooldown).await()
        // then
        val expectedBody = UpdateChannelPartialRequest(set = mapOf("cooldown" to cooldown))
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateChannelPartial(channelType, channelId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#disableSlowModeInput")
    fun testDisableSlowMode(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannelPartial(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val result = sut.disableSlowMode(channelType, channelId).await()
        // then
        val expectedBody = UpdateChannelPartialRequest(set = mapOf("cooldown" to 0))
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateChannelPartial(channelType, channelId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#stopWatchingInput")
    fun testStopWatching(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.stopWatchingChannel(any(), any(), anyOrNull(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.stopWatching(channelType, channelId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { stopWatchingChannel(channelType, channelId, connectionId, emptyMap()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getPinnedMessagesInput")
    fun testGetPinnedMessages(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking {
            api.getPinnedMessages(
                any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(),
                anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(),
            )
        }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val limit = randomInt()
        val sort = QuerySortByField.ascByName<Message>("created_at")
        val pagination = PinnedMessagesPagination.AroundMessage(randomString())
        val result = sut.getPinnedMessages(channelType, channelId, limit, sort, pagination).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            getPinnedMessages(
                type = channelType,
                id = channelId,
                limit = limit,
                idAround = pagination.messageId,
                sort = JsonQuery(listOf(SortParamRequest(field = "created_at", direction = 1))),
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getPinnedMessagesPaginationInput")
    fun testGetPinnedMessagesPagination(pagination: PinnedMessagesPagination, bound: Map<String, Any>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking {
            api.getPinnedMessages(
                any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(),
                anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(),
            )
        }.thenRespond(GetPinnedMessagesResponse(duration = "1ms", messages = emptyList()))
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        sut.getPinnedMessages("messaging", "general", 10, QuerySortByField.descByName("pinned_at"), pagination).await()
        // then
        verifyBlocking(api, times(1)) {
            getPinnedMessages(
                type = "messaging",
                id = "general",
                limit = 10,
                idGte = bound["id_gte"] as String?,
                idGt = bound["id_gt"] as String?,
                idLte = bound["id_lte"] as String?,
                idLt = bound["id_lt"] as String?,
                pinnedAtAfterOrEqual = bound["pinned_at_after_or_equal"] as Date?,
                pinnedAtAfter = bound["pinned_at_after"] as Date?,
                pinnedAtBeforeOrEqual = bound["pinned_at_before_or_equal"] as Date?,
                pinnedAtBefore = bound["pinned_at_before"] as Date?,
                idAround = bound["id_around"] as String?,
                pinnedAtAround = bound["pinned_at_around"] as Date?,
                sort = JsonQuery(listOf(SortParamRequest(field = "pinned_at", direction = -1))),
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updateChannelInput")
    fun testUpdateChannel(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val extraData = emptyMap<String, Any>()
        val updateMessage = randomMessage()
        val result = sut.updateChannel(channelType, channelId, extraData, updateMessage).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateChannel(eq(channelType), eq(channelId), any()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updateChannelPartialInput")
    fun testUpdateChannelPartial(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannelPartial(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val set = emptyMap<String, Any>()
        val unset = emptyList<String>()
        val result = sut.updateChannelPartial(channelType, channelId, set, unset).await()
        // then
        val expectedBody = UpdateChannelPartialRequest(set = set, unset = unset)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateChannelPartial(channelType, channelId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#showChannelInput")
    fun testShowChannel(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.showChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val result = sut.showChannel(channelType, channelId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { showChannel(channelType, channelId, emptyMap()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#hideChannelInput")
    fun testHideChannel(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.hideChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val clearHistory = randomBoolean()
        val result = sut.hideChannel(channelType, channelId, clearHistory).await()
        // then
        val expectedBody = HideChannelRequest(clearHistory)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { hideChannel(channelType, channelId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#truncateChannelInput")
    fun testTruncateChannel(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.truncateChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val systemMessage = randomMessage()
        val hardDelete = randomBoolean()
        val skipPush = randomBoolean()
        val result = sut.truncateChannel(channelType, channelId, systemMessage, hardDelete, skipPush).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            truncateChannel(
                eq(channelType),
                eq(channelId),
                check {
                    it.hardDelete `should be equal to` hardDelete
                    it.skipPush `should be equal to` skipPush
                    it.message?.id `should be equal to` systemMessage.id
                },
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#rejectInviteInput")
    fun testRejectInvite(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val result = sut.rejectInvite(channelType, channelId).await()
        // then
        val expectedBody = UpdateChannelRequest(rejectInvite = true)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateChannel(channelType, channelId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#acceptInviteInput")
    fun testAcceptInvite(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val message = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.acceptInvite(channelType, channelId, message).await()
        // then
        val expectedBody = UpdateChannelRequest(
            acceptInvite = true,
            message = MessageRequest(text = message),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateChannel(channelType, channelId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteChannelInput")
    fun testDeleteChannel(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteChannel(any(), any(), anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val result = sut.deleteChannel(channelType, channelId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deleteChannel(channelType, channelId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#markReadInput")
    fun testMarkRead(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.markRead(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val messageId = randomString()
        val result = sut.markRead(channelType, channelId, messageId).await()
        // then
        val expectedRequest = MarkReadRequest(messageId = messageId)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { markRead(channelType, channelId, expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#markDeliveredInput")
    fun testMarkDelivered(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.markDelivered(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messages = randomMessageList(10)
        val result = sut.markDelivered(messages).await()
        // then
        val expectedRequest = MarkDeliveredRequest(
            latestDeliveredMessages = messages.map { messageInfo ->
                DeliveredMessagePayload(
                    cid = messageInfo.cid,
                    id = messageInfo.id,
                )
            },
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { markDelivered(expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#markThreadReadInput")
    fun testMarkThreadRead(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.markRead(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val threadId = randomString()
        val result = sut.markThreadRead(channelType, channelId, threadId).await()
        // then
        val expectedRequest = MarkReadRequest(threadId = threadId)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { markRead(channelType, channelId, expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#markUnreadInput")
    fun testMarkUnread(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.markUnread(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val messageId = randomString()
        val messageTimestamp = randomDate()
        val threadId = randomString()
        val result = sut.markUnread(channelType, channelId, messageId, messageTimestamp, threadId).await()
        // then
        val expectedRequest =
            MarkUnreadRequest(messageId = messageId, messageTimestamp = messageTimestamp, threadId = threadId)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { markUnread(channelType, channelId, expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#markUnreadInput")
    fun testMarkUnreadWholeChannel(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.markUnread(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val result = sut.markUnread(channelType, channelId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { markUnread(channelType, channelId, MarkUnreadRequest()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#markAllReadInput")
    fun testMarkAllRead(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.markChannelsRead(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.markAllRead().await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { markChannelsRead(MarkChannelsReadRequest()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#addMembersInput")
    fun testAddMembers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val members = listOf(randomMemberData())
        val systemMessage = randomMessage()
        val hideHistory = randomBoolean()
        val hideHistoryBefore = randomDate()
        val skipPush = randomBoolean()
        val result =
            sut.addMembers(channelType, channelId, members, systemMessage, hideHistory, hideHistoryBefore, skipPush)
                .await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            updateChannel(
                eq(channelType),
                eq(channelId),
                check { body ->
                    body.addMembers?.map(ChannelMemberRequest::userId) shouldBeEqualTo members.map(MemberData::userId)
                    body.removeMembers shouldBeEqualTo null
                    body.invites shouldBeEqualTo null
                    body.hideHistory shouldBeEqualTo hideHistory
                    body.hideHistoryBefore shouldBeEqualTo hideHistoryBefore
                    body.skipPush shouldBeEqualTo skipPush
                },
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#removeMembersInput")
    fun testRemoveMembers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val members = listOf(randomString())
        val systemMessage = randomMessage()
        val skipPush = randomBoolean()
        val result = sut.removeMembers(channelType, channelId, members, systemMessage, skipPush).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            updateChannel(
                eq(channelType),
                eq(channelId),
                check { body ->
                    body.removeMembers shouldBeEqualTo members
                    body.addMembers shouldBeEqualTo null
                    body.invites shouldBeEqualTo null
                    body.skipPush shouldBeEqualTo skipPush
                },
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#inviteMembersInput")
    fun testInviteMembers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val members = listOf(randomString())
        val systemMessage = randomMessage()
        val skipPush = randomBoolean()
        val result = sut.inviteMembers(channelType, channelId, members, systemMessage, skipPush).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            updateChannel(
                eq(channelType),
                eq(channelId),
                check { body ->
                    body.invites shouldBeEqualTo members.map { ChannelMemberRequest(userId = it) }
                    body.addMembers shouldBeEqualTo null
                    body.removeMembers shouldBeEqualTo null
                    body.skipPush shouldBeEqualTo skipPush
                },
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#partialUpdateMemberInput")
    fun testPartialUpdateMember(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateMemberPartial(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val set = emptyMap<String, Any>()
        val unset = emptyList<String>()
        val result = sut.partialUpdateMember(channelType, channelId, set, unset).await()
        // then
        val expectedBody = UpdateMemberPartialRequest(set = set, unset = unset)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateMemberPartial(channelType, channelId, expectedBody) }
    }

    @Test
    fun `A v2 response hides a custom value stored under a declared user field`() = runTest {
        val user = Mother.randomFullUserResponse(custom = mapOf("shadow_banned" to true)).copy(shadowBanned = false)
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryUsers(anyOrNull(), anyOrNull()) }
            .thenRespond(QueryUsersResponse(duration = randomString(), users = listOf(user)))
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = randomString(), connectionId = randomString())

        val result = sut.queryUsers(Mother.randomQueryUsersRequest()).await()

        (result as Result.Success).value.single().extraData["shadow_banned"] shouldBeEqualTo false
    }

    @Test
    fun `A v2 member response hides a custom value stored under a declared member field`() = runTest {
        val member = Mother.randomChannelMemberResponse().copy(custom = mapOf("is_moderator" to true), isModerator = false)
        val response = UpdateMemberPartialResponse(duration = randomString(), channelMember = member)
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateMemberPartial(any(), any(), any()) }.thenRespond(response)
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.partialUpdateMember(randomString(), randomString(), emptyMap(), emptyList()).await()

        (result as Result.Success).value.extraData["is_moderator"] shouldBeEqualTo false
    }

    @Test
    fun `A response from an endpoint still on v1 keeps the declared user fields its custom data carries`() = runTest {
        val user = Mother.randomUserResponse().copy(custom = mapOf("deleted_at" to "stored"), deletedAt = null)
        val response = FlagResponse(flag = Mother.randomDownstreamFlagDto(user = user))
        val api = mock<ModerationV1Api>()
        whenever(api.flag(any())).doReturn(RetroSuccess(response).toRetrofitCall())
        val sut = Fixture().withModerationV1Api(api).get()

        val result = sut.flagUser(randomString(), null, emptyMap()).await()

        (result as Result.Success).value.user.extraData["deleted_at"] shouldBeEqualTo "stored"
    }

    @Test
    fun `A mute response, from an endpoint still on v1, keeps the declared user fields its custom data carries`() =
        runTest {
            val target = Mother.randomUserResponse().copy(banned = false, custom = mapOf("banned" to true))
            val response = MuteUserResponse(Mother.randomUserMuteResponse(target = target))
            val api = mock<ModerationV1Api>()
            whenever(api.muteUser(any())).doReturn(RetroSuccess(response).toRetrofitCall())
            val sut = Fixture().withModerationV1Api(api).get()
            sut.setConnection(userId = randomString(), connectionId = randomString())

            val result = sut.muteUser(randomString(), null).await()

            (result as Result.Success).value.target!!.extraData["banned"] shouldBeEqualTo true
        }

    @Test
    fun `partialUpdateMember reports a missing member as an error rather than crashing`() = runTest {
        // given
        val api = mock<ChatEndpoints>()
        val response = UpdateMemberPartialResponse(duration = randomString(), channelMember = null)
        wheneverBlocking { api.updateMemberPartial(any(), any(), any()) }.thenRespond(response)
        val sut = Fixture().withChatEndpoints(api).get()

        // when
        val result = sut.partialUpdateMember(randomString(), randomString(), emptyMap(), emptyList()).await()

        // then
        // Asserting the error, not just Result.Failure: a throw inside the mapping also lands as a
        // Failure, so the type alone cannot tell a clean failure from a crash.
        result `should be instance of` Result.Failure::class
        val error = (result as Result.Failure).value
        error `should be instance of` Error.GenericError::class
        error.message shouldBeEqualTo "The updated member is missing from the response"
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getNewerRepliesInput")
    fun testGetNewerReplies(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking {
            api.getReplies(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val parentId = randomString()
        val limit = randomInt()
        val lastId = randomString()
        val result = sut.getNewerReplies(parentId, limit, lastId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            getReplies(
                parentId = parentId,
                limit = limit,
                idGt = lastId,
                sort = JsonQuery(listOf(SortParamRequest(field = "created_at", direction = 1))),
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getRepliesInput")
    fun testGetReplies(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getReplies(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val parentId = randomString()
        val limit = randomInt()
        val result = sut.getReplies(parentId, limit).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getReplies(parentId = parentId, limit = limit) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getRepliesMoreInput")
    fun testGetRepliesMore(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getReplies(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val parentId = randomString()
        val limit = randomInt()
        val firstId = randomString()
        val result = sut.getRepliesMore(parentId, firstId, limit).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getReplies(parentId = parentId, limit = limit, idLt = firstId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getRepliesAroundInput")
    fun testGetRepliesAround(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getReplies(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val parentId = randomString()
        val aroundId = randomString()
        val limit = randomInt()
        val result = sut.getRepliesAround(parentId, aroundId, limit).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getReplies(parentId = parentId, limit = limit, idAround = aroundId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendActionInput")
    fun testSendAction(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.runMessageAction(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val request = Mother.randomSendActionRequest()
        val result = sut.sendAction(request).await()
        // then
        val expectedRequest = MessageActionRequest(
            formData = request.formData.entries.associate { (k, v) -> k.toString() to v.toString() },
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { runMessageAction(request.messageId, expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updateUsersInput")
    fun testUpdateUsers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateUsers(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val users = listOf(randomUser(), randomUser())
        val result = sut.updateUsers(users).await()
        // then
        val expectedBody = with(DtoMapping(NoOpMessageTransformer, NoOpUserTransformer)) {
            UpdateUsersRequest(users.associate { it.id to it.toUserRequest() })
        }
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateUsers(expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#blockUserInput")
    fun testBlockUser(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.blockUsers(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val targetId = randomString()
        val result = sut.blockUser(targetId).await()
        // then
        val expectedBody = BlockUsersRequest(targetId)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { blockUsers(expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#unblockUserInput")
    fun testUnblockUser(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.unblockUsers(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val targetId = randomString()
        val result = sut.unblockUser(targetId).await()
        // then
        val expectedBody = UnblockUsersRequest(targetId)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { unblockUsers(expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryBlockedUsersInput")
    fun testQueryBlockedUsers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getBlockedUsers() }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.queryBlockedUsers().await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getBlockedUsers() }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#partialUpdateUserInput")
    fun testPartialUpdateUser(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateUsersPartial(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val targetUserId = randomString()
        val set = emptyMap<String, Any>()
        val unset = emptyList<String>()
        val result = sut.partialUpdateUser(targetUserId, set, unset).await()
        // then
        val expectedBody = UpdateUsersPartialRequest(
            users = listOf(UpdateUserPartialRequest(id = targetUserId, set = set, unset = unset)),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateUsersPartial(expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getGuestUserInput")
    fun testGetGuestUser(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createGuest(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withAnonymousChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val userName = randomString()
        val result = sut.getGuestUser(userId, userName).await()
        // then
        val expectedBody = CreateGuestRequest(user = UserRequest(id = userId, name = userName))
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { createGuest(expectedBody) }
    }

    @Test
    fun `getGuestUser maps the response user and access token onto the domain guest`() = runTest {
        // given
        val userResponse = Mother.randomUserResponse(id = "guest-1", role = "guest")
        val response = CreateGuestResponse(
            accessToken = "the-access-token",
            duration = "12ms",
            user = userResponse,
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createGuest(any()) }.thenRespond(response)
        val sut = Fixture()
            .withAnonymousChatEndpoints(api)
            .get()
        // when
        val result = sut.getGuestUser(randomString(), randomString()).await()
        // then
        val guest = result.getOrThrow()
        guest.token shouldBeEqualTo "the-access-token"
        guest.user.id shouldBeEqualTo "guest-1"
        guest.user.role shouldBeEqualTo "guest"
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#translateInput")
    fun testTranslate(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.translateMessage(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val language = randomString()
        val result = sut.translate(messageId, language).await()
        // then
        val expectedBody = TranslateMessageRequest(TranslateMessageRequest.Language.fromString(language))
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { translateMessage(messageId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#transcribeMessageInput")
    fun testTranscribeMessage(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.transcribeMessage(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val result = sut.transcribeMessage(messageId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { transcribeMessage(messageId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#ogInput")
    fun testOg(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getOG(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val url = randomString()
        val result = sut.og(url).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getOG(url) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#searchMessagesInput")
    fun testSearchMessages(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.search(anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelFilter = Filters.neutral()
        val messageFilter = Filters.neutral()
        val sort = QuerySortByField.ascByName<Message>("created_at")
        val offset = randomInt()
        val limit = randomInt()
        val next = randomString()
        val result = sut.searchMessages(channelFilter, messageFilter, offset, limit, next, sort).await()
        // then
        val expectedPayload = io.getstream.chat.android.network.models.SearchPayload(
            filterConditions = channelFilter.toMap(),
            messageFilterConditions = messageFilter.toMap(),
            offset = offset,
            limit = limit,
            next = next,
            sort = sort.toSortParams(),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { search(JsonQuery(expectedPayload)) }
    }

    @Test
    fun `searchAll sends the request and maps every section`() = runTest {
        val api = mock<ChatEndpoints>()
        val message = Mother.randomSearchResultMessage(cid = "messaging:general")
        val user = Mother.randomFullUserResponse()
        val channel = Mother.randomChannelResponse(type = "messaging", id = "team")
        wheneverBlocking { api.searchAll(anyOrNull(), any()) } doReturn SearchAllResponseDto(
            duration = randomString(),
            messages = SearchAllMessagesSectionDto(
                results = listOf(SearchResultDto(message)),
                next = "messages-next",
                resultsWarning = Mother.randomSearchWarningResponse(),
            ),
            users = SearchAllUsersSectionDto(users = listOf(user), next = "users-next"),
            channels = SearchAllChannelsSectionDto(
                channels = listOf(Mother.randomChannelStateResponseFields(channel = channel)),
                warning = SearchAllWarningDto(SearchAllWarningDto.Code.CursorRejected),
            ),
        )
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.searchAll(
            query = "team",
            entities = setOf(SearchAllEntity.MESSAGES, SearchAllEntity.USERS, SearchAllEntity.CHANNELS),
            limit = 5,
            next = mapOf(SearchAllEntity.USERS to "users-cursor", SearchAllEntity.CHANNELS to "channels-cursor"),
            channelsMatchMemberNames = true,
            messagesIncludeMembers = false,
        ).await()

        verifyBlocking(api) {
            searchAll(
                searchAllRequest = SearchAllRequestDto(
                    query = "team",
                    entities = listOf("messages", "users", "channels"),
                    limit = 5,
                    next = mapOf("users" to "users-cursor", "channels" to "channels-cursor"),
                    channelsMatchMemberNames = true,
                    messagesIncludeMembers = false,
                ),
            )
        }
        val value = (result as Result.Success).value
        val messages = value.messages!!
        messages.items.map { it.id to it.cid } shouldBeEqualTo listOf(message.id to "messaging:general")
        messages.next shouldBeEqualTo "messages-next"
        messages.resultsWarning.shouldNotBeNull()
        messages.isCursorRejected shouldBeEqualTo false
        val users = value.users!!
        users.items.map { it.id } shouldBeEqualTo listOf(user.id)
        users.next shouldBeEqualTo "users-next"
        users.resultsWarning.shouldBeNull()
        val channels = value.channels!!
        channels.items.map { it.cid } shouldBeEqualTo listOf("messaging:team")
        channels.next.shouldBeNull()
        channels.isCursorRejected shouldBeEqualTo true
    }

    @Test
    fun `searchAll sends the member flags and maps the members of each message result's channel`() = runTest {
        val api = mock<ChatEndpoints>()
        val member = Mother.randomChannelMemberResponse()
        val channel = Mother.randomChannelResponse(type = "messaging", id = "general").copy(members = listOf(member))
        val message = Mother.randomSearchResultMessage(cid = "messaging:general", channel = channel)
        wheneverBlocking { api.searchAll(anyOrNull(), any()) } doReturn SearchAllResponseDto(
            duration = randomString(),
            messages = SearchAllMessagesSectionDto(results = listOf(SearchResultDto(message))),
        )
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.searchAll(
            query = "team",
            entities = null,
            limit = null,
            next = null,
            channelsMatchMemberNames = false,
            messagesIncludeMembers = true,
        ).await()

        verifyBlocking(api) {
            searchAll(
                searchAllRequest = SearchAllRequestDto(
                    query = "team",
                    channelsMatchMemberNames = false,
                    messagesIncludeMembers = true,
                ),
            )
        }
        val channelInfo = (result as Result.Success).value.messages!!.items.single().channelInfo!!
        channelInfo.cid shouldBeEqualTo "messaging:general"
        channelInfo.members.map { it.user.id } shouldBeEqualTo listOf(member.user!!.id)
    }

    @Test
    fun `searchAll maps a failed section to its error and keeps the other sections`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.searchAll(anyOrNull(), any()) } doReturn SearchAllResponseDto(
            duration = randomString(),
            messages = SearchAllMessagesSectionDto(
                error = SearchAllSectionErrorDto(SearchAllSectionErrorDto.Code.BackendTimeout, "timed out"),
            ),
            users = SearchAllUsersSectionDto(),
            channels = SearchAllChannelsSectionDto(
                error = SearchAllSectionErrorDto(SearchAllSectionErrorDto.Code.Unknown("new_code"), "new failure"),
            ),
        )
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.searchAll(
            query = "team",
            entities = null,
            limit = null,
            next = null,
            channelsMatchMemberNames = false,
            messagesIncludeMembers = false,
        ).await()

        result shouldBeEqualTo Result.Success(
            SearchAllResult(
                messages = SearchAllSection(
                    error = SearchAllSectionError(code = SearchAllSectionError.Code.BACKEND_TIMEOUT, message = "timed out"),
                ),
                users = SearchAllSection(),
                channels = SearchAllSection(
                    error = SearchAllSectionError(code = SearchAllSectionError.Code("new_code"), message = "new failure"),
                ),
            ),
        )
    }

    @Test
    fun `searchAll leaves the sections that were not requested null`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.searchAll(anyOrNull(), any()) } doReturn SearchAllResponseDto(
            duration = randomString(),
            users = SearchAllUsersSectionDto(users = listOf(Mother.randomFullUserResponse())),
        )
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.searchAll(
            query = "team",
            entities = setOf(SearchAllEntity.USERS),
            limit = null,
            next = null,
            channelsMatchMemberNames = false,
            messagesIncludeMembers = false,
        ).await()

        val value = (result as Result.Success).value
        value.users!!.items.size shouldBeEqualTo 1
        value.messages.shouldBeNull()
        value.channels.shouldBeNull()
    }

    @Test
    fun `searchAll fails when the request fails`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.searchAll(anyOrNull(), any()) }
            .thenRespond(RetroError<SearchAllResponseDto>(statusCode = 400).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.searchAll(
            query = "team",
            entities = null,
            limit = null,
            next = null,
            channelsMatchMemberNames = false,
            messagesIncludeMembers = false,
        ).await()

        result `should be instance of` Result.Failure::class
    }

    @Test
    fun `Cancelling a searchAll call cancels its request`() = runTest {
        var isRequestCancelled = false
        val api = mock<ChatEndpoints> {
            onBlocking { searchAll(anyOrNull(), any()) } doSuspendableAnswer {
                try {
                    awaitCancellation()
                } finally {
                    isRequestCancelled = true
                }
            }
        }
        val sut = Fixture().withChatEndpoints(api).get()
        val call = sut.searchAll(
            query = "team",
            entities = null,
            limit = null,
            next = null,
            channelsMatchMemberNames = false,
            messagesIncludeMembers = false,
        )
        var result: Result<SearchAllResult>? = null
        testCoroutineExtension.scope.launch { result = call.await() }

        call.cancel()

        isRequestCancelled shouldBeEqualTo true
        result `should be instance of` Result.Failure::class
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryChannelsInput")
    fun testQueryChannels(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryChannels(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val query = Mother.randomQueryChannelsRequest()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.queryChannels(query).await()
        // then
        val expectedPayload = io.getstream.chat.android.network.models.QueryChannelsRequest(
            filterConditions = query.filter.toMap(),
            sort = query.querySort.toSortParams(),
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
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryChannels(connectionId, expectedPayload) }
    }

    @Test
    fun `queryChannels sends include_active_member_count only when requested`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryChannels(any(), any()) }.thenRespond(QueryChannelsResponse(duration = randomString()))
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = randomString(), connectionId = randomString())
        val filter = Filters.eq("type", "messaging")

        sut.queryChannels(QueryChannelsRequest(filter = filter, limit = 10, includeActiveMemberCount = true)).await()
        sut.queryChannels(QueryChannelsRequest(filter = filter, limit = 10)).await()

        val captor = argumentCaptor<io.getstream.chat.android.network.models.QueryChannelsRequest>()
        verifyBlocking(api, times(2)) { queryChannels(any(), captor.capture()) }
        assertEquals(true, captor.firstValue.includeActiveMemberCount)
        assertEquals(null, captor.secondValue.includeActiveMemberCount)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryGroupedChannelsInput")
    fun testQueryGroupedChannels(
        outcome: Any,
        expected: KClass<*>,
    ) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.groupedQueryChannels(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val limit = randomInt()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.queryGroupedChannels(limit = limit, groups = null, sort = null, watch = false, presence = false).await()
        // then
        val expectedPayload = GroupedQueryChannelsRequest(
            limit = limit,
            groups = null,
            watch = false,
            presence = false,
            sort = null,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { groupedQueryChannels(connectionId, expectedPayload) }
    }

    @Test
    fun `queryGroupedChannels maps per-group GroupedChannelsGroupQuery into the request body`() = runTest {
        val response = GroupedQueryChannelsResponse(groups = emptyMap(), duration = "0ms")
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.groupedQueryChannels(any(), any()) }.thenRespond(response)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        val connectionId = randomString()
        sut.setConnection(userId = randomString(), connectionId = connectionId)

        sut.queryGroupedChannels(
            limit = 30,
            groups = mapOf(
                "direct" to GroupedChannelsGroupQuery(limit = 10, next = "cursor-next", prev = null),
                "support" to GroupedChannelsGroupQuery(limit = null, next = null, prev = "cursor-prev"),
            ),
            sort = null,
            watch = false,
            presence = false,
        ).await()

        val expectedPayload = GroupedQueryChannelsRequest(
            limit = 30,
            groups = mapOf(
                "direct" to GroupedChannelsGroupRequest(
                    limit = 10,
                    next = "cursor-next",
                    prev = null,
                    filterConditions = null,
                ),
                "support" to GroupedChannelsGroupRequest(
                    limit = null,
                    next = null,
                    prev = "cursor-prev",
                    filterConditions = null,
                ),
            ),
            watch = false,
            presence = false,
            sort = null,
        )
        verifyBlocking(api, times(1)) { groupedQueryChannels(connectionId, expectedPayload) }
    }

    @Test
    fun `queryGroupedChannels maps the sort and per-group filters into the request body`() = runTest {
        val response = GroupedQueryChannelsResponse(groups = emptyMap(), duration = "0ms")
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.groupedQueryChannels(any(), any()) }.thenRespond(response)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        val connectionId = randomString()
        sut.setConnection(userId = randomString(), connectionId = connectionId)

        sut.queryGroupedChannels(
            limit = 10,
            groups = mapOf(
                "all" to GroupedChannelsGroupQuery(
                    filter = Filters.or(
                        Filters.and(
                            Filters.eq("group", "ended"),
                            Filters.greaterThanEquals("query_timestamp", "now-7d"),
                        ),
                        Filters.`in`("group", listOf("campaign", "new")),
                    ),
                ),
                "new" to GroupedChannelsGroupQuery(filter = Filters.neutral()),
                "current" to GroupedChannelsGroupQuery(),
            ),
            sort = QuerySortByField.descByName("query_timestamp"),
            watch = false,
            presence = false,
        ).await()

        val expectedPayload = GroupedQueryChannelsRequest(
            limit = 10,
            groups = mapOf(
                "all" to GroupedChannelsGroupRequest(
                    limit = null,
                    next = null,
                    prev = null,
                    filterConditions = mapOf(
                        "\$or" to listOf(
                            mapOf(
                                "\$and" to listOf(
                                    mapOf("group" to "ended"),
                                    mapOf("query_timestamp" to mapOf("\$gte" to "now-7d")),
                                ),
                            ),
                            mapOf("group" to mapOf("\$in" to setOf("campaign", "new"))),
                        ),
                    ),
                ),
                "new" to GroupedChannelsGroupRequest(limit = null, next = null, prev = null, filterConditions = emptyMap()),
                "current" to GroupedChannelsGroupRequest(limit = null, next = null, prev = null, filterConditions = null),
            ),
            watch = false,
            presence = false,
            sort = listOf(SortParamRequest(field = "query_timestamp", direction = -1)),
        )
        verifyBlocking(api, times(1)) { groupedQueryChannels(connectionId, expectedPayload) }
    }

    @Test
    fun `queryGroupedChannels maps null unread_channels to 0 in the domain result`() = runTest {
        val response = GroupedQueryChannelsResponse(
            groups = mapOf("direct" to GroupedChannelsBucket(channels = emptyList(), unreadChannels = null)),
            duration = "0ms",
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.groupedQueryChannels(any(), any()) }.thenRespond(response)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        sut.setConnection(userId = randomString(), connectionId = randomString())

        val result = sut.queryGroupedChannels(limit = null, groups = null, sort = null, watch = false, presence = false).await()

        result `should be instance of` Result.Success::class
        val grouped = (result as Result.Success).value
        assertEquals(0, grouped.groups.getValue("direct").unreadChannels)
    }

    @Test
    fun `queryGroupedChannels fails when one group's channel state carries no channel, whatever the others carry`() =
        runTest {
            val valid = ChannelStateResponseFields(channel = Mother.randomChannelResponse())
            val response = GroupedQueryChannelsResponse(
                groups = mapOf(
                    "direct" to GroupedChannelsBucket(channels = listOf(valid)),
                    "support" to GroupedChannelsBucket(channels = listOf(valid, ChannelStateResponseFields())),
                ),
                duration = "0ms",
            )
            val api = mock<ChatEndpoints>()
            wheneverBlocking { api.groupedQueryChannels(any(), any()) }.thenRespond(response)
            val sut = Fixture().withChatEndpoints(api).get()
            sut.setConnection(userId = randomString(), connectionId = randomString())

            val result = sut.queryGroupedChannels(limit = null, groups = null, sort = null, watch = false, presence = false).await()

            (result as Result.Failure).value.message shouldBeEqualTo
                "A channel state in the response carried no channel"
        }

    @Test
    fun `queryGroupedChannels postpones the call when watch is true and connectionId is blank`() = runTest {
        val api = mock<ChatEndpoints>()
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // Intentionally not calling setConnection, so connectionId stays blank.

        val result = sut.queryGroupedChannels(limit = null, groups = null, sort = null, watch = true, presence = false)
            .await()

        // The call waits for a connection that never comes, so it fails without reaching the API.
        (result as Result.Failure).value.message shouldBeEqualTo
            "Failed to perform call. Waiting for WS connection was too long."
        verifyBlocking(api, never()) { groupedQueryChannels(any(), any()) }
    }

    @Test
    fun `getSyncHistory postpones the call when watch is true and connectionId is blank`() = runTest {
        val api = mock<SyncApi>()
        val sut = Fixture()
            .withSyncApi(api)
            .get()
        // Intentionally not calling setConnection, so connectionId stays blank.

        sut.getSyncHistory(listOf(randomString()), "2026-10-14T11:13:25.614650759Z", watch = true)

        // Postponed calls do not invoke the API eagerly; they wait for a connection.
        verify(api, never()).sync(any(), any(), any())
    }

    @Test
    fun `getSyncHistory does not wait for a connection when watch is false`() = runTest {
        val api = mock<SyncApi>()
        whenever(api.sync(any(), any(), any()))
            .doReturn(RetroSuccess("""{"events":[]}""".toResponseBody()).toRetrofitCall())
        val sut = Fixture()
            .withSyncApi(api)
            .get()
        val channelIds = listOf(randomString())
        val lastSyncAt = "2026-10-14T11:13:25.614650759Z"

        sut.getSyncHistory(channelIds, lastSyncAt, watch = false)

        verify(api).sync(SyncRequest(lastSyncAt = ExactDate.parseOrNull(lastSyncAt)!!, channelCids = channelIds), false, "")
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryChannelsWithPredefinedFilterInput")
    fun testQueryChannelsWithPredefinedFilter(outcome: Any, expected: KClass<*>) =
        runTest {
            // given
            val api = mock<ChatEndpoints>()
            wheneverBlocking { api.queryChannels(any(), any()) }.thenRespond(outcome)
            val sut = Fixture()
                .withChatEndpoints(api)
                .get()
            // when
            val userId = randomString()
            val connectionId = randomString()
            val predefinedFilter = randomString()
            val filterValues = mapOf("user_id" to randomString(), "channel_type" to randomString())
            val sortValues = mapOf("sort_field" to randomString())
            val query = Mother.randomQueryChannelsRequest(
                predefinedFilter = predefinedFilter,
                filterValues = filterValues,
                sortValues = sortValues,
            )
            sut.setConnection(userId = userId, connectionId = connectionId)
            val result = sut.queryChannels(query).await()
            // then
            val expectedPayload = io.getstream.chat.android.network.models.QueryChannelsRequest(
                filterConditions = null,
                sort = null,
                predefinedFilter = predefinedFilter,
                filterValues = filterValues,
                sortValues = sortValues,
                offset = query.offset,
                limit = query.limit,
                messageLimit = query.messageLimit,
                memberLimit = query.memberLimit,
                state = query.state,
                watch = query.watch,
                presence = query.presence,
            )
            result `should be instance of` expected
            verifyBlocking(api, times(1)) { queryChannels(connectionId, expectedPayload) }
        }

    @Test
    fun `queryChannels resolves predefined filter sort to last_updated DESC when sort missing and last_message_at not filtered`() =
        runTest {
            val resolvedFilter = mapOf("type" to "messaging")
            val result = queryChannelsAndGetPredefinedFilter(
                predefinedFilter = ParsedPredefinedFilterResponse(
                    name = "my-filter",
                    filter = resolvedFilter,
                    sort = null,
                ),
            )
            assertEquals(
                PredefinedFilter(
                    filter = Filters.eq("type", "messaging"),
                    sort = descByName<Channel>("last_updated"),
                ),
                result,
            )
        }

    @Test
    fun `queryChannels resolves predefined filter sort to last_message_at DESC when sort missing and last_message_at filtered`() =
        runTest {
            val resolvedFilter = mapOf(
                "last_message_at" to mapOf("\$gt" to "2024-01-15T10:30:00Z"),
            )
            val result = queryChannelsAndGetPredefinedFilter(
                predefinedFilter = ParsedPredefinedFilterResponse(
                    name = "my-filter",
                    filter = resolvedFilter,
                    sort = null,
                ),
            )
            assertEquals(
                PredefinedFilter(
                    filter = Filters.greaterThan("last_message_at", "2024-01-15T10:30:00Z"),
                    sort = descByName<Channel>("last_message_at"),
                ),
                result,
            )
        }

    @Test
    fun `queryChannels detects last_message_at nested inside logical operators for the sort fallback`() = runTest {
        val resolvedFilter = mapOf(
            "\$and" to listOf(
                mapOf("type" to "messaging"),
                mapOf("last_message_at" to mapOf("\$gt" to "2024-01-15T10:30:00Z")),
            ),
        )
        val result = queryChannelsAndGetPredefinedFilter(
            predefinedFilter = ParsedPredefinedFilterResponse(
                name = "my-filter",
                filter = resolvedFilter,
                sort = null,
            ),
        )
        assertEquals(
            PredefinedFilter(
                filter = Filters.and(
                    Filters.eq("type", "messaging"),
                    Filters.greaterThan("last_message_at", "2024-01-15T10:30:00Z"),
                ),
                sort = descByName<Channel>("last_message_at"),
            ),
            result,
        )
    }

    @Test
    fun `queryChannels treats an empty sort list as missing and applies the default fallback`() = runTest {
        val result = queryChannelsAndGetPredefinedFilter(
            predefinedFilter = ParsedPredefinedFilterResponse(
                name = "my-filter",
                filter = mapOf("type" to "messaging"),
                sort = emptyList(),
            ),
        )
        assertEquals(
            PredefinedFilter(
                filter = Filters.eq("type", "messaging"),
                sort = descByName<Channel>("last_updated"),
            ),
            result,
        )
    }

    @Test
    fun `queryChannels uses the server-supplied sort when present and skips the fallback`() = runTest {
        val result = queryChannelsAndGetPredefinedFilter(
            predefinedFilter = ParsedPredefinedFilterResponse(
                name = "my-filter",
                filter = mapOf("type" to "messaging"),
                sort = listOf(SortParamRequest(field = "created_at", direction = 1)),
            ),
        )
        assertEquals(
            PredefinedFilter(
                filter = Filters.eq("type", "messaging"),
                sort = ascByName<Channel>("created_at"),
            ),
            result,
        )
    }

    private suspend fun queryChannelsAndGetPredefinedFilter(
        predefinedFilter: ParsedPredefinedFilterResponse,
    ): PredefinedFilter? {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryChannels(any(), any()) }.thenRespond(
            QueryChannelsResponse(
                duration = "1ms",
                channels = emptyList(),
                predefinedFilter = predefinedFilter,
            ),
        )
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = randomString(), connectionId = randomString())
        val query = Mother.randomQueryChannelsRequest(predefinedFilter = "any")
        val result = sut.queryChannels(query).await()
        require(result is Result.Success)
        return result.value.predefinedFilter
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#channelStateInput")
    fun `channel state maps active live locations onto the channel`(
        @Suppress("UNUSED_PARAMETER") path: String,
        stub: (ChatEndpoints, ChannelStateResponseFields) -> Unit,
        query: (MoshiChatApi) -> Call<List<Channel>>,
    ) = runTest {
        val endAt = randomDate()
        val response = ChannelStateResponseFields(
            channel = Mother.randomChannelResponse(id = "123", type = "messaging"),
            activeLiveLocations = listOf(
                SharedLocationResponseData(
                    channelCid = "messaging:123",
                    createdAt = endAt,
                    createdByDeviceId = "device-1",
                    latitude = 1.5,
                    longitude = 2.5,
                    messageId = "msg-1",
                    updatedAt = endAt,
                    userId = "other-user",
                    endAt = endAt,
                ),
            ),
        )
        val api = mock<ChatEndpoints>()
        stub(api, response)
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = randomString(), connectionId = randomString())

        val channels = query(sut).await().getOrNull()

        val expected = Location(
            cid = "messaging:123",
            messageId = "msg-1",
            userId = "other-user",
            latitude = 1.5,
            longitude = 2.5,
            deviceId = "device-1",
            endAt = endAt,
            createdAt = endAt,
            updatedAt = endAt,
        )
        assertEquals(listOf(listOf(expected)), channels?.map(Channel::activeLiveLocations))
    }

    @Test
    fun `A channel state maps each of its fields onto the channel`() = runTest {
        val state = Mother.randomFullChannelStateResponseFields()
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryChannels(any(), any()) }.thenRespond(QueryChannelsResponse(duration = "1ms", channels = listOf(state)))
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = randomString(), connectionId = randomString())

        val channel = sut.queryChannels(Mother.randomQueryChannelsRequest()).await().getOrThrow().channels.single()

        val cid = state.channel!!.cid
        assertEquals(cid, channel.cid)
        assertEquals(state.messages.map { it.id }, channel.messages.map { it.id })
        assertTrue(channel.messages.all { it.cid == cid && it.channelInfo?.cid == cid })
        assertEquals(state.pinnedMessages.map { it.id }, channel.pinnedMessages.map { it.id })
        assertTrue(channel.pinnedMessages.all { it.cid == cid })
        assertEquals(state.pendingMessages!!.map { it.message!!.id }, channel.pendingMessages.map { it.message.id })
        assertEquals(state.members.map { it.user!!.id }, channel.members.map { it.user.id })
        assertEquals(state.membership!!.user!!.id, channel.membership?.user?.id)
        assertEquals(state.read!!.map { it.user.id }, channel.read.map { it.user.id })
        assertEquals(state.watchers!!.map { it.id }, channel.watchers.map { it.id })
        assertEquals(state.watcherCount, channel.watcherCount)
        assertEquals(state.hidden, channel.hidden)
        assertEquals(state.hideMessagesBefore, channel.hiddenMessagesBefore)
        assertEquals(state.draft!!.message.id, channel.draftMessage?.id)
        assertEquals(state.activeLiveLocations!!.map { it.messageId }, channel.activeLiveLocations.map { it.messageId })
        assertEquals(state.pushPreferences!!.chatLevel, channel.pushPreference?.level?.value)
    }

    @Test
    fun `A single channel query converts to the same state fields as a channel list entry`() {
        val state = Mother.randomFullChannelStateResponseFields()

        val converted = with(DomainMapping({ "" }, NoOpChannelTransformer, NoOpMessageTransformer, NoOpUserTransformer)) {
            state.toChannelStateResponse().toStateFields()
        }

        assertEquals(state, converted)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#channelStateInput")
    fun `A channel state without a channel fails the call`(
        @Suppress("UNUSED_PARAMETER") path: String,
        stub: (ChatEndpoints, ChannelStateResponseFields) -> Unit,
        query: (MoshiChatApi) -> Call<List<Channel>>,
    ) = runTest {
        val api = mock<ChatEndpoints>()
        stub(api, ChannelStateResponseFields(channel = null))
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = randomString(), connectionId = randomString())

        val result = query(sut).await()

        result `should be instance of` Result.Failure::class
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#channelStateInput")
    fun `channel state maps the scheduled messages, an absent field as null`(
        @Suppress("UNUSED_PARAMETER") path: String,
        stub: (ChatEndpoints, ChannelStateResponseFields) -> Unit,
        query: (MoshiChatApi) -> Call<List<Channel>>,
    ) = runTest {
        val channel = Mother.randomChannelResponse(id = "123", type = "messaging")
        val scheduledMessage = Mother.randomScheduledMessageResponse(cid = channel.cid)
        val scheduledMessagesOf = { scheduledMessages: List<ScheduledMessageResponse>? ->
            val api = mock<ChatEndpoints>()
            stub(api, ChannelStateResponseFields(channel = channel, scheduledMessages = scheduledMessages))
            val sut = Fixture().withChatEndpoints(api).get()
            sut.setConnection(userId = randomString(), connectionId = randomString())
            query(sut)
        }

        scheduledMessagesOf(null).await().getOrThrow().single().scheduledMessages shouldBeEqualTo null
        scheduledMessagesOf(emptyList()).await().getOrThrow().single().scheduledMessages shouldBeEqualTo emptyList()
        scheduledMessagesOf(listOf(scheduledMessage)).await().getOrThrow().single().scheduledMessages
            ?.map { it.id } shouldBeEqualTo listOf(scheduledMessage.id)
    }

    @Test
    fun `queryChannel sends include_scheduled_messages only when requested`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getOrCreateChannel(any(), any(), any(), any()) }.thenRespond(Mother.randomChannelStateResponseFields().toChannelStateResponse())
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = randomString(), connectionId = "connection-1")

        sut.queryChannel("messaging", "123", QueryChannelRequest()).await()
        sut.queryChannel("messaging", "123", QueryChannelRequest().apply { includeScheduledMessages = true }).await()

        val captor = argumentCaptor<ChannelGetOrCreateRequest>()
        verifyBlocking(api, times(2)) { getOrCreateChannel(eq("messaging"), eq("123"), eq("connection-1"), captor.capture()) }
        captor.allValues.map { it.includeScheduledMessages } shouldBeEqualTo listOf(null, true)
    }

    @Test
    fun `queryChannels sends include_scheduled_messages only when requested`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryChannels(any(), any()) }.thenRespond(QueryChannelsResponse(duration = "1ms", channels = emptyList()))
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = randomString(), connectionId = "connection-1")

        sut.queryChannels(Mother.randomQueryChannelsRequest()).await()
        sut.queryChannels(Mother.randomQueryChannelsRequest().apply { includeScheduledMessages = true }).await()

        val captor = argumentCaptor<io.getstream.chat.android.network.models.QueryChannelsRequest>()
        verifyBlocking(api, times(2)) { queryChannels(eq("connection-1"), captor.capture()) }
        captor.allValues.map { it.includeScheduledMessages } shouldBeEqualTo listOf(null, true)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryChannelInput")
    fun testQueryChannelWithoutChannelId(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getOrCreateDistinctChannel(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = ""
        val query = QueryChannelRequest()
            .withMessages(Pagination.LESS_THAN, "message-id", 30)
            .withMembers(limit = 10, offset = 5)
            .withWatchers(limit = 20, offset = 2)
            .withData(mapOf("name" to "Team"))
            .apply { watch = true }
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.queryChannel(channelType, channelId, query).await()
        // then
        val expectedPayload = ChannelGetOrCreateRequest(
            state = true,
            watch = true,
            presence = false,
            messages = MessagePaginationParams(limit = 30, idLt = "message-id"),
            members = PaginationParams(limit = 10, offset = 5),
            watchers = PaginationParams(limit = 20, offset = 2),
            data = ChannelInput(custom = mapOf("name" to "Team")),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getOrCreateDistinctChannel(channelType, connectionId, expectedPayload) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryChannelInput")
    fun testQueryChannelWithChannelId(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getOrCreateChannel(any(), any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val query = QueryChannelRequest()
            .withMessages(Pagination.LESS_THAN, "message-id", 30)
            .withMembers(limit = 10, offset = 5)
            .withWatchers(limit = 20, offset = 2)
            .withData(mapOf("name" to "Team"))
            .apply { watch = true }
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.queryChannel(channelType, channelId, query).await()
        // then
        val expectedPayload = ChannelGetOrCreateRequest(
            state = true,
            watch = true,
            presence = false,
            messages = MessagePaginationParams(limit = 30, idLt = "message-id"),
            members = PaginationParams(limit = 10, offset = 5),
            watchers = PaginationParams(limit = 20, offset = 2),
            data = ChannelInput(custom = mapOf("name" to "Team")),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getOrCreateChannel(channelType, channelId, connectionId, expectedPayload) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryUsersInput")
    fun testQueryUsers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryUsers(anyOrNull(), anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val query = Mother.randomQueryUsersRequest()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.queryUsers(query).await()
        // then
        val expectedPayload = io.getstream.chat.android.network.models.QueryUsersPayload(
            filterConditions = query.filter.toMap(),
            offset = query.offset,
            limit = query.limit,
            sort = query.querySort.toSortParams(),
            presence = query.presence,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryUsers(connectionId, JsonQuery(expectedPayload)) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryMembersInput")
    fun testQueryMembers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryMembers(anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val channelType = randomString()
        val channelId = randomString()
        val offset = randomInt()
        val limit = randomInt()
        val filter = Filters.neutral()
        val sort = QuerySortByField.ascByName<Member>("created_at")
        val members = listOf(
            randomMember(channelRole = "channel_moderator")
                .copy(user = randomUser(id = "leandro"), extraData = mapOf("sentinel" to "keep-me")),
        )
        val result = sut.queryMembers(channelType, channelId, offset, limit, filter, sort, members).await()
        // then
        val expectedPayload = QueryMembersPayload(
            type = channelType,
            id = channelId,
            filterConditions = emptyMap(),
            offset = offset,
            limit = limit,
            sort = listOf(SortParamRequest(field = "created_at", direction = 1)),
            members = listOf(
                ChannelMemberRequest(
                    userId = "leandro",
                    channelRole = "channel_moderator",
                    user = null,
                    custom = mapOf("sentinel" to "keep-me"),
                ),
            ),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryMembers(JsonQuery(expectedPayload)) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#sendEventInput")
    fun testSendEvent(call: RetrofitCall<ResponseBody>, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChannelApi>()
        whenever(api.sendEvent(any(), any(), any())).doReturn(call)
        val sut = Fixture()
            .withChannelApi(api)
            .get()
        // when
        val eventType = randomString()
        val channelType = randomString()
        val channelId = randomString()
        val extraData = emptyMap<Any, Any>()
        val result = sut.sendEvent(eventType, channelType, channelId, extraData).await()
        // then
        val expectedRequest = SendEventRequest(
            event = EventRequest(type = eventType, custom = emptyMap()),
        )
        result `should be instance of` expected
        verify(api, times(1)).sendEvent(channelType, channelId, expectedRequest)
    }

    @Test
    fun `A thread's typing event sends its parent id as the declared field`() = runTest {
        val api = mock<ChannelApi>()
        whenever(api.sendEvent(any(), any(), any()))
            .doReturn(RetroSuccess(SENT_TYPING_EVENT.toResponseBody()).toRetrofitCall())
        val sut = Fixture().withChannelApi(api).get()

        sut.sendEvent("typing.start", "messaging", "general", mapOf("parent_id" to "p1")).await()

        verify(api).sendEvent(
            "messaging",
            "general",
            SendEventRequest(event = EventRequest(type = "typing.start", parentId = "p1", custom = emptyMap())),
        )
    }

    @Test
    fun `A sent event is read from its v2 response with its exact date`() = runTest {
        val api = mock<ChannelApi>()
        whenever(api.sendEvent(any(), any(), any()))
            .doReturn(RetroSuccess(SENT_TYPING_EVENT.toResponseBody()).toRetrofitCall())
        val sut = Fixture().withChannelApi(api).get()

        val event = (sut.sendEvent("typing.start", "messaging", "general", emptyMap()).await() as Result.Success).value

        event `should be instance of` TypingStartEvent::class
        event.rawCreatedAt `should be equal to` "2026-10-14T11:13:25.614650759Z"
    }

    @Test
    fun `A sent AI indicator update is read with the fields the response keeps in its custom data`() = runTest {
        val api = mock<ChannelApi>()
        whenever(api.sendEvent(any(), any(), any()))
            .doReturn(RetroSuccess(SENT_AI_INDICATOR_EVENT.toResponseBody()).toRetrofitCall())
        val sut = Fixture().withChannelApi(api).get()

        val result = sut.sendEvent(
            "ai_indicator.update",
            "messaging",
            "general",
            mapOf("ai_state" to "AI_STATE_THINKING", "message_id" to "m1"),
        ).await()

        val event = (result as Result.Success).value as AIIndicatorUpdatedEvent
        event.aiState `should be equal to` "AI_STATE_THINKING"
        event.messageId `should be equal to` "m1"
        event.rawCreatedAt `should be equal to` "2026-10-14T11:13:25.614650759Z"
    }

    @Test
    fun `A parent id that isn't a string stays in the custom data`() = runTest {
        val api = mock<ChannelApi>()
        whenever(api.sendEvent(any(), any(), any()))
            .doReturn(RetroSuccess(SENT_TYPING_EVENT.toResponseBody()).toRetrofitCall())
        val sut = Fixture().withChannelApi(api).get()

        sut.sendEvent("custom_event", "messaging", "general", mapOf("parent_id" to 42)).await()

        verify(api).sendEvent(
            "messaging",
            "general",
            SendEventRequest(event = EventRequest(type = "custom_event", custom = mapOf("parent_id" to 42))),
        )
    }

    @Test
    fun `A sent custom event comes back with its custom fields at the root, as the socket delivers it`() = runTest {
        val api = mock<ChannelApi>()
        whenever(api.sendEvent(any(), any(), any()))
            .doReturn(RetroSuccess(SENT_CUSTOM_EVENT.toResponseBody()).toRetrofitCall())
        val sut = Fixture().withChannelApi(api).get()

        val result = sut.sendEvent("friendship_request", "messaging", "general", mapOf("text" to "hi")).await()

        val event = (result as Result.Success).value as UnknownEvent
        event.rawData["text"] `should be equal to` "hi"
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getSyncHistoryInput")
    fun testGetSyncHistory(call: RetrofitCall<ResponseBody>, expected: KClass<*>) = runTest {
        // given
        val api = mock<SyncApi>()
        whenever(api.sync(any(), any(), any())).doReturn(call)
        val sut = Fixture()
            .withSyncApi(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val channelIds = listOf(randomString())
        val lastSyncAt = "2026-10-14T11:13:25.614650759Z"
        val watch = randomBoolean()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.getSyncHistory(channelIds, lastSyncAt, watch).await()
        // then
        val expectedPayload = SyncRequest(lastSyncAt = ExactDate.parseOrNull(lastSyncAt)!!, channelCids = channelIds)
        result `should be instance of` expected
        verify(api, times(1)).sync(expectedPayload, watch, connectionId)
    }

    @Test
    fun `The sync cursor is sent with its exact value`() = runTest {
        val api = mock<SyncApi>()
        whenever(api.sync(any(), any(), any())).doReturn(RetroSuccess(SYNCED_EVENTS.toResponseBody()).toRetrofitCall())
        val sut = Fixture().withSyncApi(api).get()

        sut.getSyncHistory(listOf("messaging:general"), "2026-10-14T11:13:25.614650759Z", watch = false).await()

        val request = argumentCaptor<SyncRequest>().apply { verify(api).sync(capture(), any(), any()) }.firstValue
        Serializer.moshi.adapter(SyncRequest::class.java).toJson(request) `should be equal to`
            """{"last_sync_at":"2026-10-14T11:13:25.614650759Z","channel_cids":["messaging:general"]}"""
    }

    @Test
    fun `Synced events are read as the socket delivers them, leaving out those the SDK ignores`() = runTest {
        val api = mock<SyncApi>()
        whenever(api.sync(any(), any(), any())).doReturn(RetroSuccess(SYNCED_EVENTS.toResponseBody()).toRetrofitCall())
        val sut = Fixture().withSyncApi(api).get()

        val result = sut.getSyncHistory(listOf("messaging:general"), "2026-10-14T11:13:25.614650759Z", watch = false).await()

        val event = (result as Result.Success).value.events.single() as UnknownEvent
        event.type `should be equal to` "friendship_request"
        event.rawData["text"] `should be equal to` "hi"
        event.rawCreatedAt `should be equal to` "2026-10-14T11:13:25.614650759Z"
    }

    @Test
    fun `A synced event that can't be read is skipped and the rest are replayed`() = runTest {
        val api = mock<SyncApi>()
        whenever(api.sync(any(), any(), any()))
            .doReturn(RetroSuccess(SYNCED_UNREADABLE_EVENT.toResponseBody()).toRetrofitCall())
        val sut = Fixture().withSyncApi(api).get()

        val result = sut.getSyncHistory(listOf("messaging:general"), "2026-10-14T11:13:25.614650759Z", watch = false).await()

        val event = (result as Result.Success).value.events.single() as UnknownEvent
        event.type `should be equal to` "friendship_request"
    }

    @Test
    fun `An unreadable sync cursor fails without calling the endpoint`() = runTest {
        val api = mock<SyncApi>()
        val sut = Fixture().withSyncApi(api).get()

        val result = sut.getSyncHistory(listOf("messaging:general"), "yesterday", watch = false).await()

        result `should be instance of` Result.Failure::class
        verify(api, never()).sync(any(), any(), any())
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#downloadFileInput")
    fun testDownloadFile(call: RetrofitCall<ResponseBody>, expected: KClass<*>) = runTest {
        // given
        val api = mock<FileDownloadApi>()
        whenever(api.downloadFile(any())).doReturn(call)
        val sut = Fixture()
            .withFileDownloadApi(api)
            .get()
        // when
        val url = randomString()
        val result = sut.downloadFile(url).await()
        // then
        result `should be instance of` expected
        verify(api, times(1)).downloadFile(url)
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryThreadsInput")
    fun testQueryThreads(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryThreads(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val request = Mother.randomQueryThreadsRequest(filter = Filters.eq("channel_cid", "messaging:123"))
        val result = sut.queryThreads(request).await()
        // then
        val expectedBody = io.getstream.chat.android.network.models.QueryThreadsRequest(
            filter = request.filter?.toMap(),
            sort = request.sort.toSortParams(),
            watch = request.watch,
            limit = request.limit,
            memberLimit = request.memberLimit,
            next = request.next,
            participantLimit = request.participantLimit,
            prev = request.prev,
            replyLimit = request.replyLimit,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryThreads(eq(connectionId), eq(expectedBody)) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getThreadInput")
    fun testGetThread(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getThread(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val userId = randomString()
        val connectionId = randomString()
        val messageId = randomString()
        val options = Mother.randomGetThreadOptions()
        sut.setConnection(userId = userId, connectionId = connectionId)
        val result = sut.getThread(messageId, options).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            getThread(
                messageId = messageId,
                watch = options.watch,
                connectionId = connectionId,
                replyLimit = options.replyLimit,
                participantLimit = options.participantLimit,
                memberLimit = options.memberLimit,
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#partialUpdateThreadInput")
    fun testPartialUpdateThread(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateThreadPartial(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val set = emptyMap<String, Any>()
        val unset = emptyList<String>()
        val result = sut.partialUpdateThread(messageId, set, unset).await()
        // then
        val expectedBody = UpdateThreadPartialRequest(set = set, unset = unset)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateThreadPartial(messageId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#castPollVoteInput")
    fun testCastPollVote(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.castPollVote(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val pollId = randomString()
        val optionId = randomString()
        val result = sut.castPollVote(messageId, pollId, optionId).await()
        // then
        val expectedVote = CastPollVoteRequest(VoteData(optionId = optionId))
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { castPollVote(messageId, pollId, expectedVote) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#castPollAnswerInput")
    fun testCastPollAnswer(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.castPollVote(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val pollId = randomString()
        val answer = randomString()
        val result = sut.castPollAnswer(messageId, pollId, answer).await()
        // then
        val expectedAnswer = CastPollVoteRequest(VoteData(answerText = answer))
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { castPollVote(messageId, pollId, expectedAnswer) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#removePollVoteInput")
    fun testRemovePollVote(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deletePollVote(any(), any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val pollId = randomString()
        val voteId = randomString()
        val result = sut.removePollVote(messageId, pollId, voteId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deletePollVote(messageId, pollId, voteId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#partialUpdatePollInput")
    fun testPartialUpdatePoll(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePollPartial(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollId = randomString()
        val set = mapOf("name" to "New poll name")
        val unset = listOf("custom_property")
        val result = sut.partialUpdatePoll(pollId, set, unset).await()
        // then
        val expectedRequest = UpdatePollPartialRequest(set = set, unset = unset)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updatePollPartial(pollId, expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#closePollInput")
    fun testClosePoll(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePollPartial(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollId = randomString()
        val result = sut.closePoll(pollId).await()
        // then
        val expectedRequest = UpdatePollPartialRequest(set = mapOf("is_closed" to true), unset = emptyList())
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updatePollPartial(pollId, expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#createPollOptionInput")
    fun testCreatePollOption(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createPollOption(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollId = randomString()
        val option = randomPollOption()
        val result = sut.createPollOption(pollId, option).await()
        // then
        val expectedOption = CreatePollOptionRequest(text = option.text, custom = option.extraData)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { createPollOption(pollId, expectedOption) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updatePollOptionInput")
    fun testUpdatePollOption(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePollOption(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollId = randomString()
        val option = randomPollOption()
        val result = sut.updatePollOption(pollId, option).await()
        // then
        val expectedOption = UpdatePollOptionRequest(
            id = option.id.orEmpty(),
            text = option.text,
            custom = option.extraData,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updatePollOption(pollId, expectedOption) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deletePollOptionInput")
    fun testDeletePollOption(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deletePollOption(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollId = randomString()
        val optionId = randomString()
        val result = sut.deletePollOption(pollId, optionId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deletePollOption(pollId, optionId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#createPollInput")
    fun testCreatePoll(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createPoll(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollConfig = randomPollConfig()
        val result = sut.createPoll(pollConfig).await()
        // then
        val expectedBody = CreatePollRequest(
            name = pollConfig.name,
            description = pollConfig.description,
            options = pollConfig.optionsWithExtraData.map {
                PollOptionInput(
                    text = it.text,
                    custom = it.extraData,
                )
            },
            votingVisibility = when (pollConfig.votingVisibility) {
                VotingVisibility.PUBLIC -> VotingVisibilityDto.Public
                VotingVisibility.ANONYMOUS -> VotingVisibilityDto.Anonymous
            },
            enforceUniqueVote = pollConfig.enforceUniqueVote,
            maxVotesAllowed = pollConfig.maxVotesAllowed,
            allowUserSuggestedOptions = pollConfig.allowUserSuggestedOptions,
            allowAnswers = pollConfig.allowAnswers,
            custom = pollConfig.extraData,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { createPoll(expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updatePollInput")
    fun testUpdatePoll(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePoll(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollId = randomString()
        val name = randomString()
        val description = randomString()
        val options = listOf(randomPollOption())
        val votingVisibility = VotingVisibility.PUBLIC
        val enforceUniqueVote = randomBoolean()
        val maxVotesAllowed = positiveRandomInt()
        val allowUserSuggestedOptions = randomBoolean()
        val allowAnswers = randomBoolean()
        val isClosed = randomBoolean()
        val extraData = randomExtraData(1)
        val request = io.getstream.chat.android.client.api.models.UpdatePollRequest(
            id = pollId,
            name = name,
            description = description,
            options = options,
            votingVisibility = votingVisibility,
            enforceUniqueVote = enforceUniqueVote,
            maxVotesAllowed = maxVotesAllowed,
            allowUserSuggestedOptions = allowUserSuggestedOptions,
            allowAnswers = allowAnswers,
            isClosed = isClosed,
            extraData = extraData,
        )
        val result = sut.updatePoll(request).await()
        // then
        val expectedBody = UpdatePollRequestDto(
            id = pollId,
            name = name,
            description = description,
            options = options.map {
                PollOptionRequest(
                    id = it.id.orEmpty(),
                    text = it.text,
                    custom = it.extraData,
                )
            },
            votingVisibility = VotingVisibilityDto.Public,
            enforceUniqueVote = enforceUniqueVote,
            maxVotesAllowed = maxVotesAllowed,
            allowUserSuggestedOptions = allowUserSuggestedOptions,
            allowAnswers = allowAnswers,
            isClosed = isClosed,
            custom = extraData,
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updatePoll(expectedBody) }
    }

    @Test
    fun `updatePollOption returns a failure when the option has no id`() = runTest {
        // given
        val api = mock<ChatEndpoints>()
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.updatePollOption(randomString(), PollOption(text = randomString())).await()
        // then
        result `should be instance of` Result.Failure::class
        verifyBlocking(api, never()) { updatePollOption(any(), any()) }
    }

    @Test
    fun `updatePoll returns a failure when an option has no id`() = runTest {
        // given
        val api = mock<ChatEndpoints>()
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val request = io.getstream.chat.android.client.api.models.UpdatePollRequest(
            id = randomString(),
            name = randomString(),
            options = listOf(PollOption(text = randomString())),
        )
        val result = sut.updatePoll(request).await()
        // then
        result `should be instance of` Result.Failure::class
        verifyBlocking(api, never()) { updatePoll(any()) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getPollInput")
    fun testGetPoll(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getPoll(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollId = randomString()
        val result = sut.getPoll(pollId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getPoll(pollId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deletePollInput")
    fun testDeletePoll(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deletePoll(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val pollId = randomString()
        val result = sut.deletePoll(pollId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deletePoll(pollId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryPollsInput")
    fun testQueryPolls(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryPolls(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val filter = Filters.neutral()
        val limit = positiveRandomInt()
        val next = randomString()
        val sort = QuerySortByField.descByName<Poll>("created_at")
        val result = sut.queryPolls(filter, limit, next, sort).await()
        // then
        val expectedBody = QueryPollsRequest(
            filter = filter.toMap(),
            limit = limit,
            next = next,
            sort = listOf(SortParamRequest(field = "created_at", direction = -1)),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryPolls(expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryPollVotesInput")
    fun testQueryPollAnswers(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        val pollId = randomString()
        wheneverBlocking { api.queryPollVotes(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val filter = Filters.eq("user_id", "user1")
        val limit = positiveRandomInt()
        val next = randomString()
        val sort = QuerySortByField.descByName<Answer>("created_at")
        val result = sut.queryPollAnswers(pollId, filter, limit, next, sort).await()
        // then
        val expectedBody = QueryPollVotesRequest(
            filter = mapOf("user_id" to "user1", "is_answer" to true),
            limit = limit,
            next = next,
            sort = listOf(SortParamRequest(field = "created_at", direction = -1)),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryPollVotes(pollId, expectedBody) }
    }

    @Test
    fun `queryPollAnswers without a filter queries only answers`() = runTest {
        // given
        val api = mock<ChatEndpoints>()
        val pollId = randomString()
        wheneverBlocking { api.queryPollVotes(any(), any()) }.thenRespond(Mother.randomPollVotesResponse())
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        sut.queryPollAnswers(pollId, filter = null, limit = null, next = null, sort = null).await()
        // then
        val expectedBody = QueryPollVotesRequest(filter = mapOf("is_answer" to true))
        verifyBlocking(api, times(1)) { queryPollVotes(pollId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryPollVotesInput")
    fun testQueryPollVotes(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        val pollId = randomString()
        wheneverBlocking { api.queryPollVotes(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val filter = Filters.neutral()
        val limit = positiveRandomInt()
        val next = randomString()
        val sort = QuerySortByField.descByName<Vote>("created_at")
        val result = sut.queryPollVotes(pollId, filter, limit, next, sort).await()
        // then
        val expectedBody = QueryPollVotesRequest(
            filter = filter.toMap(),
            limit = limit,
            next = next,
            sort = listOf(SortParamRequest(field = "created_at", direction = -1)),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryPollVotes(pollId, expectedBody) }
    }

    @Test
    fun `queryScheduledMessages sends the channel and status filter and maps the page`() = runTest {
        val response = Mother.randomScheduledMessageResponse()
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryScheduledMessages(any()) }.thenRespond(QueryScheduledMessagesResponse(duration = "1ms", scheduledMessages = listOf(response), next = "next-2"))
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.queryScheduledMessages(
            cid = "messaging:123",
            statuses = setOf(ScheduledMessageQueryStatus.Scheduled, ScheduledMessageQueryStatus.Failed),
            limit = 50,
            next = "next-1",
        ).await()

        val expectedBody = QueryScheduledMessagesRequest(
            limit = 50,
            next = "next-1",
            filter = ScheduledMessagesFilter(
                cid = "messaging:123",
                status = listOf(ScheduledMessageQueryStatusDto.Scheduled, ScheduledMessageQueryStatusDto.Failed),
            ),
        )
        verifyBlocking(api, times(1)) { queryScheduledMessages(expectedBody) }
        val page = result.getOrThrow()
        page.scheduledMessages.map { it.id } shouldBeEqualTo listOf(response.id)
        page.next shouldBeEqualTo "next-2"
    }

    @Test
    fun `queryScheduledMessages without a channel or status sends no filter`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryScheduledMessages(any()) }.thenRespond(QueryScheduledMessagesResponse(duration = "1ms"))
        val sut = Fixture().withChatEndpoints(api).get()

        sut.queryScheduledMessages(cid = null, statuses = emptySet(), limit = 100, next = null).await()

        verifyBlocking(api, times(1)) { queryScheduledMessages(QueryScheduledMessagesRequest(limit = 100)) }
    }

    @Test
    fun `queryScheduledMessages fails when the request fails`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryScheduledMessages(any()) }.thenRespond(RetroError<QueryScheduledMessagesResponse>(statusCode = 500).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.queryScheduledMessages(cid = null, statuses = emptySet(), limit = 100, next = null).await()

        result `should be instance of` Result.Failure::class
    }

    @Test
    fun `updateScheduledMessage sends the new content and date and maps the scheduled message`() = runTest {
        val response = Mother.randomScheduledMessageResponse(id = "scheduled-1")
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateScheduledMessage(any(), any()) }.thenRespond(UpdateScheduledMessageResponse(duration = "1ms", scheduledMessage = response))
        val sut = Fixture().withChatEndpoints(api).get()
        val message = Message(id = "scheduled-1", text = "Edited")
        val scheduledAt = randomDate()

        val result = sut.updateScheduledMessage("scheduled-1", message, scheduledAt).await()

        val expectedBody = UpdateScheduledMessageRequest(
            scheduledAt = scheduledAt,
            message = with(DtoMapping(NoOpMessageTransformer, NoOpUserTransformer)) { message.toMessageRequest() },
        )
        verifyBlocking(api, times(1)) { updateScheduledMessage("scheduled-1", expectedBody) }
        result.getOrThrow().id shouldBeEqualTo "scheduled-1"
    }

    @Test
    fun `updateScheduledMessage with only a new date sends no message`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateScheduledMessage(any(), any()) }.thenRespond(
            UpdateScheduledMessageResponse(
                duration = "1ms",
                scheduledMessage = Mother.randomScheduledMessageResponse(),
            ),
        )
        val sut = Fixture().withChatEndpoints(api).get()
        val scheduledAt = randomDate()

        sut.updateScheduledMessage("scheduled-1", message = null, scheduledAt = scheduledAt).await()

        verify(api, times(1))
            .updateScheduledMessage("scheduled-1", UpdateScheduledMessageRequest(scheduledAt = scheduledAt))
    }

    @Test
    fun `updateScheduledMessage fails when the request fails`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateScheduledMessage(any(), any()) }.thenRespond(RetroError<UpdateScheduledMessageResponse>(statusCode = 409).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.updateScheduledMessage("scheduled-1", message = null, scheduledAt = randomDate()).await()

        result `should be instance of` Result.Failure::class
    }

    @Test
    fun `deleteScheduledMessage calls the delete endpoint`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteScheduledMessage(any()) }.thenRespond(
            DeleteScheduledMessageResponse(
                duration = "1ms",
                scheduledMessage = Mother.randomScheduledMessageResponse(),
            ),
        )
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.deleteScheduledMessage("scheduled-1").await()

        verifyBlocking(api, times(1)) { deleteScheduledMessage("scheduled-1") }
        result `should be instance of` Result.Success::class
    }

    @Test
    fun `deleteScheduledMessage fails when the request fails`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteScheduledMessage(any()) }.thenRespond(RetroError<DeleteScheduledMessageResponse>(statusCode = 404).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.deleteScheduledMessage("scheduled-1").await()

        result `should be instance of` Result.Failure::class
    }

    @Test
    fun `sendScheduledMessageNow calls the send now endpoint and maps the scheduled message`() = runTest {
        val response = Mother.randomScheduledMessageResponse(id = "scheduled-1")
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.sendScheduledMessageNow(any()) }.thenRespond(SendScheduledMessageNowResponse(duration = "1ms", scheduledMessage = response))
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.sendScheduledMessageNow("scheduled-1").await()

        verifyBlocking(api, times(1)) { sendScheduledMessageNow("scheduled-1") }
        result.getOrThrow().id shouldBeEqualTo "scheduled-1"
    }

    @Test
    fun `sendScheduledMessageNow fails when the request fails`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.sendScheduledMessageNow(any()) }.thenRespond(RetroError<SendScheduledMessageNowResponse>(statusCode = 400).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        val result = sut.sendScheduledMessageNow("scheduled-1").await()

        result `should be instance of` Result.Failure::class
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#createReminderInput")
    fun testCreateReminder(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createReminder(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val remindAt = randomDate()
        val result = sut.createReminder(messageId, remindAt).await()
        // then
        val expectedBody = CreateReminderRequest(remindAt = remindAt)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { createReminder(messageId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updateReminderInput")
    fun testUpdateReminder(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateReminder(any(), any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val remindAt = randomDate()
        val result = sut.updateReminder(messageId, remindAt).await()
        // then
        val expectedBody = UpdateReminderRequest(remindAt = remindAt)
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { updateReminder(messageId, expectedBody) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteReminderInput")
    fun testDeleteReminder(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteReminder(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val messageId = randomString()
        val result = sut.deleteReminder(messageId).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deleteReminder(messageId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#queryRemindersInput")
    fun testQueryReminders(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryReminders(any()) }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val filter = Filters.neutral()
        val limit = positiveRandomInt()
        val next = randomString()
        val sort = QuerySortByField.descByName<MessageReminder>("created_at")
        val result = sut.queryReminders(filter, limit, next, sort).await()
        // then
        val expectedBody = QueryRemindersRequest(
            filter = filter.toMap(),
            limit = limit,
            next = next,
            sort = listOf(SortParamRequest(field = "created_at", direction = -1)),
        )
        result `should be instance of` expected
        verifyBlocking(api, times(1)) { queryReminders(expectedBody) }
    }

    @Test
    fun testSetUserPushPreference() = runTest {
        // given
        val userId = randomString()
        val level = PushPreferenceLevel.all
        val response = UpsertPushPreferencesResponse(
            duration = randomString(),
            userChannelPreferences = emptyMap(),
            userPreferences = mapOf(userId to PushPreferencesResponse(chatLevel = level.value, disabledUntil = null)),
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePushNotificationPreferences(any()) }.thenRespond(response)
        val sut = Fixture()
            .withCurrentUserId(userId)
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.setUserPushPreference(level).await()
        // then
        val expectedRequest = UpsertPushPreferencesRequest(
            preferences = listOf(
                PushPreferenceInput(
                    channelCid = null,
                    chatLevel = PushPreferenceInput.ChatLevel.fromString(level.value),
                    disabledUntil = null,
                    removeDisable = true,
                ),
            ),
        )
        Assertions.assertInstanceOf(Result.Success::class.java, result)
        verifyBlocking(api, times(1)) { updatePushNotificationPreferences(expectedRequest) }
    }

    @Test
    fun testSnoozeUserPushNotifications() = runTest {
        // given
        val userId = randomString()
        val until = randomDate()
        val response = UpsertPushPreferencesResponse(
            duration = randomString(),
            userChannelPreferences = emptyMap(),
            userPreferences = mapOf(userId to PushPreferencesResponse(chatLevel = null, disabledUntil = until)),
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePushNotificationPreferences(any()) }.thenRespond(response)
        val sut = Fixture()
            .withCurrentUserId(userId)
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.snoozeUserPushNotifications(until).await()
        // then
        val expectedRequest = UpsertPushPreferencesRequest(
            preferences = listOf(
                PushPreferenceInput(
                    channelCid = null,
                    chatLevel = null,
                    disabledUntil = until,
                    removeDisable = null,
                ),
            ),
        )
        Assertions.assertInstanceOf(Result.Success::class.java, result)
        verifyBlocking(api, times(1)) { updatePushNotificationPreferences(expectedRequest) }
    }

    @Test
    fun testSetChannelPushPreference() = runTest {
        // given
        val userId = randomString()
        val cid = randomCID()
        val level = PushPreferenceLevel.mentions
        val response = UpsertPushPreferencesResponse(
            duration = randomString(),
            userChannelPreferences = mapOf(
                userId to mapOf(cid to ChannelPushPreferencesResponse(chatLevel = level.value, disabledUntil = null)),
            ),
            userPreferences = emptyMap(),
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePushNotificationPreferences(any()) }.thenRespond(response)
        val sut = Fixture()
            .withCurrentUserId(userId)
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.setChannelPushPreference(cid, level).await()
        // then
        val expectedRequest = UpsertPushPreferencesRequest(
            preferences = listOf(
                PushPreferenceInput(
                    channelCid = cid,
                    chatLevel = PushPreferenceInput.ChatLevel.fromString(level.value),
                    disabledUntil = null,
                    removeDisable = true,
                ),
            ),
        )
        Assertions.assertInstanceOf(Result.Success::class.java, result)
        verifyBlocking(api, times(1)) { updatePushNotificationPreferences(expectedRequest) }
    }

    @Test
    fun testSnoozeChannelPushNotifications() = runTest {
        // given
        val userId = randomString()
        val cid = randomCID()
        val until = randomDate()
        val response = UpsertPushPreferencesResponse(
            duration = randomString(),
            userChannelPreferences = mapOf(
                userId to mapOf(cid to ChannelPushPreferencesResponse(chatLevel = null, disabledUntil = until)),
            ),
            userPreferences = emptyMap(),
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePushNotificationPreferences(any()) }.thenRespond(response)
        val sut = Fixture()
            .withCurrentUserId(userId)
            .withChatEndpoints(api)
            .get()
        // when
        val result = sut.snoozeChannelPushNotifications(cid, until).await()
        // then
        val expectedRequest = UpsertPushPreferencesRequest(
            preferences = listOf(
                PushPreferenceInput(
                    channelCid = cid,
                    chatLevel = null,
                    disabledUntil = until,
                    removeDisable = null,
                ),
            ),
        )
        Assertions.assertInstanceOf(Result.Success::class.java, result)
        verifyBlocking(api, times(1)) { updatePushNotificationPreferences(expectedRequest) }
    }

    @Test
    fun testSetUserPushSchedule() = runTest {
        val userId = randomString()
        val schedule = PushSchedule(
            timezone = "Europe/Amsterdam",
            quietHours = listOf(
                QuietHoursRule(start = "18:00", end = "09:00", days = QuietHoursDay.weekdays),
                QuietHoursRule(start = "00:00", end = "24:00"),
            ),
        )
        val response = UpsertPushPreferencesResponse(
            duration = randomString(),
            userChannelPreferences = emptyMap(),
            userPreferences = mapOf(
                userId to PushPreferencesResponse(
                    schedule = PushScheduleResponse(
                        timezone = "Europe/Amsterdam",
                        quietHours = listOf(
                            QuietHoursRuleResponse(
                                start = "18:00",
                                end = "09:00",
                                days = listOf("mon", "tue", "wed", "thu", "fri"),
                            ),
                            QuietHoursRuleResponse(start = "00:00", end = "24:00", days = null),
                        ),
                    ),
                ),
            ),
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePushNotificationPreferences(any()) }.thenRespond(response)
        val sut = Fixture().withCurrentUserId(userId).withChatEndpoints(api).get()

        val result = sut.setUserPushSchedule(schedule).await()

        val expectedRequest = UpsertPushPreferencesRequest(
            preferences = listOf(
                PushPreferenceInput(
                    channelCid = null,
                    removeSchedule = true,
                    schedule = PushScheduleInput(
                        timezone = "Europe/Amsterdam",
                        quietHours = listOf(
                            QuietHoursRuleInput(
                                end = "09:00",
                                start = "18:00",
                                days = listOf("mon", "tue", "wed", "thu", "fri"),
                            ),
                            QuietHoursRuleInput(end = "24:00", start = "00:00", days = emptyList()),
                        ),
                    ),
                ),
            ),
        )
        verifyBlocking(api, times(1)) { updatePushNotificationPreferences(expectedRequest) }
        assertEquals(schedule, (result as Result.Success).value.schedule)
    }

    @Test
    fun testRemoveUserPushSchedule() = runTest {
        val userId = randomString()
        val response = UpsertPushPreferencesResponse(
            duration = randomString(),
            userChannelPreferences = emptyMap(),
            userPreferences = mapOf(userId to PushPreferencesResponse(chatLevel = "all")),
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePushNotificationPreferences(any()) }.thenRespond(response)
        val sut = Fixture().withCurrentUserId(userId).withChatEndpoints(api).get()

        val result = sut.removeUserPushSchedule().await()

        val expectedRequest = UpsertPushPreferencesRequest(
            preferences = listOf(PushPreferenceInput(channelCid = null, removeSchedule = true)),
        )
        verifyBlocking(api, times(1)) { updatePushNotificationPreferences(expectedRequest) }
        assertEquals(null, (result as Result.Success).value.schedule)
    }

    @Test
    fun testSetUserChatPreferences() = runTest {
        val userId = randomString()
        val prefs = ChatPreferences(
            directMentions = ChatPreferenceToggle.all,
            channelMentions = ChatPreferenceToggle.none,
            defaultPreference = ChatPreferenceToggle.none,
        )
        val response = UpsertPushPreferencesResponse(
            duration = randomString(),
            userChannelPreferences = emptyMap(),
            userPreferences = mapOf(
                userId to PushPreferencesResponse(
                    chatLevel = null,
                    disabledUntil = null,
                    chatPreferences = ChatPreferencesResponse(
                        directMentions = "all",
                        channelMentions = "none",
                        defaultPreference = "none",
                    ),
                ),
            ),
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePushNotificationPreferences(any()) }.thenRespond(response)
        val sut = Fixture().withCurrentUserId(userId).withChatEndpoints(api).get()

        val result = sut.setUserChatPreferences(prefs).await()

        val expectedRequest = UpsertPushPreferencesRequest(
            preferences = listOf(
                PushPreferenceInput(
                    channelCid = null,
                    chatLevel = null,
                    disabledUntil = null,
                    removeDisable = null,
                    chatPreferences = ChatPreferencesInput(
                        directMentions = ChatPreferencesInput.DirectMentions.All,
                        channelMentions = ChatPreferencesInput.ChannelMentions.None,
                        defaultPreference = ChatPreferencesInput.DefaultPreference.None,
                    ),
                ),
            ),
        )
        Assertions.assertInstanceOf(Result.Success::class.java, result)
        verifyBlocking(api, times(1)) { updatePushNotificationPreferences(expectedRequest) }
    }

    @Test
    fun testSetChannelChatPreferences() = runTest {
        val userId = randomString()
        val cid = randomCID()
        val prefs = ChatPreferences(directMentions = ChatPreferenceToggle.all)
        val response = UpsertPushPreferencesResponse(
            duration = randomString(),
            userChannelPreferences = mapOf(
                userId to mapOf(
                    cid to ChannelPushPreferencesResponse(
                        chatLevel = null,
                        disabledUntil = null,
                    ),
                ),
            ),
            userPreferences = emptyMap(),
        )
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updatePushNotificationPreferences(any()) }.thenRespond(response)
        val sut = Fixture().withCurrentUserId(userId).withChatEndpoints(api).get()

        val result = sut.setChannelChatPreferences(cid, prefs).await()

        val expectedRequest = UpsertPushPreferencesRequest(
            preferences = listOf(
                PushPreferenceInput(
                    channelCid = cid,
                    chatLevel = null,
                    disabledUntil = null,
                    removeDisable = null,
                    chatPreferences = ChatPreferencesInput(
                        directMentions = ChatPreferencesInput.DirectMentions.All,
                    ),
                ),
            ),
        )
        Assertions.assertInstanceOf(Result.Success::class.java, result)
        verifyBlocking(api, times(1)) { updatePushNotificationPreferences(expectedRequest) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updateLiveLocation")
    fun testUpdateLiveLocation(
        location: Location,
        request: UpdateLiveLocationRequest,
        response: SharedLocationResponse,
    ) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateLiveLocation(request) }.thenRespond(response)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()

        val result = sut.updateLiveLocation(location).await()

        assertTrue(result is Result.Success)
        assertEquals(location.copy(createdAt = response.createdAt, updatedAt = response.updatedAt), result.getOrThrow())
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#stopLiveLocation")
    fun testStopLiveLocation(
        location: Location,
        request: UpdateLiveLocationRequest,
        response: SharedLocationResponse,
    ) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateLiveLocation(request) }.thenRespond(response)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()

        val result = sut.stopLiveLocation(location).await()

        assertTrue(result is Result.Success)
        assertEquals(location.copy(createdAt = response.createdAt, updatedAt = response.updatedAt), result.getOrThrow())
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getUnreadCounts")
    fun testGetUnreadCounts(
        model: UnreadCounts,
        dto: WrappedUnreadCountsResponse,
    ) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.unreadCounts() }.thenReturn(dto)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()

        val result = sut.getUnreadCounts().await()

        assertTrue(result is Result.Success)
        assertEquals(model, result.getOrThrow())
    }

    @Test
    fun testWarmUp() = runTest {
        // given
        val api = mock<SyncApi>()
        whenever(api.warmUp()).doReturn(RetroSuccess(randomString().toResponseBody()).toRetrofitCall())
        val sut = Fixture()
            .withSyncApi(api)
            .get()
        // when
        sut.warmUp()
        // then
        verify(api, times(1)).warmUp()
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#createUserGroupResponseInput")
    fun testCreateUserGroup(outcome: Any, expected: KClass<*>) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createUserGroup(any()) }.thenRespond(outcome)
        val sut = Fixture().withChatEndpoints(api).get()

        val name = randomString()
        val id = randomString()
        val description = randomString()
        val teamId = randomString()
        val memberIds = listOf(randomString(), randomString())
        val result = sut.createUserGroup(
            name = name,
            id = id,
            description = description,
            teamId = teamId,
            memberIds = memberIds,
        ).await()

        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            createUserGroup(
                CreateUserGroupRequest(
                    id = id,
                    name = name,
                    description = description,
                    teamId = teamId,
                    memberIds = memberIds,
                ),
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#listUserGroupsResponseInput")
    fun testListUserGroups(outcome: Any, expected: KClass<*>) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking {
            api.listUserGroups(
                limit = anyOrNull(),
                idGt = anyOrNull(),
                createdAtGt = anyOrNull(),
                teamId = anyOrNull(),
            )
        }.thenRespond(outcome)
        val sut = Fixture().withChatEndpoints(api).get()

        val limit = randomInt()
        val idGt = randomString()
        val createdAtGt = randomString()
        val teamId = randomString()
        val result = sut.queryUserGroups(
            limit = limit,
            idGt = idGt,
            createdAtGt = createdAtGt,
            teamId = teamId,
        ).await()

        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            listUserGroups(
                limit = limit,
                idGt = idGt,
                createdAtGt = createdAtGt,
                teamId = teamId,
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#searchUserGroupsResponseInput")
    fun testSearchUserGroups(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking {
            api.searchUserGroups(
                query = any(),
                limit = anyOrNull(),
                teamId = anyOrNull(),
                nameGt = anyOrNull(),
                idGt = anyOrNull(),
            )
        }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val query = randomString()
        val limit = randomInt()
        val teamId = randomString()
        val nameGt = randomString()
        val idGt = randomString()
        val result = sut.searchUserGroups(query, limit, teamId, nameGt, idGt).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            searchUserGroups(
                query = query,
                limit = limit,
                teamId = teamId,
                nameGt = nameGt,
                idGt = idGt,
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#getUserGroupResponseInput")
    fun testGetUserGroup(outcome: Any, expected: KClass<*>) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.getUserGroup(id = any(), teamId = anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture().withChatEndpoints(api).get()

        val id = randomString()
        val teamId = randomString()
        val result = sut.getUserGroup(id = id, teamId = teamId).await()

        result `should be instance of` expected
        verifyBlocking(api, times(1)) { getUserGroup(id = id, teamId = teamId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#updateUserGroupResponseInput")
    fun testUpdateUserGroup(outcome: Any, expected: KClass<*>) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateUserGroup(id = any(), updateUserGroupRequest = any()) }.thenRespond(outcome)
        val sut = Fixture().withChatEndpoints(api).get()

        val id = randomString()
        val name = randomString()
        val description = randomString()
        val teamId = randomString()
        val result = sut.updateUserGroup(
            id = id,
            name = name,
            description = description,
            teamId = teamId,
        ).await()

        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            updateUserGroup(
                id = id,
                updateUserGroupRequest = UpdateUserGroupRequest(name = name, description = description, teamId = teamId),
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#deleteUserGroupInput")
    fun testDeleteUserGroup(outcome: Any, expected: KClass<*>) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.deleteUserGroup(id = any(), teamId = anyOrNull()) }.thenRespond(outcome)
        val sut = Fixture().withChatEndpoints(api).get()

        val id = randomString()
        val teamId = randomString()
        val result = sut.deleteUserGroup(id = id, teamId = teamId).await()

        result `should be instance of` expected
        verifyBlocking(api, times(1)) { deleteUserGroup(id = id, teamId = teamId) }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#addUserGroupMembersResponseInput")
    fun testAddUserGroupMembers(outcome: Any, expected: KClass<*>) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.addUserGroupMembers(id = any(), addUserGroupMembersRequest = any()) }.thenRespond(outcome)
        val sut = Fixture().withChatEndpoints(api).get()

        val id = randomString()
        val memberIds = listOf(randomString(), randomString())
        val asAdmin = randomBoolean()
        val teamId = randomString()
        val result = sut.addUserGroupMembers(
            id = id,
            memberIds = memberIds,
            asAdmin = asAdmin,
            teamId = teamId,
        ).await()

        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            addUserGroupMembers(
                id = id,
                addUserGroupMembersRequest = AddUserGroupMembersRequest(memberIds = memberIds, asAdmin = asAdmin, teamId = teamId),
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#removeUserGroupMembersResponseInput")
    fun testRemoveUserGroupMembers(outcome: Any, expected: KClass<*>) = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.removeUserGroupMembers(id = any(), removeUserGroupMembersRequest = any()) }.thenRespond(outcome)
        val sut = Fixture().withChatEndpoints(api).get()

        val id = randomString()
        val memberIds = listOf(randomString(), randomString())
        val teamId = randomString()
        val result = sut.removeUserGroupMembers(id = id, memberIds = memberIds, teamId = teamId).await()

        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            removeUserGroupMembers(
                id = id,
                removeUserGroupMembersRequest = RemoveUserGroupMembersRequest(memberIds = memberIds, teamId = teamId),
            )
        }
    }

    @ParameterizedTest
    @MethodSource("io.getstream.chat.android.client.api2.MoshiChatApiTestArguments#searchRolesInput")
    fun testSearchRoles(outcome: Any, expected: KClass<*>) = runTest {
        // given
        val api = mock<ChatEndpoints>()
        wheneverBlocking {
            api.searchRoles(
                query = any(),
                limit = anyOrNull(),
                roleType = anyOrNull(),
                includeGlobalRoles = anyOrNull(),
                nameGt = anyOrNull(),
            )
        }.thenRespond(outcome)
        val sut = Fixture()
            .withChatEndpoints(api)
            .get()
        // when
        val query = randomString()
        val limit = randomInt()
        val roleType = RoleType.User
        val includeGlobalRoles = randomBoolean()
        val nameGt = randomString()
        val result = sut.searchRoles(query, limit, roleType, includeGlobalRoles, nameGt).await()
        // then
        result `should be instance of` expected
        verifyBlocking(api, times(1)) {
            searchRoles(
                query = query,
                limit = limit,
                roleType = roleType.value,
                includeGlobalRoles = includeGlobalRoles,
                nameGt = nameGt,
            )
        }
    }

    @Test
    fun `Channel updates send only the member and invite lists they set`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannel(any(), any(), any()) }.thenRespond(RetroError<UpdateChannelResponse>(500).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        sut.updateChannel("messaging", "id", mapOf("name" to "Room"), null).await()
        sut.rejectInvite("messaging", "id").await()
        sut.acceptInvite("messaging", "id", null).await()
        sut.addMembers("messaging", "id", listOf(MemberData("u1")), null, null, null, null).await()
        sut.removeMembers("messaging", "id", listOf("u1"), null, null).await()
        sut.inviteMembers("messaging", "id", listOf("u1"), null, null).await()

        val bodies = argumentCaptor<UpdateChannelRequest>()
        verifyBlocking(api, times(6)) { updateChannel(eq("messaging"), eq("id"), bodies.capture()) }
        // Channel data still sends its own invites and members, as before.
        bodies.allValues.map(::wireBody) shouldBeEqualTo listOf(
            """{"data":{"invites":[],"members":[],"custom":{"name":"Room"}}}""",
            """{"reject_invite":true}""",
            """{"accept_invite":true}""",
            """{"add_members":[{"user_id":"u1","custom":{}}]}""",
            """{"remove_members":["u1"]}""",
            """{"invites":[{"user_id":"u1"}]}""",
        )
    }

    @Test
    fun `A channel truncate leaves member_ids out`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.truncateChannel(any(), any(), any()) }.thenRespond(RetroError<TruncateChannelResponse>(500).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        sut.truncateChannel("messaging", "id", null, hardDelete = false, skipPush = false).await()

        val body = argumentCaptor<TruncateChannelRequest>()
        verifyBlocking(api) { truncateChannel(eq("messaging"), eq("id"), body.capture()) }
        wireBody(body.firstValue) shouldBeEqualTo """{"hard_delete":false,"skip_push":false}"""
    }

    @Test
    fun `Slow mode sends only the cooldown`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannelPartial(any(), any(), any()) }.thenRespond(RetroError<UpdateChannelPartialResponse>(500).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        sut.enableSlowMode("messaging", "id", 10).await()

        val body = argumentCaptor<UpdateChannelPartialRequest>()
        verifyBlocking(api) { updateChannelPartial(eq("messaging"), eq("id"), body.capture()) }
        wireBody(body.firstValue) shouldBeEqualTo """{"set":{"cooldown":10}}"""
    }

    @Test
    fun `A channel query leaves member_custom_include out`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.queryChannels(any(), any()) }.thenRespond(RetroError<QueryChannelsResponse>(500).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()
        sut.setConnection(userId = "u1", connectionId = "connection")

        sut.queryChannels(
            io.getstream.chat.android.client.api.models.QueryChannelsRequest(
                filter = Filters.eq("type", "messaging"),
                limit = 1,
            ),
        ).await()

        val body = argumentCaptor<io.getstream.chat.android.network.models.QueryChannelsRequest>()
        verifyBlocking(api) { queryChannels(eq("connection"), body.capture()) }
        wireBody(body.firstValue) shouldBeEqualTo
            """{"limit":1,"offset":0,"presence":false,"state":true,"watch":true,"sort":[],""" +
            """"filter_conditions":{"type":"messaging"}}"""
    }

    @Test
    fun `An invite accepted with a message sends only its text`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.updateChannel(any(), any(), any()) }.thenRespond(RetroError<UpdateChannelResponse>(500).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        sut.acceptInvite("messaging", "id", "Joined").await()

        val body = argumentCaptor<UpdateChannelRequest>()
        verifyBlocking(api) { updateChannel(eq("messaging"), eq("id"), body.capture()) }
        wireBody(body.firstValue) shouldBeEqualTo """{"accept_invite":true,"message":{"text":"Joined"}}"""
    }

    @Test
    fun `A draft leaves out the message fields it doesn't set`() = runTest {
        val api = mock<ChatEndpoints>()
        wheneverBlocking { api.createDraft(any(), any(), any()) }.thenRespond(RetroError<CreateDraftResponse>(500).toHttpException())
        val sut = Fixture().withChatEndpoints(api).get()

        sut.createDraftMessage("messaging", "id", DraftMessage(id = "d", cid = "messaging:id", text = "Draft")).await()

        val body = argumentCaptor<CreateDraftRequest>()
        verifyBlocking(api) { createDraft(eq("messaging"), eq("id"), body.capture()) }
        wireBody(body.firstValue) shouldBeEqualTo
            """{"message":{"id":"d","show_in_channel":false,"silent":false,"text":"Draft","type":"regular",""" +
            """"attachments":[],"mentioned_users":[],"custom":{}}}"""
    }

    private inline fun <reified T> wireBody(request: T): String =
        Serializer.moshi.adapter(T::class.java).toJson(request)

    private class Fixture {

        private var currentUserId: String = ""
        private var dtoMapping = DtoMapping(
            messageTransformer = NoOpMessageTransformer,
            userTransformer = NoOpUserTransformer,
        )
        private var channelApi: ChannelApi = mock()
        private var moderationV1Api: ModerationV1Api = mock()
        private var syncApi: SyncApi = mock()
        private var fileDownloadApi: FileDownloadApi = mock()
        private var chatEndpoints: ChatEndpoints = mock()
        private var anonymousChatEndpoints: ChatEndpoints = mock()

        private var fileUploader: FileUploader = mock()
        private var fileTransformer: FileTransformer = NoOpFileTransformer

        fun withCurrentUserId(userId: String) = apply {
            this.currentUserId = userId
        }

        fun withChannelApi(channelApi: ChannelApi) = apply {
            this.channelApi = channelApi
        }

        fun withModerationV1Api(moderationV1Api: ModerationV1Api) = apply {
            this.moderationV1Api = moderationV1Api
        }

        fun withSyncApi(syncApi: SyncApi) = apply {
            this.syncApi = syncApi
        }

        fun withFileDownloadApi(fileDownloadApi: FileDownloadApi) = apply {
            this.fileDownloadApi = fileDownloadApi
        }

        fun withChatEndpoints(chatEndpoints: ChatEndpoints) = apply {
            this.chatEndpoints = chatEndpoints
        }

        fun withAnonymousChatEndpoints(anonymousChatEndpoints: ChatEndpoints) = apply {
            this.anonymousChatEndpoints = anonymousChatEndpoints
        }

        fun withFileUploader(fileUploader: FileUploader) = apply {
            this.fileUploader = fileUploader
        }

        fun withFileTransformer(fileTransformer: FileTransformer) = apply {
            this.fileTransformer = fileTransformer
        }

        fun get(): MoshiChatApi {
            val domainMapping = DomainMapping(
                currentUserIdProvider = { currentUserId },
                channelTransformer = NoOpChannelTransformer,
                messageTransformer = NoOpMessageTransformer,
                userTransformer = NoOpUserTransformer,
            )
            return MoshiChatApi(
                domainMapping = DomainMapping(
                    currentUserIdProvider = { currentUserId },
                    channelTransformer = NoOpChannelTransformer,
                    messageTransformer = NoOpMessageTransformer,
                    userTransformer = NoOpUserTransformer,
                    hidesStoredDeclaredCustom = true,
                ),
                v1DomainMapping = domainMapping,
                dtoMapping = dtoMapping,
                fileUploader = fileUploader,
                fileTransformer = fileTransformer,
                channelApi = channelApi,
                v2EventParser = V2EventParser(domainMapping),
                moderationV1Api = moderationV1Api,
                syncApi = syncApi,
                fileDownloadApi = fileDownloadApi,
                chatEndpoints = chatEndpoints,
                anonymousChatEndpoints = anonymousChatEndpoints,
                parser = ParserFactory.createMoshiChatParser(),
                userScope = UserTestScope(testCoroutineExtension.scope),
                coroutineScope = testCoroutineExtension.scope,
            )
        }
    }

    /** Answers with [outcome], throwing it when it's the exception a failed request throws. */
    private fun <T> OngoingStubbing<T>.thenRespond(outcome: Any) =
        thenAnswer { if (outcome is Throwable) throw outcome else outcome }

    companion object {

        @JvmField
        @RegisterExtension
        val testCoroutineExtension = TestCoroutineExtension()
    }
}
