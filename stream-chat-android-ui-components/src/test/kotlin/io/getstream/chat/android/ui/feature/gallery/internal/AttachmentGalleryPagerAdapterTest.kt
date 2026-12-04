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

package io.getstream.chat.android.ui.feature.gallery.internal

import androidx.fragment.app.FragmentActivity
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class AttachmentGalleryPagerAdapterTest {

    private var activityController: ActivityController<FragmentActivity>? = null

    @After
    fun cleanUp() {
        activityController?.destroy()
    }

    @Test
    fun `image page for an image with only a thumb url gets the thumb url`() {
        val page = createImagePage(Attachment(type = AttachmentType.IMAGE, thumbUrl = ThumbUrl))

        assertEquals(ThumbUrl, page.requireArguments().getString(ImageUrlArgument))
    }

    @Test
    fun `image page for an image with an asset url and a thumb url gets the asset url`() {
        val page = createImagePage(Attachment(type = AttachmentType.IMAGE, assetUrl = AssetUrl, thumbUrl = ThumbUrl))

        assertEquals(AssetUrl, page.requireArguments().getString(ImageUrlArgument))
    }

    @Test
    fun `image page for an image with an image url and a thumb url gets the image url`() {
        val page = createImagePage(Attachment(type = AttachmentType.IMAGE, imageUrl = ImageUrl, thumbUrl = ThumbUrl))

        assertEquals(ImageUrl, page.requireArguments().getString(ImageUrlArgument))
    }

    private fun createImagePage(attachment: Attachment): AttachmentGalleryImagePageFragment {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup()
            .also { activityController = it }
            .get()
        val adapter = AttachmentGalleryPagerAdapter(
            fragmentActivity = activity,
            mediaList = listOf(attachment),
            mediaClickListener = {},
        )
        return adapter.createFragment(0) as AttachmentGalleryImagePageFragment
    }

    private companion object {
        const val ImageUrl = "https://example.com/image.png"
        const val AssetUrl = "https://example.com/asset.png"
        const val ThumbUrl = "https://example.com/thumb.png"

        // Argument key used by AttachmentGalleryImagePageFragment.create.
        const val ImageUrlArgument = "image_url"
    }
}
