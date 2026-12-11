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

@file:Suppress("TooManyFunctions")

package io.getstream.chat.android.compose.ui.channels.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.client.extensions.currentUserSoftUnread
import io.getstream.chat.android.client.extensions.currentUserUnreadCount
import io.getstream.chat.android.client.extensions.getCreatedAtOrNull
import io.getstream.chat.android.client.extensions.internal.NEVER
import io.getstream.chat.android.client.extensions.isPinned
import io.getstream.chat.android.client.utils.message.isDeleted
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.state.channels.list.ItemState
import io.getstream.chat.android.compose.ui.components.Timestamp
import io.getstream.chat.android.compose.ui.components.TypingIndicator
import io.getstream.chat.android.compose.ui.components.avatar.AvatarSize
import io.getstream.chat.android.compose.ui.theme.ChannelAvatarParams
import io.getstream.chat.android.compose.ui.theme.ChannelItemCenterContentParams
import io.getstream.chat.android.compose.ui.theme.ChannelItemDraftPreviewParams
import io.getstream.chat.android.compose.ui.theme.ChannelItemLeadingContentParams
import io.getstream.chat.android.compose.ui.theme.ChannelItemMessagePreviewParams
import io.getstream.chat.android.compose.ui.theme.ChannelItemReadStatusIndicatorParams
import io.getstream.chat.android.compose.ui.theme.ChannelItemSoftUnreadIndicatorParams
import io.getstream.chat.android.compose.ui.theme.ChannelItemTrailingContentParams
import io.getstream.chat.android.compose.ui.theme.ChannelItemUnreadCountIndicatorParams
import io.getstream.chat.android.compose.ui.theme.ChannelListConfig
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.LocalChatUiConfig
import io.getstream.chat.android.compose.ui.theme.MuteIndicatorPosition
import io.getstream.chat.android.compose.ui.theme.PinIndicatorPosition
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.compose.ui.util.applyIf
import io.getstream.chat.android.compose.ui.util.getLastMessage
import io.getstream.chat.android.compose.ui.util.getLastMessageIncludingDeleted
import io.getstream.chat.android.compose.ui.util.isOneToOne
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.previewdata.PreviewChannelData
import io.getstream.chat.android.previewdata.PreviewChannelUserRead
import io.getstream.chat.android.previewdata.PreviewMessageData
import io.getstream.chat.android.previewdata.PreviewUserData
import java.util.Date

/**
 * The basic channel item, that shows the channel in a list and exposes single and long click actions.
 *
 * @param channelItem The channel data to show.
 * @param currentUser The user that's currently logged in.
 * @param onChannelClick Handler for a single tap on an item.
 * @param onChannelLongClick Handler for a long tap on an item.
 * @param modifier Modifier for styling.
 * @param leadingContent Customizable composable function that represents the leading content of a channel item, usually
 * the avatar that holds an image of the channel or its members.
 * @param centerContent Customizable composable function that represents the center content of a channel item, usually
 * holding information about its name and the last message.
 * @param trailingContent Customizable composable function that represents the trailing content of the a channel item,
 * usually information about the last message and the number of unread messages.
 */
@Composable
public fun ChannelItem(
    channelItem: ItemState.ChannelItemState,
    currentUser: User?,
    onChannelClick: (Channel) -> Unit,
    onChannelLongClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable RowScope.(ItemState.ChannelItemState) -> Unit = {
        with(ChatTheme.componentFactory) {
            ChannelItemLeadingContent(
                params = ChannelItemLeadingContentParams(
                    channelItem = channelItem,
                    currentUser = currentUser,
                ),
            )
        }
    },
    centerContent: @Composable RowScope.(ItemState.ChannelItemState) -> Unit = {
        with(ChatTheme.componentFactory) {
            ChannelItemCenterContent(
                params = ChannelItemCenterContentParams(
                    channelItem = channelItem,
                    currentUser = currentUser,
                ),
            )
        }
    },
    trailingContent: @Composable RowScope.(ItemState.ChannelItemState) -> Unit = {
        with(ChatTheme.componentFactory) {
            ChannelItemTrailingContent(
                params = ChannelItemTrailingContentParams(
                    channelItem = channelItem,
                    currentUser = currentUser,
                ),
            )
        }
    },
) {
    val channel = channelItem.channel
    val openLabel = stringResource(R.string.stream_compose_channel_item_open)
    val optionsLabel = stringResource(R.string.stream_compose_channel_item_options)

    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val shape = RoundedCornerShape(StreamTokens.radiusLg)

    Column(
        modifier = modifier
            .testTag("Stream_ChannelItem")
            .fillMaxWidth()
            .wrapContentHeight()
            .applyIf(isFocused) { border(2.dp, ChatTheme.colors.borderUtilityFocused, shape) }
            .clip(shape)
            .applyIf(channelItem.isSelected) { background(ChatTheme.colors.backgroundUtilitySelected, shape) }
            .combinedClickable(
                onClick = { onChannelClick(channel) },
                onClickLabel = openLabel,
                onLongClick = { onChannelLongClick(channel) },
                onLongClickLabel = optionsLabel,
                indication = ripple(),
                interactionSource = interactionSource,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingContent(channelItem)

            centerContent(channelItem)

            trailingContent(channelItem)
        }
    }
}

