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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import io.getstream.chat.android.compose.ui.PIXEL_2_HDPI
import io.getstream.chat.android.compose.ui.PaparazziComposeTest
import io.getstream.chat.android.compose.ui.components.messages.GiphyMessageContent
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.previewdata.PreviewAttachmentData
import io.getstream.chat.android.ui.common.state.messages.list.AudioPlayerState
import org.junit.Rule
import org.junit.Test

internal class AttachmentsContentTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(
        deviceConfig = PIXEL_2_HDPI,
        renderingMode = SessionParams.RenderingMode.SHRINK,
    )

    @Test
    fun `file attachment content`() {
        snapshotWithDarkMode {
            Column {
                FileAttachmentContent(isMine = true)
                FileAttachmentContent(isMine = false)
            }
        }
    }

    @Test
    fun `link attachment content`() {
        snapshotWithDarkMode {
            LinkAttachmentContent(howMany = 1)
        }
    }

    @Test
    fun `compact link attachment content`() {
        snapshotWithDarkMode {
            LinkAttachmentContent(howMany = 2)
        }
    }

    @Test
    fun `file upload content`() {
        snapshotWithDarkModeRow {
            FileAttachmentContent(isMine = true, isUploading = true)
        }
    }

    @Test
    fun `giphy attachment content`() {
        snapshotWithDarkModeRow {
            GiphyAttachmentContent()
        }
    }

    @Test
    fun `giphy attachment content non-interactive`() {
        snapshotWithDarkModeRow {
            GiphyAttachmentContent(interactive = false)
        }
    }

    @Test
    fun `giphy attachment content blank title`() {
        snapshotWithDarkModeRow {
            GiphyAttachmentContent(title = "")
        }
    }

    @Test
    fun `giphy message content`() {
        snapshotWithDarkMode {
            GiphyMessageContent()
        }
    }

    @Test
    fun `single media attachment content`() {
        snapshotWithDarkModeRow {
            SingleMediaAttachmentContent()
        }
    }

    @Test
    fun `multiple media attachment content`() {
        snapshotWithDarkModeRow {
            MultipleMediaAttachmentContent()
        }
    }

    @Test
    fun `file attachment content with an audio file`() {
        snapshotWithDarkMode {
            Column {
                FileAttachmentContentWithAudio(isMine = false)
                FileAttachmentContentWithAudio(isMine = true)
            }
        }
    }

    @Test
    fun `audio attachment content`() {
        snapshotWithDarkMode {
            Column {
                AudioAttachmentContentItemIdle()
                AudioAttachmentContentItemPlayback()
            }
        }
    }

    @Test
    fun `audio attachment upload content`() {
        snapshotWithDarkMode {
            AudioAttachmentContentItemUploading()
        }
    }

    @Test
    fun `multiple audio attachment content`() {
        snapshotWithDarkMode {
            AudioAttachmentContentMultiple()
        }
    }

    @Test
    fun `audio record attachment content`() {
        snapshotWithDarkMode {
            AudioRecordAttachmentContentItemPlayback()
        }
    }

    @Test
    fun `audio record transcripts`() {
        snapshotWithDarkMode {
            AudioRecordAttachmentContentItemTranscripts()
        }
    }

    @Test
    fun `audio record transcribing`() {
        snapshotWithDarkMode {
            val recording = PreviewAttachmentData.attachmentAudioRecording1.copy(
                assetUrl = "https://example.com/recording.aac",
                voiceTranscript = VoiceTranscript(status = VoiceTranscriptStatus.PENDING),
            )
            val playerState = AudioPlayerState(getRecordingUri = Attachment::assetUrl)
            Column(verticalArrangement = Arrangement.spacedBy(StreamTokens.spacingXs)) {
                AudioRecordAttachmentContentItem(
                    attachment = recording.copy(voiceTranscript = null),
                    playerState = playerState,
                    onTranscribe = {},
                )
                AudioRecordAttachmentContentItem(attachment = recording, playerState = playerState, isMine = true)
            }
        }
    }

    @Test
    fun `audio record long transcript`() {
        snapshotWithDarkMode {
            AudioRecordAttachmentContentItemLongTranscript()
        }
    }

    @Test
    fun `audio record long transcript in a right to left layout`() {
        snapshotWithDarkMode {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AudioRecordAttachmentContentItemLongTranscript()
            }
        }
    }

    @Test
    fun `audio record short transcript in a right to left layout`() {
        snapshotWithDarkMode {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AudioRecordAttachmentContentItem(
                    attachment = PreviewAttachmentData.attachmentAudioRecording1.copy(
                        assetUrl = "https://example.com/recording.aac",
                        voiceTranscript = VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = "See you at 3pm"),
                    ),
                    playerState = AudioPlayerState(getRecordingUri = Attachment::assetUrl),
                )
            }
        }
    }

    @Test
    fun `audio record upload content`() {
        snapshotWithDarkMode {
            AudioRecordAttachmentContentItemUploading()
        }
    }

    @Test
    fun `audio record reply without caption`() {
        snapshotWithDarkMode {
            AudioRecordAttachmentReplyNoCaptionContent()
        }
    }

    @Test
    fun `audio record reply with caption`() {
        snapshotWithDarkMode {
            AudioRecordAttachmentReplyCaptionContent()
        }
    }

    @Test
    fun `unsupported attachment content`() {
        snapshotWithDarkMode {
            Column {
                UnsupportedAttachmentContent(isMine = true)
                UnsupportedAttachmentContent(isMine = false)
            }
        }
    }
}
