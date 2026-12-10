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

package io.getstream.chat.android.client.extensions

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.extensions.internal.NEVER
import io.getstream.chat.android.client.extensions.internal.containsUserMention
import io.getstream.chat.android.client.extensions.internal.wasCreatedAfter
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserId

/**
 * Checks if the channel is an anonymous channel (without name).
 */
public fun Channel.isAnonymousChannel(): Boolean = id.isAnonymousChannelId()

/**
 * Checks if the channel is pinned or not for the current user.
 *
 * @return True if the channel is pinned for the current user.
 */
public fun Channel.isPinned(): Boolean = membership?.pinnedAt != null

/**
 * Checks if the channel is archived or not for the current user.
 *
 * @return True if the channel is archived for the current user.
 */
public fun Channel.isArchive(): Boolean = membership?.archivedAt != null

/**
 * Checks if [Channel] is muted for [user].
 *
 * @return True if the channel is muted for [user].
 */
public fun Channel.isMutedFor(user: User): Boolean = user.channelMutes.any { mute -> mute.channel?.cid == cid }

/**
 * Returns a list of users that are members of the channel excluding the currently
 * logged in user.
 *
 * @param currentUser The currently logged in user.
 * @return The list of users in the channel without the current user.
 */
@InternalStreamChatApi
public fun Channel.getUsersExcludingCurrent(
    currentUser: User? = ChatClient.instance().getCurrentUser(),
): List<User> = getMembersExcludingCurrent(currentUser).map { it.user }

/**
 * Returns a list of members of the channel excluding the currently logged in user.
 *
 * @param currentUser The currently logged in user.
 * @return The list of members in the channel without the current user.
 */
@InternalStreamChatApi
public fun Channel.getMembersExcludingCurrent(
    currentUser: User? = ChatClient.instance().getCurrentUser(),
): List<Member> =
    members.filter { it.user.id != currentUser?.id }

/**
 * Counts messages in which [user] is mentioned.
 * The method relies on the [Channel.messages] list and doesn't do any API call.
 * Therefore, the count might be not reliable as it relies on the local data.
 *
 * @param user The User object for which unread mentions are counted.
 *
 * @return Number of messages containing unread user mention.
 */
public fun Channel.countUnreadMentionsForUser(user: User): Int {
    val lastMessageSeenDate = userRead(user.id)?.lastRead

    val messagesToCheck = if (lastMessageSeenDate == null) {
        messages
    } else {
        messages.filter { message -> message.wasCreatedAfter(lastMessageSeenDate) }
    }

    return messagesToCheck.count { message -> message.containsUserMention(user) }
}

/**
 * Returns the number of unread messages in the channel for the current user.
 *
 * @return The number of unread messages in the channel for the current user.
 */
public fun Channel.currentUserUnreadCount(
    currentUserId: UserId? = ChatClient.instance().getCurrentUser()?.id,
): Int = currentUserId?.let(::userRead)?.unreadMessages ?: 0

/**
 * Returns whether the current user marked the whole channel as unread without picking a message. Such a channel has
 * an unread mark but no unread count: [currentUserUnreadCount] is 0. See [ChannelUserRead.softUnread].
 *
 * @param currentUserId The ID of the current user. If not provided, the ID of the current user will be taken
 * from the ChatClient if it is available.
 */
public fun Channel.currentUserSoftUnread(
    currentUserId: UserId? = ChatClient.instance().getCurrentUser()?.id,
): Boolean = currentUserId?.let(::userRead)?.softUnread == true

/**
 * Synchronizes the unread count of the channel with the read state of the current user.
 *
 * @param currentUserId The ID of the current user. If not provided, the ID of the current user will be taken
 * from the ChatClient if it is available.
 *
 * @return A new instance of the channel with the unread count synchronized with the read state of the current user.
 */
public fun Channel.syncUnreadCountWithReads(
    currentUserId: UserId? = ChatClient.instance().getCurrentUser()?.id,
): Channel =
    copy(unreadCount = currentUserUnreadCount(currentUserId))

/**
 * Returns the user's read state for this channel.
 *
 * @param userId The ID of the user whose read state is to be retrieved.
 * @return The [ChannelUserRead] object representing the user's read state, or null if not found.
 */
internal fun Channel.userRead(userId: UserId): ChannelUserRead? =
    read.firstOrNull { read -> read.user.id == userId }

/**
 * Returns a list of [ChannelUserRead] objects representing which ones have
 * read the given [message].
 *
 * A message is considered read by a user if:
 * - The user is not the sender of the message
 * - The user has read the message
 *
 * @param message The [Message] object for which to find read reads.
 * @return A list of [ChannelUserRead] objects representing users who have read the message
 */
public fun Channel.readsOf(message: Message): List<ChannelUserRead> =
    read.filter { read ->
        read.user.id != message.user.id &&
            read.lastRead >= message.getCreatedAtOrDefault(NEVER)
    }

/**
 * Returns a list of [ChannelUserRead] objects representing which ones have
 * delivered the given [message].
 *
 * A message is considered delivered to a user if:
 * - The user is not the sender of the message
 * - The user has received (delivered) the message
 *
 * @param message The [Message] object for which to find delivered reads.
 * @return A list of [ChannelUserRead] objects representing users who have delivered the message.
 */
public fun Channel.deliveredReadsOf(message: Message): List<ChannelUserRead> =
    read.filter { read ->
        read.user.id != message.user.id &&
            (read.lastDeliveredAt ?: NEVER) >= message.getCreatedAtOrDefault(NEVER)
    }
