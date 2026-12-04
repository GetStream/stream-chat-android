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

package io.getstream.chat.android.client.benchmark

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * A message of the mock server.
 *
 * @param createdAt When it was created, in epoch milliseconds, or null for the time it is sent at.
 * @param attachments How many image attachments it has.
 * @param reactions How many reactions of the sender it has, each of another type: 3 at most.
 */
internal data class MockMessage(
    val channelId: String,
    val id: String,
    val text: String,
    val userId: String = BenchmarkJson.SENDER_ID,
    val createdAt: Long? = null,
    val attachments: Int = 0,
    val reactions: Int = 0,
)

/** The payloads of the mock server, with the fields the backend always sends. */
internal object BenchmarkJson {

    const val CONNECTION_ID = "6cfffec7-40df-40ac-901a-6ea6c5b7fb83"

    /**
     * The user the client connects as. Each scenario sets its own: the database of a user stays open for the life
     * of the process, so a scenario with the user of an earlier one would start with that one's database.
     */
    @Volatile
    var currentUserId = "benchmark-user"
    const val SENDER_ID = "benchmark-sender"
    const val CHANNEL_TYPE = "messaging"
    private val SENDER_REACTION_TYPES = listOf("love", "haha", "wow")

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    fun date(millis: Long): String = synchronized(dateFormat) { dateFormat.format(Date(millis)) }

    fun connected(now: Long): String =
        """
        {
          "type": "connection.ok",
          "created_at": "${date(now)}",
          "connection_id": "$CONNECTION_ID",
          "me": {
            ${userFields(currentUserId, now)},
            "invisible": false,
            "devices": [],
            "mutes": [],
            "channel_mutes": [],
            "total_unread_count": 0,
            "unread_channels": 0,
            "unread_count": 0,
            "unread_threads": 0
          }
        }
        """.trimIndent()

    fun health(now: Long): String =
        """{"type": "health.check", "created_at": "${date(now)}", "connection_id": "$CONNECTION_ID"}"""

    /** The answer to a channel query. With the same [now] and [messages], it is the same answer every time. */
    fun channelState(channelId: String, now: Long, messages: List<MockMessage> = emptyList()): String =
        """
        {
          "duration": "1.00ms",
          "channel": ${channel(channelId, now)},
          "messages": [${messages.joinToString { message(it, now) }}],
          "pinned_messages": [],
          "members": [${member(currentUserId, now)}, ${member(SENDER_ID, now)}],
          "watcher_count": 1
        }
        """.trimIndent()

    /** The event of a new [message]. */
    fun newMessage(message: MockMessage, now: Long): String {
        // A message of the current user is not unread for them.
        val unread = if (message.userId == currentUserId) 0 else 1
        return """
        {
          "type": "message.new",
          "created_at": "${date(now)}",
          "user": ${user(message.userId, now)},
          "channel_type": "$CHANNEL_TYPE",
          "channel_id": "${message.channelId}",
          "cid": "$CHANNEL_TYPE:${message.channelId}",
          "watcher_count": 1,
          "total_unread_count": $unread,
          "unread_channels": $unread,
          "message_id": "${message.id}",
          "message": ${message(message, now)},
          "channel_last_message_at": "${date(now)}",
          "channel_message_count": 1
        }
        """.trimIndent()
    }

    /** The event of the current user's reaction of [type] to [message]. */
    fun newReaction(message: MockMessage, type: String, now: Long): String =
        """
        {
          "type": "reaction.new",
          "created_at": "${date(now)}",
          "user": ${user(currentUserId, now)},
          "channel_type": "$CHANNEL_TYPE",
          "channel_id": "${message.channelId}",
          "cid": "$CHANNEL_TYPE:${message.channelId}",
          "channel": ${channel(message.channelId, now)},
          "message_id": "${message.id}",
          "message": ${message(message, now, reactionType = type)},
          "reaction": ${reaction(message.id, type, now)},
          "channel_last_message_at": "${date(now)}"
        }
        """.trimIndent()

    /** The answer to the request that sent [message]. */
    fun sentMessage(message: MockMessage, now: Long): String =
        """{"duration": "1.00ms", "message": ${message(message, now)}}"""

    /** The answer to the request that sent the current user's reaction of [type] to [message]. */
    fun sentReaction(message: MockMessage, type: String, now: Long): String =
        """
        {
          "duration": "1.00ms",
          "message": ${message(message, now, reactionType = type)},
          "reaction": ${reaction(message.id, type, now)}
        }
        """.trimIndent()

    /** No missed events: the reconnect sync of the client has nothing to replay. */
    const val SYNC = """{"events": [], "duration": "1.00ms"}"""

