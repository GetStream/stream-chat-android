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

package io.getstream.chat.android.ui.common.feature.messages.list

import io.getstream.chat.android.client.audio.AudioPlayer
import io.getstream.chat.android.client.audio.AudioState
import io.getstream.chat.android.client.audio.ProgressData
import io.getstream.chat.android.client.audio.audioHash
import io.getstream.chat.android.client.extensions.EXTRA_DURATION
import io.getstream.chat.android.client.extensions.EXTRA_WAVEFORM_DATA
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.AttachmentType
import io.getstream.chat.android.models.VoiceTranscript
import io.getstream.chat.android.models.VoiceTranscriptStatus
import io.getstream.chat.android.randomAttachment
import io.getstream.chat.android.randomMessage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

internal class AudioPlayerControllerTest {

    private lateinit var audioPlayer: AudioPlayer
    private lateinit var playedMarker: MessagePlayedMarker
    private lateinit var controller: AudioPlayerController

    @BeforeEach
    fun setUp() {
        audioPlayer = mock {
            on { currentState } doReturn AudioState.IDLE
            on { currentPlayingId } doReturn NO_ID
        }
        playedMarker = mock()
        controller = AudioPlayerController(
            audioPlayer = audioPlayer,
            getRecordingUri = { RECORDING_URI },
            playedMarker = playedMarker,
        )
    }

    @Test
    fun `play rejects an attachment which is not playable audio`() {
        controller.play(randomAttachment(type = AttachmentType.IMAGE))

        verify(audioPlayer, never()).play(any(), any())
        assertEquals(NO_ID, controller.state.value.current.playingId)
    }

    @Test
    fun `resetAudio rejects an attachment which is not playable audio`() {
        controller.resetAudio(randomAttachment(type = AttachmentType.IMAGE))

        verify(audioPlayer, never()).resetAudio(any())
    }

    @Test
    fun `startSeek rejects an attachment which is not playable audio`() {
        controller.startSeek(randomAttachment(type = AttachmentType.IMAGE))

        verify(audioPlayer, never()).startSeek(any())
    }

    @Test
    fun `seekTo rejects an attachment which is not playable audio`() {
        controller.seekTo(randomAttachment(type = AttachmentType.IMAGE), progress = 0.5f)

        verify(audioPlayer, never()).seekTo(any(), any())
    }

    @Test
    fun `play rejects attachment without recording uri`() {
        val controller = AudioPlayerController(audioPlayer = audioPlayer, getRecordingUri = { null })

        controller.play(audioRecordingAttachment())

        verify(audioPlayer, never()).play(any(), any())
        assertEquals(NO_ID, controller.state.value.current.playingId)
    }

    @Test
    fun `play starts playback and exposes track metadata`() {
        val attachment = audioRecordingAttachment()

        controller.play(attachment)

        verify(audioPlayer).play(RECORDING_URI, attachment.audioHash)
        val current = controller.state.value.current
        assertEquals(attachment.audioHash, current.playingId)
        assertEquals(RECORDING_URI, current.audioUri)
        assertEquals(WAVEFORM, current.waveform)
        assertEquals(DURATION_IN_MS, current.durationInMs)
        assertEquals(0, current.playbackInMs)
    }

    @Test
    fun `play reflects the loading state of the audio player`() {
        whenever(audioPlayer.currentState) doReturn AudioState.LOADING

        controller.play(audioRecordingAttachment())

        assertTrue(controller.state.value.current.isLoading)
        assertFalse(controller.state.value.current.isPlaying)
    }

    @Test
    fun `play resumes from the stored seek position`() {
        val attachment = audioRecordingAttachment()
        controller.seekTo(attachment, progress = 0.5f)

        controller.play(attachment)

        verify(audioPlayer, times(2)).seekTo(HALF_DURATION_IN_MS, attachment.audioHash)
        val current = controller.state.value.current
        assertEquals(HALF_DURATION_IN_MS, current.playbackInMs)
        assertEquals(0.5f, current.playingProgress)
    }

