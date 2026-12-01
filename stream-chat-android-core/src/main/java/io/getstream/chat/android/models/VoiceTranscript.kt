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
 * @param text The transcribed text. Null when the recording could not be transcribed or contains no speech.
 * @param languages The languages detected in the recording.
 * @param error Why the recording could not be transcribed. A recording with an error is not transcribed again.
 */
@Immutable
public data class VoiceTranscript(
    val text: String? = null,
    val languages: List<TranscriptLanguage> = emptyList(),
    val error: String? = null,
)

/**
 * A language detected in a voice recording.
 *
 * @param code The language code, for example "en".
 */
@Immutable
public data class TranscriptLanguage(
    val code: String,
)
