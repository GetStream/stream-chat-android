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

/**
 * A [Channel] object that contains less information.
 * Used only internally.
 *
 * @param cid The channel id in the format messaging:123.
 * @param id Channel's unique ID.
 * @param type Type of the channel.
 * @param memberCount Number of members in the channel.
 * @param name Channel's name.
 * @param image Channel's image.
 * @param members Some members of the channel, up to 4, the oldest first. Only two places fill them: the summary of a
 * scheduled message, and the channel of a message found by `ChatClient.searchAll` with `messagesIncludeMembers`. A
 * scheduled message summary read from the device after a restart keeps only the ID, the name and the image of their
 * users.
 */
@Immutable
public data class ChannelInfo(
    val cid: String? = null,
    val id: String? = null,
    val type: String? = null,
    val memberCount: Int = 0,
    val name: String? = null,
    val image: String? = null,
    val members: List<Member> = emptyList(),
)
