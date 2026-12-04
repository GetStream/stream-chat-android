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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

internal class VoiceTranscriptTest {

    @ParameterizedTest
    @MethodSource("transcripts")
    fun `hasNoSpeech is true only for a completed transcript without text`(
        transcript: VoiceTranscript,
        expected: Boolean,
    ) {
        assertEquals(expected, transcript.hasNoSpeech)
    }

    companion object {
        @JvmStatic
        fun transcripts() = listOf(
            Arguments.of(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED), true),
            Arguments.of(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = " \n"), true),
            Arguments.of(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = "Running late"), false),
            Arguments.of(VoiceTranscript(status = VoiceTranscriptStatus.PENDING), false),
            Arguments.of(
                VoiceTranscript(status = VoiceTranscriptStatus.FAILED, error = VoiceTranscriptError.UNAVAILABLE),
                false,
            ),
        )
    }
}
