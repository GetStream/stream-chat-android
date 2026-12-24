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

import io.getstream.chat.android.client.ChatEventListener
import io.getstream.chat.android.client.api.MessageBufferConfig
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.UserUpdatedEvent
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserState
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.CurrentUserStateOrder
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.internal.TypingStore
import io.getstream.chat.android.client.keepCurrentUserStateIn
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.test.randomNotificationMutesUpdatedEvent
import io.getstream.chat.android.client.utils.observable.Disposable
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannelMute
import io.getstream.chat.android.randomMute
import io.getstream.chat.android.randomPrivacySettings
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

/**
 * Covers the [EventHandlerSequential] handling of [UserUpdatedEvent] for the current user: the event's user carries
 * no mutes, so the current user's mutes must survive it.
 */
internal class EventHandlerSequentialUserUpdatedTest {

    private val mutes = List(3) { randomMute() }
    private val pushPreference = PushPreference(PushPreferenceLevel.mentions, disabledUntil = null)
    private val currentUser = randomUser(
        name = "Old",
        updatedAt = Date(1_000),
        mutes = mutes,
        privacySettings = randomPrivacySettings(),
    ).copy(pushPreference = pushPreference)

    @Test
    fun `When the current user is updated, should keep their mutes in global state and storage`() = runTest {
        // Given
        val eventUser = currentUser.copy(
            name = "New",
            updatedAt = Date(2_000),
            mutes = emptyList(),
            privacySettings = null,
        )
        val event = UserUpdatedEvent(
            type = "user.updated",
            createdAt = Date(),
            rawCreatedAt = "",
            user = eventUser,
        )
        val repos = mockRepos()
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply { showCurrentUserState(CurrentUserState(mutes = mutes)) }
        val handler = createEventHandler(scope = this, repos = repos, mutableGlobalState = mutableGlobalState)

        // When
        handler.handleEvents(event)

        // Then
        assertEquals(mutes, mutableGlobalState.muted.value)
        val storedUser = argumentCaptor<User>().apply { verify(repos).insertCurrentUser(capture()) }.firstValue
        assertEquals("New", storedUser.name)
        assertEquals(mutes, storedUser.mutes)
        assertEquals(currentUser.privacySettings, storedUser.privacySettings)
    }

    @Test
    fun `When the current user is updated, should keep every value stored for them`() = runTest {
        // Given
        val stored = CurrentUserState(
            totalUnreadCount = 3,
            unreadChannels = 2,
            unreadThreads = 1,
            blockedUserIds = listOf("blocked"),
            banned = true,
        )
        val event = UserUpdatedEvent(
            type = "user.updated",
            createdAt = Date(),
            rawCreatedAt = "",
            user = currentUser.copy(name = "New", updatedAt = Date(2_000)),
        )
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply { showCurrentUserState(stored) }
        val handler = createEventHandler(scope = this, repos = mockRepos(), mutableGlobalState = mutableGlobalState)

        // When
        handler.handleEvents(event)

        // Then
        assertEquals(stored, mutableGlobalState.currentUserState)
    }

    @Test
    fun `When the mutes change earlier in the same batch, should keep the new mutes in storage`() = runTest {
        // Given
        val newMutes = mutes + randomMute()
        val mutesUpdatedEvent = randomNotificationMutesUpdatedEvent(me = currentUser.copy(mutes = newMutes))
        val userUpdatedEvent = UserUpdatedEvent(
            type = "user.updated",
            createdAt = Date(),
            rawCreatedAt = "",
            user = currentUser.copy(name = "New", updatedAt = Date(2_000), mutes = emptyList()),
        )
        val repos = mockRepos()
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        val handler = createEventHandler(scope = this, repos = repos, mutableGlobalState = mutableGlobalState)

        // When
        handler.handleEvents(mutesUpdatedEvent, userUpdatedEvent)

        // Then
        assertEquals(newMutes, mutableGlobalState.muted.value)
        val storedUser = argumentCaptor<User>().apply { verify(repos, times(2)).insertCurrentUser(capture()) }.lastValue
        assertEquals("New", storedUser.name)
        assertEquals(newMutes, storedUser.mutes)
    }

