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
import io.getstream.chat.android.client.events.NotificationSoftUnreadClearedEvent
import io.getstream.result.Result
import org.amshove.kluent.shouldBeEqualTo
import org.amshove.kluent.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

internal class NotificationSoftUnreadClearedEventParsingTest {

    private val parser = ParserFactory.createMoshiChatParser()

    @Test
    fun `A soft unread clear with the classic unread counts is parsed`() {
        val result = parser.fromJsonOrError(clearedJson(counts = CLASSIC_COUNTS), ChatEvent::class.java)

        val event = (result as Result.Success).value as NotificationSoftUnreadClearedEvent
        event.cid shouldBeEqualTo "messaging:channelId"
        event.user.id shouldBeEqualTo "bender"
        event.totalUnreadCount shouldBeEqualTo 4
        event.unreadChannels shouldBeEqualTo 2
        event.unreadThreads shouldBeEqualTo 1
        event.groupedUnreadChannels shouldBeEqualTo null
    }

    @Test
    fun `A soft unread clear for an app with grouped unread counts has only the grouped counts`() {
        val result = parser.fromJsonOrError(clearedJson(counts = GROUPED_COUNTS), ChatEvent::class.java)

        val event = (result as Result.Success).value as NotificationSoftUnreadClearedEvent
        event.groupedUnreadChannels shouldBeEqualTo mapOf("direct" to 2, "support" to 5)
        event.totalUnreadCount shouldBeEqualTo 0
        event.unreadChannels shouldBeEqualTo 0
        event.unreadThreads shouldBeEqualTo 1
    }

    @ParameterizedTest
    @ValueSource(strings = ["cid", "channel_type", "channel_id", "user"])
    fun `A soft unread clear without a required field is not parsed`(field: String) {
        val json = parser.toJson(parser.fromJson(clearedJson(counts = CLASSIC_COUNTS), Map::class.java).minus(field))

        parser.fromJsonOrError(json, ChatEvent::class.java) shouldBeInstanceOf Result.Failure::class
    }

    @Test
    fun `A soft unread clear without an optional field is parsed`() {
        val json = parser.toJson(
            parser.fromJson(clearedJson(counts = CLASSIC_COUNTS), Map::class.java).minus("unread_threads"),
        )

        val event = (parser.fromJsonOrError(json, ChatEvent::class.java) as Result.Success).value
            as NotificationSoftUnreadClearedEvent
        event.unreadThreads shouldBeEqualTo null
        event.totalUnreadCount shouldBeEqualTo 4
    }

    // The payload the server sends when the user's own activity clears the mark.
    private fun clearedJson(counts: String): String = """
        {
          "type": "notification.soft_unread_cleared",
          "created_at": "2026-12-10T10:00:00.000Z",
          "cid": "messaging:channelId",
          "channel_type": "messaging",
          "channel_id": "channelId",
          "user": {"id": "bender", "role": "user", "banned": false, "online": true},
          $counts
          "unread_threads": 1
        }
    """.trimIndent()

    private companion object {
        const val CLASSIC_COUNTS = """"unread_count": 4, "total_unread_count": 4, "unread_channels": 2,"""
        const val GROUPED_COUNTS = """"grouped_unread_channels": {"direct": 2, "support": 5},"""
    }
}
