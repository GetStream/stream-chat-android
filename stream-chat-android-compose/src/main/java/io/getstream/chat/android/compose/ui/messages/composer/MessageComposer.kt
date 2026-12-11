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

package io.getstream.chat.android.compose.ui.messages.composer

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.Bottom
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.components.composer.MessageInput
import io.getstream.chat.android.compose.ui.messages.composer.actions.AudioRecordingActions
import io.getstream.chat.android.compose.ui.messages.composer.internal.suggestions.CommandSuggestionList
import io.getstream.chat.android.compose.ui.messages.composer.internal.suggestions.MentionSuggestionList
import io.getstream.chat.android.compose.ui.messages.composer.internal.suggestions.SuggestionsMenu
import io.getstream.chat.android.compose.ui.messages.composer.schedule.MessageComposerScheduling
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.ComposerConfig
import io.getstream.chat.android.compose.ui.theme.LocalChatUiConfig
import io.getstream.chat.android.compose.ui.theme.MessageComposerAudioRecordingHintParams
import io.getstream.chat.android.compose.ui.theme.MessageComposerAudioRecordingPermissionRationaleParams
import io.getstream.chat.android.compose.ui.theme.MessageComposerInputParams
import io.getstream.chat.android.compose.ui.theme.MessageComposerInputTrailingContentParams
import io.getstream.chat.android.compose.ui.theme.MessageComposerLeadingContentParams
import io.getstream.chat.android.compose.ui.theme.MessageComposerParams
import io.getstream.chat.android.compose.ui.theme.MessageComposerSnackbarParams
import io.getstream.chat.android.compose.ui.theme.MessageComposerTrailingContentParams
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.compose.ui.util.SnackbarPopup
import io.getstream.chat.android.compose.ui.util.StreamSnackbarVariant
import io.getstream.chat.android.compose.ui.util.StreamSnackbarVisuals
import io.getstream.chat.android.compose.util.extensions.toSet
import io.getstream.chat.android.compose.viewmodel.messages.MessageComposerViewModel
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.LinkPreview
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.User
import io.getstream.chat.android.previewdata.PreviewCommandData
import io.getstream.chat.android.previewdata.PreviewUserData
import io.getstream.chat.android.ui.common.feature.messages.composer.mention.Mention
import io.getstream.chat.android.ui.common.state.messages.Edit
import io.getstream.chat.android.ui.common.state.messages.Reply
import io.getstream.chat.android.ui.common.state.messages.composer.MessageComposerState
import io.getstream.chat.android.ui.common.state.messages.composer.MessageComposerViewEvent
import io.getstream.chat.android.ui.common.state.messages.composer.ValidationError
import io.getstream.chat.android.ui.common.utils.MediaStringUtil
import io.getstream.result.Result
import kotlinx.coroutines.launch
import java.util.Date

