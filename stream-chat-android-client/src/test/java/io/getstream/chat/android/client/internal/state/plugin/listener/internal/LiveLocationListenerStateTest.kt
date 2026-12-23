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

package io.getstream.chat.android.client.internal.state.plugin.listener.internal

import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.randomLocation
import io.getstream.chat.android.randomString
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

internal class LiveLocationListenerStateTest {

    private val mutableGlobalState: MutableGlobalState = mock()
    private val sut: LiveLocationListenerState = LiveLocationListenerState(mutableGlobalState)

    @Test
    fun `onUpdateLiveLocationPrecondition always returns success`() = runTest {
        val location = mock<Location>()
        val result = sut.onUpdateLiveLocationPrecondition(location)
        assert(result is Result.Success)
    }

    @Test
    fun `onQueryActiveLocationsResult with success calls addLiveLocations`() = runTest {
        val locations = listOf(mock<Location>())
        doNothing().whenever(mutableGlobalState).addLiveLocations(any())
        sut.onQueryActiveLocationsResult(Result.Success(locations))
        verify(mutableGlobalState, times(1)).addLiveLocations(locations)
    }

    @Test
    fun `onQueryActiveLocationsResult with failure does not call addLiveLocations`() = runTest {
        sut.onQueryActiveLocationsResult(Result.Failure(Error.GenericError("error")))
        verify(mutableGlobalState, times(0)).addLiveLocations(any())
    }

    @Test
    fun `onUpdateLiveLocationResult with success calls addLiveLocation`() = runTest {
        val location = mock<Location>()
        doNothing().whenever(mutableGlobalState).addLiveLocation(any())
        sut.onUpdateLiveLocationResult(location, Result.Success(location))
        verify(mutableGlobalState, times(1)).addLiveLocation(location)
    }

    @Test
    fun `onUpdateLiveLocationResult with failure does not call addLiveLocation`() = runTest {
        val location = mock<Location>()
        sut.onUpdateLiveLocationResult(location, Result.Failure(Error.GenericError("error")))
        verify(mutableGlobalState, times(0)).addLiveLocation(any())
    }

    @Test
    fun `onStopLiveLocationSharingResult with success removes the stopped location`() = runTest {
        val shared = randomLocation(endAt = Date(Long.MAX_VALUE))
        val globalState = MutableGlobalState(randomString()).apply { addLiveLocation(shared) }
        // Ends a minute from now, as with a server clock ahead of the device's.
        val stopped = shared.copy(endAt = Date(System.currentTimeMillis() + 60_000))

        LiveLocationListenerState(globalState).onStopLiveLocationSharingResult(shared, Result.Success(stopped))

        assertEquals(emptyList<Location>(), globalState.activeLiveLocations.value)
    }

    @Test
    fun `onStopLiveLocationSharingResult with failure keeps the location`() = runTest {
        val shared = randomLocation(endAt = Date(Long.MAX_VALUE))
        val globalState = MutableGlobalState(randomString()).apply { addLiveLocation(shared) }

        LiveLocationListenerState(globalState)
            .onStopLiveLocationSharingResult(shared, Result.Failure(Error.GenericError("error")))

        assertEquals(listOf(shared), globalState.activeLiveLocations.value)
    }

    @Test
    fun `onStartLiveLocationSharingResult with success calls addLiveLocation`() = runTest {
        val location = mock<Location>()
        doNothing().whenever(mutableGlobalState).addLiveLocation(any())
        sut.onStartLiveLocationSharingResult(location, Result.Success(location))
        verify(mutableGlobalState, times(1)).addLiveLocation(location)
    }

    @Test
    fun `onStartLiveLocationSharingResult with failure does not call addLiveLocation`() = runTest {
        val location = mock<Location>()
        sut.onStartLiveLocationSharingResult(location, Result.Failure(Error.GenericError("error")))
        verify(mutableGlobalState, times(0)).addLiveLocation(any())
    }
}
