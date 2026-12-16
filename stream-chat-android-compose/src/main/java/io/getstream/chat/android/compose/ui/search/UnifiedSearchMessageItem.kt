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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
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
        val name = systemMessageChannel?.let { ChatTheme.channelNameFormatter.formatChannelName(it, currentUser) }
            ?: messageSender(message, currentUser)
        MessageItemText(
            modifier = Modifier.weight(1f),
            name = name,
            channelName = message.groupChannelName().takeIf { systemMessageChannel == null },
            text = remember(message.text, query) { highlightMatches(text = message.text, query = query) },
            date = message.createdAt ?: message.createdLocallyAt,
        )
    }
}

/**
 * The text of a message row: the [name] and the [date], the [channelName] when there is one, and the [text]. At large
 * text sizes, the channel moves to its own line and the text wraps. At the largest ones, the name also wraps and the
 * date moves to the last line.
 */
@Composable
private fun MessageItemText(
    name: String,
    channelName: String?,
    text: AnnotatedString,
    date: Date?,
    modifier: Modifier = Modifier,
) {
    val textSize = rememberTextSize()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        if (textSize == TextSize.Largest) {
            // The date moves to the last line, so the name has the whole width.
            MessageItemName(text = AnnotatedString(name), maxLines = 2)
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingXs),
            ) {
                MessageItemName(
                    modifier = Modifier.weight(1f),
                    // At large text sizes, the channel moves to its own line, so less is cut.
                    text = if (textSize == TextSize.Default) messageTitle(name, channelName) else AnnotatedString(name),
                    maxLines = 1,
                )
                Timestamp(date = date)
            }
        }
        if (textSize != TextSize.Default && channelName != null) {
            Text(
                text = channelName,
                style = ChatTheme.typography.bodyDefault,
                color = ChatTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = text,
            style = ChatTheme.typography.captionDefault,
            color = ChatTheme.colors.textSecondary,
            maxLines = if (textSize == TextSize.Default) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (textSize == TextSize.Largest) {
            Timestamp(date = date)
        }
    }
}

@Composable
private fun MessageItemName(text: AnnotatedString, maxLines: Int, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = text,
        style = ChatTheme.typography.headingSmall,
        color = ChatTheme.colors.textPrimary,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The sender of [message], or "You" when the current user sent it.
 */
@Composable
private fun messageSender(message: Message, currentUser: User?): String = if (message.user.id == currentUser?.id) {
    stringResource(R.string.stream_compose_channel_list_you)
} else {
    message.user.name.ifBlank { message.user.id }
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
private fun messageTitle(name: String, channelName: String?): AnnotatedString {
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

/**
 * How large the text of the device is, from its font scale, for the layouts that change at large sizes.
 */
internal enum class TextSize { Default, Large, Largest }

@Composable
internal fun rememberTextSize(): TextSize {
    val fontScale = LocalDensity.current.fontScale
    return when {
        fontScale >= LargestFontScale -> TextSize.Largest
        fontScale >= LargeFontScale -> TextSize.Large
        else -> TextSize.Default
    }
}

private const val DirectChannelMemberCount = 2
private const val CidSeparator = ':'

/** The font scale from which the message row moves the channel to its own line and wraps the text. */
private const val LargeFontScale = 1.3f

/**
 * The font scale from which the name of a message row wraps and its date moves to the last line, and "See all" of a
 * section header moves below the title.
 */
private const val LargestFontScale = 1.8f
