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

import com.squareup.moshi.Json
import io.getstream.chat.android.PrivacySettings
import io.getstream.chat.android.TypingIndicators
import io.getstream.chat.android.client.Mother
import io.getstream.chat.android.client.Mother.randomAppResponseFields
import io.getstream.chat.android.client.Mother.randomAppSettingsResponse
import io.getstream.chat.android.client.Mother.randomBanResponse
import io.getstream.chat.android.client.Mother.randomBlockUsersResponse
import io.getstream.chat.android.client.Mother.randomBlockedUserResponse
import io.getstream.chat.android.client.Mother.randomChannelMemberResponse
import io.getstream.chat.android.client.Mother.randomChannelResponse
import io.getstream.chat.android.client.Mother.randomCommandDto
import io.getstream.chat.android.client.Mother.randomDeviceResponse
import io.getstream.chat.android.client.Mother.randomDownstreamFlagDto
import io.getstream.chat.android.client.Mother.randomDraftPayloadResponse
import io.getstream.chat.android.client.Mother.randomDraftResponse
import io.getstream.chat.android.client.Mother.randomFileUploadConfig
import io.getstream.chat.android.client.Mother.randomFullUserResponse
import io.getstream.chat.android.client.Mother.randomMessageResponse
import io.getstream.chat.android.client.Mother.randomModerationV2Response
import io.getstream.chat.android.client.Mother.randomPollOptionResponseData
import io.getstream.chat.android.client.Mother.randomPollResponseData
import io.getstream.chat.android.client.Mother.randomPollVoteResponseData
import io.getstream.chat.android.client.Mother.randomPollVotesResponse
import io.getstream.chat.android.client.Mother.randomQueryPollsResponse
import io.getstream.chat.android.client.Mother.randomQueryRemindersResponse
import io.getstream.chat.android.client.Mother.randomReactionGroupResponse
import io.getstream.chat.android.client.Mother.randomReactionResponse
import io.getstream.chat.android.client.Mother.randomReadStateResponse
import io.getstream.chat.android.client.Mother.randomRoleDto
import io.getstream.chat.android.client.Mother.randomSearchWarningResponse
import io.getstream.chat.android.client.Mother.randomThreadParticipantDto
import io.getstream.chat.android.client.Mother.randomThreadResponse
import io.getstream.chat.android.client.Mother.randomThreadStateResponse
import io.getstream.chat.android.client.Mother.randomUnreadChannelByTypeDto
import io.getstream.chat.android.client.Mother.randomUnreadChannelDto
import io.getstream.chat.android.client.Mother.randomUnreadDto
import io.getstream.chat.android.client.Mother.randomUnreadThreadDto
import io.getstream.chat.android.client.Mother.randomUserGroupMemberDto
import io.getstream.chat.android.client.Mother.randomUserGroupResponse
import io.getstream.chat.android.client.Mother.randomUserResponse
import io.getstream.chat.android.client.api2.mapping.DomainMappingTest.Companion.toSortDomainArguments
import io.getstream.chat.android.client.extensions.internal.sortedByLastReply
import io.getstream.chat.android.client.parser2.adapters.GENERATED_CHANNEL_EXTRA_DATA_KEYS
import io.getstream.chat.android.client.parser2.adapters.GENERATED_FULL_USER_EXTRA_DATA_KEYS
import io.getstream.chat.android.client.parser2.adapters.GENERATED_MEMBER_EXTRA_DATA_KEYS
import io.getstream.chat.android.client.parser2.adapters.LEGACY_CHANNEL_EXTRA_DATA_KEYS
import io.getstream.chat.android.client.parser2.testdata.ChannelDtoTestData
import io.getstream.chat.android.models.Answer
import io.getstream.chat.android.models.App
import io.getstream.chat.android.models.AppSettings
import io.getstream.chat.android.models.BannedUser
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.ChannelTransformer
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.ChatPreferenceToggle
import io.getstream.chat.android.models.ChatPreferences
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Device
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.FileUploadConfig
import io.getstream.chat.android.models.Flag
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageCollection
import io.getstream.chat.android.models.MessageReminder
import io.getstream.chat.android.models.MessageTransformer
import io.getstream.chat.android.models.Moderation
import io.getstream.chat.android.models.ModerationAction
import io.getstream.chat.android.models.NoOpChannelTransformer
import io.getstream.chat.android.models.NoOpMessageTransformer
import io.getstream.chat.android.models.NoOpUserTransformer
import io.getstream.chat.android.models.Option
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.PushProvider
import io.getstream.chat.android.models.QueryPollAnswersResult
import io.getstream.chat.android.models.QueryPollVotesResult
import io.getstream.chat.android.models.QueryPollsResult
import io.getstream.chat.android.models.QueryRemindersResult
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.ReactionGroup
import io.getstream.chat.android.models.Role
import io.getstream.chat.android.models.SearchWarning
import io.getstream.chat.android.models.Thread
import io.getstream.chat.android.models.ThreadInfo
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
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.models.VotingVisibility
import io.getstream.chat.android.models.querysort.QuerySortByField.Companion.ascByName
import io.getstream.chat.android.models.querysort.QuerySortByField.Companion.descByName
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.chat.android.network.models.Action
import io.getstream.chat.android.network.models.AttachmentTranscriptResponse
import io.getstream.chat.android.network.models.AutomodMode
import io.getstream.chat.android.network.models.ChannelConfigWithInfo
import io.getstream.chat.android.network.models.ChannelMemberResponse
import io.getstream.chat.android.network.models.ChannelModerationBehavior
import io.getstream.chat.android.network.models.ChannelOwnCapability
import io.getstream.chat.android.network.models.ChannelPartialUpdateResponse
import io.getstream.chat.android.network.models.ChannelPushPreferencesResponse
import io.getstream.chat.android.network.models.ChannelResponse
import io.getstream.chat.android.network.models.ChatPreferencesResponse
import io.getstream.chat.android.network.models.CollectionStatus
import io.getstream.chat.android.network.models.DeleteChannelResponse
import io.getstream.chat.android.network.models.DeliveryReceiptsResponse
import io.getstream.chat.android.network.models.EnrichedCollectionResponse
import io.getstream.chat.android.network.models.FullUserResponse
import io.getstream.chat.android.network.models.ImageData
import io.getstream.chat.android.network.models.Images
import io.getstream.chat.android.network.models.MessageResponse
import io.getstream.chat.android.network.models.OwnUserResponse
import io.getstream.chat.android.network.models.PrivacySettingsResponse
import io.getstream.chat.android.network.models.PushLevel
import io.getstream.chat.android.network.models.PushPreferencesResponse
import io.getstream.chat.android.network.models.PushProviderName
import io.getstream.chat.android.network.models.ReadReceiptsResponse
import io.getstream.chat.android.network.models.ReminderResponseData
import io.getstream.chat.android.network.models.SharedLocationResponseData
import io.getstream.chat.android.network.models.SortParamRequest
import io.getstream.chat.android.network.models.TranscriptLanguageResponse
import io.getstream.chat.android.network.models.TruncateChannelResponse
import io.getstream.chat.android.network.models.TypingIndicatorsResponse
import io.getstream.chat.android.network.models.UpdateChannelPartialResponse
import io.getstream.chat.android.network.models.UpdateChannelResponse
import io.getstream.chat.android.network.models.UserMuteResponse
import io.getstream.chat.android.network.models.UserResponse
import io.getstream.chat.android.network.models.UserResponseCommonFields
import io.getstream.chat.android.network.models.UserResponsePrivacyFields
import io.getstream.chat.android.randomBoolean
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomDate
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldNotBeEqualTo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource
import java.util.Date
import io.getstream.chat.android.network.models.ChannelMute as ChannelMuteResponse

@Suppress("LargeClass")
internal class DomainMappingTest {

    @Test
    fun `Message should be transformed after it is mapped`() {
        val transformedMessage = randomMessage()
        val messageTransformer = MessageTransformer { transformedMessage }

        val sut = Fixture()
            .withMessageTransformer(messageTransformer)
            .get()

        val result = with(sut) {
            randomMessageResponse().toDomain()
        }

        assertEquals(transformedMessage, result)
    }

    @Test
    fun `PollResponseData carries its custom data into the domain poll`() {
        // The helper defaults `custom` to empty, so nothing else in the suite notices if the mapper
        // stops carrying it. Every other field of Poll is required, so the compiler guards those.
        val response = randomPollResponseData(
            custom = mapOf("pollKey" to "pollValue", "absent" to null),
        )
        val sut = Fixture().get()

        val poll = with(sut) { response.toDomain() }

        // `absent` is dropped: the domain map does not hold null values.
        assertEquals(mapOf("pollKey" to "pollValue"), poll.extraData)
    }

    @Test
    fun `Message should be transformed with optionals properties after it is mapped`() {
        val transformedMessage = randomMessage()
        val messageTransformer = MessageTransformer { transformedMessage }

        val sut = Fixture()
            .withMessageTransformer(messageTransformer)
            .get()

        val result = with(sut) {
            randomMessageResponse(
                pinnedBy = randomUserResponse(),
                quotedMessage = randomMessageResponse(),
                moderation = randomModerationV2Response(),
                poll = randomPollResponseData(),
                deletedForMe = randomBoolean(),
            ).toDomain()
        }

        assertEquals(transformedMessage, result)
    }

    private val storedDevices = listOf(mapOf("id" to "token", "push_provider" to "firebase"))

    /** Every field non-default: a default would let a mapper that drops it pass. */
    private fun fullyPopulatedOwnUserResponse() = Mother.randomOwnUserResponse(
        id = "jaewoong",
        role = "admin",
        language = "en",
        banned = true,
        invisible = true,
        online = true,
        totalUnreadCount = 7,
        unreadChannels = 3,
        unreadThreads = 2,
        name = "Jaewoong",
        image = "https://example.com/a.png",
        devices = listOf(Mother.randomDeviceResponse()),
        mutes = listOf(Mother.randomUserMuteResponse()),
        channelMutes = listOf(
            io.getstream.chat.android.network.models.ChannelMute(createdAt = randomDate(), updatedAt = randomDate()),
        ),
        teams = listOf("red"),
        custom = mapOf("probe_flair" to "gold"),
    ).copy(
        deactivatedAt = randomDate(),
        lastActive = randomDate(),
        teamsRole = mapOf("red" to "admin"),
        blockedUserIds = listOf("blocked-1"),
        avgResponseTime = 42,
        privacySettings = io.getstream.chat.android.network.models.PrivacySettingsResponse(),
        pushPreferences = io.getstream.chat.android.network.models.PushPreferencesResponse(chatLevel = "all"),
    )

    @Test
    fun `OwnUserResponse is correctly mapped to User`() {
        val response = fullyPopulatedOwnUserResponse()
        val sut = Fixture().get()

        val result = with(sut) { response.toDomain() }

        result.id shouldBeEqualTo "jaewoong"
        result.role shouldBeEqualTo "admin"
        result.language shouldBeEqualTo "en"
        result.name shouldBeEqualTo "Jaewoong"
        result.image shouldBeEqualTo "https://example.com/a.png"
        result.banned shouldBeEqualTo true
        result.invisible shouldBeEqualTo true
        result.online shouldBeEqualTo true
        result.createdAt shouldBeEqualTo response.createdAt
        result.updatedAt shouldBeEqualTo response.updatedAt
        result.deactivatedAt shouldBeEqualTo response.deactivatedAt
        result.lastActive shouldBeEqualTo response.lastActive
        result.totalUnreadCount shouldBeEqualTo 7
        result.unreadChannels shouldBeEqualTo 3
        result.unreadThreads shouldBeEqualTo 2
        result.teams shouldBeEqualTo listOf("red")
        result.teamsRole shouldBeEqualTo mapOf("red" to "admin")
        result.blockedUserIds shouldBeEqualTo listOf("blocked-1")
        result.avgResponseTime shouldBeEqualTo 42L
        result.devices.size shouldBeEqualTo 1
        result.mutes.size shouldBeEqualTo 1
        result.channelMutes.size shouldBeEqualTo 1
        result.privacySettings shouldNotBeEqualTo null
        result.pushPreference shouldNotBeEqualTo null
        result.extraData shouldBeEqualTo mapOf("probe_flair" to "gold")
    }

    @Test
    fun `UserResponseCommonFields is correctly mapped to User`() {
        val response = fullyPopulatedCommonFieldsUser()
        val sut = Fixture().get()

        val result = with(sut) { response.toDomain() }

        assertCommonUserFields(result, response.createdAt, response.updatedAt, response.deactivatedAt, response.lastActive)
        // Not part of this shape, so it stays unset rather than defaulting to false.
        result.invisible shouldBeEqualTo null
    }

    @Test
    fun `UserResponsePrivacyFields is correctly mapped to User`() {
        val common = fullyPopulatedCommonFieldsUser()
        val response = UserResponsePrivacyFields(
            id = common.id, role = common.role, language = common.language, banned = common.banned,
            online = common.online, createdAt = common.createdAt, updatedAt = common.updatedAt,
            name = common.name, image = common.image, teams = common.teams, teamsRole = common.teamsRole,
            blockedUserIds = common.blockedUserIds, avgResponseTime = common.avgResponseTime,
            deactivatedAt = common.deactivatedAt, lastActive = common.lastActive, custom = common.custom,
            invisible = true,
            privacySettings = io.getstream.chat.android.network.models.PrivacySettingsResponse(),
        )
        val sut = Fixture().get()

        val result = with(sut) { response.toDomain() }

        assertCommonUserFields(result, response.createdAt, response.updatedAt, response.deactivatedAt, response.lastActive)
        result.invisible shouldBeEqualTo true
        result.privacySettings shouldNotBeEqualTo null
    }