    @Test
    fun `When a batch carries the current user, should store their values and show them`() = runTest {
        // Given
        val newMutes = mutes + randomMute()
        val event = randomNotificationMutesUpdatedEvent(
            me = currentUser.copy(mutes = newMutes, totalUnreadCount = 7, blockedUserIds = listOf("john")),
        )
        val repos = mockRepos()
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        val handler = createEventHandler(scope = this, repos = repos, mutableGlobalState = mutableGlobalState)

        // When
        handler.handleEvents(event)

        // Then
        val stored = mutableGlobalState.currentUserState
        assertEquals(newMutes, stored.mutes)
        assertEquals(7, stored.totalUnreadCount)
        assertEquals(listOf("john"), stored.blockedUserIds)
        assertEquals(pushPreference, stored.pushPreference)
        assertEquals(newMutes, mutableGlobalState.muted.value)
        assertEquals(7, mutableGlobalState.totalUnreadCount.value)
        assertEquals(listOf("john"), mutableGlobalState.blockedUserIds.value)
    }

    @Test
    fun `When a batch carries nothing of the current user, should keep every stored value`() = runTest {
        // Given
        val stored = CurrentUserState(
            totalUnreadCount = 9,
            unreadChannels = 4,
            unreadThreads = 2,
            groupedUnreadChannels = mapOf("work" to 3),
            mutes = mutes,
            channelMutes = listOf(randomChannelMute()),
            blockedUserIds = listOf("john"),
            banned = true,
            pushPreference = pushPreference,
        )
        val event = UserUpdatedEvent(type = "user.updated", createdAt = Date(), rawCreatedAt = "", user = randomUser())
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply { showCurrentUserState(stored) }
        val handler = createEventHandler(scope = this, repos = mockRepos(), mutableGlobalState = mutableGlobalState)

        // When
        handler.handleEvents(event)

        // Then
        assertEquals(stored, mutableGlobalState.currentUserState)
    }

    @Test
    fun `When a batch carries the current user, should replace what was stored for them`() = runTest {
        // Given
        val stored = CurrentUserState(
            totalUnreadCount = 9,
            unreadChannels = 4,
            unreadThreads = 2,
            groupedUnreadChannels = mapOf("work" to 3),
            mutes = listOf(randomMute()),
            channelMutes = listOf(randomChannelMute()),
            blockedUserIds = listOf("john"),
            banned = true,
            pushPreference = PushPreference(PushPreferenceLevel.none, disabledUntil = null),
        )
        val channelMutes = listOf(randomChannelMute())
        val me = currentUser.copy(
            totalUnreadCount = 1,
            unreadChannels = 1,
            unreadThreads = 5,
            channelMutes = channelMutes,
            blockedUserIds = listOf("paul"),
            banned = false,
        )
        val mutableGlobalState = MutableGlobalState(currentUser.id).apply { showCurrentUserState(stored) }
        val handler = createEventHandler(scope = this, repos = mockRepos(), mutableGlobalState = mutableGlobalState)

        // When
        handler.handleEvents(randomNotificationMutesUpdatedEvent(me = me))

        // Then
        assertEquals(
            stored.copy(
                totalUnreadCount = 1,
                unreadChannels = 1,
                unreadThreads = 5,
                mutes = mutes,
                channelMutes = channelMutes,
                blockedUserIds = listOf("paul"),
                banned = false,
                pushPreference = pushPreference,
            ),
            mutableGlobalState.currentUserState,
        )
    }

    @Test
    fun `When a batch is handled, should change the stored values inside its write`() = runTest {
        // Given
        var openWrites = 0
        val changedInsideWrite = mutableListOf<Boolean>()
        val repos = mockRepos()
        whenever(repos.store) doReturn ChatStore { block ->
            openWrites++
            block()
            openWrites--
        }
        val handler = createEventHandler(scope = this, repos, MutableGlobalState(currentUser.id))
        whenever(repos.updateCurrentUserState(any())) doSuspendableAnswer { changedInsideWrite += openWrites == 1 }

        // When
        handler.handleEvents(randomNotificationMutesUpdatedEvent(me = currentUser))

        // Then
        assertEquals(listOf(true), changedInsideWrite)
    }

