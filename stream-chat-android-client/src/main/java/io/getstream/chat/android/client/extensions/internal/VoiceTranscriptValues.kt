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

package io.getstream.chat.android.client.extensions.internal

import io.getstream.chat.android.models.VoiceTranscriptError
import io.getstream.chat.android.models.VoiceTranscriptStatus

/**
 * The [VoiceTranscriptStatus] of a `voice_transcript.status` value, [VoiceTranscriptStatus.UNKNOWN] for one this
 * version doesn't know. A transcript stored before statuses existed has none and is final: failed when it has an
 * [error], completed otherwise.
 */
internal fun voiceTranscriptStatusOf(value: String?, error: String?): VoiceTranscriptStatus = when (value) {
    "pending" -> VoiceTranscriptStatus.PENDING
    "completed" -> VoiceTranscriptStatus.COMPLETED
    "failed" -> VoiceTranscriptStatus.FAILED
    null -> if (error != null) VoiceTranscriptStatus.FAILED else VoiceTranscriptStatus.COMPLETED
    else -> VoiceTranscriptStatus.UNKNOWN
}

/**
 * The `voice_transcript.status` value of this status, as stored on the device.
 */
internal val VoiceTranscriptStatus.value: String
    get() = when (this) {
        VoiceTranscriptStatus.PENDING -> "pending"
        VoiceTranscriptStatus.COMPLETED -> "completed"
        VoiceTranscriptStatus.FAILED -> "failed"
        VoiceTranscriptStatus.UNKNOWN -> "unknown"
    }

/**
 * The [VoiceTranscriptError] of a `voice_transcript.error` value, [VoiceTranscriptError.UNKNOWN] for one this version
 * doesn't know.
 */
internal fun voiceTranscriptErrorOf(value: String): VoiceTranscriptError = when (value) {
    "too_large" -> VoiceTranscriptError.TOO_LARGE
    "unsupported_format" -> VoiceTranscriptError.UNSUPPORTED_FORMAT
    "unavailable" -> VoiceTranscriptError.UNAVAILABLE
    else -> VoiceTranscriptError.UNKNOWN
}

/**
 * The `voice_transcript.error` value of this reason, as stored on the device.
 */
internal val VoiceTranscriptError.value: String
    get() = when (this) {
        VoiceTranscriptError.TOO_LARGE -> "too_large"
        VoiceTranscriptError.UNSUPPORTED_FORMAT -> "unsupported_format"
        VoiceTranscriptError.UNAVAILABLE -> "unavailable"
        VoiceTranscriptError.UNKNOWN -> "unknown"
    }
