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

import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

internal class TranscribeMessageListenerStateTest {

    @Test
    fun `on request, the recordings without a transcript show as pending`() = runTest {
        val fixture = Fixture(message(recording("a"), recording("b", Completed), image()))

        fixture.sut.onTranscribeMessageRequest(MessageId)

        assertEquals(listOf(Pending, Completed, null), fixture.transcripts())
    }

    @Test
    fun `on request, a message without recordings to transcribe is not touched`() = runTest {
        val fixture = Fixture(message(recording("a", Completed), image()))

        fixture.sut.onTranscribeMessageRequest(MessageId)

        verify(fixture.channelLogic, never()).upsertMessage(any())
    }

    @Test
    fun `on success, the recordings stay pending until their transcripts arrive`() = runTest {
        val fixture = Fixture(message(recording("a")))

        fixture.sut.onTranscribeMessageRequest(MessageId)
        fixture.sut.onTranscribeMessageResult(MessageId, Result.Success(Message(id = MessageId)))

        assertEquals(listOf(Pending), fixture.transcripts())
    }

    @Test
    fun `on failure, the pending mark is cleared`() = runTest {
        val fixture = Fixture(message(recording("a"), recording("b", Completed)))

        fixture.sut.onTranscribeMessageRequest(MessageId)
        fixture.sut.onTranscribeMessageResult(MessageId, Result.Failure(Error.GenericError("Not enabled")))

        assertEquals(listOf(null, Completed), fixture.transcripts())
    }

    @Test
    fun `on failure, a transcript that arrived during the request is kept`() = runTest {
        val fixture = Fixture(message(recording("a")))

        fixture.sut.onTranscribeMessageRequest(MessageId)
        fixture.current = message(recording("a", Completed))
        fixture.sut.onTranscribeMessageResult(MessageId, Result.Failure(Error.GenericError("Timeout")))

        assertEquals(listOf(Completed), fixture.transcripts())
    }

    private class Fixture(var current: Message) {
        val channelLogic: ChannelLogic = mock {
            on { upsertMessage(any()) } doAnswer { current = it.getArgument(0) }
        }
        private val logic: LogicRegistry = mock {
            on { getMessageById(MessageId) } doAnswer { current }
            on { channelFromMessage(any()) } doReturn channelLogic
            on { getActiveQueryThreadsLogic() } doReturn emptyList()
        }
        val sut = TranscribeMessageListenerState(logic)

        fun transcripts() = current.attachments.map(Attachment::voiceTranscript)
    }

    private companion object {
        const val MessageId = "message-id"
        val Pending = VoiceTranscript(status = VoiceTranscriptStatus.PENDING)
        val Completed = VoiceTranscript(text = "Running late.", status = VoiceTranscriptStatus.COMPLETED)

        fun message(vararg attachments: Attachment) =
            Message(id = MessageId, cid = "messaging:general", attachments = attachments.toList())

        fun recording(name: String, transcript: VoiceTranscript? = null) = Attachment(
            type = AttachmentType.AUDIO_RECORDING,
            assetUrl = "https://example.com/$name.aac",
            voiceTranscript = transcript,
        )

        fun image() = Attachment(type = AttachmentType.IMAGE, assetUrl = "https://example.com/photo.jpg")
    }
}
