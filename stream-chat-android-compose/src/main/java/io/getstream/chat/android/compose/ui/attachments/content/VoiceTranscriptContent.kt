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

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.components.StreamCardBottomSheet
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.FullTranscriptSheetParams
import io.getstream.chat.android.compose.ui.theme.MessageStyling
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.TranscriptLanguage
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptError
import io.getstream.chat.android.models.VoiceTranscriptStatus
import java.text.BreakIterator

/** Characters, as users see them, of a transcript shown in the bubble before it is cut. */
private const val PreviewLength = 400

/**
 * Whether the transcript has a result to show. A pending one has none, and one with a status this version doesn't know
 * shows its text or error if it carries one.
 */
internal val VoiceTranscript.hasResult: Boolean
    get() = when (status) {
        VoiceTranscriptStatus.PENDING -> false
        VoiceTranscriptStatus.COMPLETED, VoiceTranscriptStatus.FAILED -> true
        else -> !text.isNullOrBlank() || error != null
    }

/** Whether the transcript is on its way. */
internal val VoiceTranscript.isPending: Boolean
    get() = status == VoiceTranscriptStatus.PENDING

/** Whether the transcript has something to show under the player: a result, or that it is on its way. */
internal val VoiceTranscript.isShown: Boolean
    get() = isPending || hasResult

/**
 * Whether the current user can request transcripts of the voice recordings in the messages below, provided by the
 * message list from the channel capabilities. Outside a message list, transcripts can't be requested.
 */
internal val LocalCanTranscribeVoiceMessages = staticCompositionLocalOf { false }

/**
 * The transcript of a voice recording, shown under its player: the text, the reason there is none, or that it is on
 * its way. Without a transcript, a link that requests one when [onTranscribe] is given. Shows nothing otherwise.
 *
 * @param transcript The transcript of the recording, if it has one.
 * @param isMine Whether the message is from the current user.
 * @param onViewFullTranscript Opens the full transcript sheet with the given text.
 * @param onTranscribe Requests a transcript, or null when the current user can't request one.
 */
@Composable
internal fun VoiceTranscriptContent(
    transcript: VoiceTranscript?,
    isMine: Boolean,
    onViewFullTranscript: (String) -> Unit,
    modifier: Modifier = Modifier,
    onTranscribe: (() -> Unit)? = null,
) {
    val showTranscribe = transcript == null && onTranscribe != null
    if (transcript?.isShown != true && !showTranscribe) return
    val text = transcript?.text?.trim()?.takeIf(String::isNotEmpty)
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
            transcript == null -> TranscribeLink(onClick = { onTranscribe?.invoke() })
            transcript.isPending -> TranscribingHeader(color = MessageStyling.textColor(isMine))
            transcript.error != null || transcript.status == VoiceTranscriptStatus.FAILED -> TranscriptHeader(
                label = stringResource(R.string.stream_compose_voice_transcript_unavailable),
                color = ChatTheme.colors.textTertiary,
            )
            // An empty transcript is the result for a recording without speech, not a missing one.
            text == null -> TranscriptHeader(
                label = stringResource(R.string.stream_compose_voice_transcript_no_speech),
                color = ChatTheme.colors.textTertiary,
            )
            else -> TranscriptText(
                text = text,
                color = MessageStyling.textColor(isMine),
                onViewFullTranscript = onViewFullTranscript,
            )
        }
    }
}

/**
 * Requests transcripts of the voice recordings of [message], or null when the current user can't: outside a message
 * list, without the capability, or for a message the server has not stored or doesn't transcribe.
 */
@Composable
internal fun rememberOnTranscribe(message: Message): (() -> Unit)? {
    val canTranscribe = LocalCanTranscribeVoiceMessages.current &&
        message.syncStatus == SyncStatus.COMPLETED &&
        message.deletedAt == null &&
        (message.type == MessageType.REGULAR || message.type == MessageType.REPLY)
    if (!canTranscribe) return null
    val messageId = message.id
    // The client shows the recordings as transcribing until the transcripts arrive, or until the request fails.
    return remember(messageId) { { ChatClient.instance().transcribeMessage(messageId).enqueue() } }
}

