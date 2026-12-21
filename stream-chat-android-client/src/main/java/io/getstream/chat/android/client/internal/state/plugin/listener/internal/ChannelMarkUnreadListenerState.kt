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

package io.getstream.chat.android.client.internal.state.plugin.listener.internal

import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.internal.state.plugin.state.channel.internal.allowsMarkRead
import io.getstream.chat.android.client.plugin.listeners.ChannelMarkUnreadListener
import io.getstream.result.Error
import io.getstream.result.Result

/**
 * [ChannelMarkUnreadListener] implementation for
 * [io.getstream.chat.android.client.internal.state.plugin.internal.StatePlugin].
 *
 * Skips the request when the loaded channel says the user has no read state there.
 */
internal class ChannelMarkUnreadListenerState(private val stateRegistry: StateRegistry) : ChannelMarkUnreadListener {

    override suspend fun onChannelMarkUnreadPrecondition(channelType: String, channelId: String): Result<Unit> {
        // A channel this process hasn't loaded has no capabilities to check, so the server decides.
        val capabilities = stateRegistry.activeChannel(channelType, channelId)?.channelData?.value?.ownCapabilities
        return if (capabilities == null || capabilities.allowsMarkRead()) {
            Result.Success(Unit)
        } else {
            Result.Failure(Error.GenericError("Can not mark channel as unread with channel id: $channelId"))
        }
    }
}
