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

package io.getstream.chat.android.compose.ui.messages.list

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.state.mediagallerypreview.MediaGalleryPreviewResult
import io.getstream.chat.android.compose.ui.attachments.content.LocalCanTranscribeVoiceMessages
import io.getstream.chat.android.compose.ui.components.TypingIndicator
import io.getstream.chat.android.compose.ui.components.avatar.AvatarSize
import io.getstream.chat.android.compose.ui.components.avatar.UserAvatarStack
import io.getstream.chat.android.compose.ui.components.common.CountBadge
import io.getstream.chat.android.compose.ui.components.common.CountBadgeSize
import io.getstream.chat.android.compose.ui.components.messages.MessageBubble
import io.getstream.chat.android.compose.ui.theme.ChatPreviewTheme
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.MessageContainerParams
import io.getstream.chat.android.compose.ui.theme.MessageListDateSeparatorItemContentParams
import io.getstream.chat.android.compose.ui.theme.MessageListEmptyThreadPlaceholderItemContentParams
import io.getstream.chat.android.compose.ui.theme.MessageListModeratedItemContentParams
import io.getstream.chat.android.compose.ui.theme.MessageListStartOfTheChannelItemContentParams
import io.getstream.chat.android.compose.ui.theme.MessageListSystemItemContentParams
import io.getstream.chat.android.compose.ui.theme.MessageListThreadDateSeparatorItemContentParams
import io.getstream.chat.android.compose.ui.theme.MessageListTypingIndicatorItemContentParams
import io.getstream.chat.android.compose.ui.theme.MessageListUnreadSeparatorItemContentParams
import io.getstream.chat.android.compose.ui.theme.MessageStyling
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.Option
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.previewdata.PreviewUserData
import io.getstream.chat.android.ui.common.feature.messages.composer.mention.Mention
import io.getstream.chat.android.ui.common.state.messages.list.DateSeparatorItemState
import io.getstream.chat.android.ui.common.state.messages.list.EmptyThreadPlaceholderItemState
import io.getstream.chat.android.ui.common.state.messages.list.GiphyAction
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessageListItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessagePosition
import io.getstream.chat.android.ui.common.state.messages.list.ModeratedMessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.StartOfTheChannelItemState
import io.getstream.chat.android.ui.common.state.messages.list.SystemMessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.ThreadDateSeparatorItemState
import io.getstream.chat.android.ui.common.state.messages.list.TypingItemState
import io.getstream.chat.android.ui.common.state.messages.list.UnreadSeparatorItemState
import io.getstream.chat.android.ui.common.state.messages.poll.PollSelectionType

/**
 * Represents the message item container that allows us to customize each type of item in the MessageList.
 *
 * The content for different message item types is provided through [ChatTheme.componentFactory],
 * allowing for customization of date separators, thread separators, system messages, moderated messages,
 * regular messages, typing indicators, empty thread placeholders, unread separators, and start of channel items.
 *
 * @param messageListItemState The state of the message list item.
 * @param onLongItemClick Handler when the user long taps on an item.
 * @param onReactionsClick Handler when the user taps on message reactions.
 * @param onThreadClick Handler when the user taps on a thread within a message item.
 * @param onGiphyActionClick Handler when the user taps on Giphy message actions.
 * @param onCastVote Handler for casting a vote on an option.
 * @param onClosePoll Handler for closing a poll.
 * @param onPollUpdated Handler for updating a poll.
 * @param onQuotedMessageClick Handler for quoted message click action.
 * @param onUserAvatarClick Handler when users avatar is clicked.
 * @param onLinkClick Handler for clicking on a link in the message.
 * @param onMediaGalleryPreviewResult Handler when the user receives a result from the Media Gallery Preview.
 */