/**
 * Default MessageComposer component that relies on [MessageComposerViewModel] to handle data and
 * communicate various events.
 *
 * @param viewModel The ViewModel that provides pieces of data to show in the composer, like the
 * currently selected integration data or the user input. It also handles sending messages.
 * @param modifier Modifier for styling.
 * @param isAttachmentPickerVisible If the attachment picker is visible or not.
 * @param onSendMessage Handler when the user sends a message. By default it delegates this to the
 * ViewModel, but the user can override if they want more custom behavior.
 * @param sendActionLabel Semantic / accessibility label for [onSendMessage] when sending a new message.
 * @param saveActionLabel Semantic / accessibility label for [onSendMessage] when saving an edit.
 * @param onAttachmentsClick Handler for the default Attachments integration.
 * @param attachmentsActionLabel Semantic / accessibility label for [onAttachmentsClick].
 * @param onValueChange Handler when the input field value changes.
 * @param onAttachmentRemoved Handler when the user taps on the cancel/delete attachment action.
 * @param onCancelAction Handler for the cancel button on Message actions, such as Edit and Reply.
 * @param onLinkPreviewClick Handler when the user taps on a link preview.
 * @param onCancelLinkPreviewClick Handler when the user taps on the cancel link preview.
 * @param onUserSelected Legacy handler that fires only when the user taps a user suggestion item.
 * Kept for backward compatibility; new callers should use [onMentionSelected], which receives every
 * mention type including users. Note both callbacks fire on a user tap: a custom [onUserSelected]
 * runs in addition to [onMentionSelected], so the default [onMentionSelected] still inserts the
 * mention. To replace the default selection behavior, override [onMentionSelected].
 * @param onCommandSelected Handler for every tap on a command suggestion item, including taps on
 * disabled items. The default emits [MessageComposerViewEvent.CommandUnavailable] on
 * [MessageComposerViewModel.events] when the command is not available for the current action;
 * overrides replace that behavior and become responsible for their own filtering and feedback.
 * @param onAlsoSendToChannelChange Handler when the "Also send to channel" checkbox is changed.
 * @param onActiveCommandDismiss Called when the user taps the dismiss button on the active command chip.
 * @param recordingActions The actions that can be performed on an audio recording.
 * @param onMentionSelected Handler when the user taps any mention suggestion item. This is the
 * canonical callback for all mention selections.
 * @param onScheduleMessage Handler when the user schedules the message from the schedule sheets, with the date to send
 * it at. By default it delegates this to the ViewModel. Call `onResult` with the result: the sheet closes on success
 * and shows the error on failure.
 * @param input Customizable composable that represents the input field for the composer, [MessageInput] by default.
 */
