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
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.LinearLayoutCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.ui.R
import io.getstream.chat.android.ui.common.utils.extensions.hasResult
import io.getstream.chat.android.ui.common.utils.extensions.transcriptPreview
import io.getstream.chat.android.ui.databinding.StreamUiVoiceTranscriptBinding
import io.getstream.chat.android.ui.font.TextStyle
import io.getstream.chat.android.ui.font.setTextStyle
import io.getstream.chat.android.ui.utils.extensions.createStreamThemeWrapper
import io.getstream.chat.android.ui.utils.extensions.getFragmentManager
import io.getstream.chat.android.ui.utils.extensions.streamThemeInflater

/**
 * The transcript of a voice recording, shown under its player: the text, or the reason there is none. Hidden for a
 * recording without a transcript result.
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
    }

    /**
     * Shows the [transcript] of the recording, if it has a result to show.
     */
    fun setTranscript(transcript: VoiceTranscript?) {
        val result = transcript?.takeIf { it.hasResult }
        isVisible = result != null
        if (result == null) return
        val text = result.text?.takeIf(String::isNotBlank)
        when {
            result.error != null || result.status == VoiceTranscriptStatus.FAILED -> {
                showHeader(R.string.stream_ui_voice_transcript_unavailable, R.color.stream_ui_text_color_secondary)
                showText(null)
            }
            // An empty transcript is the result for a recording without speech, not a missing one.
            text == null -> {
                showHeader(R.string.stream_ui_voice_transcript_no_speech, R.color.stream_ui_text_color_secondary)
                showText(null)
            }
            else -> {
                showHeader(R.string.stream_ui_voice_transcript_title, R.color.stream_ui_text_color_primary, bold = true)
                showText(text)
            }
        }
    }

    private fun showHeader(@StringRes label: Int, @ColorRes color: Int, bold: Boolean = false) {
        val colorValue = ContextCompat.getColor(context, color)
        with(binding.headerLabel) {
            setText(label)
            // Applied through a text style so the fonts set in ChatUI.fonts apply.
            setTextStyle(TextStyle(style = if (bold) Typeface.BOLD else Typeface.NORMAL, color = colorValue))
        }
        ImageViewCompat.setImageTintList(binding.headerIcon, ColorStateList.valueOf(colorValue))
    }

    private fun showText(text: String?) {
        val preview = text?.transcriptPreview()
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
