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

package io.getstream.chat.android.models

import androidx.compose.runtime.Immutable
import java.util.Date

/**
 * Represents a user's last read and delivered status in a channel.
 * Contains information about how many messages have not been read,
 * the last read information, and the last delivered information.
 *
 * @property user The user which has read some of the messages and may have some unread messages.
 * @property lastReceivedEventDate The time of the event that updated this [ChannelUserRead] object.
 * @property lastRead The time of the last read message.
 * @property unreadMessages How many messages are unread.
 * @property lastReadMessageId The ID of the last read message.
 * @property lastDeliveredAt The time of the last delivered message.
 * @property lastDeliveredMessageId The ID of the last delivered message.
 * @property softUnread True when the user marked the whole channel as unread without picking a message. The channel
 * is then unread with no count: [unreadMessages] stays 0. Only the current user's own read carries it.
 */
@Immutable
public data class ChannelUserRead(
    override val user: User,
    val lastReceivedEventDate: Date,
    val unreadMessages: Int,
    val lastRead: Date,
    val lastReadMessageId: String?,
    val lastDeliveredAt: Date? = null,
    val lastDeliveredMessageId: String? = null,
    val softUnread: Boolean = false,
) : UserEntity
