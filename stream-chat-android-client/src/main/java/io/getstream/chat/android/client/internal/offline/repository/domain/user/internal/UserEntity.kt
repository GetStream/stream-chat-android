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

package io.getstream.chat.android.client.internal.offline.repository.domain.user.internal

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import io.getstream.chat.android.client.internal.offline.repository.domain.push.internal.PushPreferenceEntity
import java.util.Date

/**
 * The UserEntity, id is a required field.
 *
 * You can convert a User object from the low level client to a UserEntity like this:
 * val userEntity = UserEntity(user)
 * and back:
 * userEntity.toUser()
 *
 * @param id The unique id of the user. This field if required.
 * @param originalId Used for storing the current user.
 * @param name User's name.
 * @param image User's image.
 * @param role Determines the set of user permissions.
 * @param createdAt Date/time of creation.
 * @param updatedAt Date/time of the last update.
 * @param lastActive Date of last activity.
 * @param invisible Determines if the user should share its online status. Can only be changed while connecting the
 * user. Null when the payload did not say.
 * @param banned Whether a user is banned or not. Null when the payload did not say.
 * @param mutes A list of users muted by the current user.
 * @param teams A list of teams of which the user is a member of.
 * @param teamsRole The roles of the user in the teams they are part of
 * @param extraData A map of custom fields for the user.
 * @param avgResponseTime Average response time of the user in milliseconds.
 * @param pushPreference User's push preference.
 * @param online Whether the user was online when the row was written.
 * @param language The user's preferred language.
 * @param devices The devices registered for push. Only the current user has them.
 * @param deactivatedAt Date/time of deactivation.
 * @param version The store write that last changed the row.
 */
@Entity(tableName = USER_ENTITY_TABLE_NAME)
internal data class UserEntity(
    @PrimaryKey val id: String,
    val originalId: String = "",
    @ColumnInfo(index = true)
    val name: String,
    val image: String,
    val role: String = "",
    val createdAt: Date? = null,
    val updatedAt: Date? = null,
    val lastActive: Date? = null,
    val invisible: Boolean? = null,
    val privacySettings: PrivacySettingsEntity?,
    val banned: Boolean? = null,
    val mutes: List<UserMuteEntity>,
    val teams: List<String> = emptyList(),
    val teamsRole: Map<String, String> = emptyMap(),
    val extraData: Map<String, Any> = emptyMap(),
    val avgResponseTime: Long? = null,
    val pushPreference: PushPreferenceEntity? = null,
    val online: Boolean = false,
    val language: String = "",
    val devices: List<UserDeviceEntity> = emptyList(),
    val deactivatedAt: Date? = null,
    val version: Long = 0,
)

internal const val USER_ENTITY_TABLE_NAME = "stream_chat_user"