    @Test
    fun `play starts playback of a regular audio attachment`() {
        val attachment = audioFileAttachment()

        controller.play(attachment)

        verify(audioPlayer).play(RECORDING_URI, attachment.audioHash)
        val current = controller.state.value.current
        assertEquals(attachment.audioHash, current.playingId)
        assertEquals(RECORDING_URI, current.audioUri)
    }

    @Test
    fun `play of an attachment without a duration starts at zero progress`() {
        val attachment = audioFileAttachment()

        controller.play(attachment)

        val current = controller.state.value.current
        assertEquals(0, current.durationInMs)
        assertEquals(0f, current.playingProgress)
    }

    @Test
    fun `duration reported by the player drives the seek position of a regular audio attachment`() {
        val attachment = audioFileAttachment()
        val listeners = playAndCaptureListeners(attachment)
        listeners.onProgress(
            ProgressData(currentPosition = 0, progress = 0f, duration = DURATION_IN_MS),
        )

        controller.seekTo(attachment, progress = 0.5f)

        verify(audioPlayer).seekTo(HALF_DURATION_IN_MS, attachment.audioHash)
        assertEquals(HALF_DURATION_IN_MS, controller.state.value.current.playbackInMs)
    }

    @Test
    fun `audio state changes from the player update the playing flags`() {
        val listeners = playAndCaptureListeners(audioRecordingAttachment())

        listeners.onAudioState(AudioState.PLAYING)
        assertTrue(controller.state.value.current.isPlaying)

        listeners.onAudioState(AudioState.PAUSE)
        assertFalse(controller.state.value.current.isPlaying)
    }

    @Test
    fun `progress updates from the player update the playback position`() {
        val listeners = playAndCaptureListeners(audioRecordingAttachment())

        listeners.onProgress(
            ProgressData(currentPosition = 2500, progress = 0.25f, duration = DURATION_IN_MS),
        )

        val current = controller.state.value.current
        assertTrue(current.isPlaying)
        assertEquals(0.25f, current.playingProgress)
        assertEquals(2500, current.playbackInMs)
        assertEquals(DURATION_IN_MS, current.durationInMs)
    }

    @Test
    fun `progress updates from the player clear the stored seek position`() {
        val attachment = audioRecordingAttachment()
        controller.seekTo(attachment, progress = 0.5f)
        val listeners = playAndCaptureListeners(attachment)

        listeners.onProgress(
            ProgressData(currentPosition = 6000, progress = 0.6f, duration = DURATION_IN_MS),
        )

        assertFalse(attachment.audioHash in controller.state.value.seekTo)
    }

    @Test
    fun `speed changes from the player update the playing speed`() {
        val attachment = audioRecordingAttachment()
        val listeners = playAndCaptureListeners(attachment)

        listeners.onSpeed(1.5f)

        assertEquals(1.5f, controller.state.value.current.playingSpeed)
        assertEquals(1.5f, controller.state.value.speeds.getOrDefault(attachment.audioHash, 0f))
    }

    @Test
    fun `player callbacks are ignored after reset`() {
        val listeners = playAndCaptureListeners(audioRecordingAttachment())
        controller.reset()

        listeners.onAudioState(AudioState.PLAYING)
        listeners.onProgress(
            ProgressData(currentPosition = 2500, progress = 0.25f, duration = DURATION_IN_MS),
        )
        listeners.onSpeed(1.5f)

        val current = controller.state.value.current
        assertEquals(NO_ID, current.playingId)
        assertFalse(current.isPlaying)
        assertEquals(1.0f, current.playingSpeed)
    }

    @Test
    fun `togglePlayback rejects attachment which is not an audio recording`() {
        controller.togglePlayback(randomAttachment(type = AttachmentType.IMAGE))

        verify(audioPlayer, never()).play(any(), any())
        verify(audioPlayer, never()).pause()
    }

    @Test
    fun `togglePlayback starts playback when there is no prior progress`() {
        val attachment = audioRecordingAttachment()

        controller.togglePlayback(attachment)

        verify(audioPlayer).play(RECORDING_URI, attachment.audioHash)
    }

