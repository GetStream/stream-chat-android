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

package io.getstream.chat.android.client.plugin.listeners

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.Message
import io.getstream.result.Result

/**
 * Listener for requests of transcribing the voice recordings of a message, made with [ChatClient.transcribeMessage].
 */
@InternalStreamChatApi
public interface TranscribeMessageListener {

    /**
     * Called when a request to transcribe the voice recordings of a message starts.
     *
     * @param messageId The ID of the message whose voice recordings are transcribed.
     */
    public suspend fun onTranscribeMessageRequest(messageId: String) { /* No-Op */ }

    /**
     * Called when a request to transcribe the voice recordings of a message returns. A success only means the
     * transcription was queued: the transcripts arrive later with `message.updated`.
     *
     * @param messageId The ID of the message whose voice recordings are transcribed.
     * @param result The result of the API call.
     */
    public suspend fun onTranscribeMessageResult(messageId: String, result: Result<Message>) { /* No-Op */ }
}
