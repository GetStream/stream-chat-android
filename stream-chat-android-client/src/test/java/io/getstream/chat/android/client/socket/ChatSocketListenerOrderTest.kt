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

package io.getstream.chat.android.client.socket

import androidx.lifecycle.testing.TestLifecycleOwner
import io.getstream.chat.android.client.StreamLifecycleObserver
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ConnectedEvent
import io.getstream.chat.android.client.events.UnknownEvent
import io.getstream.chat.android.client.network.NetworkStateProvider
import io.getstream.chat.android.client.scope.ClientTestScope
import io.getstream.chat.android.client.scope.UserTestScope
import io.getstream.chat.android.core.internal.coroutines.DispatcherProvider
import io.getstream.chat.android.models.EventType
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * Runs on real threads: the order of delivery is only at risk on a multi-threaded dispatcher.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ChatSocketListenerOrderTest {

    private lateinit var userScope: UserTestScope
    private lateinit var chatSocket: FakeChatSocket

    @BeforeEach
    fun setUp() {
        val mainDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        DispatcherProvider.set(mainDispatcher = mainDispatcher, ioDispatcher = Dispatchers.Default)
        userScope = UserTestScope(ClientTestScope(TestScope()))
        val networkStateProvider: NetworkStateProvider = mock()
        whenever(networkStateProvider.isConnected()) doReturn true
        chatSocket = FakeChatSocket(
            userScope = userScope,
            lifecycleObserver = StreamLifecycleObserver(
                userScope,
                TestLifecycleOwner(coroutineDispatcher = mainDispatcher).lifecycle,
            ),
            networkStateProvider = networkStateProvider,
        )
    }

    @AfterEach
    fun tearDown() {
        userScope.cancel()
        DispatcherProvider.reset()
        Dispatchers.resetMain()
    }

    @Test
    fun `a listener off the main thread gets events in the order the socket emitted them`() {
        val listener = RecordingListener()
        chatSocket.addListener(listener)
        connect(listener)
        val events = List(COUNT) { UnknownEvent("$it", Date(), "", null, emptyMap<Any, Any>()) }

        chatSocket.mockEventsReceived(events, beforeEach = listener::awaitRoom)

        listener.awaitEvents() shouldBeEqualTo events
    }

    private fun connect(listener: RecordingListener) {
        val user = randomUser()
        runBlocking { chatSocket.connectUser(user, isAnonymous = false) }
        chatSocket.verifySocketFactory { verify(it, timeout(TIMEOUT)).createSocket(any()) }
        // The socket only forwards events once it collects them, which starts on another thread.
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (!listener.connected.await(RETRY_DELAY, TimeUnit.MILLISECONDS) && System.currentTimeMillis() < deadline) {
            chatSocket.mockEventReceived(ConnectedEvent(EventType.HEALTH_CHECK, Date(), "", user, randomString()))
        }
    }

    private class RecordingListener : SocketListener() {
        val connected = CountDownLatch(1)
        private val events = CopyOnWriteArrayList<ChatEvent>()
        private val remaining = CountDownLatch(COUNT)
        private val room = Semaphore(IN_FLIGHT)

        override val deliverOnMainThread: Boolean = false

        override fun onConnected(event: ConnectedEvent) {
            connected.countDown()
        }

        override fun onEvent(event: ChatEvent) {
            if (event is UnknownEvent) {
                events += event
                remaining.countDown()
                room.release()
            }
        }

        /**
         * Waits until fewer than [IN_FLIGHT] events are on their way: the websocket drops what its buffer cannot
         * hold.
         */
        fun awaitRoom() {
            check(room.tryAcquire(TIMEOUT, TimeUnit.MILLISECONDS)) { "Got ${events.size} of $COUNT events" }
        }

        fun awaitEvents(): List<ChatEvent> {
            remaining.await(TIMEOUT, TimeUnit.MILLISECONDS)
            return events.toList()
        }
    }

    private companion object {
        private const val COUNT = 2_000
        private const val IN_FLIGHT = 50
        private const val TIMEOUT = 10_000L
        private const val RETRY_DELAY = 50L
    }
}
