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

package io.getstream.chat.android.client.extensions.internal

import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.randomDate
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomMessageMark
import io.getstream.chat.android.randomString
import io.getstream.chat.android.randomUser
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeTrue
import org.junit.jupiter.api.Test

internal class MessageMarksTest {

    private val currentUserId = randomString()
    private val otherUserId = randomString()

    @Test
    fun `A mark on the current user's message joins its mark group, newest first`() {
        val existing = randomMessageMark(type = MessageMark.TYPE_PLAYED)
        val message = randomMessage(
            user = randomUser(id = currentUserId),
            markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 1, latestBy = listOf(existing))),
        )
        val mark = randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = message.id, userId = otherUserId)

        val result = message.addMark(mark, currentUserId)

        result.markGroups shouldBeEqualTo mapOf(
            MessageMark.TYPE_PLAYED to MarkGroup(count = 2, latestBy = listOf(mark, existing)),
        )
        result.ownMarks shouldBeEqualTo message.ownMarks
    }

    @Test
    fun `The first mark of a type on the current user's message starts a group of one`() {
        val message = randomMessage(user = randomUser(id = currentUserId), markGroups = emptyMap())
        val mark = randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = message.id, userId = otherUserId)

        val result = message.addMark(mark, currentUserId)

        result.markGroups shouldBeEqualTo mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 1, latestBy = listOf(mark)))
    }

    @Test
    fun `The same mark arriving again does not count twice`() {
        val message = randomMessage(user = randomUser(id = currentUserId), markGroups = emptyMap())
        val mark = randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = message.id, userId = otherUserId)

        val result = message.addMark(mark, currentUserId).addMark(mark.copy(createdAt = randomDate()), currentUserId)

        result.markGroups.getValue(MessageMark.TYPE_PLAYED).count shouldBeEqualTo 1
    }

    @Test
    fun `The latest marks of a group stop at the 100 the server sends`() {
        val latestBy = List(100) { randomMessageMark(type = MessageMark.TYPE_PLAYED) }
        val message = randomMessage(
            user = randomUser(id = currentUserId),
            markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 150, latestBy = latestBy)),
        )
        val mark = randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = message.id, userId = otherUserId)

        val group = message.addMark(mark, currentUserId).markGroups.getValue(MessageMark.TYPE_PLAYED)

        group.count shouldBeEqualTo 151
        group.latestBy shouldBeEqualTo listOf(mark) + latestBy.dropLast(1)
    }

    @Test
    fun `The current user's mark on another user's message joins its own marks once`() {
        val message = randomMessage(user = randomUser(id = otherUserId), ownMarks = emptyList())
        val mark = randomMessageMark(type = MessageMark.TYPE_PLAYED, messageId = message.id, userId = currentUserId)

        val result = message.addMark(mark, currentUserId).addMark(mark, currentUserId)

        result.ownMarks shouldBeEqualTo listOf(mark)
        result.markGroups shouldBeEqualTo message.markGroups
    }

    @Test
    fun `A mark by another user on another user's message changes nothing`() {
        val message = randomMessage(user = randomUser(id = otherUserId))
        val mark = randomMessageMark(messageId = message.id, userId = randomString())

        (message.addMark(mark, currentUserId) === message).shouldBeTrue()
    }

    @Test
    fun `Without a current user a mark changes nothing`() {
        val message = randomMessage()
        val mark = randomMessageMark(messageId = message.id)

        (message.addMark(mark, currentUserId = null) === message).shouldBeTrue()
    }

    @Test
    fun `A message without marks takes the marks of its local copy`() {
        val markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 1, latestBy = listOf(randomMessageMark())))
        val ownMarks = listOf(randomMessageMark())
        val local = randomMessage(deletedAt = null, deletedForMe = false, markGroups = markGroups, ownMarks = ownMarks)
        val incoming = local.copy(text = randomString(), markGroups = emptyMap(), ownMarks = emptyList())

        incoming.withMarksFrom(local) shouldBeEqualTo incoming.copy(markGroups = markGroups, ownMarks = ownMarks)
    }

    @Test
    fun `A message with marks keeps its own over the local copy`() {
        val local = randomMessage(
            markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 1, latestBy = listOf(randomMessageMark()))),
            ownMarks = listOf(randomMessageMark()),
        )
        val incoming = randomMessage(
            markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 2, latestBy = listOf(randomMessageMark()))),
            ownMarks = listOf(randomMessageMark()),
        )

        incoming.withMarksFrom(local) shouldBeEqualTo incoming
    }

    @Test
    fun `A deleted message does not take the marks of its local copy`() {
        val local = randomMessage(
            markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 1, latestBy = listOf(randomMessageMark()))),
            ownMarks = listOf(randomMessageMark()),
        )
        val deleted = local.copy(deletedAt = randomDate(), markGroups = emptyMap(), ownMarks = emptyList())

        deleted.withMarksFrom(local) shouldBeEqualTo deleted
    }

    @Test
    fun `Without a local copy a message keeps what it has`() {
        val incoming = randomMessage()

        incoming.withMarksFrom(null) shouldBeEqualTo incoming
    }
}
