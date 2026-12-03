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

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.test.MockedChatClientTest
import io.getstream.chat.android.compose.ui.theme.ChatComponentFactory
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.DefaultChatComponentFactory
import io.getstream.chat.android.compose.ui.theme.FullTranscriptSheetParams
import io.getstream.chat.android.compose.ui.theme.VoiceTranscriptContentParams
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptError
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.ui.common.state.messages.list.AudioPlayerState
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
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = "Running late."))

        composeTestRule.onNodeWithText("Running late.").assertIsDisplayed()
        composeTestRule.onNodeWithText(VIEW_FULL).assertDoesNotExist()
    }

    @Test
    fun `a transcript shows without the whitespace around it`() {
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = " Running late.\n"))

        composeTestRule.onNodeWithText("Running late.").assertIsDisplayed()
    }

    @Test
    fun `a long transcript shows its start and opens in full in a sheet`() {
        val text = "word ".repeat(100).trim()
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = text))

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
                    if (showMessage) {
                        VoiceRecording(
                            VoiceTranscript(
                                status = VoiceTranscriptStatus.COMPLETED,
                                text = text,
                            ),
                        )
                    }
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
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = ""))

        composeTestRule.onNodeWithText("No speech detected").assertIsDisplayed()
    }

    @Test
    fun `a pending transcript shows that it is on its way`() {
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.PENDING))

        composeTestRule.onNodeWithText("Transcribing…").assertIsDisplayed()
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
    }

    @Test
    fun `a transcript with an unknown status shows its text`() {
        setContent(VoiceTranscript(status = VoiceTranscriptStatus("processing"), text = "Running late."))

        composeTestRule.onNodeWithText("Running late.").assertIsDisplayed()
    }

    @Test
    fun `a failed transcript shows it is unavailable`() {
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.FAILED, error = VoiceTranscriptError.UNAVAILABLE))

        composeTestRule.onNodeWithText("Transcript unavailable").assertIsDisplayed()
    }

    @Test
    fun `the transcript slot replaces the transcript under the player`() {
        val factory = object : ChatComponentFactory {
            @Composable
            override fun VoiceTranscriptContent(params: VoiceTranscriptContentParams) {
                Text("Custom: ${params.transcript.text}")
            }
        }

        setContent(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = "Running late."), factory)

        composeTestRule.onNodeWithText("Custom: Running late.").assertIsDisplayed()
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
    }

    @Test
    fun `the sheet slot replaces the full transcript sheet`() {
        val text = "word ".repeat(100).trim()
        val factory = object : ChatComponentFactory {
            @Composable
            override fun FullTranscriptSheet(params: FullTranscriptSheetParams) {
                Text("Custom sheet: ${params.text.length}")
            }
        }
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = text), factory)

        composeTestRule.onNodeWithText(VIEW_FULL).performClick()

        composeTestRule.onNodeWithText("Custom sheet: ${text.length}").assertIsDisplayed()
        composeTestRule.onNodeWithText(text).assertDoesNotExist()
    }

    private fun setContent(
        transcript: VoiceTranscript,
        componentFactory: ChatComponentFactory = DefaultChatComponentFactory(),
    ) {
        composeTestRule.setContent {
            ChatTheme(componentFactory = componentFactory) {
                VoiceRecording(transcript)
            }
        }
    }

    @Composable
    private fun VoiceRecording(transcript: VoiceTranscript) {
        AudioRecordAttachmentContentItem(
            attachment = Attachment(type = AttachmentType.AUDIO_RECORDING, voiceTranscript = transcript),
            playerState = AudioPlayerState(getRecordingUri = Attachment::assetUrl),
        )
    }

    private companion object {
        const val TITLE = "Transcript"
        const val VIEW_FULL = "View full transcript"
    }
}
