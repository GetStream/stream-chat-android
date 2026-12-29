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

package io.getstream.chat.android.compose.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import io.getstream.chat.android.client.utils.message.isSystem
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.components.Timestamp
import io.getstream.chat.android.compose.ui.components.avatar.AvatarSize
import io.getstream.chat.android.compose.ui.theme.ChannelAvatarParams
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.compose.ui.theme.UserAvatarParams
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelInfo
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import java.util.Date

/**
 * The default row of a message found by the unified search. A system message, such as "Ann joined the channel", shows
 * the avatar and the name of its channel instead of its sender, as the channel list does. When the channel has neither
 * a name nor members to name it by, it shows the sender.
 *
 * @param message The message.
 * @param query The text the message was found for.
 * @param currentUser The currently logged in user.
 * @param onClick Called when the message is clicked.
 */
@Composable
internal fun DefaultUnifiedSearchMessageItem(
    message: Message,
    query: String,
    currentUser: User?,
    onClick: (Message) -> Unit,
) {
    Row(
        modifier = Modifier
            .testTag("Stream_UnifiedSearchMessageItem")
            .fillMaxWidth()
            .clickable { onClick(message) }
            .padding(StreamTokens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingMd),
    ) {
        val systemMessageChannel = remember(message) { message.systemMessageChannel() }
        if (systemMessageChannel != null) {
            ChatTheme.componentFactory.ChannelAvatar(
                params = ChannelAvatarParams(
                    channel = systemMessageChannel,
                    currentUser = currentUser,
                    modifier = Modifier.size(AvatarSize.ExtraLarge),
                ),
            )
        } else {
            ChatTheme.componentFactory.UserAvatar(
                params = UserAvatarParams(user = message.user, modifier = Modifier.size(AvatarSize.ExtraLarge)),
            )
        }
        // A system message shows its channel as its name, and no channel after it.
        val name = if (systemMessageChannel != null) {
            rememberHighlightedMatches(
                text = ChatTheme.channelNameFormatter.formatChannelName(systemMessageChannel, currentUser),
                query = query,
            )
        } else {
            messageSender(message, currentUser, query)
        }
        MessageItemText(
            modifier = Modifier.weight(1f),
            name = name,
            channelName = message.groupChannelName()
                ?.takeIf { systemMessageChannel == null }
                ?.let { rememberHighlightedMatches(text = it, query = query) },
            text = rememberHighlightedMatches(
                text = message.text,
                query = query,
                fontWeight = FontWeight.SemiBold,
                matchedTerms = message.matchedTerms,
            ),
            date = message.createdAt ?: message.createdLocallyAt,
        )
    }
}

/**
 * The text of a message row: the [name] followed by the [channelName] when there is one, the [date], and the [text].
 */
@Composable
private fun MessageItemText(
    name: AnnotatedString,
    channelName: AnnotatedString?,
    text: AnnotatedString,
    date: Date?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingXs),
        ) {
            HighlightedText(
                modifier = Modifier.weight(1f),
                text = messageTitle(name, channelName),
                style = ChatTheme.typography.headingSmall,
                color = ChatTheme.colors.textPrimary,
            )
            Timestamp(date = date)
        }
        HighlightedText(
            text = text,
            style = ChatTheme.typography.captionDefault,
            color = ChatTheme.colors.textSecondary,
        )
    }
}

/**
 * The sender of [message] with the matches of [query] highlighted, or "You" when the current user sent it. "You" is not
 * the name of the sender, so it is never highlighted.
 */
@Composable
private fun messageSender(message: Message, currentUser: User?, query: String): AnnotatedString =
    if (message.user.id == currentUser?.id) {
        AnnotatedString(stringResource(R.string.stream_compose_channel_list_you))
    } else {
        rememberHighlightedMatches(text = message.user.name.ifBlank { message.user.id }, query = query)
    }

/**
 * The name of the channel of this message when it is a group channel: one with a name and more than two members. Null
 * for a direct conversation.
 */
private fun Message.groupChannelName(): String? = channelInfo
    ?.takeIf { it.memberCount > DirectChannelMemberCount }
    ?.name
    ?.takeIf(String::isNotBlank)

/**
 * [name], followed by [channelName] when there is one.
 */
@Composable
private fun messageTitle(name: AnnotatedString, channelName: AnnotatedString?): AnnotatedString {
    val channelColor = ChatTheme.colors.textSecondary
    val channelStyle = ChatTheme.typography.bodyDefault
    return buildAnnotatedString {
        append(name)
        if (channelName != null) {
            withStyle(channelStyle.toSpanStyle().copy(color = channelColor)) {
                append(" · ")
                append(channelName)
            }
        }
    }
}

/**
 * The channel of this system message, built from its [Message.channelInfo], or null when this is not a system message
 * or its channel has neither a name nor members to name it by.
 */
private fun Message.systemMessageChannel(): Channel? {
    val info = channelInfo?.takeIf { isSystem() } ?: return null
    if (info.name.isNullOrBlank() && info.members.isEmpty()) return null
    return info.toChannel()
}

private fun ChannelInfo.toChannel(): Channel {
    val cidParts = cid.orEmpty().split(CidSeparator, limit = 2)
    return Channel(
        id = id ?: cidParts.getOrNull(1).orEmpty(),
        type = type ?: cidParts.getOrNull(0).orEmpty(),
        name = name.orEmpty(),
        image = image.orEmpty(),
        memberCount = memberCount,
        members = members,
    )
}

private const val DirectChannelMemberCount = 2
private const val CidSeparator = ':'