@Composable
public fun MessageComposer(
    viewModel: MessageComposerViewModel,
    modifier: Modifier = Modifier,
    isAttachmentPickerVisible: Boolean = false,
    onSendMessage: (Message) -> Unit = { viewModel.sendMessage(it) },
    sendActionLabel: String? = null,
    saveActionLabel: String? = null,
    onAttachmentsClick: () -> Unit = {},
    attachmentsActionLabel: String? = null,
    onValueChange: (String) -> Unit = { viewModel.setMessageInput(it) },
    onAttachmentRemoved: (Attachment) -> Unit = { viewModel.removeAttachment(it) },
    onCancelAction: () -> Unit = { viewModel.dismissMessageActions() },
    onLinkPreviewClick: ((LinkPreview) -> Unit)? = null,
    onCancelLinkPreviewClick: (() -> Unit)? = { viewModel.cancelLinkPreview() },
    onUserSelected: (User) -> Unit = {},
    onCommandSelected: (Command) -> Unit = viewModel::selectCommand,
    onAlsoSendToChannelChange: (Boolean) -> Unit = viewModel::setAlsoSendToChannel,
    onActiveCommandDismiss: () -> Unit = viewModel::clearActiveCommand,
    recordingActions: AudioRecordingActions = AudioRecordingActions.defaultActions(
        viewModel = viewModel,
        sendOnComplete = ChatTheme.config.composer.audioRecordingSendOnComplete,
    ),
    onMentionSelected: (Mention) -> Unit = viewModel::selectMention,
    onScheduleMessage: (
        message: Message,
        scheduledAt: Date,
        onResult: (Result<ScheduledMessage>) -> Unit,
    ) -> Unit = { message, scheduledAt, onResult -> viewModel.scheduleMessage(message, scheduledAt, onResult) },
    input: @Composable RowScope.(MessageComposerState) -> Unit = { state ->
        val inputFocusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            viewModel.inputFocusEvents.collect {
                inputFocusRequester.requestFocus()
            }
        }

        ChatTheme.componentFactory.MessageComposerInput(
            params = MessageComposerInputParams(
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(inputFocusRequester),
                state = state,
                onInputChanged = onValueChange,
                onAttachmentRemoved = onAttachmentRemoved,
                onLinkPreviewClick = onLinkPreviewClick,
                onCancelLinkPreviewClick = onCancelLinkPreviewClick,
                onCancel = onCancelAction,
                onSendClick = { input, attachments ->
                    val message = viewModel.buildNewMessage(input, attachments)
                    onSendMessage(message)
                },
                onAlsoSendToChannelChange = onAlsoSendToChannelChange,
                recordingActions = recordingActions,
                onActiveCommandDismiss = onActiveCommandDismiss,
            ),
        )
    },
) {
    val messageComposerState by viewModel.messageComposerState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val context = LocalContext.current
    val isEditingScheduledMessage = LocalScheduledMessageEditMode.current != null

    LaunchedEffect(viewModel, isEditingScheduledMessage) {
        viewModel.events.collect { event ->
            val messageRes = if (isEditingScheduledMessage && event is MessageComposerViewEvent.CommandUnavailable) {
                R.string.stream_compose_schedule_message_error_command
            } else {
                event.messageResOrNull()
            }
            val message = messageRes?.let(context::getString) ?: return@collect
            // A new snackbar replaces the one on screen instead of waiting for it.
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarScope.launch {
                snackbarHostState.showSnackbar(
                    visuals = StreamSnackbarVisuals(
                        message = message,
                        duration = SnackbarDuration.Short,
                        variant = event.snackbarVariant(),
                    ),
                )
            }
        }
    }

    CompositionLocalProvider(LocalMessageComposerSnackbarHostState provides snackbarHostState) {
        MessageComposerScheduling(viewModel = viewModel, onScheduleMessage = onScheduleMessage) {
            ChatTheme.componentFactory.MessageComposer(
                params = MessageComposerParams(
                    modifier = modifier,
                    isAttachmentPickerVisible = isAttachmentPickerVisible,
                    onSendMessage = { text, attachments ->
                        val messageWithData = viewModel.buildNewMessage(text, attachments)
                        onSendMessage(messageWithData)
                    },
                    onUserSelected = onUserSelected,
                    onMentionSelected = onMentionSelected,
                    onCommandSelected = onCommandSelected,
                    onAlsoSendToChannelSelected = onAlsoSendToChannelChange,
                    onActiveCommandDismiss = onActiveCommandDismiss,
                    recordingActions = recordingActions,
                    input = input,
                    messageComposerState = messageComposerState,
                    onCancelAction = onCancelAction,
                    onAttachmentsClick = onAttachmentsClick,
                    onValueChange = onValueChange,
                    onAttachmentRemoved = onAttachmentRemoved,
                    onLinkPreviewClick = onLinkPreviewClick,
                    onCancelLinkPreviewClick = onCancelLinkPreviewClick,
                    sendActionLabel = sendActionLabel,
                    saveActionLabel = saveActionLabel,
                    attachmentsActionLabel = attachmentsActionLabel,
                ),
            )
        }
    }
}

/**
 * Hands the action that opens the schedule sheet from the VM-bound [MessageComposer] down to the composer input, which
 * passes it to the trailing content as [MessageComposerInputTrailingContentParams.onSendLongClick]. The default
 * trailing content also reads it when the params carry none. Null when the user can't schedule messages in the
 * channel, while a message is edited, and while a command is active.
 */
internal val LocalMessageComposerScheduleAction = compositionLocalOf<(() -> Unit)?> { null }

/**
 * Set while the composer edits a scheduled message, so the default components show it: the edit indicator names it,
 * the save button is enabled only when [ScheduledMessageEditMode.canSave], and a command typed in the composer is
 * refused as it can't be scheduled. Null for any other composer.
 */
internal val LocalScheduledMessageEditMode = compositionLocalOf<ScheduledMessageEditMode?> { null }

/**
 * How the composer edits a scheduled message.
 *
 * @param canSave Whether the content of the composer can be saved: the message is still scheduled, and its content can
 * be scheduled.
 */
internal data class ScheduledMessageEditMode(val canSave: Boolean)

/**
 * Hands the [SnackbarHostState] from the VM-bound [MessageComposer] down to the factory's default
 * `MessageComposer` impl so that command-related events emitted by [MessageComposerViewModel] can
 * surface as snackbars rendered inside the composer's surface. Customer factory overrides may read
 * `current` to render the same snackbar; otherwise they will not see event-driven snackbars.
 */
