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

package io.getstream.chat.android.compose.ui.attachments.preview

import android.content.Intent
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.previewdata.PreviewUserData
import io.getstream.chat.android.test.TestCall
import io.getstream.chat.android.ui.common.images.resizing.NoOpStreamCdnImageResizer
import io.getstream.chat.android.ui.common.images.resizing.StreamCdnImageResizer
import io.getstream.chat.android.ui.common.images.resizing.StreamCdnImageResizing
import io.getstream.result.Result
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config
import java.util.Collections

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class MediaGalleryPreviewActivityResizerTest : MockedChatClientTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val requestedData = Collections.synchronizedList(mutableListOf<Any>())

    private val imageLoader = ImageLoader.Builder(ApplicationProvider.getApplicationContext())
        .components {
            add(
                object : Interceptor {
                    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                        requestedData.add(chain.request.data)
                        return ErrorResult(image = null, request = chain.request, throwable = IllegalStateException())
                    }
                },
            )
        }
        .build()

    private val message = Message(
        id = "message-id",
        cid = "messaging:channel-id",
        user = PreviewUserData.user1,
        attachments = listOf(Attachment(type = AttachmentType.IMAGE, imageUrl = OriginalUrl)),
    )

    @Before
    fun prepare() {
        whenever(mockClientState.connectionState) doReturn MutableStateFlow(ConnectionState.Connected)
        whenever(mockChatClient.getMessage(message.id)) doReturn TestCall(Result.Success(message))
    }

    @After
    fun clearInjector() {
        MediaGalleryInjector.imageLoader = null
        MediaGalleryInjector.streamCdnImageResizer = null
    }

    @Test
    fun `opt-out survives the injector being emptied by process death`() {
        MediaGalleryInjector.install(imageLoader, NoOpStreamCdnImageResizer)
        val intent = createIntent()
        MediaGalleryInjector.streamCdnImageResizer = null

        launchAndAwaitRequest(intent)

        assertEquals(listOf(OriginalUrl), requestedData.distinct())
    }

    @Test
    fun `default resizer applies when nothing was installed`() {
        MediaGalleryInjector.imageLoader = imageLoader
        MediaGalleryInjector.streamCdnImageResizer = null
        val intent = createIntent()

        launchAndAwaitRequest(intent)

        val requested = requestedData.distinct().single() as String
        assertTrue("Expected a resized URL, got $requested", requested != OriginalUrl && requested.startsWith(OriginalUrl))
    }

    @Test
    fun `installed resizer wins over the opt-out flag`() {
        MediaGalleryInjector.install(imageLoader, NoOpStreamCdnImageResizer)
        val intent = createIntent()
        MediaGalleryInjector.streamCdnImageResizer = StreamCdnImageResizer { "$it&custom=1" }

        launchAndAwaitRequest(intent)

        assertEquals(listOf("$OriginalUrl&custom=1"), requestedData.distinct())
    }

    private fun createIntent(): Intent = MediaGalleryPreviewContract().createIntent(
        context = ApplicationProvider.getApplicationContext(),
        input = MediaGalleryPreviewContract.Input(
            message = message,
            videoThumbnailsEnabled = true,
            streamCdnImageResizing = StreamCdnImageResizing.defaultStreamCdnImageResizing(),
        ),
    )

    private fun launchAndAwaitRequest(intent: Intent) {
        ActivityScenario.launch<MediaGalleryPreviewActivity>(intent).use {
            runCatching { composeTestRule.waitUntil(timeoutMillis = 5_000) { requestedData.isNotEmpty() } }
            composeTestRule.waitForIdle()
        }
    }

    private companion object {
        const val OriginalUrl = "https://us-east.stream-io-cdn.com/1/images/IMAGE_NAME.jpg?oh=4000&ow=4000"
    }
}