/**
 * Represents the default leading content of [ChannelItem], that shows the channel avatar.
 *
 * @param channelItem The channel to show the avatar of.
 * @param currentUser The currently logged in user.
 */
@Composable
internal fun DefaultChannelItemLeadingContent(
    channelItem: ItemState.ChannelItemState,
    currentUser: User?,
) {
    ChatTheme.componentFactory.ChannelAvatar(
        params = ChannelAvatarParams(
            modifier = Modifier
                .padding(
                    start = StreamTokens.spacingMd,
                    end = StreamTokens.spacingMd,
                    top = StreamTokens.spacingMd,
                    bottom = StreamTokens.spacingMd,
                )
                .size(AvatarSize.ExtraLarge),
            channel = channelItem.channel,
            currentUser = currentUser,
        ),
    )
}

/**
 * Represents the center portion of [ChannelItem], that shows the channel display name
 * and the last message text preview.
 *
 * @param channelItemState The channel to show the info for.
 * @param currentUser The currently logged in user, used for data handling.
 */
@Composable
internal fun RowScope.DefaultChannelItemCenterContent(
    channelItemState: ItemState.ChannelItemState,
    currentUser: User?,
) {
    val channel = channelItemState.channel
    // Use raw last message (including deleted) for preview; fall back to filtered for non-deleted
    val rawLastMessage = channel.getLastMessageIncludingDeleted(currentUser)
    val isLastMessageDeleted = rawLastMessage?.isDeleted() == true
    val lastMessage = if (isLastMessageDeleted) rawLastMessage else channel.getLastMessage(currentUser)
    val unreadCount = channel.currentUserUnreadCount(currentUserId = currentUser?.id)
    val isSoftUnread = channel.currentUserSoftUnread(currentUserId = currentUser?.id)

    Column(
        modifier = Modifier
            .weight(1f)
            .padding(vertical = StreamTokens.spacing3xs),
        verticalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        TitleRow(
            channelItemState = channelItemState,
            currentUser = currentUser,
            lastMessage = lastMessage,
            unreadCount = unreadCount,
            isSoftUnread = isSoftUnread,
        )

        MessageRow(
            channelItemState = channelItemState,
            currentUser = currentUser,
            lastMessage = lastMessage,
            isLastMessageDeleted = isLastMessageDeleted,
        )
    }
}

@Composable
private fun TitleRow(
    channelItemState: ItemState.ChannelItemState,
    currentUser: User?,
    lastMessage: Message?,
    unreadCount: Int,
    isSoftUnread: Boolean,
) {
    val channel = channelItemState.channel
    val isMuted = channelItemState.isMuted || channelItemState.isUserMuted
    val isPinned = channel.isPinned()
    val mutePosition = ChatTheme.config.channelList.muteIndicatorPosition
    val pinPosition = ChatTheme.config.channelList.pinIndicatorPosition
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
        ) {
            Text(
                modifier = Modifier
                    .testTag("Stream_ChannelName")
                    .weight(1f, fill = false),
                text = ChatTheme.channelNameFormatter.formatChannelName(channel, currentUser),
                style = ChatTheme.typography.headingSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = ChatTheme.colors.textPrimary,
            )

            if (isMuted && mutePosition == MuteIndicatorPosition.InlineTitle) {
                MutedIcon()
            }
            if (isPinned && pinPosition == PinIndicatorPosition.InlineTitle) {
                PinnedIcon()
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingXs),
        ) {
            if (lastMessage != null) {
                Timestamp(
                    date = lastMessage.getCreatedAtOrNull(),
                    textStyle = ChatTheme.typography.captionDefault.copy(
                        color = ChatTheme.colors.textTertiary,
                    ),
                )
            }

            if (unreadCount > 0) {
                ChatTheme.componentFactory.ChannelItemUnreadCountIndicator(
                    params = ChannelItemUnreadCountIndicatorParams(
                        unreadCount = unreadCount,
                    ),
                )
            } else if (isSoftUnread) {
                ChatTheme.componentFactory.ChannelItemSoftUnreadIndicator(
                    params = ChannelItemSoftUnreadIndicatorParams(),
                )
            }
        }
    }
}