internal val LocalMessageComposerSnackbarHostState =
    staticCompositionLocalOf<SnackbarHostState?> { null }

/**
 * The highest bottom edge, in window pixels, of the snackbars shown above the composer, so they open above what the
 * screen places right above the composer, like the scheduled messages banner. A null state or value opens them right
 * above the composer. Read only while a snackbar shows, so moving the banner does not recompose the composer.
 */
internal val LocalMessageComposerSnackbarMaxBottom = staticCompositionLocalOf<State<Int?>?> { null }

/**
 * Hands the audio recording hint's [SnackbarHostState] from the composer to the mic button, so the
 * hint popup is rendered by the composer (anchored above it) while the mic button drives showing and
 * dismissing it. This keeps the hint anchored to the composer's top rather than the mic button,
 * which sits lower when the composer is taller (e.g. the "Also send in Channel" row in a thread).
 */
internal val LocalMessageComposerRecordingHintHostState =
    staticCompositionLocalOf<SnackbarHostState?> { null }

/**
 * Hands the audio recording permission rationale's [SnackbarHostState] from the composer to the mic
 * button, for the same reason as [LocalMessageComposerRecordingHintHostState].
 */
internal val LocalMessageComposerRecordingRationaleHostState =
    staticCompositionLocalOf<SnackbarHostState?> { null }

/**
 * Clean version of the [MessageComposer] that doesn't rely on ViewModels, so the user can provide a
 * manual way to handle and represent data and various operations.
 *
 * @param messageComposerState The state of the message input.
 * @param onSendMessage Handler when the user wants to send a message.
 * @param sendActionLabel Semantic / accessibility label for [onSendMessage] when sending a new message.
 * @param saveActionLabel Semantic / accessibility label for [onSendMessage] when saving an edit.
 * @param modifier Modifier for styling.
 * @param isAttachmentPickerVisible If the attachment picker is visible or not.
 * @param onAttachmentsClick Handler for the default Attachments integration.
 * @param attachmentsActionLabel Semantic / accessibility label for [onAttachmentsClick].
 * @param onValueChange Handler when the input field value changes.
 * @param onAttachmentRemoved Handler when the user taps on the cancel/delete attachment action.
 * @param onCancelAction Handler for the cancel button on Message actions, such as Edit and Reply.
 * @param onLinkPreviewClick Handler when the user taps on a link preview.
 * @param onCancelLinkPreviewClick Handler when the user taps on the cancel link preview.
 * @param onUserSelected Legacy handler that fires only when the user taps a user suggestion item.
 * Kept for backward compatibility; new callers should use [onMentionSelected], which receives every
 * mention type including users. Note both callbacks fire on a user tap: a custom [onUserSelected]
 * runs in addition to [onMentionSelected], so the default [onMentionSelected] still inserts the
 * mention. To replace the default selection behavior, override [onMentionSelected].
 * @param onCommandSelected Handler when the user taps on a command suggestion item, including taps
 * on disabled items.
 * @param onMentionSelected Handler when the user taps any mention suggestion item. Canonical
 * callback for all mention selections. Must be wired when any non-user mention kind is enabled —
 * otherwise non-user mentions silently no-op on tap.
 * @param onAlsoSendToChannelChange Handler when the "Also send to channel" checkbox is changed.
 * @param onActiveCommandDismiss Called when the user taps the dismiss button on the active command chip.
 * @param recordingActions The actions that can be performed on an audio recording.
 * @param input Customizable composable that represents the input field for the composer, [MessageInput] by default.
 */