/**
 * Opens the full transcript sheet of a [FullTranscriptSheetHost], or null outside one.
 */
internal val LocalOpenFullTranscript = staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * Hosts the full transcript sheet for the [content], so the sheet stays open when the message that opened it leaves
 * the composition, such as a message list item scrolled out of view.
 */
@Composable
internal fun FullTranscriptSheetHost(content: @Composable () -> Unit) {
    var openTranscript by rememberSaveable { mutableStateOf<String?>(null) }
    val open = remember { { text: String -> openTranscript = text } }
    CompositionLocalProvider(LocalOpenFullTranscript provides open, content = content)
    openTranscript?.let { ShowFullTranscriptSheet(text = it, onDismiss = { openTranscript = null }) }
}

/**
 * Returns what opens the full transcript sheet: the one of the enclosing [FullTranscriptSheetHost], or one shown here
 * when there is no host.
 */
@Composable
internal fun rememberOpenFullTranscript(): (String) -> Unit {
    val host = LocalOpenFullTranscript.current
    if (host != null) return host
    var openTranscript by rememberSaveable { mutableStateOf<String?>(null) }
    openTranscript?.let { ShowFullTranscriptSheet(text = it, onDismiss = { openTranscript = null }) }
    return remember { { text: String -> openTranscript = text } }
}

@Composable
private fun ShowFullTranscriptSheet(text: String, onDismiss: () -> Unit) {
    ChatTheme.componentFactory.FullTranscriptSheet(
        params = FullTranscriptSheetParams(text = text, onDismiss = onDismiss),
    )
}

@Composable
private fun TranscriptText(text: String, color: Color, onViewFullTranscript: (String) -> Unit) {
    val preview = remember(text) { text.transcriptPreview() }
    TranscriptHeader(
        label = stringResource(R.string.stream_compose_voice_transcript_title),
        color = color,
        emphasized = true,
    )
    Text(
        text = preview ?: text,
        style = ChatTheme.typography.metadataDefault,
        color = color,
    )
    if (preview != null) {
        Text(
            modifier = Modifier.clickable(role = Role.Button) { onViewFullTranscript(text) },
            text = stringResource(R.string.stream_compose_voice_transcript_view_full),
            style = ChatTheme.typography.metadataDefault,
            color = ChatTheme.colors.chatTextLink,
        )
    }
}

/**
 * The full text of a voice recording transcript, in a sheet.
 *
 * @param text The transcript text.
 * @param onDismiss Called when the sheet is dismissed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FullTranscriptSheet(text: String, onDismiss: () -> Unit) {
    StreamCardBottomSheet(onDismissRequest = onDismiss) {
        Text(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StreamTokens.spacingSm)
                .semantics { heading() },
            text = stringResource(R.string.stream_compose_voice_transcript_title),
            style = ChatTheme.typography.headingSmall,
            color = ChatTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        SelectionContainer {
            Text(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(StreamTokens.spacingMd),
                text = text,
                style = ChatTheme.typography.bodyDefault,
                color = ChatTheme.colors.textPrimary,
            )
        }
    }
}

/**
 * The start of a transcript too long to show in full in the bubble: cut after [PreviewLength] characters as users see
 * them, at the last whole word, and ending with an ellipsis. Null when the transcript fits.
 */
