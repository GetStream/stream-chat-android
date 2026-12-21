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
import io.getstream.log.Priority
import io.getstream.log.StreamLog
import io.getstream.log.StreamLogger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import java.util.Date

internal class ChatEventsObservableFailureTest {

    private val chatSocket: ChatSocket = mock()
    private val uncaught = mutableListOf<Throwable>()
    private val observable by lazy {
        ChatEventsObservable(
            mock(),
            CoroutineScope(testCoroutines.dispatcher + CoroutineExceptionHandler { _, e -> uncaught += e }),
            chatSocket,
        )
    }
    private val failure = IllegalStateException("subscriber failure")
    private val received = mutableListOf<ChatEvent>()

    @Test
    fun `a public subscriber that throws does not keep the event from the ones after it`() {
        observable.subscribe { throw failure }
        observable.subscribe { received += it }
        val event = event("a")

        socketListener().onEvent(event)

        received shouldBeEqualTo listOf(event)
        uncaught shouldBeEqualTo emptyList()
    }

    @Test
    fun `the events after one a public subscriber threw on are still delivered`() {
        observable.subscribe { if (it.type == "a") throw failure else received += it }
        val second = event("b")
        val listener = socketListener()

        listener.onEvent(event("a"))
        listener.onEvent(second)

        received shouldBeEqualTo listOf(second)
    }

    @Test
    fun `a public subscriber that throws is logged`() {
        val logged = mutableListOf<Pair<Priority, Throwable?>>()
        StreamLog.install(
            object : StreamLogger {
                override fun log(priority: Priority, tag: String, message: String, throwable: Throwable?) {
                    if (tag == "Chat:EventsObservable") logged += priority to throwable
                }
            },
        )
        try {
            observable.subscribe { throw failure }

            socketListener().onEvent(event("a"))
        } finally {
            StreamLog.unInstall()
        }

        logged shouldBeEqualTo listOf(Priority.ERROR to failure)
    }

    @Test
    fun `an SDK subscriber that throws is not caught`() {
        observable.subscribeInternal { throw failure }

        socketListener().onEvent(event("a"))

        uncaught shouldBeEqualTo listOf(failure)
    }

    private fun socketListener(): SocketListener {
        val captor = argumentCaptor<SocketListener>()
        verify(chatSocket).addListener(captor.capture())
        return captor.firstValue
    }

    private fun event(type: String): ChatEvent = UnknownEvent(type, Date(), "", null, emptyMap<Any, Any>())

    companion object {
        @JvmField
        @RegisterExtension
        val testCoroutines = TestCoroutineExtension()
    }
}
