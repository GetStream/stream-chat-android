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

package io.getstream.chat.android.compose.viewmodel.messages

import androidx.lifecycle.ViewModel
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Command
import io.getstream.chat.android.models.CreatePollParams
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.common.feature.messages.composer.MessageComposerController
import io.getstream.chat.android.ui.common.feature.messages.composer.mention.Mention
import io.getstream.chat.android.ui.common.helper.internal.AttachmentStorageHelper
import io.getstream.chat.android.ui.common.state.messages.Edit
import io.getstream.chat.android.ui.common.state.messages.MessageAction
import io.getstream.chat.android.ui.common.state.messages.MessageInput
import io.getstream.chat.android.ui.common.state.messages.MessageMode
import io.getstream.chat.android.ui.common.state.messages.Reply
import io.getstream.chat.android.ui.common.state.messages.composer.MessageComposerState
import io.getstream.chat.android.ui.common.state.messages.composer.MessageComposerViewEvent
import io.getstream.chat.android.ui.common.state.messages.composer.ScheduleMessageState
import io.getstream.chat.android.ui.common.state.messages.composer.ScheduledMessagesBannerState
import io.getstream.chat.android.ui.common.utils.typing.TypingUpdatesBuffer
import io.getstream.result.Result
import io.getstream.result.call.Call
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Date

/**
 * ViewModel responsible for handling the composing and sending of messages.
 *
 * Delegates all state management and business logic to [MessageComposerController],
 * including persistence of picker selections and edit-mode state across process death.
 *
 * @param messageComposerController The controller used to relay all the actions and fetch all the state.
 * @param storageHelper Resolves deferred attachment files before sending.
 */