@Composable
private fun MessageRow(
    channelItemState: ItemState.ChannelItemState,
    currentUser: User?,
    lastMessage: Message?,
    isLastMessageDeleted: Boolean,
) {
    val channel = channelItemState.channel
    val isDirectMessaging = channel.isOneToOne(currentUser)
    val isLastMessageFromCurrentUser = lastMessage?.user?.id == currentUser?.id
    val mutePosition = ChatTheme.config.channelList.muteIndicatorPosition
    val pinPosition = ChatTheme.config.channelList.pinIndicatorPosition
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        if (channelItemState.typingUsers.isNotEmpty()) {
            UserTypingIndicator(channelItemState.typingUsers, isDirectMessaging)
        } else {
            if (isLastMessageFromCurrentUser && lastMessage != null && !isLastMessageDeleted) {
                ChatTheme.componentFactory.ChannelItemReadStatusIndicator(
                    params = ChannelItemReadStatusIndicatorParams(
                        channel = channel,
                        message = lastMessage,
                        currentUser = currentUser,
                    ),
                )
            }
            MessageContent(channelItemState, currentUser, lastMessage, isDirectMessaging)
        }

        if ((channelItemState.isMuted || channelItemState.isUserMuted) &&
            mutePosition == MuteIndicatorPosition.TrailingBottom
        ) {
            MutedIcon()
        }
        if (channel.isPinned() && pinPosition == PinIndicatorPosition.TrailingBottom) {
            PinnedIcon()
        }
    }
}

@Composable
private fun MutedIcon() {
    Icon(
        modifier = Modifier
            .testTag("Stream_ChannelMutedIcon")
            .size(16.dp),
        painter = painterResource(id = R.drawable.stream_design_ic_mute),
        contentDescription = stringResource(R.string.stream_compose_channel_item_muted),
        tint = ChatTheme.colors.textTertiary,
    )
}

@Composable
private fun PinnedIcon() {
    Icon(
        modifier = Modifier
            .testTag("Stream_ChannelPinnedIcon")
            .size(16.dp),
        painter = painterResource(id = R.drawable.stream_design_ic_pin),
        contentDescription = stringResource(R.string.stream_compose_channel_item_pinned),
        tint = ChatTheme.colors.textTertiary,
    )
}

@Composable
private fun RowScope.MessageContent(
    channelItemState: ItemState.ChannelItemState,
    currentUser: User?,
    lastMessage: Message?,
    isDirectMessaging: Boolean,
) {
    val draftMessage = channelItemState.draftMessage
    when {
        draftMessage != null -> ChatTheme.componentFactory.ChannelItemDraftPreview(
            params = ChannelItemDraftPreviewParams(
                draftMessage = draftMessage,
                modifier = Modifier.weight(1f),
            ),
        )

        lastMessage != null -> ChatTheme.componentFactory.ChannelItemMessagePreview(
            params = ChannelItemMessagePreviewParams(
                message = lastMessage,
                currentUser = currentUser,
                isDirectMessaging = isDirectMessaging,
                modifier = Modifier.weight(1f),
            ),
        )

        else -> Text(
            modifier = Modifier
                .testTag("Stream_MessagePreview")
                .weight(1f),
            text = stringResource(R.string.stream_compose_no_messages_yet),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = ChatTheme.typography.captionDefault,
            color = ChatTheme.colors.textSecondary,
        )
    }
}

/**
 * Shows the user typing indicator for the provided users.
 *
 * @param users The list of users currently typing.
 */
