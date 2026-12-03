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

package io.getstream.chat.android.compose.ui.channel.attachments

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.util.LocalStreamImageLoader
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.common.state.channel.attachments.ChannelAttachmentsViewState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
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
internal class ChannelMediaAttachmentsItemTest : MockedChatClientTest {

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

    @Before
    fun prepare() {
        whenever(mockClientState.connectionState) doReturn MutableStateFlow(ConnectionState.Connected)
    }

    @Test
    fun `image with only a thumb url loads the thumb url`() {
        renderItem(Attachment(type = AttachmentType.IMAGE, thumbUrl = ThumbUrl))

        assertRequested(ThumbUrl)
    }

    @Test
    fun `image with an asset url and a thumb url loads the asset url`() {
        renderItem(Attachment(type = AttachmentType.IMAGE, assetUrl = AssetUrl, thumbUrl = ThumbUrl))

        assertRequested(AssetUrl)
        assertFalse(ThumbUrl in requestedData)
    }

    @Test
    fun `image with an image url and a thumb url loads the image url`() {
        renderItem(Attachment(type = AttachmentType.IMAGE, imageUrl = ImageUrl, thumbUrl = ThumbUrl))

        assertRequested(ImageUrl)
        assertFalse(ThumbUrl in requestedData)
    }

    private fun renderItem(attachment: Attachment) {
        val message = Message(id = "message-id", user = User(id = "user-id", name = "User"))
        composeTestRule.setContent {
            ChatTheme {
                CompositionLocalProvider(LocalStreamImageLoader provides imageLoader) {
                    ChannelMediaAttachmentsItem(
                        modifier = Modifier.size(100.dp),
                        item = ChannelAttachmentsViewState.Content.Item(message = message, attachment = attachment),
                        onClick = {},
                    )
                }
            }
        }
    }

    /**
     * Waits until [url] is requested. The user avatar uses the same image loader, so other requests are ignored.
     */
    private fun assertRequested(url: String) {
        runCatching { composeTestRule.waitUntil(timeoutMillis = 5_000) { url in requestedData } }
        assertTrue("Expected a request for $url, got $requestedData", url in requestedData)
    }

    private companion object {
        const val ImageUrl = "https://example.com/image.png"
        const val AssetUrl = "https://example.com/asset.png"
        const val ThumbUrl = "https://example.com/thumb.png"
    }
}
