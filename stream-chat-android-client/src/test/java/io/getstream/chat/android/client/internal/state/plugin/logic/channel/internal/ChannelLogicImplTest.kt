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

package io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal

import io.getstream.chat.android.client.api.models.Pagination
import io.getstream.chat.android.client.api.models.QueryChannelRequest
import io.getstream.chat.android.client.channel.ChannelMessagesUpdateLogic
import io.getstream.chat.android.client.internal.state.plugin.state.channel.internal.ChannelStateImpl
import io.getstream.chat.android.client.internal.state.plugin.state.channel.internal.MarkReadResult
import io.getstream.chat.android.client.internal.state.plugin.state.channel.internal.MessagesPaginationManager
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomDate
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomPendingMessage
import io.getstream.chat.android.randomString
import io.getstream.chat.android.test.TestCoroutineExtension
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

@Suppress("LargeClass")
internal class ChannelLogicImplTest {

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }

    private lateinit var paginationManager: MessagesPaginationManager

    private lateinit var stateImpl: ChannelStateImpl
    private lateinit var repository: RepositoryFacade
    private lateinit var mutableGlobalState: MutableGlobalState
    private lateinit var messagesUpdateLogic: ChannelMessagesUpdateLogic
    private lateinit var sut: ChannelLogicImpl

    private val cid = "messaging:123"
    private val currentUserId = "currentUser"

    @BeforeEach
    fun setUp() {
        paginationManager = mock()
        stateImpl = mock()
        repository = mock()
        mutableGlobalState = mock()
        messagesUpdateLogic = mock()

        // Stub channelData to return a default ChannelData
        val defaultChannelData = ChannelData(id = "123", type = "messaging")
        whenever(stateImpl.channelData).thenReturn(MutableStateFlow(defaultChannelData))
        whenever(stateImpl.channelConfig).thenReturn(MutableStateFlow(Config()))
        whenever(stateImpl.messages).thenReturn(MutableStateFlow(emptyList()))
        whenever(stateImpl.insideSearch).thenReturn(MutableStateFlow(false))
        whenever(stateImpl.paginationManager).thenReturn(paginationManager)

        // Stub global state
        whenever(mutableGlobalState.channelMutes).thenReturn(MutableStateFlow(emptyList()))

        sut = ChannelLogicImpl(
            cid = cid,
            messagesUpdateLogic = messagesUpdateLogic,
            repository = repository,
            state = stateImpl,
            mutableGlobalState = mutableGlobalState,
            userPresence = true,
            coroutineScope = testCoroutines.scope,
            getCurrentUserId = { currentUserId },
            now = { System.currentTimeMillis() },
        )
    }

    // region cid

    @Test
    fun `cid should match the constructor parameter`() {
        assertEquals(cid, sut.cid)
    }

    // endregion

    // region messagesUpdateLogic

    @Test
    fun `messagesUpdateLogic should return the injected instance`() {
        assertSame(messagesUpdateLogic, sut.messagesUpdateLogic)
    }

    // endregion

    // region setPaginationDirection

    @Nested
    inner class SetPaginationDirection {

        @Test
        fun `setPaginationDirection delegates to MessagesPaginationManager`() {
            // Given
            val query = QueryChannelRequest().withMessages(Pagination.LESS_THAN, "msgId", 30)
            // When
            sut.setPaginationDirection(query)
            // Then
            verify(paginationManager).begin(query)
        }

        @Test
        fun `setPaginationDirection skips notification updates`() {
            // Given
            val query = QueryChannelRequest().withMessages(30).apply { isNotificationUpdate = true }
            // When
            sut.setPaginationDirection(query)
            // Then
            verify(paginationManager, never()).begin(any())
        }

        @Test
        fun `setPaginationDirection skips queries without a message limit`() {
            // Given
            val query = QueryChannelRequest().withMessages(0)
            // When
            sut.setPaginationDirection(query)
            // Then
            verify(paginationManager, never()).begin(any())
        }
    }

    // endregion

    // region onQueryChannelResult - Success

    @Nested
    inner class OnQueryChannelResultSuccess {

        @Test
        fun `should end the first page load after the channel data is written`() {
            // Given
            val channel = randomChannel(id = "123", type = "messaging", messages = emptyList())
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            inOrder(stateImpl) {
                verify(stateImpl).upsertMembers(channel.members)
                verify(stateImpl).endFirstPageLoad()
            }
        }

        @Test
        fun `should keep the last known activeMemberCount when the channel has none`() {
            // Given
            val channel = randomChannel(id = "123", type = "messaging", messages = emptyList(), activeMemberCount = null)
            // When
            sut.onQueryChannelResult(QueryChannelRequest().withMessages(30), Result.Success(channel))
            // Then
            val captor = argumentCaptor<(ChannelData?) -> ChannelData?>()
            verify(stateImpl).updateChannelData(captor.capture())
            val current = ChannelData(id = "123", type = "messaging", activeMemberCount = 7)
            assertEquals(7, captor.firstValue(current)?.activeMemberCount)
        }

        @Test
        fun `should reset recovery state on success with message limit`() {
            // Given
            val messages = listOf(randomMessage(id = "m1"), randomMessage(id = "m2"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).setRecoveryNeeded(false)
        }

        @Test
        fun `should not reset recovery state on success with notification update`() {
            // Given
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(30).apply { isNotificationUpdate = true }
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl, never()).setRecoveryNeeded(false)
        }

        @Test
        fun `should not reset recovery state on success with zero message limit`() {
            // Given
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest()
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl, never()).setRecoveryNeeded(false)
        }

        @Test
        fun `should update channel data on success`() {
            // Given
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 5,
                watcherCount = 3,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).updateChannelData(any<(ChannelData?) -> ChannelData?>())
        }

        @Test
        fun `should update member count on success`() {
            // Given
            val memberCount = 42
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = memberCount,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).setMemberCount(memberCount)
        }

        @Test
        fun `should upsert members on success`() {
            // Given
            val members = listOf(randomMember(), randomMember())
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = members,
                watchers = emptyList(),
                read = emptyList(),
                memberCount = members.size,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).upsertMembers(members)
        }

        @Test
        fun `should upsert watchers on success`() {
            // Given
            val watchers = listOf(User(id = "user1"), User(id = "user2"))
            val watcherCount = 2
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = watchers,
                read = emptyList(),
                memberCount = 0,
                watcherCount = watcherCount,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).upsertWatchers(watchers, watcherCount)
        }

        @Test
        fun `should update reads on success`() {
            // Given
            val reads = listOf(randomChannelUserRead(), randomChannelUserRead())
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = reads,

                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).updateReads(reads, fromServer = true)
        }

        @Test
        fun `should update channel config on success`() {
            // Given
            val config = Config(name = "test-config", typingEventsEnabled = false)
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
                config = config,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).setChannelConfig(config)
        }

        @Test
        fun `should add pinned messages on success`() {
            // Given
            val pinnedMessages = listOf(randomMessage(id = "p1", pinned = true))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            ).copy(pinnedMessages = pinnedMessages)
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).addPinnedMessages(pinnedMessages)
        }

        @Test
        fun `should reset loading states on success`() {
            // Given
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(30)
            val result = Result.Success(channel)
            // When
            sut.onQueryChannelResult(query, result)
            // Then
            verify(paginationManager).end(query, result)
        }

        @Test
        fun `should end pagination after the older page is applied`() {
            // Given
            val messages = listOf(randomMessage(id = "m1"), randomMessage(id = "m2"))
            val channel = randomChannel(id = "123", type = "messaging", messages = messages)
            val query = QueryChannelRequest().withMessages(Pagination.LESS_THAN, "msgId", 30)
            val result = Result.Success(channel)
            // When
            sut.onQueryChannelResult(query, result)
            // Then
            inOrder(stateImpl, paginationManager) {
                verify(stateImpl).upsertMessages(messages)
                verify(paginationManager).end(query, result)
            }
        }

        @Test
        fun `should end pagination as a failure when applying the page fails`() {
            // Given
            val channel = randomChannel(id = "123", type = "messaging", messages = listOf(randomMessage()))
            val query = QueryChannelRequest().withMessages(Pagination.LESS_THAN, "msgId", 30)
            whenever(stateImpl.upsertMessages(any(), any())).thenThrow(IllegalStateException())
            // When
            assertThrows<IllegalStateException> { sut.onQueryChannelResult(query, Result.Success(channel)) }
            // Then
            verify(paginationManager).end(eq(query), argThat { this is Result.Failure })
        }

        @Test
        fun `should not update messages when limit is zero`() {
            // Given
            val messages = listOf(randomMessage(id = "m1"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest() // No message limit set (defaults to 0)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl, never()).setMessages(any())
            verify(stateImpl, never()).upsertMessages(any(), any())
            verify(stateImpl, never()).clearCachedLatestMessages()
            verify(stateImpl, never()).setInsideSearch(any())
        }
    }

    // endregion

    // region onQueryChannelResult - Success - Message updates

    @Nested
    inner class OnQueryChannelResultMessageUpdates {

        @Test
        fun `should replace messages when loading latest messages (no filtering)`() {
            // Given
            val messages = listOf(randomMessage(id = "m1"), randomMessage(id = "m2"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).clearCachedLatestMessages()
            verify(stateImpl).setMessages(messages)
            verify(stateImpl).setInsideSearch(false)
        }

        @Test
        fun `should cache latest messages and set inside search when loading around id while not in search`() {
            // Given
            whenever(stateImpl.insideSearch).thenReturn(MutableStateFlow(false))
            val messages = listOf(randomMessage(id = "m1"), randomMessage(id = "m2"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(Pagination.AROUND_ID, "m1", 30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).cacheLatestMessages()
            verify(stateImpl).setMessages(messages)
            verify(stateImpl).setInsideSearch(true)
        }

        @Test
        fun `should replace messages without caching when loading around id while already in search`() {
            // Given
            whenever(stateImpl.insideSearch).thenReturn(MutableStateFlow(true))
            val messages = listOf(randomMessage(id = "m1"), randomMessage(id = "m2"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(Pagination.AROUND_ID, "m1", 30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl, never()).cacheLatestMessages()
            verify(stateImpl).setMessages(messages)
        }

        @Test
        fun `should upsert messages and trim oldest when loading newer messages`() {
            // Given — limit=30, messages.size=30 → endReached=false
            val messages = (1..30).map { randomMessage(id = "m$it") }
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(Pagination.GREATER_THAN, "m0", 30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            verify(stateImpl).upsertMessages(messages)
            verify(stateImpl).trimOldestMessages()
        }

        @Test
        fun `should clear cache and exit search when loading newer messages reaches end`() {
            // Given (limit=30, messages.size=5, so endReached=true)
            val messages = (1..5).map { randomMessage(id = "m$it") }
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(Pagination.GREATER_THAN, "m0", 30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).clearCachedLatestMessages()
            verify(stateImpl).setInsideSearch(false)
        }

        @Test
        fun `should not clear cache when loading newer messages and not reached end`() {
            // Given (limit=5, messages.size=5, so endReached=false)
            val messages = (1..5).map { randomMessage(id = "m$it") }
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(Pagination.GREATER_THAN, "m0", 5)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl, never()).clearCachedLatestMessages()
            verify(stateImpl, never()).setInsideSearch(any())
        }

        @Test
        fun `should upsert messages and trim newest when loading older messages`() {
            // Given
            val messages = (1..10).map { randomMessage(id = "m$it") }
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            val query = QueryChannelRequest().withMessages(Pagination.LESS_THAN, "m20", 30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl).upsertMessages(messages)
            verify(stateImpl).trimNewestMessages()
        }
    }

    // endregion

    // region onQueryChannelResult - Failure

    @Nested
    inner class OnQueryChannelResultFailure {

        @Test
        fun `should end the first page load`() {
            // Given
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Failure(Error.GenericError("Temporary error")))
            // Then
            verify(stateImpl).endFirstPageLoad()
        }

        @Test
        fun `should set recovery needed for non-permanent error`() {
            // Given
            val error = Error.GenericError("Temporary error")
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Failure(error))
            // Then
            verify(stateImpl).setRecoveryNeeded(recoveryNeeded = true)
        }

        @Test
        fun `should not set recovery needed for permanent error`() {
            // Given - NetworkError with a non-temporary status code (e.g. 400) is permanent
            val error = Error.NetworkError(
                message = "Bad request",
                serverErrorCode = 4,
                statusCode = 400,
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Failure(error))
            // Then
            verify(stateImpl).setRecoveryNeeded(recoveryNeeded = false)
        }

        @Test
        fun `should reset loading states on failure`() {
            // Given
            val error = Error.GenericError("Error")
            val query = QueryChannelRequest().withMessages(30)
            val result = Result.Failure(error)
            // When
            sut.onQueryChannelResult(query, result)
            // Then
            verify(paginationManager).end(query, result)
        }
    }

    // endregion

    // region updateStateFromDatabase

    @Nested
    inner class UpdateStateFromDatabase {

        @Test
        fun `should return early when query is notification update`() = runTest {
            // Given
            val query = QueryChannelRequest().withMessages(30).apply { isNotificationUpdate = true }
            // When
            sut.updateStateFromDatabase(query)
            // Then
            verify(repository, never()).selectChannel(any())
        }

        @Test
        fun `should return early when query is filtering messages`() = runTest {
            // Given
            val query = QueryChannelRequest().withMessages(Pagination.LESS_THAN, "msgId", 30)
            // When
            sut.updateStateFromDatabase(query)
            // Then
            verify(repository, never()).selectChannel(any())
        }

        @Test
        fun `should return early when channel not found in database`() = runTest {
            // Given
            val query = QueryChannelRequest().withMessages(30)
            whenever(repository.selectChannel(cid)).thenReturn(null)
            // When
            sut.updateStateFromDatabase(query)
            // Then
            verify(repository).selectChannel(cid)
            verify(stateImpl, never()).setMessages(any())
        }

        @Test
        fun `should update state when channel found in database`() = runTest {
            // Given
            val dbChannel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 3,
                watcherCount = 0,
            )
            val messages = listOf(randomMessage(id = "m1", createdAt = Date(1000)))
            val query = QueryChannelRequest().withMessages(30)
            whenever(repository.selectChannel(cid)).thenReturn(dbChannel)
            whenever(repository.selectMessagesForChannel(any(), any())).thenReturn(messages)
            // When
            sut.updateStateFromDatabase(query)
            // Then
            verify(repository).selectChannel(cid)
            verify(stateImpl).updateChannelData(any<(ChannelData?) -> ChannelData?>())
        }

        @Test
        fun `should set oldest message and local-only messages on state after loading from database`() = runTest {
            // Given
            val dbChannel = randomChannel(id = "123", type = "messaging", messages = emptyList())
            val olderMessage = randomMessage(id = "m1", createdAt = Date(1000))
            val newerMessage = randomMessage(id = "m2", createdAt = Date(2000))
            val messages = listOf(newerMessage, olderMessage)
            val localOnlyMessages = listOf(randomMessage(id = "lo1"), randomMessage(id = "lo2"))
            val query = QueryChannelRequest().withMessages(30)
            whenever(repository.selectChannel(cid)).thenReturn(dbChannel)
            whenever(repository.selectMessagesForChannel(any(), any())).thenReturn(messages)
            whenever(repository.selectLocalOnlyMessagesForChannel(cid)).thenReturn(localOnlyMessages)
            // When
            sut.updateStateFromDatabase(query)
            // Then
            verify(paginationManager).setOldestMessage(olderMessage)
            verify(repository).selectLocalOnlyMessagesForChannel(cid)
            verify(stateImpl).setLocalOnlyMessages(localOnlyMessages)
        }

        @Test
        fun `should set oldest message as null when no messages are loaded from database`() = runTest {
            // Given
            val dbChannel = randomChannel(id = "123", type = "messaging", messages = emptyList())
            val query = QueryChannelRequest().withMessages(30)
            whenever(repository.selectChannel(cid)).thenReturn(dbChannel)
            whenever(repository.selectMessagesForChannel(any(), any())).thenReturn(emptyList())
            // When
            sut.updateStateFromDatabase(query)
            // Then
            verify(paginationManager).setOldestMessage(null)
        }
    }

    // endregion

    // region getMessage

    @Test
    fun `getMessage should delegate to stateImpl`() {
        // Given
        val messageId = "msg1"
        val message = randomMessage(id = messageId)
        whenever(stateImpl.getMessageById(messageId)).thenReturn(message)
        // When
        val result = sut.getMessage(messageId)
        // Then
        assertEquals(message, result)
        verify(stateImpl).getMessageById(messageId)
    }

    @Test
    fun `getMessage should return null when message not found`() {
        // Given
        whenever(stateImpl.getMessageById("unknown")).thenReturn(null)
        // When
        val result = sut.getMessage("unknown")
        // Then
        assertNull(result)
    }

    // endregion

    // region upsertMessage

    @Test
    fun `upsertMessage should delegate to stateImpl`() {
        // Given
        val message = randomMessage(id = "msg1")
        // When
        sut.upsertMessage(message)
        // Then
        verify(stateImpl).upsertMessage(message)
    }

    // endregion

    // region updateLastMessageAt

    @Test
    fun `updateLastMessageAt should delegate to stateImpl`() {
        // Given
        val message = randomMessage(id = "msg1")
        // When
        sut.updateLastMessageAt(message)
        // Then
        verify(stateImpl).updateLastMessageAt(message)
    }

    // endregion

    // region deleteMessage

    @Test
    fun `deleteMessage should delegate to stateImpl with message id`() {
        // Given
        val message = randomMessage(id = "msg1")
        // When
        sut.deleteMessage(message)
        // Then
        verify(stateImpl).deleteMessage("msg1")
    }

    // endregion

    // region upsertMembers

    @Test
    fun `upsertMembers should delegate to stateImpl`() {
        // Given
        val members = listOf(randomMember(), randomMember())
        // When
        sut.upsertMembers(members)
        // Then
        verify(stateImpl).upsertMembers(members)
    }

    // endregion

    // region setHidden

    @Test
    fun `setHidden should delegate to stateImpl`() {
        // When
        sut.setHidden(true)
        // Then
        verify(stateImpl).setHidden(true)
    }

    @Test
    fun `setHidden false should delegate to stateImpl`() {
        // When
        sut.setHidden(false)
        // Then
        verify(stateImpl).setHidden(false)
    }

    // endregion

    // region hideMessagesBefore

    @Test
    fun `hideMessagesBefore should delegate to stateImpl`() {
        // Given
        val date = randomDate()
        // When
        sut.hideMessagesBefore(date)
        // Then
        verify(stateImpl).hideMessagesBefore(date)
    }

    // endregion

    // region removeMessagesBefore

    @Test
    fun `removeMessagesBefore should delegate to stateImpl with null systemMessage`() {
        // Given
        val date = randomDate()
        // When
        sut.removeMessagesBefore(date)
        // Then
        verify(stateImpl).removeMessagesBefore(date)
    }

    // endregion

    // region setPushPreference

    @Test
    fun `setPushPreference should delegate to stateImpl`() {
        // Given
        val preference = PushPreference(level = null, disabledUntil = null)
        // When
        sut.setPushPreference(preference)
        // Then
        verify(stateImpl).setPushPreference(preference)
    }

    // endregion

    // region setRepliedMessage

    @Test
    fun `setRepliedMessage should delegate to stateImpl`() {
        // Given
        val message = randomMessage(id = "msg1")
        // When
        sut.setRepliedMessage(message)
        // Then
        verify(stateImpl).setRepliedMessage(message)
    }

    @Test
    fun `setRepliedMessage with null should delegate to stateImpl`() {
        // When
        sut.setRepliedMessage(null)
        // Then
        verify(stateImpl).setRepliedMessage(null)
    }

    // endregion

    // region markRead

    @Test
    fun `markRead should delegate to stateImpl and return result`() {
        // Given
        whenever(stateImpl.markRead()).thenReturn(MarkReadResult.RemoteRequired)
        // When
        val result = sut.markRead()
        // Then
        assertEquals(MarkReadResult.RemoteRequired, result)
        verify(stateImpl).markRead()
    }

    @Test
    fun `markRead should return the result from stateImpl`() {
        // Given
        whenever(stateImpl.markRead()).thenReturn(MarkReadResult.NotNeeded)
        // When
        val result = sut.markRead()
        // Then
        assertEquals(MarkReadResult.NotNeeded, result)
    }

    @Test
    fun `markRead persists the reset read when handled locally`() = runTest {
        // Given
        val reads = listOf(randomChannelUserRead())
        whenever(stateImpl.markRead()).thenReturn(MarkReadResult.HandledLocally)
        whenever(stateImpl.cid).thenReturn(cid)
        whenever(stateImpl.reads).thenReturn(MutableStateFlow(reads))
        // When
        sut.markRead()
        // Then
        verify(repository).upsertChannelReads(cid, reads)
    }

    @Test
    fun `markRead does not persist when not handled locally`() = runTest {
        // Given
        whenever(stateImpl.markRead()).thenReturn(MarkReadResult.RemoteRequired)
        // When
        sut.markRead()
        // Then
        verify(repository, never()).upsertChannelReads(any(), any())
    }

    @Test
    fun `markRead does not persist when the state has no reads`() = runTest {
        // Given
        whenever(stateImpl.markRead()).thenReturn(MarkReadResult.HandledLocally)
        whenever(stateImpl.reads).thenReturn(MutableStateFlow(emptyList()))
        // When
        sut.markRead()
        // Then
        verify(repository, never()).upsertChannelReads(any(), any())
    }

    // endregion

    // region typingEventsEnabled

    @Test
    fun `typingEventsEnabled should return config value`() {
        // Given
        val config = Config(typingEventsEnabled = true)
        whenever(stateImpl.channelConfig).thenReturn(MutableStateFlow(config))
        // Recreate SUT to pick up updated config mock
        sut = ChannelLogicImpl(
            cid = cid,
            messagesUpdateLogic = messagesUpdateLogic,
            repository = repository,
            state = stateImpl,
            mutableGlobalState = mutableGlobalState,
            userPresence = true,
            coroutineScope = testCoroutines.scope,
            getCurrentUserId = { currentUserId },
            now = { System.currentTimeMillis() },
        )
        // When
        val result = sut.typingEventsEnabled()
        // Then
        assertTrue(result)
    }

    @Test
    fun `typingEventsEnabled should return false when config disables it`() {
        // Given
        val config = Config(typingEventsEnabled = false)
        whenever(stateImpl.channelConfig).thenReturn(MutableStateFlow(config))
        sut = ChannelLogicImpl(
            cid = cid,
            messagesUpdateLogic = messagesUpdateLogic,
            repository = repository,
            state = stateImpl,
            mutableGlobalState = mutableGlobalState,
            userPresence = true,
            coroutineScope = testCoroutines.scope,
            getCurrentUserId = { currentUserId },
            now = { System.currentTimeMillis() },
        )
        // When
        val result = sut.typingEventsEnabled()
        // Then
        assertFalse(result)
    }

    // endregion

    // region getLastStartTypingEvent / setLastStartTypingEvent

    @Test
    fun `getLastStartTypingEvent should delegate to stateImpl`() {
        // Given
        val date = randomDate()
        whenever(stateImpl.getLastStartTypingEvent()).thenReturn(date)
        // When
        val result = sut.getLastStartTypingEvent()
        // Then
        assertEquals(date, result)
    }

    @Test
    fun `setLastStartTypingEvent should delegate to stateImpl`() {
        // Given
        val date = randomDate()
        // When
        sut.setLastStartTypingEvent(date)
        // Then
        verify(stateImpl).setLastStartTypingEvent(date)
    }

    @Test
    fun `setLastStartTypingEvent with null should delegate to stateImpl`() {
        // When
        sut.setLastStartTypingEvent(null)
        // Then
        verify(stateImpl).setLastStartTypingEvent(null)
    }

    // endregion

    // region setKeystrokeParentMessageId

    @Test
    fun `setKeystrokeParentMessageId should delegate to stateImpl`() {
        // Given
        val messageId = randomString()
        // When
        sut.setKeystrokeParentMessageId(messageId)
        // Then
        verify(stateImpl).setKeystrokeParentMessageId(messageId)
    }

    @Test
    fun `setKeystrokeParentMessageId with null should delegate to stateImpl`() {
        // When
        sut.setKeystrokeParentMessageId(null)
        // Then
        verify(stateImpl).setKeystrokeParentMessageId(null)
    }

    // endregion

    // region updateDataForChannel

    @Nested
    inner class UpdateDataForChannel {

        @Test
        fun `should end the first page load after the channel data is written`() = runTest {
            // Given
            val channel = randomChannel(id = "123", type = "messaging", messages = emptyList())
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then
            inOrder(stateImpl) {
                verify(stateImpl).upsertMembers(channel.members)
                verify(stateImpl).endFirstPageLoad()
            }
        }

        @Test
        fun `should update channel data`() = runTest {
            // Given
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 5,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(
                channel = channel,
                messageLimit = 30,
            )
            // Then
            verify(stateImpl).updateChannelData(any<(ChannelData?) -> ChannelData?>())
        }

        @Test
        fun `should keep the last known activeMemberCount when the channel has none`() = runTest {
            val update = updateChannelDataFor(randomChannel(id = "123", activeMemberCount = null))

            val current = ChannelData(id = "123", type = "messaging", activeMemberCount = 7)
            assertEquals(7, update(current)?.activeMemberCount)
        }

        @Test
        fun `should take activeMemberCount from the channel when present`() = runTest {
            val update = updateChannelDataFor(randomChannel(id = "123", activeMemberCount = 5))

            val current = ChannelData(id = "123", type = "messaging", activeMemberCount = 7)
            assertEquals(5, update(current)?.activeMemberCount)
        }

        private suspend fun updateChannelDataFor(channel: Channel): (ChannelData?) -> ChannelData? {
            sut.updateDataForChannel(channel = channel, messageLimit = 0)
            val captor = argumentCaptor<(ChannelData?) -> ChannelData?>()
            verify(stateImpl).updateChannelData(captor.capture())
            return captor.firstValue
        }

        @Test
        fun `should set the channel config before updating reads`() = runTest {
            // The read merge checks the config to protect locally tracked reads, so the config
            // must be up to date before the reads are merged.
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = listOf(randomChannelUserRead()),
                memberCount = 5,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 0)
            // Then
            inOrder(stateImpl) {
                verify(stateImpl).setChannelConfig(channel.config)
                verify(stateImpl).updateReads(channel.read)
            }
        }

        @Test
        fun `should update member count`() = runTest {
            // Given
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 42,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then
            verify(stateImpl).setMemberCount(42)
        }

        @Test
        fun `should upsert members`() = runTest {
            // Given
            val members = listOf(randomMember(), randomMember())
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = members,
                watchers = emptyList(),
                read = emptyList(),
                memberCount = members.size,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then
            verify(stateImpl).upsertMembers(members)
        }

        @Test
        fun `should upsert watchers`() = runTest {
            // Given
            val watchers = listOf(User(id = "u1"), User(id = "u2"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = watchers,
                read = emptyList(),
                memberCount = 0,
                watcherCount = 2,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then
            verify(stateImpl).upsertWatchers(watchers, 2)
        }

        @Test
        fun `should update reads`() = runTest {
            // Given
            val reads = listOf(randomChannelUserRead())
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = reads,

                memberCount = 0,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then
            verify(stateImpl).updateReads(reads)
        }

        @Test
        fun `should mark reads from a server response as such`() = runTest {
            // Given
            val reads = listOf(randomChannelUserRead())
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = reads,
                memberCount = 0,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30, fromServer = true)
            // Then
            verify(stateImpl).updateReads(reads, fromServer = true)
        }

        @Test
        fun `updateDataForChannel from the server should add the locations of its messages`() = runTest {
            val active = randomLocation(messageId = "active")
            val ended = randomLocation(messageId = "ended")
            val channel = liveLocationChannel(
                activeLiveLocations = listOf(active),
                messageLocations = listOf(active.copy(latitude = active.latitude + 1), ended),
            )

            sut.updateDataForChannel(channel = channel, messageLimit = 30, fromServer = true)

            verify(mutableGlobalState).addLiveLocations(listOf(active, ended))
        }

        @Test
        fun `updateDataForChannel from stored data should add only the active live locations`() = runTest {
            val active = randomLocation(messageId = "active")
            val channel = liveLocationChannel(
                activeLiveLocations = listOf(active),
                messageLocations = listOf(randomLocation(messageId = "stored")),
            )

            sut.updateDataForChannel(channel = channel, messageLimit = 30, fromServer = false)

            verify(mutableGlobalState).addLiveLocations(listOf(active))
        }

        @Test
        fun `onQueryChannelResult should add the locations of the channel's messages`() = runTest {
            val active = randomLocation(messageId = "active")
            val ended = randomLocation(messageId = "ended")
            val channel = liveLocationChannel(
                activeLiveLocations = listOf(active),
                messageLocations = listOf(active.copy(latitude = active.latitude + 1), ended),
            )

            sut.onQueryChannelResult(QueryChannelRequest().withMessages(30), Result.Success(channel))

            verify(mutableGlobalState).addLiveLocations(listOf(active, ended))
        }

        @Test
        fun `updateDataForChannel from the server should not add the location of a deleted message`() = runTest {
            val channel = liveLocationChannel(
                activeLiveLocations = emptyList(),
                messageLocations = listOf(randomLocation(messageId = "deleted")),
                deletedAt = Date(),
            )

            sut.updateDataForChannel(channel = channel, messageLimit = 30, fromServer = true)

            verify(mutableGlobalState).addLiveLocations(emptyList())
        }

        @Test
        fun `updateDataForChannel from the server should not add the location of a message deleted for me`() =
            runTest {
                val channel = liveLocationChannel(
                    activeLiveLocations = emptyList(),
                    messageLocations = listOf(randomLocation(messageId = "deleted")),
                    deletedForMe = true,
                )

                sut.updateDataForChannel(channel = channel, messageLimit = 30, fromServer = true)

                verify(mutableGlobalState).addLiveLocations(emptyList())
            }

        @Test
        fun `updateDataForChannel from the server should remove the location of a deleted message, also a listed one`() =
            runTest {
                val location = randomLocation(messageId = "deleted")
                val channel = liveLocationChannel(
                    activeLiveLocations = listOf(location),
                    messageLocations = listOf(location),
                    deletedAt = Date(),
                )

                sut.updateDataForChannel(channel = channel, messageLimit = 30, fromServer = true)

                verify(mutableGlobalState).removeLiveLocations(setOf("deleted"))
                verify(mutableGlobalState).addLiveLocations(emptyList())
            }

        private fun liveLocationChannel(
            activeLiveLocations: List<Location>,
            messageLocations: List<Location>,
            deletedAt: Date? = null,
            deletedForMe: Boolean = false,
        ) = randomChannel(
            id = "123",
            type = "messaging",
            messages = messageLocations.map {
                randomMessage(
                    id = it.messageId,
                    sharedLocation = it,
                    deletedAt = deletedAt,
                    deletedForMe = deletedForMe,
                )
            },
            members = emptyList(),
            watchers = emptyList(),
            read = emptyList(),
            memberCount = 0,
            watcherCount = 0,
            activeLiveLocations = activeLiveLocations,
        )

        @Test
        fun `should update channel config`() = runTest {
            // Given
            val config = Config(name = "test")
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
                config = config,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then
            verify(stateImpl).setChannelConfig(config)
        }

        @Test
        fun `should set messages sorted by createdAt when messageLimit is positive`() = runTest {
            // Given - messages in descending order (as returned by the DB query)
            val olderMessage = randomMessage(id = "m1", createdAt = Date(1000L), createdLocallyAt = null)
            val newerMessage = randomMessage(id = "m2", createdAt = Date(2000L), createdLocallyAt = null)
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = listOf(newerMessage, olderMessage), // DESC from DB
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then - messages must be sorted ascending before being set into state
            verify(stateImpl).setMessages(listOf(olderMessage, newerMessage))
        }

        @Test
        fun `should set end of older messages based on message count vs limit`() = runTest {
            // Given (messageLimit=30, messages.size=2, so endOfOlder=true)
            val messages = listOf(randomMessage(id = "m1"), randomMessage(id = "m2"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then
            verify(paginationManager).setEndOfOlderMessages(true)
        }

        @Test
        fun `should set end of older messages to false when messages fill the limit`() = runTest {
            // Given (messageLimit=2, messages.size=2, so endOfOlder=false)
            val messages = listOf(randomMessage(id = "m1"), randomMessage(id = "m2"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 2)
            // Then
            verify(paginationManager).setEndOfOlderMessages(false)
        }

        @Test
        fun `should not set messages when messageLimit is zero`() = runTest {
            // Given
            val messages = listOf(randomMessage(id = "m1"))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = messages,
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 0)
            // Then
            verify(stateImpl, never()).setMessages(any())
            verify(paginationManager, never()).setEndOfOlderMessages(any())
        }

        @Test
        fun `should add pinned messages`() = runTest {
            // Given
            val pinnedMessages = listOf(randomMessage(id = "p1", pinned = true))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            ).copy(pinnedMessages = pinnedMessages)
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 0)
            // Then
            verify(stateImpl).addPinnedMessages(pinnedMessages)
        }

        @Test
        fun `should set pending messages from channel response`() = runTest {
            // Given
            val pendingMsg = randomMessage(id = "pm1")
            val pendingMessages = listOf(randomPendingMessage(message = pendingMsg))
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
                pendingMessages = pendingMessages,
            )
            // When
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            // Then
            verify(stateImpl).setPendingMessages(listOf(pendingMsg))
        }

        @Test
        fun `should upsert messages when state has messages and incoming are contiguous`() = runTest {
            val existingMsg = randomMessage(id = "existing", createdAt = Date(1000L), createdLocallyAt = null)
            whenever(stateImpl.messages).thenReturn(MutableStateFlow(listOf(existingMsg)))
            val incomingMsg = randomMessage(id = "new", createdAt = Date(500L), createdLocallyAt = null)
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = listOf(incomingMsg),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            verify(stateImpl).upsertMessages(listOf(incomingMsg), preserveAttachmentUrls = true)
            verify(stateImpl, never()).setMessages(any())
            verify(stateImpl, never()).upsertCachedLatestMessages(any(), any())
            verify(paginationManager, never()).setEndOfNewerMessages(any())
        }

        @Test
        fun `should cache incoming and signal newer messages when gap is detected`() = runTest {
            val existingMsg = randomMessage(id = "old", createdAt = Date(1000L), createdLocallyAt = null)
            whenever(stateImpl.messages).thenReturn(MutableStateFlow(listOf(existingMsg)))
            val incomingMsg = randomMessage(id = "new", createdAt = Date(5000L), createdLocallyAt = null)
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = listOf(incomingMsg),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            verify(stateImpl).upsertCachedLatestMessages(listOf(incomingMsg), preserveAttachmentUrls = true)
            verify(stateImpl).setInsideSearch(true)
            verify(paginationManager).setEndOfNewerMessages(false)
            verify(stateImpl, never()).setMessages(any())
            verify(stateImpl, never()).upsertMessages(any(), any())
            verify(paginationManager, never()).setEndOfOlderMessages(any())
        }

        @Test
        fun `should refresh cached latest messages when already inside search`() = runTest {
            val existingMsg = randomMessage(id = "mid", createdAt = Date(1000L), createdLocallyAt = null)
            whenever(stateImpl.messages).thenReturn(MutableStateFlow(listOf(existingMsg)))
            whenever(stateImpl.insideSearch).thenReturn(MutableStateFlow(true))
            val incomingMsg = randomMessage(id = "latest", createdAt = Date(5000L), createdLocallyAt = null)
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = listOf(incomingMsg),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            sut.updateDataForChannel(channel = channel, messageLimit = 30)
            verify(stateImpl).upsertCachedLatestMessages(listOf(incomingMsg), preserveAttachmentUrls = true)
            verify(stateImpl, never()).setMessages(any())
            verify(stateImpl, never()).upsertMessages(any(), any())
            verify(stateImpl, never()).setInsideSearch(any())
            verify(paginationManager, never()).setEndOfNewerMessages(any())
        }

        @Test
        fun `should replace messages when shouldRefreshMessages is true regardless of existing state`() = runTest {
            val existingMsg = randomMessage(id = "old", createdAt = Date(1000L), createdLocallyAt = null)
            whenever(stateImpl.messages).thenReturn(MutableStateFlow(listOf(existingMsg)))
            val incomingMsg = randomMessage(id = "new", createdAt = Date(5000L), createdLocallyAt = null)
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = listOf(incomingMsg),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
            )
            sut.updateDataForChannel(channel = channel, messageLimit = 30, shouldRefreshMessages = true)
            verify(stateImpl).setMessages(listOf(incomingMsg))
            verify(stateImpl, never()).upsertMessages(any(), any())
            verify(stateImpl, never()).upsertCachedLatestMessages(any(), any())
        }
    }

    // endregion

    // region pending date range — onQueryChannelResult

    @Nested
    inner class PendingDateRange {

        @Test
        fun `should call setPendingMessages when loading latest messages`() {
            // Given
            val pendingMsg = randomMessage(id = "pm1")
            val channel = randomChannel(
                id = "123",
                type = "messaging",
                messages = emptyList(),
                members = emptyList(),
                watchers = emptyList(),
                read = emptyList(),
                memberCount = 0,
                watcherCount = 0,
                pendingMessages = listOf(randomPendingMessage(message = pendingMsg)),
            )
            val query = QueryChannelRequest().withMessages(30)
            // When
            sut.onQueryChannelResult(query, Result.Success(channel))
            // Then
            verify(stateImpl, atLeastOnce()).setPendingMessages(listOf(pendingMsg))
        }
    }

    // endregion
}
