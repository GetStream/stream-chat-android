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

import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.test.randomReactionNewEvent
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomChannelUserRead
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.`should be equal to`
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * Covers the whole-channel unread mark that [EventHandlerSequential] stores for a channel on reaction events.
 */
internal class EventHandlerSequentialSoftUnreadTest {

    private val currentUser = randomUser()

    private val storedChannel = randomChannel(
        read = listOf(randomChannelUserRead(user = currentUser, unreadMessages = 0, softUnread = true)),
    )

    @Test
    fun `When the current user reacts, should clear the stored mark`() = runTest {
        val event = randomReactionNewEvent(cid = storedChannel.cid, user = currentUser)

        val repos = handle(event)

        val inserted = argumentCaptor<Collection<Channel>>()
        verify(repos).insertChannels(inserted.capture())
        inserted.firstValue.single().read.single { it.user.id == currentUser.id }.softUnread `should be equal to` false
    }

    @Test
    fun `When another user reacts, should keep the stored mark`() = runTest {
        val event = randomReactionNewEvent(cid = storedChannel.cid)

        val repos = handle(event)

        val inserted = argumentCaptor<Collection<Channel>>()
        verify(repos).insertChannels(inserted.capture())
        inserted.firstValue.single().read.single { it.user.id == currentUser.id }.softUnread `should be equal to` true
    }

    private suspend fun TestScope.handle(event: ChatEvent): RepositoryFacade {
        val repos: RepositoryFacade = mock()
        whenever(repos.selectMessages(any())) doReturn emptyList()
        whenever(repos.selectChannels(any())) doReturn listOf(storedChannel)
        whenever(repos.selectThreads(any())) doReturn emptyList()
        val handler = EventHandlerSequentialTest.Fixture()
            .withCurrentUser(currentUser)
            .withRepositoryFacade(repos)
            .get(this)

        handler.handleEvents(event)
        return repos
    }
}
