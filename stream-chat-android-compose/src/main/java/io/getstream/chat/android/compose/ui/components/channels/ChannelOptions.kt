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

package io.getstream.chat.android.compose.ui.components.channels

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.getstream.chat.android.client.extensions.currentUserSoftUnread
import io.getstream.chat.android.client.extensions.currentUserUnreadCount
import io.getstream.chat.android.client.extensions.isArchive
import io.getstream.chat.android.client.extensions.isPinned
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.theme.ChannelOptionsItemParams
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.compose.ui.util.dmCounterpartId
import io.getstream.chat.android.compose.ui.util.isDistinct
import io.getstream.chat.android.compose.viewmodel.channels.ChannelListViewModel
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.User
import io.getstream.chat.android.previewdata.PreviewChannelData
import io.getstream.chat.android.ui.common.state.channels.actions.ArchiveChannel
import io.getstream.chat.android.ui.common.state.channels.actions.BlockUser
import io.getstream.chat.android.ui.common.state.channels.actions.ChannelAction
import io.getstream.chat.android.ui.common.state.channels.actions.ConfirmationPopup
import io.getstream.chat.android.ui.common.state.channels.actions.DeleteConversation
import io.getstream.chat.android.ui.common.state.channels.actions.LeaveGroup
import io.getstream.chat.android.ui.common.state.channels.actions.MarkChannelRead
import io.getstream.chat.android.ui.common.state.channels.actions.MarkChannelUnread
import io.getstream.chat.android.ui.common.state.channels.actions.MuteChannel
import io.getstream.chat.android.ui.common.state.channels.actions.MuteUser
import io.getstream.chat.android.ui.common.state.channels.actions.PinChannel
import io.getstream.chat.android.ui.common.state.channels.actions.UnarchiveChannel
import io.getstream.chat.android.ui.common.state.channels.actions.UnblockUser
import io.getstream.chat.android.ui.common.state.channels.actions.UnmuteUser
import io.getstream.chat.android.ui.common.state.channels.actions.UnpinChannel
import io.getstream.chat.android.ui.common.state.channels.actions.ViewInfo

/**
 * This is the default bottom drawer UI that shows up when the user long taps on a channel item.
 *
 * It sets up different actions that we provide, based on user permissions.
 *
 * @param actions The list of channel actions to show in the UI.
 * @param onChannelOptionConfirm Handler for when the user selects a channel action.
 * Routes through confirmation dialogs for destructive actions before executing.
 * @param modifier Modifier for styling.
 */
@Composable
public fun ChannelOptions(
    actions: List<ChannelAction>,
    onChannelOptionConfirm: (ChannelAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        contentPadding = PaddingValues(bottom = StreamTokens.spacingXs),
    ) {
        items(actions) { action ->
            with(ChatTheme.componentFactory) {
                ChannelOptionsItem(
                    ChannelOptionsItemParams(
                        action = action,
                        onClick = { onChannelOptionConfirm(action) },
                    ),
                )
            }
        }
    }
}

/**
 * Builds the default list of channel actions, based on the current user permissions and channel state.
 * Each action is self-describing and carries its icon, label, and execution handler.
 *
 * Actions vary by channel type:
 * - **DM:** View Info, Pin/Unpin Chat, Mark as Unread/Read, Mute/Unmute User, Block/Unblock User,
 * Archive/Unarchive Chat, Delete Chat
 * - **Group (owner):** View Info, Pin/Unpin Chat, Mark as Unread/Read, Archive/Unarchive Chat, Leave Group,
 * Delete Group
 * - **Group (member):** View Info, Pin/Unpin Chat, Mark as Unread/Read, Archive/Unarchive Chat, Leave Group
 *
 * Pin, Mark as Unread/Read and Archive actions are opt-in via [ChannelOptionsVisibility.isPinChannelVisible],
 * [ChannelOptionsVisibility.isMarkUnreadChannelVisible] and [ChannelOptionsVisibility.isArchiveChannelVisible]
 * respectively. Mark as Unread/Read also needs the [ChannelCapabilities.READ_EVENTS] capability and a current user.
 *
 * @param selectedChannel The currently selected channel.
 * @param ownCapabilities Set of capabilities the user is given for the current channel.
 * @param viewModel The [ChannelListViewModel] to bind action handlers to.
 * @param onViewInfoAction Handler invoked when the user selects the "View Info" action.
 * @return The list of channel actions to display.
 */
