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

package io.getstream.chat.android.compose.ui.attachments.preview.handler

import android.content.Context
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Message

/**
 * Represents a handler that can show a preview for an attachment of certain type.
 */
public interface AttachmentPreviewHandler {

    /**
     * Determines if the current preview handler is responsible for showing preview for the given attachment.
     *
     * @param attachment The attachment we want to show the preview for.
     * @return True if the current handler can provide a preview for this attachment.
     */
    public fun canHandle(attachment: Attachment): Boolean

    /**
     * Shows a preview for this attachment using the current preview handler.
     *
     * @param attachment The attachment we want to show the preview for.
     */
    public fun handleAttachmentPreview(attachment: Attachment)

    /**
     * Shows a preview for this attachment of [message] using the current preview handler. Override it when the
     * preview needs the message, for example to mark the message as played. The default shows the same preview as
     * [handleAttachmentPreview] without the message.
     *
     * A handler that delegates to another handler with `by` and overrides only [handleAttachmentPreview] without the
     * message must override this method too: Kotlin delegates this method to the inner handler, so the override would
     * be skipped.
     *
     * @param attachment The attachment we want to show the preview for.
     * @param message The message that holds [attachment].
     */
    public fun handleAttachmentPreview(attachment: Attachment, message: Message) {
        handleAttachmentPreview(attachment)
    }

    public companion object {
        /**
         * Builds the default list of file preview providers.
         *
         * @param context The context to start the preview Activity with.
         */
        public fun defaultAttachmentHandlers(context: Context): List<AttachmentPreviewHandler> {
            return listOf(
                MediaAttachmentPreviewHandler(context),
                DocumentAttachmentPreviewHandler(context),
                UrlAttachmentPreviewHandler(context),
            )
        }
    }
}
