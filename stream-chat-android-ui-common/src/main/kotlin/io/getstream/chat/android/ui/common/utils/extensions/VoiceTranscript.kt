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

package io.getstream.chat.android.ui.common.utils.extensions

import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import java.text.BreakIterator

/** The default number of characters, as users see them, of a transcript shown in the bubble before it is cut. */
@InternalStreamChatApi
public const val DEFAULT_TRANSCRIPT_CHARACTER_LIMIT: Int = 400

/**
 * Whether the transcript has a result to show. A pending one has none, and one with a status this version doesn't know
 * shows its text or error if it carries one.
 */
@InternalStreamChatApi
public val VoiceTranscript.hasResult: Boolean
    get() = when (status) {
        VoiceTranscriptStatus.PENDING -> false
        VoiceTranscriptStatus.COMPLETED, VoiceTranscriptStatus.FAILED -> true
        else -> !text.isNullOrBlank() || error != null
    }

/** Whether the transcript is on its way. */
@InternalStreamChatApi
public val VoiceTranscript.isPending: Boolean
    get() = status == VoiceTranscriptStatus.PENDING

/** Whether the transcript has something to show under the player: a result, or that it is on its way. */
@InternalStreamChatApi
public val VoiceTranscript.isShown: Boolean
    get() = isPending || hasResult

/**
 * Whether the server transcribes the voice recordings of this message on request: it is stored, not deleted, and a
 * regular message or a reply. The current user also needs the `transcribe-voice-message` capability.
 */
@InternalStreamChatApi
public val Message.isTranscribable: Boolean
    get() = syncStatus == SyncStatus.COMPLETED &&
        deletedAt == null &&
        (type == MessageType.REGULAR || type == MessageType.REPLY)

/**
 * The start of a transcript too long to show in full in the bubble: cut after [characterLimit] characters as users see
 * them, at the last whole word, and ending with an ellipsis. Null when the transcript fits. A negative limit counts as
 * 0.
 */
@InternalStreamChatApi
public fun String.transcriptPreview(characterLimit: Int = DEFAULT_TRANSCRIPT_CHARACTER_LIMIT): String? {
    val characters = BreakIterator.getCharacterInstance().also { it.setText(this) }
    characters.first()
    // Counts characters as users see them, so an emoji or an accented letter made of several code points counts once.
    val cut = characters.next(characterLimit.coerceAtLeast(0))
    if (cut == BreakIterator.DONE || cut == length) return null
    val wordEnd = if (this[cut].isWhitespace()) cut else substring(0, cut).indexOfLast(Char::isWhitespace)
    // A single word longer than the preview is cut mid-word, at a character boundary.
    val end = wordEnd.takeIf { it > 0 } ?: cut
    return substring(0, end).trimEnd() + "\u2026"
}