@Suppress("LongMethod")
@Composable
public fun LazyItemScope.MessageItem(
    messageListItemState: MessageListItemState,
    onLongItemClick: (Message) -> Unit = {},
    onReactionsClick: (Message) -> Unit = {},
    onThreadClick: (Message) -> Unit = {},
    onPollUpdated: (Message, Poll) -> Unit = { _, _ -> },
    onCastVote: (Message, Poll, Option) -> Unit = { _, _, _ -> },
    onRemoveVote: (Message, Poll, Vote) -> Unit = { _, _, _ -> },
    selectPoll: (Message, Poll, PollSelectionType) -> Unit = { _, _, _ -> },
    onAddAnswer: (message: Message, poll: Poll, answer: String) -> Unit = { _, _, _ -> },
    onClosePoll: (String) -> Unit = {},
    onAddPollOption: (poll: Poll, option: String) -> Unit = { _, _ -> },
    onGiphyActionClick: (GiphyAction) -> Unit = {},
    onQuotedMessageClick: (Message) -> Unit = {},
    onUserAvatarClick: ((User) -> Unit)? = null,
    onMentionClick: (Mention) -> Unit = {},
    onLinkClick: ((Message, String) -> Unit)? = null,
    onMediaGalleryPreviewResult: (MediaGalleryPreviewResult?) -> Unit = {},
    onUserMentionClick: (User) -> Unit = {},
    onReply: (Message) -> Unit = {},
) {
    with(ChatTheme.componentFactory) {
        when (messageListItemState) {
            is DateSeparatorItemState -> MessageListDateSeparatorItemContent(
                params = MessageListDateSeparatorItemContentParams(dateSeparatorItem = messageListItemState),
            )
            is ThreadDateSeparatorItemState -> MessageListThreadDateSeparatorItemContent(
                params = MessageListThreadDateSeparatorItemContentParams(
                    threadDateSeparatorItem = messageListItemState,
                ),
            )
            is SystemMessageItemState -> MessageListSystemItemContent(
                params = MessageListSystemItemContentParams(systemMessageItem = messageListItemState),
            )
            is ModeratedMessageItemState -> MessageListModeratedItemContent(
                params = MessageListModeratedItemContentParams(moderatedMessageItem = messageListItemState),
            )
            is MessageItemState -> {
                val selectedMessageSnapshot = LocalSelectedMessageSnapshot.current
                var layoutCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                val canTranscribe =
                    ChannelCapabilities.TRANSCRIBE_VOICE_MESSAGE in messageListItemState.ownCapabilities
                CompositionLocalProvider(LocalCanTranscribeVoiceMessages provides canTranscribe) {
                    MessageContainer(
                        params = MessageContainerParams(
                            messageItem = messageListItemState,
                            modifier = Modifier.onGloballyPositioned { layoutCoords = it },
                            onLongItemClick = { message ->
                                layoutCoords?.let { coords ->
                                    if (coords.isAttached) {
                                        val position = coords.positionInWindow()
                                        selectedMessageSnapshot.value = SelectedMessageSnapshot(
                                            bounds = Rect(
                                                left = position.x,
                                                top = position.y,
                                                right = position.x + coords.size.width,
                                                bottom = position.y + coords.size.height,
                                            ),
                                            groupPosition = messageListItemState.groupPosition,
                                            playedMarksEnabled = messageListItemState.playedMarksEnabled,
                                            channelMemberCount = messageListItemState.channelMemberCount,
                                        )
                                    }
                                }
                                onLongItemClick(message)
                            },
                            onReactionsClick = onReactionsClick,
                            onThreadClick = onThreadClick,
                            onPollUpdated = onPollUpdated,
                            onCastVote = onCastVote,
                            onRemoveVote = onRemoveVote,
                            selectPoll = selectPoll,
                            onClosePoll = onClosePoll,
                            onAddPollOption = onAddPollOption,
                            onGiphyActionClick = onGiphyActionClick,
                            onMediaGalleryPreviewResult = onMediaGalleryPreviewResult,
                            onQuotedMessageClick = onQuotedMessageClick,
                            onUserAvatarClick = onUserAvatarClick,
                            onMessageLinkClick = onLinkClick,
                            onUserMentionClick = onUserMentionClick,
                            onMentionClick = onMentionClick,
                            onAddAnswer = onAddAnswer,
                            onReply = onReply,
                        ),
                    )
                }
            }

            is TypingItemState -> MessageListTypingIndicatorItemContent(
                params = MessageListTypingIndicatorItemContentParams(typingItem = messageListItemState),
            )
            is EmptyThreadPlaceholderItemState -> MessageListEmptyThreadPlaceholderItemContent(
                params = MessageListEmptyThreadPlaceholderItemContentParams(
                    emptyThreadPlaceholderItem = messageListItemState,
                ),
            )
            is UnreadSeparatorItemState -> MessageListUnreadSeparatorItemContent(
                params = MessageListUnreadSeparatorItemContentParams(unreadSeparatorItem = messageListItemState),
            )
            is StartOfTheChannelItemState -> MessageListStartOfTheChannelItemContent(
                params = MessageListStartOfTheChannelItemContentParams(startOfTheChannelItem = messageListItemState),
            )
        }
    }
}

/**
 * Represents a date separator item that shows whenever messages are too far apart in time.
 *
 * @param dateSeparator The data used to show the separator text.
 */
@Composable
internal fun DefaultMessageDateSeparatorContent(dateSeparator: DateSeparatorItemState) {
    MessagesDateDivider(
        text = ChatTheme.dateFormatter.formatRelativeDate(dateSeparator.date),
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                testTag = "Stream_MessageDateSeparator"
                heading()
            }
            .padding(vertical = StreamTokens.spacingXs)
            .fillMaxWidth(),
    )
}

/**
 * Represents an unread separator item that shows whenever there are unread messages in the channel.
 *
 * @param unreadSeparatorItemState The data used to show the separator text.
 */
@Composable
internal fun DefaultMessageUnreadSeparatorContent(unreadSeparatorItemState: UnreadSeparatorItemState) {
    val unreadCount = unreadSeparatorItemState.unreadCount
    MessagesStripDivider(
        modifier = Modifier.semantics(mergeDescendants = true) {
            testTag = "Stream_UnreadMessagesBadge"
            heading()
        },
        text = pluralStringResource(
            R.plurals.stream_compose_message_list_unread_separator,
            unreadCount,
            unreadCount,
        ),
    )
}

