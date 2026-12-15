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

import io.getstream.chat.android.client.ChatEventListener
import io.getstream.chat.android.client.clientstate.DisconnectCause
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ConnectedEvent
import io.getstream.chat.android.client.events.ConnectingEvent
import io.getstream.chat.android.client.events.DisconnectedEvent
import io.getstream.chat.android.client.events.ErrorEvent
import io.getstream.chat.android.client.scope.serialDispatcher
import io.getstream.chat.android.client.socket.ChatSocket
import io.getstream.chat.android.client.socket.SocketListener
import io.getstream.chat.android.models.ConnectionData
import io.getstream.chat.android.models.EventType
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.launch
import java.util.Date

internal class ChatEventsObservable(
    private val waitConnection: FlowCollector<Result<ConnectionData>>,
    private val scope: CoroutineScope,
    private val chatSocket: ChatSocket,
) {

    private val socketListenerLock = Any()
    private var subscriptionCount = 0
    private val eventsMapper = EventsMapper(this)

    /** The SDK's own subscribers, which never wait for integrator code. */
    private val sdkLane = Lane()

    /** Subscribers added through the public API. */
    private val publicLane = Lane()

    private val connectionResultDispatcher = scope.serialDispatcher()

    private fun onNext(event: ChatEvent) {
        sdkLane.notify(event)
        publicLane.notify(event)
        emitConnectionEvents(event)
    }

    private fun emitConnectionEvents(event: ChatEvent) {
        val result = when (event) {
            is ConnectedEvent -> Result.Success(ConnectionData(event.me, event.connectionId))
            is ErrorEvent -> Result.Failure(event.error)
            // We can get an unrecoverable error when attempting to connect to the socket
            // (ex. connection.error event - wrapped in a DisconnectedEvent)
            is DisconnectedEvent ->
                (event.disconnectCause as? DisconnectCause.UnrecoverableError)?.error?.let { Result.Failure(it) }
            else -> null
        } ?: return
        scope.launch(connectionResultDispatcher) { waitConnection.emit(result) }
    }

    fun subscribe(
        filter: (ChatEvent) -> Boolean = { true },
        listener: ChatEventListener<ChatEvent>,
    ): Disposable {
        return publicLane.add(SubscriptionImpl(filter, listener))
    }

    /**
     * Subscribes one of the SDK's own consumers. The [listener] must not block: it holds up the other SDK consumers.
     */
    fun subscribeInternal(listener: ChatEventListener<ChatEvent>): Disposable {
        return sdkLane.add(SubscriptionImpl({ true }, listener))
    }

    fun subscribeSuspend(
        filter: (ChatEvent) -> Boolean = { true },
        listener: ChatEventSuspendListener<ChatEvent>,
    ): Disposable {
        return sdkLane.add(SuspendSubscription(scope, filter, listener))
    }

    fun subscribeSingle(
        filter: (ChatEvent) -> Boolean = { true },
        listener: ChatEventListener<ChatEvent>,
    ): Disposable {
        return publicLane.add(
            SubscriptionImpl(filter, listener).apply {
                afterEventDelivered = this::dispose
            },
        )
    }

    private fun onSubscriptionAdded() = synchronized(socketListenerLock) {
        // add listener to socket events only once
        if (subscriptionCount++ == 0) {
            chatSocket.addListener(eventsMapper)
        }
    }

    private fun onSubscriptionRemoved() = synchronized(socketListenerLock) {
        // remove listener from socket events if there are no subscriptions
        if (--subscriptionCount == 0) {
            chatSocket.removeListener(eventsMapper)
        }
    }

    /**
     * A set of subscriptions that get every event one at a time, in the order the socket emitted them.
     */
    private inner class Lane {
        val dispatcher = scope.serialDispatcher()

        // Only touched by coroutines of the dispatcher, which run one at a time.
        private val subscriptions = mutableSetOf<EventSubscription>()

        fun add(subscription: EventSubscription): Disposable {
            scope.launch(dispatcher) {
                if (subscriptions.add(subscription)) onSubscriptionAdded()
            }
            return subscription
        }

        fun notify(event: ChatEvent) {
            scope.launch(dispatcher) {
                val iterator = subscriptions.iterator()
                while (iterator.hasNext()) {
                    val subscription = iterator.next()
                    if (subscription.isDisposed) {
                        iterator.remove()
                        onSubscriptionRemoved()
                    } else {
                        subscription.onNext(event)
                    }
                }
            }
        }
    }

    internal fun interface ChatEventSuspendListener<EventT : ChatEvent> {
        suspend fun onEvent(event: EventT)
    }

    /**
     * Maps methods of [SocketListener] to events of [ChatEventsObservable]
     */
    private class EventsMapper(private val observable: ChatEventsObservable) : SocketListener() {

        override val deliverOnMainThread: Boolean
            get() = false

        override fun onConnecting() {
            observable.onNext(ConnectingEvent(EventType.CONNECTION_CONNECTING, Date(), null))
        }

        override fun onConnected(event: ConnectedEvent) {
            observable.onNext(event)
        }

        override fun onDisconnected(cause: DisconnectCause) {
            observable.onNext(
                DisconnectedEvent(
                    EventType.CONNECTION_DISCONNECTED,
                    createdAt = Date(),
                    disconnectCause = cause,
                    rawCreatedAt = null,
                ),
            )
        }

        override fun onEvent(event: ChatEvent) {
            observable.onNext(event)
        }

        override fun onError(error: Error) {
            observable.onNext(
                ErrorEvent(
                    EventType.CONNECTION_ERROR,
                    createdAt = Date(),
                    error = error,
                    rawCreatedAt = null,
                ),
            )
        }
    }
}
