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

package io.getstream.chat.android.state.event.handler.internal

import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ReactionUpdateEvent
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.test.randomChannelTruncatedEvent
import io.getstream.chat.android.client.test.randomMessageUpdateEvent
import io.getstream.chat.android.client.test.randomNewMessageEvent
import io.getstream.chat.android.client.test.randomNotificationChannelTruncatedEvent
import io.getstream.chat.android.client.test.randomNotificationSoftUnreadClearedEvent
import io.getstream.chat.android.client.test.randomReactionNewEvent
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.EventType
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomReaction
import io.getstream.chat.android.randomUser
import io.getstream.chat.android.state.plugin.state.global.internal.MutableGlobalState
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.`should be equal to`
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

/**
 * Covers the whole-channel unread mark that [EventHandlerSequential] stores for a channel, and the unread thread count
 * the server sends when it clears the mark.
 */
internal class EventHandlerSequentialSoftUnreadTest {

    private val currentUser = randomUser()

    private val cid = "messaging:soft-unread"

    private val existingMessage = message(id = "existing", createdAt = Date(1_000), userId = currentUser.id)

    private val storedChannel = randomChannel(
        id = "soft-unread",
        type = "messaging",
        messages = listOf(existingMessage),
        read = listOf(
            randomChannelUserRead(
                user = currentUser,
                lastReceivedEventDate = Date(1_000),
                unreadMessages = 0,
                softUnread = true,
            ),
        ),
        hidden = false,
    )

    @Test
    fun `When the current user reacts, should clear the stored mark`() = runTest {
        val event = randomReactionNewEvent(cid = storedChannel.cid, user = currentUser)

        storedMarkAfter(event) `should be equal to` false
    }

    @Test
    fun `When another user reacts, should keep the stored mark`() = runTest {
        val event = randomReactionNewEvent(cid = storedChannel.cid)

        storedMarkAfter(event) `should be equal to` true
    }

    @Test
    fun `When the channel is truncated, should keep the stored mark`() = runTest {
        val event = randomChannelTruncatedEvent(cid = storedChannel.cid, channel = storedChannel.copy(read = emptyList()))

        storedMarkAfter(event) `should be equal to` true
    }

    @Test
    fun `When the current user updates a reaction, should clear the stored mark`() = runTest {
        val event = ReactionUpdateEvent(
            type = EventType.REACTION_UPDATED,
            createdAt = Date(2_000),
            rawCreatedAt = "",
            user = currentUser,
            cid = storedChannel.cid,
            channelType = storedChannel.type,
            channelId = storedChannel.id,
            message = existingMessage,
            reaction = randomReaction(messageId = existingMessage.id, user = currentUser),
        )

        storedMarkAfter(event) `should be equal to` false
    }

    @Test
    fun `When the channel is truncated through a notification, should keep the stored mark`() = runTest {
        val event = randomNotificationChannelTruncatedEvent(
            cid = storedChannel.cid,
            channel = storedChannel.copy(read = emptyList()),
        )

        storedMarkAfter(event) `should be equal to` true
    }

    @Test
    fun `When the current user sends a new message, should clear the stored mark`() = runTest {
        // Older than the last message, so it is not counted: only the own-message rule can clear the mark.
        val newMessage = message(id = "new", createdAt = Date(500), userId = currentUser.id)
        val event = randomNewMessageEvent(
            createdAt = Date(2_000),
            cid = storedChannel.cid,
            user = currentUser,
            message = newMessage,
        )

        storedMarkAfter(event) `should be equal to` false
    }

    @Test
    fun `When the current user edits a message, should keep the stored mark`() = runTest {
        val event = randomMessageUpdateEvent(
            createdAt = Date(2_000),
            cid = storedChannel.cid,
            user = currentUser,
            message = existingMessage.copy(text = "edited"),
        )

        storedMarkAfter(event) `should be equal to` true
    }

    @Test
    fun `When the server clears the mark, should clear the stored mark`() = runTest {
        val event = randomNotificationSoftUnreadClearedEvent(cid = storedChannel.cid, user = currentUser)

        storedMarkAfter(event) `should be equal to` false
    }

    @Test
    fun `When the server clears the mark, should apply the unread thread count it carries`() = runTest {
        val event = randomNotificationSoftUnreadClearedEvent(cid = storedChannel.cid, unreadThreads = 3)

        unreadThreadsAfter(event, initial = 7) `should be equal to` 3
    }

    @Test
    fun `When the server clears the mark without an unread thread count, should keep the current one`() = runTest {
        val event = randomNotificationSoftUnreadClearedEvent(cid = storedChannel.cid, unreadThreads = null)

        unreadThreadsAfter(event, initial = 7) `should be equal to` 7
    }

    private fun message(id: String, createdAt: Date, userId: String): Message = randomMessage(
        id = id,
        cid = cid,
        user = randomUser(id = userId),
        createdAt = createdAt,
        createdLocallyAt = null,
        parentId = null,
        deletedAt = null,
        deletedForMe = false,
        silent = false,
        shadowed = false,
    )

    private suspend fun TestScope.unreadThreadsAfter(event: ChatEvent, initial: Int): Int {
        val repos: RepositoryFacade = mock()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn listOf(storedChannel)
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val globalState = MutableGlobalState(currentUser.id).apply { setUnreadThreadsCount(initial) }
        val handler = EventHandlerSequentialTest.Fixture()
            .withCurrentUser(currentUser)
            .withRepositoryFacade(repos)
            .withMutableGlobalState(globalState)
            .get(this)

        handler.handleEvents(event)

        return globalState.unreadThreadsCount.value
    }

    private suspend fun TestScope.storedMarkAfter(event: ChatEvent): Boolean {
        val repos: RepositoryFacade = mock()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn listOf(storedChannel)
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val handler = EventHandlerSequentialTest.Fixture()
            .withCurrentUser(currentUser)
            .withRepositoryFacade(repos)
            .get(this)

        handler.handleEvents(event)

        val inserted = argumentCaptor<Collection<Channel>>()
        verify(repos, atLeastOnce()).insertChannels(inserted.capture())
        return inserted.lastValue.single { it.cid == storedChannel.cid }
            .read.single { it.user.id == currentUser.id }
            .softUnread
    }
}