    /** Every field non-default: a default would let a mapper that drops it pass. */
    private fun fullyPopulatedCommonFieldsUser() = UserResponseCommonFields(
        id = "jaewoong",
        role = "admin",
        language = "en",
        banned = true,
        online = true,
        createdAt = randomDate(),
        updatedAt = randomDate(),
        deactivatedAt = randomDate(),
        lastActive = randomDate(),
        name = "Jaewoong",
        image = "https://example.com/a.png",
        teams = listOf("red"),
        teamsRole = mapOf("red" to "admin"),
        blockedUserIds = listOf("blocked-1"),
        avgResponseTime = 42,
        // The devices copy older clients stored in custom data, which v2 payloads carry.
        custom = mapOf(
            "probe_flair" to "gold",
            "devices" to listOf(
                mapOf(
                    "id" to "token-1",
                    "push_provider" to "firebase",
                    "push_provider_name" to "chat-android-firebase",
                ),
            ),
        ),
    )

    @Suppress("LongParameterList")
    private fun assertCommonUserFields(
        result: User,
        createdAt: Date,
        updatedAt: Date,
        deactivatedAt: Date?,
        lastActive: Date?,
    ) {
        result.id shouldBeEqualTo "jaewoong"
        result.role shouldBeEqualTo "admin"
        result.language shouldBeEqualTo "en"
        result.banned shouldBeEqualTo true
        result.online shouldBeEqualTo true
        result.name shouldBeEqualTo "Jaewoong"
        result.image shouldBeEqualTo "https://example.com/a.png"
        result.createdAt shouldBeEqualTo createdAt
        result.updatedAt shouldBeEqualTo updatedAt
        result.deactivatedAt shouldBeEqualTo deactivatedAt
        result.lastActive shouldBeEqualTo lastActive
        result.teams shouldBeEqualTo listOf("red")
        result.teamsRole shouldBeEqualTo mapOf("red" to "admin")
        result.blockedUserIds shouldBeEqualTo listOf("blocked-1")
        result.avgResponseTime shouldBeEqualTo 42L
        // The stored devices copy holds push tokens: dropped from both the typed field and the custom data.
        result.devices shouldBeEqualTo emptyList()
        result.extraData shouldBeEqualTo mapOf("probe_flair" to "gold")
    }

    @Test
    fun `MessageResponse is correctly mapped to Message`() {
        val messageId = randomString()
        val fallbackChannelInfo = ChannelInfo(cid = randomCID(), id = randomString(), type = randomString())
        val response = fullyPopulatedMessageResponse(messageId)
        val sut = Fixture().get()

        val result = with(sut) { response.toDomain(fallbackChannelInfo) }

        result shouldBeEqualTo expectedMessage(sut, response, fallbackChannelInfo)
    }

    /** Every field carries a non-default value: a default would let a mapper that drops it pass. */
    private fun fullyPopulatedMessageResponse(
        messageId: String,
    ): io.getstream.chat.android.network.models.MessageResponse =
        Mother.randomMessageResponse(
            id = messageId,
            attachments = listOf(Mother.randomAttachment()),
            latestReactions = listOf(Mother.randomReactionResponse(messageId = messageId)),
            ownReactions = listOf(Mother.randomReactionResponse(messageId = messageId)),
            reactionCounts = mapOf("like" to 2),
            reactionScores = mapOf("like" to 3),
            reactionGroups = mapOf("like" to Mother.randomReactionGroupResponse()),
            mentionedUsers = listOf(Mother.randomUserResponse()),
            mentionedGroups = listOf(Mother.randomUserGroupResponse()),
            mentionedRoles = listOf("admin"),
            mentionedHere = true,
            mentionedChannel = true,
            threadParticipants = listOf(Mother.randomUserResponse()),
            restrictedVisibility = listOf("jaewoong"),
            quotedMessage = Mother.randomMessageResponse(quotedMessage = null, member = null),
            pinned = true,
            pinnedBy = Mother.randomUserResponse(),
            shadowed = true,
            silent = true,
            showInChannel = true,
            deletedForMe = true,
            i18n = mapOf("en" to "hello"),
            moderation = Mother.randomModerationV2Response(),
            poll = Mother.randomPollResponseData(),
            member = Mother.randomChannelMemberPartialResponse(),
            mentionedChannelMembers = mapOf("jaewoong" to Mother.randomChannelMemberPartialResponse()),
            // Nullable dates are pinned non-null: a null would let a dropped assignment pass.
            pinnedAt = randomDate(),
            pinExpires = randomDate(),
            deletedAt = randomDate(),
            messageTextUpdatedAt = randomDate(),
            reminder = ReminderResponseData(
                channelCid = randomCID(),
                createdAt = randomDate(),
                messageId = messageId,
                updatedAt = randomDate(),
                userId = randomString(),
                remindAt = randomDate(),
            ),
            sharedLocation = SharedLocationResponseData(
                channelCid = randomCID(),
                createdAt = randomDate(),
                createdByDeviceId = randomString(),
                latitude = 1.5,
                longitude = 2.5,
                messageId = messageId,
                updatedAt = randomDate(),
                userId = randomString(),
                endAt = randomDate(),
            ),
            custom = mapOf("flair" to "gold"),
            collectionRefs = listOf("movies:dune", "movies:gone"),
            collections = COLLECTION_RESPONSES,
        )

    private fun expectedMessage(
        sut: DomainMapping,
        response: io.getstream.chat.android.network.models.MessageResponse,
        fallbackChannelInfo: ChannelInfo,
    ): Message =
        with(sut) {
            Message(
                id = response.id,
                cid = response.cid,
                text = response.text,
                html = response.html,
                type = response.type,
                createdAt = response.createdAt,
                // The mapper takes the later of the message and its poll.
                updatedAt = listOfNotNull(response.updatedAt, response.poll?.updatedAt).maxBy { it.time },
                deletedAt = response.deletedAt,
                command = response.command,
                parentId = response.parentId,
                channelInfo = fallbackChannelInfo,
                attachments = response.attachments.map { it.toDomain() },
                latestReactions = response.latestReactions.map { it.toDomain() },
                ownReactions = response.ownReactions.map { it.toDomain() },
                reactionCounts = response.reactionCounts.toMutableMap(),
                reactionScores = response.reactionScores.toMutableMap(),
                reactionGroups = response.reactionGroups.orEmpty().mapValues { it.value.toDomain(it.key) },
                mentionedUsers = response.mentionedUsers.map { it.toDomain() },
                mentionedGroups = response.mentionedGroups.orEmpty().map { it.toDomain() },
                mentionedRoles = response.mentionedRoles.orEmpty(),
                mentionedHere = true,
                mentionedChannel = true,
                threadParticipants = response.threadParticipants.orEmpty().map { it.toDomain() },
                restrictedVisibility = listOf("jaewoong"),
                replyCount = response.replyCount,
                deletedReplyCount = response.deletedReplyCount,
                replyMessageId = response.quotedMessageId,
                replyTo = response.quotedMessage?.toDomain(fallbackChannelInfo),
                pinned = true,
                pinnedAt = response.pinnedAt,
                pinExpires = response.pinExpires,
                pinnedBy = response.pinnedBy?.toDomain(),
                messageTextUpdatedAt = response.messageTextUpdatedAt,
                shadowed = true,
                silent = true,
                showInChannel = true,
                deletedForMe = true,
                i18n = mapOf("en" to "hello"),
                user = response.user.toDomain(),
                moderation = response.moderation?.toDomain(),
                moderationDetails = null,
                poll = response.poll?.toDomain(),
                reminder = response.reminder?.toReminderInfoDomain(),
                sharedLocation = response.sharedLocation?.toDomain(),
                channelRole = response.member?.channelRole,
                member = response.member?.toDomain(),
                mentionedChannelMembers = response.mentionedChannelMembers.orEmpty()
                    .mapValues { (_, member) -> member.toDomain() },
                extraData = mutableMapOf("flair" to "gold", "restricted_visibility" to listOf("jaewoong")),
                collectionRefs = listOf("movies:dune", "movies:gone"),
                collections = EXPECTED_COLLECTIONS,
            )
        }