@Composable
private fun UserTypingIndicator(users: List<User>, isDirectMessaging: Boolean) {
    val resources = LocalResources.current
    val typingText = when {
        isDirectMessaging -> stringResource(R.string.stream_compose_channel_list_typing)
        users.size == 1 -> stringResource(R.string.stream_compose_channel_list_typing_one, users.first().name)
        users.size == 2 -> stringResource(
            R.string.stream_compose_channel_list_typing_two,
            users[0].name,
            users[1].name,
        )
        else -> resources.getQuantityString(
            R.plurals.stream_compose_channel_list_typing_many,
            users.size,
            users.size,
        )
    }
    Row(
        modifier = Modifier,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs), // 4dp (was 6dp)
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypingIndicator()
        Text(
            modifier = Modifier.testTag("Stream_ChannelListTypingIndicator"),
            text = typingText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = ChatTheme.typography.captionDefault,
            color = ChatTheme.colors.textSecondary,
        )
    }
}

/**
 * Represents the default trailing content for the channel item. By default it shows
 * the information about the last message for the channel item, such as its read state,
 * timestamp and how many unread messages the user has.
 *
 * @param channel The channel to show the info for.
 * @param currentUser The currently logged in user, used for data handling.
 */
@Composable
internal fun RowScope.DefaultChannelItemTrailingContent(
    channel: Channel,
    currentUser: User?,
) {
    // Timestamp, badge, and delivery status have moved to DefaultChannelItemCenterContent.
    // This slot remains for API compatibility and provides the trailing end padding.
    Spacer(modifier = Modifier.width(StreamTokens.spacingMd))
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemNoMessagesPreview() {
    ChatTheme {
        ChannelItemNoMessages()
    }
}

@Composable
internal fun ChannelItemNoMessages() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithImage,
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemMutedPreview() {
    ChatTheme {
        ChannelItemMuted()
    }
}

@Composable
internal fun ChannelItemMuted() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages,
        isMuted = true,
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemMutedTrailingBottomPreview() {
    ChatTheme {
        ChannelItemMutedTrailingBottom()
    }
}

@Composable
internal fun ChannelItemMutedTrailingBottom() {
    WithChannelListConfig(
        config = ChatTheme.config.channelList.copy(
            muteIndicatorPosition = MuteIndicatorPosition.TrailingBottom,
        ),
    ) {
        ChannelItem(
            currentUser = PreviewUserData.user1,
            channel = PreviewChannelData.channelWithMessages,
            isMuted = true,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemPinnedPreview() {
    ChatTheme {
        ChannelItemPinned()
    }
}

@Composable
internal fun ChannelItemPinned() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages,
        isPinned = true,
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemPinnedTrailingBottomPreview() {
    ChatTheme {
        ChannelItemPinnedTrailingBottom()
    }
}

@Composable
internal fun ChannelItemPinnedTrailingBottom() {
    WithChannelListConfig(
        config = ChatTheme.config.channelList.copy(
            pinIndicatorPosition = PinIndicatorPosition.TrailingBottom,
        ),
    ) {
        ChannelItem(
            currentUser = PreviewUserData.user1,
            channel = PreviewChannelData.channelWithMessages,
            isPinned = true,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemMutedPinnedPreview() {
    ChatTheme {
        ChannelItemMutedPinned()
    }
}

@Composable
internal fun ChannelItemMutedPinned() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages,
        isMuted = true,
        isPinned = true,
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemMutedPinnedTrailingBottomPreview() {
    ChatTheme {
        ChannelItemMutedPinnedTrailingBottom()
    }
}

@Composable
internal fun ChannelItemMutedPinnedTrailingBottom() {
    WithChannelListConfig(
        config = ChatTheme.config.channelList.copy(
            muteIndicatorPosition = MuteIndicatorPosition.TrailingBottom,
            pinIndicatorPosition = PinIndicatorPosition.TrailingBottom,
        ),
    ) {
        ChannelItem(
            currentUser = PreviewUserData.user1,
            channel = PreviewChannelData.channelWithMessages,
            isMuted = true,
            isPinned = true,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemMutedPinnedMixedPreview() {
    ChatTheme {
        ChannelItemMutedPinnedMixed()
    }
}

@Composable
internal fun ChannelItemMutedPinnedMixed() {
    WithChannelListConfig(
        config = ChatTheme.config.channelList.copy(
            pinIndicatorPosition = PinIndicatorPosition.TrailingBottom,
        ),
    ) {
        ChannelItem(
            currentUser = PreviewUserData.user1,
            channel = PreviewChannelData.channelWithMessages,
            isMuted = true,
            isPinned = true,
        )
    }
}

@Composable
private fun WithChannelListConfig(config: ChannelListConfig, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalChatUiConfig provides ChatTheme.config.copy(channelList = config),
        content = content,
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemUnreadMessagesPreview() {
    ChatTheme {
        ChannelItemUnreadMessages()
    }
}

@Composable
internal fun ChannelItemUnreadMessages() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages.copy(
            read = listOf(PreviewChannelUserRead.channelUserRead1),
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemSoftUnreadPreview() {
    ChatTheme {
        ChannelItemSoftUnread()
    }
}

@Composable
internal fun ChannelItemSoftUnread() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages.copy(
            read = listOf(PreviewChannelUserRead.channelUserRead1.copy(unreadMessages = 0, softUnread = true)),
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemLastMessagePendingStatusPreview() {
    ChatTheme {
        ChannelItemLastMessagePendingStatus()
    }
}

@Composable
internal fun ChannelItemLastMessagePendingStatus() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages.copy(
            messages = PreviewChannelData.channelWithMessages.messages.map { message ->
                message.copy(user = PreviewUserData.user1, syncStatus = SyncStatus.SYNC_NEEDED)
            },
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemLastMessageSentStatusPreview() {
    ChatTheme {
        ChannelItemLastMessageSentStatus()
    }
}

@Composable
internal fun ChannelItemLastMessageSentStatus() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages.copy(
            messages = PreviewChannelData.channelWithMessages.messages.map { message ->
                message.copy(user = PreviewUserData.user1)
            },
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemLastMessageDeliveredStatusPreview() {
    ChatTheme {
        ChannelItemLastMessageDeliveredStatus()
    }
}

@Composable
internal fun ChannelItemLastMessageDeliveredStatus() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages.copy(
            messages = PreviewChannelData.channelWithMessages.messages.map { message ->
                message.copy(user = PreviewUserData.user1)
            },
            read = listOf(
                PreviewChannelUserRead.channelUserRead2.copy(
                    lastRead = NEVER,
                    lastDeliveredAt = Date(),
                ),
            ),
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemLastMessageSeenStatusPreview() {
    ChatTheme {
        ChannelItemLastMessageSeenStatus()
    }
}

@Composable
internal fun ChannelItemLastMessageSeenStatus() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages.copy(
            messages = PreviewChannelData.channelWithMessages.messages.map { message ->
                message.copy(user = PreviewUserData.user1)
            },
            read = listOf(PreviewChannelUserRead.channelUserRead2),
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemDraftMessagePreview() {
    ChatTheme {
        ChannelItemDraftMessage()
    }
}

@Composable
internal fun ChannelItemDraftMessage() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages,
        draftMessage = DraftMessage(text = "message"),
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemDeletedLastMessagePreview() {
    ChatTheme {
        ChannelItemDeletedLastMessage()
    }
}

/**
 * The newest message is deleted while an older regular message exists,
 * so the preview shows the deleted placeholder.
 */
@Composable
internal fun ChannelItemDeletedLastMessage() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages.copy(
            messages = listOf(
                PreviewMessageData.message1,
                PreviewMessageData.message2.copy(deletedAt = Date()),
            ),
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemOnlyDeletedMessagePreview() {
    ChatTheme {
        ChannelItemOnlyDeletedMessage()
    }
}

/**
 * The only message in the channel is deleted, so the preview shows the deleted placeholder.
 */
@Composable
internal fun ChannelItemOnlyDeletedMessage() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages.copy(
            messages = listOf(
                PreviewMessageData.message1.copy(deletedAt = Date()),
            ),
        ),
    )
}

@Composable
private fun ChannelItem(
    currentUser: User?,
    channel: Channel,
    isMuted: Boolean = false,
    isPinned: Boolean = false,
    draftMessage: DraftMessage? = null,
    isSelected: Boolean = false,
) {
    val effectiveChannel = if (isPinned) {
        channel.copy(
            membership = Member(
                user = currentUser ?: PreviewUserData.user1,
                pinnedAt = Date(),
            ),
        )
    } else {
        channel
    }
    ChannelItem(
        channelItem = ItemState.ChannelItemState(
            channel = effectiveChannel,
            isMuted = isMuted,
            draftMessage = draftMessage,
            isSelected = isSelected,
        ),
        currentUser = currentUser,
        onChannelClick = {},
        onChannelLongClick = {},
    )
}

@Preview(showBackground = true)
@Composable
private fun ChannelItemSelectedPreview() {
    ChatTheme {
        ChannelItemSelected()
    }
}

@Composable
internal fun ChannelItemSelected() {
    ChannelItem(
        currentUser = PreviewUserData.user1,
        channel = PreviewChannelData.channelWithMessages,
        isSelected = true,
    )
}
