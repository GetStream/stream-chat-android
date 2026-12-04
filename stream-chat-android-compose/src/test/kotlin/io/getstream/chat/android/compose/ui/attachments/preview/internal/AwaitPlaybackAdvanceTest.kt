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

package io.getstream.chat.android.compose.ui.attachments.preview.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class AwaitPlaybackAdvanceTest {

    @Test
    fun `does not finish while nothing plays, even when the position moves`() = runTest {
        val isPlaying = MutableStateFlow(false)
        var position = 0L
        val job = launch { awaitPlaybackAdvance(isPlaying) { position } }

        position = SEEK_POSITION_MS
        advanceTimeBy(WAIT_MS)

        assertTrue(job.isActive)
        job.cancel()
    }

    @Test
    fun `does not finish while playing without advancing`() = runTest {
        val isPlaying = MutableStateFlow(false)
        var position = 0L
        val job = launch { awaitPlaybackAdvance(isPlaying) { position } }

        isPlaying.value = true
        advanceTimeBy(WAIT_MS)

        assertTrue(job.isActive)
        job.cancel()
    }

    @Test
    fun `finishes once the position advances while playing`() = runTest {
        val isPlaying = MutableStateFlow(false)
        var position = 0L
        val job = launch { awaitPlaybackAdvance(isPlaying) { position } }
        isPlaying.value = true
        advanceTimeBy(WAIT_MS)

        position = STEP_MS
        advanceTimeBy(WAIT_MS)
        runCurrent()

        assertFalse(job.isActive)
    }

    @Test
    fun `starts the count again from where playing resumes after a pause`() = runTest {
        val isPlaying = MutableStateFlow(false)
        var position = 0L
        val job = launch { awaitPlaybackAdvance(isPlaying) { position } }
        isPlaying.value = true
        runCurrent()
        isPlaying.value = false
        advanceTimeBy(WAIT_MS)
        position = SEEK_POSITION_MS
        isPlaying.value = true
        advanceTimeBy(WAIT_MS)
        assertTrue(job.isActive)

        position = SEEK_POSITION_MS + STEP_MS
        advanceTimeBy(WAIT_MS)
        runCurrent()

        assertFalse(job.isActive)
    }

    @Test
    fun `does not count a move that happens while paused`() = runTest {
        val isPlaying = MutableStateFlow(false)
        var position = 0L
        val job = launch { awaitPlaybackAdvance(isPlaying) { position } }
        isPlaying.value = true
        runCurrent()
        isPlaying.value = false
        advanceTimeBy(WAIT_MS)

        position = SEEK_POSITION_MS
        advanceTimeBy(WAIT_MS)

        assertTrue(job.isActive)
        job.cancel()
    }

    @Test
    fun `marks once on the first advancing play when the mark succeeds`() = runTest {
        val isPlaying = MutableStateFlow(false)
        var position = 0L
        var marked = false
        var marks = 0
        val job = launch {
            markOnEachPlay(isPlaying, { position }, { marked }) {
                marks++
                marked = true
            }
        }
        isPlaying.value = true
        runCurrent()
        position = STEP_MS
        advanceTimeBy(WAIT_MS)
        isPlaying.value = false
        runCurrent()

        assertEquals(1, marks)
        assertFalse(job.isActive)
    }

    @Test
    fun `marks again on the next play after a failed mark, not during the same play`() = runTest {
        val isPlaying = MutableStateFlow(false)
        var position = 0L
        var marked = false
        var marks = 0
        var succeeds = false
        val job = launch {
            markOnEachPlay(isPlaying, { position }, { marked }) {
                marks++
                marked = succeeds
            }
        }
        isPlaying.value = true
        runCurrent()
        position = STEP_MS
        advanceTimeBy(WAIT_MS)
        position = 2 * STEP_MS
        advanceTimeBy(WAIT_MS)
        assertEquals(1, marks)

        isPlaying.value = false
        runCurrent()
        succeeds = true
        isPlaying.value = true
        runCurrent()
        position = 3 * STEP_MS
        advanceTimeBy(WAIT_MS)
        isPlaying.value = false
        runCurrent()

        assertEquals(2, marks)
        assertFalse(job.isActive)
    }

    private companion object {
        private const val WAIT_MS = 1_000L
        private const val STEP_MS = 250L
        private const val SEEK_POSITION_MS = 5_000L
    }
}
