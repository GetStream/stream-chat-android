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

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass
import java.util.Date

@Suppress("LongParameterList")
@Entity(tableName = POLL_ENTITY_TABLE_NAME)
internal class PollEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val description: String,
    val options: List<OptionEntity>,
    val votingVisibility: String,
    val enforceUniqueVote: Boolean,
    val maxVotesAllowed: Int?,
    val allowUserSuggestedOptions: Boolean,
    val allowAnswers: Boolean,
    val voteCount: Int,
    val voteCountsByOption: Map<String, Int>,
    val votes: List<VoteEntity>,
    val ownVotes: List<VoteEntity>,
    val createdAt: Date,
    val updatedAt: Date,
    val closed: Boolean,
    val answersCount: Int,
    val answers: List<AnswerEntity>,
    val createdById: String?,
    val extraData: Map<String, Any>,
    val nameI18n: Map<String, String> = emptyMap(),
    val descriptionI18n: Map<String, String> = emptyMap(),
    /** The store write that last changed the row. */
    val version: Long = 0,
)

@JsonClass(generateAdapter = true)
internal class OptionEntity(
    val id: String,
    val text: String,
    val extraData: Map<String, Any>,
    val textI18n: Map<String, String> = emptyMap(),
)

@JsonClass(generateAdapter = true)
internal class VoteEntity(
    val id: String,
    val pollId: String,
    val optionId: String,
    val createdAt: Date,
    val updatedAt: Date,
    val userId: String?,
)

@JsonClass(generateAdapter = true)
internal class AnswerEntity(
    val id: String,
    val pollId: String,
    val text: String,
    val createdAt: Date,
    val updatedAt: Date,
    val userId: String?,
    val textI18n: Map<String, String> = emptyMap(),
)

internal const val POLL_ENTITY_TABLE_NAME = "stream_chat_poll"
