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

package io.getstream.chat.android.client.audio

import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

internal class AudioHashTest {

    @Test
    fun `a transcript keeps the hash`() {
        val transcribed = Recording.copy(voiceTranscript = VoiceTranscript(status = VoiceTranscriptStatus.PENDING))

        assertEquals(Recording.audioHash, transcribed.audioHash)
    }

    @Test
    fun `URLs signed again keep the hash`() {
        val signed = Recording.copy(
            assetUrl = "$ASSET?Key-Pair-Id=K1&Policy=P1&Signature=S1",
            thumbUrl = "$THUMB?Expires=1&KeyName=k&Signature=S1",
            imageUrl = "$IMAGE?URLPrefix=u1&Expires=1&Signature=S1",
        )
        val resigned = Recording.copy(
            assetUrl = "$ASSET?key-pair-id=K2&policy=P2&signature=S2",
            thumbUrl = "$THUMB?Expires=2&KeyName=k&Signature=S2",
            imageUrl = "$IMAGE?URLPrefix=u2&Expires=2&Signature=S2",
        )

        assertEquals(Recording.audioHash, signed.audioHash)
        assertEquals(signed.audioHash, resigned.audioHash)
    }

    @Test
    fun `query parameters other than the signature keep recordings apart`() {
        val first = Recording.copy(assetUrl = "$ASSET?id=1&Signature=S1#t=0")
        val second = Recording.copy(assetUrl = "$ASSET?id=2&Signature=S1#t=0")

        assertNotEquals(first.audioHash, second.audioHash)
        assertEquals(first.audioHash, Recording.copy(assetUrl = "$ASSET?id=1&Signature=S2#t=0").audioHash)
    }

    @Test
    fun `another file changes the hash`() {
        val other = Recording.copy(assetUrl = "https://cdn.example.com/other.aac?Signature=S1")

        assertNotEquals(Recording.audioHash, other.audioHash)
    }

    private companion object {
        const val ASSET = "https://cdn.example.com/recording.aac"
        const val THUMB = "https://cdn.example.com/recording.png"
        const val IMAGE = "https://cdn.example.com/recording.jpg"

        val Recording = Attachment(
            type = AttachmentType.AUDIO_RECORDING,
            assetUrl = ASSET,
            thumbUrl = THUMB,
            imageUrl = IMAGE,
        )
    }
}
