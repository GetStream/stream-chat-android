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

package io.getstream.chat.android.ui.common.state.messages

import io.getstream.chat.android.models.MemberData

/**
 * When the channel screen creates the channel it was opened for.
 */
public sealed interface ChannelCreation {

    /**
     * Opening the screen creates the channel if it doesn't exist.
     */
    public data object OnOpen : ChannelCreation

    /**
     * Opening the screen doesn't create the channel: the screen shows it empty until the first message is sent, and
     * sending the first message creates it. A channel that already exists opens as with [OnOpen].
     *
     * @param members The members the channel is created with. The current user is not added automatically.
     * @param extraData The data the channel is created with, such as its name and image.
     */
    public data class OnFirstMessage(
        val members: List<MemberData> = emptyList(),
        val extraData: Map<String, Any> = emptyMap(),
    ) : ChannelCreation
}
