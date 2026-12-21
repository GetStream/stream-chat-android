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

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.isVisible
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.getstream.chat.android.client.audio.AudioPlayer
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.ui.PaparazziViewTest
import io.getstream.chat.android.ui.R
import io.getstream.chat.android.ui.feature.messages.common.AudioRecordPlayerViewStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * How the voice note views bind transcripts when a message is bound again: recycled to another message, or updated.
 */
internal class VoiceNoteBindingTest : PaparazziViewTest() {

    override val deviceConfig = DeviceConfig.PIXEL_2

    override val paparazzi = Paparazzi(deviceConfig = deviceConfig)

    private val audioPlayer: AudioPlayer = mock()

    @Before
    fun setUpAudioPlayer() {
        whenever(mockChatClient.audioPlayer) doReturn audioPlayer
    }

    @Test
    fun `a recycled file attachments view requests the transcript of the message it shows`() {
        var firstRequests = 0
        var secondRequests = 0
        val view = FileAttachmentsView(paparazzi.context)

        view.setAttachments(listOf(Recording), onTranscribe = { firstRequests++ })
        view.setAttachments(listOf(Recording), onTranscribe = { secondRequests++ })
        view.layOut()
        view.findViewById<View>(R.id.transcribeLink).performClick()

        assertEquals(0, firstRequests)
        assertEquals(1, secondRequests)
    }

    @Test
    fun `a file attachments view first bound without a transcribe action shows the link once it has one`() {
        val view = FileAttachmentsView(paparazzi.context)

        view.setAttachments(listOf(Recording), onTranscribe = null)
        view.setAttachments(listOf(Recording), onTranscribe = {})
        view.layOut()

        assertTrue(view.findViewById<View>(R.id.transcribeLink).isVisible)
    }

    @Test
    fun `a change of the transcripts keeps the player of the recording`() {
        val view = AudioRecordingAttachmentsGroupView(paparazzi.context)
        view.showAudioAttachments(listOf(Recording), onTranscribe = {})
        val player = view.getChildAt(0)

        view.showAudioAttachments(listOf(Recording.copy(voiceTranscript = Pending)), onTranscribe = {})

        assertSame(player, view.getChildAt(0))
        assertEquals("Transcribing…", view.findViewById<TextView>(R.id.headerLabel).text)
        verify(audioPlayer, never()).resetAudio(any())
    }

    @Test
    fun `a recording signed again keeps its player and plays and clicks with the new attachment`() {
        val signed = Recording.copy(assetUrl = "https://example.com/recording.aac?Expires=1&Signature=old")
        val resigned = signed.copy(
            assetUrl = "https://example.com/recording.aac?Expires=2&Signature=new",
            voiceTranscript = Pending,
        )
        val clicked = mutableListOf<Attachment>()
        val view = AudioRecordingAttachmentsGroupView(paparazzi.context)
        view.attachmentClickListener = AttachmentClickListener(clicked::add)
        view.showAudioAttachments(listOf(signed), onTranscribe = {})
        val player = view.getChildAt(0)

        view.showAudioAttachments(listOf(resigned), onTranscribe = {})
        player.findViewById<View>(R.id.playButton).performClick()
        view.performClick()

        assertSame(player, view.getChildAt(0))
        assertEquals(listOf(resigned), clicked)
        verify(audioPlayer, never()).resetAudio(any())
        verify(audioPlayer).play(eq(resigned.assetUrl!!), any())
    }

    @Test
    fun `restyling a playing recording keeps its pause icon`() {
        val style = AudioRecordPlayerViewStyle(paparazzi.context, null)
        val view = AudioRecordingAttachmentsGroupView(paparazzi.context)
        view.showAudioAttachments(listOf(Recording), onTranscribe = {})
        val player = view.getChildAt(0) as AudioRecordPlayerView
        player.setPlaying()

        view.showAudioAttachments(listOf(Recording.copy(voiceTranscript = Pending)), onTranscribe = {})
        view.setStyle(style)

        val icon = player.findViewById<ImageView>(R.id.playButton).drawable.render()
        assertTrue(icon.sameAs(style.tintedPauseIconDrawable!!.render()))
        assertFalse(icon.sameAs(style.tintedPlayIconDrawable!!.render()))
    }

    @Test
    fun `another recording replaces the player`() {
        val view = AudioRecordingAttachmentsGroupView(paparazzi.context)
        view.showAudioAttachments(listOf(Recording))
        val player = view.getChildAt(0)

        view.showAudioAttachments(listOf(Recording.copy(assetUrl = "https://example.com/other.aac")))

        assertTrue(player !== view.getChildAt(0))
        verify(audioPlayer).resetAudio(any())
    }

    private fun Drawable.render(): Bitmap = toBitmap(ICON_SIZE, ICON_SIZE)

    private fun ViewGroup.layOut() {
        measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private companion object {
        const val WIDTH = 1080
        const val ICON_SIZE = 48

        val Recording = Attachment(
            type = AttachmentType.AUDIO_RECORDING,
            assetUrl = "https://example.com/recording.aac",
        )

        val Pending = VoiceTranscript(status = VoiceTranscriptStatus.PENDING)
    }
}
