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

package io.getstream.chat.android.ui.feature.messages.composer.internal

import android.content.Context
import android.net.Uri
import io.getstream.chat.android.client.extensions.EXTRA_DURATION
import io.getstream.chat.android.client.extensions.duration
import io.getstream.chat.android.ui.common.helper.internal.AttachmentStorageHelper.Companion.EXTRA_SOURCE_URI
import io.getstream.chat.android.ui.common.state.messages.composer.AttachmentMetaData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.io.File

internal class AttachmentMetaDataMapperTest {

    private val context = mock<Context>()
    private val uriString = "content://media/external/video/1"
    private val uri = mock<Uri> { on { toString() } doReturn uriString }
    private val file = File("clip.mp4")

    @Test
    fun `toAttachment stores the video length as the duration`() {
        val meta = videoMetaData().apply { videoLength = 3 }

        val attachment = meta.toAttachment(context)!!

        assertEquals(3f, attachment.duration)
        assertSame(file, attachment.upload)
    }

    @Test
    fun `toAttachment without a video length does not add a duration`() {
        val attachment = videoMetaData().toAttachment(context)!!

        assertFalse(attachment.extraData.containsKey(EXTRA_DURATION))
    }

    @Test
    fun `toAttachment keeps the metadata extraData alongside the source URI`() {
        val meta = videoMetaData(extraData = mapOf("custom_key" to "custom_value"))

        val extra = meta.toAttachment(context)!!.extraData

        assertEquals("custom_value", extra["custom_key"])
        assertEquals(uriString, extra[EXTRA_SOURCE_URI])
    }

    private fun videoMetaData(extraData: Map<String, Any> = emptyMap()) = AttachmentMetaData(
        uri = uri,
        type = "video",
        mimeType = "video/mp4",
        title = "clip.mp4",
        file = file,
        extraData = extraData,
    )
}
