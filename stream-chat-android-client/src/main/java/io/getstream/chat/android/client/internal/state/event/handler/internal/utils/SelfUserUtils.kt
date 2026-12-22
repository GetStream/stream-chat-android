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

package io.getstream.chat.android.client.internal.state.event.handler.internal.utils

import io.getstream.chat.android.client.internal.state.event.handler.internal.model.SelfUser
import io.getstream.chat.android.client.internal.state.event.handler.internal.model.SelfUserFull
import io.getstream.chat.android.client.internal.state.event.handler.internal.model.SelfUserPart
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.utils.mergePartially
import io.getstream.chat.android.models.User

/**
 * Updates [MutableGlobalState] with [SelfUser] instance.
 */
internal fun MutableGlobalState.updateCurrentUser(currentUser: User?, receivedUser: SelfUser) {
    val me = when (receivedUser) {
        is SelfUserFull -> receivedUser.me
        is SelfUserPart -> currentUser?.mergePartially(receivedUser.me) ?: receivedUser.me
    }

    updateCurrentUserState { state ->
        state.copy(
            totalUnreadCount = me.totalUnreadCount,
            unreadChannels = me.unreadChannels,
            unreadThreads = me.unreadThreads,
            mutes = me.mutes,
            channelMutes = me.channelMutes,
            blockedUserIds = me.blockedUserIds,
            banned = me.isBanned,
            pushPreference = me.pushPreference,
        )
    }
}
