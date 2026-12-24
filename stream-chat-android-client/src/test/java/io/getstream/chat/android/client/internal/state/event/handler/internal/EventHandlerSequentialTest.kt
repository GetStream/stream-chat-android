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

package io.getstream.chat.android.client.internal.state.event.handler.internal

import app.cash.turbine.test
import io.getstream.chat.android.client.ChatEventListener
import io.getstream.chat.android.client.api.MessageBufferConfig
import io.getstream.chat.android.client.api.MessageBufferOverflow
import io.getstream.chat.android.client.api.event.EventHandlingResult
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.emptyRepositoryFacade
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ConnectingEvent
import io.getstream.chat.android.client.events.DisconnectedEvent
import io.getstream.chat.android.client.events.MessageDeletedEvent
import io.getstream.chat.android.client.events.NotificationThreadMessageNewEvent
import io.getstream.chat.android.client.events.UserMessagesDeletedEvent
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserState
import io.getstream.chat.android.client.internal.state.event.handler.internal.batch.BatchEvent
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.thread.internal.ThreadLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.QueryChannelsLogic
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.internal.TypingStore
import io.getstream.chat.android.client.keepCurrentUserStateIn
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.test.randomChannelDeletedEvent
import io.getstream.chat.android.client.test.randomChannelHiddenEvent
import io.getstream.chat.android.client.test.randomChannelTruncatedEvent
import io.getstream.chat.android.client.test.randomChannelUpdatedByUserEvent
import io.getstream.chat.android.client.test.randomChannelUpdatedEvent
import io.getstream.chat.android.client.test.randomConnectedEvent
import io.getstream.chat.android.client.test.randomDraftMessageDeletedEvent
import io.getstream.chat.android.client.test.randomDraftMessageUpdatedEvent
import io.getstream.chat.android.client.test.randomMarkAllReadEvent
import io.getstream.chat.android.client.test.randomMessageMarkAddedEvent
import io.getstream.chat.android.client.test.randomMessageUpdateEvent
import io.getstream.chat.android.client.test.randomNewMessageEvent
import io.getstream.chat.android.client.test.randomNotificationAddedToChannelEvent
import io.getstream.chat.android.client.test.randomNotificationChannelDeletedEvent
import io.getstream.chat.android.client.test.randomNotificationChannelMutesUpdatedEvent
import io.getstream.chat.android.client.test.randomNotificationChannelTruncatedEvent
import io.getstream.chat.android.client.test.randomNotificationMarkReadEvent
import io.getstream.chat.android.client.test.randomNotificationMarkUnreadEvent
import io.getstream.chat.android.client.test.randomNotificationMessageNewEvent
import io.getstream.chat.android.client.test.randomNotificationMutesUpdatedEvent
import io.getstream.chat.android.client.test.randomNotificationRemovedFromChannelEvent
import io.getstream.chat.android.client.test.randomNotificationSoftUnreadClearedEvent
import io.getstream.chat.android.client.test.randomPollDeletedEvent
import io.getstream.chat.android.client.test.randomThreadUpdatedEvent
import io.getstream.chat.android.client.test.randomUserMessagesDeletedEvent
import io.getstream.chat.android.client.utils.observable.Disposable
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.EventType
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.positiveRandomInt
import io.getstream.chat.android.randomBoolean
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomChannelMute
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomMessageMark
import io.getstream.chat.android.randomMute
import io.getstream.chat.android.randomPoll
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomThread
import io.getstream.chat.android.randomThreadInfo
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.`should be equal to`
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeast
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date
import java.util.concurrent.atomic.AtomicReference

@kotlinx.coroutines.ExperimentalCoroutinesApi
@Suppress("LargeClass")
internal class EventHandlerSequentialTest {

    @ParameterizedTest
    @MethodSource("unreadCountArguments")
    internal fun `GlobalState should be updated with proper unreadCount and channelUnreadCount values`(
        events: List<ChatEvent>,
        initialTotalUnreadCount: Int,
        initialChannelUnreadCount: Int,
        prepareFixture: Fixture.() -> Unit,
        expectedTotalUnreadCount: Int,
        expectedChannelUnreadCount: Int,
    ) = runTest {
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            showCurrentUserState(
                CurrentUserState(
                    totalUnreadCount = initialTotalUnreadCount,
                    unreadChannels = initialChannelUnreadCount,
                ),
            )
        }
        val handler = Fixture()
            .withMutableGlobalState(mutableGlobalState)
            .apply(prepareFixture)
            .get(this)

        handler.handleEvents(*events.toTypedArray())

