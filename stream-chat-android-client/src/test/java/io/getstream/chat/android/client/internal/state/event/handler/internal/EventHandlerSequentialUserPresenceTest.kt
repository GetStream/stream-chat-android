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

import io.getstream.chat.android.client.Mother.randomUserPresenceChangedEvent
import io.getstream.chat.android.client.api.MessageBufferConfig
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.events.UserUpdatedEvent
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.QueryChannelsLogic
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.internal.TypingStore
import io.getstream.chat.android.client.keepCurrentUserStateIn
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.utils.internal.ChannelId
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomMember
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.util.Date

/**
 * Covers the [EventHandlerSequential] handling of presence and user updates of other users: the user is stored,
 * and the channels that hold them get their latest state.
 */
internal class EventHandlerSequentialUserPresenceTest {

    private val currentUser = randomUser()
    private val channelLogic: ChannelLogic = mock()
    private val queryChannelsLogic: QueryChannelsLogic = mock {
        onBlocking { parseChatEventResults(any()) } doReturn emptyList()
    }
    private val repos: RepositoryFacade = mock {
        onBlocking { selectChannels(any()) } doReturn emptyList()
        onBlocking { selectMessages(any()) } doReturn emptyList()
        onBlocking { selectThreads(any()) } doReturn emptyList()
    }

    @Test
    fun `When a user comes online, should store the user as online`() = runTest {
        val user = randomUser(online = true)

        createEventHandler(scope = this, members = listOf(user)).handleEvents(randomUserPresenceChangedEvent(user = user))

        assertEquals(user, storedUsers().last { it.id == user.id })
    }

    @Test
    fun `When another user is updated, should store the updated user`() = runTest {
        val user = randomUser(name = "New")
        val event = UserUpdatedEvent(type = "user.updated", createdAt = Date(), rawCreatedAt = "", user = user)

        createEventHandler(scope = this, members = listOf(user)).handleEvents(event)

        assertEquals(user, storedUsers().last { it.id == user.id })
    }

    @Test
    fun `When another user is updated, should give the open channels the update`() = runTest {
        val user = randomUser(name = "New")
        val event = UserUpdatedEvent(type = "user.updated", createdAt = Date(), rawCreatedAt = "", user = user)

        createEventHandler(scope = this, members = listOf(user)).handleEvents(event)

        verify(channelLogic).handleEvent(event)
    }

    @Test
    fun `When a user who is not a member is updated, should give the open channels the update`() = runTest {
        val event = UserUpdatedEvent(type = "user.updated", createdAt = Date(), rawCreatedAt = "", user = randomUser())

        createEventHandler(scope = this, members = emptyList()).handleEvents(event)

        verify(channelLogic).handleEvent(event)
    }

    @Test
    fun `When a user who is not a member is updated and then changes presence, should give the open channels the last change`() =
        runTest {
            val user = randomUser(name = "New")
            val update = UserUpdatedEvent(type = "user.updated", createdAt = Date(1_000), rawCreatedAt = "", user = user)
            val presence = randomUserPresenceChangedEvent(user = user.copy(online = !user.online), createdAt = Date(2_000))

            createEventHandler(scope = this, members = emptyList()).handleEvents(update, presence)

            verify(channelLogic).handleEvent(presence)
        }

    @Test
    fun `When a user who is not a member changes presence, should not give the open channels the change`() = runTest {
        val event = randomUserPresenceChangedEvent(user = randomUser())

        createEventHandler(scope = this, members = emptyList()).handleEvents(event)

        verify(channelLogic, never()).handleEvent(event)
    }

    @Test
    fun `When a user's presence changes twice in a batch, should give the channels their last presence`() = runTest {
        val online = randomUser(online = true)
        val offline = online.copy(online = false)
        val first = randomUserPresenceChangedEvent(user = online, createdAt = Date(1_000))
        val last = randomUserPresenceChangedEvent(user = offline, createdAt = Date(2_000))

        createEventHandler(scope = this, members = listOf(online)).handleEvents(first, last)

        assertEquals(offline, storedUsers().last { it.id == online.id })
        verify(queryChannelsLogic).refreshMembersStateForUsers(listOf(offline))
        verify(queryChannelsLogic, never()).refreshMembersStateForUsers(argThat { online in this })
        verify(channelLogic).handleEvent(last)
        verify(channelLogic, never()).handleEvent(first)
    }

    @Test
    fun `When two users change presence in a batch, should give the channels both`() = runTest {
        val first = randomUserPresenceChangedEvent(user = randomUser(online = true), createdAt = Date(1_000))
        val second = randomUserPresenceChangedEvent(user = randomUser(online = true), createdAt = Date(2_000))

        createEventHandler(scope = this, members = listOf(first.user, second.user)).handleEvents(first, second)

        verify(queryChannelsLogic).refreshMembersStateForUsers(listOf(first.user, second.user))
        verify(channelLogic).handleEvent(first)
        verify(channelLogic).handleEvent(second)
    }

    private suspend fun storedUsers(): List<User> =
        argumentCaptor<List<User>>().apply { verify(repos, atLeastOnce()).insertUsers(capture()) }.allValues.flatten()

    private fun createEventHandler(scope: CoroutineScope, members: List<User>): EventHandlerSequential {
        val channelState: ChannelState = mock {
            on { this.members } doReturn MutableStateFlow(members.map { randomMember(user = it) })
        }
        val logicRegistry: LogicRegistry = mock(
            defaultAnswer = { invocation ->
                when (invocation.method.returnType) {
                    ChannelLogic::class.java -> channelLogic
                    else -> Mockito.RETURNS_DEFAULTS.answer(invocation)
                }
            },
        )
        Mockito.doReturn(listOf(queryChannelsLogic)).`when`(logicRegistry).getActiveQueryChannelsLogic()
        val stateRegistry: StateRegistry = mock {
            on { getActiveChannelStates() } doReturn mapOf(ChannelId.fromCid("messaging:123")!! to channelState)
        }
        val clientState: ClientState = mock {
            on { user } doReturn MutableStateFlow(currentUser)
        }
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        repos.keepCurrentUserStateIn(mutableGlobalState)
        return EventHandlerSequential(
            currentUserId = currentUser.id,
            subscribeForEvents = { EventHandlerSequential.EMPTY_DISPOSABLE },
            logicRegistry = logicRegistry,
            channelsWatcher = mock(),
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            repos = repos,
            sideEffect = {},
            syncedEvents = emptyFlow(),
            bufferConfig = MessageBufferConfig(),
            isLocalUnreadCountEnabled = false,
            scope = scope,
            typingStore = TypingStore(scope),
        )
    }
}
