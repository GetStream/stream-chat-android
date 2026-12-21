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

package io.getstream.chat.android.ui.feature.messages.list.adapter.view.internal

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptError
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.ui.ChatUI
import io.getstream.chat.android.ui.PaparazziViewTest
import io.getstream.chat.android.ui.R
import io.getstream.chat.android.ui.common.utils.extensions.transcriptPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

internal class VoiceTranscriptViewTest : PaparazziViewTest() {

    override val deviceConfig = DeviceConfig.PIXEL_2

    override val paparazzi = Paparazzi(deviceConfig = deviceConfig)

    @Test
    fun `transcript states`() {
        snapshotColumn { context ->
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(ContextCompat.getColor(context, R.color.stream_ui_white))
                listOf(
                    VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = "Running late, see you at 8."),
                    VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = LongTranscript),
                    VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = ""),
                    VoiceTranscript(status = VoiceTranscriptStatus.FAILED, error = VoiceTranscriptError.UNAVAILABLE),
                ).forEach { addView(transcriptView(context, it)) }
            }
        }
    }

    @Test
    fun `a transcript that fits shows in full`() {
        val view = transcriptView(paparazzi.context, Completed("Running late."))

        assertTrue(view.isVisible)
        assertEquals("Running late.", view.findViewById<TextView>(R.id.transcriptText).text)
        assertFalse(view.findViewById<View>(R.id.viewFullTranscript).isVisible)
    }

    @Test
    fun `a transcript shows without the whitespace around it`() {
        val view = transcriptView(paparazzi.context, Completed(" Running late.\n"))

        assertEquals("Running late.", view.findViewById<TextView>(R.id.transcriptText).text.toString())
    }

    @Test
    fun `a long transcript shows its start and a link to the full text`() {
        val view = transcriptView(paparazzi.context, Completed(LongTranscript))

        assertEquals(
            LongTranscript.transcriptPreview(),
            view.findViewById<TextView>(R.id.transcriptText).text,
        )
        assertTrue(view.findViewById<View>(R.id.viewFullTranscript).isVisible)
    }

    @Test
    fun `a transcript is cut at the character limit set in ChatUI`() {
        val defaultLimit = ChatUI.voiceTranscriptCharacterLimit
        ChatUI.voiceTranscriptCharacterLimit = 9
        try {
            val view = transcriptView(paparazzi.context, Completed("Running late again."))

            assertEquals("Running\u2026", view.findViewById<TextView>(R.id.transcriptText).text)
            assertTrue(view.findViewById<View>(R.id.viewFullTranscript).isVisible)
        } finally {
            ChatUI.voiceTranscriptCharacterLimit = defaultLimit
        }
    }

    @Test
    fun `transcribe link and transcribing`() {
        snapshotColumn { context ->
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(ContextCompat.getColor(context, R.color.stream_ui_white))
                addView(transcriptView(context, null, onTranscribe = {}))
                addView(transcriptView(context, VoiceTranscript(status = VoiceTranscriptStatus.PENDING)))
            }
        }
    }

    @Test
    fun `a pending transcript shows that it is transcribing`() {
        val view = transcriptView(paparazzi.context, VoiceTranscript(status = VoiceTranscriptStatus.PENDING))

        assertTrue(view.isVisible)
        assertEquals("Transcribing\u2026", view.findViewById<TextView>(R.id.headerLabel).text)
        assertTrue(view.findViewById<ShimmerTextView>(R.id.headerLabel).isShimmering)
        assertFalse(view.findViewById<View>(R.id.transcribeLink).isVisible)
    }

    @Test
    fun `the transcribe link requests a transcript`() {
        var requests = 0
        val view = transcriptView(paparazzi.context, null, onTranscribe = { requests++ })

        val link = view.findViewById<View>(R.id.transcribeLink)
        assertTrue(link.isVisible)
        link.performClick()

        assertEquals(1, requests)
    }

    @Test
    fun `no transcribe link when the transcript exists`() {
        val view = transcriptView(paparazzi.context, Completed("Running late."), onTranscribe = {})

        assertFalse(view.findViewById<View>(R.id.transcribeLink).isVisible)
        assertFalse(view.findViewById<ShimmerTextView>(R.id.headerLabel).isShimmering)
    }

    @Test
    fun `transcribeAction is given only for a stored message the user can transcribe`() {
        val stored = Message(id = "m", type = MessageType.REGULAR, syncStatus = SyncStatus.COMPLETED)

        assertNotNull(stored.transcribeAction(canTranscribe = true))
        assertNotNull(stored.copy(type = MessageType.REPLY).transcribeAction(canTranscribe = true))
        assertNull(stored.transcribeAction(canTranscribe = false))
        assertNull(stored.copy(syncStatus = SyncStatus.SYNC_NEEDED).transcribeAction(canTranscribe = true))
        assertNull(stored.copy(type = MessageType.EPHEMERAL).transcribeAction(canTranscribe = true))
        assertNull(stored.copy(deletedAt = Date()).transcribeAction(canTranscribe = true))
    }

    @Test
    fun `no transcript and no way to request one shows nothing`() {
        val view = transcriptView(paparazzi.context, null)

        assertFalse(view.isVisible)
    }

    @Test
    fun `a failed transcript shows it is unavailable`() {
        val view = transcriptView(
            paparazzi.context,
            VoiceTranscript(status = VoiceTranscriptStatus.FAILED, error = VoiceTranscriptError.TOO_LARGE),
        )

        assertEquals("Transcript unavailable", view.findViewById<TextView>(R.id.headerLabel).text)
        assertFalse(view.findViewById<View>(R.id.transcriptText).isVisible)
    }

    @Test
    fun `an empty transcript shows that no speech was detected`() {
        val view = transcriptView(paparazzi.context, Completed(" "))

        assertEquals("No speech detected", view.findViewById<TextView>(R.id.headerLabel).text)
    }

    @Test
    fun `a transcript takes its colors from the message style`() {
        val colors = VoiceTranscriptColors(text = Color.WHITE, link = Color.YELLOW)
        val view = VoiceTranscriptView(paparazzi.context).apply { setTranscript(Completed(LongTranscript), colors = colors) }

        assertEquals(Color.WHITE, view.findViewById<TextView>(R.id.transcriptText).currentTextColor)
        assertEquals(Color.WHITE, view.findViewById<TextView>(R.id.headerLabel).currentTextColor)
        assertEquals(Color.YELLOW, view.findViewById<TextView>(R.id.viewFullTranscript).currentTextColor)
    }

    @Test
    fun `the transcribe link takes the link color of the message style`() {
        val view = VoiceTranscriptView(paparazzi.context).apply {
            setTranscript(null, onTranscribe = {}, colors = VoiceTranscriptColors(link = Color.YELLOW))
        }

        assertEquals(Color.YELLOW, view.findViewById<TextView>(R.id.transcribeLabel).currentTextColor)
    }

    private fun transcriptView(
        context: Context,
        transcript: VoiceTranscript?,
        onTranscribe: (() -> Unit)? = null,
    ) = VoiceTranscriptView(context).apply {
        setTranscript(transcript, onTranscribe)
    }

    private companion object {
        @Suppress("TestFunctionName")
        fun Completed(text: String) = VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = text)

        val LongTranscript = (
            "Quick update on the Friday brief: I moved the review to 3pm and added the pricing section. "
            ).repeat(6).trim()
    }
}
