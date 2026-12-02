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
 * A mark a user put on a message, for example [TYPE_PLAYED] when they played its audio or video.
 *
 * There is at most one mark per message, user and type, and users cannot remove a mark.
 *
 * @param type The mark type, for example [TYPE_PLAYED].
 * @param messageId The ID of the marked message.
 * @param userId The ID of the user who marked the message.
 * @param createdAt When the user marked the message.
 * @param user The user who marked the message, when the source includes it.
 */
@Immutable
public data class MessageMark(
    val type: String,
    val messageId: String,
    val userId: String,
    val createdAt: Date,
    val user: User? = null,
) {
    public companion object {
        /**
         * The mark a user puts on another user's message when they play its voice recording, audio file or video.
         */
        public const val TYPE_PLAYED: String = "played"
    }
}

/**
 * The marks of one type on the current user's message.
 *
 * @param count The number of users who marked the message.
 * @param latestBy The marks of the latest users who marked the message, newest first. The server sends up to 100,
 * so it can hold fewer marks than [count].
 */
@Immutable
public data class MarkGroup(
    val count: Int,
    val latestBy: List<MessageMark>,
)

/**
 * The paginated result of [MessageMark]s on a message.
 *
 * @param marks The marks on the message, newest first.
 * @param next The token to load the next page, or null on the last page.
 */
@Immutable
public data class QueryMessageMarksResult(
    val marks: List<MessageMark>,
    val next: String?,
)
