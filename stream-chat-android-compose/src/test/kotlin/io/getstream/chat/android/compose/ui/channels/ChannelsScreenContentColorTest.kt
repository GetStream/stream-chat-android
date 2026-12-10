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

package io.getstream.chat.android.compose.ui.channels

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChannelListHeaderParams
import io.getstream.chat.android.compose.ui.theme.ChannelListHeaderTrailingContentParams
import io.getstream.chat.android.compose.ui.theme.ChatComponentFactory
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.StreamDesign
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class ChannelsScreenContentColorTest : MockedChatClientTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun prepare() {
        whenever(mockClientState.user) doReturn MutableStateFlow(randomUser())
        whenever(mockClientState.connectionState) doReturn MutableStateFlow(ConnectionState.Connected)
    }

    @Test
    fun `a custom header slot gets the light palette's primary text color`() {
        assertSlotContentColor(isInDarkMode = false, expected = StreamDesign.Colors.default().textPrimary)
    }

    @Test
    fun `a custom header slot gets the dark palette's primary text color`() {
        assertSlotContentColor(isInDarkMode = true, expected = StreamDesign.Colors.defaultDark().textPrimary)
    }

    @Test
    fun `a custom header gets the dark palette's primary text color`() {
        var headerContentColor = Color.Unspecified
        val factory = object : ChatComponentFactory {
            @Composable
            override fun ChannelListHeader(params: ChannelListHeaderParams) {
                headerContentColor = LocalContentColor.current
            }
        }

        assertContentColor(
            factory = factory,
            isInDarkMode = true,
            expected = StreamDesign.Colors.defaultDark().textPrimary,
        ) { headerContentColor }
    }

    private fun assertSlotContentColor(isInDarkMode: Boolean, expected: Color) {
        var slotContentColor = Color.Unspecified
        val factory = object : ChatComponentFactory {
            @Composable
            override fun RowScope.ChannelListHeaderTrailingContent(params: ChannelListHeaderTrailingContentParams) {
                slotContentColor = LocalContentColor.current
            }
        }

        assertContentColor(factory, isInDarkMode, expected) { slotContentColor }
    }

    private fun assertContentColor(
        factory: ChatComponentFactory,
        isInDarkMode: Boolean,
        expected: Color,
        captured: () -> Color,
    ) {
        composeTestRule.setContent {
            ChatTheme(isInDarkMode = isInDarkMode, componentFactory = factory) {
                ChannelsScreen()
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(expected, captured())
    }
}
