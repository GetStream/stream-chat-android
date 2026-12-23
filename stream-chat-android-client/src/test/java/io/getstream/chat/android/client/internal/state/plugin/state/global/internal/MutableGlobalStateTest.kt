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

package io.getstream.chat.android.client.internal.state.plugin.state.global.internal

import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserState
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.randomChannelMute
import io.getstream.chat.android.randomDraftMessage
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomLong
import io.getstream.chat.android.randomMute
import io.getstream.chat.android.randomString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date
import kotlin.coroutines.ContinuationInterceptor

@OptIn(ExperimentalCoroutinesApi::class)
internal class MutableGlobalStateTest {

    private val userId = randomString()
    private val now = randomLong()
    private val sut = MutableGlobalState(userId = userId, now = { now })

    @Test
    fun `addLiveLocations should add locations sorted by messageId and remove expired ones`() = runTest {
        val currentUserLocation = randomLocation(
            userId = userId,
            messageId = "2",
            endAt = Date(now + 10000),
        )
        val expiredLocation = randomLocation(
            userId = userId,
            messageId = randomString(),
            endAt = Date(now - 10000),
        )
        val otherUserLocation = randomLocation(
            userId = randomString(),
            messageId = "1",
            endAt = Date(now + 10000),
        )

        sut.addLiveLocations(locations = listOf(currentUserLocation, expiredLocation, otherUserLocation))

        val result = sut.activeLiveLocations.first()
        assertEquals(2, result.size)
        assertEquals(otherUserLocation, result[0])
        assertEquals(currentUserLocation, result[1])
    }

    @Test
    fun `currentUserActiveLiveLocations should hold active live locations of the current user only`() = runTest {
        val currentUserLocation = randomLocation(
            userId = userId,
            messageId = randomString(),
            endAt = Date(now + 10000),
        )
        val otherUserLocation = randomLocation(
            userId = randomString(),
            messageId = randomString(),
            endAt = Date(now + 10000),
        )

        sut.addLiveLocations(locations = listOf(currentUserLocation, otherUserLocation))

        val result = sut.currentUserActiveLiveLocations.first()
        assertEquals(1, result.size)
        assertEquals(currentUserLocation, result[0])
    }

    @Test
    fun `addLiveLocations should replace location with same messageId for current user`() = runTest {
        val messageId = randomString()
        val location1 = randomLocation(
            userId = userId,
            messageId = messageId,
            endAt = Date(now + 10000),
        )
        val location2 = randomLocation(
            userId = userId,
            messageId = messageId,
            endAt = Date(now + 20000),
        )

        sut.addLiveLocations(locations = listOf(location1))
        sut.addLiveLocations(locations = listOf(location2))

        val result = sut.activeLiveLocations.first()
        assertEquals(1, result.size)
        assertEquals(location2, result[0])
    }

    @Test
    fun `addLiveLocations should remove an active location that comes back ended`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        sut.addLiveLocations(locations = listOf(location))

        sut.addLiveLocations(locations = listOf(location.copy(endAt = Date(now - 1000))))

