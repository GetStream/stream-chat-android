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

import io.getstream.chat.android.client.events.TypingStartEvent
import io.getstream.chat.android.client.events.TypingStopEvent
import io.getstream.chat.android.client.test.randomTypingStartEvent
import io.getstream.chat.android.client.test.randomTypingStopEvent
import io.getstream.chat.android.models.MemberInfo
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.TypingUser
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomMemberInfo
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
internal class TypingStoreTest {

    private val me = randomUser(id = "me")
    private val ann = randomUser(id = "ann")
    private val bob = randomUser(id = "bob")

    @Test
    fun `a typing start in a channel shows the user in that channel`() = runTest {
        val store = store()
        val member = randomMemberInfo()

        store.handle(listOf(start(ann, member = member)), me.id)

        assertEquals(mapOf(CID to typing("a", TypingUser(ann, member))), store.channels.value)
        assertEquals(emptyMap<String, TypingEvent>(), store.threads.value)
    }

    @Test
    fun `the users typing in a channel are in the order they started`() = runTest {
        val store = store()

        store.handle(listOf(start(ann, createdAt = Date(2_000)), start(bob, createdAt = Date(1_000))), me.id)

        assertEquals(listOf(bob, ann), store.channels.value.getValue(CID).typingUsers.map(TypingUser::user))
    }

    @Test
    fun `a user who starts typing again is listed once`() = runTest {
        val store = store()

        store.handle(listOf(start(ann), start(ann)), me.id)

        assertEquals(listOf(ann), store.channels.value.getValue(CID).typingUsers.map(TypingUser::user))
    }

    @Test
    fun `the current user's typing is left out`() = runTest {
        val store = store()
        store.handle(listOf(start(ann)), me.id)

        store.handle(listOf(start(me), start(me, parentId = PARENT), stop(me)), me.id)

        assertEquals(mapOf(CID to typing("a", TypingUser(ann))), store.channels.value)
        assertEquals(emptyMap<String, TypingEvent>(), store.threads.value)
    }

    @Test
    fun `a typing stop removes the user and a channel nobody types in`() = runTest {
        val store = store()
        store.handle(listOf(start(ann), start(bob)), me.id)

        store.handle(listOf(stop(ann)), me.id)
        assertEquals(mapOf(CID to typing("a", TypingUser(bob))), store.channels.value)

        store.handle(listOf(stop(bob)), me.id)
        assertEquals(emptyMap<String, TypingEvent>(), store.channels.value)
    }

    @Test
    fun `a typing start with no stop expires`() = runTest {
        val store = store()
        store.handle(listOf(start(ann), start(bob, parentId = PARENT)), me.id)

        advanceTimeBy(EXPIRY - 1)
        assertEquals(setOf(CID), store.channels.value.keys)
        assertEquals(setOf(PARENT), store.threads.value.keys)

        advanceTimeBy(2)
        assertEquals(emptyMap<String, TypingEvent>(), store.channels.value)
        assertEquals(emptyMap<String, TypingEvent>(), store.threads.value)
    }

    @Test
    fun `typing again restarts the expiry`() = runTest {
        val store = store()
        store.handle(listOf(start(ann)), me.id)
        advanceTimeBy(EXPIRY - 1)

        store.handle(listOf(start(ann)), me.id)
        advanceTimeBy(EXPIRY - 1)
        assertEquals(setOf(CID), store.channels.value.keys)

        advanceTimeBy(2)
        assertEquals(emptyMap<String, TypingEvent>(), store.channels.value)
    }

    @Test
    fun `a typing start in a thread shows in the thread and not in its channel`() = runTest {
        val store = store()

        store.handle(listOf(start(ann, parentId = PARENT)), me.id)

        assertEquals(mapOf(PARENT to typing("a", TypingUser(ann))), store.threads.value)
        assertEquals(emptyMap<String, TypingEvent>(), store.channels.value)
    }

    @Test
    fun `a typing stop ends the user's typing in the channel and in its threads whichever thread it names`() =
        runTest {
            val store = store()
            store.handle(listOf(start(ann), start(ann, parentId = PARENT), start(bob, parentId = PARENT)), me.id)

            store.handle(listOf(stop(ann, parentId = "another-thread")), me.id)

            assertEquals(emptyMap<String, TypingEvent>(), store.channels.value)
            assertEquals(mapOf(PARENT to typing("a", TypingUser(bob))), store.threads.value)
        }

    @Test
    fun `a typing stop in another channel changes nothing`() = runTest {
        val store = store()
        store.handle(listOf(start(ann), start(ann, parentId = PARENT)), me.id)

        store.handle(listOf(stop(ann, cid = OTHER_CID)), me.id)

        assertEquals(setOf(CID), store.channels.value.keys)
        assertEquals(setOf(PARENT), store.threads.value.keys)
    }

    @Test
    fun `removing a channel forgets its typing and the typing in its threads only`() = runTest {
        val store = store()
        store.handle(
            listOf(start(ann), start(ann, parentId = PARENT), start(bob, cid = OTHER_CID), start(bob, OTHER_CID, "p2")),
            me.id,
        )

        store.removeChannel(CID)

        assertEquals(setOf(OTHER_CID), store.channels.value.keys)
        assertEquals(setOf("p2"), store.threads.value.keys)
    }

    @Test
    fun `clear forgets everyone and a later start still expires`() = runTest {
        val store = store()
        store.handle(listOf(start(ann), start(bob, parentId = PARENT)), me.id)

        store.clear()
        assertEquals(emptyMap<String, TypingEvent>(), store.channels.value)
        assertEquals(emptyMap<String, TypingEvent>(), store.threads.value)

        advanceTimeBy(EXPIRY - 1)
        store.handle(listOf(start(ann)), me.id)
        advanceTimeBy(EXPIRY - 1)
        assertEquals(setOf(CID), store.channels.value.keys)
    }

    private fun TestScope.store() = TypingStore(backgroundScope)

    private fun typing(channelId: String, vararg users: TypingUser) =
        TypingEvent(channelId, users.map(TypingUser::user), users.toList())

    private fun start(
        user: User,
        cid: String = CID,
        parentId: String? = null,
        createdAt: Date = Date(1_000),
        member: MemberInfo? = null,
    ): TypingStartEvent = randomTypingStartEvent().copy(
        user = user,
        cid = cid,
        channelType = cid.substringBefore(':'),
        channelId = cid.substringAfter(':'),
        parentId = parentId,
        createdAt = createdAt,
        member = member,
    )

    private fun stop(user: User, cid: String = CID, parentId: String? = null): TypingStopEvent =
        randomTypingStopEvent().copy(
            user = user,
            cid = cid,
            channelType = cid.substringBefore(':'),
            channelId = cid.substringAfter(':'),
            parentId = parentId,
        )

    private companion object {
        private const val CID = "messaging:a"
        private const val OTHER_CID = "messaging:b"
        private const val PARENT = "parent"
        private const val EXPIRY = 7_000L
    }
}