@Suppress("LongMethod")
@Composable
public fun MessageComposer(
    messageComposerState: MessageComposerState,
    onSendMessage: (String, List<Attachment>) -> Unit,
    sendActionLabel: String? = null,
    saveActionLabel: String? = null,
    modifier: Modifier = Modifier,
    isAttachmentPickerVisible: Boolean = false,
    onAttachmentsClick: () -> Unit = {},
    attachmentsActionLabel: String? = null,
    onValueChange: (String) -> Unit = {},
    onAttachmentRemoved: (Attachment) -> Unit = {},
    onCancelAction: () -> Unit = {},
    onLinkPreviewClick: ((LinkPreview) -> Unit)? = null,
    onCancelLinkPreviewClick: (() -> Unit)? = null,
    onUserSelected: (User) -> Unit = {},
    onCommandSelected: (Command) -> Unit = {},
    onAlsoSendToChannelChange: (Boolean) -> Unit = {},
    onActiveCommandDismiss: () -> Unit = {},
    recordingActions: AudioRecordingActions = AudioRecordingActions.None,
    onMentionSelected: (Mention) -> Unit = {},
    input: @Composable RowScope.(MessageComposerState) -> Unit = { state ->
        ChatTheme.componentFactory.MessageComposerInput(
            params = MessageComposerInputParams(
                modifier = Modifier.weight(1f),
                state = state,
                onInputChanged = onValueChange,
                onAttachmentRemoved = onAttachmentRemoved,
                onCancel = onCancelAction,
                onLinkPreviewClick = onLinkPreviewClick,
                onCancelLinkPreviewClick = onCancelLinkPreviewClick,
                onSendClick = onSendMessage,
                onAlsoSendToChannelChange = onAlsoSendToChannelChange,
                recordingActions = recordingActions,
                onActiveCommandDismiss = onActiveCommandDismiss,
                sendActionLabel = sendActionLabel,
                saveActionLabel = saveActionLabel,
            ),
        )
    },
) {
    val validationErrors = messageComposerState.validationErrors
    // Prefer the list with all mentions but fall back to the legacy user-only field for
    // callers that construct MessageComposerState directly without going through the controller.
    val suggestedMentions = messageComposerState.suggestedMentions
    val legacyMentionSuggestions = messageComposerState.mentionSuggestions
    val mentionSuggestions = remember(suggestedMentions, legacyMentionSuggestions) {
        suggestedMentions.ifEmpty { legacyMentionSuggestions.map(Mention::User) }
    }
    val commandSuggestions = messageComposerState.commandSuggestions
    val snackbarHostState = LocalMessageComposerSnackbarHostState.current ?: remember { SnackbarHostState() }
    val recordingHintHostState =
        LocalMessageComposerRecordingHintHostState.current ?: remember { SnackbarHostState() }
    val recordingRationaleHostState =
        LocalMessageComposerRecordingRationaleHostState.current ?: remember { SnackbarHostState() }

    MessageInputValidationError(
        validationErrors = validationErrors,
        snackbarHostState = snackbarHostState,
    )

    MessageComposerSurface(modifier = modifier) {
        if (mentionSuggestions.isNotEmpty()) {
            SuggestionsMenu(contentMaxHeight = MentionSuggestionsMaxHeight) {
                MentionSuggestionList(
                    mentions = mentionSuggestions,
                    currentUser = messageComposerState.currentUser,
                    onUserSelected = onUserSelected,
                    onMentionSelected = onMentionSelected,
                )
            }
        }

        if (commandSuggestions.isNotEmpty()) {
            SuggestionsMenu(contentMaxHeight = CommandSuggestionsMaxHeight) {
                CommandSuggestionList(
                    commands = commandSuggestions,
                    onCommandSelected = onCommandSelected,
                    messageAction = messageComposerState.action,
                )
            }
        }

        CompositionLocalProvider(
            LocalMessageComposerRecordingHintHostState provides recordingHintHostState,
            LocalMessageComposerRecordingRationaleHostState provides recordingRationaleHostState,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = StreamTokens.spacingMd,
                        end = StreamTokens.spacingMd,
                        top = if (ChatTheme.config.composer.floatingStyleEnabled) {
                            0.dp
                        } else {
                            StreamTokens.spacingMd
                        },
                        bottom = StreamTokens.spacingMd,
                    ),
                verticalAlignment = Bottom,
            ) {
                ChatTheme.componentFactory.MessageComposerLeadingContent(
                    params = MessageComposerLeadingContentParams(
                        state = messageComposerState,
                        isAttachmentPickerVisible = isAttachmentPickerVisible,
                        onAttachmentsClick = onAttachmentsClick,
                        onAttachmentsClickLabel = attachmentsActionLabel,
                    ),
                )

                input(messageComposerState)

                ChatTheme.componentFactory.MessageComposerTrailingContent(
                    params = MessageComposerTrailingContentParams(
                        state = messageComposerState,
                    ),
                )

                // Snackbars are children of the composer row so they anchor above the composer.
                MessageComposerSnackbars(
                    snackbarHostState = snackbarHostState,
                    recordingHintHostState = recordingHintHostState,
                    recordingRationaleHostState = recordingRationaleHostState,
                )
            }
        }
    }
}

