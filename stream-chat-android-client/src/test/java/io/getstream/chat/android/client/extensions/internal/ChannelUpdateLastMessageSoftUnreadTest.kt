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

import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.randomChannel
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test
import java.util.Date

internal class ChannelUpdateLastMessageSoftUnreadTest {

    private val currentUser = randomUser(id = "current-user")

    private fun markedChannel(): Channel = randomChannel(
        messages = listOf(message(id = "existing", createdAt = Date(1000))),
        read = listOf(
            ChannelUserRead(
                user = currentUser,
                lastRead = Date(1000),
                lastReceivedEventDate = Date(1000),
                unreadMessages = 0,
                lastReadMessageId = "existing",
                softUnread = true,
            ),
        ),
    )

    private fun message(id: String, createdAt: Date, userId: String = "other-user", shadowed: Boolean = false) =
        randomMessage(
            id = id,
            user = randomUser(id = userId),
            createdAt = createdAt,
            createdLocallyAt = null,
            deletedAt = null,
            deletedForMe = false,
            silent = false,
            shadowed = shadowed,
        )

    private fun Channel.currentUserReadAfter(message: Message, isNewMessage: Boolean = true): ChannelUserRead =
        updateLastMessage(Date(2500), message, currentUser.id, isNewMessage)
            .read.first { it.user.id == currentUser.id }

    @Test
    fun `a counted message from another user replaces the mark with a count`() {
        val read = markedChannel().currentUserReadAfter(message(id = "new", createdAt = Date(2000)))

        read.unreadMessages shouldBeEqualTo 1
        read.softUnread shouldBeEqualTo false
    }

    @Test
    fun `the user's own new message clears the mark, even when it is not counted`() {
        // Older than the last message, so it is not counted: only the own-message rule can clear the mark.
        val read = markedChannel()
            .currentUserReadAfter(message(id = "new", createdAt = Date(500), userId = currentUser.id))

        read.unreadMessages shouldBeEqualTo 0
        read.softUnread shouldBeEqualTo false
    }

    @Test
    fun `an edit of the user's own message keeps the mark`() {
        val ownMessage = message(id = "existing", createdAt = Date(1000), userId = currentUser.id)

        val read = markedChannel().currentUserReadAfter(ownMessage, isNewMessage = false)

        read.softUnread shouldBeEqualTo true
    }

    @Test
    fun `a message that is not counted keeps the mark`() {
        val read = markedChannel().currentUserReadAfter(message(id = "new", createdAt = Date(2000), shadowed = true))

        read.unreadMessages shouldBeEqualTo 0
        read.softUnread shouldBeEqualTo true
    }
}
