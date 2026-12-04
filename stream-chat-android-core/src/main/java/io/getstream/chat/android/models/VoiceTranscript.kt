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

package io.getstream.chat.android.models

import androidx.compose.runtime.Immutable

/**
 * The speech-to-text result of a voice recording attachment, written by Stream.
 *
 * @param status Where the transcription stands.
 * @param text The transcribed text. Null or empty when the recording is not transcribed yet, could not be transcribed,
 * or contains no speech.
 * @param languages The languages detected in the recording.
 * @param error Why the recording could not be transcribed, set when [status] is [VoiceTranscriptStatus.FAILED].
 */
@Immutable
public data class VoiceTranscript(
    val status: VoiceTranscriptStatus,
    val text: String? = null,
    val languages: List<TranscriptLanguage> = emptyList(),
    val error: VoiceTranscriptError? = null,
) {

    /**
     * Whether the transcription completed without detecting any speech.
     */
    val hasNoSpeech: Boolean
        get() = status == VoiceTranscriptStatus.COMPLETED && text.isNullOrBlank()
}

/**
 * Where the transcription of a voice recording stands. The server owns the values, so a [value] this version of the
 * SDK doesn't know can arrive; compare with the constants and treat other values as unknown.
 *
 * @param value The status as the server sends it.
 */
@Immutable
public data class VoiceTranscriptStatus(val value: String) {

    public companion object {
        /**
         * Queued or running. The result replaces it with `message.updated`. For a transcription requested on demand,
         * the backend stores no transcript until it finishes: the requesting device sets the status in its in-memory
         * state only, and a newer copy of the message from the server, such as after a reaction, clears it before the
         * result.
         */
        @JvmField
        public val PENDING: VoiceTranscriptStatus = VoiceTranscriptStatus("pending")

        /**
         * Transcribed. [VoiceTranscript.text] is null or empty when the recording contains no speech.
         */
        @JvmField
        public val COMPLETED: VoiceTranscriptStatus = VoiceTranscriptStatus("completed")

        /**
         * Not transcribed, and not tried again. [VoiceTranscript.error] says why.
         */
        @JvmField
        public val FAILED: VoiceTranscriptStatus = VoiceTranscriptStatus("failed")
    }
}

/**
 * Why a voice recording could not be transcribed. The server owns the values, so a [value] this version of the SDK
 * doesn't know can arrive.
 *
 * @param value The reason as the server sends it.
 */
@Immutable
public data class VoiceTranscriptError(val value: String) {

    public companion object {
        /**
         * The recording is larger than the maximum size supported.
         */
        @JvmField
        public val TOO_LARGE: VoiceTranscriptError = VoiceTranscriptError("too_large")

        /**
         * The audio format of the recording could not be decoded.
         */
        @JvmField
        public val UNSUPPORTED_FORMAT: VoiceTranscriptError = VoiceTranscriptError("unsupported_format")

        /**
         * The recording could not be transcribed for another reason.
         */
        @JvmField
        public val UNAVAILABLE: VoiceTranscriptError = VoiceTranscriptError("unavailable")
    }
}

/**
 * A language detected in a voice recording.
 *
 * @param code The language code, for example "en".
 */
@Immutable
public data class TranscriptLanguage(
    val code: String,
)