/**
 * The snackbars shown above the composer: the event-driven composer snackbar, the audio recording
 * hint, and the audio recording permission rationale. All are rendered inside the composer row so
 * they anchor above the composer; the two recording ones are driven by the mic button via their
 * composition locals.
 */
@Composable
private fun MessageComposerSnackbars(
    snackbarHostState: SnackbarHostState,
    recordingHintHostState: SnackbarHostState,
    recordingRationaleHostState: SnackbarHostState,
) {
    ComposerSnackbar(snackbarHostState) { snackbarData ->
        ChatTheme.componentFactory.MessageComposerSnackbar(
            params = MessageComposerSnackbarParams(data = snackbarData),
        )
    }
    ComposerSnackbar(recordingHintHostState) { snackbarData ->
        ChatTheme.componentFactory.MessageComposerAudioRecordingHint(
            params = MessageComposerAudioRecordingHintParams(snackbarData),
        )
    }
    ComposerSnackbar(recordingRationaleHostState) { snackbarData ->
        ChatTheme.componentFactory.MessageComposerAudioRecordingPermissionRationale(
            params = MessageComposerAudioRecordingPermissionRationaleParams(snackbarData),
        )
    }
}

/**
 * A composer snackbar rendered only while [hostState] has data, so the popup measures its real size
 * and anchors above the composer instead of appearing at a zero-size spot.
 */
@Composable
private fun ComposerSnackbar(
    hostState: SnackbarHostState,
    snackbar: @Composable (SnackbarData) -> Unit,
) {
    if (hostState.currentSnackbarData != null) {
        SnackbarPopup(
            hostState = hostState,
            snackbar = snackbar,
            maxBottom = LocalMessageComposerSnackbarMaxBottom.current?.value,
        )
    }
}

private val MentionSuggestionsMaxHeight = 176.dp
private val CommandSuggestionsMaxHeight = 208.dp

@StringRes
private fun MessageComposerViewEvent.messageResOrNull(): Int? = when (this) {
    is MessageComposerViewEvent.CommandUnavailable -> when (action) {
        is Edit -> R.string.stream_compose_message_composer_command_unavailable_in_edit
        is Reply -> R.string.stream_compose_message_composer_command_unavailable_in_reply
        else -> null
    }

    is MessageComposerViewEvent.CancelCommandRequired -> when (action) {
        is Edit -> R.string.stream_compose_message_composer_cancel_command_to_edit
        is Reply -> R.string.stream_compose_message_composer_cancel_command_to_reply
        else -> null
    }

    is MessageComposerViewEvent.MessageEditWindowExpired -> R.string.stream_compose_message_edit_window_expired

    else -> null
}

private fun MessageComposerViewEvent.snackbarVariant(): StreamSnackbarVariant = when (this) {
    is MessageComposerViewEvent.CommandUnavailable,
    is MessageComposerViewEvent.CancelCommandRequired,
    -> StreamSnackbarVariant.Error

    else -> StreamSnackbarVariant.Default
}