    @Test
    fun `When a batch carries the current user, should show their values before its write`() = runTest {
        // Given
        val shownAtWrite = mutableListOf<List<String>>()
        val repos = mockRepos()
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        whenever(repos.store) doReturn ChatStore { block ->
            shownAtWrite += mutableGlobalState.blockedUserIds.value
            block()
        }
        val handler = createEventHandler(scope = this, repos = repos, mutableGlobalState = mutableGlobalState)

        // When
        handler.handleEvents(randomNotificationMutesUpdatedEvent(me = currentUser.copy(blockedUserIds = listOf("john"))))

        // Then
        assertEquals(listOf(listOf("john")), shownAtWrite)
    }

    @Test
    fun `When the write of a batch fails, should show the values from before the batch`() = runTest {
        // Given
        val repos = mockRepos()
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        val before = CurrentUserState(totalUnreadCount = 3, blockedUserIds = listOf("jane"))
        mutableGlobalState.showCurrentUserState(before)
        whenever(repos.store) doReturn ChatStore { error("The write failed") }
        val handler = createEventHandler(scope = this, repos = repos, mutableGlobalState = mutableGlobalState)

        // When
        handler.handleEvents(
            randomNotificationMutesUpdatedEvent(me = currentUser.copy(totalUnreadCount = 7, blockedUserIds = listOf("john"))),
        )

        // Then
        assertEquals(before, mutableGlobalState.currentUserState)
        assertEquals(3, mutableGlobalState.totalUnreadCount.value)
        assertEquals(listOf("jane"), mutableGlobalState.blockedUserIds.value)
    }

    @Test
    fun `When a batch is handled, should run it in the order of the current user's changes`() = runTest {
        // Given
        val steps = mutableListOf<String>()
        val repos = mockRepos()
        val mutableGlobalState = MutableGlobalState(currentUser.id)
        val earlier = Job()
        val order = CurrentUserStateOrder(first = earlier)
        mutableGlobalState.setCurrentUserStateOrder(order)
        whenever(repos.store) doReturn ChatStore { block ->
            steps += "batch"
            // A change made while the batch runs.
            order.then { previous ->
                launch {
                    previous.join()
                    steps += "later"
                }
            }
            block()
        }
        val handler = createEventHandler(scope = this, repos = repos, mutableGlobalState = mutableGlobalState)

        // When
        val handling = launch { handler.handleEvents(randomNotificationMutesUpdatedEvent(me = currentUser)) }
        runCurrent()
        steps += "earlier"
        earlier.complete()
        handling.join()
        runCurrent()

        // Then
        assertEquals(listOf("earlier", "batch", "later"), steps)
    }

    @Test
    fun `When another user is updated, should not store the current user`() = runTest {
        // Given
        val event = UserUpdatedEvent(
            type = "user.updated",
            createdAt = Date(),
            rawCreatedAt = "",
            user = randomUser(),
        )
        val repos = mockRepos()
        val handler = createEventHandler(scope = this, repos = repos, mutableGlobalState = MutableGlobalState(currentUser.id))

        // When
        handler.handleEvents(event)

        // Then
        verify(repos, never()).insertCurrentUser(any())
    }

    private fun mockRepos(): RepositoryFacade =
        mock {
            onBlocking { selectChannels(any()) } doReturn emptyList()
            onBlocking { selectMessages(any()) } doReturn emptyList()
            onBlocking { selectThreads(any()) } doReturn emptyList()
        }

    private fun createEventHandler(
        scope: CoroutineScope,
        repos: RepositoryFacade,
        mutableGlobalState: MutableGlobalState,
    ): EventHandlerSequential {
        val subscribeForEvents: (ChatEventListener<ChatEvent>) -> Disposable = { _ ->
            EventHandlerSequential.EMPTY_DISPOSABLE
        }
        val logicRegistry: LogicRegistry = mock()
        val stateRegistry: StateRegistry = mock()
        val clientState: ClientState = mock {
            on { user } doReturn MutableStateFlow(currentUser)
        }
        val sideEffect: suspend () -> Unit = {}
        val syncedEvents: Flow<List<ChatEvent>> = emptyFlow()

        repos.keepCurrentUserStateIn(mutableGlobalState)
        return EventHandlerSequential(
            currentUserId = currentUser.id,
            subscribeForEvents = subscribeForEvents,
            logicRegistry = logicRegistry,
            channelsWatcher = mock(),
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            repos = repos,
            sideEffect = sideEffect,
            syncedEvents = syncedEvents,
            bufferConfig = MessageBufferConfig(),
            isLocalUnreadCountEnabled = false,
            scope = scope,
            typingStore = TypingStore(scope),
        )
    }
}
