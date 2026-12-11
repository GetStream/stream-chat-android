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

package io.getstream.chat.android.ui.common.utils

import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import org.amshove.kluent.`should be`
import org.junit.jupiter.api.Test
import java.util.Date

internal class MessageWindowTest {

    private val currentUser = randomUser()
    private val ownCapabilities = setOf(ChannelCapabilities.UPDATE_OWN_MESSAGE, ChannelCapabilities.DELETE_OWN_MESSAGE)
    private val config = Config(messageEditWindow = WINDOW_SECONDS, messageDeleteWindow = WINDOW_SECONDS)

    @Test
    fun `the windows have passed for an own message older than the window`() {
        val message = ownMessage(ageSeconds = WINDOW_SECONDS + MARGIN_SECONDS)

        isMessageEditWindowExpired(currentUser, message, ownCapabilities, config) `should be` true
        isMessageDeleteWindowExpired(currentUser, message, ownCapabilities, config) `should be` true
    }

    @Test
    fun `the windows have not passed for an own message younger than the window`() {
        val message = ownMessage(ageSeconds = WINDOW_SECONDS - MARGIN_SECONDS)

        isMessageEditWindowExpired(currentUser, message, ownCapabilities, config) `should be` false
        isMessageDeleteWindowExpired(currentUser, message, ownCapabilities, config) `should be` false
    }

    @Test
    fun `the windows never pass when the channel type has none`() {
        val message = ownMessage(ageSeconds = WINDOW_SECONDS * 100)

        isMessageEditWindowExpired(currentUser, message, ownCapabilities, Config()) `should be` false
        isMessageDeleteWindowExpired(currentUser, message, ownCapabilities, Config()) `should be` false
    }

    @Test
    fun `the windows are independent`() {
        val message = ownMessage(ageSeconds = WINDOW_SECONDS + MARGIN_SECONDS)
        val editOnly = Config(messageEditWindow = WINDOW_SECONDS)

        isMessageEditWindowExpired(currentUser, message, ownCapabilities, editOnly) `should be` true
        isMessageDeleteWindowExpired(currentUser, message, ownCapabilities, editOnly) `should be` false
    }

    @Test
    fun `the windows do not limit the messages of other users`() {
        val message = ownMessage(ageSeconds = WINDOW_SECONDS + MARGIN_SECONDS).copy(user = randomUser())

        isMessageEditWindowExpired(currentUser, message, ownCapabilities, config) `should be` false
        isMessageDeleteWindowExpired(currentUser, message, ownCapabilities, config) `should be` false
    }

    @Test
    fun `the windows do not limit a user who can change any message`() {
        val message = ownMessage(ageSeconds = WINDOW_SECONDS + MARGIN_SECONDS)
        val anyCapabilities = ownCapabilities +
            ChannelCapabilities.UPDATE_ANY_MESSAGE + ChannelCapabilities.DELETE_ANY_MESSAGE

        isMessageEditWindowExpired(currentUser, message, anyCapabilities, config) `should be` false
        isMessageDeleteWindowExpired(currentUser, message, anyCapabilities, config) `should be` false
    }

    @Test
    fun `the windows do not limit a message that is only on the device`() {
        val old = ownMessage(ageSeconds = WINDOW_SECONDS + MARGIN_SECONDS)
        listOf(
            old.copy(syncStatus = SyncStatus.FAILED_PERMANENTLY),
            old.copy(createdAt = null, createdLocallyAt = Date(0)),
            old.copy(type = MessageType.ERROR),
            old.copy(type = MessageType.EPHEMERAL),
        ).forEach { message ->
            isMessageEditWindowExpired(currentUser, message, ownCapabilities, config) `should be` false
            isMessageDeleteWindowExpired(currentUser, message, ownCapabilities, config) `should be` false
        }
    }

    private fun ownMessage(ageSeconds: Int): Message = randomMessage(
        user = currentUser,
        type = MessageType.REGULAR,
        syncStatus = SyncStatus.COMPLETED,
        createdAt = Date(System.currentTimeMillis() - ageSeconds * 1000L),
        moderation = null,
        moderationDetails = null,
    )

    private companion object {
        const val WINDOW_SECONDS = 600
        const val MARGIN_SECONDS = 60
    }
}
