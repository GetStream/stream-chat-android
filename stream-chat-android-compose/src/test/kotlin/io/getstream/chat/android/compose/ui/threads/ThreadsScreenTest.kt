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

package io.getstream.chat.android.compose.ui.threads

import androidx.annotation.UiThread
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class ThreadsScreenTest : MockedChatClientTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun prepare() {
        whenever(mockClientState.user) doReturn MutableStateFlow(randomUser())
        whenever(mockClientState.connectionState) doReturn MutableStateFlow(ConnectionState.Connected)
    }

    @Test
    @UiThread
    fun `applies the modifier to the root layout`() {
        composeTestRule.setContent {
            ChatTheme {
                ThreadsScreen(modifier = Modifier.testTag("CustomRoot"))
            }
        }

        composeTestRule.onNodeWithTag("CustomRoot").assertExists()
    }

    @Test
    @UiThread
    fun `with default title`() {
        composeTestRule.setContent {
            ChatTheme {
                ThreadsScreen()
            }
        }

        composeTestRule.onNodeWithText("Threads").assertExists()
        composeTestRule.onNodeWithTag("Stream_ThreadListLoading").assertExists()
    }

    @Test
    @UiThread
    fun `with custom title`() {
        composeTestRule.setContent {
            ChatTheme {
                ThreadsScreen(title = "My Threads")
            }
        }

        composeTestRule.onNodeWithText("My Threads").assertExists()
    }
}
