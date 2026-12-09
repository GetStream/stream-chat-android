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

package io.getstream.chat.android.client.internal.offline.repository.domain.message.internal

import com.squareup.moshi.JsonClass
import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.MessageMark
import java.util.Date

/** A [MessageMark] stored on its message, which holds the message ID. */
@JsonClass(generateAdapter = true)
internal data class MessageMarkEntity(
    val type: String,
    val userId: String,
    val createdAt: Date,
)

/** A [MarkGroup] stored on its message. */
@JsonClass(generateAdapter = true)
internal data class MarkGroupEntity(
    val count: Int,
    val latestBy: List<MessageMarkEntity>,
)

internal fun MessageMarkEntity.toModel(messageId: String): MessageMark =
    MessageMark(type = type, messageId = messageId, userId = userId, createdAt = createdAt)

internal fun MessageMark.toEntity(): MessageMarkEntity =
    MessageMarkEntity(type = type, userId = userId, createdAt = createdAt)

internal fun MarkGroupEntity.toModel(messageId: String): MarkGroup =
    MarkGroup(count = count, latestBy = latestBy.map { it.toModel(messageId) })

internal fun MarkGroup.toEntity(): MarkGroupEntity =
    MarkGroupEntity(count = count, latestBy = latestBy.map(MessageMark::toEntity))
