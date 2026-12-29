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

import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.ui.ChatUI
import io.getstream.chat.android.ui.R
import io.getstream.chat.android.ui.common.state.messages.composer.MessageComposerState
import io.getstream.chat.android.ui.common.state.messages.composer.RecordingState
import io.getstream.chat.android.ui.feature.messages.composer.MessageComposerContext
import io.getstream.chat.android.ui.feature.messages.composer.MessageComposerViewStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class DefaultMessageComposerOverlappingContentTest {

    private val context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.StreamUiTheme)

    @Before
    fun setUp() {
        ChatUI.appContext = context
    }

    @Test
    fun `a locked recording has a stop button by default`() {
        val content = content(isPauseEnabled = false)

        content.render(locked)

        assertEquals(R.id.recordingStop, content.visibleControl())
    }

    @Test
    fun `a locked recording has a pause button when pausing is enabled`() {
        val content = content(isPauseEnabled = true)

        content.render(locked)

        assertEquals(R.id.recordingPause, content.visibleControl())
    }

    @Test
    @Config(sdk = [23])
    fun `a locked recording keeps the stop button below API 24`() {
        val content = content(isPauseEnabled = true)

        content.render(locked)

        assertEquals(R.id.recordingStop, content.visibleControl())
    }

    @Test
    fun `a stopped recording has no button to continue`() {
        val content = content(isPauseEnabled = true)

        content.render(paused.copy(isPaused = false))

        assertEquals(null, content.visibleControl())
        assertEquals("00:00", content.timer())
    }

    @Test
    fun `a paused recording has a resume button and shows the total duration until it is played`() {
        val content = content(isPauseEnabled = true)

        content.render(paused)
        assertEquals(R.id.recordingResume, content.visibleControl())
        assertEquals("01:56", content.timer())

        content.render(paused.copy(isPlaying = true, playingProgress = 0.5f))
        assertEquals(R.id.recordingResume, content.visibleControl())
        assertEquals("00:58", content.timer())
    }

    @Test
    fun `the play button is not clickable after resuming`() {
        val content = content(isPauseEnabled = true)
        content.render(paused)
        assertTrue(content.findViewById<View>(R.id.recordingPlayback).isClickable)

        content.render(locked)

        assertFalse(content.findViewById<View>(R.id.recordingPlayback).isClickable)
        assertEquals(R.id.recordingPause, content.visibleControl())
    }

    @Test
    fun `the control buttons invoke their own listener`() {
        val clicks = mutableListOf<String>()
        val content = content(isPauseEnabled = true).apply {
            stopButtonClickListener = { clicks += "stop" }
            pauseButtonClickListener = { clicks += "pause" }
            resumeButtonClickListener = { clicks += "resume" }
        }

        controls.forEach { content.findViewById<View>(it).performClick() }

        assertEquals(listOf("stop", "pause", "resume"), clicks)
    }

    private fun content(isPauseEnabled: Boolean) = DefaultMessageComposerOverlappingContent(context).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val style = MessageComposerViewStyle(context, null).copy(audioRecordingPauseEnabled = isPauseEnabled)
        attachContext(MessageComposerContext(style, mock()))
    }

    private fun DefaultMessageComposerOverlappingContent.render(recording: RecordingState) =
        renderState(MessageComposerState(recording = recording))

    private fun View.visibleControl(): Int? = controls.singleOrNull { findViewById<View>(it).isVisible }

    private fun View.timer(): String = findViewById<TextView>(R.id.recordingTimer).text.toString()

    private companion object {
        private val controls = listOf(R.id.recordingStop, R.id.recordingPause, R.id.recordingResume)
        private val locked = RecordingState.Locked(durationInMs = 116_000)
        private val paused = RecordingState.Overview(
            durationInMs = 116_000,
            attachment = Attachment(),
            isPaused = true,
        )
    }
}
