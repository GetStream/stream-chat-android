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
import io.getstream.chat.android.test.TestCoroutineExtension
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import java.util.Date

internal class ChatEventsObservableHoldTest {

    private val chatSocket: ChatSocket = mock()
    private lateinit var observable: ChatEventsObservable
    private lateinit var socketListener: SocketListener
    private val publicEvents = mutableListOf<ChatEvent>()
    private val internalEvents = mutableListOf<ChatEvent>()

    @BeforeEach
    fun setUp() {
        observable = ChatEventsObservable(mock(), testCoroutines.scope, chatSocket)
        observable.subscribe { publicEvents += it }
        observable.subscribeInternal { internalEvents += it }
        val captor = argumentCaptor<SocketListener>()
        verify(chatSocket).addListener(captor.capture())
        socketListener = captor.firstValue
    }

    @Test
    fun `a held event reaches the internal subscribers at once and the public ones when released`() {
        val hold = observable.holdPublicCallbacks { true }
        val event = event("a")

        socketListener.onEvent(event)

        internalEvents shouldBeEqualTo listOf(event)
        publicEvents shouldBeEqualTo emptyList()

        hold.release(listOf(event))

        publicEvents shouldBeEqualTo listOf(event)
    }

    @Test
    fun `an event the hold does not accept reaches the public subscribers as it arrives`() {
        observable.holdPublicCallbacks { it.type == "held" }
        val event = event("other")

        socketListener.onEvent(event)

        publicEvents shouldBeEqualTo listOf(event)
    }

    @Test
    fun `released events are delivered in the order given`() {
        val hold = observable.holdPublicCallbacks { true }
        val first = event("a")
        val second = event("b")
        socketListener.onEvent(first)
        socketListener.onEvent(second)

        hold.release(listOf(second, first))

        publicEvents shouldBeEqualTo listOf(second, first)
    }

    @Test
    fun `an event is delivered once when it is released twice and the hold is closed`() {
        val hold = observable.holdPublicCallbacks { true }
        val event = event("a")
        socketListener.onEvent(event)

        hold.release(listOf(event))
        hold.release(listOf(event))
        hold.close()

        publicEvents shouldBeEqualTo listOf(event)
    }

    @Test
    fun `two equal events are two callbacks`() {
        val hold = observable.holdPublicCallbacks { true }
        val createdAt = Date()
        val first = event("a", createdAt)
        val second = event("a", createdAt)
        socketListener.onEvent(first)
        socketListener.onEvent(second)

        hold.release(listOf(first))

        publicEvents.size shouldBeEqualTo 1

        hold.release(listOf(second))

        publicEvents.size shouldBeEqualTo 2
    }

    @Test
    fun `releasing an event that did not come from the socket calls nobody`() {
        val hold = observable.holdPublicCallbacks { true }

        hold.release(listOf(event("replayed")))

        publicEvents shouldBeEqualTo emptyList()
    }

    @Test
    fun `an event that reaches a hold while it closes is not parked`() {
        lateinit var hold: PublicCallbackHold
        // Closes the hold after the event got to it, as a stop on another thread can.
        hold = observable.holdPublicCallbacks {
            hold.close()
            true
        }
        val event = event("a")

        socketListener.onEvent(event)

        publicEvents shouldBeEqualTo listOf(event)
    }

    @Test
    fun `closing releases the parked events in arrival order and later events are not held`() {
        val hold = observable.holdPublicCallbacks { true }
        val first = event("a")
        val second = event("b")
        val later = event("c")
        socketListener.onEvent(first)
        socketListener.onEvent(second)

        hold.close()

        publicEvents shouldBeEqualTo listOf(first, second)

        socketListener.onEvent(later)

        publicEvents shouldBeEqualTo listOf(first, second, later)
    }

    @Test
    fun `a new hold closes the one before it and is not closed by it`() {
        val old = observable.holdPublicCallbacks { true }
        val parkedInOld = event("a")
        socketListener.onEvent(parkedInOld)

        val new = observable.holdPublicCallbacks { true }

        publicEvents shouldBeEqualTo listOf(parkedInOld)

        old.close()
        val parkedInNew = event("b")
        socketListener.onEvent(parkedInNew)

        publicEvents shouldBeEqualTo listOf(parkedInOld)

        new.release(listOf(parkedInNew))

        publicEvents shouldBeEqualTo listOf(parkedInOld, parkedInNew)
    }

    private fun event(type: String, createdAt: Date = Date()): ChatEvent =
        UnknownEvent(type, createdAt, "", null, emptyMap<Any, Any>())

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }
}