        assertEquals(emptyList<Location>(), sut.activeLiveLocations.first())
    }

    @Test
    fun `removeLiveLocations removes the locations of the given messages only`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        val otherLocation = randomLocation(endAt = Date(now + 10000))
        sut.addLiveLocations(locations = listOf(location, otherLocation))

        sut.removeLiveLocations(listOf(location.messageId))

        assertEquals(listOf(otherLocation), sut.activeLiveLocations.first())
    }

    @Test
    fun `removeLiveLocations of messages without a location does not change the stored ones`() = runTest {
        var changes = 0
        sut.setLiveLocationsUpdater {
            changes++
            CompletableDeferred(Unit)
        }

        sut.removeLiveLocations(listOf("other"))

        assertEquals(0, changes)
    }

    @Test
    fun `removeLiveLocations removes a location that is added and not stored yet`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        sut.followLiveLocations(liveLocationRepos(), backgroundScope)

        sut.addLiveLocation(location)
        sut.removeLiveLocations(listOf(location.messageId))
        runCurrent()

        assertEquals(emptyList<Location>(), sut.activeLiveLocations.value)
    }

    @Test
    fun `replaceLiveLocation replaces the location of the same message`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        sut.addLiveLocation(location)
        val moved = location.copy(latitude = location.latitude + 1)

        sut.replaceLiveLocation(moved)

        assertEquals(listOf(moved), sut.activeLiveLocations.first())
    }

    @Test
    fun `replaceLiveLocation keeps a stored location that was updated later`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000)).copy(updatedAt = Date(now))
        sut.addLiveLocation(location)

        sut.replaceLiveLocation(location.copy(latitude = location.latitude + 1, updatedAt = Date(now - 1000)))

        assertEquals(listOf(location), sut.activeLiveLocations.first())
    }

    @Test
    fun `replaceLiveLocation removes a location that comes back ended`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        sut.addLiveLocation(location)

        sut.replaceLiveLocation(location.copy(endAt = Date(now - 1000)))

        assertEquals(emptyList<Location>(), sut.activeLiveLocations.first())
    }

    @Test
    fun `replaceLiveLocation does not add the location of another message`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        sut.addLiveLocation(location)

        sut.replaceLiveLocation(randomLocation(endAt = Date(now + 10000)))

        assertEquals(listOf(location), sut.activeLiveLocations.first())
    }

    @Test
    fun `replaceLiveLocation replaces a location that is added and not stored yet`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        sut.followLiveLocations(liveLocationRepos(), backgroundScope)

        sut.addLiveLocation(location)
        sut.replaceLiveLocation(location.copy(endAt = Date(now - 1000)))
        runCurrent()

        assertEquals(emptyList<Location>(), sut.activeLiveLocations.value)
    }

    @Test
    fun `endLiveLocation removes the location`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        val otherLocation = randomLocation(endAt = Date(now + 10000))
        sut.addLiveLocations(listOf(location, otherLocation))

        val removed = sut.endLiveLocation(location)

        assertTrue(removed)
        assertEquals(listOf(otherLocation), sut.activeLiveLocations.first())
    }

    @Test
    fun `endLiveLocation reports that a location already ended was not removed`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        sut.addLiveLocation(location)
        sut.endLiveLocation(location)

        val removed = sut.endLiveLocation(location)

        assertFalse(removed)
    }

    @Test
    fun `a live location ended by endLiveLocation is not added back while the device clock says it is active`() =
        runTest {
            val location = randomLocation(endAt = Date(now + 10000))
            sut.addLiveLocation(location)
            sut.endLiveLocation(location)

            sut.addLiveLocation(location)

            assertTrue(sut.activeLiveLocations.first().isEmpty())
        }

    @Test
    fun `a live location ended by endLiveLocation is added back with a new end time`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        val extendedLocation = location.copy(endAt = Date(now + 20000))
        sut.addLiveLocation(location)
        sut.endLiveLocation(location)

        sut.addLiveLocation(extendedLocation)

        assertEquals(listOf(extendedLocation), sut.activeLiveLocations.first())
    }

    @Test
    fun `endLiveLocation keeps a newer end time of the same message`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        val extendedLocation = location.copy(endAt = Date(now + 20000))
        sut.addLiveLocation(extendedLocation)

        sut.endLiveLocation(location)

        assertEquals(listOf(extendedLocation), sut.activeLiveLocations.first())
    }

    @Test
    fun `removeExpiredLiveLocations should remove all expired locations`() = runTest {
        val validLocation = randomLocation(
            userId = userId,
            messageId = randomString(),
            endAt = Date(now + 10000),
        )
        val expiredLocation = randomLocation(
            userId = userId,
            messageId = randomString(),
            endAt = Date(now - 10000),
        )
        sut.addLiveLocations(listOf(validLocation, expiredLocation))

        sut.removeExpiredLiveLocations()

        val result = sut.activeLiveLocations.first()
        assertEquals(1, result.size)
        assertEquals(validLocation, result[0])
    }

    @Test
    fun `removeExpiredLiveLocations should keep all locations if none are expired`() = runTest {
        val location1 = randomLocation(
            userId = userId,
            messageId = "1",
            endAt = Date(now + 10000),
        )
        val location2 = randomLocation(
            userId = userId,
            messageId = "2",
            endAt = Date(now + 20000),
        )
        sut.addLiveLocations(listOf(location1, location2))

        sut.removeExpiredLiveLocations()

        val result = sut.activeLiveLocations.first()
        assertEquals(2, result.size)
        assertTrue(result.containsAll(listOf(location1, location2)))
    }

    @Test
    fun `removeExpiredLiveLocations should result in empty list if all locations are expired`() = runTest {
        val expiredLocation1 = randomLocation(
            userId = userId,
            messageId = randomString(),
            endAt = Date(now - 10000),
        )
        val expiredLocation2 = randomLocation(
            userId = userId,
            messageId = randomString(),
            endAt = Date(now - 20000),
        )
        sut.addLiveLocations(listOf(expiredLocation1, expiredLocation2))

        sut.removeExpiredLiveLocations()

        val result = sut.activeLiveLocations.first()
        assertTrue(result.isEmpty())
    }

    @Test
    fun `a filtered group count replaces the server count for that group only`() {
        sut.showCurrentUserState(CurrentUserState(groupedUnreadChannels = mapOf("expired" to 9, "new" to 2)))

        sut.setFilteredGroupedUnreadChannels("expired", 3)

        assertEquals(mapOf("expired" to 3, "new" to 2), sut.groupedUnreadChannels.value)
        assertEquals(mapOf("expired" to 9, "new" to 2), sut.currentUserState.groupedUnreadChannels)
    }

    @Test
    fun `server counts keep the filtered group count until it is removed`() {
        sut.setFilteredGroupedUnreadChannels("expired", 3)

        sut.showCurrentUserState(CurrentUserState(groupedUnreadChannels = mapOf("expired" to 9, "new" to 4)))
        assertEquals(mapOf("expired" to 3, "new" to 4), sut.groupedUnreadChannels.value)

        sut.setFilteredGroupedUnreadChannels("expired", null)
        assertEquals(mapOf("expired" to 9, "new" to 4), sut.groupedUnreadChannels.value)
    }

    @Test
    fun `showCurrentUserState shows every value kept for the current user`() {
        val mutes = listOf(randomMute())
        val channelMutes = listOf(randomChannelMute())
        val state = CurrentUserState(
            totalUnreadCount = 7,
            unreadChannels = 3,
            unreadThreads = 2,
            groupedUnreadChannels = mapOf("work" to 4),
            mutes = mutes,
            channelMutes = channelMutes,
            blockedUserIds = listOf("john"),
            banned = true,
        )

        sut.showCurrentUserState(state)

        assertEquals(7, sut.totalUnreadCount.value)
        assertEquals(3, sut.channelUnreadCount.value)
        assertEquals(2, sut.unreadThreadsCount.value)
        assertEquals(mapOf("work" to 4), sut.groupedUnreadChannels.value)
        assertEquals(mutes, sut.muted.value)
        assertEquals(channelMutes, sut.channelMutes.value)
        assertEquals(listOf("john"), sut.blockedUserIds.value)
        assertEquals(true, sut.banned.value)
        assertEquals(state, sut.currentUserState)
    }

    @Test
    fun `updateCurrentUserState shows the change at once until an updater is set`() {
        sut.updateCurrentUserState { it.copy(totalUnreadCount = 7) }

        assertEquals(7, sut.totalUnreadCount.value)
    }

    @Test
    fun `updateCurrentUserState hands the change to the updater that was set`() {
        var handed: CurrentUserState? = null
        sut.setCurrentUserStateUpdater { change -> handed = change(CurrentUserState(unreadThreads = 2)) }

        sut.updateCurrentUserState { it.copy(totalUnreadCount = 7) }

        assertEquals(CurrentUserState(totalUnreadCount = 7, unreadThreads = 2), handed)
        assertEquals(0, sut.totalUnreadCount.value)
    }

    @Test
    fun `showDraftMessages shows each draft under its channel or thread, in place of the ones shown before`() {
        val channelDraft = randomDraftMessage(parentId = null)
        val threadDraft = randomDraftMessage(parentId = randomString())
        sut.showDraftMessages(listOf(randomDraftMessage(parentId = null), randomDraftMessage(parentId = randomString())))

        sut.showDraftMessages(listOf(channelDraft, threadDraft))

        assertEquals(mapOf(channelDraft.cid to channelDraft), sut.channelDraftMessages.value)
        assertEquals(mapOf(threadDraft.parentId to threadDraft), sut.threadDraftMessages.value)
    }

    @Test
    fun `followDraftMessages shows the stored drafts at once`() = runTest {
        val draft = randomDraftMessage(parentId = null)
        val repos = mock<RepositoryFacade> { onBlocking { selectDraftMessages() } doReturn listOf(draft) }

        sut.followDraftMessages(repos, backgroundScope)
        runCurrent()

        assertEquals(mapOf(draft.cid to draft), sut.channelDraftMessages.value)
    }

    @Test
    fun `followDraftMessages shows the stored drafts again after each change of them`() = runTest {
        val draft = randomDraftMessage(parentId = null)
        val repos = mock<RepositoryFacade> { onBlocking { selectDraftMessages() } doReturn listOf(draft) }
        sut.followDraftMessages(repos, backgroundScope)
        runCurrent()
        val onChanged = argumentCaptor<() -> Unit>().apply { verify(repos).onDraftMessagesChanged(capture()) }.firstValue

        whenever(repos.selectDraftMessages()) doReturn emptyList()
        onChanged()
        runCurrent()

        assertEquals(emptyMap<String, DraftMessage>(), sut.channelDraftMessages.value)
    }

    @Test
    fun `followDraftMessages reads the drafts once more for the changes made during a read`() = runTest {
        val draft = randomDraftMessage(parentId = null)
        val read = CompletableDeferred<Unit>()
        var reads = 0
        val repos = mock<RepositoryFacade> {
            onBlocking { selectDraftMessages() } doSuspendableAnswer {
                if (++reads == 1) {
                    read.await()
                    emptyList()
                } else {
                    listOf(draft)
                }
            }
        }
        sut.followDraftMessages(repos, backgroundScope)
        runCurrent()
        val onChanged = argumentCaptor<() -> Unit>().apply { verify(repos).onDraftMessagesChanged(capture()) }.firstValue

        repeat(3) { onChanged() }
        read.complete(Unit)
        runCurrent()

        assertEquals(2, reads)
        assertEquals(mapOf(draft.cid to draft), sut.channelDraftMessages.value)
    }

    @Test
    fun `addLiveLocations with no locations does not change the stored ones`() = runTest {
        var changes = 0
        sut.setLiveLocationsUpdater {
            changes++
            CompletableDeferred(Unit)
        }

        sut.addLiveLocations(emptyList())

        assertEquals(0, changes)
    }

    @Test
    fun `followLiveLocations shows the live locations only once they are stored`() = runTest {
        val location = randomLocation(endAt = Date(now + 10000))
        val storing = CompletableDeferred<Unit>()
        sut.followLiveLocations(liveLocationRepos(beforeUpdate = { if (it == 2) storing.await() }), backgroundScope)
        runCurrent()

        sut.addLiveLocation(location)
        runCurrent()
        assertEquals(emptyList<Location>(), sut.activeLiveLocations.value)
        storing.complete(Unit)
        runCurrent()

        assertEquals(listOf(location), sut.activeLiveLocations.value)
    }

    @Test
    fun `a live location change that is not stored ends the wait of endLiveLocation and not the changes after it`() =
        runTest {
            val location = randomLocation(endAt = Date(now + 10000))
            val scope = CoroutineScope(
                coroutineContext[ContinuationInterceptor]!! + SupervisorJob() + CoroutineExceptionHandler { _, _ -> },
            )
            sut.followLiveLocations(liveLocationRepos(beforeUpdate = { if (it == 2) error("not stored") }), scope)

            val result = runCatching { sut.endLiveLocation(location) }
            sut.addLiveLocation(location)
            runCurrent()

            assertTrue(result.exceptionOrNull() is CancellationException)
            assertEquals(listOf(location), sut.activeLiveLocations.value)
            scope.cancel()
        }

    @Test
    fun `endLiveLocation does not wait for a change made after the scope of followLiveLocations ended`() = runTest {
        val scope = CoroutineScope(coroutineContext[ContinuationInterceptor]!! + Job())
        sut.followLiveLocations(liveLocationRepos(), scope)
        runCurrent()
        scope.cancel()
        runCurrent()

        val result = runCatching { sut.endLiveLocation(randomLocation(endAt = Date(now + 10000))) }

        assertTrue(result.exceptionOrNull() is CancellationException)
    }

    @Test
    fun `endLiveLocation does not wait for the changes waiting when the scope of followLiveLocations ended`() =
        runTest {
            val scope = CoroutineScope(coroutineContext[ContinuationInterceptor]!! + Job())
            sut.followLiveLocations(liveLocationRepos(beforeUpdate = { awaitCancellation() }), scope)
            // The first is being stored and the second waits for it.
            val ended = List(2) {
                async { runCatching { sut.endLiveLocation(randomLocation(endAt = Date(now + 10000))) } }
            }
            runCurrent()

            scope.cancel()

            assertTrue(ended.awaitAll().all { it.exceptionOrNull() is CancellationException })
        }

    @Test
    fun `live locations stored after the state is destroyed are not shown`() = runTest {
        sut.destroy()

        sut.showLiveLocations(listOf(randomLocation(endAt = Date(now + 10000))))

        assertEquals(emptyList<Location>(), sut.activeLiveLocations.value)
    }

    /** Repositories that keep the live locations in memory. [beforeUpdate] gets the number of the update. */
    private fun liveLocationRepos(beforeUpdate: suspend (Int) -> Unit = {}): RepositoryFacade {
        var stored = emptyList<Location>()
        var listener: (List<Location>) -> Unit = {}
        var updates = 0
        return mock {
            on { onLiveLocationsChanged(any()) } doAnswer { listener = it.getArgument(0) }
            onBlocking { updateLiveLocations(any()) } doSuspendableAnswer {
                beforeUpdate(++updates)
                stored = it.getArgument<(List<Location>) -> List<Location>>(0)(stored)
                listener(stored)
            }
        }
    }
}