    @Test
    fun `togglePlayback pauses the current playing track`() {
        val attachment = audioRecordingAttachment()
        val listeners = playAndCaptureListeners(attachment)
        listeners.onProgress(
            ProgressData(currentPosition = HALF_DURATION_IN_MS, progress = 0.5f, duration = DURATION_IN_MS),
        )
        whenever(audioPlayer.currentPlayingId) doReturn attachment.audioHash

        controller.togglePlayback(attachment)

        verify(audioPlayer).pause()
    }

    @Test
    fun `togglePlayback pauses a playing recording whose transcript arrived meanwhile`() {
        val attachment = audioRecordingAttachment().copy(voiceTranscript = null)
        val listeners = playAndCaptureListeners(attachment)
        listeners.onProgress(
            ProgressData(currentPosition = HALF_DURATION_IN_MS, progress = 0.5f, duration = DURATION_IN_MS),
        )
        whenever(audioPlayer.currentPlayingId) doReturn attachment.audioHash
        val transcribed = attachment.copy(
            voiceTranscript = VoiceTranscript(status = VoiceTranscriptStatus.COMPLETED, text = "Running late."),
        )

        controller.togglePlayback(transcribed)

        verify(audioPlayer).pause()
        // Only the play that started it.
        verify(audioPlayer, times(1)).play(any(), any())
    }

    @Test
    fun `togglePlayback resumes the current paused track`() {
        val attachment = audioRecordingAttachment()
        val listeners = playAndCaptureListeners(attachment)
        listeners.onProgress(
            ProgressData(currentPosition = HALF_DURATION_IN_MS, progress = 0.5f, duration = DURATION_IN_MS),
        )
        listeners.onAudioState(AudioState.PAUSE)
        whenever(audioPlayer.currentPlayingId) doReturn attachment.audioHash
        whenever(audioPlayer.currentState) doReturn AudioState.PAUSE

        controller.togglePlayback(attachment)

        verify(audioPlayer).resume(attachment.audioHash)
    }

    @Test
    fun `togglePlayback restarts a partially played track when another audio is loaded`() {
        val attachment = audioRecordingAttachment()
        val listeners = playAndCaptureListeners(attachment)
        listeners.onProgress(
            ProgressData(currentPosition = HALF_DURATION_IN_MS, progress = 0.5f, duration = DURATION_IN_MS),
        )
        whenever(audioPlayer.currentPlayingId) doReturn attachment.audioHash + 1

        controller.togglePlayback(attachment)

        verify(audioPlayer, times(2)).play(RECORDING_URI, attachment.audioHash)
        verify(audioPlayer).seekTo(HALF_DURATION_IN_MS, attachment.audioHash)
        assertEquals(HALF_DURATION_IN_MS, controller.state.value.current.playbackInMs)
    }

    @Test
    fun `changeSpeed rejects an attachment which is not playable audio`() {
        controller.changeSpeed(randomAttachment(type = AttachmentType.IMAGE))

        verify(audioPlayer, never()).changeSpeed(any())
    }

    @Test
    fun `changeSpeed updates the speed of the current track`() {
        val attachment = audioRecordingAttachment()
        whenever(audioPlayer.changeSpeed(attachment.audioHash)) doReturn 1.5f
        controller.play(attachment)

        controller.changeSpeed(attachment)

        assertEquals(1.5f, controller.state.value.current.playingSpeed)
        assertEquals(1.5f, controller.state.value.speeds.getOrDefault(attachment.audioHash, 0f))
    }

    @Test
    fun `changeSpeed stores the speed of a track which is not playing`() {
        val attachment = audioRecordingAttachment()
        whenever(audioPlayer.changeSpeed(attachment.audioHash)) doReturn 2f

        controller.changeSpeed(attachment)

        assertEquals(1.0f, controller.state.value.current.playingSpeed)
        assertEquals(2f, controller.state.value.speeds.getOrDefault(attachment.audioHash, 0f))
    }