        mutableGlobalState.totalUnreadCount.value `should be equal to` expectedTotalUnreadCount
        mutableGlobalState.channelUnreadCount.value `should be equal to` expectedChannelUnreadCount
    }

    @ParameterizedTest
    @MethodSource("groupedUnreadChannelsArguments")
    internal fun `GlobalState should be updated with proper groupedUnreadChannels values`(
        events: List<ChatEvent>,
        initialGroupedUnreadChannels: Map<String, Int>,
        prepareFixture: Fixture.() -> Unit,
        expectedGroupedUnreadChannels: Map<String, Int>,
    ) = runTest {
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            showCurrentUserState(CurrentUserState(groupedUnreadChannels = initialGroupedUnreadChannels))
        }
        val handler = Fixture()
            .withMutableGlobalState(mutableGlobalState)
            .apply(prepareFixture)
            .get(this)

        handler.handleEvents(*events.toTypedArray())

        mutableGlobalState.groupedUnreadChannels.value `should be equal to` expectedGroupedUnreadChannels
    }

    @Test
    fun `ChannelUpdatedEvent migrates grouped unread count when group field changes`() = runTest {
        val cid = "messaging:channel-id"
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            showCurrentUserState(CurrentUserState(groupedUnreadChannels = mapOf("a" to 1, "b" to 0)))
        }
        val newChannel = randomChannel(
            id = "channel-id",
            type = "messaging",
            extraData = mapOf("group" to "b"),
        )
        val handler = Fixture()
            .withCurrentUser(currentUser)
            .withMutableGlobalState(mutableGlobalState)
            .withActiveChannel(
                channelType = "messaging",
                channelId = "channel-id",
                extraData = mapOf("group" to "a"),
                unreadMessages = 1,
            )
            .get(this)

        handler.handleEvents(randomChannelUpdatedEvent(cid = cid, channel = newChannel))

        mutableGlobalState.groupedUnreadChannels.value `should be equal to` mapOf("a" to 0, "b" to 1)
    }

    @Test
    fun `Two ChannelUpdatedEvents for same cid in one batch apply the migration only once`() = runTest {
        val cid = "messaging:channel-id"
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            showCurrentUserState(CurrentUserState(groupedUnreadChannels = mapOf("a" to 2, "b" to 0)))
        }
        val newChannel = randomChannel(
            id = "channel-id",
            type = "messaging",
            extraData = mapOf("group" to "b"),
        )
        val handler = Fixture()
            .withCurrentUser(currentUser)
            .withMutableGlobalState(mutableGlobalState)
            .withActiveChannel(
                channelType = "messaging",
                channelId = "channel-id",
                extraData = mapOf("group" to "a"),
                unreadMessages = 1,
            )
            .get(this)

        handler.handleEvents(
            randomChannelUpdatedEvent(cid = cid, channel = newChannel),
            randomChannelUpdatedEvent(cid = cid, channel = newChannel),
        )

        // Without dedup the delta would be applied twice -> {"a" to 0, "b" to 2}.
        mutableGlobalState.groupedUnreadChannels.value `should be equal to` mapOf("a" to 1, "b" to 1)
    }

    @Test
    fun `NotificationRemovedFromChannelEvent before ChannelUpdatedEvent same cid suppresses migration`() = runTest {
        val cid = "messaging:channel-id"
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            showCurrentUserState(CurrentUserState(groupedUnreadChannels = mapOf("a" to 1, "b" to 0)))
        }
        val newChannel = randomChannel(
            id = "channel-id",
            type = "messaging",
            extraData = mapOf("group" to "b"),
        )
        val handler = Fixture()
            .withCurrentUser(currentUser)
            .withMutableGlobalState(mutableGlobalState)
            .withActiveChannel(
                channelType = "messaging",
                channelId = "channel-id",
                extraData = mapOf("group" to "a"),
                unreadMessages = 1,
            )
            .get(this)

        handler.handleEvents(
            randomNotificationRemovedFromChannelEvent(cid = cid, member = randomMember(user = currentUser)),
            randomChannelUpdatedEvent(cid = cid, channel = newChannel),
        )

        // Removed-from-channel marks the cid as destroyed for this batch, so the subsequent
        // channel.updated delta does not migrate counts.
        mutableGlobalState.groupedUnreadChannels.value `should be equal to` mapOf("a" to 1, "b" to 0)
    }

    @Test
    fun `NotificationMarkReadEvent before ChannelUpdatedEvent same cid does not double-apply delta`() = runTest {
        val cid = "messaging:channel-id"
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            showCurrentUserState(CurrentUserState(groupedUnreadChannels = mapOf("a" to 1, "b" to 0)))
        }
        val newChannel = randomChannel(
            id = "channel-id",
            type = "messaging",
            extraData = mapOf("group" to "b"),
        )
        val handler = Fixture()
            .withCurrentUser(currentUser)
            .withMutableGlobalState(mutableGlobalState)
            .withActiveChannel(
                channelType = "messaging",
                channelId = "channel-id",
                extraData = mapOf("group" to "a"),
                unreadMessages = 1,
            )
            .get(this)

        // HGUC mark_read carries authoritative {a:0, b:0}; channel.updated must NOT then dec a/inc b
        // on top (the channel is now read).
        handler.handleEvents(
            randomNotificationMarkReadEvent(
                cid = cid,
                user = currentUser,
                groupedUnreadChannels = mapOf("a" to 0, "b" to 0),
            ),
            randomChannelUpdatedEvent(cid = cid, channel = newChannel),
        )

        mutableGlobalState.groupedUnreadChannels.value `should be equal to` mapOf("a" to 0, "b" to 0)
    }

    @Test
    fun `MarkAllReadEvent before ChannelUpdatedEvent suppresses migration`() = runTest {
        val cid = "messaging:channel-id"
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            showCurrentUserState(CurrentUserState(groupedUnreadChannels = mapOf("a" to 1, "b" to 0)))
        }
        val newChannel = randomChannel(
            id = "channel-id",
            type = "messaging",
            extraData = mapOf("group" to "b"),
        )
        val handler = Fixture()
            .withCurrentUser(currentUser)
            .withMutableGlobalState(mutableGlobalState)
            .withActiveChannel(
                channelType = "messaging",
                channelId = "channel-id",
                extraData = mapOf("group" to "a"),
                unreadMessages = 1,
            )
            .get(this)

        handler.handleEvents(
            randomMarkAllReadEvent(user = currentUser),
            randomChannelUpdatedEvent(cid = cid, channel = newChannel),
        )

        // MarkAllRead conceptually clears unread on all channels; delta no-ops despite stale cache.
        mutableGlobalState.groupedUnreadChannels.value `should be equal to` mapOf("a" to 1, "b" to 0)
    }

    @Test
    fun `NotificationThreadMessageNewEvent keeps the unread threads count without the read-events capability`() =
        runTest {
            val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
                showCurrentUserState(CurrentUserState(unreadThreads = 1))
            }
            val handler = Fixture()
                .withMutableGlobalState(mutableGlobalState)
                .withCapabilities(randomCid, setOf(ChannelCapabilities.MARK_READ))
                .get(this)

            handler.handleEvents(notificationThreadMessageNewEvent(cid = randomCid, unreadThreads = 4))

            mutableGlobalState.unreadThreadsCount.value `should be equal to` 1
        }

    @Test
    fun `MarkAllReadEvent clears the unread channels not loaded of active queries`() = runTest {
        val queryChannelsLogic = queryChannelsLogicHandlingNoEvents()
        val handler = Fixture()
            .withActiveQueryChannelsLogic(queryChannelsLogic)
            .get(this)

        handler.handleEvents(randomMarkAllReadEvent(user = currentUser))

        verify(queryChannelsLogic).handleMarkAllRead()
    }

    @Test
    fun `An event that adds a channel to a query adds it as a channel from an event`() = runTest {
        val channel = randomChannel()
        val queryChannelsLogic: QueryChannelsLogic = mock {
            onBlocking { parseChatEventResults(any()) } doReturn listOf(EventHandlingResult.Add(channel))
        }
        val handler = Fixture()
            .withActiveQueryChannelsLogic(queryChannelsLogic)
            .get(this)

        handler.handleEvents(randomChannelUpdatedEvent(cid = channel.cid, channel = channel))

        verify(queryChannelsLogic).addChannelFromEvent(channel)
    }

    @Test
    fun `NotificationMarkReadEvent keeps the unread channels not loaded of active queries`() = runTest {
        val queryChannelsLogic = queryChannelsLogicHandlingNoEvents()
        val handler = Fixture()
            .withActiveQueryChannelsLogic(queryChannelsLogic)
            .get(this)

        handler.handleEvents(randomNotificationMarkReadEvent(user = currentUser))

        verify(queryChannelsLogic, never()).handleMarkAllRead()
    }

    @ParameterizedTest
    @MethodSource("hasOwnUserArguments")
    internal fun `GlobalState should be updated with info from 'me' user`(
        events: List<ChatEvent>,
        prepareFixture: Fixture.() -> Unit,
        expectedBanned: Boolean,
        expectedMutedUsers: List<Mute>,
        expectedChannelMutes: List<ChannelMute>,
        expectedBlockedUserIds: List<String>,
    ) = runTest {
        val mutableGlobalState = MutableGlobalState(currentUser.id)

        val handler = Fixture()
            .withMutableGlobalState(mutableGlobalState)
            .apply(prepareFixture)
            .get(this)

        handler.handleEvents(*events.toTypedArray())

        mutableGlobalState.banned.value `should be equal to` expectedBanned
        mutableGlobalState.muted.value `should be equal to` expectedMutedUsers
        mutableGlobalState.channelMutes.value `should be equal to` expectedChannelMutes
        mutableGlobalState.blockedUserIds.value `should be equal to` expectedBlockedUserIds
    }

    @Test
    fun `When handling ChannelTruncatedEvent, Messages before the channel's truncatedAt are deleted from local storage`() =
        runTest {
            // given
            val truncatedAt = Date(1_000)
            val event = randomChannelTruncatedEvent(
                createdAt = Date(1_020),
                channel = randomChannel(truncatedAt = truncatedAt),
            )
            val repos: RepositoryFacade = emptyRepositoryFacade()
            whenever(repos.selectMessages(any())) doReturn emptyList()
            whenever(repos.selectChannels(any())) doReturn emptyList()
            whenever(repos.selectThreads(any())) doReturn emptyList()
            val handler = Fixture()
                .withRepositoryFacade(repos)
                .get(this)
            // when
            handler.handleEvents(event)
            // then
            verify(repos).deleteChannelMessagesBefore(event.cid, truncatedAt)
        }

    @Test
    fun `When handling NotificationChannelTruncatedEvent, Messages before the channel's truncatedAt are deleted from local storage`() =
        runTest {
            // given
            val truncatedAt = Date(1_000)
            val event = randomNotificationChannelTruncatedEvent(
                createdAt = Date(1_020),
                channel = randomChannel(truncatedAt = truncatedAt),
            )
            val repos: RepositoryFacade = emptyRepositoryFacade()
            whenever(repos.selectMessages(any())) doReturn emptyList()
            whenever(repos.selectChannels(any())) doReturn emptyList()
            whenever(repos.selectThreads(any())) doReturn emptyList()
            whenever(repos.selectChannel(event.cid)) doReturn event.channel
            val handler = Fixture()
                .withRepositoryFacade(repos)
                .get(this)
            // when
            handler.handleEvents(event)
            // then
            verify(repos).deleteChannelMessagesBefore(event.cid, truncatedAt)
        }

    @Test
    fun `When handling ChannelTruncatedEvent, the stored reads are recalculated for the remaining messages`() =
        runTest {
            val truncatedAt = Date(2_000)
            val storedChannel = randomChannel(
                messages = listOf(
                    randomMessage(
                        id = "removed",
                        createdAt = Date(1_000),
                        syncStatus = SyncStatus.COMPLETED,
                        type = MessageType.REGULAR,
                    ),
                ),
                read = listOf(randomChannelUserRead(unreadMessages = 3, lastRead = Date(500))),
            )
            val event = randomChannelTruncatedEvent(
                cid = storedChannel.cid,
                createdAt = Date(2_020),
                channel = storedChannel.copy(truncatedAt = truncatedAt, read = emptyList()),
            )

            val read = storedChannelAfter(storedChannel, event).read.single()

            read.unreadMessages `should be equal to` 0
            read.lastReadMessageId `should be equal to` null
        }

    @Test
    fun `When handling NotificationChannelTruncatedEvent, a stored last message after the truncation keeps the unread count`() =
        runTest {
            val truncatedAt = Date(2_000)
            val storedChannel = randomChannel(
                messages = listOf(
                    randomMessage(id = "kept", createdAt = Date(3_000), syncStatus = SyncStatus.COMPLETED),
                ),
                read = listOf(randomChannelUserRead(unreadMessages = 3, lastRead = Date(500))),
            )
            val event = randomNotificationChannelTruncatedEvent(
                cid = storedChannel.cid,
                createdAt = Date(2_020),
                channel = storedChannel.copy(truncatedAt = truncatedAt, read = emptyList()),
            )

            val read = storedChannelAfter(storedChannel, event).read.single()

            read.unreadMessages `should be equal to` 3
            read.lastReadMessageId `should be equal to` null
        }

    @Test
    fun `When handling DraftMessageDeletedEvent, The draft should be deleted from local storage`() = runTest {
        // given
        val storedDraft = randomDraftMessage(parentId = null)
        // The backend sends an empty message id on draft.deleted, so only the cid identifies the draft.
        val event = randomDraftMessageDeletedEvent(draftMessage = storedDraft.copy(id = "", text = ""))
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .withMutableGlobalState(mutableGlobalState)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        verify(repos).deleteDraftMessage(storedDraft.cid, null)
    }

    @Test
    fun `When handling DraftMessageDeletedEvent for a thread, The draft should be deleted from local storage`() =
        runTest {
            // given
            val parentId = randomString()
            val storedDraft = randomDraftMessage(parentId = parentId)
            val event = randomDraftMessageDeletedEvent(draftMessage = storedDraft.copy(id = "", text = ""))
            val repos: RepositoryFacade = emptyRepositoryFacade()
            whenever(repos.selectMessages(any())) doReturn emptyList()
            whenever(repos.selectChannels(any())) doReturn emptyList()
            whenever(repos.selectThreads(any())) doReturn emptyList()
            val handler = Fixture()
                .withRepositoryFacade(repos)
                .withMutableGlobalState(MutableGlobalState(currentUser.id))
                .get(this)
            // when
            handler.handleEvents(event)
            // then
            verify(repos).deleteDraftMessage(storedDraft.cid, parentId)
        }

    @Test
    fun `When handling a batch, Its data should be stored inside one write of the store`() = runTest {
        // given
        val draftMessage = randomDraftMessage(parentId = null)
        val event = randomDraftMessageUpdatedEvent(draftMessage = draftMessage)
        var openWrites = 0
        var writes = 0
        val store = ChatStore { block ->
            writes++
            openWrites++
            block()
            openWrites--
        }
        val storedInsideWrite = mutableListOf<Boolean>()
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.store) doReturn store
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        whenever(repos.insertUsers(any())) doSuspendableAnswer { storedInsideWrite += openWrites == 1 }
        whenever(repos.insertDraftMessage(draftMessage)) doSuspendableAnswer { storedInsideWrite += openWrites == 1 }
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        writes `should be equal to` 1
        storedInsideWrite.size `should be equal to` 3
        storedInsideWrite.all { it } `should be equal to` true
    }

    @Test
    fun `When handling a batch in a cancelled coroutine, Its data should not be stored`() = runTest {
        // given
        val event = randomDraftMessageUpdatedEvent(draftMessage = randomDraftMessage(parentId = null))
        var writes = 0
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.store) doReturn ChatStore { block ->
            writes++
            block()
        }
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .get(this)
        // when
        launch {
            cancel()
            handler.handleEvents(event)
        }.join()
        // then
        writes `should be equal to` 0
    }

    @Test
    fun `When handling DraftMessageUpdatedEvent, The draft should be stored in local storage`() = runTest {
        // given
        val draftMessage = randomDraftMessage(parentId = null)
        val event = randomDraftMessageUpdatedEvent(draftMessage = draftMessage)
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .withMutableGlobalState(mutableGlobalState)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        verify(repos).insertDraftMessage(draftMessage)
    }

    @Test
    fun `When handling MessageMarkAddedEvent, The current user's stored message should get the mark`() = runTest {
        // given
        val message = randomMessage(user = currentUser, markGroups = emptyMap())
        val mark = randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = message.id)
        val event = randomMessageMarkAddedEvent(cid = message.cid, mark = mark)
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectMessage(message.id)) doReturn message
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val handler = Fixture()
            .withCurrentUser(currentUser)
            .withRepositoryFacade(repos)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        val captor = argumentCaptor<List<Message>>()
        verify(repos).insertMessages(captor.capture())
        captor.firstValue.single { it.id == message.id }.markGroups `should be equal to` mapOf(
            MessageMark.TYPE_PLAYED to MarkGroup(count = 1, latestBy = listOf(mark)),
        )
    }

    @Test
    fun `When handling MessageMarkAddedEvent on a reply, The open thread of its parent should get it`() = runTest {
        // given
        val parentId = randomString()
        val event = randomMessageMarkAddedEvent(parentId = parentId)
        val threadLogic: ThreadLogic = mock()
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val handler = Fixture()
            .withCurrentUser(currentUser)
            .withRepositoryFacade(repos)
            .withActiveThread(parentId, threadLogic)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        verify(threadLogic).handleMarkEvents(currentUser.id, listOf(event))
    }

    @Test
    fun `When handling MessageUpdatedEvent, The stored marks of the message should be kept`() = runTest {
        // given
        val markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 1, latestBy = listOf(randomMessageMark())))
        val storedMessage = randomMessage(deletedAt = null, deletedForMe = false, user = currentUser, markGroups = markGroups)
        val event = randomMessageUpdateEvent(
            cid = storedMessage.cid,
            message = storedMessage.copy(text = randomString(), markGroups = emptyMap()),
        )
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn listOf(storedMessage)
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val handler = Fixture()
            .withCurrentUser(currentUser)
            .withRepositoryFacade(repos)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        val captor = argumentCaptor<List<Message>>()
        verify(repos).insertMessages(captor.capture())
        captor.firstValue.single { it.id == storedMessage.id }.markGroups `should be equal to` markGroups
    }

    @Test
    fun `When handling PollDeletedEvent, The the poll should be deleted from local storage`() = runTest {
        // given
        val deletedPoll = randomPoll()
        val event = randomPollDeletedEvent(poll = deletedPoll)
        val message = randomMessage(poll = deletedPoll)
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn listOf(message)
        whenever(repos.selectMessagesWithPoll(deletedPoll.id)) doReturn listOf(message)
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        verify(repos).deletePoll(event.poll.id)
    }

    @Test
    fun `When handling ThreadUpdatedEvent, The thread should be updated in local storage`() = runTest {
        // given
        val cid = randomCID()
        val parentMessageId = randomString()
        val existingThread = randomThread(
            cid = cid,
            parentMessageId = parentMessageId,
            title = "Original Title",
        )
        val updatedThreadInfo = randomThreadInfo(
            cid = cid,
            parentMessageId = parentMessageId,
            title = "Updated Title",
        )
        val event = randomThreadUpdatedEvent(cid = cid, thread = updatedThreadInfo)
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        whenever(repos.selectThread(parentMessageId)) doReturn existingThread
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        val expectedUpdatedThread = existingThread.copy(
            title = "Updated Title",
            updatedAt = updatedThreadInfo.updatedAt,
            extraData = updatedThreadInfo.extraData,
        )
        verify(repos).insertThreads(listOf(expectedUpdatedThread))
    }

    @Test
    fun `When handling ThreadUpdatedEvent for non-existing thread, No thread should be inserted`() = runTest {
        // given
        val cid = randomCID()
        val threadInfo = randomThreadInfo(cid = cid, title = "Updated Title")
        val event = randomThreadUpdatedEvent(cid = cid, thread = threadInfo)
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn emptyList()
        whenever(repos.selectThreads(any())) doReturn emptyList()
        whenever(repos.selectThread(any())) doReturn null
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .get(this)
        // when
        handler.handleEvents(event)
        // then
        verify(repos).insertThreads(emptyList())
    }

    @ParameterizedTest
    @MethodSource("sharedLocationArguments")
    fun `GlobalState should be updated with shared locations`(
        events: List<ChatEvent>,
        locations: List<Location>,
    ) = runTest {
        val mutableGlobalState = MutableGlobalState(currentUser.id)

        val sut = Fixture()
            .withMutableGlobalState(mutableGlobalState)
            .apply(prepareFixtureWithReadCapability)
            .get(this)

        sut.handleEvents(*events.toTypedArray())

        mutableGlobalState.activeLiveLocations.test {
            assertEquals(locations, awaitItem())
        }
    }

    @Test
    fun `GlobalState should drop the shared location of a deleted message`() = runTest {
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        val message = randomMessage(id = "shared", sharedLocation = liveLocation())
        val sut = Fixture()
            .withMutableGlobalState(mutableGlobalState)
            .apply(prepareFixtureWithReadCapability)
            .get(this)

        sut.handleEvents(randomNewMessageEvent(cid = randomCid, message = message), messageDeletedEvent(message))

        assertEquals(emptyList<Location>(), mutableGlobalState.activeLiveLocations.value)
    }

    @Test
    fun `GlobalState should drop the shared location of a message deleted in a history sync`() = runTest {
        val location = liveLocation()
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply { addLiveLocation(location) }
        val deleted = messageDeletedEvent(randomMessage(id = location.messageId, sharedLocation = location))
        val sut = Fixture()
            .withMutableGlobalState(mutableGlobalState)
            .withSyncedEvents(flowOf(listOf(deleted)))
            .get(this)

        sut.startListening()
        advanceUntilIdle()

        assertEquals(emptyList<Location>(), mutableGlobalState.activeLiveLocations.value)
    }

    @Test
    fun `GlobalState should drop a shared location stopped in a history sync`() = runTest {
        val location = liveLocation()
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply { addLiveLocation(location) }
        val stopped = randomMessage(id = "shared", sharedLocation = location.copy(endAt = Date(0)))
        val sut = Fixture()
            .withMutableGlobalState(mutableGlobalState)
            .withSyncedEvents(flowOf(listOf(randomMessageUpdateEvent(cid = randomCid, message = stopped))))
            .get(this)

        sut.startListening()
        advanceUntilIdle()

        assertEquals(emptyList<Location>(), mutableGlobalState.activeLiveLocations.value)
        sut.stopListening()
    }

    @Test
    fun `GlobalState should not add a shared location from a history sync`() = runTest {
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        val shared = randomMessage(id = "shared", sharedLocation = liveLocation())
        val sut = Fixture()
            .withMutableGlobalState(mutableGlobalState)
            .withSyncedEvents(flowOf(listOf(randomMessageUpdateEvent(cid = randomCid, message = shared))))
            .get(this)

        sut.startListening()
        advanceUntilIdle()

        assertEquals(emptyList<Location>(), mutableGlobalState.activeLiveLocations.value)
        sut.stopListening()
    }

    @Test
    fun `GlobalState should drop the shared locations of a user whose messages are deleted in the channel`() =
        runTest {
            val location = liveLocation()
            val otherChannel = liveLocation(messageId = "other-channel", cid = "messaging:other")
            val otherUser = liveLocation(messageId = "other-user", userId = "other")
            val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
                addLiveLocations(listOf(location, otherChannel, otherUser))
            }
            val event = UserMessagesDeletedEvent(
                type = "user.messages.deleted",
                createdAt = Date(),
                rawCreatedAt = null,
                user = currentUser,
                cid = randomCid,
                channelType = randomCid.substringBefore(":"),
                channelId = randomCid.substringAfter(":"),
                hardDelete = false,
            )
            val sut = Fixture().withMutableGlobalState(mutableGlobalState).get(this)

            sut.handleEvents(event)

            assertEquals(
                setOf(otherChannel, otherUser),
                mutableGlobalState.activeLiveLocations.value.toSet(),
            )
        }

    @Test
    fun `GlobalState should drop the shared locations of a user whose messages are deleted everywhere`() = runTest {
        val location = liveLocation()
        val otherChannel = liveLocation(messageId = "other-channel", cid = "messaging:other")
        val otherUser = liveLocation(messageId = "other-user", userId = "other")
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            addLiveLocations(listOf(location, otherChannel, otherUser))
        }
        val sut = Fixture().withMutableGlobalState(mutableGlobalState).get(this)

        sut.handleEvents(randomUserMessagesDeletedEvent(user = currentUser, cid = null))

        assertEquals(listOf(otherUser), mutableGlobalState.activeLiveLocations.value)
    }

    @Test
    fun `GlobalState should drop the shared locations a truncation removes`() = runTest {
        val event = randomChannelTruncatedEvent(
            cid = randomCid,
            createdAt = Date(1_020),
            channel = randomChannel(truncatedAt = Date(1_000)),
        )

        `the shared locations of the channel before 1000 are dropped`(event)
    }

    @Test
    fun `GlobalState should drop the shared locations a truncation notification removes`() = runTest {
        val event = randomNotificationChannelTruncatedEvent(
            cid = randomCid,
            createdAt = Date(1_020),
            channel = randomChannel(truncatedAt = Date(1_000)),
        )

        `the shared locations of the channel before 1000 are dropped`(event)
    }

    @Test
    fun `GlobalState should drop the shared locations of a deleted channel`() = runTest {
        `the shared locations of the channel before 1000 are dropped`(
            randomChannelDeletedEvent(cid = randomCid, createdAt = Date(1_000)),
        )
    }

    @Test
    fun `GlobalState should drop the shared locations of a channel a notification says is deleted`() = runTest {
        `the shared locations of the channel before 1000 are dropped`(
            randomNotificationChannelDeletedEvent(cid = randomCid, createdAt = Date(1_000)),
        )
    }

    @Test
    fun `GlobalState should drop the shared locations of the others in a channel hidden with its history cleared`() =
        runTest {
            val own = liveLocation(messageId = "own").copy(createdAt = Date(900))
            val others = liveLocation(messageId = "others", userId = "other").copy(createdAt = Date(900))
            val mutableGlobalState = MutableGlobalState(currentUser.id).apply { addLiveLocations(listOf(own, others)) }
            val sut = Fixture()
                .withCurrentUser(currentUser)
                .withRepositoryFacade(repositoryFacadeWithoutStoredData())
                .withMutableGlobalState(mutableGlobalState)
                .get(this)

            sut.handleEvents(randomChannelHiddenEvent(cid = randomCid, createdAt = Date(1_000), clearHistory = true))

            assertEquals(listOf(own), mutableGlobalState.activeLiveLocations.value)
        }

    @Test
    fun `GlobalState should keep the shared locations of a channel hidden with its history`() = runTest {
        val location = liveLocation(userId = "other").copy(createdAt = Date(900))
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply { addLiveLocations(listOf(location)) }
        val sut = Fixture()
            .withRepositoryFacade(repositoryFacadeWithoutStoredData())
            .withMutableGlobalState(mutableGlobalState)
            .get(this)

        sut.handleEvents(randomChannelHiddenEvent(cid = randomCid, createdAt = Date(1_000), clearHistory = false))

        assertEquals(listOf(location), mutableGlobalState.activeLiveLocations.value)
    }

    private suspend fun TestScope.`the shared locations of the channel before 1000 are dropped`(event: ChatEvent) {
        val before = liveLocation(messageId = "before").copy(createdAt = Date(900))
        // After the cut-off, and before the truncation events were created.
        val after = liveLocation(messageId = "after").copy(createdAt = Date(1_010))
        val undated = liveLocation(messageId = "undated").copy(createdAt = null)
        val otherChannel = liveLocation(messageId = "other", cid = "messaging:other").copy(createdAt = Date(900))
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply {
            addLiveLocations(listOf(before, after, undated, otherChannel))
        }
        val sut = Fixture()
            .withRepositoryFacade(repositoryFacadeWithoutStoredData())
            .withMutableGlobalState(mutableGlobalState)
            .get(this)

        sut.handleEvents(event)

        assertEquals(setOf(after, undated, otherChannel), mutableGlobalState.activeLiveLocations.value.toSet())
    }

    private suspend fun repositoryFacadeWithoutStoredData(): RepositoryFacade = emptyRepositoryFacade().also {
        whenever(it.selectMessages(any())) doReturn emptyList()
        whenever(it.selectChannels(any())) doReturn emptyList()
        whenever(it.selectThreads(any())) doReturn emptyList()
    }

    private fun liveLocation(
        messageId: String = "shared",
        cid: String = randomCid,
        userId: String = currentUser.id,
    ) = randomLocation(cid = cid, messageId = messageId, userId = userId, endAt = Date(Long.MAX_VALUE))

    private fun messageDeletedEvent(message: Message) = MessageDeletedEvent(
        type = "message.deleted",
        createdAt = Date(),
        rawCreatedAt = "",
        cid = randomCid,
        channelType = randomCid.substringBefore(":"),
        channelId = randomCid.substringAfter(":"),
        message = message,
        user = null,
        hardDelete = false,
        channelMessageCount = null,
        deletedForMe = false,
    )

    @Test
    fun `When local unread tracking is enabled, a new message event persists the locally tracked reads`() = runTest {
        val channelType = "livestream"
        val channelId = "local-unread"
        val cid = "$channelType:$channelId"
        val repos: RepositoryFacade = emptyRepositoryFacade()
        repos.stub {
            onBlocking { selectChannelsWithoutMessages(listOf(cid)) } doReturn
                listOf(randomChannel(id = channelId, type = channelType, ownCapabilities = emptySet()))
            onBlocking { selectChannels(any()) } doReturn emptyList()
            onBlocking { selectMessages(any()) } doReturn emptyList()
            onBlocking { selectThreads(any()) } doReturn emptyList()
        }
        val localReads = listOf(
            io.getstream.chat.android.randomChannelUserRead(user = currentUser, unreadMessages = 3),
        )
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .withLocalUnreadCountEnabled()
            .withLocallyTrackedChannel(channelType, channelId, localReads)
            .get(this)

        handler.handleEvents(randomNewMessageEvent(cid = cid, channelType = channelType, channelId = channelId))

        verify(repos).upsertChannelReads(cid, localReads)
    }

    @Test
    fun `When local unread tracking is disabled, a new message event does not persist reads`() = runTest {
        val channelType = "livestream"
        val channelId = "local-unread"
        val cid = "$channelType:$channelId"
        val repos: RepositoryFacade = emptyRepositoryFacade()
        repos.stub {
            onBlocking { selectChannelsWithoutMessages(listOf(cid)) } doReturn
                listOf(randomChannel(id = channelId, type = channelType, ownCapabilities = emptySet()))
        }
        val localReads = listOf(
            io.getstream.chat.android.randomChannelUserRead(user = currentUser, unreadMessages = 3),
        )
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .withLocallyTrackedChannel(channelType, channelId, localReads)
            .get(this)

        handler.handleEvents(randomNewMessageEvent(cid = cid, channelType = channelType, channelId = channelId))

        verify(repos, never()).upsertChannelReads(any(), any())
    }

    @Test
    fun `When local unread tracking is enabled, a notification new message event persists the locally tracked reads`() =
        runTest {
            val channelType = "livestream"
            val channelId = "local-unread"
            val cid = "$channelType:$channelId"
            val repos: RepositoryFacade = emptyRepositoryFacade()
            repos.stub {
                onBlocking { selectChannelsWithoutMessages(listOf(cid)) } doReturn
                    listOf(randomChannel(id = channelId, type = channelType, ownCapabilities = emptySet()))
                onBlocking { selectChannels(any()) } doReturn emptyList()
                onBlocking { selectMessages(any()) } doReturn emptyList()
                onBlocking { selectThreads(any()) } doReturn emptyList()
            }
            val localReads = listOf(
                io.getstream.chat.android.randomChannelUserRead(user = currentUser, unreadMessages = 3),
            )
            val handler = Fixture()
                .withRepositoryFacade(repos)
                .withLocalUnreadCountEnabled()
                .withLocallyTrackedChannel(channelType, channelId, localReads)
                .get(this)

            handler.handleEvents(
                randomNotificationMessageNewEvent(cid = cid, channelType = channelType, channelId = channelId),
            )

            verify(repos).upsertChannelReads(cid, localReads)
        }

    @Test
    fun `When buffer overflows with DROP_OLDEST, the oldest queued NewMessageEvent is dropped`() = runTest {
        val fixture = Fixture()
            .withBufferConfig(
                MessageBufferConfig(
                    channelTypes = setOf(BUFFERED_CHANNEL_TYPE),
                    capacity = 1,
                    overflow = MessageBufferOverflow.DROP_OLDEST,
                ),
            )
            .withMarkReadCapabilityForAny()
            .pauseSideEffect()
        val handler = fixture.get(this)
        val first = newMessageEventOnBufferedType()
        val second = newMessageEventOnBufferedType()
        val third = newMessageEventOnBufferedType()
        val fourth = newMessageEventOnBufferedType()

        handler.startListening()
        advanceUntilIdle()
        val listener = fixture.listener()

        listener.onEvent(first)
        advanceUntilIdle() // collector picks up first, suspends on sideEffect
        listener.onEvent(second)
        listener.onEvent(third)
        listener.onEvent(fourth)
        advanceUntilIdle() // give the buffer a chance to apply DROP_OLDEST

        fixture.releaseSideEffect()
        advanceUntilIdle()

        val processedEvents = capturedBatchEvents(fixture).flatMap { it.sortedEvents }
        // The first event was already in the collector when overflow happened, and the latest
        // emitted event survives in the buffer. The events in between are dropped.
        assertTrue(first in processedEvents) { "Expected the first emitted event to survive" }
        assertTrue(fourth in processedEvents) { "Expected the latest emitted event to survive" }
        assertFalse(second in processedEvents) { "Expected the second event to be dropped (oldest queued)" }
        assertFalse(third in processedEvents) { "Expected the third event to be dropped (oldest queued)" }
    }

    @Test
    fun `When buffer would overflow with DROP_LATEST, the latest NewMessageEvent is dropped`() = runTest {
        val fixture = Fixture()
            .withBufferConfig(
                MessageBufferConfig(
                    channelTypes = setOf(BUFFERED_CHANNEL_TYPE),
                    capacity = 1,
                    overflow = MessageBufferOverflow.DROP_LATEST,
                ),
            )
            .withMarkReadCapabilityForAny()
            .pauseSideEffect()
        val handler = fixture.get(this)
        val first = newMessageEventOnBufferedType()
        val second = newMessageEventOnBufferedType()
        val third = newMessageEventOnBufferedType()
        val fourth = newMessageEventOnBufferedType()

        handler.startListening()
        advanceUntilIdle()
        val listener = fixture.listener()

        listener.onEvent(first)
        advanceUntilIdle()
        listener.onEvent(second)
        listener.onEvent(third)
        listener.onEvent(fourth)
        advanceUntilIdle()

        fixture.releaseSideEffect()
        advanceUntilIdle()

        val processedEvents = capturedBatchEvents(fixture).flatMap { it.sortedEvents }
        // With DROP_LATEST the in-flight first event survives, the second event takes the buffer
        // slot and is processed once the gate releases; later emissions are dropped.
        assertTrue(first in processedEvents) { "Expected the first emitted event to survive" }
        assertTrue(second in processedEvents) { "Expected the second event to fit the buffer slot" }
        assertFalse(third in processedEvents) { "Expected the third event to be dropped (latest)" }
        assertFalse(fourth in processedEvents) { "Expected the fourth event to be dropped (latest)" }
    }

    @Test
    fun `When NewMessageEvent channelType is not buffered, no event is dropped`() = runTest {
        val fixture = Fixture()
            .withBufferConfig(
                MessageBufferConfig(
                    channelTypes = setOf("livestream"),
                    capacity = 1,
                    overflow = MessageBufferOverflow.DROP_OLDEST,
                ),
            )
            .withMarkReadCapabilityForAny()
            .pauseSideEffect()
        val handler = fixture.get(this)
        val events = List(4) { newMessageEventOnBufferedType() }

        handler.startListening()
        advanceUntilIdle()
        val listener = fixture.listener()

        events.forEach { listener.onEvent(it) }
        advanceUntilIdle()

        fixture.releaseSideEffect()
        advanceUntilIdle()

        val processedEvents = capturedBatchEvents(fixture).flatMap { it.sortedEvents }
        events.forEach { event ->
            assertTrue(event in processedEvents) {
                "Expected non-buffered channelType event to be processed (no drop)"
            }
        }
    }

    @Test
    fun `When listener is bombarded with thousands of NewMessageEvents, the buffer drops old ones`() = runTest {
        val capacity = 100
        val totalEmissions = 5_000
        val fixture = Fixture()
            .withBufferConfig(
                MessageBufferConfig(
                    channelTypes = setOf(BUFFERED_CHANNEL_TYPE),
                    capacity = capacity,
                    overflow = MessageBufferOverflow.DROP_OLDEST,
                ),
            )
            .withMarkReadCapabilityForAny()
        val handler = fixture.get(this)

        handler.startListening()
        advanceUntilIdle()
        val listener = fixture.listener()

        // Bombard the listener synchronously. Because the test dispatcher won't run the
        // collector between tryEmit calls, the buffer fills past `capacity` and DROP_OLDEST
        // evicts the oldest events.
        val emitted = List(totalEmissions) { newMessageEventOnBufferedType() }
        emitted.forEach { listener.onEvent(it) }
        advanceUntilIdle()

        val processed = capturedBatchEvents(fixture).flatMap { it.sortedEvents }.toSet()
        assertTrue(processed.size < totalEmissions) {
            "Expected drops under load: processed=${processed.size}, emitted=$totalEmissions"
        }
        assertTrue(emitted.last() in processed) {
            "Expected the latest emitted event to survive DROP_OLDEST overflow"
        }
        assertFalse(emitted.first() in processed) {
            "Expected the oldest emitted event to be dropped under load"
        }
    }

    @Test
    fun `When handling NewMessageEvent with a campaign message, The stored hidden channel should stay hidden`() =
        runTest {
            val message = randomMessage(
                type = "regular",
                shadowed = false,
                extraData = mapOf("created_by_campaign_id" to "campaign-id"),
            )

            storedHiddenChannelAfter(message).hidden `should be equal to` true
        }

    @Test
    fun `When handling NewMessageEvent in a blocked channel, The stored hidden channel should stay hidden`() =
        runTest {
            val message = randomMessage(type = "regular", shadowed = false, extraData = emptyMap())

            val storedChannel = randomChannel(hidden = true, blocked = true, extraData = emptyMap())

            storedHiddenChannelAfter(message, storedChannel = storedChannel).hidden `should be equal to` true
        }

    @Test
    fun `When handling NewMessageEvent with a regular message, The stored hidden channel should be shown`() = runTest {
        val message = randomMessage(type = "regular", shadowed = false, extraData = emptyMap())

        storedHiddenChannelAfter(message).hidden `should be equal to` false
    }

    @Test
    fun `When handling NotificationMessageNewEvent with a campaign message, The stored hidden channel should stay hidden`() =
        runTest {
            val message = randomMessage(
                type = "regular",
                shadowed = false,
                extraData = mapOf("created_by_campaign_id" to "campaign-id"),
            )

            storedHiddenChannelAfter(message, ::notificationMessageNewIn).hidden `should be equal to` true
        }

    @Test
    fun `When handling NotificationMessageNewEvent in a blocked channel, The stored hidden channel should stay hidden`() =
        runTest {
            val message = randomMessage(type = "regular", shadowed = false, extraData = emptyMap())
            val storedChannel = randomChannel(hidden = true, blocked = true, extraData = emptyMap())

            val result = storedHiddenChannelAfter(message, ::notificationMessageNewIn, storedChannel)

            result.hidden `should be equal to` true
            result.blocked `should be equal to` true
        }

    @Test
    fun `When handling NotificationMessageNewEvent with a regular message, The stored hidden channel should be shown`() =
        runTest {
            val message = randomMessage(type = "regular", shadowed = false, extraData = emptyMap())

            storedHiddenChannelAfter(message, ::notificationMessageNewIn).hidden `should be equal to` false
        }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sharedChannelEventArguments")
    fun `When handling an event with a shared channel, The stored hidden and blocked state should be kept`(
        eventType: String,
        eventOf: (cid: String, channel: Channel) -> ChatEvent,
    ) = runTest {
        val storedChannel = randomChannel(hidden = true, blocked = true, extraData = mapOf("group" to "a"))

        val result = storedChannelAfter(storedChannel, eventOf(storedChannel.cid, sharedEventChannelOf(storedChannel)))

        result.hidden `should be equal to` true
        result.blocked `should be equal to` true
        result.extraData `should be equal to` mapOf("group" to "b")
    }

    /** The channel of an event as the backend sends it: shared by all members, so with no state of the current user. */
    private fun sharedEventChannelOf(storedChannel: Channel): Channel = randomChannel(
        id = storedChannel.id,
        type = storedChannel.type,
        hidden = null,
        blocked = null,
        extraData = mapOf("group" to "b"),
    )

    /** A `notification.message_new` event whose channel, like the backend's, carries no state of the current user. */
    private fun notificationMessageNewIn(channel: Channel, message: Message): ChatEvent =
        randomNotificationMessageNewEvent(
            cid = channel.cid,
            channel = Channel(id = channel.id, type = channel.type),
            message = message,
        )

    private fun newMessageIn(channel: Channel, message: Message): ChatEvent =
        randomNewMessageEvent(cid = channel.cid, message = message)

    /** Handles a new [message] in a stored hidden channel and returns the channel as it is stored again. */
    private suspend fun TestScope.storedHiddenChannelAfter(
        message: Message,
        eventIn: (Channel, Message) -> ChatEvent = ::newMessageIn,
        storedChannel: Channel = randomChannel(hidden = true, blocked = false, extraData = emptyMap()),
    ): Channel = storedChannelAfter(storedChannel, eventIn(storedChannel, message))

    /** Handles [event] for [storedChannel] and returns the channel as it is stored again. */
    private suspend fun TestScope.storedChannelAfter(storedChannel: Channel, event: ChatEvent): Channel {
        val repos: RepositoryFacade = emptyRepositoryFacade()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn listOf(storedChannel)
        whenever(repos.selectThreads(any())) doReturn emptyList()
        whenever(repos.selectChannel(storedChannel.cid)) doReturn storedChannel
        val handler = Fixture()
            .withRepositoryFacade(repos)
            .get(this)

        handler.handleEvents(event)

        val inserted = argumentCaptor<Collection<Channel>>()
        verify(repos).insertChannels(inserted.capture())
        return inserted.firstValue.single()
    }

    private fun queryChannelsLogicHandlingNoEvents(): QueryChannelsLogic = mock {
        onBlocking { parseChatEventResults(any()) } doReturn emptyList()
    }

    @Test
    fun `While a sync is running, connection events are handled and the events after them wait`() = runTest {
        val fixture = Fixture()
            .withMarkReadCapabilityForAny()
            .pauseSideEffect()
        val handler = fixture.get(this)
        val disconnected = DisconnectedEvent(EventType.CONNECTION_DISCONNECTED, Date(), null)
        val connecting = ConnectingEvent(EventType.CONNECTION_CONNECTING, Date(), null)
        val connected = randomConnectedEvent()
        val newMessage = randomNewMessageEvent()

        handler.startListening()
        advanceUntilIdle()
        val listener = fixture.listener()

        listener.onEvent(disconnected)
        listener.onEvent(connecting)
        listener.onEvent(connected)
        listener.onEvent(newMessage)
        advanceUntilIdle()

        val connectionEvents = listOf(disconnected, connecting, connected)
        assertEquals(connectionEvents, capturedBatchEvents(fixture).flatMap { it.sortedEvents })

        fixture.releaseSideEffect()
        advanceUntilIdle()

        assertEquals(connectionEvents + newMessage, capturedBatchEvents(fixture).flatMap { it.sortedEvents })
    }

    private fun notificationThreadMessageNewEvent(cid: String, unreadThreads: Int) =
        NotificationThreadMessageNewEvent(
            type = EventType.NOTIFICATION_THREAD_MESSAGE_NEW,
            cid = cid,
            channelId = cid.substringAfter(':'),
            channelType = cid.substringBefore(':'),
            message = randomMessage(cid = cid),
            channel = randomChannel(type = cid.substringBefore(':'), id = cid.substringAfter(':')),
            createdAt = Date(),
            rawCreatedAt = null,
            unreadThreads = unreadThreads,
            unreadThreadMessages = positiveRandomInt(),
        )

    private fun capturedBatchEvents(fixture: Fixture): List<BatchEvent> {
        val captor = argumentCaptor<BatchEvent>()
        verify(fixture.stateRegistry, atLeast(0)).handleBatchEvent(captor.capture())
        return captor.allValues
    }

    private fun newMessageEventOnBufferedType() = randomNewMessageEvent(
        cid = "$BUFFERED_CHANNEL_TYPE:${randomString()}",
        channelType = BUFFERED_CHANNEL_TYPE,
    )

    internal class Fixture {
        private var currentUser = randomUser()
        private val capturedListener = AtomicReference<ChatEventListener<ChatEvent>>()
        private val subscribeForEvents: (ChatEventListener<ChatEvent>) -> Disposable = { listener ->
            capturedListener.set(listener)
            EventHandlerSequential.EMPTY_DISPOSABLE
        }
        private val logicRegistry: LogicRegistry = mock()
        val stateRegistry: StateRegistry = mock()
        private val clientState: ClientState = mock {
            on(it.user) doReturn MutableStateFlow(currentUser)
        }
        private var mutableGlobalState: MutableGlobalState? = null
        private var repos: RepositoryFacade = emptyRepositoryFacade()
        private var sideEffectGate: CompletableDeferred<Unit> = CompletableDeferred(Unit)
        private val sideEffect: suspend () -> Unit = { sideEffectGate.await() }
        private var syncedEvents: Flow<List<ChatEvent>> = emptyFlow()
        private var bufferConfig: MessageBufferConfig = MessageBufferConfig()
        private var isLocalUnreadCountEnabled: Boolean = false

        fun withActiveThread(parentId: String, threadLogic: ThreadLogic) = apply {
            whenever(logicRegistry.isActiveThread(parentId)) doReturn true
            whenever(logicRegistry.thread(parentId)) doReturn threadLogic
        }

        fun withLocalUnreadCountEnabled() = apply {
            isLocalUnreadCountEnabled = true
        }

        fun withMarkReadCapability(cid: String) = apply {
            withMarkReadCapabilityFor { it == cid }
        }

        fun withMarkReadCapabilityForAny() = apply {
            withMarkReadCapabilityFor { true }
        }

        fun withCapabilities(cid: String, capabilities: Set<String>) = apply {
            withCapabilitiesFor(capabilities) { it == cid }
        }

        private fun withMarkReadCapabilityFor(isCapable: (cid: String) -> Boolean) {
            withCapabilitiesFor(setOf(ChannelCapabilities.MARK_READ), isCapable)
        }

        private fun withCapabilitiesFor(capabilities: Set<String>, isCapable: (cid: String) -> Boolean) {
            repos.stub {
                onBlocking { selectChannelsWithoutMessages(any()) } doSuspendableAnswer { invocation ->
                    invocation.getArgument<List<String>>(0).filter(isCapable).map { cid ->
                        randomChannel(
                            type = cid.substringBefore(':'),
                            id = cid.substringAfter(':'),
                            ownCapabilities = capabilities,
                        )
                    }
                }
            }
        }

        fun withCurrentUser(user: User) = apply {
            currentUser = user
        }

        fun withSyncedEvents(syncedEvents: Flow<List<ChatEvent>>) = apply {
            this.syncedEvents = syncedEvents
        }

        fun withMutableGlobalState(mutableGlobalState: MutableGlobalState) = apply {
            this.mutableGlobalState = mutableGlobalState
        }

        fun withRepositoryFacade(repos: RepositoryFacade) = apply {
            this.repos = repos
        }

        fun withActiveQueryChannelsLogic(queryChannelsLogic: QueryChannelsLogic) = apply {
            whenever(logicRegistry.getActiveQueryChannelsLogic()) doReturn listOf(queryChannelsLogic)
        }

        fun withBufferConfig(config: MessageBufferConfig) = apply {
            this.bufferConfig = config
        }

        fun pauseSideEffect() = apply {
            sideEffectGate = CompletableDeferred()
        }

        fun releaseSideEffect() {
            sideEffectGate.complete(Unit)
        }

        fun listener(): ChatEventListener<ChatEvent> = capturedListener.get()

        /**
         * Stubs [stateRegistry] so the channel identified by [channelType] / [channelId] is
         * active and `channel(...).toChannel()` returns a channel with the given
         * [extraData] and a single [ChannelUserRead] for [currentUser] carrying [unreadMessages].
         */
        fun withActiveChannel(
            channelType: String,
            channelId: String,
            extraData: Map<String, Any>,
            unreadMessages: Int,
        ) = apply {
            val cached = randomChannel(
                id = channelId,
                type = channelType,
                extraData = extraData,
                hidden = false,
                disabled = false,
                read = listOf(
                    io.getstream.chat.android.randomChannelUserRead(
                        user = currentUser,
                        unreadMessages = unreadMessages,
                    ),
                ),
            )
            val channelMutableState: io.getstream.chat.android.client.channel.state.ChannelState =
                mock {
                    on { toChannel() } doReturn cached
                }
            val cid = io.getstream.chat.android.client.utils.internal.ChannelId
                .fromTypeAndId(channelType, channelId)!!
            whenever(stateRegistry.isActiveChannel(cid)) doReturn true
            whenever(stateRegistry.activeChannel(cid)) doReturn channelMutableState
        }

        /**
         * Stubs [stateRegistry] so the channel identified by [channelType] / [channelId] is
         * active, has read events disabled, and carries the given locally tracked [reads].
         */
        fun withLocallyTrackedChannel(
            channelType: String,
            channelId: String,
            reads: List<io.getstream.chat.android.models.ChannelUserRead>,
        ) = apply {
            val channelState: io.getstream.chat.android.client.channel.state.ChannelState =
                mock {
                    on { it.channelConfig } doReturn
                        MutableStateFlow(io.getstream.chat.android.models.Config(readEventsEnabled = false))
                    on { it.reads } doReturn MutableStateFlow(reads)
                }
            val cid = io.getstream.chat.android.client.utils.internal.ChannelId
                .fromTypeAndId(channelType, channelId)!!
            whenever(stateRegistry.activeChannel(cid)) doReturn channelState
        }

        fun get(scope: CoroutineScope): EventHandlerSequential {
            val globalState = mutableGlobalState ?: MutableGlobalState(currentUser.id)
            repos.keepCurrentUserStateIn(globalState)
            return create(scope, globalState)
        }

        private fun create(scope: CoroutineScope, globalState: MutableGlobalState) = EventHandlerSequential(
            currentUserId = currentUser.id,
            subscribeForEvents = subscribeForEvents,
            logicRegistry = logicRegistry,
            channelsWatcher = mock(),
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = globalState,
            repos = repos,
            sideEffect = sideEffect,
            syncedEvents = syncedEvents,
            bufferConfig = bufferConfig,
            isLocalUnreadCountEnabled = isLocalUnreadCountEnabled,
            scope = scope,
            typingStore = TypingStore(scope),
        )
    }

    companion object {
        private const val BUFFERED_CHANNEL_TYPE = "messaging"
        private val initialTotalunreadCount: Int = positiveRandomInt()
        private val initialChannelUnreadCount: Int = positiveRandomInt()
        private val totalUnreadCount = positiveRandomInt()
        private val unreadChannelCount = positiveRandomInt()
        private val randomCid = randomCID()
        private val prepareFixtureWithReadCapability: Fixture.() -> Unit = {
            withMarkReadCapability(randomCid)
        }
        private val neutralPrepareFixture: Fixture.() -> Unit = { }
        private val currentUser = randomUser()
        private val prepareFixtureWithCurrentUser: Fixture.() -> Unit = {
            withCurrentUser(currentUser)
        }

        private val groupedUnreadChannels = mapOf("direct" to positiveRandomInt(), "support" to positiveRandomInt())
        private val initialGroupedUnreadChannels = mapOf("old" to positiveRandomInt())

        @Suppress("LongMethod")
        @JvmStatic
        fun groupedUnreadChannelsArguments() = listOf(
            // NewMessageEvent with grouped unreads updates GlobalState
            Arguments.of(
                listOf(
                    randomNewMessageEvent(
                        cid = randomCid,
                        groupedUnreadChannels = groupedUnreadChannels,
                    ),
                ),
                initialGroupedUnreadChannels,
                prepareFixtureWithReadCapability,
                initialGroupedUnreadChannels + groupedUnreadChannels,
            ),
            // NotificationMarkReadEvent with grouped unreads updates GlobalState
            Arguments.of(
                listOf(
                    randomNotificationMarkReadEvent(
                        groupedUnreadChannels = groupedUnreadChannels,
                    ),
                ),
                initialGroupedUnreadChannels,
                neutralPrepareFixture,
                initialGroupedUnreadChannels + groupedUnreadChannels,
            ),
            // NotificationMarkUnreadEvent with grouped unreads updates GlobalState
            Arguments.of(
                listOf(
                    randomNotificationMarkUnreadEvent(
                        groupedUnreadChannels = groupedUnreadChannels,
                    ),
                ),
                initialGroupedUnreadChannels,
                neutralPrepareFixture,
                initialGroupedUnreadChannels + groupedUnreadChannels,
            ),
            // NotificationSoftUnreadClearedEvent with grouped unreads updates GlobalState
            Arguments.of(
                listOf(
                    randomNotificationSoftUnreadClearedEvent(
                        groupedUnreadChannels = groupedUnreadChannels,
                    ),
                ),
                initialGroupedUnreadChannels,
                neutralPrepareFixture,
                initialGroupedUnreadChannels + groupedUnreadChannels,
            ),
            // NotificationMessageNewEvent with grouped unreads updates GlobalState
            Arguments.of(
                listOf(
                    randomNotificationMessageNewEvent(
                        cid = randomCid,
                        groupedUnreadChannels = groupedUnreadChannels,
                    ),
                ),
                initialGroupedUnreadChannels,
                neutralPrepareFixture,
                initialGroupedUnreadChannels + groupedUnreadChannels,
            ),
            // NotificationChannelDeletedEvent with grouped unreads updates GlobalState
            Arguments.of(
                listOf(
                    randomNotificationChannelDeletedEvent(
                        cid = randomCid,
                        groupedUnreadChannels = groupedUnreadChannels,
                    ),
                ),
                initialGroupedUnreadChannels,
                neutralPrepareFixture,
                initialGroupedUnreadChannels + groupedUnreadChannels,
            ),
            // NotificationChannelTruncatedEvent with grouped unreads updates GlobalState
            Arguments.of(
                listOf(
                    randomNotificationChannelTruncatedEvent(
                        cid = randomCid,
                        groupedUnreadChannels = groupedUnreadChannels,
                    ),
                ),
                initialGroupedUnreadChannels,
                prepareFixtureWithReadCapability,
                initialGroupedUnreadChannels + groupedUnreadChannels,
            ),
            // Event with null grouped unreads preserves previous value
            Arguments.of(
                listOf(
                    randomNewMessageEvent(
                        cid = randomCid,
                        groupedUnreadChannels = null,
                    ),
                ),
                initialGroupedUnreadChannels,
                prepareFixtureWithReadCapability,
                initialGroupedUnreadChannels,
            ),
        )

        @JvmStatic
        fun unreadCountArguments() = unreadArgumentMarkAllReadEvent() +
            unreadArgumentNewMessageEvent() +
            unreadArgumentNotificationAddedToChannelEvent() +
            unreadArgumentNotificationChannelDeletedEvent() +
            unreadArgumentNotificationChannelTruncatedEvent() +
            unreadArgumentNotificationMarkReadEvent() +
            unreadArgumentNotificationMarkUnreadEvent() +
            unreadArgumentNotificationSoftUnreadClearedEvent() +
            unreadArgumentNotificationMessageNewEvent()

        @JvmStatic
        fun hasOwnUserArguments() = randomUser(
            currentUser.id,
            banned = randomBoolean(),
            mutes = listOf(randomMute()),
            channelMutes = listOf(randomChannelMute()),
            blockedUserIds = listOf(randomString()),
        ).let { me ->
            listOf(
                Arguments.of(
                    listOf(randomConnectedEvent(me = me)),
                    prepareFixtureWithCurrentUser,
                    me.banned,
                    me.mutes,
                    me.channelMutes,
                    me.blockedUserIds,
                ),
                Arguments.of(
                    listOf(randomNotificationChannelMutesUpdatedEvent(me = me)),
                    prepareFixtureWithCurrentUser,
                    me.banned,
                    me.mutes,
                    me.channelMutes,
                    me.blockedUserIds,
                ),
                Arguments.of(
                    listOf(randomNotificationMutesUpdatedEvent(me = me)),
                    prepareFixtureWithCurrentUser,
                    me.banned,
                    me.mutes,
                    me.channelMutes,
                    me.blockedUserIds,
                ),
            )
        }

        @JvmStatic
        fun sharedChannelEventArguments() = listOf<Arguments>(
            Arguments.of(
                "channel.updated",
                { cid: String, channel: Channel -> randomChannelUpdatedEvent(cid = cid, channel = channel) },
            ),
            Arguments.of(
                "channel.updated_by_user",
                { cid: String, channel: Channel -> randomChannelUpdatedByUserEvent(cid = cid, channel = channel) },
            ),
            Arguments.of(
                "channel.truncated",
                { cid: String, channel: Channel -> randomChannelTruncatedEvent(cid = cid, channel = channel) },
            ),
            Arguments.of(
                "notification.channel_truncated",
                { cid: String, channel: Channel ->
                    randomNotificationChannelTruncatedEvent(cid = cid, channel = channel)
                },
            ),
        )

        @JvmStatic
        fun sharedLocationArguments() = listOf(
            run {
                val message = randomMessage(
                    sharedLocation = randomLocation(userId = currentUser.id),
                )
                Arguments.of(
                    listOf(randomNewMessageEvent(cid = randomCid, message = message)),
                    listOf(message.sharedLocation),
                )
            },
            run {
                val message = randomMessage(
                    sharedLocation = randomLocation(userId = currentUser.id),
                )
                Arguments.of(
                    listOf(randomMessageUpdateEvent(cid = randomCid, message = message)),
                    listOf(message.sharedLocation),
                )
            },
        )

        private fun unreadArgumentNotificationAddedToChannelEvent() = listOf(
            Arguments.of(
                listOf(
                    randomNotificationAddedToChannelEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNotificationAddedToChannelEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = 0,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                initialTotalunreadCount,
                initialChannelUnreadCount,
            ),
        )

        private fun unreadArgumentNotificationChannelDeletedEvent() = listOf(
            Arguments.of(
                listOf(
                    randomNotificationChannelDeletedEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNotificationChannelDeletedEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNotificationChannelDeletedEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = 0,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                initialTotalunreadCount,
                initialChannelUnreadCount,
            ),
            // A channel with no stored copy and no state has no mark-read capability, so the event's counts apply.
            Arguments.of(
                listOf(
                    randomNotificationChannelDeletedEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = 0,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                totalUnreadCount,
                0,
            ),
        )

        private fun unreadArgumentNewMessageEvent() = listOf(
            Arguments.of(
                listOf(
                    randomNewMessageEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNewMessageEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                initialTotalunreadCount,
                initialChannelUnreadCount,
            ),
        )

        private fun unreadArgumentNotificationMessageNewEvent() = listOf(
            Arguments.of(
                listOf(
                    randomNotificationMessageNewEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNotificationMessageNewEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNotificationMessageNewEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = 0,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                initialTotalunreadCount,
                initialChannelUnreadCount,
            ),
            Arguments.of(
                listOf(
                    randomNotificationMessageNewEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = 0,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                initialTotalunreadCount,
                initialChannelUnreadCount,
            ),
        )

        private fun unreadArgumentNotificationChannelTruncatedEvent() = listOf(
            Arguments.of(
                listOf(
                    randomNotificationChannelTruncatedEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNewMessageEvent(
                        cid = randomCid,
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                initialTotalunreadCount,
                initialChannelUnreadCount,
            ),
        )

        private fun unreadArgumentMarkAllReadEvent() = listOf(
            Arguments.of(
                listOf(
                    randomMarkAllReadEvent(
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomMarkAllReadEvent(
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                totalUnreadCount,
                unreadChannelCount,
            ),
        )

        private fun unreadArgumentNotificationMarkReadEvent() = listOf(
            Arguments.of(
                listOf(
                    randomNotificationMarkReadEvent(
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNotificationMarkReadEvent(
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                totalUnreadCount,
                unreadChannelCount,
            ),
        )

        private fun unreadArgumentNotificationMarkUnreadEvent() = listOf(
            Arguments.of(
                listOf(
                    randomNotificationMarkUnreadEvent(
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                prepareFixtureWithReadCapability,
                totalUnreadCount,
                unreadChannelCount,
            ),
            Arguments.of(
                listOf(
                    randomNotificationMarkUnreadEvent(
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                totalUnreadCount,
                unreadChannelCount,
            ),
        )

        private fun unreadArgumentNotificationSoftUnreadClearedEvent() = listOf(
            Arguments.of(
                listOf(
                    randomNotificationSoftUnreadClearedEvent(
                        totalUnreadCount = totalUnreadCount,
                        unreadChannels = unreadChannelCount,
                    ),
                ),
                initialTotalunreadCount,
                initialChannelUnreadCount,
                neutralPrepareFixture,
                totalUnreadCount,
                unreadChannelCount,
            ),
        )
    }
}
