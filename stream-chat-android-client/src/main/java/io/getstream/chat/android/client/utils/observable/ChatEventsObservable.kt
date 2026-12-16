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
import io.getstream.log.taggedLogger
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.launch
import java.util.Date
import java.util.concurrent.atomic.AtomicReference

internal class ChatEventsObservable(
    private val waitConnection: FlowCollector<Result<ConnectionData>>,
    private val scope: CoroutineScope,
    private val chatSocket: ChatSocket,
) {

    private val logger by taggedLogger("Chat:EventsObservable")
    private val socketListenerLock = Any()
    private var subscriptionCount = 0
    private val eventsMapper = EventsMapper(this)

    /** The SDK's own subscribers, which never wait for integrator code. */
    private val sdkLane = Lane(isolateFailures = false)

    /** Subscribers added through the public API. */
    private val publicLane = Lane(isolateFailures = true)

    private val connectionResultDispatcher = scope.serialDispatcher()

    private val hold = AtomicReference<Hold?>(null)

    private fun onNext(event: ChatEvent) {
        // Parked before the SDK's consumers get the event, so they cannot release it first.
        val parked = hold.get()?.park(event) ?: false
        sdkLane.notify(event)
        if (!parked) publicLane.notify(event)
        emitConnectionEvents(event)
    }

    /**
     * Parks the public callbacks of the events [isHeld] accepts until the returned hold releases them.
     * Other events, and every event once the hold is closed, reach the public subscribers as they arrive.
     * A hold that is still open is closed.
     */
    fun holdPublicCallbacks(isHeld: (ChatEvent) -> Boolean): PublicCallbackHold {
        val newHold = Hold(isHeld)
        hold.getAndSet(newHold)?.close()
        return newHold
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

    private inner class Hold(private val isHeld: (ChatEvent) -> Boolean) : PublicCallbackHold {
        // In arrival order.
        private val parked = LinkedHashSet<ParkedEvent>()
        private var closed = false

        // Closed is checked for a hold that was read just before its close: nothing would release the event.
        fun park(event: ChatEvent): Boolean = synchronized(this) {
            isHeld(event) && !closed && parked.add(ParkedEvent(event))
        }

        override fun release(events: List<ChatEvent>) = synchronized(this) {
            events.forEach { event ->
                if (parked.remove(ParkedEvent(event))) publicLane.notify(event)
            }
        }

        // Queued under the lock, so an event that arrives during the close cannot overtake the parked ones.
        override fun close() = synchronized(this) {
            closed = true
            parked.forEach { publicLane.notify(it.event) }
            parked.clear()
            hold.compareAndSet(this, null)
            Unit
        }
    }

    /** Compared by identity: two equal events are two callbacks. */
    private class ParkedEvent(val event: ChatEvent) {
        override fun equals(other: Any?): Boolean = other is ParkedEvent && other.event === event
        override fun hashCode(): Int = System.identityHashCode(event)
    }

    /**
     * A set of subscriptions that get every event one at a time, in the order the socket emitted them.
     * With [isolateFailures], a subscription that throws is logged and the other ones still get the event.
     */
    private inner class Lane(private val isolateFailures: Boolean) {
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
                        deliver(subscription, event)
                    }
                }
            }
        }

        @Suppress("TooGenericExceptionCaught")
        private fun deliver(subscription: EventSubscription, event: ChatEvent) {
            if (!isolateFailures) return subscription.onNext(event)
            try {
                subscription.onNext(event)
            } catch (e: Exception) {
                logger.e(e) { "[notify] a subscriber failed on a '${event.type}' event" }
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

/**
 * Parks the callbacks of public subscribers. See [ChatEventsObservable.holdPublicCallbacks].
 */
internal interface PublicCallbackHold {

    /**
     * Calls the public subscribers with those of [events] that are parked, in the order given, without waiting
     * for them.
     */
    fun release(events: List<ChatEvent>)

    /**
     * Releases every parked event in arrival order and parks no more.
     */
    fun close()
}