    @Test
    fun `startSeek is ignored for a track which is not playing`() {
        controller.startSeek(audioRecordingAttachment())

        verify(audioPlayer, never()).startSeek(any())
    }

    @Test
    fun `startSeek marks the current track as seeking`() {
        val attachment = audioRecordingAttachment()
        controller.play(attachment)

        controller.startSeek(attachment)

        verify(audioPlayer).startSeek(attachment.audioHash)
        assertTrue(controller.state.value.current.isSeeking)
    }

    @Test
    fun `seekTo moves the playback position of the current track`() {
        val attachment = audioRecordingAttachment()
        controller.play(attachment)

        controller.seekTo(attachment, progress = 0.5f)

        verify(audioPlayer).seekTo(HALF_DURATION_IN_MS, attachment.audioHash)
        val current = controller.state.value.current
        assertFalse(current.isSeeking)
        assertEquals(0.5f, current.playingProgress)
        assertEquals(HALF_DURATION_IN_MS, current.playbackInMs)
        assertEquals(0.5f, controller.state.value.seekTo.getOrDefault(attachment.audioHash, 0f))
    }

    @Test
    fun `seekTo stores the position of a track which is not playing`() {
        val attachment = audioRecordingAttachment()

        controller.seekTo(attachment, progress = 0.25f)

        verify(audioPlayer).seekTo(2500, attachment.audioHash)
        assertEquals(NO_ID, controller.state.value.current.playingId)
        assertEquals(0.25f, controller.state.value.seekTo.getOrDefault(attachment.audioHash, 0f))
    }

    @Test
    fun `seek made before the duration is known is applied once the player reports it`() {
        val attachment = audioFileAttachment()
        controller.seekTo(attachment, progress = 0.5f)
        val listeners = playAndCaptureListeners(attachment)

        listeners.onProgress(
            ProgressData(currentPosition = 0, progress = 0f, duration = DURATION_IN_MS),
        )

        verify(audioPlayer).seekTo(HALF_DURATION_IN_MS, attachment.audioHash)
    }

    @Test
    fun `seek on a loaded track whose duration is unknown is applied once it is reported`() {
        val attachment = audioFileAttachment()
        val listeners = playAndCaptureListeners(attachment)

        controller.seekTo(attachment, progress = 0.5f)
        listeners.onProgress(
            ProgressData(currentPosition = 0, progress = 0f, duration = DURATION_IN_MS),
        )

        verify(audioPlayer).seekTo(HALF_DURATION_IN_MS, attachment.audioHash)
    }

    @Test
    fun `an attachment duration wins over the one the player reports`() {
        val attachment = audioRecordingAttachment()
        val listeners = playAndCaptureListeners(attachment)
        listeners.onProgress(
            ProgressData(currentPosition = 0, progress = 0f, duration = 60_000),
        )

        controller.seekTo(attachment, progress = 0.5f)

        // The recording carries DURATION_IN_SECONDS, so the player's 60s must not be what the seek is computed from.
        verify(audioPlayer).seekTo(HALF_DURATION_IN_MS, attachment.audioHash)
    }

    @Test
    fun `a pending seek is not applied to a different track`() {
        val attachment = audioFileAttachment()
        controller.seekTo(attachment, progress = 0.5f)
        val listeners = playAndCaptureListeners(attachment)
        controller.play(audioFileAttachment())

        listeners.onProgress(
            ProgressData(currentPosition = 0, progress = 0f, duration = DURATION_IN_MS),
        )

        verify(audioPlayer, never()).seekTo(HALF_DURATION_IN_MS, attachment.audioHash)
    }

    @Test
    fun `changeSpeed is accepted for a regular audio attachment`() {
        val attachment = audioFileAttachment()
        whenever(audioPlayer.changeSpeed(attachment.audioHash)) doReturn 1.5f
        controller.play(attachment)

        controller.changeSpeed(attachment)

        assertEquals(1.5f, controller.state.value.speeds.getOrDefault(attachment.audioHash, 0f))
    }