@Composable
public fun buildDefaultChannelActions(
    selectedChannel: Channel,
    ownCapabilities: Set<String>,
    viewModel: ChannelListViewModel,
    onViewInfoAction: (Channel) -> Unit,
): List<ChannelAction> {
    val optionVisibility = ChatTheme.config.channelList.optionsVisibility
    val currentUser by viewModel.user.collectAsState()
    val channelName = ChatTheme.channelNameFormatter.formatChannelName(
        selectedChannel,
        currentUser,
    )
    val isDm = selectedChannel.isDistinct() && selectedChannel.memberCount <= 2

    return if (isDm) {
        buildDmChannelActions(
            selectedChannel = selectedChannel,
            currentUser = currentUser,
            ownCapabilities = ownCapabilities,
            optionVisibility = optionVisibility,
            channelName = channelName,
            viewModel = viewModel,
            onViewInfoAction = onViewInfoAction,
        )
    } else {
        buildGroupChannelActions(
            selectedChannel = selectedChannel,
            currentUser = currentUser,
            ownCapabilities = ownCapabilities,
            optionVisibility = optionVisibility,
            channelName = channelName,
            viewModel = viewModel,
            onViewInfoAction = onViewInfoAction,
        )
    }
}

/**
 * Deprecated overload that forwarded an `isMuted` argument never read by the action builders. Use
 * the overload without `isMuted` instead.
 *
 * @param selectedChannel The currently selected channel.
 * @param isMuted Unused. Kept for source compatibility; the value is ignored.
 * @param ownCapabilities Set of capabilities the user is given for the current channel.
 * @param viewModel The [ChannelListViewModel] to bind action handlers to.
 * @param onViewInfoAction Handler invoked when the user selects the "View Info" action.
 * @return The list of channel actions to display.
 */
@Deprecated(
    message = "The isMuted parameter is unused and will be removed in a future release.",
    replaceWith = ReplaceWith(
        "buildDefaultChannelActions(selectedChannel, ownCapabilities, viewModel, onViewInfoAction)",
    ),
    level = DeprecationLevel.WARNING,
)
@Suppress("UNUSED_PARAMETER", "LongParameterList")
@Composable
public fun buildDefaultChannelActions(
    selectedChannel: Channel,
    isMuted: Boolean,
    ownCapabilities: Set<String>,
    viewModel: ChannelListViewModel,
    onViewInfoAction: (Channel) -> Unit,
): List<ChannelAction> = buildDefaultChannelActions(
    selectedChannel = selectedChannel,
    ownCapabilities = ownCapabilities,
    viewModel = viewModel,
    onViewInfoAction = onViewInfoAction,
)

/**
 * Builds channel actions for DM (1-to-1) channels.
 * Shows: View Info, Pin/Unpin Chat, Mark as Unread/Read, Mute/Unmute User, Block/Unblock User, Archive/Unarchive Chat,
 * Delete Chat.
 */
