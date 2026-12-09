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

import io.getstream.chat.android.models.VoiceTranscriptStatus

/**
 * The [VoiceTranscriptStatus] of a `voice_transcript` with the status [value] and the [error]. A transcript stored
 * before statuses existed has none and is final: failed when it has an error, completed otherwise.
 */
internal fun voiceTranscriptStatusOf(value: String?, error: String?): VoiceTranscriptStatus = when {
    value != null -> VoiceTranscriptStatus(value)
    error != null -> VoiceTranscriptStatus.FAILED
    else -> VoiceTranscriptStatus.COMPLETED
}
