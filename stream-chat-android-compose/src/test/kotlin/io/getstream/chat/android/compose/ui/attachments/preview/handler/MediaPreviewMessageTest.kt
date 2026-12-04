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

package io.getstream.chat.android.compose.ui.attachments.preview.handler

import android.app.Activity
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.compose.state.mediagallerypreview.toMediaGalleryPreviewActivityState
import io.getstream.chat.android.compose.state.mediagallerypreview.toMessage
import io.getstream.chat.android.compose.ui.attachments.content.onFileAttachmentContentItemClick
import io.getstream.chat.android.compose.ui.attachments.preview.MediaPreviewActivity
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class MediaPreviewMessageTest {

    private val context: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val message = Message(id = "message-id", cid = "messaging:123", user = User(id = "author-id"))
    private val audio = Attachment(
        type = AttachmentType.AUDIO,
        assetUrl = "https://example.com/notes.m4a",
        mimeType = "audio/mp4",
        title = "notes.m4a",
    )

    @Test
    fun `a file click with a message opens the media preview for that message`() {
        onFileAttachmentContentItemClick(listOf(MediaAttachmentPreviewHandler(context)), audio, message)

        val intent = nextStartedActivity()
        assertEquals(audio.assetUrl, intent.getStringExtra("url"))
        assertEquals("message-id", intent.getStringExtra("message_id"))
        assertEquals("messaging:123", intent.getStringExtra("cid"))
        assertEquals("author-id", intent.getStringExtra("author_id"))
        assertEquals(message, with(MediaPreviewActivity) { intent.toPreviewMessage() })
    }

    @Test
    fun `the media preview keeps that the current user already played the message`() {
        val played = message.copy(
            ownMarks = listOf(MessageMark(MessageMark.TYPE_PLAYED, message.id, "current-user", Date())),
        )

        onFileAttachmentContentItemClick(listOf(MediaAttachmentPreviewHandler(context)), audio, played)

        val restored = with(MediaPreviewActivity) { nextStartedActivity().toPreviewMessage() }
        assertEquals(listOf(MessageMark.TYPE_PLAYED), restored?.ownMarks?.map(MessageMark::type))
    }

    @Test
    fun `a file click without a message opens the media preview without a message`() {
        onFileAttachmentContentItemClick(listOf(MediaAttachmentPreviewHandler(context)), audio)

        val intent = nextStartedActivity()
        assertEquals(audio.assetUrl, intent.getStringExtra("url"))
        assertNull(intent.getStringExtra("message_id"))
        assertNull(with(MediaPreviewActivity) { intent.toPreviewMessage() })
    }

    @Test
    fun `a handler that ignores the message shows its usual preview`() {
        val previewed = mutableListOf<Attachment>()
        val handler = object : AttachmentPreviewHandler {
            override fun canHandle(attachment: Attachment): Boolean = true
            override fun handleAttachmentPreview(attachment: Attachment) {
                previewed += attachment
            }
        }

        onFileAttachmentContentItemClick(listOf(handler), audio, message)

        assertEquals(listOf(audio), previewed)
    }

    @Test
    fun `a handler that wraps the media handler by delegation keeps its override`() {
        val previewed = mutableListOf<Attachment>()
        val wrapper = object : AttachmentPreviewHandler by MediaAttachmentPreviewHandler(context) {
            override fun handleAttachmentPreview(attachment: Attachment) {
                previewed += attachment
            }
        }

        onFileAttachmentContentItemClick(listOf(wrapper), audio, message)

        assertEquals(listOf(audio), previewed)
        assertNull(shadowOf(context).nextStartedActivity)
    }

    @Test
    fun `the gallery keeps the channel of the message`() {
        val restored = message.copy(attachments = listOf(audio)).toMediaGalleryPreviewActivityState().toMessage()

        assertEquals("messaging:123", restored.cid)
        assertEquals(emptyList<MessageMark>(), restored.ownMarks)
    }

    @Test
    fun `the gallery keeps that the current user already played the message`() {
        val played = message.copy(
            attachments = listOf(audio),
            ownMarks = listOf(MessageMark(MessageMark.TYPE_PLAYED, message.id, "current-user", Date())),
        )

        val restored = played.toMediaGalleryPreviewActivityState().toMessage()

        assertEquals(listOf(MessageMark.TYPE_PLAYED), restored.ownMarks.map(MessageMark::type))
    }

    private fun nextStartedActivity(): Intent = requireNotNull(shadowOf(context).nextStartedActivity)
}
