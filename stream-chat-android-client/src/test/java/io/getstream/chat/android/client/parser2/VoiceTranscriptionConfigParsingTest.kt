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

package io.getstream.chat.android.client.parser2

import io.getstream.chat.android.client.Mother
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.network.infrastructure.Serializer
import io.getstream.chat.android.network.models.ChannelConfigWithInfo
import io.getstream.chat.android.network.models.ChannelOwnCapability
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test

internal class VoiceTranscriptionConfigParsingTest {

    private val adapter = Serializer.moshi.adapter(ChannelConfigWithInfo::class.java)

    @Test
    fun `a channel config from a backend that does not send voice_transcription parses with it off`() {
        @Suppress("UNCHECKED_CAST")
        val json = adapter.toJsonValue(Mother.randomChannelConfigWithInfo().copy(voiceTranscription = true))
            as Map<String, Any?>

        val config = adapter.fromJsonValue(json - "voice_transcription")

        config?.voiceTranscription shouldBeEqualTo false
    }

    @Test
    fun `a channel config with voice_transcription parses it`() {
        val json = adapter.toJsonValue(Mother.randomChannelConfigWithInfo().copy(voiceTranscription = true))

        adapter.fromJsonValue(json)?.voiceTranscription shouldBeEqualTo true
    }

    @Test
    fun `the transcribe capability matches the backend value`() {
        ChannelOwnCapability.fromString("transcribe-voice-message").value shouldBeEqualTo
            ChannelCapabilities.TRANSCRIBE_VOICE_MESSAGE
    }
}
