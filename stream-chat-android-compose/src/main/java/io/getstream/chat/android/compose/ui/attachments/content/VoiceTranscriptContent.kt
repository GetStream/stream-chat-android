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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.MessageStyling
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.models.TranscriptLanguage
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus

/** Lines a transcript shows until it is expanded. */
private const val CollapsedLines = 3

/**
 * Whether the transcript has a result to show. A pending one has none, and one with a status this version doesn't know
 * shows its text or error if it carries one.
 */
internal val VoiceTranscript.hasResult: Boolean
    get() = when (status) {
        VoiceTranscriptStatus.PENDING -> false
        VoiceTranscriptStatus.UNKNOWN -> !text.isNullOrBlank() || error != null
        else -> true
    }

/**
 * The transcript of a voice recording, shown under its player: the text, or the reason there is none. Shows nothing
 * for a transcript without a result yet.
 *
 * @param transcript The transcript of the recording.
 * @param isMine Whether the message is from the current user.
 */
@Composable
internal fun VoiceTranscriptContent(
    transcript: VoiceTranscript,
    isMine: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!transcript.hasResult) return
    val text = transcript.text?.takeIf(String::isNotBlank)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = StreamTokens.spacingSm,
                top = StreamTokens.spacing2xs,
                end = StreamTokens.spacingSm,
                bottom = StreamTokens.spacingSm,
            ),
        verticalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        when {
            transcript.error != null || transcript.status == VoiceTranscriptStatus.FAILED -> TranscriptHeader(
                label = stringResource(R.string.stream_compose_voice_transcript_unavailable),
                color = ChatTheme.colors.textSecondary,
            )
            // An empty transcript is the result for a recording without speech, not a missing one.
            text == null -> TranscriptHeader(
                label = stringResource(R.string.stream_compose_voice_transcript_no_speech),
                color = ChatTheme.colors.textSecondary,
            )
            else -> TranscriptText(text = text, color = MessageStyling.textColor(isMine))
        }
    }
}

@Composable
private fun TranscriptText(text: String, color: Color) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflows by remember { mutableStateOf(false) }
    val toggleLabel = stringResource(
        if (expanded) {
            R.string.stream_compose_voice_transcript_collapse
        } else {
            R.string.stream_compose_voice_transcript_expand
        },
    )
    TranscriptHeader(
        label = stringResource(R.string.stream_compose_voice_transcript_title),
        color = color,
        emphasized = true,
        modifier = Modifier.clickable(
            enabled = expanded || overflows,
            onClickLabel = toggleLabel,
            role = Role.Button,
        ) { expanded = !expanded },
    )
    Text(
        text = text,
        style = ChatTheme.typography.metadataDefault,
        color = color,
        maxLines = if (expanded) Int.MAX_VALUE else CollapsedLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
    )
}

@Composable
private fun TranscriptHeader(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        Icon(
            painter = painterResource(R.drawable.stream_design_ic_sparkle),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = if (emphasized) ChatTheme.typography.metadataEmphasis else ChatTheme.typography.metadataDefault,
            color = color,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun VoiceTranscriptContentPreview() {
    ChatTheme {
        Column {
            VoiceTranscriptContent(
                transcript = VoiceTranscript(
                    text = "Quick update on the Friday brief: I moved the review to 3pm and added the pricing " +
                        "section. Can you take another look before then? I'll also send the revised numbers tonight.",
                    languages = listOf(TranscriptLanguage("en")),
                ),
                isMine = false,
            )
            VoiceTranscriptContent(transcript = VoiceTranscript(text = ""), isMine = false)
            VoiceTranscriptContent(
                transcript = VoiceTranscript(error = "unavailable", status = VoiceTranscriptStatus.FAILED),
                isMine = true,
            )
        }
    }
}