    @Test
    fun `seekTo leaves the track paused`() {
        val attachment = audioRecordingAttachment()
        val listeners = playAndCaptureListeners(attachment)
        listeners.onAudioState(AudioState.PLAYING)
        whenever(audioPlayer.currentState) doReturn AudioState.PLAYING

        controller.startSeek(attachment)
        listeners.onAudioState(AudioState.PAUSE)
        whenever(audioPlayer.currentState) doReturn AudioState.PAUSE
        controller.seekTo(attachment, progress = 0.5f)

        verify(audioPlayer, never()).resume(any())
    }

    @Test
    fun `resetAudio is ignored for a track which is not playing`() {
        controller.resetAudio(audioRecordingAttachment())

        verify(audioPlayer, never()).resetAudio(any())
    }

    @Test
    fun `resetAudio resets the current track`() {
        val attachment = audioRecordingAttachment()
        controller.play(attachment)

        controller.resetAudio(attachment)

        verify(audioPlayer).resetAudio(attachment.audioHash)
    }

    @Test
    fun `pause is ignored when no track is loaded`() {
        controller.pause()

        verify(audioPlayer, never()).pause()
    }

    @Test
    fun `pause is ignored when the current track is not playing`() {
        controller.play(audioRecordingAttachment())

        controller.pause()

        verify(audioPlayer, never()).pause()
    }

    @Test
    fun `pause pauses the current playing track`() {
        val listeners = playAndCaptureListeners(audioRecordingAttachment())
        listeners.onAudioState(AudioState.PLAYING)

        controller.pause()

        verify(audioPlayer).pause()
    }

    @Test
    fun `resume is ignored when no track is loaded`() {
        controller.resume()

        verify(audioPlayer, never()).resume(any())
    }

    @Test
    fun `resume is ignored when the current track is already playing`() {
        val listeners = playAndCaptureListeners(audioRecordingAttachment())
        listeners.onAudioState(AudioState.PLAYING)

        controller.resume()

        verify(audioPlayer, never()).resume(any())
    }

    @Test
    fun `resume is ignored when the player is not idle or paused`() {
        controller.play(audioRecordingAttachment())
        whenever(audioPlayer.currentState) doReturn AudioState.LOADING

        controller.resume()

        verify(audioPlayer, never()).resume(any())
    }

    @Test
    fun `resume resumes the current paused track`() {
        val attachment = audioRecordingAttachment()
        val listeners = playAndCaptureListeners(attachment)
        listeners.onAudioState(AudioState.PAUSE)
        whenever(audioPlayer.currentState) doReturn AudioState.PAUSE

        controller.resume()

        verify(audioPlayer).resume(attachment.audioHash)
    }

    @Test
    fun `reset clears the player and the state`() {
        val attachment = audioRecordingAttachment()
        val listeners = playAndCaptureListeners(attachment)
        listeners.onProgress(
            ProgressData(currentPosition = HALF_DURATION_IN_MS, progress = 0.5f, duration = DURATION_IN_MS),
        )
        controller.changeSpeed(attachment)

        controller.reset()

        verify(audioPlayer).reset()
        val state = controller.state.value
        assertEquals(NO_ID, state.current.playingId)
        assertEquals(0, state.seekTo.size)
        assertEquals(0, state.speeds.size)
    }

    @Test
    fun `togglePlayback with a message marks nothing before the playback advances`() {
        val attachment = audioRecordingAttachment()
        val message = randomMessage()

        controller.togglePlayback(attachment, message)
        val onProgress = captureProgressListener(attachment)
        onProgress(progressAt(positionInMs = 0))

        verify(playedMarker, never()).markPlayed(any(), any())
    }

    @Test
    fun `togglePlayback with a message marks it once the playback advances`() {
        val attachment = audioRecordingAttachment()
        val message = randomMessage()

        controller.togglePlayback(attachment, message)
        val onProgress = captureProgressListener(attachment)
        onProgress(progressAt(positionInMs = 0))
        onProgress(progressAt(positionInMs = PROGRESS_STEP_IN_MS))
        onProgress(progressAt(positionInMs = 2 * PROGRESS_STEP_IN_MS))

        verify(playedMarker, times(1)).markPlayed(eq(message), any())
    }

