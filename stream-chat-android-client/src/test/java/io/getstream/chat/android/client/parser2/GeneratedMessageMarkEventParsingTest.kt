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

package io.getstream.chat.android.client.parser2

import com.squareup.moshi.JsonDataException
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.MessageMarkAddedEvent
import io.getstream.chat.android.models.MessageMark
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeInstanceOf
import org.amshove.kluent.shouldBeNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.Date

/** The message mark event parsed through its generated model, with a payload shaped like the WebSocket sends it. */
internal class GeneratedMessageMarkEventParsingTest {

    private val parser = ParserFactory.createMoshiChatParser()

    @Test
    fun `A message mark event maps to its domain event`() {
        val event = parser.fromJson(json(), ChatEvent::class.java).shouldBeInstanceOf<MessageMarkAddedEvent>()

        event.type shouldBeEqualTo "message.mark_added"
        event.rawCreatedAt shouldBeEqualTo "2026-11-12T10:00:00.123456789Z"
        event.cid shouldBeEqualTo "messaging:general"
        event.channelType shouldBeEqualTo "messaging"
        event.channelId shouldBeEqualTo "general"
        event.user.id shouldBeEqualTo "listener"
        event.parentId shouldBeEqualTo "thread-root"
        event.mark shouldBeEqualTo MessageMark(
            type = MessageMark.TYPE_PLAYED,
            messageId = "voice-note",
            userId = "listener",
            createdAt = Date(MARK_CREATED_AT_MILLIS),
        )
    }

    @Test
    fun `A mark on a top-level message has no parent ID`() {
        val event = parser.fromJson(json(parentId = null), ChatEvent::class.java)
            .shouldBeInstanceOf<MessageMarkAddedEvent>()

        event.parentId.shouldBeNull()
    }

    @Test
    fun `A message mark event without a cid is rejected`() {
        assertThrows<JsonDataException> {
            parser.fromJson(json(cid = null), ChatEvent::class.java)
        }
    }

    @Test
    fun `A message mark event without a user is rejected`() {
        assertThrows<JsonDataException> {
            parser.fromJson(json(user = null), ChatEvent::class.java)
        }
    }

    private fun json(
        cid: String? = "\"messaging:general\"",
        user: String? = USER_JSON,
        parentId: String? = "\"thread-root\"",
    ): String = listOfNotNull(
        "\"type\": \"message.mark_added\"",
        cid?.let { "\"cid\": $it" },
        "\"channel_type\": \"messaging\"",
        "\"channel_id\": \"general\"",
        "\"message_id\": \"voice-note\"",
        parentId?.let { "\"parent_id\": $it" },
        user?.let { "\"user\": $it" },
        """
        "mark": {
            "type": "played",
            "message_id": "voice-note",
            "user_id": "listener",
            "created_at": "2026-11-12T10:00:00.123Z"
        }
        """.trimIndent(),
        "\"created_at\": \"2026-11-12T10:00:00.123456789Z\"",
    ).joinToString(prefix = "{", postfix = "}")

    private companion object {
        private const val MARK_CREATED_AT_MILLIS = 1794477600123L
        private val USER_JSON = """
            {
              "id": "listener", "role": "user", "language": "en", "banned": false, "online": false,
              "created_at": "2026-09-22T10:00:00.000Z", "updated_at": "2026-09-22T10:00:00.000Z"
            }
        """.trimIndent()
    }
}
