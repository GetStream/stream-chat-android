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

package io.getstream.chat.android.compose.ui.components.messages

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.getstream.chat.android.client.utils.message.isDeleted
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState

private const val DirectChannelMemberCount = 2
private const val MaxPlayedCount = 99

/**
 * The number of members who played the current user's message, or 0 when the footer shows no played mark: on another
 * user's message, on a deleted message, or in a channel whose type has no played marks.
 */
internal fun MessageItemState.playedMarkCount(): Int = when {
    !isMine || !playedMarksEnabled || message.isDeleted() -> 0
    else -> message.markGroups[MessageMark.TYPE_PLAYED]?.count ?: 0
}

/**
 * The count shown in the played mark: the count itself up to 99, and "99+" above.
 */
internal fun playedCountText(playedCount: Int): String =
    if (playedCount > MaxPlayedCount) "$MaxPlayedCount+" else playedCount.toString()

/**
 * Shows that other members played the current user's message: "Played" in a channel with two members, "Played by"
 * and the number of members otherwise, up to "99+".
 *
 * @param messageItem The message item to show the mark for.
 * @param modifier Modifier for styling.
 */
@Composable
internal fun MessagePlayedMark(
    messageItem: MessageItemState,
    modifier: Modifier = Modifier,
) {
    val playedCount = messageItem.playedMarkCount()
    val text = if (messageItem.channelMemberCount == DirectChannelMemberCount) {
        stringResource(R.string.stream_compose_message_list_footnote_played)
    } else {
        stringResource(R.string.stream_compose_message_list_footnote_played_by, playedCountText(playedCount))
    }
    Text(
        modifier = modifier.testTag("Stream_MessagePlayedMark"),
        text = text,
        style = ChatTheme.typography.metadataDefault,
        color = ChatTheme.colors.chatTextRead,
        maxLines = 1,
    )
}
