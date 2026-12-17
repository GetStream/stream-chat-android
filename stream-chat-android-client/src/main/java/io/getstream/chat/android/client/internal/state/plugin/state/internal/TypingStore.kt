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

package io.getstream.chat.android.client.internal.state.plugin.state.internal

import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.TypingStartEvent
import io.getstream.chat.android.client.events.TypingStopEvent
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.TypingUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The users typing in each channel and each thread, other than the current user. A user stops typing with a typing
 * stop, or [expiryMs] after their last typing start when no stop arrives.
 *
 * @param scope Runs the expiry of each typing start.
 */
internal class TypingStore(
    private val scope: CoroutineScope,
    private val expiryMs: Long = EXPIRY_MS,
) {

    private val lock = Any()
    private val inChannels = Place()
    private val inThreads = Place()

    /** The typing state of each channel someone types in outside of a thread, by cid. */
    val channels: StateFlow<Map<String, TypingEvent>> = inChannels.state.asStateFlow()

    /** The typing state of each thread someone types in, by the id of its parent message. */
    val threads: StateFlow<Map<String, TypingEvent>> = inThreads.state.asStateFlow()

    /**
     * Applies the typing starts and stops of [events]. A start counts for its thread, or for its channel when it
     * names none. A stop ends the user's typing in its channel and in every thread of it, since a stop can name
     * another thread than its start.
     */
    fun handle(events: List<ChatEvent>, currentUserId: String?) {
        events.forEach { event ->
            when (event) {
                is TypingStartEvent -> if (event.user.id != currentUserId) start(event)
                is TypingStopEvent -> stop(event.cid, event.user.id)
                else -> Unit
            }
        }
    }

    /** Forgets who types in the channel and in its threads. */
    fun removeChannel(cid: String) = synchronized(lock) {
        inChannels.remove { it.cid == cid }
        inThreads.remove { it.cid == cid }
    }

    /** Forgets everyone typing. */
    fun clear() = synchronized(lock) {
        inChannels.remove { true }
        inThreads.remove { true }
    }

    private fun start(event: TypingStartEvent) = synchronized(lock) {
        val parentId = event.parentId
        val place = if (parentId == null) inChannels else inThreads
        val typing = Typing(event)
        typing.expiry = scope.launch {
            delay(expiryMs)
            synchronized(lock) { place.remove { it === typing } }
        }
        place.add(parentId ?: event.cid, typing)
    }

    private fun stop(cid: String, userId: String) = synchronized(lock) {
        inChannels.remove { it.cid == cid && it.userId == userId }
        inThreads.remove { it.cid == cid && it.userId == userId }
    }

    private class Typing(val event: TypingStartEvent) {
        val cid: String get() = event.cid
        val userId: String get() = event.user.id
        var expiry: Job? = null
    }

    /** The typing starts of the channels or of the threads, by key and then by user id. Guarded by [lock]. */
    private class Place {
        private val typing = HashMap<String, MutableMap<String, Typing>>()
        val state = MutableStateFlow<Map<String, TypingEvent>>(emptyMap())

        fun add(key: String, added: Typing) {
            typing.getOrPut(key, ::HashMap).put(added.userId, added)?.expiry?.cancel()
            publish(setOf(key))
        }

        fun remove(matches: (Typing) -> Boolean) {
            val changed = HashSet<String>()
            typing.forEach { (key, users) ->
                val removed = users.values.filter(matches)
                removed.forEach { users.remove(it.userId)?.expiry?.cancel() }
                if (removed.isNotEmpty()) changed += key
            }
            if (changed.isNotEmpty()) publish(changed)
        }

        private fun publish(keys: Set<String>) {
            keys.forEach { key -> if (typing[key].isNullOrEmpty()) typing.remove(key) }
            state.update { current ->
                (current - keys) + keys.mapNotNull { key -> typing[key]?.let { key to it.values.toTypingEvent() } }
            }
        }

        @Suppress("DEPRECATION")
        private fun Collection<Typing>.toTypingEvent(): TypingEvent {
            val typingUsers = sortedBy { it.event.createdAt }.map { TypingUser(it.event.user, it.event.member) }
            return TypingEvent(
                channelId = first().event.channelId,
                users = typingUsers.map(TypingUser::user),
                typingUsers = typingUsers,
            )
        }
    }

    private companion object {
        private const val EXPIRY_MS = 7_000L
    }
}
