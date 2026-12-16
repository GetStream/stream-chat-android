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

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal.AttachmentEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.message.channelinfo.internal.ChannelInfoEntity
import io.getstream.chat.android.client.internal.offline.repository.domain.reaction.internal.ReactionEntity
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.UserGroup
import java.util.Date

internal data class MessageEntity(
    @Embedded val messageInnerEntity: MessageInnerEntity,
    @Relation(entity = AttachmentEntity::class, parentColumn = "id", entityColumn = "messageId")
    val attachments: List<AttachmentEntity>,
    /** the reactions from the current user */
    @Relation(entity = ReactionEntity::class, parentColumn = "id", entityColumn = "messageId")
    val ownReactions: List<ReactionEntity> = emptyList(),
    /** the last 5 reactions on this message */
    @Relation(entity = ReactionEntity::class, parentColumn = "id", entityColumn = "messageId")
    val latestReactions: List<ReactionEntity> = emptyList(),
)

@Entity(
    tableName = MESSAGE_ENTITY_TABLE_NAME,
    indices = [
        Index(value = ["cid", "createdAt"]),
        Index(value = ["cid", "sortAt"]),
        Index(value = ["parentId", "sortAt"]),
        Index(value = ["syncStatus"]),
    ],
)
internal data class MessageInnerEntity(
    @PrimaryKey
    val id: String,
    val cid: String,
    val userId: String,
    /** the message text */
    val text: String = "",
    /** the message text formatted as html **/
    val html: String = "",
    /** message type can be system, regular or ephemeral */
    val type: String = "",
    /** if the message has been synced to the servers, default is synced */
    val syncStatus: SyncStatus = SyncStatus.COMPLETED,
    /** the number of replies */
    val replyCount: Int = 0,
    /** the number of deleted replies */
    val deletedReplyCount: Int = 0,
    /** when the message was created */
    val createdAt: Date? = null,
    /** when the message was created locally */
    val createdLocallyAt: Date? = null,
    /** when the message was updated */
    val updatedAt: Date? = null,
    /** when the message was updated locally */
    val updatedLocallyAt: Date? = null,
    /** when the message was deleted */
    val deletedAt: Date? = null,
    /** the users mentioned in this message */
    val remoteMentionedUserIds: List<String> = emptyList(),
    /** the users to be mentioned in this message */
    val mentionedUsersId: List<String> = emptyList(),
    /** whether this message includes an `@here` mention */
    val mentionedHere: Boolean = false,
    /** whether this message includes an `@channel` mention */
    val mentionedChannel: Boolean = false,
    /** the user groups mentioned in this message */
    val mentionedGroups: List<UserGroup> = emptyList(),
    /** the roles mentioned in this message */
    val mentionedRoles: List<String> = emptyList(),
    /** a mapping between reaction type and the count, ie like:10, heart:4 */
    val reactionCounts: Map<String, Int> = emptyMap(),
    /** a mapping between reaction type and the reaction score, ie like:10, heart:4 */
    val reactionScores: Map<String, Int> = emptyMap(),
    val reactionGroups: Map<String, ReactionGroupEntity> = emptyMap(),
    /** parent id, used for threads */
    val parentId: String? = null,
    /** slash command like /giphy etc */
    val command: String? = null,
    /** if the message was sent by shadow banned user */
    val shadowed: Boolean = false,
    /** message internationalization mapping.*/
    val i18n: Map<String, String> = emptyMap(),
    /** if the message is also shown in the channel **/
    val showInChannel: Boolean = false,
    @Embedded(prefix = "channel_info")
    val channelInfo: ChannelInfoEntity? = null,
    /** if the message is silent  **/
    val silent: Boolean = false,
    /** all the custom data provided for this message */
    val extraData: Map<String, Any> = emptyMap(),
    /** the ID of the quoted message **/
    val replyToId: String?,
    /** whether message is pinned or not **/
    val pinned: Boolean,
    /** date when the message got pinned **/
    val pinnedAt: Date? = null,
    /** date when pinned message expires **/
    val pinExpires: Date? = null,
    /** the ID of the user who pinned the message **/
    val pinnedByUserId: String?,
    /** participants of thread replies */
    val threadParticipantsIds: List<String> = emptyList(),
    /**
     * If the message should skip triggering a push notification when sent. Used when sending a new message.
     * Note: This property is local only, it is not sent to the backend.
     */
    var skipPushNotification: Boolean = false,

    /**
     * If the message should skip enriching the URL. If URl is not enriched, it will not be
     * displayed as a link attachment. Used when sending or updating a message.
     * Note: This property is local only, it is not sent to the backend.
     */
    var skipEnrichUrl: Boolean = false,

    /** Contains moderation details of the message (used by moderation V1) **/
    val moderationDetails: ModerationDetailsEntity? = null,
    /** Contains moderation details of the message (used by moderation V2) **/
    val moderation: ModerationEntity? = null,
    /** When the message text was updated */
    val messageTextUpdatedAt: Date? = null,
    /** The ID of the poll **/
    val pollId: String?,
    /** The list of user IDs that have restricted visibility of the message **/
    val restrictedVisibility: List<String> = emptyList(),
    /** Info about the reminder for the message **/
    val reminder: ReminderInfoEntity? = null,
    /** The shared location of the message, if any */
    val sharedLocation: LocationEntity? = null,
    /** Limited data about the channel membership of the user who sent the message */
    val member: MemberInfoEntity? = null,

    /** Limited data about the channel membership of the mentioned users, keyed by user id */
    val mentionedChannelMembers: Map<String, MemberInfoEntity>? = null,
    /** Whether the message was deleted for the current user */
    val deletedForMe: Boolean = false,
    /** Whether the current user's request deleting the message is a hard delete */
    val hardDelete: Boolean = false,
    /** The marks other users put on the current user's message, keyed by mark type */
    val markGroups: Map<String, MarkGroupEntity> = emptyMap(),
    /** The marks the current user put on another user's message */
    val ownMarks: List<MessageMarkEntity> = emptyList(),
    /** The date the message is ordered by: the local one, or else the server one. */
    val sortAt: Date,
    /** Why the row is only local, or null for a row the server has. Not written yet. */
    val localState: String? = null,
    /** Whether the row was stored only as a quote, a pin or a single read, outside any page. Not written yet. */
    val isolated: Boolean = false,
    /** The store write that last changed the row. */
    val version: Long = 0,
)

internal const val MESSAGE_ENTITY_TABLE_NAME = "stream_chat_message"
