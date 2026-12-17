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

package io.getstream.chat.android.ui.feature.messages.list.adapter.view.internal

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.util.AttributeSet
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import androidx.appcompat.widget.LinearLayoutCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.ui.ChatUI
import io.getstream.chat.android.ui.R
import io.getstream.chat.android.ui.common.utils.extensions.isPending
import io.getstream.chat.android.ui.common.utils.extensions.isShown
import io.getstream.chat.android.ui.common.utils.extensions.isTranscribable
import io.getstream.chat.android.ui.common.utils.extensions.transcriptPreview
import io.getstream.chat.android.ui.databinding.StreamUiVoiceTranscriptBinding
import io.getstream.chat.android.ui.feature.messages.list.MessageListItemStyle
import io.getstream.chat.android.ui.font.TextStyle
import io.getstream.chat.android.ui.font.setTextStyle
import io.getstream.chat.android.ui.utils.extensions.createStreamThemeWrapper
import io.getstream.chat.android.ui.utils.extensions.getFragmentManager
import io.getstream.chat.android.ui.utils.extensions.streamThemeInflater

/**
 * The colors of a transcript, taken from the message style. Null keeps the default color.
 *
 * @param text The color of the transcript and its header.
 * @param link The color of the links to view the full transcript and to request one.
 */
internal data class VoiceTranscriptColors(
    @ColorInt val text: Int? = null,
    @ColorInt val link: Int? = null,
)

/**
 * The transcript colors of a message, from the text and link colors set for the messages of its side.
 */
internal fun MessageListItemStyle?.voiceTranscriptColors(isMine: Boolean): VoiceTranscriptColors =
    VoiceTranscriptColors(text = this?.getStyleTextColor(isMine), link = this?.getStyleLinkTextColor(isMine))

/**
 * The transcript of a voice recording, shown under its player: the text, the reason there is none, or that it is on
 * its way. Without a transcript, a link that requests one when the current user can.
 */
internal class VoiceTranscriptView : LinearLayoutCompat {

    constructor(context: Context) : this(context, null)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(
        context.createStreamThemeWrapper(),
        attrs,
        defStyleAttr,
    )

    private val binding = StreamUiVoiceTranscriptBinding.inflate(streamThemeInflater, this)

    init {
        orientation = VERTICAL
        isVisible = false
        val spacingSmall = resources.getDimensionPixelSize(R.dimen.stream_ui_spacing_small)
        val spacingTiny = resources.getDimensionPixelSize(R.dimen.stream_ui_spacing_tiny)
        setPaddingRelative(spacingSmall, spacingTiny, spacingSmall, spacingSmall)
        binding.transcriptText.setTextStyle(TextStyle())
        binding.viewFullTranscript.setTextStyle(TextStyle())
        binding.transcribeLabel.setTextStyle(TextStyle(style = Typeface.BOLD))
    }

    /**
     * Shows the [transcript] of the recording: its result, or that it is on its way. Without a transcript, a link that
     * requests one when [onTranscribe] is given. Hidden otherwise.
     */
    fun setTranscript(
        transcript: VoiceTranscript?,
        onTranscribe: (() -> Unit)? = null,
        colors: VoiceTranscriptColors = VoiceTranscriptColors(),
    ) {
        val textColor = colors.text ?: ContextCompat.getColor(context, R.color.stream_ui_text_color_primary)
        val linkColor = colors.link ?: ContextCompat.getColor(context, R.color.stream_ui_accent_blue)
        binding.transcriptText.setTextColor(textColor)
        binding.viewFullTranscript.setTextColor(linkColor)
        binding.transcribeLabel.setTextColor(linkColor)
        ImageViewCompat.setImageTintList(binding.transcribeIcon, ColorStateList.valueOf(linkColor))
        val secondaryColor = ContextCompat.getColor(context, R.color.stream_ui_text_color_secondary)
        val showTranscribe = transcript == null && onTranscribe != null
        isVisible = transcript?.isShown == true || showTranscribe
        binding.transcribeLink.isVisible = showTranscribe
        binding.transcribeLink.setOnClickListener(onTranscribe?.let { action -> OnClickListener { action() } })
        binding.header.isVisible = transcript?.isShown == true
        binding.headerLabel.isShimmering = transcript?.isPending == true
        if (transcript == null || !isVisible) {
            showText(null)
            return
        }
        val text = transcript.text?.trim()?.takeIf(String::isNotEmpty)
        when {
            transcript.isPending -> {
                showHeader(R.string.stream_ui_voice_transcript_transcribing, textColor)
                showText(null)
            }
            transcript.error != null || transcript.status == VoiceTranscriptStatus.FAILED -> {
                showHeader(R.string.stream_ui_voice_transcript_unavailable, secondaryColor)
                showText(null)
            }
            // An empty transcript is the result for a recording without speech, not a missing one.
            text == null -> {
                showHeader(R.string.stream_ui_voice_transcript_no_speech, secondaryColor)
                showText(null)
            }
            else -> {
                showHeader(R.string.stream_ui_voice_transcript_title, textColor, bold = true)
                showText(text)
            }
        }
    }

    private fun showHeader(@StringRes label: Int, @ColorInt colorValue: Int, bold: Boolean = false) {
        with(binding.headerLabel) {
            setText(label)
            // Applied through a text style so the fonts set in ChatUI.fonts apply.
            setTextStyle(TextStyle(style = if (bold) Typeface.BOLD else Typeface.NORMAL, color = colorValue))
        }
        ImageViewCompat.setImageTintList(binding.headerIcon, ColorStateList.valueOf(colorValue))
    }

    private fun showText(text: String?) {
        val preview = text?.transcriptPreview(ChatUI.voiceTranscriptCharacterLimit)
        with(binding.transcriptText) {
            isVisible = text != null
            this.text = preview ?: text
        }
        with(binding.viewFullTranscript) {
            isVisible = preview != null
            setOnClickListener(text?.let { fullText -> OnClickListener { openFullTranscript(fullText) } })
        }
    }

    private fun openFullTranscript(text: String) {
        val fragmentManager = context.getFragmentManager() ?: return
        if (fragmentManager.findFragmentByTag(FullTranscriptDialogFragment.TAG) != null) return
        FullTranscriptDialogFragment.newInstance(text).show(fragmentManager, FullTranscriptDialogFragment.TAG)
    }
}

/**
 * Requests transcripts of the voice recordings of this message, or null when the current user can't: without the
 * capability, given as [canTranscribe], or for a message the server has not stored or doesn't transcribe.
 */
internal fun Message.transcribeAction(canTranscribe: Boolean): (() -> Unit)? {
    if (!canTranscribe || !isTranscribable) return null
    val messageId = id
    // The client shows the recordings as transcribing until the transcripts arrive, or until the request fails.
    return { ChatClient.instance().transcribeMessage(messageId).enqueue() }
}