@Suppress("LongParameterList")
@Composable
private fun buildDmChannelActions(
    selectedChannel: Channel,
    currentUser: User?,
    ownCapabilities: Set<String>,
    optionVisibility: ChannelOptionsVisibility,
    channelName: String,
    viewModel: ChannelListViewModel,
    onViewInfoAction: (Channel) -> Unit,
): List<ChannelAction> {
    val otherUserId = selectedChannel.dmCounterpartId(currentUser)
    val canDeleteChannel = ownCapabilities.contains(ChannelCapabilities.DELETE_CHANNEL)

    return listOfNotNull(
        buildDmViewInfoAction(
            isVisible = optionVisibility.isViewInfoVisible,
            selectedChannel = selectedChannel,
            onViewInfoAction = onViewInfoAction,
        ),
        buildDmPinAction(
            canPinChannel = optionVisibility.isPinChannelVisible,
            selectedChannel = selectedChannel,
            viewModel = viewModel,
        ),
        buildMarkUnreadAction(
            isVisible = optionVisibility.isMarkUnreadChannelVisible &&
                ownCapabilities.contains(ChannelCapabilities.READ_EVENTS),
            selectedChannel = selectedChannel,
            currentUser = currentUser,
            viewModel = viewModel,
        ),
        buildDmMuteUserAction(
            isVisible = optionVisibility.isMuteUserVisible,
            otherUserId = otherUserId,
            selectedChannel = selectedChannel,
            viewModel = viewModel,
        ),
        buildDmBlockUserAction(
            otherUserId = otherUserId,
            selectedChannel = selectedChannel,
            viewModel = viewModel,
        ),
        buildDmArchiveAction(
            canArchiveChannel = optionVisibility.isArchiveChannelVisible,
            selectedChannel = selectedChannel,
            viewModel = viewModel,
        ),
        buildDmDeleteAction(
            isVisible = optionVisibility.isDeleteChannelVisible && canDeleteChannel,
            selectedChannel = selectedChannel,
            channelName = channelName,
            viewModel = viewModel,
        ),
    )
}

@Composable
private fun buildDmViewInfoAction(
    isVisible: Boolean,
    selectedChannel: Channel,
    onViewInfoAction: (Channel) -> Unit,
): ChannelAction? = if (isVisible) {
    ViewInfo(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_view_info),
        onAction = { onViewInfoAction(selectedChannel) },
    )
} else {
    null
}

@Composable
private fun buildDmMuteUserAction(
    isVisible: Boolean,
    otherUserId: String?,
    selectedChannel: Channel,
    viewModel: ChannelListViewModel,
): ChannelAction? {
    if (otherUserId == null || !isVisible) return null
    val isUserMuted = viewModel.isUserMuted(otherUserId)
    return if (isUserMuted) {
        UnmuteUser(
            channel = selectedChannel,
            label = stringResource(id = R.string.stream_compose_selected_channel_menu_unmute_user),
            onAction = { viewModel.unmuteUser(otherUserId) },
        )
    } else {
        MuteUser(
            channel = selectedChannel,
            label = stringResource(id = R.string.stream_compose_selected_channel_menu_mute_user),
            onAction = { viewModel.muteUser(otherUserId) },
        )
    }
}

@Composable
private fun buildDmBlockUserAction(
    otherUserId: String?,
    selectedChannel: Channel,
    viewModel: ChannelListViewModel,
): ChannelAction? {
    otherUserId ?: return null
    val isUserBlocked = viewModel.isUserBlocked(otherUserId)
    return if (isUserBlocked) {
        UnblockUser(
            channel = selectedChannel,
            label = stringResource(id = R.string.stream_compose_selected_channel_menu_unblock_user),
            onAction = { viewModel.unblockUser(otherUserId) },
        )
    } else {
        BlockUser(
            channel = selectedChannel,
            label = stringResource(id = R.string.stream_compose_selected_channel_menu_block_user),
            onAction = { viewModel.blockUser(otherUserId) },
        )
    }
}

@Composable
private fun buildDmDeleteAction(
    isVisible: Boolean,
    selectedChannel: Channel,
    channelName: String,
    viewModel: ChannelListViewModel,
): ChannelAction? = if (isVisible) {
    DeleteConversation(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_delete_chat),
        onAction = { viewModel.deleteConversation(selectedChannel) },
        confirmationPopup = ConfirmationPopup(
            title = stringResource(
                id = R.string.stream_compose_selected_channel_menu_delete_chat_confirmation_title,
            ),
            message = stringResource(
                id = R.string.stream_compose_selected_channel_menu_delete_chat_confirmation_message,
                channelName,
            ),
            confirmButtonText = stringResource(
                id = R.string.stream_compose_selected_channel_menu_delete_chat,
            ),
        ),
    )
} else {
    null
}