/**
 * Represents a thread separator item that is displayed in thread mode to separate a parent message
 * from thread replies.
 *
 * @param threadSeparator The data used to show the separator text.
 */
@Composable
internal fun DefaultMessageThreadSeparatorContent(threadSeparator: ThreadDateSeparatorItemState) {
    val replyCount = threadSeparator.replyCount
    MessagesStripDivider(
        modifier = Modifier.semantics(mergeDescendants = true) {
            testTag = "Stream_RepliesCount"
        },
        text = pluralStringResource(
            R.plurals.stream_compose_message_list_thread_separator,
            replyCount,
            replyCount,
        ),
    )
}

/**
 * The default System message content.
 *
 * A system message is a message generated by a system event, such as updating the channel or muting a user.
 *
 * @param systemMessageState The system message item to show.
 */
@Composable
internal fun DefaultSystemMessageContent(systemMessageState: SystemMessageItemState) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = StreamTokens.spacingXs, horizontal = StreamTokens.spacing2xl),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .background(ChatTheme.colors.backgroundCoreSurfaceSubtle, SystemMessageShape)
                .border(1.dp, ChatTheme.colors.borderCoreSubtle, SystemMessageShape)
                .padding(vertical = StreamTokens.spacingXs, horizontal = StreamTokens.spacingSm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = systemMessageState.message.text,
                style = ChatTheme.typography.metadataDefault,
                color = ChatTheme.colors.chatTextSystem,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val SystemMessageShape = RoundedCornerShape(StreamTokens.radiusXl)

/**
 * The default Moderated message content.
 *
 * @param moderatedMessageItemState The moderated message item.
 */
@Composable
internal fun DefaultMessageModeratedContent(moderatedMessageItemState: ModeratedMessageItemState) {
    Text(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp, horizontal = 16.dp),
        text = moderatedMessageItemState.message.text
            .takeUnless { it.isBlank() }
            ?: stringResource(id = R.string.stream_compose_message_moderated),
        color = ChatTheme.colors.textSecondary,
        style = ChatTheme.typography.metadataEmphasis,
        textAlign = TextAlign.Center,
    )
}

/**
 * The default typing indicator content shown as a message bubble in the message list.
 *
 * @param state The typing item state containing the list of typing users.
 */
@Composable
internal fun DefaultMessageTypingIndicatorContent(state: TypingItemState) {
    val typingDescription = typingUsersDescription(state.typingUsers)
    Row(
        modifier = Modifier
            .padding(StreamTokens.spacingXs)
            .testTag("Stream_MessageListTypingIndicator")
            .semantics(mergeDescendants = true) {
                contentDescription = typingDescription
                liveRegion = LiveRegionMode.Polite
            },
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacingXs),
        verticalAlignment = Alignment.Bottom,
    ) {
        val overflowCount = state.typingUsers.size - MaxTypingUsersAvatars
        UserAvatarStack(
            overlap = StreamTokens.spacingXs,
            users = state.typingUsers.take(MaxTypingUsersAvatars),
            avatarSize = AvatarSize.Medium,
            trailingContent = if (overflowCount > 0) {
                { CountBadge(text = "+$overflowCount", size = CountBadgeSize.Medium) }
            } else {
                null
            },
        )

        val messageAlignment = ChatTheme.messageAlignmentProvider.provideMessageAlignment(state)
        MessageBubble(
            modifier = Modifier.padding(bottom = StreamTokens.spacing3xs),
            color = MessageStyling.backgroundColor(outgoing = false),
            shape = MessageStyling.shape(MessagePosition.BOTTOM, messageAlignment = messageAlignment),
            border = BorderStroke(1.dp, ChatTheme.colors.chatBorderIncoming),
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                    .padding(vertical = StreamTokens.spacingXs, horizontal = StreamTokens.spacingSm),
                contentAlignment = Alignment.Center,
            ) {
                TypingIndicator()
            }
        }
    }
}

@Composable
private fun typingUsersDescription(typingUsers: List<User>): String =
    when (typingUsers.size) {
        1 -> stringResource(
            R.string.stream_compose_channel_list_typing_one,
            typingUsers.first().name,
        )
        2 -> stringResource(
            R.string.stream_compose_channel_list_typing_two,
            typingUsers[0].name,
            typingUsers[1].name,
        )
        else -> pluralStringResource(
            R.plurals.stream_compose_channel_list_typing_many,
            typingUsers.size,
            typingUsers.size,
        )
    }

private const val MaxTypingUsersAvatars = 3

@Preview(showBackground = true)
@Composable
private fun TypingIndicatorContentPreview() {
    ChatPreviewTheme {
        TypingIndicatorContentMultipleUsers()
    }
}

@Composable
internal fun TypingIndicatorContentMultipleUsers() {
    DefaultMessageTypingIndicatorContent(
        state = TypingItemState(
            typingUsers = listOf(
                PreviewUserData.user1,
                PreviewUserData.user2,
                PreviewUserData.user3,
            ),
        ),
    )
}
