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

package io.getstream.chat.android.ui.feature.messages.composer.content

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.ui.PaparazziViewTest
import io.getstream.chat.android.ui.R
import io.getstream.chat.android.ui.common.state.messages.composer.MessageComposerState
import io.getstream.chat.android.ui.common.state.messages.composer.RecordingState
import io.getstream.chat.android.ui.feature.messages.composer.MessageComposerContext
import io.getstream.chat.android.ui.feature.messages.composer.MessageComposerViewStyle
import org.junit.Test
import org.mockito.kotlin.mock

/**
 * Only the review state is here, because the locked state opens a popup, which Paparazzi can't show.
 */
internal class DefaultMessageComposerOverlappingContentSnapshotTest : PaparazziViewTest() {

    override val deviceConfig = DeviceConfig.PIXEL_2

    override val paparazzi = Paparazzi(
        deviceConfig = deviceConfig,
        renderingMode = SessionParams.RenderingMode.SHRINK,
    )

    @Test
    fun `paused recording`() {
        snapshotColumn { context ->
            LinearLayout(context).apply {
                setBackgroundColor(ContextCompat.getColor(context, R.color.stream_ui_white))
                addView(pausedContent(ContextThemeWrapper(context, R.style.StreamUiTheme)))
            }
        }
    }

    private fun pausedContent(context: Context) = DefaultMessageComposerOverlappingContent(context).apply {
        layoutParams = LinearLayout.LayoutParams(resources.displayMetrics.widthPixels, WRAP_CONTENT)
        attachContext(MessageComposerContext(MessageComposerViewStyle(context, null), mock()))
        renderState(
            MessageComposerState(
                recording = RecordingState.Overview(
                    durationInMs = 116_000,
                    waveform = List(100) { index -> (index % 10) / 10f },
                    attachment = Attachment(),
                    isPaused = true,
                ),
            ),
        )
    }
}
