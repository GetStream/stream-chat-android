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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import io.getstream.chat.android.client.extensions.getCreatedAtOrNull
import io.getstream.chat.android.client.utils.message.isDeleted
import io.getstream.chat.android.client.utils.message.isThreadStart
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.state.DateFormatType
import io.getstream.chat.android.compose.ui.components.Timestamp
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.MessageFooterPlayedMarkParams
import io.getstream.chat.android.compose.ui.theme.MessageFooterStatusIndicatorParams
import io.getstream.chat.android.compose.ui.theme.MessageStyling
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import io.getstream.chat.android.ui.common.utils.extensions.shouldShowMessageStatusIndicator

/**
 * Default message footer, which contains either [MessageThreadFooter] or the default footer, which
 * holds the sender name and the timestamp.
 *
 * Once other members played the current user's message, the footer starts with a played mark. On an earlier message
 * of a group, which shows no timestamp, the played mark shows on its own.
 *
 * @param messageItem Message to show.
 */
@Composable
@Suppress("LongMethod")
public fun MessageFooter(
    messageItem: MessageItemState,
) {
    val message = messageItem.message
    val alignment = ChatTheme.messageAlignmentProvider.provideMessageAlignment(messageItem)

    Column(horizontalAlignment = alignment.contentAlignment) {
        if (message.isThreadStart() && !messageItem.isInThread) {
            val threadFooterText = when (message.replyCount) {
                0 -> stringResource(R.string.stream_compose_thread_reply)
                else -> pluralStringResource(
                    R.plurals.stream_compose_message_list_thread_footnote,
                    message.replyCount,
                    message.replyCount,
                )
            }
            val threadFooterTextColor = if (messageItem.isPreviewMode) {
                ChatTheme.colors.textOnAccent
            } else {
                ChatTheme.colors.chatTextLink
            }
            MessageThreadFooter(
                participants = message.threadParticipants,
                messageAlignment = alignment,
                text = threadFooterText,
                textColor = threadFooterTextColor,
            )
        }

        val showEditLabel = message.messageTextUpdatedAt != null && !message.isDeleted()
        val showPlayedMark = messageItem.playedMarkCount() > 0
        val timestampStyle = MessageStyling.timestampStyle()

        if (messageItem.showMessageFooter) {
            Row(
                modifier = Modifier.padding(top = StreamTokens.spacingXs, bottom = StreamTokens.spacing2xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showPlayedMark) {
                    PlayedMark(messageItem = messageItem)
                    MessageFooterSeparator(style = timestampStyle)
                }
                if (!messageItem.isMine) {
                    Text(
                        modifier = Modifier
                            .testTag("Stream_MessageAuthorName")
                            .padding(end = StreamTokens.spacingXs)
                            .weight(1f, fill = false),
                        text = message.user.name,
                        style = ChatTheme.typography.metadataEmphasis,
                        color = ChatTheme.colors.chatTextUsername,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                    )
                } else {
                    if (showEditLabel) {
                        EditedLabel(
                            modifier = Modifier.padding(end = StreamTokens.spacingXs),
                            style = timestampStyle,
                        )
                    }
                    if (message.shouldShowMessageStatusIndicator()) {
                        ChatTheme.componentFactory.MessageFooterStatusIndicator(
                            params = MessageFooterStatusIndicatorParams(
                                modifier = Modifier.padding(end = StreamTokens.spacing2xs),
                                messageItem = messageItem,
                            ),
                        )
                    }
                }

                val date = message.getCreatedAtOrNull()
                if (date != null) {
                    Timestamp(
                        date = date,
                        formatType = DateFormatType.TIME,
                        textStyle = timestampStyle,
                    )
                }
                if (showEditLabel && !messageItem.isMine) {
                    EditedLabel(
                        modifier = Modifier.padding(start = StreamTokens.spacingXs),
                        style = timestampStyle,
                    )
                }
            }
        } else if (showPlayedMark || showEditLabel) {
            Row(
                modifier = Modifier.padding(top = StreamTokens.spacingXs, bottom = StreamTokens.spacing2xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showPlayedMark) {
                    PlayedMark(messageItem = messageItem)
                }
                if (showPlayedMark && showEditLabel) {
                    MessageFooterSeparator(style = timestampStyle)
                }
                if (showEditLabel) {
                    EditedLabel(modifier = Modifier, style = timestampStyle)
                }
            }
        }
    }
}

@Composable
private fun EditedLabel(modifier: Modifier, style: TextStyle) {
    Text(
        modifier = modifier.testTag("Stream_MessageEditedLabel"),
        text = LocalContext.current.getString(R.string.stream_compose_message_list_footnote_edited),
        style = style,
    )
}

@Composable
private fun PlayedMark(messageItem: MessageItemState) {
    ChatTheme.componentFactory.MessageFooterPlayedMark(
        params = MessageFooterPlayedMarkParams(messageItem = messageItem),
    )
}

@Composable
private fun MessageFooterSeparator(style: TextStyle) {
    Text(
        modifier = Modifier
            .padding(horizontal = StreamTokens.spacingXs)
            .clearAndSetSemantics {},
        text = "·",
        style = style,
    )
}