public class MessageComposerViewModel(
    private val messageComposerController: MessageComposerController,
    private val storageHelper: AttachmentStorageHelper,
) : ViewModel() {

    /**
     * Emits each time the message input field should request focus (e.g. after a command is selected).
     */
    public val inputFocusEvents: SharedFlow<Unit> = messageComposerController.inputFocusEvents

    /**
     * One-shot events emitted by the composer, such as feedback for unavailable commands. UI
     * layers collect this flow and react with transient UI.
     */
    public val events: SharedFlow<MessageComposerViewEvent> = messageComposerController.events

    /**
     * The full UI state that has all the required data.
     */
    public val messageComposerState: StateFlow<MessageComposerState> = messageComposerController.state

    /**
     * UI state of the current composer input.
     */
    public val messageInput: StateFlow<MessageInput> = messageComposerController.messageInput

    /**
     * Called when the input changes and the internal state needs to be updated.
     *
     * @param value Current state value.
     */
    public fun setMessageInput(value: String): Unit = messageComposerController.setMessageInput(value)

    /**
     * Called when the "Also send as a direct message" checkbox is checked or unchecked.
     *
     * @param alsoSendToChannel If the message will be shown in the channel after it is sent.
     */
    public fun setAlsoSendToChannel(alsoSendToChannel: Boolean): Unit =
        messageComposerController.setAlsoSendToChannel(alsoSendToChannel)

    /**
     * Called when the message mode changes and the internal state needs to be updated.
     *
     * This affects the business logic.
     *
     * @param messageMode The current message mode.
     */
    public fun setMessageMode(messageMode: MessageMode): Unit = messageComposerController.setMessageMode(messageMode)

    /**
     * Handles the selected [messageAction].
     *
     * @param messageAction The newly selected action.
     */
    public fun performMessageAction(messageAction: MessageAction): Unit =
        messageComposerController.performMessageAction(messageAction)

    /**
     * Dismisses all message actions from the UI and clears the input based on the internal state.
     */
    public fun dismissMessageActions(): Unit = messageComposerController.dismissMessageActions()

    /**
     * Adds [attachments] to the staged attachment list.
     *
     * Attachments are keyed by URI string, preserving insertion order.
     *
     * @param attachments The attachments to add.
     */
    public fun addAttachments(attachments: List<Attachment>) {
        messageComposerController.addAttachments(attachments)
    }

    /**
     * Removes [attachment] from the staged attachment list.
     *
     * @param attachment The attachment to remove.
     */
    public fun removeAttachment(attachment: Attachment) {
        messageComposerController.removeAttachment(attachment)
    }

    /**
     * Removes all staged attachments whose URI string key is contained in [uris].
     *
     * @param uris The URI string keys to remove.
     */
    internal fun removeAttachmentsByUris(uris: Set<String>) {
        messageComposerController.removeAttachmentsByUris(uris)
    }

    /**
     * Removes all staged attachments.
     *
     * Call this when the attachments are consumed — for example, after a message is sent,
     * a poll is created, or a command is selected.
     */
    public fun clearAttachments() {
        messageComposerController.clearAttachments()
    }

    /**
     * Creates a poll with the given [createPollParams].
     *
     * @param createPollParams Configuration for creating a poll.
     */
    public fun createPoll(createPollParams: CreatePollParams) {
        messageComposerController.createPoll(createPollParams = createPollParams)
    }

    /**
     * Sends a given message using our Stream API. Based on the internal state, we either edit an existing message,
     * or we send a new message, using our API.
     *
     * Deferred attachments (those without a local file) are resolved on a background thread
     * before the message is handed off to the controller.
     *
     * It also dismisses any current message actions.
     *
     * @param message The message to send.
     * @param callback Invoked when the API call completes.
     */
    public fun sendMessage(
        message: Message,
        callback: Call.Callback<Message> = Call.Callback { /* no-op */ },
    ) {
        messageComposerController.sendMessage(
            message = message,
            callback = callback,
            resolveAttachments = storageHelper::resolveAttachmentFiles,
        )
    }

    /**
     * What the composer knows to schedule its message in the channel: the capability, the limits and the lead times.
     * Kept up to date while it is collected.
     */
    public val scheduleMessageState: StateFlow<ScheduleMessageState> = messageComposerController.scheduleMessageState

    /**
     * What the scheduled messages banner shows, or null when there is nothing to show. Without the capability to
     * schedule messages in the channel, it shows only failed messages. In the channel, it is about the scheduled
     * messages of the channel, thread replies included. In a thread, it is about the scheduled replies of that thread.
     * Kept up to date while it is collected.
     *
     * To show the banner on a screen other than the channel screen, collect it and pass its value to
     * `ChatComponentFactory.ScheduledMessagesBanner`. It does not read `ComposerConfig.scheduledMessagesEnabled`, so
     * check that flag before showing the banner.
     */
    public val scheduledMessagesBannerState: StateFlow<ScheduledMessagesBannerState?> =
        messageComposerController.scheduledMessagesBannerState

    /**
     * Emits the messages of the channel, or of the thread the composer writes in, that were scheduled while offline
     * and that the server sent right away once the device was back online, because their date had passed. Only the
     * messages sent while it is collected are emitted.
     */
    internal val scheduledMessagesSentNow: Flow<Message> = messageComposerController.scheduledMessagesSentNow

    /**
     * Schedules [message] to be sent at [scheduledAt], with the thread state of the composer. The message is saved
     * locally first and sent to the server once its attachments are uploaded and the device is online, so it can be
     * scheduled offline. Once it is saved, the composer is emptied.
     *
     * Deferred attachments (those without a local file) are resolved on a background thread first.
     *
     * @param message The message to schedule, built with [buildNewMessage].
     * @param scheduledAt The date when the message is sent.
     * @param onResult Called with the scheduled message as saved locally, or with the reason it was refused before it
     * was saved, in which case the composer keeps its content.
     */
    public fun scheduleMessage(
        message: Message,
        scheduledAt: Date,
        onResult: (Result<ScheduledMessage>) -> Unit = {},
    ) {
        messageComposerController.scheduleMessage(
            message = message,
            scheduledAt = scheduledAt,
            resolveAttachments = storageHelper::resolveAttachmentFiles,
            onResult = onResult,
        )
    }

    /**
     * Copies the attachments picked in the composer to local files, so they can be uploaded.
     */
    internal suspend fun resolveAttachments(attachments: List<Attachment>): List<Attachment> =
        storageHelper.resolveAttachmentFiles(attachments)

    /**
     * The state of the channel of the composer, to show its name.
     */
    internal val channelState: StateFlow<ChannelState?> = messageComposerController.channelState

    /**
     * Builds a new [Message] to send to our API. Based on the internal state, we use the current action's message and
     * apply the given changes.
     *
     * If we're not editing a message, we'll fill in the required data for the message.
     *
     * @param message Message text.
     * @param attachments Message attachments.
     *
     * @return [Message] object, with all the data required to send it to the API.
     */
    public fun buildNewMessage(
        message: String = messageInput.value.text,
        attachments: List<Attachment> = emptyList(),
    ): Message = messageComposerController.buildNewMessage(message, attachments)

    /**
     * Updates the UI state when leaving the thread, to switch back to the [MessageMode.Normal] message mode, by
     * calling [setMessageMode].
     *
     * It also dismisses any currently active message actions, such as [Edit] and [Reply], as the
     * user left the relevant thread.
     */
    public fun leaveThread(): Unit = messageComposerController.leaveThread()

    /**
     * Autocompletes the current text input with the mention from the selected user.
     *
     * @param user The user that is used to autocomplete the mention.
     */
    public fun selectMention(user: User): Unit = messageComposerController.selectMention(user)

    /**
     * Autocompletes the current text input with the mention from the selected mention.
     *
     * IMPORTANT: The SDK supports only user mentions (see [Mention.User]). Custom mentions are purely visual, and will
     * not be submitted to the server.
     *
     * @param mention The mention that is used for the autocomplete.
     */
    public fun selectMention(mention: Mention): Unit = messageComposerController.selectMention(mention)

    /**
     * Switches the message composer to the command input mode.
     *
     * @param command The command that was selected in the command suggestion list popup.
     */
    public fun selectCommand(command: Command): Unit = messageComposerController.selectCommand(command)

    /**
     * @see [MessageComposerController.clearActiveCommand]
     */
    public fun clearActiveCommand(): Unit = messageComposerController.clearActiveCommand()

    /**
     * Toggles the visibility of the command suggestion list popup.
     */
    public fun toggleCommandsVisibility(): Unit = messageComposerController.toggleCommandsVisibility()

    /**
     * Sets the typing updates buffer.
     *
     * @param buffer The buffer to use for typing updates.
     */
    public fun setTypingUpdatesBuffer(buffer: TypingUpdatesBuffer) {
        messageComposerController.typingUpdatesBuffer = buffer
    }

    /**
     * Clears the input and the current state of the composer.
     */
    public fun clearData(): Unit = messageComposerController.clearData()

    public fun startRecording(): Unit = messageComposerController.startRecording()

    public fun holdRecording(offset: Pair<Float, Float>): Unit = messageComposerController.holdRecording(offset)

    public fun lockRecording(): Unit = messageComposerController.lockRecording()

    public fun cancelRecording(): Unit = messageComposerController.cancelRecording()

    public fun stopRecording(): Unit = messageComposerController.stopRecording()

    public fun toggleRecordingPlayback(): Unit = messageComposerController.toggleRecordingPlayback()

    public fun completeRecording(onComplete: ((Result<Attachment>) -> Unit)? = null): Unit =
        messageComposerController.completeRecording(onComplete)

    /**
     * Pauses the locked recording, so it can be continued with [resumeVoiceRecording].
     *
     * @see [MessageComposerController.pauseVoiceRecording]
     */
    public fun pauseVoiceRecording(): Unit = messageComposerController.pauseVoiceRecording()

    /**
     * Continues a recording paused with [pauseVoiceRecording].
     *
     * @see [MessageComposerController.resumeVoiceRecording]
     */
    public fun resumeVoiceRecording(): Unit = messageComposerController.resumeVoiceRecording()

    /**
     * Pauses the playback of the recording. To pause the recording itself, use [pauseVoiceRecording].
     */
    public fun pauseRecording(): Unit = messageComposerController.pauseRecording()

    public fun seekRecordingTo(progress: Float): Unit = messageComposerController.seekRecordingTo(progress)

    public fun sendRecording(): Unit = messageComposerController.sendRecording()

    /**
     * @see [MessageComposerController.cancelLinkPreview]
     */
    public fun cancelLinkPreview() {
        messageComposerController.cancelLinkPreview()
    }

    /**
     * Disposes the inner [MessageComposerController].
     */
    override fun onCleared() {
        super.onCleared()
        messageComposerController.onCleared()
    }
}
