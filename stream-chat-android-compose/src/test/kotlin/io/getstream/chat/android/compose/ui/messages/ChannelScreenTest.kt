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

package io.getstream.chat.android.compose.ui.messages

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.viewmodel.messages.ChannelViewModelFactory
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.randomCID
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.whenever
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class ChannelScreenTest : MockedChatClientTest {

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
                ChannelScreen(modifier = Modifier.testTag("CustomRoot"))
            }
        }

        composeTestRule.onNodeWithTag("CustomRoot").assertExists()
    }

    @Test
    @UiThread
    fun `initial state`() {
        composeTestRule.setContent {
            ChatTheme {
                ChannelScreen()
            }
        }

        composeTestRule.onNodeWithText("Channel without name").assertExists()
        composeTestRule.onNodeWithText("0 Members").assertExists()
    }

    @Test
    @UiThread
    fun `renders when a screen reader moves entry focus to the composer`() {
        setTouchExplorationEnabled(true)

        composeTestRule.setContent {
            ChatTheme {
                ChannelScreen()
            }
        }
        // Advance past the entry-focus window so the re-apply loop settles.
        composeTestRule.mainClock.advanceTimeBy(EntryFocusWindowElapsedMs)

        composeTestRule.onNodeWithText("Channel without name").assertExists()
    }

    private fun setTouchExplorationEnabled(enabled: Boolean) {
        val manager = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService<AccessibilityManager>()!!
        Shadows.shadowOf(manager).setTouchExplorationEnabled(enabled)
    }
}

private const val EntryFocusWindowElapsedMs = 2_100L

@Composable
private fun ChannelScreen(modifier: Modifier = Modifier) {
    ChannelScreen(
        viewModelFactory = ChannelViewModelFactory(
            context = ApplicationProvider.getApplicationContext(),
            channelId = randomCID(),
        ),
        modifier = modifier,
    )
}
