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

package io.getstream.chat.android.client.internal.state.plugin.listener.internal

import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.plugin.listeners.TranscribeMessageListener
import io.getstream.chat.android.client.utils.attachment.isAudioRecording
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.result.Result
import java.util.concurrent.ConcurrentHashMap

/**
 * Shows the voice recordings of a message as transcribing while a transcription request runs. The backend stores no
 * pending status for a requested transcription, so the requester marks the recordings without a transcript as pending,
 * and clears the mark if the request fails. The transcripts replace the mark when they arrive.
 */
internal class TranscribeMessageListenerState(
    private val logic: LogicRegistry,
) : TranscribeMessageListener {

    /** The recordings marked as pending, by message ID, so a failed request clears only those. */
    private val marked = ConcurrentHashMap<String, Set<String>>()

    override suspend fun onTranscribeMessageRequest(messageId: String) {
        val message = logic.getMessageById(messageId) ?: return
        val toMark = message.attachments.filter { it.isUntranscribedRecording() }.mapNotNull(Attachment::assetUrl)
        if (toMark.isEmpty()) return
        marked[messageId] = toMark.toSet()
        updateMessage(
            message.copy(
                attachments = message.attachments.map { attachment ->
                    if (attachment.assetUrl in toMark) {
                        attachment.copy(voiceTranscript = PendingTranscript)
                    } else {
                        attachment
                    }
                },
            ),
        )
    }

    override suspend fun onTranscribeMessageResult(messageId: String, result: Result<Message>) {
        val toClear = marked.remove(messageId) ?: return
        if (result is Result.Success) return
        val message = logic.getMessageById(messageId) ?: return
        updateMessage(
            message.copy(
                attachments = message.attachments.map { attachment ->
                    // A transcript that arrived in the meantime is kept.
                    val stillMarked = attachment.assetUrl in toClear &&
                        attachment.voiceTranscript == PendingTranscript
                    if (stillMarked) attachment.copy(voiceTranscript = null) else attachment
                },
            ),
        )
    }

    private fun updateMessage(message: Message) {
        logic.channelFromMessage(message)?.upsertMessage(message)
        logic.getActiveQueryThreadsLogic().forEach { it.upsertMessage(message) }
        logic.threadFromMessage(message)?.stateLogic()?.upsertMessage(message)
    }

    private fun Attachment.isUntranscribedRecording(): Boolean =
        isAudioRecording() && voiceTranscript == null && assetUrl != null
}

private val PendingTranscript = VoiceTranscript(status = VoiceTranscriptStatus.PENDING)
