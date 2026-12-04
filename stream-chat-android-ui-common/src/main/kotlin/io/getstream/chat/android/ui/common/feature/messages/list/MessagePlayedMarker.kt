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

package io.getstream.chat.android.ui.common.feature.messages.list

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.state.state
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.extensions.cidToTypeAndId
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.log.taggedLogger
import java.util.Collections

/**
 * Marks another user's message as played by the current user, once its audio or video started playing.
 *
 * Sends nothing for the current user's own message, a message the current user already marked (in its own marks, or
 * through this marker), or a message with a request still in flight. When the channel's state is loaded, it also sends
 * nothing for a channel whose type does not list [MessageMark.TYPE_PLAYED] in its mark types, or a channel without the
 * [ChannelCapabilities.SEND_MESSAGE_MARK] capability. When it is not loaded, for example after process death, the
 * request is sent and the server applies those rules. A failed request is not retried: the next play sends it again.
 */
@InternalStreamChatApi
public class MessagePlayedMarker internal constructor(
    private val chatClient: ChatClient,
    private val getChannelState: (channelType: String, channelId: String) -> ChannelState?,
) {

    public constructor(chatClient: ChatClient) : this(
        chatClient = chatClient,
        getChannelState = { channelType, channelId -> chatClient.state.activeChannel(channelType, channelId) },
    )

    private val logger by taggedLogger("Chat:MessagePlayedMarker")

    private val inFlightMessageIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /**
     * The messages this marker marked. A screen can hold a copy of the message that never receives the new own mark,
     * so this keeps a later play from sending the same mark again.
     */
    private val markedMessageIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /**
     * Marks [message] as played, unless one of the rules above skips it.
     *
     * @param message The message whose audio or video started playing.
     * @param onMarked Called once the message is known to be marked: when the request succeeds, or right away when
     * the current user already marked it. Not called when the request fails or another rule skips the message.
     */
    public fun markPlayed(message: Message, onMarked: () -> Unit = {}) {
        val currentUserId = chatClient.getCurrentUser()?.id ?: return
        if (message.user.id == currentUserId) return
        if (message.ownMarks.any { it.type == MessageMark.TYPE_PLAYED } || message.id in markedMessageIds) {
            onMarked()
            return
        }
        val (channelType, channelId) = runCatching { message.cid.cidToTypeAndId() }.getOrElse {
            logger.w { "[markPlayed] rejected (malformed cid): ${message.cid}" }
            return
        }
        // The state registry is not available while the client is not initialized, for example during a logout.
        val channelState = runCatching { getChannelState(channelType, channelId) }.getOrElse {
            logger.w { "[markPlayed] rejected (no state registry): ${it.message}" }
            return
        }
        if (channelState == null) {
            logger.d { "[markPlayed] no channel state, the server applies the rules: ${message.cid}" }
        } else {
            if (MessageMark.TYPE_PLAYED !in channelState.channelConfig.value.markTypes) return
            if (ChannelCapabilities.SEND_MESSAGE_MARK !in channelState.channelData.value.ownCapabilities) return
        }
        if (!inFlightMessageIds.add(message.id)) return

        logger.d { "[markPlayed] messageId: ${message.id}" }
        chatClient.sendMessageMark(message.id, MessageMark.TYPE_PLAYED).enqueue { result ->
            result.onSuccess { markedMessageIds.add(message.id) }
            result.onError { logger.w { "[markPlayed] failed: ${it.message}" } }
            inFlightMessageIds.remove(message.id)
            if (result.isSuccess) onMarked()
        }
    }
}
