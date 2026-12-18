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
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.randomChannelMute
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomLong
import io.getstream.chat.android.randomMute
import io.getstream.chat.android.randomString
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Date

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
        sut.setGroupedUnreadChannels(mapOf("expired" to 9, "new" to 2))

        sut.setFilteredGroupedUnreadChannels("expired", 3)

        assertEquals(mapOf("expired" to 3, "new" to 2), sut.groupedUnreadChannels.value)
        assertEquals(mapOf("expired" to 9, "new" to 2), sut.rawGroupedUnreadChannels)
    }

    @Test
    fun `server counts keep the filtered group count until it is removed`() {
        sut.setFilteredGroupedUnreadChannels("expired", 3)

        sut.setGroupedUnreadChannels(mapOf("expired" to 9, "new" to 4))
        assertEquals(mapOf("expired" to 3, "new" to 4), sut.groupedUnreadChannels.value)

        sut.setFilteredGroupedUnreadChannels("expired", null)
        assertEquals(mapOf("expired" to 9, "new" to 4), sut.groupedUnreadChannels.value)
    }

    @Test
    fun `currentUserState holds the values kept for the current user`() {
        val mutes = listOf(randomMute())
        val channelMutes = listOf(randomChannelMute())
        val pushPreference = PushPreference(PushPreferenceLevel.mentions, disabledUntil = null)
        sut.setTotalUnreadCount(7)
        sut.setChannelUnreadCount(3)
        sut.setUnreadThreadsCount(2)
        sut.setGroupedUnreadChannels(mapOf("work" to 4))
        sut.setMutedUsers(mutes)
        sut.setChannelMutes(channelMutes)
        sut.setBlockedUserIds(listOf("john"))
        sut.setBanned(true)

        assertEquals(
            CurrentUserState(
                totalUnreadCount = 7,
                unreadChannels = 3,
                unreadThreads = 2,
                groupedUnreadChannels = mapOf("work" to 4),
                mutes = mutes,
                channelMutes = channelMutes,
                blockedUserIds = listOf("john"),
                banned = true,
                pushPreference = pushPreference,
            ),
            sut.currentUserState(pushPreference),
        )
    }

    @Test
    fun `currentUserState holds the grouped unread counts of the server, without the filtered ones`() {
        sut.setGroupedUnreadChannels(mapOf("work" to 4))
        sut.setFilteredGroupedUnreadChannels("filtered", 9)

        assertEquals(mapOf("work" to 4), sut.currentUserState(pushPreference = null).groupedUnreadChannels)
    }

    @Test
    fun `storeCurrentUserState runs the storer that was set`() {
        var stored = 0
        sut.setCurrentUserStateStorer { stored++ }

        sut.storeCurrentUserState()

        assertEquals(1, stored)
    }
}
