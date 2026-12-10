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

import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.NotificationMarkUnreadEvent
import io.getstream.result.Result
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import java.util.Date

internal class NotificationMarkUnreadEventParsingTest {

    private val parser = ParserFactory.createMoshiChatParser()

    @Test
    fun `A whole-channel mark on a channel that was never read is parsed`() {
        val event = parse(markUnreadJson(lastRead = ""))

        event.softUnread shouldBeEqualTo true
        event.unreadMessages shouldBeEqualTo 0
        event.firstUnreadMessageId shouldBeEqualTo ""
        event.lastReadMessageAt shouldBeEqualTo Date(0)
        event.lastReadMessageId shouldBeEqualTo null
    }

    @Test
    fun `A whole-channel mark on a channel that was read keeps the last read position`() {
        val event = parse(
            markUnreadJson(
                lastRead = """"last_read_at": "2026-12-01T10:00:00.000Z", "last_read_message_id": "messageId",""",
            ),
        )

        event.softUnread shouldBeEqualTo true
        event.firstUnreadMessageId shouldBeEqualTo ""
        event.lastReadMessageAt shouldBeEqualTo Date(1_796_119_200_000)
        event.lastReadMessageId shouldBeEqualTo "messageId"
    }

    @Test
    fun `A mark unread from a message is not a whole-channel mark`() {
        val json = """
            {
              "type": "notification.mark_unread",
              "created_at": "2026-12-10T10:00:00.000Z",
              "cid": "messaging:channelId",
              "channel_type": "messaging",
              "channel_id": "channelId",
              "user": {"id": "bender", "role": "user", "banned": false, "online": true},
              "first_unread_message_id": "firstUnreadId",
              "last_read_at": "2026-12-01T10:00:00.000Z",
              "last_read_message_id": "messageId",
              "unread_messages": 2
            }
        """.trimIndent()

        val event = parse(json)

        event.softUnread shouldBeEqualTo false
        event.firstUnreadMessageId shouldBeEqualTo "firstUnreadId"
        event.unreadMessages shouldBeEqualTo 2
    }

    private fun parse(json: String): NotificationMarkUnreadEvent {
        val result = parser.fromJsonOrError(json, ChatEvent::class.java)
        result shouldBeInstanceOf Result.Success::class
        return (result as Result.Success).value as NotificationMarkUnreadEvent
    }

    // The payload the server sends for a whole-channel mark: no first unread message, and the last read fields only
    // when the channel was read before. With grouped unread counts on, the server sends the counts as null.
    private fun markUnreadJson(lastRead: String): String = """
        {
          "type": "notification.mark_unread",
          "created_at": "2026-12-10T10:00:00.000Z",
          "cid": "messaging:channelId",
          "channel_type": "messaging",
          "channel_id": "channelId",
          "user": {"id": "bender", "role": "user", "banned": false, "online": true},
          $lastRead
          "soft_unread": true,
          "unread_messages": 0,
          "unread_count": null,
          "total_unread_count": null,
          "unread_channels": null,
          "unread_threads": 0,
          "unread_thread_messages": 0
        }
    """.trimIndent()
}