/**
 * Builds channel actions for group channels.
 * - **Owner (has DELETE_CHANNEL):** View Info, Pin/Unpin Chat, Mark as Unread/Read, Archive/Unarchive Chat,
 * Leave Group, Delete Group
 * - **Member (no DELETE_CHANNEL):** View Info, Pin/Unpin Chat, Mark as Unread/Read, Archive/Unarchive Chat,
 * Leave Group
 */
@Suppress("LongMethod", "LongParameterList")
@Composable
private fun buildGroupChannelActions(
    selectedChannel: Channel,
    currentUser: User?,
    ownCapabilities: Set<String>,
    optionVisibility: ChannelOptionsVisibility,
    channelName: String,
    viewModel: ChannelListViewModel,
    onViewInfoAction: (Channel) -> Unit,
): List<ChannelAction> {
    val canLeaveChannel = ownCapabilities.contains(ChannelCapabilities.LEAVE_CHANNEL)
    val canDeleteChannel = ownCapabilities.contains(ChannelCapabilities.DELETE_CHANNEL)

    return listOfNotNull(
        if (optionVisibility.isViewInfoVisible) {
            ViewInfo(
                channel = selectedChannel,
                label = stringResource(id = R.string.stream_compose_selected_channel_menu_view_info),
                onAction = { onViewInfoAction(selectedChannel) },
            )
        } else {
            null
        },
        buildGroupPinAction(
            canPinChannel = optionVisibility.isPinChannelVisible,
            selectedChannel = selectedChannel,
            viewModel = viewModel,
        ),
        buildMarkUnreadAction(
            isVisible = optionVisibility.isMarkUnreadChannelVisible &&
                ownCapabilities.contains(ChannelCapabilities.READ_EVENTS),
            selectedChannel = selectedChannel,
            currentUser = currentUser,
            viewModel = viewModel,
        ),
        buildGroupArchiveAction(
            canArchiveChannel = optionVisibility.isArchiveChannelVisible,
            selectedChannel = selectedChannel,
            viewModel = viewModel,
        ),
        if (optionVisibility.isLeaveChannelVisible && canLeaveChannel) {
            LeaveGroup(
                channel = selectedChannel,
                label = stringResource(id = R.string.stream_compose_selected_channel_menu_leave_group),
                onAction = { viewModel.leaveGroup(selectedChannel) },
                confirmationPopup = ConfirmationPopup(
                    title = stringResource(
                        id = R.string.stream_compose_selected_channel_menu_leave_group_confirmation_title,
                    ),
                    message = stringResource(
                        id = R.string.stream_compose_selected_channel_menu_leave_group_confirmation_message,
                        channelName,
                    ),
                    confirmButtonText = stringResource(
                        id = R.string.stream_compose_selected_channel_menu_leave_group,
                    ),
                ),
            )
        } else {
            null
        },
        if (optionVisibility.isDeleteChannelVisible && canDeleteChannel) {
            DeleteConversation(
                channel = selectedChannel,
                label = stringResource(id = R.string.stream_compose_selected_channel_menu_delete_group),
                onAction = { viewModel.deleteConversation(selectedChannel) },
                confirmationPopup = ConfirmationPopup(
                    title = stringResource(
                        id = R.string.stream_compose_selected_channel_menu_delete_group_confirmation_title,
                    ),
                    message = stringResource(
                        id = R.string.stream_compose_selected_channel_menu_delete_group_confirmation_message,
                        channelName,
                    ),
                    confirmButtonText = stringResource(
                        id = R.string.stream_compose_selected_channel_menu_delete_group,
                    ),
                ),
            )
        } else {
            null
        },
    )
}

/**
 * Builds the pin action for DM channels.
 */
@Composable
private fun buildDmPinAction(
    canPinChannel: Boolean,
    selectedChannel: Channel,
    viewModel: ChannelListViewModel,
): ChannelAction? = when (selectedChannel.isPinned().takeIf { canPinChannel }) {
    false -> PinChannel(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_pin_chat),
        onAction = { viewModel.pinChannel(selectedChannel) },
    )

    true -> UnpinChannel(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_unpin_chat),
        onAction = { viewModel.unpinChannel(selectedChannel) },
    )

    null -> null
}