    @Test
    fun `togglePlayback with a message counts the advance from the position where the playback started`() {
        val attachment = audioRecordingAttachment()
        val message = randomMessage()

        controller.togglePlayback(attachment, message)
        val onProgress = captureProgressListener(attachment)
        onProgress(progressAt(positionInMs = HALF_DURATION_IN_MS))
        onProgress(progressAt(positionInMs = HALF_DURATION_IN_MS))
        verify(playedMarker, never()).markPlayed(any(), any())

        onProgress(progressAt(positionInMs = HALF_DURATION_IN_MS + PROGRESS_STEP_IN_MS))

        verify(playedMarker).markPlayed(eq(message), any())
    }

    @Test
    fun `togglePlayback with a message marks nothing when the playback ends right away`() {
        // A track resumed at its end reports its full position and completes, without playing.
        val attachment = audioRecordingAttachment()

        controller.togglePlayback(attachment, randomMessage())
        val onProgress = captureProgressListener(attachment)
        onProgress(progressAt(positionInMs = DURATION_IN_MS))
        onProgress(progressAt(positionInMs = 0))

        verify(playedMarker, never()).markPlayed(any(), any())
    }

    @Test
    fun `togglePlayback without a message marks nothing`() {
        val attachment = audioRecordingAttachment()

        controller.togglePlayback(attachment)
        val onProgress = captureProgressListener(attachment)
        onProgress(progressAt(positionInMs = 0))
        onProgress(progressAt(positionInMs = PROGRESS_STEP_IN_MS))

        verify(playedMarker, never()).markPlayed(any(), any())
    }

    @Test
    fun `togglePlayback without a message drops the pending mark`() {
        val attachment = audioRecordingAttachment()

        controller.togglePlayback(attachment, randomMessage())
        controller.togglePlayback(attachment)
        val onProgress = captureProgressListener(attachment, times = 2)
        onProgress(progressAt(positionInMs = 0))
        onProgress(progressAt(positionInMs = PROGRESS_STEP_IN_MS))

        verify(playedMarker, never()).markPlayed(any(), any())
    }

    @Test
    fun `togglePlayback with a message marks nothing when a regular audio file seeked to its end completes`() {
        // A regular audio file has no duration of its own, so the seek waits for the first progress.
        val attachment = audioFileAttachment()
        controller.seekTo(attachment, 1f)

        controller.togglePlayback(attachment, randomMessage())
        val onProgress = captureProgressListener(attachment)
        onProgress(progressAt(positionInMs = 0))
        onProgress(progressAt(positionInMs = DURATION_IN_MS))
        onProgress(progressAt(positionInMs = 0))

        verify(playedMarker, never()).markPlayed(any(), any())
    }

    @Test
    fun `togglePlayback with a message marks it once a regular audio file advances from its seek position`() {
        val attachment = audioFileAttachment()
        val message = randomMessage()
        controller.seekTo(attachment, 0.5f)

        controller.togglePlayback(attachment, message)
        val onProgress = captureProgressListener(attachment)
        onProgress(progressAt(positionInMs = 0))
        onProgress(progressAt(positionInMs = HALF_DURATION_IN_MS))
        verify(playedMarker, never()).markPlayed(any(), any())

        onProgress(progressAt(positionInMs = HALF_DURATION_IN_MS + PROGRESS_STEP_IN_MS))

        verify(playedMarker).markPlayed(eq(message), any())
    }

    @Test
    fun `togglePlayback of another track marks the message of that track`() {
        val first = audioRecordingAttachment()
        val second = audioRecordingAttachment()
        val firstMessage = randomMessage()
        val secondMessage = randomMessage()

        controller.togglePlayback(first, firstMessage)
        controller.togglePlayback(second, secondMessage)
        val onProgress = captureProgressListener(second)
        onProgress(progressAt(positionInMs = 0))
        onProgress(progressAt(positionInMs = PROGRESS_STEP_IN_MS))

        verify(playedMarker).markPlayed(eq(secondMessage), any())
        verify(playedMarker, never()).markPlayed(eq(firstMessage), any())
    }

