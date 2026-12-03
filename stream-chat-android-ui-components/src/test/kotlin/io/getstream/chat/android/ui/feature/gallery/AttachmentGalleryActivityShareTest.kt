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

package io.getstream.chat.android.ui.feature.gallery

import android.os.Looper
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.ChatUI
import io.getstream.chat.android.ui.R
import io.getstream.chat.android.ui.common.images.StreamImageLoaderFactory
import io.getstream.chat.android.ui.common.images.internal.CDNImageInterceptor
import io.getstream.chat.android.ui.common.images.internal.StreamCoil
import io.getstream.chat.android.ui.feature.gallery.internal.AttachmentGalleryRepository
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Collections
import java.util.Date

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class AttachmentGalleryActivityShareTest : MockedChatClientTest {

    /**
     * Data of the requests without a view target. Sharing loads the image as a bitmap with no target,
     * while the gallery page and the avatars load into views, so those are left out.
     */
    private val sharedData = Collections.synchronizedList(mutableListOf<Any>())

    private var scenario: ActivityScenario<AttachmentGalleryActivity>? = null

    @Before
    fun setUp() {
        ChatUI.appContext = ApplicationProvider.getApplicationContext()
        StreamCoil.setImageLoader(
            SingletonImageLoader.Factory { context ->
                ImageLoader.Builder(context)
                    .components {
                        add(
                            object : Interceptor {
                                override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                                    if (chain.request.target == null) {
                                        sharedData.add(chain.request.data)
                                    }
                                    return ErrorResult(
                                        image = null,
                                        request = chain.request,
                                        throwable = IllegalStateException(),
                                    )
                                }
                            },
                        )
                    }
                    .build()
            },
        )
    }

    @After
    fun cleanUp() {
        scenario?.close()
        AttachmentGalleryRepository.setAttachmentGalleryItems(emptyList())
        // Same factory as the default one in StreamCoil.
        StreamCoil.setImageLoader(StreamImageLoaderFactory(listOf(CDNImageInterceptor())))
    }

    @Test
    fun `sharing an image with only an asset url loads the asset url`() {
        share(Attachment(type = AttachmentType.IMAGE, assetUrl = AssetUrl, thumbUrl = ThumbUrl))

        awaitShared(AssetUrl)
        assertTrue("Expected a share request for $AssetUrl, got $sharedData", AssetUrl in sharedData)
        assertFalse(ThumbUrl in sharedData)
    }

    @Test
    fun `sharing an image with only a thumb url does not load the thumb url`() {
        share(Attachment(type = AttachmentType.IMAGE, thumbUrl = ThumbUrl))

        awaitShared(ThumbUrl)
        assertFalse("Expected no share request for $ThumbUrl, got $sharedData", ThumbUrl in sharedData)
    }

    private fun share(attachment: Attachment) {
        AttachmentGalleryRepository.setAttachmentGalleryItems(
            listOf(
                AttachmentGalleryItem(
                    attachment = attachment,
                    user = User(id = "user-id"),
                    createdAt = Date(),
                    messageId = "message-id",
                    cid = "messaging:channel-id",
                    isMine = false,
                ),
            ),
        )
        val intent = AttachmentGalleryActivity.createIntent(ApplicationProvider.getApplicationContext(), 0)
        scenario = ActivityScenario.launch<AttachmentGalleryActivity>(intent)
        scenario?.onActivity { activity ->
            shadowOf(Looper.getMainLooper()).idle()
            activity.findViewById<View>(R.id.shareMediaButton).performClick()
        }
    }

    private fun awaitShared(url: String) {
        val deadline = System.currentTimeMillis() + 3_000
        while (url !in sharedData && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private companion object {
        const val AssetUrl = "https://example.com/asset.png"
        const val ThumbUrl = "https://example.com/thumb.png"
    }
}
