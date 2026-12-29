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

package io.getstream.sdk.chat.audio.recording

import android.media.MediaRecorder
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.extensions.waveformData
import io.getstream.chat.android.randomFile
import io.getstream.chat.android.randomString
import io.getstream.chat.android.test.TestCoroutineRule
import io.getstream.result.Result
import org.junit.Rule
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.assertInstanceOf
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class DefaultStreamMediaRecorderTest {

    private val mockMediaRecorder: MediaRecorder = mock()

    @get:Rule
    val coroutineRule = TestCoroutineRule()

    // Lazy, because the recorder reads the dispatcher that the rule sets
    private val sut by lazy {
        DefaultStreamMediaRecorder(context = ApplicationProvider.getApplicationContext()).apply {
            buildMediaRecorder = { mockMediaRecorder }
        }
    }

    @Test
    fun `startAudioRecording with valid file name should succeed`() {
        val filename = randomString()
        val result = sut.startAudioRecording(recordingName = filename)

        assertInstanceOf<Result.Success<File>>(result)
        assertEquals(filename, result.value.name)
    }

    @Test
    fun `startAudioRecording with invalid file name should fail`() {
        whenever(mockMediaRecorder.prepare()) doThrow RuntimeException("Prepare failed")

        val result = sut.startAudioRecording(recordingName = randomString())

        assertInstanceOf<Result.Failure>(result)
    }

    @Test
    fun `startAudioRecording with valid file should succeed`() {
        val result = sut.startAudioRecording(recordingFile = randomFile())

        assertInstanceOf<Result.Success<Unit>>(result)
    }

    @Test
    fun `startAudioRecording with invalid file should fail`() {
        whenever(mockMediaRecorder.prepare()) doThrow RuntimeException("Prepare failed")

        val result = sut.startAudioRecording(recordingFile = randomFile())

        assertInstanceOf<Result.Failure>(result)
    }

    @Test
    fun `stopRecording should release media recorder and return recorded media`() {
        val file = randomFile()
        sut.startAudioRecording(recordingFile = file)

        val result = sut.stopRecording()
        assertInstanceOf<Result.Success<RecordedMedia>>(result)

        verify(mockMediaRecorder).release()
        val recordedMedia = result.value
        assertEquals(file.name, recordedMedia.attachment.title)
    }

    @Test
    fun `stopRecording should fail when not started`() {
        val result = sut.stopRecording()

        assertTrue(result is Result.Failure)
    }

    @Test
    fun `stopRecording after a failed start should fail without stopping the released recorder`() {
        whenever(mockMediaRecorder.start()) doThrow RuntimeException("Start failed")
        sut.startAudioRecording(recordingFile = randomFile())

        val result = sut.stopRecording()

        assertInstanceOf<Result.Failure>(result)
        verify(mockMediaRecorder, never()).stop()
    }

    @Test
    fun `pauseRecording should pause the recorder and return the audio recorded so far`() {
        val file = randomFile()
        sut.startAudioRecording(recordingFile = file)

        val result = sut.pauseRecording()

        assertInstanceOf<Result.Success<RecordedMedia>>(result)
        assertEquals(file, result.value.attachment.upload)
        verify(mockMediaRecorder).pause()
        verify(mockMediaRecorder, never()).release()
    }

    @Test
    fun `pauseRecording should fail when not started or already paused`() {
        assertInstanceOf<Result.Failure>(sut.pauseRecording())

        sut.startAudioRecording(recordingFile = randomFile())
        sut.pauseRecording()

        assertInstanceOf<Result.Failure>(sut.pauseRecording())
        verify(mockMediaRecorder, times(1)).pause()
    }

    @Test
    @Config(sdk = [23])
    fun `pauseRecording should fail below API 24 and keep recording`() {
        sut.startAudioRecording(recordingFile = randomFile())

        assertInstanceOf<Result.Failure>(sut.pauseRecording())

        assertInstanceOf<Result.Success<RecordedMedia>>(sut.stopRecording())
    }

    @Test
    fun `pauseRecording should fail when the recorder throws and keep recording`() {
        whenever(mockMediaRecorder.pause()) doThrow RuntimeException("Pause failed")
        sut.startAudioRecording(recordingFile = randomFile())

        assertInstanceOf<Result.Failure>(sut.pauseRecording())

        assertInstanceOf<Result.Success<RecordedMedia>>(sut.stopRecording())
        verify(mockMediaRecorder, never()).resume()
    }

    @Test
    fun `resumeRecording should resume only a paused recorder`() {
        sut.startAudioRecording(recordingFile = randomFile())
        assertInstanceOf<Result.Failure>(sut.resumeRecording())

        sut.pauseRecording()

        assertInstanceOf<Result.Success<Unit>>(sut.resumeRecording())
        assertInstanceOf<Result.Failure>(sut.resumeRecording())
        verify(mockMediaRecorder, times(1)).resume()
    }

    @Test
    fun `resumeRecording should fail when the recorder throws and stay paused`() {
        whenever(mockMediaRecorder.resume()) doThrow RuntimeException("Resume failed")
        sut.startAudioRecording(recordingFile = randomFile())
        sut.pauseRecording()

        assertInstanceOf<Result.Failure>(sut.resumeRecording())

        assertInstanceOf<Result.Failure>(sut.pauseRecording())
    }

    @Test
    fun `duration should not include the time spent paused`() {
        sut.startAudioRecording(recordingFile = randomFile())
        val firstPause = sut.pauseRecording().getOrThrow().durationInMs
        Thread.sleep(PAUSE_MS)
        sut.resumeRecording()

        val secondPause = sut.pauseRecording().getOrThrow().durationInMs

        assertTrue(secondPause - firstPause < PAUSE_MS, "first: $firstPause, second: $secondPause")
    }

    @Test
    fun `capture should stop while paused and continue after a resume`() {
        val scheduler = coroutineRule.testDispatcher.scheduler
        val onMaxAmplitudeSampled = mock(StreamMediaRecorder.OnMaxAmplitudeSampled::class.java)
        val onDurationChanged = mock(StreamMediaRecorder.OnCurrentRecordingDurationChanged::class.java)
        sut.setOnMaxAmplitudeSampledListener(onMaxAmplitudeSampled)
        sut.setOnCurrentRecordingDurationChangedListener(onDurationChanged)
        sut.startAudioRecording(recordingFile = randomFile(), amplitudePollingInterval = 100)
        scheduler.advanceTimeBy(500)
        val firstPause = sut.pauseRecording().getOrThrow()
        clearInvocations(onMaxAmplitudeSampled, onDurationChanged)

        scheduler.advanceTimeBy(2_000)
        verifyNoInteractions(onMaxAmplitudeSampled, onDurationChanged)

        sut.resumeRecording()
        scheduler.advanceTimeBy(500)
        val secondPause = sut.pauseRecording().getOrThrow()

        verify(onDurationChanged).onDurationChanged(any())
        assertEquals(5, firstPause.attachment.waveformData?.size)
        assertEquals(10, secondPause.attachment.waveformData?.size)
    }

    // MediaRecorder.stop() and release() never return while paused on some Android versions
    @Test
    fun `stopRecording should resume a paused recorder before stopping it`() {
        sut.startAudioRecording(recordingFile = randomFile())
        sut.pauseRecording()

        assertInstanceOf<Result.Success<RecordedMedia>>(sut.stopRecording())

        inOrder(mockMediaRecorder) {
            verify(mockMediaRecorder).pause()
            verify(mockMediaRecorder).resume()
            verify(mockMediaRecorder).stop()
            verify(mockMediaRecorder).release()
        }
    }

    @Test
    fun `stopRecording should return the audio recorded until the pause when the recorder can't be resumed`() {
        whenever(mockMediaRecorder.resume()) doThrow RuntimeException("Resume failed")
        val file = randomFile()
        sut.startAudioRecording(recordingFile = file)
        val paused = sut.pauseRecording().getOrThrow()

        val result = sut.stopRecording()

        assertEquals(paused, result.getOrThrow())
        assertEquals(file, paused.attachment.upload)
        verify(mockMediaRecorder).release()

        // A second stop, for example from a double tap, must not return the audio again
        whenever(mockMediaRecorder.stop()) doThrow IllegalStateException("Already released")
        assertInstanceOf<Result.Failure>(sut.stopRecording())
    }

    @Test
    fun `release should resume a paused recorder before releasing it`() {
        sut.startAudioRecording(recordingFile = randomFile())
        sut.pauseRecording()

        sut.release()

        inOrder(mockMediaRecorder) {
            verify(mockMediaRecorder).pause()
            verify(mockMediaRecorder).resume()
            verify(mockMediaRecorder).release()
        }
    }

    @Test
    fun `release should release the recorder even when it can't be resumed`() {
        whenever(mockMediaRecorder.resume()) doThrow RuntimeException("Resume failed")
        sut.startAudioRecording(recordingFile = randomFile())
        sut.pauseRecording()

        sut.release()

        verify(mockMediaRecorder).release()
        assertEquals(MediaRecorderState.UNINITIALIZED, sut.mediaRecorderState)
    }

    @Test
    fun `deleteRecording should delete file and return success`() {
        val file = randomFile()
            .also(File::createNewFile)

        val result = sut.deleteRecording(recordingFile = file)

        assertInstanceOf<Result.Success<Unit>>(result)
        assertFalse(file.exists())
    }

    @Test
    fun `deleteRecording with non-existent file should return success`() {
        val result = sut.deleteRecording(recordingFile = randomFile())

        assertTrue(result is Result.Success)
    }

    @Test
    fun `release should set state to UNINITIALIZED, release media recorder and notify listener`() {
        sut.startAudioRecording(recordingFile = randomFile())
        val mockOnRecordingStoppedListener = mock(StreamMediaRecorder.OnRecordingStopped::class.java)
        sut.setOnRecordingStoppedListener(mockOnRecordingStoppedListener)

        sut.release()

        assertEquals(MediaRecorderState.UNINITIALIZED, sut.mediaRecorderState)
        verify(mockMediaRecorder).release()
        verify(mockOnRecordingStoppedListener).onStopped()
    }

    @Test
    fun `release should not poll the amplitude of the recorder being released`() {
        sut.startAudioRecording(recordingFile = randomFile(), amplitudePollingInterval = 10)
        verify(mockMediaRecorder, times(1)).maxAmplitude
        // The polling continues on its own thread while the native release runs
        whenever(mockMediaRecorder.release()) doAnswer { coroutineRule.testDispatcher.scheduler.advanceTimeBy(100) }

        sut.release()

        verify(mockMediaRecorder).release()
        verify(mockMediaRecorder, times(1)).maxAmplitude
    }

    @Test
    fun `setOnErrorListener should set error listener`() {
        val listener = mock(StreamMediaRecorder.OnErrorListener::class.java)
        sut.setOnErrorListener(listener)
        // No assertion, just ensure no exception
    }

    @Test
    fun `setOnInfoListener should set info listener`() {
        val listener = mock(StreamMediaRecorder.OnInfoListener::class.java)
        sut.setOnInfoListener(listener)
        // No assertion, just ensure no exception
    }

    @Test
    fun `setOnRecordingStartedListener should set listener`() {
        val listener = mock(StreamMediaRecorder.OnRecordingStarted::class.java)
        sut.setOnRecordingStartedListener(listener)
        // No assertion, just ensure no exception
    }

    @Test
    fun `setOnRecordingStoppedListener should set listener`() {
        val listener = mock(StreamMediaRecorder.OnRecordingStopped::class.java)
        sut.setOnRecordingStoppedListener(listener)
        // No assertion, just ensure no exception
    }

    @Test
    fun `setOnMaxAmplitudeSampledListener should set listener`() {
        val listener = mock(StreamMediaRecorder.OnMaxAmplitudeSampled::class.java)
        sut.setOnMaxAmplitudeSampledListener(listener)
        // No assertion, just ensure no exception
    }

    @Test
    fun `setOnMediaRecorderStateChangedListener should set listener`() {
        val listener = mock(StreamMediaRecorder.OnMediaRecorderStateChange::class.java)
        sut.setOnMediaRecorderStateChangedListener(listener)
        // No assertion, just ensure no exception
    }

    @Test
    fun `setOnCurrentRecordingDurationChangedListener should set listener`() {
        val listener = mock(StreamMediaRecorder.OnCurrentRecordingDurationChanged::class.java)
        sut.setOnCurrentRecordingDurationChangedListener(listener)
        // No assertion, just ensure no exception
    }

    private companion object {
        private const val PAUSE_MS = 300L
    }
}
