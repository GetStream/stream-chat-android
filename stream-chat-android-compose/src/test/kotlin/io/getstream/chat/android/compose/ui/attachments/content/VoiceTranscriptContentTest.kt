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

package io.getstream.chat.android.compose.ui.attachments.content

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class VoiceTranscriptContentTest : MockedChatClientTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `a transcript that fits shows in full`() {
        setContent(VoiceTranscript(text = "Running late."))

        composeTestRule.onNodeWithText("Running late.").assertIsDisplayed()
        composeTestRule.onNodeWithText(VIEW_FULL).assertDoesNotExist()
    }

    @Test
    fun `a long transcript shows its start and opens in full in a sheet`() {
        val text = "word ".repeat(100).trim()
        setContent(VoiceTranscript(text = text))

        composeTestRule.onNodeWithText(text).assertDoesNotExist()
        composeTestRule.onNodeWithText(text.transcriptPreview()!!).assertIsDisplayed()

        composeTestRule.onNodeWithText(VIEW_FULL).performClick()

        composeTestRule.onNodeWithText(text).assertExists()
    }

    @Test
    fun `a hosted sheet stays open when its message leaves the composition`() {
        val text = "word ".repeat(100).trim()
        var showMessage by mutableStateOf(true)
        composeTestRule.setContent {
            ChatTheme {
                FullTranscriptSheetHost {
                    if (showMessage) VoiceTranscriptContent(transcript = VoiceTranscript(text = text), isMine = false)
                }
            }
        }

        composeTestRule.onNodeWithText(VIEW_FULL).performClick()
        showMessage = false

        composeTestRule.onNodeWithText(VIEW_FULL).assertDoesNotExist()
        composeTestRule.onNodeWithText(text).assertExists()
    }

    @Test
    fun `an empty transcript shows that no speech was detected`() {
        setContent(VoiceTranscript(text = ""))

        composeTestRule.onNodeWithText("No speech detected").assertIsDisplayed()
    }

    @Test
    fun `a pending transcript shows nothing yet`() {
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.PENDING))

        composeTestRule.onNodeWithText("No speech detected").assertDoesNotExist()
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
    }

    @Test
    fun `a transcript with an unknown status shows its text`() {
        setContent(VoiceTranscript(text = "Running late.", status = VoiceTranscriptStatus.UNKNOWN))

        composeTestRule.onNodeWithText("Running late.").assertIsDisplayed()
    }

    @Test
    fun `a failed transcript shows it is unavailable`() {
        setContent(VoiceTranscript(error = "unavailable", status = VoiceTranscriptStatus.FAILED))

        composeTestRule.onNodeWithText("Transcript unavailable").assertIsDisplayed()
    }

    private fun setContent(transcript: VoiceTranscript) {
        composeTestRule.setContent {
            ChatTheme {
                VoiceTranscriptContent(transcript = transcript, isMine = false)
            }
        }
    }

    private companion object {
        const val TITLE = "Transcript"
        const val VIEW_FULL = "View full transcript"
    }
}
