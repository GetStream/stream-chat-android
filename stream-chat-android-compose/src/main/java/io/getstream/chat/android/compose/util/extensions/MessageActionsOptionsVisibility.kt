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

package io.getstream.chat.android.compose.util.extensions

import io.getstream.chat.android.compose.ui.components.messageoptions.MessageActionsOptionsVisibility
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.common.utils.canBlockUser
import io.getstream.chat.android.ui.common.utils.canCopyMessage
import io.getstream.chat.android.ui.common.utils.canDeleteMessage
import io.getstream.chat.android.ui.common.utils.canEditMessage
import io.getstream.chat.android.ui.common.utils.canFlagMessage
import io.getstream.chat.android.ui.common.utils.canMarkAsUnread
import io.getstream.chat.android.ui.common.utils.canMuteUser
import io.getstream.chat.android.ui.common.utils.canPinMessage
import io.getstream.chat.android.ui.common.utils.canReplyToMessage
import io.getstream.chat.android.ui.common.utils.canRetryMessage
import io.getstream.chat.android.ui.common.utils.canThreadReplyToMessage
import io.getstream.chat.android.ui.common.utils.isMessageDeleteWindowExpired
import io.getstream.chat.android.ui.common.utils.isMessageEditWindowExpired

internal fun MessageActionsOptionsVisibility.canReplyToMessage(
    message: Message,
    ownCapabilities: Set<String>,
): Boolean = canReplyToMessage(
    replyEnabled = isReplyVisible,
    message = message,
    ownCapabilities = ownCapabilities,
)

internal fun MessageActionsOptionsVisibility.canThreadReplyToMessage(
    isInThread: Boolean,
    message: Message,
    ownCapabilities: Set<String>,
): Boolean = canThreadReplyToMessage(
    threadsEnabled = isThreadReplyVisible,
    isInThread = isInThread,
    message = message,
    ownCapabilities = ownCapabilities,
)

internal fun MessageActionsOptionsVisibility.canCopyMessage(
    message: Message,
): Boolean = canCopyMessage(
    copyTextEnabled = isCopyTextVisible,
    message = message,
)

internal fun MessageActionsOptionsVisibility.canEditMessage(
    currentUser: User?,
    message: Message,
    ownCapabilities: Set<String>,
    config: Config,
): Boolean = canEditMessage(
    editMessageEnabled = isEditMessageVisible,
    currentUser = currentUser,
    message = message,
    ownCapabilities = ownCapabilities,
) && (isEditMessageVisibleAfterWindow || !isMessageEditWindowExpired(currentUser, message, ownCapabilities, config))

internal fun MessageActionsOptionsVisibility.canDeleteMessage(
    currentUser: User?,
    message: Message,
    ownCapabilities: Set<String>,
    config: Config,
): Boolean = canDeleteMessage(
    deleteMessageEnabled = isDeleteMessageVisible,
    currentUser = currentUser,
    message = message,
    ownCapabilities = ownCapabilities,
) && (isDeleteMessageVisibleAfterWindow || !isMessageDeleteWindowExpired(currentUser, message, ownCapabilities, config))

internal fun MessageActionsOptionsVisibility.canFlagMessage(
    currentUser: User?,
    message: Message,
    ownCapabilities: Set<String>,
): Boolean = canFlagMessage(
    flagEnabled = isFlagMessageVisible,
    currentUser = currentUser,
    message = message,
    ownCapabilities = ownCapabilities,
)

internal fun MessageActionsOptionsVisibility.canPinMessage(
    message: Message,
    ownCapabilities: Set<String>,
): Boolean = canPinMessage(
    pinMessageEnabled = isPinMessageVisible,
    message = message,
    ownCapabilities = ownCapabilities,
)

internal fun MessageActionsOptionsVisibility.canMuteUser(
    currentUser: User?,
    message: Message,
    channel: Channel,
): Boolean = canMuteUser(
    muteUserEnabled = isMuteUserVisible,
    currentUser = currentUser,
    message = message,
    channel = channel,
)

internal fun MessageActionsOptionsVisibility.canBlockUser(
    currentUser: User?,
    message: Message,
): Boolean = canBlockUser(
    blockUserEnabled = isBlockUserVisible,
    currentUser = currentUser,
    message = message,
)

internal fun MessageActionsOptionsVisibility.canMarkAsUnread(
    isInThread: Boolean,
    currentUser: User?,
    message: Message,
    ownCapabilities: Set<String>,
): Boolean = canMarkAsUnread(
    markAsUnreadEnabled = isMarkAsUnreadVisible,
    currentUser = currentUser,
    message = message,
    ownCapabilities = ownCapabilities,
    isInThread = isInThread,
)

internal fun MessageActionsOptionsVisibility.canRetryMessage(
    currentUser: User?,
    message: Message,
): Boolean = canRetryMessage(
    retryMessageEnabled = isRetryMessageVisible,
    currentUser = currentUser,
    message = message,
)
