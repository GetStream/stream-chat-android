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

import io.getstream.chat.android.client.utils.message.isDeleted
import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark

/** The most marks of one type the server sends in [MarkGroup.latestBy]. */
private const val MARK_GROUP_LATEST_BY_LIMIT = 100

/**
 * This message with [mark] added as [currentUserId] sees it: in [Message.markGroups] when the current user wrote the
 * message, or in [Message.ownMarks] when the current user made the mark. Every device of both users receives the same
 * mark, so a mark the message already holds changes nothing.
 */
internal fun Message.addMark(mark: MessageMark, currentUserId: String?): Message = when {
    currentUserId == null -> this
    user.id == currentUserId -> addToMarkGroups(mark)
    mark.userId == currentUserId -> addToOwnMarks(mark)
    else -> this
}

private fun Message.addToMarkGroups(mark: MessageMark): Message {
    val group = markGroups[mark.type] ?: MarkGroup(count = 0, latestBy = emptyList())
    if (group.latestBy.any { it.userId == mark.userId }) return this
    val updatedGroup = MarkGroup(
        count = group.count + 1,
        latestBy = (listOf(mark) + group.latestBy).take(MARK_GROUP_LATEST_BY_LIMIT),
    )
    return copy(markGroups = markGroups + (mark.type to updatedGroup))
}

private fun Message.addToOwnMarks(mark: MessageMark): Message =
    if (ownMarks.any { it.type == mark.type }) this else copy(ownMarks = ownMarks + mark)

/**
 * This message with the marks of [local] when it carries none. Events and the edit response leave the marks out, and
 * users cannot remove a mark, so the local ones still hold. A deleted message keeps none, as the server sends it.
 *
 * A message edited so that it no longer has an attachment the mark type accepts keeps the local marks until it is
 * loaded from the server again: which attachments a mark type accepts is set on the server.
 */
internal fun Message.withMarksFrom(local: Message?): Message {
    if (local == null || isDeleted()) return this
    return copy(
        markGroups = markGroups.ifEmpty { local.markGroups },
        ownMarks = ownMarks.ifEmpty { local.ownMarks },
    )
}
