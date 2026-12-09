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

package io.getstream.chat.android.client.internal.offline.repository.domain.message.attachment.internal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.toEntity
import io.getstream.chat.android.models.TranscriptLanguage
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptError
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.randomAttachment
import io.getstream.chat.android.randomMessage
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class AttachmentVoiceTranscriptDatabaseTest {

    private lateinit var database: ChatDatabase

    @Before
    fun setUp() {
        database = createRoomDB()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a transcript is read back as stored`() = runTest {
        val transcript = VoiceTranscript(
            status = VoiceTranscriptStatus.COMPLETED,
            text = "Running late",
            languages = listOf(TranscriptLanguage("en"), TranscriptLanguage("it")),
        )

        storeAndRead(transcript) shouldBeEqualTo transcript
    }

    @Test
    fun `a failed transcript is read back as stored`() = runTest {
        val transcript = VoiceTranscript(
            status = VoiceTranscriptStatus.FAILED,
            error = VoiceTranscriptError.TOO_LARGE,
        )

        storeAndRead(transcript) shouldBeEqualTo transcript
    }

    @Test
    fun `a transcript without speech stays a transcript`() = runTest {
        // A recording with no speech is transcribed: reading it back as null would show it as not transcribed.
        val transcript = VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED)

        storeAndRead(transcript) shouldBeEqualTo transcript
    }

    @Test
    fun `a pending transcript is read back as pending`() = runTest {
        val transcript = VoiceTranscript(status = VoiceTranscriptStatus.PENDING)

        storeAndRead(transcript) shouldBeEqualTo transcript
    }

    @Test
    fun `a status and an error this version doesn't know are read back as stored`() = runTest {
        val transcript = VoiceTranscript(
            status = VoiceTranscriptStatus("processing"),
            error = VoiceTranscriptError("rate_limited"),
        )

        storeAndRead(transcript) shouldBeEqualTo transcript
    }

    @Test
    fun `no transcript is read back as none`() = runTest {
        storeAndRead(null) shouldBeEqualTo null
    }

    private suspend fun storeAndRead(transcript: VoiceTranscript?): VoiceTranscript? {
        val message = randomMessage(
            attachments = listOf(randomAttachment(type = "voiceRecording", voiceTranscript = transcript)),
            replyTo = null,
            poll = null,
        )
        val messageDao = database.messageDao()
        messageDao.insert(message.toEntity())
        return messageDao.select(message.id)!!.attachments.single().toModel().voiceTranscript
    }
}
