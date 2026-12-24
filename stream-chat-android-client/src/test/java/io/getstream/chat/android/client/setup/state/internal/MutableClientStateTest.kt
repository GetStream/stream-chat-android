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

package io.getstream.chat.android.client.setup.state.internal

import io.getstream.chat.android.client.network.NetworkStateProvider
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

internal class MutableClientStateTest {

    private lateinit var networkStateProvider: NetworkStateProvider
    private lateinit var mutableClientState: MutableClientState

    @Before
    fun setUp() {
        networkStateProvider = mock(NetworkStateProvider::class.java)
        mutableClientState = MutableClientState(networkStateProvider)
    }

    @Test
    fun `initial state should be NOT_INITIALIZED and Offline`() = runTest {
        mutableClientState.initializationState.first() shouldBeEqualTo InitializationState.NOT_INITIALIZED
        mutableClientState.connectionState.first() shouldBeEqualTo ConnectionState.Offline
        mutableClientState.user.first() shouldBeEqualTo null
    }

    @Test
    fun `clearState should reset state to NOT_INITIALIZED and Offline`() = runTest {
        mutableClientState.setInitializationState(InitializationState.COMPLETE)
        mutableClientState.setConnectionState(ConnectionState.Connected)
        mutableClientState.setUser(randomUser())

        mutableClientState.clearState()

        mutableClientState.initializationState.first() shouldBeEqualTo InitializationState.NOT_INITIALIZED
        mutableClientState.connectionState.first() shouldBeEqualTo ConnectionState.Offline
        mutableClientState.user.first() shouldBeEqualTo null
    }

    @Test
    fun `setConnectionState should update connection state`() = runTest {
        mutableClientState.setConnectionState(ConnectionState.Connected)
        mutableClientState.connectionState.first() shouldBeEqualTo ConnectionState.Connected
    }

    @Test
    fun `setInitializationState should update initialization state`() = runTest {
        mutableClientState.setInitializationState(InitializationState.COMPLETE)
        mutableClientState.initializationState.first() shouldBeEqualTo InitializationState.COMPLETE
    }

    @Test
    fun `setUser should update user`() = runTest {
        val user = randomUser()
        mutableClientState.setUser(user)
        mutableClientState.user.first() shouldBeEqualTo user
    }

    @Test
    fun `confirmedUser is null when the user is set by the app`() {
        mutableClientState.setUser(randomUser())

        mutableClientState.confirmedUser shouldBeEqualTo null
    }

    @Test
    fun `confirmedUser is the user set from the server`() {
        val user = randomUser()

        mutableClientState.setConfirmedUser(user)

        mutableClientState.confirmedUser shouldBeEqualTo user
    }

    @Test
    fun `confirmedUser follows later updates of a confirmed user`() {
        val user = randomUser()
        val updatedUser = user.copy(name = "updated")
        mutableClientState.setConfirmedUser(user)

        mutableClientState.setUser(updatedUser)

        mutableClientState.confirmedUser shouldBeEqualTo updatedUser
    }

    @Test
    fun `showStoredUser replaces the user the app passed, which stays unconfirmed`() {
        val connecting = randomUser()
        val stored = connecting.copy(role = "stored")
        mutableClientState.setUser(connecting)

        mutableClientState.showStoredUser(connecting, stored)

        mutableClientState.user.value shouldBeEqualTo stored
        mutableClientState.confirmedUser shouldBeEqualTo null
    }

    @Test
    fun `showStoredUser keeps the user the server returned`() {
        val connecting = randomUser()
        val confirmed = connecting.copy(role = "confirmed")
        mutableClientState.setUser(connecting)
        mutableClientState.setConfirmedUser(confirmed)

        mutableClientState.showStoredUser(connecting, connecting.copy(role = "stored"))

        mutableClientState.user.value shouldBeEqualTo confirmed
    }

    @Test
    fun `showStoredUser keeps a user the server returned that equals the one the app passed`() {
        val connecting = randomUser()
        mutableClientState.setUser(connecting)
        mutableClientState.setConfirmedUser(connecting.copy())

        mutableClientState.showStoredUser(connecting, connecting.copy(role = "stored"))

        mutableClientState.user.value shouldBeEqualTo connecting
    }

    @Test
    fun `showStoredUser keeps a user set after the one it was read for`() {
        val connecting = randomUser()
        val next = randomUser()
        mutableClientState.setUser(connecting)
        mutableClientState.setUser(next)

        mutableClientState.showStoredUser(connecting, connecting.copy(role = "stored"))

        mutableClientState.user.value shouldBeEqualTo next
    }

    @Test
    fun `showStoredUser sets no user after the state is cleared`() {
        val connecting = randomUser()
        mutableClientState.setUser(connecting)
        mutableClientState.clearState()

        mutableClientState.showStoredUser(connecting, connecting.copy(role = "stored"))

        mutableClientState.user.value shouldBeEqualTo null
    }

    @Test
    fun `clearState resets the confirmed user`() {
        val user = randomUser()
        mutableClientState.setConfirmedUser(user)
        mutableClientState.clearState()

        mutableClientState.setUser(user)

        mutableClientState.confirmedUser shouldBeEqualTo null
    }

    @Test
    fun `confirmedUser is null for a new user after a late confirmation of the previous one`() {
        val previousUser = randomUser()
        mutableClientState.clearState()
        mutableClientState.setConfirmedUser(previousUser)

        mutableClientState.setUser(randomUser())

        mutableClientState.confirmedUser shouldBeEqualTo null
    }

    @Test
    fun `isOnline should return true when connection state is Connected`() {
        mutableClientState.setConnectionState(ConnectionState.Connected)
        mutableClientState.isOnline shouldBeEqualTo true
    }

    @Test
    fun `isOffline should return true when connection state is Offline`() {
        mutableClientState.setConnectionState(ConnectionState.Offline)
        mutableClientState.isOffline shouldBeEqualTo true
    }

    @Test
    fun `isConnecting should return true when connection state is Connecting`() {
        mutableClientState.setConnectionState(ConnectionState.Connecting)
        mutableClientState.isConnecting shouldBeEqualTo true
    }

    @Test
    fun `isNetworkAvailable should return true when network is connected`() {
        `when`(networkStateProvider.isConnected()).thenReturn(true)
        mutableClientState.isNetworkAvailable shouldBeEqualTo true
    }

    @Test
    fun `isNetworkAvailable should return false when network is not connected`() {
        `when`(networkStateProvider.isConnected()).thenReturn(false)
        mutableClientState.isNetworkAvailable shouldBeEqualTo false
    }
}
