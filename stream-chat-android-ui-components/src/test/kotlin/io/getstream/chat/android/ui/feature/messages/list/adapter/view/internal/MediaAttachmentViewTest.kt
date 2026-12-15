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

import android.app.Activity
import android.os.Looper
import android.widget.FrameLayout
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
import io.getstream.chat.android.ui.ChatUI
import io.getstream.chat.android.ui.common.images.StreamImageLoaderFactory
import io.getstream.chat.android.ui.common.images.internal.CDNImageInterceptor
import io.getstream.chat.android.ui.common.images.internal.StreamCoil
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.util.Collections

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class MediaAttachmentViewTest : MockedChatClientTest {

    private val requestedData = Collections.synchronizedList(mutableListOf<Any>())

    private var activityController: ActivityController<Activity>? = null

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
                                    requestedData.add(chain.request.data)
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
        activityController?.destroy()
        // Same factory as the default one in StreamCoil.
        StreamCoil.setImageLoader(StreamImageLoaderFactory(listOf(CDNImageInterceptor())))
    }

    @Test
    fun `image with only a thumb url loads the thumb url`() {
        show(Attachment(type = AttachmentType.IMAGE, thumbUrl = ThumbUrl))

        assertRequested(ThumbUrl)
    }

    @Test
    fun `image with an image url and a thumb url loads the image url`() {
        show(Attachment(type = AttachmentType.IMAGE, imageUrl = ImageUrl, thumbUrl = ThumbUrl))

        assertRequested(ImageUrl)
        assertFalse(ThumbUrl in requestedData)
    }

    @Test
    fun `image with only an asset url loads the asset url`() {
        show(Attachment(type = AttachmentType.IMAGE, assetUrl = AssetUrl))

        assertRequested(AssetUrl)
    }

    @Test
    fun `image with an asset url and a thumb url loads the asset url`() {
        show(Attachment(type = AttachmentType.IMAGE, assetUrl = AssetUrl, thumbUrl = ThumbUrl))

        assertRequested(AssetUrl)
        assertFalse(ThumbUrl in requestedData)
    }

    private fun show(attachment: Attachment) {
        // Coil only starts a request for a view that is attached to a window and has a size.
        val activity = Robolectric.buildActivity(Activity::class.java).setup()
            .also { activityController = it }
            .get()
        val parent = FrameLayout(activity)
        activity.setContentView(parent)
        val view = MediaAttachmentView(activity)
        parent.addView(view, FrameLayout.LayoutParams(ViewSizePx, ViewSizePx))
        shadowOf(Looper.getMainLooper()).idle()
        view.showAttachment(attachment)
    }

    private fun assertRequested(url: String) {
        val deadline = System.currentTimeMillis() + 5_000
        while (url !in requestedData && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("Expected a request for $url, got $requestedData", url in requestedData)
    }

    private companion object {
        const val ImageUrl = "https://example.com/image.png"
        const val AssetUrl = "https://example.com/asset.png"
        const val ThumbUrl = "https://example.com/thumb.png"
        const val ViewSizePx = 100
    }
}