    @Test
    fun `togglePlayback with a message marks it again on a later play`() {
        val attachment = audioRecordingAttachment()
        val message = randomMessage()
        controller.togglePlayback(attachment, message)
        val onProgress = captureProgressListener(attachment)
        onProgress(progressAt(positionInMs = 0))
        onProgress(progressAt(positionInMs = PROGRESS_STEP_IN_MS))
        onProgress(progressAt(positionInMs = 0))

        controller.reset()
        controller.togglePlayback(attachment, message)
        val onReplayProgress = captureProgressListener(attachment, times = 2)
        onReplayProgress(progressAt(positionInMs = 0))
        onReplayProgress(progressAt(positionInMs = PROGRESS_STEP_IN_MS))

        verify(playedMarker, times(2)).markPlayed(eq(message), any())
    }

    @Test
    fun `reset drops the pending mark`() {
        val attachment = audioRecordingAttachment()
        controller.togglePlayback(attachment, randomMessage())
        val onProgress = captureProgressListener(attachment)

        controller.reset()
        controller.play(attachment)
        onProgress(progressAt(positionInMs = 0))
        onProgress(progressAt(positionInMs = PROGRESS_STEP_IN_MS))

        verify(playedMarker, never()).markPlayed(any(), any())
    }

    private fun captureProgressListener(attachment: Attachment, times: Int = 1): (ProgressData) -> Unit {
        val progressCaptor = argumentCaptor<(ProgressData) -> Unit>()
        verify(audioPlayer, times(times)).registerOnProgressStateChange(
            eq(attachment.audioHash),
            progressCaptor.capture(),
        )
        return progressCaptor.lastValue
    }

    private fun progressAt(positionInMs: Int) = ProgressData(
        currentPosition = positionInMs,
        progress = positionInMs.toFloat() / DURATION_IN_MS,
        duration = DURATION_IN_MS,
    )

    private fun playAndCaptureListeners(attachment: Attachment): PlayerListeners {
        controller.play(attachment)
        val stateCaptor = argumentCaptor<(AudioState) -> Unit>()
        val progressCaptor = argumentCaptor<(ProgressData) -> Unit>()
        val speedCaptor = argumentCaptor<(Float) -> Unit>()
        verify(audioPlayer).registerOnAudioStateChange(eq(attachment.audioHash), stateCaptor.capture())
        verify(audioPlayer).registerOnProgressStateChange(eq(attachment.audioHash), progressCaptor.capture())
        verify(audioPlayer).registerOnSpeedChange(eq(attachment.audioHash), speedCaptor.capture())
        return PlayerListeners(
            onAudioState = stateCaptor.firstValue,
            onProgress = progressCaptor.firstValue,
            onSpeed = speedCaptor.firstValue,
        )
    }

    private class PlayerListeners(
        val onAudioState: (AudioState) -> Unit,
        val onProgress: (ProgressData) -> Unit,
        val onSpeed: (Float) -> Unit,
    )

    private fun audioFileAttachment(): Attachment = randomAttachment(
        type = AttachmentType.AUDIO,
        extraData = emptyMap(),
    )

    private fun audioRecordingAttachment(): Attachment = randomAttachment(
        type = AttachmentType.AUDIO_RECORDING,
        extraData = mapOf(
            EXTRA_DURATION to DURATION_IN_SECONDS,
            EXTRA_WAVEFORM_DATA to WAVEFORM,
        ),
    )

    private companion object {
        private const val NO_ID = -1
        private const val RECORDING_URI = "recording-uri"
        private const val DURATION_IN_SECONDS = 10f
        private const val DURATION_IN_MS = 10_000
        private const val HALF_DURATION_IN_MS = 5_000
        private const val PROGRESS_STEP_IN_MS = 50
        private val WAVEFORM = listOf(0.1f, 0.5f, 0.9f)
    }
}