@Composable
private fun MessageComposerSurface(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    if (ChatTheme.config.composer.floatingStyleEnabled) {
        Box(
            modifier = modifier,
        ) {
            content()
        }
    } else {
        Surface(
            contentColor = ChatTheme.colors.textPrimary,
            modifier = modifier,
            color = ChatTheme.colors.backgroundCoreElevation1,
        ) {
            Column(modifier = Modifier.animateContentSize(alignment = Alignment.BottomCenter)) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = ChatTheme.colors.borderCoreSubtle,
                )
                content()
            }
        }
    }
}

@Composable
private fun MessageInputValidationError(validationErrors: List<ValidationError>, snackbarHostState: SnackbarHostState) {
    if (validationErrors.isNotEmpty()) {
        val firstValidationError = validationErrors.first()

        val errorMessage = when (firstValidationError) {
            is ValidationError.MessageLengthExceeded -> {
                stringResource(
                    R.string.stream_compose_message_composer_error_message_length,
                    firstValidationError.maxMessageLength,
                )
            }

            is ValidationError.AttachmentCountExceeded -> {
                stringResource(
                    R.string.stream_compose_message_composer_error_attachment_count,
                    firstValidationError.maxAttachmentCount,
                )
            }

            is ValidationError.AttachmentSizeExceeded -> {
                stringResource(
                    R.string.stream_compose_message_composer_error_file_size,
                    MediaStringUtil.convertFileSizeByteCount(firstValidationError.maxAttachmentSize),
                )
            }

            is ValidationError.ContainsLinksWhenNotAllowed -> {
                stringResource(
                    R.string.stream_compose_message_composer_error_sending_links_not_allowed,
                )
            }
        }

        val context = LocalContext.current
        LaunchedEffect(validationErrors.size) {
            if (firstValidationError is ValidationError.ContainsLinksWhenNotAllowed ||
                firstValidationError is ValidationError.AttachmentSizeExceeded
            ) {
                snackbarHostState.showSnackbar(
                    visuals = StreamSnackbarVisuals(
                        message = errorMessage,
                        actionLabel = context.getString(R.string.stream_compose_ok),
                        duration = SnackbarDuration.Indefinite,
                        variant = StreamSnackbarVariant.Error,
                    ),
                )
            } else {
                Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Preview
@Composable
private fun MessageComposerFixedStylePreview() {
    ChatTheme {
        MessageComposerFixedStyle()
    }
}

@Composable
internal fun MessageComposerFixedStyle() {
    MessageComposer(
        messageComposerState = PreviewMessageComposerState,
        onSendMessage = { _, _ -> },
    )
}

@Preview
@Composable
private fun MessageComposerFixedStyleWithVisibleAttachmentPickerPreview() {
    ChatTheme {
        MessageComposerFixedStyleWithVisibleAttachmentPicker()
    }
}

@Composable
internal fun MessageComposerFixedStyleWithVisibleAttachmentPicker() {
    MessageComposer(
        messageComposerState = PreviewMessageComposerState,
        isAttachmentPickerVisible = true,
        onSendMessage = { _, _ -> },
    )
}

@Preview
@Composable
private fun MessageComposerFixedStyleWithUserSuggestionsPreview() {
    ChatTheme {
        MessageComposerFixedStyleWithUserSuggestions()
    }
}

@Composable
internal fun MessageComposerFixedStyleWithUserSuggestions() {
    MessageComposer(
        messageComposerState = PreviewMessageComposerState.copy(
            currentUser = PreviewUserData.userWithOnlineStatus,
            inputValue = "@",
            mentionSuggestions = listOf(
                PreviewUserData.userWithOnlineStatus,
                PreviewUserData.user1,
                PreviewUserData.user5,
            ),
            suggestedMentions = listOf(
                Mention.Channel,
                Mention.Here,
                Mention.User(PreviewUserData.userWithOnlineStatus),
                Mention.User(PreviewUserData.user1),
                Mention.User(PreviewUserData.user5),
                Mention.Role("admin"),
            ),
        ),
        onSendMessage = { _, _ -> },
    )
}

@Preview
@Composable
private fun MessageComposerFixedStyleWithCommandSuggestionsPreview() {
    ChatTheme {
        MessageComposerFixedStyleWithCommandSuggestions()
    }
}

@Composable
internal fun MessageComposerFixedStyleWithCommandSuggestions() {
    MessageComposer(
        messageComposerState = PreviewMessageComposerState.copy(
            inputValue = "/",
            commandSuggestions = listOf(
                PreviewCommandData.command1,
                PreviewCommandData.command2,
                PreviewCommandData.command3,
            ),
        ),
        onSendMessage = { _, _ -> },
    )
}

@Preview
@Composable
private fun MessageComposerSlowModePreview() {
    ChatTheme {
        MessageComposerSlowMode()
    }
}

@Composable
internal fun MessageComposerSlowMode() {
    MessageComposer(
        messageComposerState = PreviewMessageComposerState.copy(
            coolDownTime = 9,
        ),
        onSendMessage = { _, _ -> },
    )
}

@Preview(showBackground = true)
@Composable
private fun MessageComposerFloatingStylePreview() {
    ChatTheme {
        MessageComposerFloatingStyle()
    }
}

@Composable
internal fun MessageComposerFloatingStyle() {
    val config = ChatTheme.config.copy(composer = ComposerConfig(floatingStyleEnabled = true))
    CompositionLocalProvider(LocalChatUiConfig provides config) {
        MessageComposer(
            messageComposerState = PreviewMessageComposerState,
            onSendMessage = { _, _ -> },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MessageComposerFloatingStyleWithVisibleAttachmentPickerPreview() {
    ChatTheme {
        MessageComposerFloatingStyleWithVisibleAttachmentPicker()
    }
}

@Composable
internal fun MessageComposerFloatingStyleWithVisibleAttachmentPicker() {
    val config = ChatTheme.config.copy(composer = ComposerConfig(floatingStyleEnabled = true))
    CompositionLocalProvider(LocalChatUiConfig provides config) {
        MessageComposer(
            messageComposerState = PreviewMessageComposerState,
            isAttachmentPickerVisible = true,
            onSendMessage = { _, _ -> },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MessageComposerFloatingStyleWithUserSuggestionsPreview() {
    ChatTheme {
        MessageComposerFloatingStyleWithUserSuggestions()
    }
}

@Composable
internal fun MessageComposerFloatingStyleWithUserSuggestions() {
    val config = ChatTheme.config.copy(composer = ComposerConfig(floatingStyleEnabled = true))
    CompositionLocalProvider(LocalChatUiConfig provides config) {
        MessageComposer(
            messageComposerState = PreviewMessageComposerState.copy(
                currentUser = PreviewUserData.userWithOnlineStatus,
                inputValue = "@",
                mentionSuggestions = listOf(
                    PreviewUserData.userWithOnlineStatus,
                    PreviewUserData.user1,
                    PreviewUserData.user5,
                ),
                suggestedMentions = listOf(
                    Mention.Channel,
                    Mention.Here,
                    Mention.User(PreviewUserData.userWithOnlineStatus),
                    Mention.User(PreviewUserData.user1),
                    Mention.User(PreviewUserData.user5),
                    Mention.Role("admin"),
                ),
            ),
            onSendMessage = { _, _ -> },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MessageComposerFloatingStyleWithCommandSuggestionsPreview() {
    ChatTheme {
        MessageComposerFloatingStyleWithCommandSuggestions()
    }
}

@Composable
internal fun MessageComposerFloatingStyleWithCommandSuggestions() {
    val config = ChatTheme.config.copy(composer = ComposerConfig(floatingStyleEnabled = true))
    CompositionLocalProvider(LocalChatUiConfig provides config) {
        MessageComposer(
            messageComposerState = PreviewMessageComposerState.copy(
                inputValue = "/",
                commandSuggestions = listOf(
                    PreviewCommandData.command1,
                    PreviewCommandData.command2,
                    PreviewCommandData.command3,
                ),
            ),
            onSendMessage = { _, _ -> },
        )
    }
}

private val PreviewMessageComposerState = MessageComposerState(
    ownCapabilities = ChannelCapabilities.toSet(),
    hasCommands = true,
)
