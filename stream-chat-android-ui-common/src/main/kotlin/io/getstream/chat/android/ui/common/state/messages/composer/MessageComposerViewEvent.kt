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

package io.getstream.chat.android.ui.common.state.messages.composer

import io.getstream.chat.android.models.Message
import io.getstream.chat.android.ui.common.state.messages.MessageAction

/**
 * One-shot side-effect events emitted by the composer. Consumers typically collect these from
 * [io.getstream.chat.android.ui.common.feature.messages.composer.MessageComposerController.events]
 * and react with transient UI (e.g. a snackbar).
 */
public interface MessageComposerViewEvent {

    /**
     * Emitted when the user picks the edit option, or sends an edit, after the edit window of the [message] has
     * passed, so the server refuses the edit. The composer does not enter edit mode, and a sent edit is undone.
     *
     * @param message The message the user tried to edit: as it was when the edit option was picked, or with the
     * edited content when a sent edit was refused.
     */
    public data class MessageEditWindowExpired(
        val message: Message,
    ) : MessageComposerViewEvent

    /**
     * Emitted when the user attempts to trigger a command that is not available for the current
     * composer [action] (e.g. tapping a moderation command while in reply mode, or typing `/`
     * while in edit mode).
     *
     * @param action The composer action that blocked the command.
     */
    public data class CommandUnavailable(
        val action: MessageAction,
    ) : MessageComposerViewEvent

    /**
     * Emitted when the user attempts [action] (switching composer mode or sending) while an
     * active command conflicts with the target action. The user must cancel the active command
     * before the action can proceed.
     *
     * @param action The composer action whose attempt was rejected.
     */
    public data class CancelCommandRequired(
        val action: MessageAction,
    ) : MessageComposerViewEvent
}