    @Test
    fun `SharedLocationResponseData is correctly mapped to Location`() {
        // Literal values rather than references: asserting against the same mapper would pass
        // even if a field were dropped, since both sides would change together.
        val endAt = randomDate()
        val createdAt = Date(1000)
        val updatedAt = Date(2000)
        val response = SharedLocationResponseData(
            channelCid = "messaging:general",
            createdAt = createdAt,
            createdByDeviceId = "device-1",
            latitude = 1.5,
            longitude = 2.5,
            messageId = "message-1",
            updatedAt = updatedAt,
            userId = "jaewoong",
            endAt = endAt,
        )
        val sut = Fixture().get()

        val result = with(sut) { response.toDomain() }

        result shouldBeEqualTo Location(
            cid = "messaging:general",
            messageId = "message-1",
            userId = "jaewoong",
            latitude = 1.5,
            longitude = 2.5,
            deviceId = "device-1",
            endAt = endAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    @Test
    fun `MessageResponse drops reactions the backend attached from another message`() {
        // The mapper filters latest/own reactions by message id (see the StreamHandsOff note).
        // Without a foreign reaction in the fixture the filter is a no-op and deleting it passes.
        val messageId = randomString()
        val response = Mother.randomMessageResponse(
            id = messageId,
            latestReactions = listOf(
                Mother.randomReactionResponse(messageId = messageId, type = "like"),
                Mother.randomReactionResponse(messageId = "some-other-message", type = "wave"),
            ),
            ownReactions = listOf(Mother.randomReactionResponse(messageId = "some-other-message")),
        )
        val sut = Fixture().get()

        val result = with(sut) { response.toDomain() }

        result.latestReactions.map { it.type } shouldBeEqualTo listOf("like")
        result.ownReactions shouldBeEqualTo emptyList()
    }

    @Test
    fun `MessageResponse maps the quoted message`() {
        // expectedMessage() builds replyTo with the mapper under test, so it verifies nothing.
        val quoted = Mother.randomMessageResponse(quotedMessage = null, member = null, text = "quoted text")
        val response = Mother.randomMessageResponse(quotedMessage = quoted, quotedMessageId = quoted.id)
        val sut = Fixture().get()

        val result = with(sut) { response.toDomain() }

        result.replyMessageId shouldBeEqualTo quoted.id
        result.replyTo?.id shouldBeEqualTo quoted.id
        result.replyTo?.text shouldBeEqualTo "quoted text"
    }

    @Test
    fun `MessageResponse promotes V1 moderation out of custom and off extraData`() {
        val response = Mother.randomMessageResponse(
            custom = mapOf(
                "moderation_details" to mapOf(
                    "original_text" to "bad text",
                    "action" to "MESSAGE_RESPONSE_ACTION_BOUNCE",
                    "error_msg" to "blocked",
                ),
                "flair" to "gold",
            ),
        )
        val sut = Fixture().get()

        val result = with(sut) { response.toDomain() }

        result.moderationDetails?.originalText shouldBeEqualTo "bad text"
        result.moderationDetails?.errorMsg shouldBeEqualTo "blocked"
        // Promoted to the typed field, so it must not also surface as custom data.
        result.extraData shouldBeEqualTo mapOf("flair" to "gold")
    }

    @Test
    fun `DraftResponse is correctly mapped to DraftMessage`() {
        val draftMessageResponse = randomDraftResponse(
            message = randomDraftPayloadResponse(
                custom = mapOf("command" to "giphy", "args" to "cat", "flair" to "gold"),
                // Pinned rather than random: an empty list or a default flag would let a mapper
                // that drops the field pass.
                attachments = listOf(Mother.randomAttachment()),
                mentionedUsers = listOf(randomUserResponse()),
                silent = true,
                showInChannel = true,
                collectionRefs = listOf("movies:dune"),
            ),
        )
        val sut = Fixture()
            .get()
        val expectedMappedDraftMessage = with(sut) {
            DraftMessage(
                id = draftMessageResponse.message.id,
                cid = draftMessageResponse.channelCid,
                text = draftMessageResponse.message.text,
                parentId = draftMessageResponse.parentMessage?.id,
                replyMessage = draftMessageResponse.quotedMessage?.toDomain(),
                attachments = draftMessageResponse.message.attachments?.map { it.toDomain() }.orEmpty(),
                mentionedUsersIds = draftMessageResponse.message.mentionedUsers?.map { it.id }.orEmpty(),
                extraData = mapOf("flair" to "gold"),
                silent = true,
                showInChannel = true,
                command = "giphy",
                args = "cat",
                createdAt = draftMessageResponse.createdAt,
                mentionedUsers = draftMessageResponse.message.mentionedUsers?.map { it.toDomain() }.orEmpty(),
                collectionRefs = listOf("movies:dune"),
            )
        }

        val result = with(sut) {
            draftMessageResponse.toDomain()
        }

        assertEquals(expectedMappedDraftMessage, result)
    }

    @Test
    fun `DraftResponse without command custom data maps to a plain DraftMessage`() {
        val draftMessageResponse = randomDraftResponse(
            message = randomDraftPayloadResponse(custom = mapOf("flair" to "gold")),
        )
        val sut = Fixture().get()

        val result = with(sut) { draftMessageResponse.toDomain() }

        assertNull(result.command)
        assertNull(result.args)
        assertEquals(mapOf("flair" to "gold"), result.extraData)
    }

    @Test
    fun `User should be transformed after it is mapped`() {
        val transformedUser = randomUser()
        val userTransformer = UserTransformer { transformedUser }

        val sut = Fixture()
            .withUserTransformer(userTransformer)
            .get()

        val result = with(sut) {
            Mother.randomUserResponseCommonFields().toDomain()
        }

        assertEquals(transformedUser, result)
    }

    @Test
    fun `Channel should be transformed after it is mapped`() {
        val transformedChannel = randomChannel()
        val channelTransformer = ChannelTransformer { transformedChannel }

        val sut = Fixture()
            .withChannelTransformer(channelTransformer)
            .get()

        val result = with(sut) {
            randomChannelResponse().toDomain()
        }

        assertEquals(transformedChannel, result)
    }

    @Test
    fun `Partially updated channel should be transformed after it is mapped`() {
        val channelTransformer = ChannelTransformer { it.copy(name = "${it.name} (transformed)") }

        val sut = Fixture()
            .withChannelTransformer(channelTransformer)
            .get()

        val result = with(sut) { channelPartialUpdateResponse().toDomain() }

        assertEquals("Channel name (transformed)", result.name)
    }

    @Test
    fun `ChannelPartialUpdateResponse promotes name and image out of custom and keeps disabled in extraData`() {
        val sut = Fixture().get()

        val result = with(sut) { channelPartialUpdateResponse().toDomain() }

        assertEquals("Channel name", result.name)
        assertEquals("image.png", result.image)
        assertEquals(true, result.disabled)
        assertEquals(mapOf("group" to "current", "disabled" to true), result.extraData)
    }

    @Test
    fun `ChannelPartialUpdateResponse without name, image or team maps them to empty values`() {
        val sut = Fixture().get()

        val result = with(sut) { channelPartialUpdateResponse().copy(custom = emptyMap(), team = null).toDomain() }

        assertEquals("", result.name)
        assertEquals("", result.image)
        assertEquals("", result.team)
    }

    @Test
    fun `ChannelPartialUpdateResponse keeps the last message time of the event`() {
        val lastMessageAt = randomDate()
        val sut = Fixture().get()

        val result = with(sut) { channelPartialUpdateResponse().copy(lastMessageAt = lastMessageAt).toDomain() }

        assertEquals(lastMessageAt, result.lastMessageAt)
    }

    private fun channelPartialUpdateResponse() = ChannelPartialUpdateResponse(
        cid = "messaging:123",
        createdAt = Date(),
        disabled = true,
        frozen = false,
        id = "123",
        type = "messaging",
        updatedAt = Date(),
        custom = mapOf("name" to "Channel name", "image" to "image.png", "group" to "current"),
    )

    @Test
    fun `ChannelResponse promotes name and image out of custom and keeps the rest as extraData`() {
        val channelResponse = randomChannelResponse(
            custom = mapOf(
                "name" to "channelName",
                "image" to "channelImage",
                "customKey" to "customValue",
                "nullKey" to null,
            ),
        )
        val sut = Fixture().get()

        val channel = with(sut) { channelResponse.toDomain() }

        assertEquals("channelName", channel.name)
        assertEquals("channelImage", channel.image)
        assertEquals(
            mapOf<String, Any>("customKey" to "customValue"),
            channel.extraData - GENERATED_CHANNEL_EXTRA_DATA_KEYS - LEGACY_CHANNEL_EXTRA_DATA_KEYS,
        )
    }

    @Test
    fun `ChannelResponse is correctly mapped to Channel`() {
        val channelResponse = ChannelDtoTestData.channelResponse
        val sut = Fixture().get()

        val channel = with(sut) { channelResponse.toDomain() }

        assertEquals(channelResponse.id, channel.id)
        assertEquals(channelResponse.type, channel.type)
        assertEquals(channelResponse.frozen, channel.frozen)
        assertEquals(channelResponse.createdAt, channel.createdAt)
        assertEquals(channelResponse.updatedAt, channel.updatedAt)
        assertEquals(channelResponse.memberCount, channel.memberCount)
        assertEquals(setOf("connect-events", "pin-message"), channel.ownCapabilities)
        assertEquals(channelResponse.hidden, channel.hidden)
        assertEquals(channelResponse.hideMessagesBefore, channel.hiddenMessagesBefore)
        assertEquals(with(sut) { channelResponse.config?.toDomain() }, channel.config)
    }

    @Test
    fun `ChannelResponse adds the declared fields v1 also keeps in custom, in their wire shape`() {
        val channelResponse = Mother.randomChannelResponse(custom = mapOf("color" to "teal")).copy(
            disabled = true,
            hidden = false,
            truncatedAt = Date(4_000),
            muted = null,
            truncatedBy = null,
        )
        val sut = Fixture().get()

        val channel = with(sut) { channelResponse.toDomain() }

        channel.extraData["color"] shouldBeEqualTo "teal"
        channel.extraData["disabled"] shouldBeEqualTo true
        channel.extraData["hidden"] shouldBeEqualTo false
        channel.extraData["truncated_at"] shouldBeEqualTo "1970-01-01T00:00:04.000Z"
        channel.extraData.containsKey("muted") shouldBeEqualTo false
    }

    @Test
    fun `MessageResponse adds the declared fields v1 also keeps in custom, in their wire shape`() {
        val messageResponse = Mother.randomMessageResponse().copy(
            custom = mapOf("color" to "teal"),
            imageLabels = mapOf("i.png" to listOf("cat")),
            mml = "<mml/>",
            pollId = "p1",
            restrictedVisibility = listOf("filip"),
            mentionedGroupIds = listOf("g1"),
        )
        val sut = Fixture().hidingStoredDeclaredCustom().get()

        val message = with(sut) { messageResponse.toDomain() }

        message.extraData["color"] shouldBeEqualTo "teal"
        message.extraData["image_labels"] shouldBeEqualTo mapOf("i.png" to listOf("cat"))
        message.extraData["mml"] shouldBeEqualTo "<mml/>"
        message.extraData["poll_id"] shouldBeEqualTo "p1"
        message.extraData["restricted_visibility"] shouldBeEqualTo listOf("filip")
        message.extraData["mentioned_group_ids"] shouldBeEqualTo listOf("g1")
    }

    @Test
    fun `On v2, ChannelMemberResponse adds the declared fields v1 also keeps in custom, in their wire shape`() {
        val memberResponse = Mother.randomChannelMemberResponse().copy(
            custom = mapOf("color" to "teal"),
            deletedAt = Date(4_000),
            deletedMessages = listOf("m1"),
            isModerator = true,
            role = "admin",
            userId = "filip",
        )
        val sut = Fixture().hidingStoredDeclaredCustom().get()

        val member = with(sut) { memberResponse.toDomain() }

        member.extraData["color"] shouldBeEqualTo "teal"
        member.extraData["deleted_at"] shouldBeEqualTo "1970-01-01T00:00:04.000Z"
        member.extraData["deleted_messages"] shouldBeEqualTo listOf("m1")
        member.extraData["is_moderator"] shouldBeEqualTo true
        member.extraData["role"] shouldBeEqualTo "admin"
        member.extraData["user_id"] shouldBeEqualTo "filip"
    }

    @Test
    fun `ChannelResponse keeps the custom value of a declared field over the typed one`() {
        val channelResponse = Mother.randomChannelResponse(custom = mapOf("hidden" to "from-custom")).copy(hidden = true)
        val sut = Fixture().get()

        val channel = with(sut) { channelResponse.toDomain() }

        channel.extraData["hidden"] shouldBeEqualTo "from-custom"
    }

    @Test
    fun `The hidden custom names are the fields each response model declares`() {
        USER_HIDDEN_CUSTOM_KEYS shouldBeEqualTo jsonNames<UserResponse>() - "custom" + USER_RECORD_ONLY_KEYS
        FULL_USER_HIDDEN_CUSTOM_KEYS shouldBeEqualTo jsonNames<FullUserResponse>() - "custom" + USER_RECORD_ONLY_KEYS
        CHANNEL_HIDDEN_CUSTOM_KEYS shouldBeEqualTo jsonNames<ChannelResponse>() - "custom"
        MEMBER_HIDDEN_CUSTOM_KEYS shouldBeEqualTo jsonNames<ChannelMemberResponse>() - "custom"
        MESSAGE_HIDDEN_CUSTOM_KEYS shouldBeEqualTo
            jsonNames<MessageResponse>() - setOf("custom", "collections", "collection_refs") + "channel"
        OWN_USER_HIDDEN_CUSTOM_KEYS shouldBeEqualTo jsonNames<OwnUserResponse>() - "custom" + USER_RECORD_ONLY_KEYS
        EVENT_USER_HIDDEN_CUSTOM_KEYS shouldBeEqualTo
            jsonNames<UserResponsePrivacyFields>() - "custom" + USER_RECORD_ONLY_KEYS
        EVENT_USER_HIDDEN_CUSTOM_KEYS.containsAll(jsonNames<UserResponseCommonFields>() - "custom") shouldBeEqualTo true
    }

    private inline fun <reified T> jsonNames(): Set<String> = T::class.java.declaredConstructors
        .filterNot { it.isSynthetic }
        .maxBy { it.parameterCount }
        .parameterAnnotations
        .flatMap { annotations -> annotations.filterIsInstance<Json>().map { it.name } }
        .toSet()

    @Test
    fun `On v2, a channel's custom value stored under a declared name gives way to the field, present or not`() {
        val channelResponse = Mother.randomChannelResponse(
            custom = mapOf("hidden" to true, "muted" to true, "color" to "teal"),
        ).copy(hidden = false, muted = null)
        val sut = Fixture().hidingStoredDeclaredCustom().get()

        val channel = with(sut) { channelResponse.toDomain() }

        channel.extraData["hidden"] shouldBeEqualTo false
        channel.extraData.containsKey("muted") shouldBeEqualTo false
        channel.extraData["color"] shouldBeEqualTo "teal"
    }

    @Test
    fun `On v2, a user's custom value stored under a declared name gives way to the field, present or not`() {
        val custom = mapOf(
            "shadow_banned" to false,
            "ban_expires" to "2030-01-01T00:00:00Z",
            "deleted_at" to "2030-01-01T00:00:00Z",
            // A copy older clients stored by sending the whole user back as custom data.
            "banned" to true,
            "color" to "teal",
        )
        val sut = Fixture().hidingStoredDeclaredCustom().get()

        val fullUser = with(sut) {
            Mother.randomFullUserResponse(custom = custom)
                .copy(shadowBanned = true, banExpires = null, deletedAt = null)
                .toDomain()
        }
        val user = with(sut) { Mother.randomUserResponse().copy(custom = custom, deletedAt = null).toDomain() }

        fullUser.extraData["shadow_banned"] shouldBeEqualTo true
        fullUser.extraData.containsKey("ban_expires") shouldBeEqualTo false
        fullUser.extraData.containsKey("deleted_at") shouldBeEqualTo false
        fullUser.extraData["color"] shouldBeEqualTo "teal"
        fullUser.extraData.containsKey("banned") shouldBeEqualTo false
        user.extraData.containsKey("deleted_at") shouldBeEqualTo false
        user.extraData.containsKey("banned") shouldBeEqualTo false
        user.extraData["color"] shouldBeEqualTo "teal"
    }

    @Test
    fun `On v2, a member's custom value stored under a declared name gives way to the field, present or not`() {
        val memberResponse = Mother.randomChannelMemberResponse().copy(
            custom = mapOf("is_moderator" to true, "deleted_at" to "2030-01-01T00:00:00Z", "color" to "teal"),
            isModerator = false,
            deletedAt = null,
        )
        val sut = Fixture().hidingStoredDeclaredCustom().get()

        val member = with(sut) { memberResponse.toDomain() }

        member.extraData["is_moderator"] shouldBeEqualTo false
        member.extraData.containsKey("deleted_at") shouldBeEqualTo false
        member.extraData["color"] shouldBeEqualTo "teal"
    }

    @Test
    fun `On v2, an app's own custom data named collections stays in the extra data of a message`() {
        val custom = mapOf("collections" to listOf("summer"), "collection_refs" to "app-value")
        val messageResponse = Mother.randomMessageResponse(custom = custom)
        val sut = Fixture().hidingStoredDeclaredCustom().get()

        val message = with(sut) { messageResponse.toDomain() }

        message.extraData["collections"] shouldBeEqualTo listOf("summer")
        message.extraData["collection_refs"] shouldBeEqualTo "app-value"
        message.collections shouldBeEqualTo emptyMap()
        message.collectionRefs shouldBeEqualTo emptyList()
    }

    @Test
    fun `On v2, a message's custom value stored under a declared name gives way to the field, present or not`() {
        val messageResponse = Mother.randomMessageResponse(
            custom = mapOf(
                // Copies older clients stored by sending the whole message back as custom data.
                "image_labels" to mapOf("old.png" to emptyList<String>()),
                "draft" to mapOf("message" to mapOf("text" to "stale")),
                "channel" to mapOf("id" to "stale"),
                "color" to "teal",
            ),
        ).copy(imageLabels = mapOf("new.png" to listOf("nudity")), draft = null)
        val sut = Fixture().hidingStoredDeclaredCustom().get()

        val message = with(sut) { messageResponse.toDomain() }

        message.extraData["image_labels"] shouldBeEqualTo mapOf("new.png" to listOf("nudity"))
        message.extraData.containsKey("draft") shouldBeEqualTo false
        message.extraData.containsKey("channel") shouldBeEqualTo false
        message.extraData["color"] shouldBeEqualTo "teal"
    }

    @Test
    fun `ChannelResponse maps every field onto the Channel`() {
        val creator = Mother.randomUserResponse()
        val member = Mother.randomChannelMemberResponse()
        val response = ChannelResponse(
            cid = "messaging:general",
            id = "general",
            type = "messaging",
            createdAt = Date(1_000),
            updatedAt = Date(2_000),
            deletedAt = Date(3_000),
            truncatedAt = Date(4_000),
            lastMessageAt = Date(5_000),
            hideMessagesBefore = Date(6_000),
            disabled = true,
            frozen = true,
            blocked = true,
            hidden = true,
            memberCount = 7,
            messageCount = 8,
            cooldown = 9,
            team = "team-a",
            filterTags = listOf("tag-a", "tag-b"),
            members = listOf(member),
            ownCapabilities = listOf(ChannelOwnCapability.SendMessage),
            config = ChannelDtoTestData.channelResponse.config,
            createdBy = creator,
            custom = mapOf("name" to "General", "image" to "https://example.com/g.png", "color" to "teal"),
        )
        val sut = Fixture().get()

        val channel = with(sut) { response.toDomain() }

        assertEquals("general", channel.id)
        assertEquals("messaging", channel.type)
        assertEquals("General", channel.name)
        assertEquals("https://example.com/g.png", channel.image)
        assertEquals(Date(1_000), channel.createdAt)
        assertEquals(Date(2_000), channel.updatedAt)
        assertEquals(Date(3_000), channel.deletedAt)
        assertEquals(Date(4_000), channel.truncatedAt)
        assertEquals(Date(5_000), channel.lastMessageAt)
        assertEquals(Date(6_000), channel.hiddenMessagesBefore)
        assertEquals(true, channel.disabled)
        assertEquals(true, channel.frozen)
        assertEquals(true, channel.blocked)
        assertEquals(true, channel.hidden)
        assertEquals(7, channel.memberCount)
        assertEquals(8, channel.messageCount)
        assertEquals(9, channel.cooldown)
        assertEquals("team-a", channel.team)
        assertEquals(listOf("tag-a", "tag-b"), channel.filterTags)
        assertEquals(listOf(member.user!!.id), channel.members.map { it.user.id })
        assertEquals(setOf("send-message"), channel.ownCapabilities)
        assertEquals(with(sut) { response.config?.toDomain() }, channel.config)
        assertEquals(creator.id, channel.createdBy.id)
        assertEquals(
            mapOf<String, Any>("color" to "teal"),
            channel.extraData - GENERATED_CHANNEL_EXTRA_DATA_KEYS - LEGACY_CHANNEL_EXTRA_DATA_KEYS,
        )
    }

    @Test
    fun `ChannelResponse maps truncated_by and the auto-translation settings and keeps them in extraData`() {
        val truncator = Mother.randomUserResponse()
        val response = randomChannelResponse().copy(
            truncatedBy = truncator,
            autoTranslationEnabled = true,
            autoTranslationLanguage = " fr, de,,fr ",
        )
        val sut = Fixture().get()

        val channel = with(sut) { response.toDomain() }

        assertEquals(truncator.id, channel.truncatedBy?.id)
        assertTrue(channel.autoTranslationEnabled)
        // Parsed the way the backend reads it: trimmed, without empty or duplicate entries, in order.
        assertEquals(listOf("fr", "de"), channel.autoTranslationLanguages.toList())
        assertTrue(channel.extraData.keys.containsAll(setOf("truncated_by", "auto_translation_enabled")))
    }

    @Test
    fun `ChannelResponse maps active_member_count and hides a custom value stored under its name`() {
        val response = randomChannelResponse(custom = mapOf("active_member_count" to 99)).copy(activeMemberCount = 6)
        val sut = Fixture().hidingStoredDeclaredCustom().get()

        val channel = with(sut) { response.toDomain() }

        assertEquals(6, channel.activeMemberCount)
        assertFalse(channel.extraData.containsKey("active_member_count"))
    }

    @Test
    fun `ChannelResponse without a config maps to the default Config`() {
        val channelResponse = randomChannelResponse().copy(config = null)
        val sut = Fixture().get()

        val channel = with(sut) { channelResponse.toDomain() }

        channel.config shouldBeEqualTo Config()
    }

    @Test
    fun `ChannelResponse maps the channel state to properties and keeps it in extraData`() {
        val channelResponse = ChannelDtoTestData.channelResponse
        val sut = Fixture().get()

        val channel = with(sut) { channelResponse.toDomain() }

        channel.disabled shouldBeEqualTo true
        channel.blocked shouldBeEqualTo true
        channel.truncatedAt shouldBeEqualTo Date(1591787071588)
        channel.hidden shouldBeEqualTo true
        channel.hiddenMessagesBefore shouldBeEqualTo Date(1591787071588)
        // Still reachable through extraData, matching the hand-written channel path.
        channel.extraData["disabled"] shouldBeEqualTo true
        channel.extraData["blocked"] shouldBeEqualTo true
        channel.extraData["truncated_at"] shouldBeEqualTo "2020-06-10T11:04:31.588Z"
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("channelMutationResponseArguments")
    fun `Channel mutation responses map the channel and its members`(
        @Suppress("UNUSED_PARAMETER") name: String,
        toDomain: (DomainMapping, ChannelResponse?, List<ChannelMemberResponse>) -> Channel?,
        topLevelMembers: Boolean,
    ) {
        val nested = randomChannelMemberResponse()
        val topLevel = randomChannelMemberResponse()
        val channelResponse = randomChannelResponse().copy(members = listOf(nested))
        val sut = Fixture().get()

        val channel = toDomain(sut, channelResponse, listOf(topLevel))

        val expectedMembers = with(sut) { listOf(if (topLevelMembers) topLevel.toDomain() else nested.toDomain()) }
        assertEquals(with(sut) { channelResponse.toDomain() }.copy(members = expectedMembers), channel)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("channelMutationResponseArguments")
    fun `Channel mutation responses without a channel map to null`(
        @Suppress("UNUSED_PARAMETER") name: String,
        toDomain: (DomainMapping, ChannelResponse?, List<ChannelMemberResponse>) -> Channel?,
        @Suppress("UNUSED_PARAMETER") topLevelMembers: Boolean,
    ) {
        assertNull(toDomain(Fixture().get(), null, listOf(randomChannelMemberResponse())))
    }

    @Test
    fun `ChannelResponse is correctly mapped to ChannelInfo`() {
        val channelResponse = ChannelDtoTestData.channelResponse
        val sut = Fixture().get()

        val channelInfo = with(sut) { channelResponse.toChannelInfo() }

        assertEquals(
            ChannelInfo(
                cid = channelResponse.cid,
                id = channelResponse.id,
                memberCount = 2,
                name = "channelName",
                type = channelResponse.type,
                image = "channelImage",
            ),
            channelInfo,
        )
    }

    @Test
    fun `ChannelConfigWithInfo is correctly mapped to Config`() {
        val response = alternatingConfigResponse()
        val sut = Fixture().get()

        val config = with(sut) { response.toDomain() }

        val commands = with(sut) { response.commands.map { it.toDomain() } }
        assertEquals(expectedAlternatingConfig(commands), config)
    }

    /**
     * Every value differs from the [Config] default it maps onto, so a field the mapper fails to map
     * lands on its default and the comparison notices. Alternating values is not enough: a value that
     * happens to equal the default hides a dropped mapping.
     */
    private fun alternatingConfigResponse(): ChannelConfigWithInfo =
        ChannelConfigWithInfo(
            createdAt = Date(1000),
            updatedAt = Date(2000),
            name = "messaging",
            typingEvents = false,
            readEvents = false,
            deliveryEvents = false,
            connectEvents = false,
            search = false,
            reactions = false,
            replies = false,
            quotes = false,
            mutes = false,
            uploads = false,
            urlEnrichment = false,
            customEvents = true,
            pushNotifications = false,
            reminders = true,
            countMessages = true,
            skipLastMsgUpdateForSystemMsgs = true,
            polls = true,
            messageRetention = "retention",
            maxMessageLength = 500,
            automod = AutomodMode.AI,
            automodBehavior = ChannelModerationBehavior.Flag,
            blocklistBehavior = ChannelModerationBehavior.Block,
            pushLevel = PushLevel.Mentions,
            commands = listOf(randomCommandDto(name = "giphy")),
            userMessageReminders = true,
            sharedLocations = true,
            markMessagesPending = true,
            scheduledMessagesMaxPerChannel = 10,
            scheduledMessagesMaxPerUser = 100,
            scheduledMessagesMaxLeadTimeSeconds = 10368000,
            scheduledMessagesMinLeadTimeSeconds = 60,
            markTypes = listOf("played"),
            voiceTranscription = true,
            messageEditWindow = 600,
            messageDeleteWindow = 3600,
        )

    private fun expectedAlternatingConfig(commands: List<Command>): Config =
        Config(
            createdAt = Date(1000),
            updatedAt = Date(2000),
            name = "messaging",
            typingEventsEnabled = false,
            readEventsEnabled = false,
            deliveryEventsEnabled = false,
            connectEventsEnabled = false,
            searchEnabled = false,
            isReactionsEnabled = false,
            isThreadEnabled = false,
            muteEnabled = false,
            uploadsEnabled = false,
            urlEnrichmentEnabled = false,
            customEventsEnabled = true,
            pushNotificationsEnabled = false,
            skipLastMsgUpdateForSystemMsgs = true,
            pollsEnabled = true,
            messageRetention = "retention",
            maxMessageLength = 500,
            automod = "AI",
            automodBehavior = "flag",
            blocklistBehavior = "block",
            pushLevel = "mentions",
            commands = commands,
            messageRemindersEnabled = true,
            sharedLocationsEnabled = true,
            markMessagesPending = true,
            quotesEnabled = false,
            scheduledMessagesMaxPerChannel = 10,
            scheduledMessagesMaxPerUser = 100,
            scheduledMessagesMaxLeadTimeSeconds = 10368000,
            scheduledMessagesMinLeadTimeSeconds = 60,
            markTypes = listOf("played"),
            voiceTranscription = true,
            messageEditWindow = 600,
            messageDeleteWindow = 3600,
        )

    @Test
    fun `GetApplicationResponse is correctly mapped to AppSettings`() {
        val response = randomAppSettingsResponse(
            app = randomAppResponseFields(
                name = "app-name",
                fileUploadConfig = randomFileUploadConfig(
                    allowedFileExtensions = listOf(".png"),
                    allowedMimeTypes = listOf("image/png"),
                    blockedFileExtensions = listOf(".exe"),
                    blockedMimeTypes = listOf("application/x-msdownload"),
                    sizeLimit = 1024,
                ),
                imageUploadConfig = randomFileUploadConfig(
                    allowedFileExtensions = listOf(".jpg"),
                    allowedMimeTypes = listOf("image/jpeg"),
                    blockedFileExtensions = listOf(".gif"),
                    blockedMimeTypes = listOf("image/gif"),
                    sizeLimit = 2048,
                ),
            ),
        )
        val sut = Fixture().get()
        val expected = AppSettings(
            app = App(
                name = "app-name",
                fileUploadConfig = FileUploadConfig(
                    allowedFileExtensions = listOf(".png"),
                    allowedMimeTypes = listOf("image/png"),
                    blockedFileExtensions = listOf(".exe"),
                    blockedMimeTypes = listOf("application/x-msdownload"),
                    sizeLimitInBytes = 1024,
                ),
                imageUploadConfig = FileUploadConfig(
                    allowedFileExtensions = listOf(".jpg"),
                    allowedMimeTypes = listOf("image/jpeg"),
                    blockedFileExtensions = listOf(".gif"),
                    blockedMimeTypes = listOf("image/gif"),
                    sizeLimitInBytes = 2048,
                ),
            ),
        )

        with(sut) {
            assertEquals(expected, response.toDomain())
        }
    }

    @ParameterizedTest
    @ValueSource(ints = [0, -1])
    fun `GetApplicationResponse with a non-positive size limit falls back to the default`(sizeLimit: Int) {
        val response = randomAppSettingsResponse(
            app = randomAppResponseFields(
                fileUploadConfig = randomFileUploadConfig(sizeLimit = sizeLimit),
                imageUploadConfig = randomFileUploadConfig(sizeLimit = sizeLimit),
            ),
        )
        val sut = Fixture().get()

        val appSettings = with(sut) { response.toDomain() }

        assertEquals(
            AppSettings.DEFAULT_SIZE_LIMIT_IN_BYTES,
            appSettings.app.fileUploadConfig.sizeLimitInBytes,
        )
        assertEquals(
            AppSettings.DEFAULT_SIZE_LIMIT_IN_BYTES,
            appSettings.app.imageUploadConfig.sizeLimitInBytes,
        )
    }

    @Test
    fun `ReactionGroupResponse is correctly mapped to ReactionGroup`() {
        val reactionGroupResponse = randomReactionGroupResponse()
        val sut = Fixture().get()
        val type = randomString()
        val reactionGroup = with(sut) {
            reactionGroupResponse.toDomain(type)
        }
        val expected = ReactionGroup(
            type = type,
            count = reactionGroupResponse.count,
            sumScore = reactionGroupResponse.sumScores,
            firstReactionAt = reactionGroupResponse.firstReactionAt,
            lastReactionAt = reactionGroupResponse.lastReactionAt,
        )
        assertEquals(expected, reactionGroup)
    }

    @Test
    fun `Attachment is correctly mapped, recovering the fields the spec does not declare`() {
        val attachment = Mother.randomAttachment(
            type = "file",
            custom = mapOf(
                // Undeclared numbers arrive untyped, so file_size is a Double here.
                "file_size" to 2048.0,
                "image" to "https://example.com/i.png",
                "mime_type" to "image/png",
                "name" to "i.png",
                "sentinel" to "keep-me",
            ),
        )
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.fileSize shouldBeEqualTo 2048
        domain.image shouldBeEqualTo "https://example.com/i.png"
        domain.mimeType shouldBeEqualTo "image/png"
        domain.name shouldBeEqualTo "i.png"
        // Recovered into their own fields, so they must not also linger under their wire names.
        domain.extraData shouldBeEqualTo mapOf("sentinel" to "keep-me")
    }

    @Test
    fun `Attachment maps the voice transcript`() {
        val attachment = Mother.randomAttachment(type = "voiceRecording").copy(
            voiceTranscript = AttachmentTranscriptResponse(
                text = "Running late",
                languages = listOf(TranscriptLanguageResponse(code = "en"), TranscriptLanguageResponse(code = "it")),
                status = "completed",
            ),
        )
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.voiceTranscript shouldBeEqualTo VoiceTranscript(
            status = VoiceTranscriptStatus.COMPLETED,
            text = "Running late",
            languages = listOf(TranscriptLanguage(code = "en"), TranscriptLanguage(code = "it")),
        )
        domain.extraData.containsKey("voice_transcript") shouldBeEqualTo false
    }

    @ParameterizedTest
    @MethodSource("voiceTranscriptStatuses")
    fun `Attachment maps the voice transcript status`(wire: String, expected: VoiceTranscriptStatus) {
        val attachment = Mother.randomAttachment(type = "voiceRecording").copy(
            voiceTranscript = AttachmentTranscriptResponse(status = wire),
        )
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.voiceTranscript?.status shouldBeEqualTo expected
    }

    @Test
    fun `Attachment maps a voice transcript without a status to completed`() {
        val attachment = Mother.randomAttachment(type = "voiceRecording").copy(
            voiceTranscript = AttachmentTranscriptResponse(text = "Running late"),
        )
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.voiceTranscript?.status shouldBeEqualTo VoiceTranscriptStatus.COMPLETED
    }

    @Test
    fun `Attachment maps a voice transcript with an error and without a status to failed`() {
        val attachment = Mother.randomAttachment(type = "voiceRecording").copy(
            voiceTranscript = AttachmentTranscriptResponse(error = "too_large"),
        )
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.voiceTranscript?.status shouldBeEqualTo VoiceTranscriptStatus.FAILED
    }

    @ParameterizedTest
    @MethodSource("voiceTranscriptErrors")
    fun `Attachment maps the voice transcript error`(wire: String, expected: VoiceTranscriptError) {
        val attachment = Mother.randomAttachment(type = "voiceRecording").copy(
            voiceTranscript = AttachmentTranscriptResponse(error = wire, status = "failed"),
        )
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.voiceTranscript?.error shouldBeEqualTo expected
    }

    @Test
    fun `Attachment without a voice transcript maps it to null`() {
        val attachment = Mother.randomAttachment(type = "voiceRecording")
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.voiceTranscript shouldBeEqualTo null
    }

    @Test
    fun `Attachment keeps the giphy map the UI reads`() {
        val giphy = mapOf("original" to mapOf("url" to "https://giphy.com/o.gif", "width" to "480"))
        val attachment = Mother.randomAttachment(type = "giphy", custom = mapOf("giphy" to giphy))
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.extraData["giphy"] shouldBeEqualTo giphy
    }

    @Test
    fun `Attachment reads the typed fields into extraData when custom data lacks them`() {
        // v2 sends these only as typed fields; the domain holds them in extraData, in their wire shape.
        val url = "https://giphy.com/h.gif"
        val image = ImageData(frames = "1", height = "200", size = "100", url = url, width = "320")
        val attachment = Mother.randomAttachment(type = "giphy", custom = emptyMap()).copy(
            authorIcon = null,
            color = "red",
            footer = null,
            footerIcon = null,
            pretext = null,
            actions = listOf(Action(name = "image_action", text = "Send", type = "button", value = "send")),
            fields = emptyList(),
            giphy = Images(image, image, image, image, image, image, image),
        )
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        val imageMap = mapOf("frames" to "1", "height" to "200", "size" to "100", "url" to url, "width" to "320")
        domain.extraData["color"] shouldBeEqualTo "red"
        domain.extraData["actions"] shouldBeEqualTo listOf(
            mapOf("name" to "image_action", "text" to "Send", "type" to "button", "value" to "send"),
        )
        (domain.extraData["giphy"] as Map<*, *>)["fixed_height"] shouldBeEqualTo imageMap
        domain.extraData.containsKey("fields") shouldBeEqualTo false
    }

    @Test
    fun `Attachment prefers the custom data over the typed fields`() {
        val attachment = Mother.randomAttachment(type = "file", custom = mapOf("color" to "blue")).copy(color = "red")
        val sut = Fixture().get()

        val domain = with(sut) { attachment.toDomain() }

        domain.extraData["color"] shouldBeEqualTo "blue"
    }

    @Test
    fun `UserResponse is correctly mapped to User`() {
        val userResponse = UserResponse(
            id = "userId",
            role = "admin",
            language = "pt",
            banned = true,
            online = true,
            createdAt = Date(1000),
            updatedAt = Date(2000),
            lastActive = Date(3000),
            deactivatedAt = Date(4000),
            name = "Padme",
            image = "image.png",
            teams = listOf("red"),
            teamsRole = mapOf("red" to "moderator"),
            blockedUserIds = listOf("blocked"),
            avgResponseTime = 42,
            custom = mapOf("birthland" to "Polis Massa", "absent" to null),
        )
        val sut = Fixture().get()

        val user = with(sut) { userResponse.toDomain() }

        val expected = User(
            id = "userId",
            role = "admin",
            name = "Padme",
            image = "image.png",
            language = "pt",
            banned = true,
            online = true,
            createdAt = Date(1000),
            updatedAt = Date(2000),
            lastActive = Date(3000),
            deactivatedAt = Date(4000),
            teams = listOf("red"),
            teamsRole = mapOf("red" to "moderator"),
            blockedUserIds = listOf("blocked"),
            // The response carries an Int, the domain a Long.
            avgResponseTime = 42L,
            // `absent` is dropped: the domain map does not hold null values.
            extraData = mapOf("birthland" to "Polis Massa"),
        )
        assertEquals(expected, user)
    }

    @Test
    fun `UserMuteResponse is correctly mapped to Mute`() {
        val muteResponse = UserMuteResponse(
            createdAt = Date(1000),
            updatedAt = Date(2000),
            expires = Date(3000),
            user = randomUserResponse(id = "muter"),
            target = randomUserResponse(id = "muted"),
        )
        val sut = Fixture().get()

        val mute = with(sut) { muteResponse.toDomain() }

        assertEquals("muter", mute.user?.id)
        assertEquals("muted", mute.target?.id)
        assertEquals(Date(1000), mute.createdAt)
        assertEquals(Date(2000), mute.updatedAt)
        assertEquals(Date(3000), mute.expires)
    }

    @Test
    fun `UserMuteResponse without users is mapped to a Mute without users`() {
        val muteResponse = UserMuteResponse(createdAt = Date(1000), updatedAt = Date(2000))
        val sut = Fixture().get()

        val mute = with(sut) { muteResponse.toDomain() }

        assertNull(mute.user)
        assertNull(mute.target)
        assertNull(mute.expires)
    }

    @Test
    fun `ChannelMute is correctly mapped to the domain channel mute`() {
        val muteResponse = ChannelMuteResponse(
            createdAt = Date(1000),
            updatedAt = Date(2000),
            expires = Date(3000),
            user = randomUserResponse(id = "muter"),
            channel = randomChannelResponse(id = "c1", type = "messaging"),
        )
        val sut = Fixture().get()

        val mute = with(sut) { muteResponse.toDomain() }

        assertEquals("muter", mute.user?.id)
        assertEquals("c1", mute.channel?.id)
        assertEquals(Date(1000), mute.createdAt)
        assertEquals(Date(3000), mute.expires)
    }

    @Test
    fun `ChannelMute without a user or channel is mapped without them`() {
        val muteResponse = ChannelMuteResponse(createdAt = Date(1000), updatedAt = Date(2000))
        val sut = Fixture().get()

        val mute = with(sut) { muteResponse.toDomain() }

        assertNull(mute.user)
        assertNull(mute.channel)
    }

    @Test
    fun `PrivacySettingsResponse maps each setting it carries`() {
        val response = PrivacySettingsResponse(
            typingIndicators = TypingIndicatorsResponse(enabled = true),
            deliveryReceipts = DeliveryReceiptsResponse(enabled = false),
            readReceipts = ReadReceiptsResponse(enabled = true),
        )
        val sut = Fixture().get()

        val settings = with(sut) { response.toDomain() }

        assertEquals(true, settings.typingIndicators?.enabled)
        assertEquals(false, settings.deliveryReceipts?.enabled)
        assertEquals(true, settings.readReceipts?.enabled)
    }

    @Test
    fun `PrivacySettingsResponse leaves absent settings null`() {
        val sut = Fixture().get()

        val settings = with(sut) { PrivacySettingsResponse().toDomain() }

        assertNull(settings.typingIndicators)
        assertNull(settings.deliveryReceipts)
        assertNull(settings.readReceipts)
    }

    @Test
    fun `FullUserResponse is correctly mapped to User`() {
        val userResponse = FullUserResponse(
            id = "userId",
            role = "admin",
            language = "pt",
            banned = true,
            invisible = true,
            online = true,
            shadowBanned = false,
            totalUnreadCount = 7,
            unreadChannels = 3,
            unreadCount = 7,
            unreadThreads = 2,
            createdAt = Date(1000),
            updatedAt = Date(2000),
            lastActive = Date(3000),
            deactivatedAt = Date(4000),
            name = "Padme",
            image = "image.png",
            teams = listOf("red"),
            teamsRole = mapOf("red" to "moderator"),
            blockedUserIds = listOf("blocked"),
            avgResponseTime = 42,
            devices = listOf(randomDeviceResponse(id = "device")),
            mutes = listOf(UserMuteResponse(createdAt = Date(5000), updatedAt = Date(6000))),
            channelMutes = listOf(ChannelMuteResponse(createdAt = Date(7000), updatedAt = Date(8000))),
            privacySettings = PrivacySettingsResponse(typingIndicators = TypingIndicatorsResponse(enabled = true)),
            custom = mapOf("birthland" to "Polis Massa", "absent" to null),
        )
        val sut = Fixture().get()

        val user = with(sut) { userResponse.toDomain() }

        val expected = User(
            id = "userId",
            role = "admin",
            name = "Padme",
            image = "image.png",
            language = "pt",
            banned = true,
            invisible = true,
            online = true,
            createdAt = Date(1000),
            updatedAt = Date(2000),
            lastActive = Date(3000),
            deactivatedAt = Date(4000),
            totalUnreadCount = 7,
            unreadChannels = 3,
            unreadThreads = 2,
            teams = listOf("red"),
            teamsRole = mapOf("red" to "moderator"),
            blockedUserIds = listOf("blocked"),
            // The response carries an Int, the domain a Long.
            avgResponseTime = 42L,
            devices = with(sut) { userResponse.devices.map { it.toDomain() } },
            mutes = with(sut) { userResponse.mutes.map { it.toDomain() } },
            channelMutes = with(sut) { userResponse.channelMutes.map { it.toDomain() } },
            privacySettings = PrivacySettings(typingIndicators = TypingIndicators(enabled = true)),
            // `absent` is dropped: the domain map does not hold null values.
            extraData = mutableMapOf("birthland" to "Polis Massa", "shadow_banned" to false),
        )
        assertEquals(expected, user)
    }

    @Test
    fun `FullUserResponse without a name or image is mapped to empty strings`() {
        val userResponse = randomFullUserResponse().copy(name = null, image = null)
        val sut = Fixture().get()

        val user = with(sut) { userResponse.toDomain() }

        assertEquals("", user.name)
        assertEquals("", user.image)
    }

    @Test
    fun `FullUserResponse custom data is mapped to extraData without its null values`() {
        val userResponse = randomFullUserResponse(custom = mapOf("customKey" to "customValue", "nullKey" to null))
        val sut = Fixture().get()

        val user = with(sut) { userResponse.toDomain() }

        assertEquals(mapOf<String, Any>("customKey" to "customValue"), user.extraData - GENERATED_FULL_USER_EXTRA_DATA_KEYS)
    }

    @Test
    fun `UserResponse drops the devices copy stored in custom data`() {
        val userResponse = randomUserResponse().copy(custom = mapOf("devices" to storedDevices, "flair" to "gold"))
        val sut = Fixture().get()

        val user = with(sut) { userResponse.toDomain() }

        user.extraData shouldBeEqualTo mapOf("flair" to "gold")
    }

    @Test
    fun `FullUserResponse drops the devices copy stored in custom data`() {
        val userResponse = randomFullUserResponse(custom = mapOf("devices" to storedDevices, "flair" to "gold"))
        val sut = Fixture().get()

        val user = with(sut) { userResponse.toDomain() }

        (user.extraData - GENERATED_FULL_USER_EXTRA_DATA_KEYS) shouldBeEqualTo mapOf("flair" to "gold")
    }

    @Test
    fun `OwnUserResponse drops the devices copy stored in custom data`() {
        val response = Mother.randomOwnUserResponse(custom = mapOf("devices" to storedDevices, "flair" to "gold"))
        val sut = Fixture().get()

        val user = with(sut) { response.toDomain() }

        user.extraData shouldBeEqualTo mapOf("flair" to "gold")
    }

    @Test
    fun `UserResponse without a name or image is mapped to empty strings`() {
        val userResponse = randomUserResponse()
        val sut = Fixture().get()

        val user = with(sut) { userResponse.toDomain() }

        user.name shouldBeEqualTo ""
        user.image shouldBeEqualTo ""
        user.teamsRole shouldBeEqualTo emptyMap()
        user.avgResponseTime shouldBeEqualTo null
    }

    @Test
    fun `User mapped from a UserResponse should be transformed`() {
        val transformedUser = randomUser()
        val sut = Fixture()
            .withUserTransformer(UserTransformer { transformedUser })
            .get()

        val result = with(sut) { randomUserResponse().toDomain() }

        assertEquals(transformedUser, result)
    }

    @Test
    fun `ChannelMemberResponse is correctly mapped to Member`() {
        val memberResponse = randomChannelMemberResponse()
        val sut = Fixture().get()

        val member = with(sut) { memberResponse.toDomain() }

        val expected = Member(
            user = with(sut) { memberResponse.user!!.toDomain() },
            createdAt = memberResponse.createdAt,
            updatedAt = memberResponse.updatedAt,
            isInvited = memberResponse.invited,
            inviteAcceptedAt = memberResponse.inviteAcceptedAt,
            inviteRejectedAt = memberResponse.inviteRejectedAt,
            shadowBanned = memberResponse.shadowBanned,
            banned = memberResponse.banned,
            channelRole = memberResponse.channelRole,
            notificationsMuted = memberResponse.notificationsMuted,
            status = memberResponse.status,
            banExpires = memberResponse.banExpires,
            pinnedAt = memberResponse.pinnedAt,
            archivedAt = memberResponse.archivedAt,
            extraData = mapOf("user_id" to memberResponse.userId!!),
        )
        assertEquals(expected, member)
    }

    @Test
    fun `ChannelMemberResponse maps deleted_at to deletedAt and keeps it in extraData`() {
        val memberResponse = randomChannelMemberResponse().copy(deletedAt = Date(9_000))
        val sut = Fixture().get()

        val member = with(sut) { memberResponse.toDomain() }

        assertEquals(Date(9_000), member.deletedAt)
        assertTrue(member.extraData.containsKey("deleted_at"))
    }

    @Test
    fun `ChannelMemberResponse without a user is mapped to a Member holding the transformed user id`() {
        val memberResponse = randomChannelMemberResponse().copy(user = null)
        val sut = Fixture()
            .withUserTransformer { it.copy(name = "transformed ${it.id}") }
            .get()

        val member = with(sut) { memberResponse.toDomain() }

        val userId = memberResponse.userId.orEmpty()
        assertEquals(User(id = userId, name = "transformed $userId"), member.user)
    }

    @Test
    fun `ThreadParticipant without a user is mapped to the transformed user id`() {
        val participantDto = randomThreadParticipantDto(userId = "user1", user = null)
        val sut = Fixture()
            .withUserTransformer { it.copy(name = "transformed ${it.id}") }
            .get()

        val participant = with(sut) { participantDto.toDomain() }

        assertEquals(User(id = "user1", name = "transformed user1"), participant.user)
    }

    @Test
    fun `ChannelMemberResponse custom data is mapped to extraData without its null values`() {
        val memberResponse = randomChannelMemberResponse()
            .copy(custom = mapOf("customKey" to "customValue", "nullKey" to null))
        val sut = Fixture().get()

        val member = with(sut) { memberResponse.toDomain() }

        assertEquals(mapOf<String, Any>("customKey" to "customValue"), member.extraData - GENERATED_MEMBER_EXTRA_DATA_KEYS)
    }

    @Test
    @Suppress("LongMethod")
    fun `PollResponseData is correctly mapped to Poll`() {
        val options = listOf(
            randomPollOptionResponseData(
                custom = mapOf("optionKey" to "optionValue"),
                textI18n = mapOf("language" to "en", "it_text" to "Opzione"),
            ),
            randomPollOptionResponseData(),
        )
        val ownVote = randomPollVoteResponseData(user = randomUserResponse())
        val otherVote = randomPollVoteResponseData(user = randomUserResponse())
        val answer = randomPollVoteResponseData(
            isAnswer = true,
            answerText = randomString(),
            answerTextI18n = mapOf("language" to "en", "it_text" to "Risposta"),
        )
        val pollDto = randomPollResponseData(
            custom = mapOf("pollKey" to "pollValue"),
            nameI18n = mapOf("language" to "en", "it_text" to "Nome"),
            descriptionI18n = mapOf("language" to "en", "it_text" to "Descrizione"),
            options = options,
            ownVotes = listOf(ownVote),
            latestAnswers = listOf(answer),
            latestVotesByOption = mapOf(
                options[0].id to listOf(ownVote),
                options[1].id to listOf(otherVote),
            ),
        )
        val sut = Fixture().get()
        val poll = with(sut) { pollDto.toDomain() }
        val expected = Poll(
            id = pollDto.id,
            name = pollDto.name,
            description = pollDto.description,
            options = listOf(
                Option(
                    id = options[0].id,
                    text = options[0].text,
                    extraData = mapOf("optionKey" to "optionValue"),
                    textI18n = mapOf("language" to "en", "it_text" to "Opzione"),
                ),
                Option(options[1].id, options[1].text, emptyMap()),
            ),
            votingVisibility = VotingVisibility.PUBLIC,
            enforceUniqueVote = pollDto.enforceUniqueVote,
            maxVotesAllowed = pollDto.maxVotesAllowed,
            allowUserSuggestedOptions = pollDto.allowUserSuggestedOptions,
            allowAnswers = pollDto.allowAnswers,
            voteCount = pollDto.voteCount,
            voteCountsByOption = pollDto.voteCountsByOption,
            votes = listOf(
                Vote(
                    id = ownVote.id,
                    pollId = ownVote.pollId,
                    optionId = ownVote.optionId,
                    createdAt = ownVote.createdAt,
                    updatedAt = ownVote.updatedAt,
                    user = with(sut) { ownVote.user?.toDomain() },
                ),
                Vote(
                    id = otherVote.id,
                    pollId = otherVote.pollId,
                    optionId = otherVote.optionId,
                    createdAt = otherVote.createdAt,
                    updatedAt = otherVote.updatedAt,
                    user = with(sut) { otherVote.user?.toDomain() },
                ),
            ),
            ownVotes = listOf(
                Vote(
                    id = ownVote.id,
                    pollId = ownVote.pollId,
                    optionId = ownVote.optionId,
                    createdAt = ownVote.createdAt,
                    updatedAt = ownVote.updatedAt,
                    user = with(sut) { ownVote.user?.toDomain() },
                ),
            ),
            createdAt = pollDto.createdAt,
            updatedAt = pollDto.updatedAt,
            closed = pollDto.isClosed ?: false,
            answersCount = pollDto.answersCount,
            answers = listOf(
                Answer(
                    id = answer.id,
                    pollId = answer.pollId,
                    text = answer.answerText ?: "",
                    createdAt = answer.createdAt,
                    updatedAt = answer.updatedAt,
                    user = with(sut) { answer.user?.toDomain() },
                    textI18n = mapOf("language" to "en", "it_text" to "Risposta"),
                ),
            ),
            createdBy = with(sut) { pollDto.createdBy?.toDomain() },
            extraData = mapOf("pollKey" to "pollValue"),
            nameI18n = mapOf("language" to "en", "it_text" to "Nome"),
            descriptionI18n = mapOf("language" to "en", "it_text" to "Descrizione"),
        )
        assertEquals(expected, poll)
    }

    @Test
    fun `PollResponseData keeps the own answer among the answers`() {
        val latestAnswer = randomPollVoteResponseData(isAnswer = true, answerText = randomString())
        val ownAnswer = randomPollVoteResponseData(isAnswer = true, answerText = randomString())
        val ownVote = randomPollVoteResponseData(isAnswer = false)
        val pollDto = randomPollResponseData(
            latestAnswers = listOf(latestAnswer, ownAnswer),
            ownVotes = listOf(ownVote, ownAnswer),
        )
        val olderOwnAnswer = randomPollVoteResponseData(isAnswer = true, answerText = randomString())
        val pollWithOlderOwnAnswer = randomPollResponseData(
            latestAnswers = listOf(latestAnswer),
            ownVotes = listOf(ownVote, olderOwnAnswer),
        )
        val sut = Fixture().get()

        val answerIds = with(sut) { pollDto.toDomain() }.answers.map { it.id }
        val olderAnswerIds = with(sut) { pollWithOlderOwnAnswer.toDomain() }.answers.map { it.id }

        assertEquals(listOf(latestAnswer.id, ownAnswer.id), answerIds)
        assertEquals(listOf(latestAnswer.id, olderOwnAnswer.id), olderAnswerIds)
    }

    @Test
    fun `Poll voting visibility public is correctly mapped`() {
        val value = "public"
        val sut = Fixture().get()
        val votingVisibility = with(sut) { value.toVotingVisibility() }
        assertEquals(VotingVisibility.PUBLIC, votingVisibility)
    }

    @Test
    fun `Poll voting visibility anonymous is correctly mapped`() {
        val value = "anonymous"
        val sut = Fixture().get()
        val votingVisibility = with(sut) { value.toVotingVisibility() }
        assertEquals(VotingVisibility.ANONYMOUS, votingVisibility)
    }

    @Test
    fun `Poll voting visibility unknown throws exception`() {
        val value = "unknown"
        val sut = Fixture().get()
        assertThrows<IllegalArgumentException> {
            with(sut) { value.toVotingVisibility() }
        }
    }

    @Test
    fun `ReadStateResponse is correctly mapped to ChannelUserRead`() {
        val readStateResponse = randomReadStateResponse()
        val lastReceivedEventDate = randomDate()
        val sut = Fixture().get()
        val channelUserRead = with(sut) {
            readStateResponse.toDomain(lastReceivedEventDate)
        }
        val expected = ChannelUserRead(
            user = with(sut) { readStateResponse.user.toDomain() },
            lastRead = readStateResponse.lastRead,
            unreadMessages = readStateResponse.unreadMessages,
            lastReadMessageId = readStateResponse.lastReadMessageId,
            lastReceivedEventDate = lastReceivedEventDate,
            lastDeliveredAt = readStateResponse.lastDeliveredAt,
            lastDeliveredMessageId = readStateResponse.lastDeliveredMessageId,
        )

        assertEquals(expected, channelUserRead)
    }

    @Test
    fun `BanResponse is correctly mapped to BannedUser`() {
        val banResponse = randomBanResponse()
        val sut = Fixture().get()
        val bannedUser = with(sut) { banResponse.toDomain() }
        val expected = BannedUser(
            user = with(sut) { banResponse.user!!.toDomain() },
            bannedBy = with(sut) { banResponse.bannedBy?.toDomain() },
            channel = with(sut) { banResponse.channel?.toDomain() },
            createdAt = banResponse.createdAt,
            expires = banResponse.expires,
            shadow = banResponse.shadow!!,
            reason = banResponse.reason,
        )
        assertEquals(expected, bannedUser)
    }

    @Test
    fun `BanResponse without a user is not mapped`() {
        val banResponse = randomBanResponse(user = null)
        val sut = Fixture().get()

        assertNull(with(sut) { banResponse.toDomain() })
    }

    @Test
    fun `BanResponse without a shadow flag is mapped to a ban that is not shadow`() {
        val banResponse = randomBanResponse(shadow = null)
        val sut = Fixture().get()

        assertFalse(with(sut) { banResponse.toDomain()!!.shadow })
    }

    @Test
    fun `CommandDto is correctly mapped to Command`() {
        val commandDto = randomCommandDto()
        val sut = Fixture().get()
        val command = with(sut) { commandDto.toDomain() }
        val expected = Command(
            name = commandDto.name,
            description = commandDto.description,
            args = commandDto.args,
            set = commandDto.set,
        )
        assertEquals(expected, command)
    }

    @ParameterizedTest
    @MethodSource("devicePushProviderArguments")
    fun `DeviceResponse is correctly mapped to Device`(pushProvider: PushProviderName, expected: PushProvider) {
        val deviceDto = randomDeviceResponse(pushProvider = pushProvider)
        val sut = Fixture().get()
        val device = with(sut) { deviceDto.toDomain() }
        assertEquals(
            Device(token = deviceDto.id, pushProvider = expected, providerName = deviceDto.pushProviderName),
            device,
        )
    }

    @Test
    fun `DownstreamFlagDto is correctly mapped to Flag`() {
        // Distinct dates, so a field mapped from the wrong source can't pass.
        val downstreamFlagDto = randomDownstreamFlagDto(
            createdAt = Date(1_000),
            approvedAt = Date(2_000),
            updatedAt = Date(3_000),
            reviewedAt = Date(4_000),
            rejectedAt = Date(5_000),
            reviewedBy = "reviewer",
        )
        val sut = Fixture().get()
        val flag = with(sut) { downstreamFlagDto.toDomain() }
        val expected = Flag(
            user = with(sut) { downstreamFlagDto.user.toDomain() },
            targetUser = with(sut) { downstreamFlagDto.target_user?.toDomain() },
            targetMessageId = downstreamFlagDto.target_message_id.orEmpty(),
            reviewedBy = "reviewer",
            createdByAutomod = downstreamFlagDto.created_by_automod,
            createdAt = Date(1_000),
            updatedAt = Date(3_000),
            reviewedAt = Date(4_000),
            approvedAt = Date(2_000),
            rejectedAt = Date(5_000),
        )
        assertEquals(expected, flag)
    }

    @Test
    fun `ModerationV2Response is correctly mapped to Moderation`() {
        val moderationResponse = randomModerationV2Response()
        val sut = Fixture().get()
        val moderation = with(sut) { moderationResponse.toDomain() }
        val expected = Moderation(
            action = ModerationAction(moderationResponse.action),
            originalText = moderationResponse.originalText,
            textHarms = moderationResponse.textHarms ?: emptyList(),
            imageHarms = moderationResponse.imageHarms ?: emptyList(),
            blocklistMatched = moderationResponse.blocklistMatched,
            semanticFilterMatched = moderationResponse.semanticFilterMatched,
            platformCircumvented = moderationResponse.platformCircumvented ?: false,
            blocklistsMatched = moderationResponse.blocklistsMatched.orEmpty(),
        )
        assertEquals(expected, moderation)
    }

    @Test
    fun `ModerationV2Response without blocklist_matched falls back to the first blocklists_matched entry`() {
        val blocklists = listOf(randomString(), randomString())
        val moderationResponse = randomModerationV2Response().copy(
            blocklistMatched = null,
            blocklistsMatched = blocklists,
        )
        val sut = Fixture().get()
        val moderation = with(sut) { moderationResponse.toDomain() }
        @Suppress("DEPRECATION")
        assertEquals(blocklists.first(), moderation.blocklistMatched)
        assertEquals(blocklists, moderation.blocklistsMatched)
    }

    @Test
    fun `SearchWarning is correctly mapped to the domain model`() {
        val response = randomSearchWarningResponse()
        val sut = Fixture().get()
        val searchWarning = with(sut) { response.toDomain() }
        val expected = SearchWarning(
            channelSearchCids = response.channelSearchCids.orEmpty(),
            channelSearchCount = response.channelSearchCount ?: 0,
            warningCode = response.warningCode,
            warningDescription = response.warningDescription,
        )
        assertEquals(expected, searchWarning)
    }

    /** The schema marks both optional, although the backend currently always sends them with the warning. */
    @Test
    fun `SearchWarning with the optional fields absent maps to empty cids and a zero count`() {
        val response = randomSearchWarningResponse(channelSearchCids = null, channelSearchCount = null)
        val sut = Fixture().get()
        val searchWarning = with(sut) { response.toDomain() }
        assertEquals(emptyList<String>(), searchWarning.channelSearchCids)
        assertEquals(0, searchWarning.channelSearchCount)
    }

    @Test
    fun `ThreadStateResponse is correctly mapped to Thread`() {
        val participant1Dto = randomThreadParticipantDto(
            userId = "user1",
            user = randomUserResponse(id = "user1"),
            lastThreadMessageAt = Date(2000),
        )
        val participant2Dto = randomThreadParticipantDto(
            userId = "user2",
            user = randomUserResponse(id = "user2"),
            lastThreadMessageAt = Date(1000),
        )
        val response = randomThreadStateResponse(
            createdByUserId = "user1",
            // Intentionally unsorted to validate sortedByLastReply() in mapping.
            threadParticipants = listOf(participant2Dto, participant1Dto),
            draft = randomDraftResponse(
                message = randomDraftPayloadResponse(text = "Draft message"),
                channelCid = "messaging:123",
            ),
            extraData = mapOf("flair" to "gold"),
        )
        val sut = Fixture().get()
        val thread = with(sut) { response.toDomain() }
        val fallbackChannelInfo = with(sut) { response.channel?.toChannelInfo() }
        val expected = Thread(
            activeParticipantCount = response.activeParticipantCount,
            cid = response.channelCid,
            channel = with(sut) { response.channel?.toDomain() },
            parentMessageId = response.parentMessageId,
            parentMessage = with(sut) { response.parentMessage!!.toDomain(fallbackChannelInfo) },
            createdByUserId = response.createdByUserId,
            createdBy = with(sut) { response.createdBy?.toDomain() },
            participantCount = response.participantCount,
            threadParticipants = with(sut) {
                listOf(participant1Dto, participant2Dto).map { it.toDomain() }.sortedByLastReply()
            },
            lastMessageAt = response.lastMessageAt!!,
            createdAt = response.createdAt,
            updatedAt = response.updatedAt,
            deletedAt = response.deletedAt,
            title = response.title,
            latestReplies = with(sut) { response.latestReplies.map { it.toDomain(fallbackChannelInfo) } },
            read = with(sut) { response.read.orEmpty().map { it.toDomain(response.lastMessageAt) } },
            draft = with(sut) { response.draft?.toDomain(fallbackChannelInfo) },
            extraData = mapOf("flair" to "gold"),
        )
        assertEquals(expected, thread)
    }

    @Test
    fun `ThreadStateResponse without a parent message or last message date cannot be mapped`() {
        val sut = Fixture().get()

        assertNull(with(sut) { randomThreadStateResponse(parentMessage = null).toDomain() })
        assertNull(with(sut) { randomThreadStateResponse(lastMessageAt = null).toDomain() })
    }

    @Test
    fun `ThreadResponse is correctly mapped to ThreadInfo`() {
        val response = randomThreadResponse(
            // Non-empty, or a mapper that drops the participants would pass.
            threadParticipants = listOf(
                randomThreadParticipantDto(userId = "user1", user = randomUserResponse(id = "user1")),
            ),
            extraData = mapOf("flair" to "gold"),
        )
        val sut = Fixture().get()
        val threadInfo = with(sut) { response.toDomain() }
        val expected = ThreadInfo(
            activeParticipantCount = response.activeParticipantCount,
            cid = response.channelCid,
            createdAt = response.createdAt,
            createdBy = with(sut) { response.createdBy?.toDomain() },
            createdByUserId = response.createdByUserId,
            deletedAt = response.deletedAt,
            lastMessageAt = response.lastMessageAt,
            parentMessage = with(sut) { response.parentMessage?.toDomain(response.channel?.toChannelInfo()) },
            parentMessageId = response.parentMessageId,
            participantCount = response.participantCount,
            replyCount = response.replyCount,
            title = response.title,
            updatedAt = response.updatedAt,
            channel = with(sut) { response.channel?.toDomain() },
            threadParticipants = with(sut) { response.threadParticipants.orEmpty().map { it.toDomain() } },
            extraData = mapOf("flair" to "gold"),
        )
        assertEquals(expected, threadInfo)
    }

    @Test
    fun `BlockedUserResponse is correctly mapped to UserBlock`() {
        val blockedAt = Date(1000)
        val response = randomBlockedUserResponse(
            userId = "blocker-1",
            blockedUserId = "blocked-1",
            createdAt = blockedAt,
        )
        val sut = Fixture().get()

        val blocklist = with(sut) { listOf(response).toDomain() }

        assertEquals(
            listOf(
                UserBlock(
                    blockedBy = "blocker-1",
                    userId = "blocked-1",
                    blockedAt = blockedAt,
                    blockedUser = with(sut) { response.blockedUser.toDomain() },
                ),
            ),
            blocklist,
        )
    }

    @Test
    fun `BlockedUserResponse with a placeholder for a deleted user is mapped to UserBlock without a blocked user`() {
        val response = randomBlockedUserResponse(
            blockedUserId = "blocked-1",
            blockedUser = randomUserResponse(id = "deleted-user"),
        )
        val sut = Fixture().get()

        val userBlock = with(sut) { response.toDomain() }

        assertNull(userBlock.blockedUser)
    }

    @Test
    fun `BlockUsersResponse is correctly mapped to UserBlock`() {
        val blockUsersResponse = randomBlockUsersResponse()
        val sut = Fixture().get()
        val userBlock = with(sut) { blockUsersResponse.toDomain() }
        val expected = UserBlock(
            blockedBy = blockUsersResponse.blockedByUserId,
            userId = blockUsersResponse.blockedUserId,
            blockedAt = blockUsersResponse.createdAt,
        )
        assertEquals(expected, userBlock)
    }

    @Test
    fun `UserGroupResponse is correctly mapped to UserGroup`() {
        val memberDto = randomUserGroupMemberDto()
        val dto = randomUserGroupResponse(members = listOf(memberDto))
        val sut = Fixture().get()
        val userGroup = with(sut) { dto.toDomain() }
        val expected = UserGroup(
            id = dto.id,
            name = dto.name,
            description = dto.description,
            team = dto.teamId.orEmpty(),
            members = listOf(
                UserGroupMember(
                    groupId = memberDto.groupId,
                    userId = memberDto.userId,
                    isAdmin = memberDto.isAdmin,
                    createdAt = memberDto.createdAt,
                ),
            ),
            createdBy = dto.createdBy,
            createdAt = dto.createdAt,
            updatedAt = dto.updatedAt,
        )
        assertEquals(expected, userGroup)
    }

    @Test
    fun `UserGroupResponse with null team_id maps team to empty string`() {
        val dto = randomUserGroupResponse(teamId = null)
        val sut = Fixture().get()
        val userGroup = with(sut) { dto.toDomain() }
        assertEquals("", userGroup.team)
    }

    @Test
    fun `UserGroupMemberDto is correctly mapped to UserGroupMember`() {
        val dto = randomUserGroupMemberDto()
        val sut = Fixture().get()
        val member = with(sut) { dto.toDomain() }
        val expected = UserGroupMember(
            groupId = dto.groupId,
            userId = dto.userId,
            isAdmin = dto.isAdmin,
            createdAt = dto.createdAt,
        )
        assertEquals(expected, member)
    }

    @Test
    fun `RoleDto is correctly mapped to Role`() {
        val dto = randomRoleDto()
        val sut = Fixture().get()
        val role = with(sut) { dto.toDomain() }
        val expected = Role(
            name = dto.name,
            custom = dto.custom,
            scopes = dto.scopes,
            createdAt = dto.createdAt,
            updatedAt = dto.updatedAt,
        )
        assertEquals(expected, role)
    }

    @Test
    fun `ReminderResponseData is correctly mapped to MessageReminder`() {
        val input = Mother.randomReminderResponseData()
        val sut = Fixture().get()
        val result = with(sut) { input.toDomain() }
        val expected = MessageReminder(
            remindAt = input.remindAt,
            cid = input.channelCid,
            channel = with(sut) { input.channel!!.toDomain() },
            messageId = input.messageId,
            message = with(sut) { input.message!!.toDomain() },
            createdAt = input.createdAt,
            updatedAt = input.updatedAt,
        )
        assertEquals(expected, result)
    }

    @Test
    fun `ReminderResponseData without a channel or message maps them to null`() {
        val input = Mother.randomReminderResponseData(remindAt = null, channel = null, message = null)
        val result = with(Fixture().get()) { input.toDomain() }
        assertEquals(null, result.channel)
        assertEquals(null, result.message)
        assertEquals(null, result.remindAt)
    }

    @Test
    fun `QueryRemindersResponse is correctly mapped to QueryMessageRemindersResult`() {
        val input = randomQueryRemindersResponse()
        val sut = Fixture().get()
        val result = with(sut) { input.toDomain() }
        val expected = QueryRemindersResult(
            reminders = input.reminders.map { with(sut) { it.toDomain() } },
            next = input.next,
        )
        assertEquals(expected, result)
    }

    @Test
    fun `PollVotesResponse is correctly mapped to QueryPollVotesResult`() {
        val input = randomPollVotesResponse()
        val sut = Fixture().get()
        val result = with(sut) { input.toDomain() }
        val expected = QueryPollVotesResult(
            votes = input.votes.map { with(sut) { it.toDomain() } },
            next = input.next,
        )
        assertEquals(expected, result)
    }

    @Test
    fun `PollVotesResponse holding answers is correctly mapped to QueryPollAnswersResult`() {
        val input = randomPollVotesResponse(
            votes = listOf(randomPollVoteResponseData(isAnswer = true, answerText = "A comment")),
        )
        val sut = Fixture().get()
        val result = with(sut) { input.toAnswersDomain() }
        val expected = QueryPollAnswersResult(
            answers = input.votes.map { with(sut) { it.toAnswerDomain() } },
            next = input.next,
        )
        assertEquals(expected, result)
        assertEquals("A comment", result.answers.single().text)
    }

    @Test
    fun `QueryPollsResponse is correctly mapped to QueryPollsResult`() {
        val input = randomQueryPollsResponse()
        val sut = Fixture().get()
        val result = with(sut) { input.toDomain() }
        val expected = QueryPollsResult(
            polls = input.polls.map { with(sut) { it.toDomain() } },
            next = input.next,
        )
        assertEquals(expected, result)
    }

    @Test
    fun `WrappedUnreadCountsResponse is correctly mapped to UnreadCounts`() {
        val lastRead = Date(1000)
        val input = randomUnreadDto(
            totalUnreadCount = 7,
            totalUnreadThreadsCount = 3,
            totalUnreadCountByTeam = mapOf("team-1" to 4),
            channels = listOf(
                randomUnreadChannelDto(channelId = "messaging:c1", unreadCount = 2, lastRead = lastRead),
            ),
            threads = listOf(
                randomUnreadThreadDto(
                    parentMessageId = "parent-1",
                    unreadCount = 1,
                    lastRead = lastRead,
                    lastReadMessageId = "msg-1",
                ),
            ),
            channelType = listOf(
                randomUnreadChannelByTypeDto(channelType = "messaging", channelCount = 5, unreadCount = 6),
            ),
        )
        val sut = Fixture().get()
        val result = with(sut) { input.toDomain() }
        val expected = UnreadCounts(
            messagesCount = 7,
            threadsCount = 3,
            messagesCountByTeam = mapOf("team-1" to 4),
            channels = listOf(UnreadChannel(cid = "messaging:c1", messagesCount = 2, lastRead = lastRead)),
            threads = listOf(
                UnreadThread(
                    parentMessageId = "parent-1",
                    messagesCount = 1,
                    lastRead = lastRead,
                    lastReadMessageId = "msg-1",
                ),
            ),
            channelsByType = listOf(
                UnreadChannelByType(channelType = "messaging", channelsCount = 5, messagesCount = 6),
            ),
        )
        assertEquals(expected, result)
    }

    /**
     * [toSortDomainArguments]
     */
    @ParameterizedTest
    @MethodSource("toSortDomainArguments")
    fun `List of sort params is correctly mapped to QuerySorter`(
        input: List<SortParamRequest>?,
        expected: QuerySorter<Channel>?,
    ) {
        val sut = Fixture().get()
        val result = with(sut) { input.toSortDomain() }
        assertEquals(expected, result)
    }

    @Test
    fun `defaultPredefinedFilterSort falls back to last_updated DESC when last_message_at is not filtered`() {
        val sut = Fixture().get()
        val result = with(sut) { defaultPredefinedFilterSort(setOf("type", "member_count")) }
        assertEquals(descByName<Channel>("last_updated"), result)
    }

    @Test
    fun `defaultPredefinedFilterSort falls back to last_updated DESC for an empty filter field set`() {
        val sut = Fixture().get()
        val result = with(sut) { defaultPredefinedFilterSort(emptySet()) }
        assertEquals(descByName<Channel>("last_updated"), result)
    }

    @Test
    fun `defaultPredefinedFilterSort uses last_message_at DESC when last_message_at is filtered`() {
        val sut = Fixture().get()
        val result = with(sut) { defaultPredefinedFilterSort(setOf("type", "last_message_at")) }
        assertEquals(descByName<Channel>("last_message_at"), result)
    }

    companion object {
        private val COLLECTION_RESPONSES = mapOf(
            "movies:dune" to EnrichedCollectionResponse(
                id = "dune",
                name = "movies",
                status = CollectionStatus.Ok,
                createdAt = Date(1000),
                updatedAt = Date(2000),
                custom = mapOf("title" to "Dune", "subtitle" to null),
            ),
            "movies:gone" to EnrichedCollectionResponse(
                id = "gone",
                name = "movies",
                status = CollectionStatus.Notfound,
            ),
        )

        private val EXPECTED_COLLECTIONS = mapOf(
            "movies:dune" to MessageCollection(
                name = "movies",
                id = "dune",
                status = MessageCollection.Status.OK,
                createdAt = Date(1000),
                updatedAt = Date(2000),
                extraData = mapOf("title" to "Dune"),
            ),
            "movies:gone" to MessageCollection(
                name = "movies",
                id = "gone",
                status = MessageCollection.Status.NOT_FOUND,
            ),
        )

        // A value this version doesn't know is kept as the server sent it.
        @JvmStatic
        fun voiceTranscriptStatuses() = listOf(
            Arguments.of("pending", VoiceTranscriptStatus.PENDING),
            Arguments.of("completed", VoiceTranscriptStatus.COMPLETED),
            Arguments.of("failed", VoiceTranscriptStatus.FAILED),
            Arguments.of("processing", VoiceTranscriptStatus("processing")),
        )

        @JvmStatic
        fun voiceTranscriptErrors() = listOf(
            Arguments.of("too_large", VoiceTranscriptError.TOO_LARGE),
            Arguments.of("unsupported_format", VoiceTranscriptError.UNSUPPORTED_FORMAT),
            Arguments.of("unavailable", VoiceTranscriptError.UNAVAILABLE),
            Arguments.of("rate_limited", VoiceTranscriptError("rate_limited")),
        )

        @JvmStatic
        fun devicePushProviderArguments() = listOf(
            Arguments.of(PushProviderName.Apn, PushProvider.UNKNOWN),
            Arguments.of(PushProviderName.Firebase, PushProvider.FIREBASE),
            Arguments.of(PushProviderName.Huawei, PushProvider.HUAWEI),
            Arguments.of(PushProviderName.Xiaomi, PushProvider.XIAOMI),
            Arguments.of(PushProviderName.Unknown("newfangled"), PushProvider.UNKNOWN),
        )

        // Update responses send the members at the top level; truncate and delete only nest them in the channel.
        @JvmStatic
        fun channelMutationResponseArguments() = listOf(
            Arguments.of(
                "UpdateChannelResponse",
                { mapping: DomainMapping, channel: ChannelResponse?, members: List<ChannelMemberResponse> ->
                    with(mapping) {
                        UpdateChannelResponse(duration = "1ms", members = members, channel = channel).toDomain()
                    }
                },
                true,
            ),
            Arguments.of(
                "UpdateChannelPartialResponse",
                { mapping: DomainMapping, channel: ChannelResponse?, members: List<ChannelMemberResponse> ->
                    with(mapping) {
                        UpdateChannelPartialResponse(duration = "1ms", members = members, channel = channel).toDomain()
                    }
                },
                true,
            ),
            Arguments.of(
                "TruncateChannelResponse",
                { mapping: DomainMapping, channel: ChannelResponse?, _: List<ChannelMemberResponse> ->
                    with(mapping) { TruncateChannelResponse(duration = "1ms", channel = channel).toDomain() }
                },
                false,
            ),
            Arguments.of(
                "DeleteChannelResponse",
                { mapping: DomainMapping, channel: ChannelResponse?, _: List<ChannelMemberResponse> ->
                    with(mapping) { DeleteChannelResponse(duration = "1ms", channel = channel).toDomain() }
                },
                false,
            ),
        )

        @JvmStatic
        fun toSortDomainArguments() = listOf(
            // null/error → null
            Arguments.of(null, null),
            Arguments.of(emptyList<SortParamRequest>(), null),
            Arguments.of(listOf(SortParamRequest(direction = -1)), null),
            Arguments.of(listOf(SortParamRequest(field = "created_at")), null),
            Arguments.of(listOf(SortParamRequest(field = "created_at", direction = 0)), null),
            // valid parsing
            Arguments.of(
                listOf(SortParamRequest(field = "created_at", direction = 1)),
                ascByName<Channel>("created_at"),
            ),
            Arguments.of(
                listOf(SortParamRequest(field = "last_message_at", direction = -1)),
                descByName<Channel>("last_message_at"),
            ),
            // multiple fields
            Arguments.of(
                listOf(
                    SortParamRequest(field = "created_at", direction = -1),
                    SortParamRequest(field = "name", direction = 1),
                ),
                descByName<Channel>("created_at").ascByName("name"),
            ),
        )
    }

    @Test
    fun `PushPreferencesResponse keeps every chat preference toggle`() {
        val sut = Fixture().get()

        val result = with(sut) {
            PushPreferencesResponse(
                chatLevel = "all",
                disabledUntil = Date(1000),
                chatPreferences = ChatPreferencesResponse(
                    directMentions = "all",
                    roleMentions = "none",
                    groupMentions = "all",
                    hereMentions = "none",
                    channelMentions = "all",
                    threadReplies = "none",
                    defaultPreference = "all",
                ),
            ).toDomain()
        }

        val expected = PushPreference(
            level = PushPreferenceLevel.all,
            disabledUntil = Date(1000),
            chatPreferences = ChatPreferences(
                directMentions = ChatPreferenceToggle.all,
                roleMentions = ChatPreferenceToggle.none,
                groupMentions = ChatPreferenceToggle.all,
                hereMentions = ChatPreferenceToggle.none,
                channelMentions = ChatPreferenceToggle.all,
                threadReplies = ChatPreferenceToggle.none,
                defaultPreference = ChatPreferenceToggle.all,
            ),
        )
        assertEquals(expected, result)
    }

    @Test
    fun `Channel push preferences keep their chat preferences`() {
        val sut = Fixture().get()

        val result = with(sut) {
            ChannelPushPreferencesResponse(
                chatLevel = "all",
                chatPreferences = ChatPreferencesResponse(directMentions = "all", threadReplies = "none"),
            ).toDomain()
        }

        assertEquals(PushPreferenceLevel.all, result.level)
        assertEquals(ChatPreferenceToggle.all, result.chatPreferences?.directMentions)
        assertEquals(ChatPreferenceToggle.none, result.chatPreferences?.threadReplies)
    }

    @Test
    fun `Channel push preferences without chat preferences map to null`() {
        val sut = Fixture().get()

        val result = with(sut) {
            ChannelPushPreferencesResponse(chatLevel = "all").toDomain()
        }

        assertNull(result.chatPreferences)
    }

    internal class Fixture {
        private var currentUserIdProvider: () -> UserId? = { randomString() }
        private var channelTransformer: ChannelTransformer = NoOpChannelTransformer
        private var messageTransformer: MessageTransformer = NoOpMessageTransformer
        private var userTransformer: UserTransformer = NoOpUserTransformer
        private var hidesStoredDeclaredCustom = false

        fun hidingStoredDeclaredCustom(): Fixture = apply {
            hidesStoredDeclaredCustom = true
        }

        fun withCurrentUserIdProvider(provider: () -> UserId?): Fixture = apply {
            currentUserIdProvider = provider
        }

        fun withChannelTransformer(transformer: ChannelTransformer): Fixture = apply {
            channelTransformer = transformer
        }

        fun withMessageTransformer(transformer: MessageTransformer): Fixture = apply {
            messageTransformer = transformer
        }

        fun withUserTransformer(transformer: UserTransformer): Fixture = apply {
            userTransformer = transformer
        }

        fun get(): DomainMapping {
            return DomainMapping(
                currentUserIdProvider = currentUserIdProvider,
                channelTransformer = channelTransformer,
                messageTransformer = messageTransformer,
                userTransformer = userTransformer,
                hidesStoredDeclaredCustom = hidesStoredDeclaredCustom,
            )
        }
    }

    @Test
    fun `ReactionResponse is correctly mapped to Reaction`() {
        val response = randomReactionResponse(custom = mapOf("weight" to 3))
        val sut = Fixture().get()

        val reaction = with(sut) { response.toDomain() }

        val expected = Reaction(
            messageId = response.messageId,
            type = response.type,
            score = response.score,
            user = with(sut) { response.user.toDomain() },
            userId = response.userId,
            createdAt = response.createdAt,
            updatedAt = response.updatedAt,
            extraData = mapOf("weight" to 3),
            deletedAt = null,
            emojiCode = null,
        )
        assertEquals(expected, reaction)
    }

    @Test
    fun `ReactionResponse takes userId from the top level field rather than the nested user`() {
        // The fixture deliberately disagrees with itself: while the two ids match, as they do on the
        // wire, either source satisfies the assertion and the mapper could read the wrong one unnoticed.
        val response = randomReactionResponse(userId = "reaction-user")
            .copy(user = randomUserResponse(id = "nested-user"))
        val sut = Fixture().get()

        val reaction = with(sut) { response.toDomain() }

        assertEquals("reaction-user", reaction.userId)
        assertEquals("nested-user", reaction.user?.id)
    }

    @Test
    fun `ReactionResponse maps emoji_code out of custom and keeps it out of extraData`() {
        val dto = randomReactionResponse(
            custom = mapOf("emoji_code" to "\uD83D\uDE04", "weight" to 3),
        )
        val sut = Fixture().get()

        val reaction = with(sut) { dto.toDomain() }

        assertEquals("\uD83D\uDE04", reaction.emojiCode)
        assertEquals(mapOf("weight" to 3), reaction.extraData)
    }
}