    fun error(): String =
        """{"code": 16, "message": "not mocked", "StatusCode": 404, "duration": "0.00ms", "more_info": "", "details": []}"""

    private fun message(message: MockMessage, now: Long, reactionType: String? = null): String {
        val ownReactions = reactionType?.let { reaction(message.id, it, now) }.orEmpty()
        require(message.reactions <= SENDER_REACTION_TYPES.size) { "No type for ${message.reactions} reactions" }
        val senderTypes = SENDER_REACTION_TYPES.take(message.reactions)
        val senderReactions = senderTypes.map { reaction(message.id, it, now, SENDER_ID) }
        val reactions = (senderReactions + listOfNotNull(ownReactions.ifEmpty { null })).joinToString()
        val counts = (senderTypes + listOfNotNull(reactionType)).joinToString { """"$it": 1""" }
        val attachments = List(message.attachments) { attachment(message.id, it) }.joinToString()
        return """
        {
          "id": "${message.id}",
          "text": "${message.text}",
          "html": "<p>${message.text}</p>",
          "type": "regular",
          "cid": "$CHANNEL_TYPE:${message.channelId}",
          "user": ${user(message.userId, now)},
          "attachments": [$attachments],
          "latest_reactions": [$reactions],
          "own_reactions": [$ownReactions],
          "reaction_counts": {$counts},
          "reaction_scores": {$counts},
          "reply_count": 0,
          "deleted_reply_count": 0,
          "created_at": "${date(message.createdAt ?: now)}",
          "updated_at": "${date(message.createdAt ?: now)}",
          "mentioned_users": [],
          "thread_participants": [],
          "mentioned_channel": false,
          "mentioned_here": false,
          "pinned": false,
          "shadowed": false,
          "silent": false
        }
        """.trimIndent()
    }

    private fun attachment(messageId: String, index: Int): String =
        """
        {
          "type": "image",
          "image_url": "https://example.com/$messageId-$index.jpg",
          "fallback": "image $index",
          "original_width": 800,
          "original_height": 600
        }
        """.trimIndent()

    private fun reaction(messageId: String, type: String, now: Long, userId: String = currentUserId): String =
        """
        {
          "message_id": "$messageId",
          "type": "$type",
          "score": 1,
          "user": ${user(userId, now)},
          "user_id": "$userId",
          "created_at": "${date(now)}",
          "updated_at": "${date(now)}"
        }
        """.trimIndent()

    private fun channel(channelId: String, now: Long): String =
        """
        {
          "id": "$channelId",
          "type": "$CHANNEL_TYPE",
          "cid": "$CHANNEL_TYPE:$channelId",
          "disabled": false,
          "frozen": false,
          "created_at": "${date(now)}",
          "updated_at": "${date(now)}",
          "created_by": ${user(currentUserId, now)},
          "member_count": 2,
          "config": $CONFIG
        }
        """.trimIndent()

    private fun member(userId: String, now: Long): String =
        """
        {
          "user_id": "$userId",
          "user": ${user(userId, now)},
          "channel_role": "channel_member",
          "created_at": "${date(now)}",
          "updated_at": "${date(now)}",
          "banned": false,
          "shadow_banned": false,
          "notifications_muted": false
        }
        """.trimIndent()

    private fun user(userId: String, now: Long): String = "{ ${userFields(userId, now)} }"

    private fun userFields(userId: String, now: Long): String =
        """
        "id": "$userId",
        "role": "user",
        "language": "en",
        "created_at": "${date(now)}",
        "updated_at": "${date(now)}",
        "last_active": "${date(now)}",
        "banned": false,
        "online": true,
        "name": "$userId"
        """.trimIndent()

    private val CONFIG =
        """
        {
          "created_at": "2020-06-29T06:14:28.000Z",
          "updated_at": "2020-06-29T06:14:28.000Z",
          "name": "messaging",
          "typing_events": true,
          "count_messages": true,
          "quotes": true,
          "reminders": false,
          "shared_locations": false,
          "user_message_reminders": false,
          "read_events": true,
          "delivery_events": true,
          "connect_events": true,
          "search": true,
          "reactions": true,
          "replies": true,
          "mutes": true,
          "uploads": true,
          "url_enrichment": true,
          "custom_events": true,
          "push_notifications": true,
          "skip_last_msg_update_for_system_msgs": false,
          "message_retention": "infinite",
          "max_message_length": 5000,
          "polls": false,
          "automod": "disabled",
          "automod_behavior": "flag",
          "blocklist_behavior": "flag",
          "commands": [],
          "mark_messages_pending": false
        }
        """.trimIndent()
}
