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

package io.getstream.chat.android.compose.ui.util.extensions.internal

import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import org.junit.Assert.assertEquals
import org.junit.Test

internal class MediaGalleryStartingPageTest {

    private val withImageUrl = Attachment(type = AttachmentType.IMAGE, imageUrl = IMAGE_URL)
    private val thumbOnly = Attachment(type = AttachmentType.IMAGE, thumbUrl = THUMB_URL)
    private val assetOnly = Attachment(type = AttachmentType.IMAGE, assetUrl = ASSET_URL)
    private val attachments = listOf(withImageUrl, thumbOnly, assetOnly)

    @Test
    fun `opens on the tapped thumb-only image`() {
        assertEquals(1, mediaGalleryStartingPage(attachments, thumbOnly.mediaGallerySelectionUrl))
    }

    @Test
    fun `opens on the tapped asset-only image`() {
        assertEquals(2, mediaGalleryStartingPage(attachments, assetOnly.mediaGallerySelectionUrl))
    }

    @Test
    fun `opens on the first page when nothing matches`() {
        assertEquals(0, mediaGalleryStartingPage(attachments, "https://cdn.example.com/other.jpg"))
    }

    @Test
    fun `opens on the first page without a selection`() {
        assertEquals(0, mediaGalleryStartingPage(attachments, null))
    }

    private companion object {
        private const val IMAGE_URL = "https://cdn.example.com/image.jpg"
        private const val THUMB_URL = "https://cdn.example.com/thumb.jpg"
        private const val ASSET_URL = "https://cdn.example.com/asset.jpg"
    }
}
