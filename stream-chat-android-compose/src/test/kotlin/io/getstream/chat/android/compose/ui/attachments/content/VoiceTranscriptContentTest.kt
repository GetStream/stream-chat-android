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
import androidx.compose.runtime.CompositionLocalProvider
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
import io.getstream.chat.android.compose.ui.theme.ChatUiConfig
import io.getstream.chat.android.compose.ui.theme.DefaultChatComponentFactory
import io.getstream.chat.android.compose.ui.theme.FullTranscriptSheetParams
import io.getstream.chat.android.compose.ui.theme.MessageListConfig
import io.getstream.chat.android.compose.ui.theme.VoiceTranscriptContentParams
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptError
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.ui.common.state.messages.list.AudioPlayerState
import io.getstream.chat.android.ui.common.utils.extensions.transcriptPreview
import io.getstream.result.call.Call
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config
import java.util.Date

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
    fun `a transcript is cut at the character limit set in the config`() {
        val config = ChatUiConfig(messageList = MessageListConfig(voiceTranscriptCharacterLimit = 9))
        composeTestRule.setContent {
            ChatTheme(config = config) {
                VoiceRecording(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = "Running late again."))
            }
        }

        composeTestRule.onNodeWithText("Running\u2026").assertIsDisplayed()
        composeTestRule.onNodeWithText(VIEW_FULL).assertIsDisplayed()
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
                Text("Custom: ${params.transcript?.text}")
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

    @Test
    fun `a recording without a transcript offers to transcribe it`() {
        var requests = 0
        setContent(transcript = null, onTranscribe = { requests++ })

        composeTestRule.onNodeWithText(TRANSCRIBE).performClick()

        assertEquals(1, requests)
    }

    @Test
    fun `a recording without a transcript shows nothing when the user can't transcribe it`() {
        setContent(transcript = null, onTranscribe = null)

        composeTestRule.onNodeWithText(TRANSCRIBE).assertDoesNotExist()
    }

    @Test
    fun `a recording with a transcript doesn't offer to transcribe it`() {
        setContent(VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = "Running late."), onTranscribe = {})

        composeTestRule.onNodeWithText(TRANSCRIBE).assertDoesNotExist()
    }

    @Test
    fun `in a message list, a stored message can be transcribed`() {
        val call = mock<Call<Message>>()
        whenever(mockChatClient.transcribeMessage(MESSAGE_ID)) doReturn call
        val (onTranscribe) = rememberOnTranscribe(canTranscribe = true, StoredMessage)

        onTranscribe!!.invoke()

        verify(call).enqueue()
    }

    @Test
    fun `a message can't be transcribed outside a message list or before the server stores it`() {
        val outsideList = rememberOnTranscribe(canTranscribe = false, StoredMessage).single()
        assertNull(outsideList)
    }

    @Test
    fun `an unsent, ephemeral or deleted message can't be transcribed`() {
        val onTranscribe = rememberOnTranscribe(
            canTranscribe = true,
            StoredMessage.copy(syncStatus = SyncStatus.IN_PROGRESS),
            StoredMessage.copy(type = MessageType.EPHEMERAL),
            StoredMessage.copy(deletedAt = Date()),
        )

        assertEquals(listOf(null, null, null), onTranscribe)
    }

    private fun rememberOnTranscribe(canTranscribe: Boolean, vararg messages: Message): List<(() -> Unit)?> {
        val onTranscribe = arrayOfNulls<(() -> Unit)?>(messages.size)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalCanTranscribeVoiceMessages provides canTranscribe) {
                messages.forEachIndexed { index, message -> onTranscribe[index] = rememberOnTranscribe(message) }
            }
        }
        composeTestRule.waitForIdle()
        return onTranscribe.toList()
    }

    private fun setContent(
        transcript: VoiceTranscript?,
        componentFactory: ChatComponentFactory = DefaultChatComponentFactory(),
        onTranscribe: (() -> Unit)? = null,
    ) {
        composeTestRule.setContent {
            ChatTheme(componentFactory = componentFactory) {
                VoiceRecording(transcript, onTranscribe)
            }
        }
    }

    @Composable
    private fun VoiceRecording(transcript: VoiceTranscript?, onTranscribe: (() -> Unit)? = null) {
        AudioRecordAttachmentContentItem(
            attachment = Attachment(type = AttachmentType.AUDIO_RECORDING, voiceTranscript = transcript),
            playerState = AudioPlayerState(getRecordingUri = Attachment::assetUrl),
            onTranscribe = onTranscribe,
        )
    }

    private companion object {
        const val TITLE = "Transcript"
        const val VIEW_FULL = "View full transcript"
        const val TRANSCRIBE = "Transcribe"
        const val MESSAGE_ID = "message-id"
        val StoredMessage = Message(id = MESSAGE_ID, type = MessageType.REGULAR, syncStatus = SyncStatus.COMPLETED)
    }
}