/**
 * Builds the pin action for group channels.
 */
@Composable
private fun buildGroupPinAction(
    canPinChannel: Boolean,
    selectedChannel: Channel,
    viewModel: ChannelListViewModel,
): ChannelAction? = when (selectedChannel.isPinned().takeIf { canPinChannel }) {
    false -> PinChannel(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_pin_group),
        onAction = { viewModel.pinChannel(selectedChannel) },
    )

    true -> UnpinChannel(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_unpin_group),
        onAction = { viewModel.unpinChannel(selectedChannel) },
    )

    null -> null
}

/**
 * Builds the mark unread action for a read channel, or the mark read action for a channel with an unread count or an
 * unread mark. The server ignores marking an unread channel as unread. Hidden without a current user, whose read state
 * is unknown.
 */
@Composable
private fun buildMarkUnreadAction(
    isVisible: Boolean,
    selectedChannel: Channel,
    currentUser: User?,
    viewModel: ChannelListViewModel,
): ChannelAction? {
    if (!isVisible || currentUser == null) return null
    val isUnread = selectedChannel.currentUserUnreadCount(currentUser.id) > 0 ||
        selectedChannel.currentUserSoftUnread(currentUser.id)
    return if (isUnread) {
        MarkChannelRead(
            channel = selectedChannel,
            label = stringResource(id = R.string.stream_compose_selected_channel_menu_mark_as_read),
            onAction = { viewModel.markChannelRead(selectedChannel) },
        )
    } else {
        MarkChannelUnread(
            channel = selectedChannel,
            label = stringResource(id = R.string.stream_compose_selected_channel_menu_mark_as_unread),
            onAction = { viewModel.markChannelUnread(selectedChannel) },
        )
    }
}

/**
 * Builds the archive action for DM channels, using "Archive Chat" / "Unarchive Chat" labels.
 */
@Composable
private fun buildDmArchiveAction(
    canArchiveChannel: Boolean,
    selectedChannel: Channel,
    viewModel: ChannelListViewModel,
): ChannelAction? = when (selectedChannel.isArchive().takeIf { canArchiveChannel }) {
    false -> ArchiveChannel(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_archive_chat),
        onAction = { viewModel.archiveChannel(selectedChannel) },
    )

    true -> UnarchiveChannel(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_unarchive_chat),
        onAction = { viewModel.unarchiveChannel(selectedChannel) },
    )

    null -> null
}

/**
 * Builds the archive action for group channels, using "Archive Group" / "Unarchive Group" labels.
 */
@Composable
private fun buildGroupArchiveAction(
    canArchiveChannel: Boolean,
    selectedChannel: Channel,
    viewModel: ChannelListViewModel,
): ChannelAction? = when (selectedChannel.isArchive().takeIf { canArchiveChannel }) {
    false -> ArchiveChannel(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_archive_group),
        onAction = { viewModel.archiveChannel(selectedChannel) },
    )

    true -> UnarchiveChannel(
        channel = selectedChannel,
        label = stringResource(id = R.string.stream_compose_selected_channel_menu_unarchive_group),
        onAction = { viewModel.unarchiveChannel(selectedChannel) },
    )

    null -> null
}

/**
 * Preview of [ChannelOptions].
 *
 * Should show a list of available actions for the channel.
 */
@Preview(showBackground = true, name = "ChannelOptions Preview")
@Composable
private fun ChannelOptionsPreview() {
    ChatTheme {
        val channel = PreviewChannelData.channelWithMessages
        ChannelOptions(
            actions = listOf(
                ViewInfo(
                    channel = channel,
                    label = "Channel Info",
                    onAction = {},
                ),
                MuteChannel(
                    channel = channel,
                    label = "Mute Channel",
                    onAction = {},
                ),
                DeleteConversation(
                    channel = channel,
                    label = "Delete Conversation",
                    onAction = {},
                ),
            ),
            onChannelOptionConfirm = {},
        )
    }
}
