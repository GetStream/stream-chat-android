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

package io.getstream.chat.android.ui.common.feature.messages.composer

import io.getstream.chat.android.client.audio.AudioPlayer
import io.getstream.chat.android.client.audio.AudioState
import io.getstream.chat.android.client.audio.ProgressData
import io.getstream.chat.android.client.audio.audioHash
import io.getstream.chat.android.client.extensions.EXTRA_WAVEFORM_DATA
import io.getstream.chat.android.core.internal.coroutines.DispatcherProvider
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.ui.common.state.messages.composer.RecordingState
import io.getstream.chat.android.ui.common.state.messages.composer.copy
import io.getstream.log.StreamLog
import io.getstream.log.TaggedLogger
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.sdk.chat.audio.recording.StreamMediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10

/**
 * Controller responsible for recording audio messages.
 *
 * @param audioPlayer The audio player used to play audio messages.
 * @param mediaRecorder The media recorder used to record audio messages.
 * @param fileToUri Coverts [File] into Uri like string.
 * @param scope Coverts [File] into Uri like string.
 * @param scope MessageComposerController's scope.
 */
internal class AudioRecordingController(
    private val audioPlayer: AudioPlayer,
    private val mediaRecorder: StreamMediaRecorder,
    private val fileToUri: (File) -> String,
    private val scope: CoroutineScope,
) {

    /**
     * The logger used to print to errors, warnings, information
     * and other things to log.
     */
    private val logger: TaggedLogger = StreamLog.getLogger("Chat:RecordController")

    /**
     * Represents the current recording state.
     */
    public val recordingState: MutableStateFlow<RecordingState> = MutableStateFlow(RecordingState.Idle)

    private val drawPollingInterval = 100 // 100ms
    private val realPollingInterval = 10 // 10ms

    private val samples = arrayListOf<Int>()
    private val samplesTarget = 100 // 100 samples represent entire recording
    private val samplesLimit = samplesTarget * realPollingInterval // max samples representing entire recording
    private val samplesBuffer = arrayListOf<Int>()
    private var samplesBufferLimit = 1

    private val waveform = arrayListOf<Float>()
    private val waveformBuffer = IntArray(drawPollingInterval / realPollingInterval)
    private var waveformBufferCount = 0

    /**
     * Thread-safe flag to track if cancelRecording() was called before startRecording() completed.
     * This handles the race condition when the user taps quickly (not holding long enough).
     */
    private val pendingCancel: AtomicBoolean = AtomicBoolean(false)

    /**
     * Thread-safe flag to track if lockRecording() was called before startRecording() completed.
     * This handles the race condition when both are called in quick succession.
     */
    private val pendingLock: AtomicBoolean = AtomicBoolean(false)

    init {
        if (drawPollingInterval < realPollingInterval) {
            throw IllegalArgumentException("drawPollingInterval must be greater than realPollingInterval")
        }
        setupMediaRecorder()
    }

    private fun setupMediaRecorder() {
        mediaRecorder.setOnRecordingStartedListener {
            logger.i { "[onRecorderStarted] no args" }
        }
        mediaRecorder.setOnRecordingStoppedListener {
            logger.i { "[onRecorderStopped] recordingState: ${recordingState.value}" }
        }
        mediaRecorder.setOnMediaRecorderStateChangedListener { state ->
            logger.i { "[onRecorderStateChanged] state: $state; recordingState: ${recordingState.value}" }
        }
        mediaRecorder.setOnErrorListener { _, what, extra ->
            logger.e { "[onRecorderError] what: $what, extra: $extra" }
        }
        mediaRecorder.setOnInfoListener { _, what, extra ->
            logger.i { "[onRecorderInfo] what: $what, extra: $extra" }
        }
        mediaRecorder.setOnCurrentRecordingDurationChangedListener { durationMs ->
            scope.launch(DispatcherProvider.Main) {
                val state = recordingState.value
                logger.v { "[onRecorderDurationChanged] duration: $durationMs, state: $state" }
                if (state is RecordingState.Recording) {
                    // TODO make duration Int
                    setState(state.copy(duration = durationMs.toInt()))
                }
            }
        }
        mediaRecorder.setOnMaxAmplitudeSampledListener { maxAmplitude ->
            scope.launch(DispatcherProvider.Main) {
                saveSamples(maxAmplitude)
                processWave(maxAmplitude)
            }
        }
    }

    // called each 10ms
    private fun saveSamples(maxAmplitude: Int) {
        samplesBuffer.add(maxAmplitude)
        if (samplesBuffer.size < samplesBufferLimit) {
            return
        }
        val amplitude = samplesBuffer.max()
        samplesBuffer.clear()
        samples.add(amplitude)
        if (samples.size > samplesLimit) {
            val newSamples = samples.downsampleMax(samplesTarget)
            samples.clear()
            samples.addAll(newSamples)
            samplesBufferLimit *= samplesLimit / samplesTarget
            logger.v { "[saveSamples] reached samples limit; samplesBufferLimit: $samplesBufferLimit" }
        }
    }

    private fun processWave(maxAmplitude: Int) {
        waveformBuffer[waveformBufferCount++] = maxAmplitude
        if (waveformBufferCount < waveformBuffer.size) {
            // logger.v { "[processWave] skip ($waveformBufferCount): $maxAmplitude" }
            return
        }
        val amplitude = waveformBuffer.downsampleMax()
        val normalized = normalize(amplitude)
        // logger.w { "[processWave] amplitudeOf($waveformBufferCount): $amplitude ($normalized)" }
        waveformBufferCount = 0

        waveform.add(normalized)
        val state = recordingState.value
        if (state is RecordingState.Recording) {
            logger.v { "[processWave] waveform.size($normalized): ${waveform.size}" }
            setState(state.copy(waveform = ArrayList(waveform)))
        }
    }

    suspend fun startRecording() {
        val state = this.recordingState.value
        if (state !is RecordingState.Idle) {
            logger.w { "[startRecording] rejected (state is not Idle): $state" }
            return
        }
        logger.i { "[startRecording] state: $state" }
        val recordingName = "audio_recording_${Date()}.aac"
        // Reset pending flags before async work - we only want to detect
        // cancellations/locks that happen during the mediaRecorder.startAudioRecording() call
        pendingCancel.set(false)
        pendingLock.set(false)
        // Call on Dispatchers.IO because it accesses file system
        withContext(DispatcherProvider.IO) {
            mediaRecorder.startAudioRecording(recordingName, realPollingInterval.toLong())
        }
        // Check if cancelRecording() was called during the mediaRecorder.startAudioRecording
        if (pendingCancel.getAndSet(false)) {
            logger.i { "[startRecording] applying pending cancel" }
            mediaRecorder.release()
            clearData()
            return
        }
        // Check if lockRecording() was called during the mediaRecorder.startAudioRecording
        if (pendingLock.getAndSet(false)) {
            logger.i { "[startRecording] applying pending lock" }
            setState(RecordingState.Locked(0, emptyList()))
            return
        }
        setState(RecordingState.Hold())
    }

    fun holdRecording(offset: Pair<Float, Float>? = null) {
        val state = this.recordingState.value
        if (state !is RecordingState.Hold) {
            logger.w { "[holdRecording] rejected (state is not Hold): $state" }
            return
        }
        if (offset == null) {
            logger.v { "[holdRecording] rejected (offset is null)" }
            return
        }
        logger.v { "[holdRecording] offset: Offset(${offset.first}:${offset.second})" }
        setState(state.copy(offset = offset))
    }

    fun lockRecording() {
        val state = this.recordingState.value
        if (state is RecordingState.Idle) {
            // Set pending flag if state is Idle, to handle the case where this method is called while the async
            // method mediaRecorder.startAudioRecording is executing
            logger.i { "[lockRecording] state is Idle, setting pending lock" }
            pendingLock.set(true)
            return
        }
        if (state !is RecordingState.Hold) {
            logger.w { "[lockRecording] rejected (state is not Hold): $state" }
            return
        }
        logger.i { "[lockRecording] state: $state" }
        setState(RecordingState.Locked(state.durationInMs, state.waveform))
    }

    fun cancelRecording() {
        val state = this.recordingState.value
        if (state is RecordingState.Idle) {
            // Set pending flag if state is Idle, to handle the case where this method is called while the async
            // method mediaRecorder.startAudioRecording is executing
            logger.i { "[cancelRecording] state is Idle, setting pending cancel" }
            pendingCancel.set(true)
            return
        }
        logger.i { "[cancelRecording] state: $state" }
        mediaRecorder.release()
        if (state is RecordingState.Overview && state.isPlaying) {
            audioPlayer.resetAudio(state.playingId)
        }
        clearData()
        setState(RecordingState.Idle)
    }

    fun toggleRecordingPlayback() {
        val state = this.recordingState.value
        if (state !is RecordingState.Overview) {
            logger.v { "[toggleRecordingPlayback] rejected (state is not Locked): $state" }
            return
        }
        logger.i { "[toggleRecordingPlayback] state: $state, playerState: ${audioPlayer.currentState}" }
        val audioFile = state.attachment.upload ?: run {
            logger.v { "[toggleRecordingPlayback] rejected (audioFile is null)" }
            return
        }
        if (state.hasPlayingId && state.playingId == audioPlayer.currentPlayingId) {
            if (state.isPlaying) {
                logger.d { "[toggleRecordingPlayback] pause playback" }
                audioPlayer.pause()
                setState(state.copy(isPlaying = false))
            } else {
                logger.d { "[toggleRecordingPlayback] resume playback" }
                audioPlayer.resume(state.playingId)
                setState(state.copy(isPlaying = true))
            }
            return
        }
        val audioHash = state.attachment.audioHash
        logger.d { "[toggleRecordingPlayback] start playback: $audioHash" }
        audioPlayer.registerOnProgressStateChange(audioHash, ::onAudioPlayingProgress)
        audioPlayer.registerOnAudioStateChange(audioHash, ::onAudioStateChanged)
        audioPlayer.play(fileToUri(audioFile), audioHash)
        setState(
            state.copy(
                isPlaying = true,
                playingId = audioHash,
            ),
        )
    }

    private fun onAudioStateChanged(playbackState: AudioState) {
        val state = this.recordingState.value
        if (state !is RecordingState.Overview) {
            logger.d { "[onAudioStateChanged] rejected (state is not Overview): $state" }
            return
        }
        logger.d { "[onAudioStateChanged] playbackState: $playbackState" }
        setState(
            state.copy(
                isPlaying = playbackState == AudioState.PLAYING,
                playingProgress = when (playbackState) {
                    AudioState.PLAYING,
                    AudioState.PAUSE,
                    -> state.playingProgress

                    else -> 0f
                },
            ),
        )
    }

    private fun onAudioPlayingProgress(progressState: ProgressData) {
        val curState = this.recordingState.value
        if (curState is RecordingState.Overview) {
            setState(
                curState.copy(
                    isPlaying = true,
                    playingProgress = progressState.progress,
                    durationInMs = progressState.duration.takeIf { it > 0 } ?: curState.durationInMs,
                ),
            )
        }
    }

    suspend fun stopRecording() {
        val state = this.recordingState.value
        if (state !is RecordingState.Locked) {
            logger.w { "[stopRecording] rejected (state is not Locked): $state" }
            return
        }
        logger.i { "[stopRecording] no args: $state" }
        // Call on Dispatchers.IO because it accesses file system
        val result = withContext(DispatcherProvider.IO) {
            mediaRecorder.stopRecording()
        }
        if (result.isFailure) {
            logger.e { "[stopRecording] failed: ${result.errorOrNull()}" }
            clearData()
            setState(RecordingState.Idle)
            return
        }
        val adjusted = samples.downsampleMax(samplesTarget)
        val normalized = adjusted.normalize()
        clearData()
        val recorded = result.getOrThrow()
        logger.v { "[stopRecording] recorded: $recorded" }
        setState(RecordingState.Overview(recorded.durationInMs, normalized, recorded.attachment))
    }

    /**
     * Pauses the locked recording. If the recorder can't pause, the recording is stopped, so no audio is lost.
     */
    suspend fun pauseVoiceRecording() {
        val state = this.recordingState.value
        if (state !is RecordingState.Locked) {
            logger.w { "[pauseVoiceRecording] rejected (state is not Locked): $state" }
            return
        }
        logger.i { "[pauseVoiceRecording] state: $state" }
        when (val result = mediaRecorder.pauseRecording()) {
            is Result.Failure -> {
                logger.w { "[pauseVoiceRecording] failed, stopping instead: ${result.value}" }
                stopRecording()
            }

            is Result.Success -> setState(
                RecordingState.Overview(
                    durationInMs = result.value.durationInMs,
                    waveform = samples.downsampleMax(samplesTarget).normalize(),
                    attachment = result.value.attachment,
                    isPaused = true,
                ),
            )
        }
    }

    fun resumeVoiceRecording() {
        val state = this.recordingState.value
        if (state !is RecordingState.Overview || !state.isPaused) {
            logger.w { "[resumeVoiceRecording] rejected (state is not a paused Overview): $state" }
            return
        }
        logger.i { "[resumeVoiceRecording] state: $state" }
        // Stop the preview first, so the microphone doesn't record it
        resetPreview()
        val result = mediaRecorder.resumeRecording()
        if (result.isFailure) {
            logger.e { "[resumeVoiceRecording] failed: ${result.errorOrNull()}" }
            return
        }
        setState(RecordingState.Locked(state.durationInMs, ArrayList(waveform)))
    }

    fun seekRecordingTo(progress: Float) {
        val state = this.recordingState.value
        if (state !is RecordingState.Overview) {
            logger.w { "[seekRecordingTo] rejected (state is not Overview)" }
            return
        }
        state.attachment.upload ?: run {
            logger.w { "[seekRecordingTo] rejected (audioFile is null)" }
            return
        }
        // The slider can be dragged past its ends
        val validProgress = progress.coerceIn(0f, 1f)
        val positionInMs = (validProgress * state.durationInMs).toInt()
        logger.i { "[seekRecordingTo] progress: $progress (${positionInMs}ms), state: $state" }
        val audioHash = state.attachment.audioHash
        audioPlayer.seekTo(positionInMs, audioHash)
        setState(state.copy(playingProgress = validProgress))
    }

    fun pauseRecording() {
        val state = this.recordingState.value
        if (state !is RecordingState.Overview) {
            logger.w { "[pauseRecording] rejected (state is not Overview)" }
            return
        }
        logger.i { "[pauseRecording] state: $state" }
        audioPlayer.startSeek(state.playingId)
        setState(state.copy(isPlaying = false))
    }

    suspend fun completeRecordingSync(): Result<Attachment> {
        val state = this.recordingState.value
        logger.w { "[completeRecordingSync] state: $state" }
        if (state is RecordingState.Idle) {
            logger.w { "[completeRecordingSync] rejected (state is Idle)" }
            return Result.Failure(Error.GenericError("Recording is in Idle state"))
        }
        if (state is RecordingState.Overview && !state.isPaused) {
            logger.d { "[completeRecordingSync] completing from Overview state" }
            resetPreview()
            clearData()
            val attachment = state.attachment.copy(
                extraData = state.attachment.extraData + mapOf(
                    EXTRA_WAVEFORM_DATA to state.waveform,
                ),
            )
            setState(RecordingState.Idle)
            return Result.Success(attachment)
        }
        resetPreview()
        // Call on Dispatchers.IO because it accesses file system
        val result = withContext(DispatcherProvider.IO) {
            mediaRecorder.stopRecording()
        }
        // The preview can be played again while the recorder stops
        resetPreview()
        when (result) {
            is Result.Failure -> {
                logger.e { "[completeRecordingSync] failed: ${result.value}" }
                clearData()
                setState(RecordingState.Idle)
                return result
            }

            is Result.Success -> {
                logger.d { "[completeRecordingSync] complete from state: $state" }
                val adjusted = samples.downsampleMax(samplesTarget)
                val normalized = adjusted.normalize()
                clearData()
                val attachment = result.value.attachment
                val attachmentWithWaveform = attachment.copy(
                    extraData = attachment.extraData + mapOf(EXTRA_WAVEFORM_DATA to normalized),
                )
                setState(RecordingState.Idle)
                return Result.Success(attachmentWithWaveform)
            }
        }
    }

    suspend fun completeRecording() {
        val state = this.recordingState.value
        logger.w { "[completeRecording] state: $state" }
        if (state is RecordingState.Idle) {
            logger.w { "[completeRecording] rejected (state is Idle)" }
            return
        }
        if (state is RecordingState.Overview && !state.isPaused) {
            logger.d { "[completeRecording] completing from Overview state" }
            audioPlayer.resetAudio(state.playingId)
            clearData()
            val complete = RecordingState.Complete(
                state.attachment.copy(
                    extraData = state.attachment.extraData + mapOf(EXTRA_WAVEFORM_DATA to state.waveform),
                ),
            )
            // Run on Dispatchers.Main to ensure both state updates are published in order (complete and idle)
            withContext(DispatcherProvider.Main) {
                setState(complete)
                setState(RecordingState.Idle)
            }
            return
        }
        resetPreview()
        // Run on Dispatchers.IO because it accesses file system
        val result = withContext(DispatcherProvider.IO) {
            mediaRecorder.stopRecording()
        }
        // The preview can be played again while the recorder stops
        resetPreview()
        if (result.isFailure) {
            logger.e { "[completeRecording] failed: ${result.errorOrNull()}" }
            clearData()
            setState(RecordingState.Idle)
            return
        }
        val adjusted = samples.downsampleMax(samplesTarget)
        val normalized = adjusted.normalize()
        clearData()
        val recorded = result.getOrThrow().let {
            it.copy(
                attachment = it.attachment.copy(
                    extraData = it.attachment.extraData + mapOf(EXTRA_WAVEFORM_DATA to normalized),
                ),
            )
        }
        logger.d { "[completeRecording] complete from state: $state" }
        // Run on Dispatchers.Main to ensure both state updates are published in order (complete and idle)
        withContext(DispatcherProvider.Main) {
            setState(RecordingState.Complete(recorded.attachment))
            setState(RecordingState.Idle)
        }
    }

    private fun resetPreview() {
        val state = this.recordingState.value
        if (state is RecordingState.Overview && state.hasPlayingId) {
            audioPlayer.resetAudio(state.playingId)
            setState(state.copy(isPlaying = false, playingProgress = 0f, playingId = -1))
        }
    }

    fun onCleared() {
        logger.i { "[onCleared] no args" }
        mediaRecorder.release()
        val state = this.recordingState.value
        if (state is RecordingState.Overview) {
            audioPlayer.resetAudio(state.playingId)
        }
        clearData()
    }

    private fun clearData() {
        logger.v { "[clearData] no args" }
        waveform.clear()
        waveformBuffer.fill(0)
        waveformBufferCount = 0
        samples.clear()
        samplesBuffer.clear()
        samplesBufferLimit = 1
        pendingCancel.set(false)
        pendingLock.set(false)
        setState(RecordingState.Idle)
    }

    private fun setState(state: RecordingState) {
        recordingState.value = state
    }

    private fun List<Int>.normalize(): List<Float> {
        return map(::normalize)
    }

    private fun normalize(amplitude: Int): Float {
        if (amplitude <= 0) return 0f
        val decibels = (20 * log10(amplitude / MaxAmplitude)).coerceIn(-NoiseFloor, 0f)
        return (decibels + NoiseFloor) / NoiseFloor
    }

    private fun List<Int>.downsampleMax(targetSamples: Int): List<Int> {
        val sourceSamples = size
        val sourceStep = sourceSamples / targetSamples
        val target = ArrayList<Int>(targetSamples)
        for (targetIndex in 0 until targetSamples) {
            var max = 0
            for (sourceIndex in 0 until sourceStep) {
                val sourceSample = this[targetIndex * sourceStep + sourceIndex]
                max = maxOf(max, sourceSample)
            }
            target.add(max)
        }
        return target
    }

    private fun IntArray.downsampleMax(): Int {
        return max()
    }

    companion object {
        /**
         * Max value for 16-bit PCM audio, as returned by [android.media.MediaRecorder.getMaxAmplitude].
         */
        private val MaxAmplitude = Short.MAX_VALUE.toFloat()

        /**
         * Noise floor in dB. Amplitudes below this threshold are treated as silence.
         */
        private const val NoiseFloor = 50f
    }
}