internal fun String.transcriptPreview(): String? {
    val characters = BreakIterator.getCharacterInstance().also { it.setText(this) }
    characters.first()
    // Counts characters as users see them, so an emoji or an accented letter made of several code points counts once.
    val cut = characters.next(PreviewLength)
    if (cut == BreakIterator.DONE || cut == length) return null
    val wordEnd = if (this[cut].isWhitespace()) cut else substring(0, cut).indexOfLast(Char::isWhitespace)
    // A single word longer than the preview is cut mid-word, at a character boundary.
    val end = wordEnd.takeIf { it > 0 } ?: cut
    return substring(0, end).trimEnd() + "\u2026"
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

@Composable
private fun TranscribeLink(onClick: () -> Unit) {
    Row(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        Icon(
            painter = painterResource(R.drawable.stream_design_ic_sparkle),
            contentDescription = null,
            tint = ChatTheme.colors.chatTextLink,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.stream_compose_voice_transcript_transcribe),
            style = ChatTheme.typography.metadataEmphasis,
            color = ChatTheme.colors.chatTextLink,
        )
    }
}

/** "Transcribing..." with a highlight sweeping across the label, in [color]. */
@Composable
internal fun TranscribingHeader(color: Color, modifier: Modifier = Modifier) {
    val baseColor = color.copy(alpha = TranscribingBaseAlpha)
    val sweep by rememberInfiniteTransition(label = "transcribing").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(TranscribingSweepMillis, easing = LinearEasing)),
        label = "sweep",
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StreamTokens.spacing2xs),
    ) {
        Icon(
            painter = painterResource(R.drawable.stream_design_ic_sparkle),
            contentDescription = null,
            tint = baseColor,
            modifier = Modifier.size(16.dp),
        )
        Text(
            modifier = Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    // Read in the draw phase, so the sweep redraws the label without recomposing it.
                    val halfBand = size.width * HighlightHalfWidth
                    val center = -halfBand + sweep * (size.width + 2 * halfBand)
                    drawRect(
                        // Clamped outside the band, so the rest of the label keeps the base opacity.
                        brush = Brush.horizontalGradient(
                            colors = listOf(BaseMask, Color.Black, BaseMask),
                            startX = center - halfBand,
                            endX = center + halfBand,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
            text = stringResource(R.string.stream_compose_voice_transcript_transcribing),
            style = ChatTheme.typography.metadataEmphasis,
            color = color,
        )
    }
}

/** Opacity of the "Transcribing..." label outside the sweeping highlight. */
private const val TranscribingBaseAlpha = 0.4f

private const val TranscribingSweepMillis = 1500

private val BaseMask = Color.Black.copy(alpha = TranscribingBaseAlpha)

/** Half the width of the sweeping highlight, as a fraction of the label width. */
private const val HighlightHalfWidth = 0.2f

@Preview(showBackground = true)
@Composable
private fun VoiceTranscriptContentPreview() {
    ChatTheme {
        Column {
            VoiceTranscriptContent(transcript = null, isMine = false, onViewFullTranscript = {}, onTranscribe = {})
            VoiceTranscriptContent(
                transcript = VoiceTranscript(
                    status = VoiceTranscriptStatus.COMPLETED,
                    text = "Quick update on the Friday brief: I moved the review to 3pm and added the pricing " +
                        "section. Can you take another look before then? I'll also send the revised numbers tonight.",
                    languages = listOf(TranscriptLanguage("en")),
                ),
                isMine = false,
                onViewFullTranscript = {},
            )
            VoiceTranscriptContent(
                transcript = VoiceTranscript(status = VoiceTranscriptStatus.PENDING),
                isMine = false,
                onViewFullTranscript = {},
            )
            VoiceTranscriptContent(
                transcript = VoiceTranscript(
                    status = VoiceTranscriptStatus.COMPLETED,
                    text = "",
                ),
                isMine = false,
                onViewFullTranscript = {},
            )
            VoiceTranscriptContent(
                transcript = VoiceTranscript(
                    status = VoiceTranscriptStatus.FAILED,
                    error = VoiceTranscriptError.UNAVAILABLE,
                ),
                isMine = true,
                onViewFullTranscript = {},
            )
        }
    }
}
