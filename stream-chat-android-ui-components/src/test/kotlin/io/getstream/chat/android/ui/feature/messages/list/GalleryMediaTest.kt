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

package io.getstream.chat.android.ui.feature.messages.list

import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

internal class GalleryMediaTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("arguments")
    fun `gallery accepts only media it can show`(name: String, attachment: Attachment, expected: Boolean) {
        assertEquals(expected, attachment.isGalleryMedia())
    }

    companion object {
        private const val Url = "https://example.com/file"

        @JvmStatic
        fun arguments() = listOf(
            Arguments.of("image with an image url", Attachment(type = AttachmentType.IMAGE, imageUrl = Url), true),
            Arguments.of("image with only an asset url", Attachment(type = AttachmentType.IMAGE, assetUrl = Url), true),
            Arguments.of("image with only a thumb url", Attachment(type = AttachmentType.IMAGE, thumbUrl = Url), true),
            Arguments.of("image without a url", Attachment(type = AttachmentType.IMAGE), false),
            Arguments.of(
                "image with a link",
                Attachment(type = AttachmentType.IMAGE, thumbUrl = Url, titleLink = Url),
                false,
            ),
            Arguments.of("video with an asset url", Attachment(type = AttachmentType.VIDEO, assetUrl = Url), true),
            Arguments.of("video with only a thumb url", Attachment(type = AttachmentType.VIDEO, thumbUrl = Url), false),
        )
    }
}
