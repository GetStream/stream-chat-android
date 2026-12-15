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

package io.getstream.chat.android.client.utils.observable

import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.UnknownEvent
import io.getstream.chat.android.client.socket.ChatSocket
import io.getstream.chat.android.client.socket.SocketListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Runs on real threads: the order of delivery is only at risk on a multi-threaded dispatcher.
 */
internal class ChatEventsObservableOrderTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val chatSocket: ChatSocket = mock()
    private val observable = ChatEventsObservable(mock(), scope, chatSocket)
    private val events: List<ChatEvent> = List(COUNT) { UnknownEvent("$it", Date(), "", null, emptyMap<Any, Any>()) }

    @AfterEach
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `a public subscriber gets events in the order the socket emitted them`() {
        val received = Received()
        observable.subscribe { received += it }

        emitAll()

        received.awaitAll() shouldBeEqualTo events
    }

    @Test
    fun `an internal subscriber gets events in the order the socket emitted them`() {
        val received = Received()
        observable.subscribeInternal { received += it }

        emitAll()

        received.awaitAll() shouldBeEqualTo events
    }

    @Test
    fun `a suspending subscriber gets events in the order the socket emitted them`() {
        val received = Received()
        observable.subscribeSuspend { received += it }

        emitAll()

        received.awaitAll() shouldBeEqualTo events
    }

    @Test
    fun `a blocked public callback does not hold up the internal subscribers`() {
        val release = CountDownLatch(1)
        val received = Received()
        val suspendReceived = Received()
        observable.subscribe { release.await() }
        observable.subscribeInternal { received += it }
        observable.subscribeSuspend { suspendReceived += it }

        emitAll()

        try {
            received.awaitAll() shouldBeEqualTo events
            suspendReceived.awaitAll() shouldBeEqualTo events
        } finally {
            release.countDown()
        }
    }

    @Test
    fun `a subscriber added before an event gets it`() {
        val first = Received(expected = 1)
        val socketListener = socketListener { observable.subscribeInternal { } }

        observable.subscribe { first += it }
        socketListener.onEvent(events.first())

        first.awaitAll() shouldBeEqualTo listOf(events.first())
    }

    private fun emitAll() {
        val socketListener = socketListener()
        events.forEach(socketListener::onEvent)
    }

    /** The listener the observable registered on the socket, once [subscribe] or an earlier call made it do so. */
    private fun socketListener(subscribe: () -> Unit = {}): SocketListener {
        subscribe()
        val captor = argumentCaptor<SocketListener>()
        verify(chatSocket, timeout(TIMEOUT)).addListener(captor.capture())
        return captor.firstValue
    }

    private class Received(expected: Int = COUNT) {
        private val events = CopyOnWriteArrayList<ChatEvent>()
        private val remaining = CountDownLatch(expected)

        operator fun plusAssign(event: ChatEvent) {
            events += event
            remaining.countDown()
        }

        fun awaitAll(): List<ChatEvent> {
            remaining.await(TIMEOUT, TimeUnit.MILLISECONDS)
            return events.toList()
        }
    }

    private companion object {
        private const val COUNT = 2_000
        private const val TIMEOUT = 10_000L
    }
}
