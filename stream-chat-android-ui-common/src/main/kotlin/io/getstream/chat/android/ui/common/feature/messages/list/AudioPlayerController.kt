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

import androidx.collection.IntFloatMap
import androidx.collection.MutableIntFloatMap
import io.getstream.chat.android.client.audio.AudioPlayer
import io.getstream.chat.android.client.audio.AudioState
import io.getstream.chat.android.client.audio.ProgressData
import io.getstream.chat.android.client.audio.audioHash
import io.getstream.chat.android.client.extensions.durationInMs
import io.getstream.chat.android.client.extensions.waveformData
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.ui.common.state.messages.list.AudioPlayerState
import io.getstream.chat.android.ui.common.utils.extensions.isPlayableAudio
import io.getstream.log.taggedLogger
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Controls the playback of audio attachments and holds its [state].
 *
 * @param audioPlayer The player that plays the audio.
 * @param getRecordingUri Resolves the URI to play for an attachment.
 * @param playedMarker Marks a message as played once the playback of its audio advances. Null marks nothing.
 */
@InternalStreamChatApi
public class AudioPlayerController(
    private val audioPlayer: AudioPlayer,
    private val getRecordingUri: (Attachment) -> String?,
    private val playedMarker: MessagePlayedMarker? = null,
) {

    private val logger by taggedLogger("Chat:AudioPlayerController")

    public val state: MutableStateFlow<AudioPlayerState> = MutableStateFlow(
        AudioPlayerState(getRecordingUri = getRecordingUri),
    )

    /**
     * A seek requested before the track duration was known, held as a fraction until a duration arrives and it can
     * be converted to a position. Regular audio files carry no duration of their own.
     */
    private var pendingSeek: Pair<Int, Float>? = null

    /**
     * The message to mark as played once the playback of the track started by the last [togglePlayback] advances
     * past the position where it started, so loading and buffering do not count.
     */
    private var pendingPlaybackStart: PendingPlaybackStart? = null

    public fun resetAudio(attachment: Attachment) {
        if (attachment.isPlayableAudio().not()) {
            logger.v { "[resetAudio] rejected (not a playable audio): ${attachment.type}" }
            return
        }
        getRecordingUri(attachment) ?: run {
            logger.v { "[resetAudio] rejected (no recordingUri): $attachment" }
            return
        }
        val audioHash = attachment.audioHash
        val curState = state.value
        if (curState.current.playingId != audioHash) {
            logger.v { "[resetAudio] rejected (not playing): $audioHash" }
            return
        }
        pendingSeek = null
        audioPlayer.resetAudio(audioHash)
    }

    /**
     * Plays or pauses a playable audio attachment: a voice recording or a regular audio file.
     *
     * @param attachment The attachment to play or pause.
     * @param message The message that holds [attachment], marked as played once its playback advances. Null, as in
     * the composer, marks nothing.
     */
    public fun togglePlayback(attachment: Attachment, message: Message? = null) {
        if (attachment.isPlayableAudio().not()) {
            logger.v { "[togglePlayback] rejected (not a playable audio): ${attachment.type}" }
            return
        }
        getRecordingUri(attachment) ?: run {
            logger.v { "[togglePlayback] rejected (no recordingUri): $attachment" }
            return
        }
        val audioHash = attachment.audioHash
        val curState = state.value
        val currentPlayingId = audioPlayer.currentPlayingId
        val isCurrentTrack = curState.current.playingId == audioHash
        val isProgressRunning = curState.current.playingProgress.let { it > 0 && it < 1 }
        logger.d {
            "[togglePlayback] audioHash: $audioHash, currentPlayingId; $currentPlayingId, " +
                "isCurrentTrack: $isCurrentTrack, isProgressRunning: $isProgressRunning, state: ${curState.stringify()}"
        }

        val hasPartialProgress = isCurrentTrack && isProgressRunning
        val isLoadedInPlayer = currentPlayingId == audioHash
        pendingPlaybackStart = message?.let { PendingPlaybackStart(audioHash = audioHash, message = it) }
        when {
            // Audio is partially played and currently loaded -> toggle play/pause
            hasPartialProgress && isLoadedInPlayer -> {
                if (curState.current.isPlaying) pause() else resume()
            }
            // Audio is partially played but another audio is loaded -> save progress and switch
            hasPartialProgress -> {
                setState(curState.copy(seekTo = curState.seekTo + (audioHash to curState.current.playingProgress)))
                play(attachment)
            }
            // No prior progress -> start from the beginning
            else -> play(attachment)
        }
    }

    public fun changeSpeed(attachment: Attachment) {
        if (attachment.isPlayableAudio().not()) {
            logger.v { "[changeSpeed] rejected (not a playable audio): ${attachment.type}" }
            return
        }
        getRecordingUri(attachment) ?: run {
            logger.v { "[changeSpeed] rejected (no recordingUri): $attachment" }
            return
        }
        val audioHash = attachment.audioHash
        val newSpeed = audioPlayer.changeSpeed(audioHash)
        val curState = state.value
        val isCurrentlyPlaying = curState.current.playingId == audioHash
        val newState = curState.copy(
            current = if (isCurrentlyPlaying) {
                curState.current.copy(playingSpeed = newSpeed)
            } else {
                curState.current
            },
            speeds = curState.speeds + (audioHash to newSpeed),
        )
        setState(newState)
    }

    public fun startSeek(attachment: Attachment) {
        if (attachment.isPlayableAudio().not()) {
            logger.v { "[startSeek] rejected (not a playable audio): ${attachment.type}" }
            return
        }
        getRecordingUri(attachment) ?: run {
            logger.v { "[startSeek] rejected (no recordingUri): $attachment" }
            return
        }
        val audioHash = attachment.audioHash
        val curState = state.value
        if (curState.current.playingId != audioHash) {
            logger.v { "[startSeek] rejected (not playing): $audioHash" }
            return
        }
        logger.i { "[startSeek] audioHash: ${curState.current.playingId}" }
        audioPlayer.startSeek(curState.current.playingId)

        val audioState = audioPlayer.currentState
        val newState = curState.copy(
            current = when (curState.current.playingId == audioHash) {
                true -> curState.current.copy(
                    isPlaying = audioState == AudioState.PLAYING,
                    isSeeking = true,
                )

                else -> curState.current
            },
        )
        setState(newState)
    }

    public fun seekTo(attachment: Attachment, progress: Float) {
        if (attachment.isPlayableAudio().not()) {
            logger.v { "[seekTo] rejected (not a playable audio): ${attachment.type}" }
            return
        }
        getRecordingUri(attachment) ?: run {
            logger.v { "[seekTo] rejected (no recordingUri): $attachment" }
            return
        }
        val audioHash = attachment.audioHash
        val curState = state.value
        val isCurrentAudio = curState.current.playingId == audioHash
        val durationInMs = curState.trackDurationInMs(attachment)
        val positionInMs = (progress * durationInMs).toInt()
        logger.i {
            "[seekTo] isCurrentAudio: $isCurrentAudio, positionInMs: $positionInMs, " +
                "audioHash: $audioHash, state: ${curState.stringify()}"
        }
        if (durationInMs > 0) {
            audioPlayer.seekTo(positionInMs, audioHash)
        } else {
            pendingSeek = audioHash to progress
            logger.v { "[seekTo] pending seek fraction: $progress" }
        }

        val newState = curState.copy(
            current = when (isCurrentAudio) {
                true -> curState.current.copy(
                    isSeeking = false,
                    playingProgress = progress,
                    playbackInMs = positionInMs,
                )

                else -> curState.current
            },
            seekTo = curState.seekTo + (audioHash to progress),
        )
        setState(newState)
    }

    /**
     * Plays a playable audio attachment: a voice recording or a regular audio file.
     *
     * @param attachment The attachment to play.
     */
    public fun play(attachment: Attachment) {
        if (attachment.isPlayableAudio().not()) {
            logger.v { "[play] rejected (not a playable audio): ${attachment.type}" }
            return
        }
        val recordingUri = getRecordingUri(attachment) ?: run {
            logger.v { "[play] rejected (no recordingUri): $attachment" }
            return
        }

        val curState = state.value
        val audioHash = attachment.audioHash
        val waveform = attachment.waveformData ?: emptyList()
        var playbackInMs = audioPlayer.getCurrentPositionInMs(audioHash)
        val durationInMs = curState.trackDurationInMs(attachment)
        val seekTo = curState.seekTo.getOrDefault(audioHash, 0f)
        pendingSeek = null
        if (seekTo > 0) {
            if (durationInMs > 0) {
                playbackInMs = (seekTo * durationInMs).toInt()
                logger.v { "[play] seekTo: $playbackInMs" }
            } else {
                pendingSeek = audioHash to seekTo
                logger.v { "[play] pending seek fraction: $seekTo" }
            }
        }
        logger.d { "[play] audioHash: $audioHash, playbackInMs: $playbackInMs, state: ${curState.stringify()}" }

        // Set the initial state first cause the audio player may emit progress before the state is updated
        val initialState = curState.newCurrentState(audioHash, recordingUri, waveform, playbackInMs, durationInMs)
        setState(initialState)

        if (seekTo > 0 && pendingSeek == null) audioPlayer.seekTo(playbackInMs, audioHash)
        audioPlayer.registerOnAudioStateChange(audioHash, this::onAudioStateChanged)
        audioPlayer.registerOnProgressStateChange(audioHash, this::onAudioPlayingProgress)
        audioPlayer.registerOnSpeedChange(audioHash, this::onAudioPlayingSpeed)
        audioPlayer.play(recordingUri, audioHash)

        val audioState = audioPlayer.currentState
        val nowState = state.value
        val newState = nowState.copy(
            current = nowState.current.copy(
                isLoading = audioState == AudioState.LOADING,
                isPlaying = audioState == AudioState.PLAYING,
            ),
        )
        setState(newState)
    }

    /**
     * Pauses the current audio recording.
     */
    public fun pause() {
        val curState = state.value
        if (curState.current.playingId == NO_ID) {
            logger.v { "[pause] rejected (no playingId)" }
            return
        }
        if (curState.current.isPlaying.not()) {
            logger.d { "[pause] rejected (not playing)" }
            return
        }
        logger.d { "[pause] audioHash: ${curState.current.playingId}" }
        audioPlayer.pause()
    }

    /**
     * Resumes the current audio recording.
     */
    public fun resume() {
        val curState = state.value
        if (curState.current.playingId == NO_ID) {
            logger.v { "[resume] rejected (no playingId)" }
            return
        }
        if (curState.current.isPlaying) {
            logger.v { "[resume] rejected (already playing)" }
            return
        }
        val playerState = audioPlayer.currentState
        val isIdleOrPaused = playerState == AudioState.IDLE || playerState == AudioState.PAUSE
        if (isIdleOrPaused.not()) {
            logger.v { "[resume] rejected (not idle or paused): $playerState" }
            return
        }
        val audioHash = curState.current.playingId
        logger.d { "[resume] audioHash: $audioHash" }
        audioPlayer.resume(audioHash)
    }

    /**
     * Resets the current audio recording.
     */
    public fun reset() {
        val curState = state.value
        logger.d { "[reset] state.playingId: ${curState.current.playingId}" }
        pendingSeek = null
        pendingPlaybackStart = null
        audioPlayer.reset()
        setState(AudioPlayerState(getRecordingUri = getRecordingUri))
    }

    private fun onAudioStateChanged(playbackState: AudioState) {
        val curState = state.value
        if (curState.current.playingId == NO_ID) {
            logger.v { "[onAudioStateChanged] rejected (no playingId)" }
            return
        }
        logger.d { "[onAudioStateChanged] playbackState: $playbackState" }
        val newState = curState.copy(
            current = curState.current.copy(
                isLoading = playbackState == AudioState.LOADING,
                isPlaying = playbackState == AudioState.PLAYING,
            ),
        )
        setState(newState)
    }

    private fun onAudioPlayingProgress(progressState: ProgressData) {
        val curState = state.value
        if (curState.current.playingId == NO_ID) {
            logger.v { "[onAudioPlayingProgress] rejected (no playingId)" }
            return
        }
        // The reported position predates a pending seek, so publish the seeked position rather than letting the
        // thumb drop to it first.
        var progress = progressState.progress
        var positionInMs = progressState.currentPosition
        pendingSeek?.let { (audioHash, fraction) ->
            if (audioHash == curState.current.playingId && progressState.duration > 0) {
                pendingSeek = null
                positionInMs = (fraction * progressState.duration).toInt()
                progress = fraction
                logger.i { "[onAudioPlayingProgress] applying pending seek: $positionInMs" }
                audioPlayer.seekTo(positionInMs, audioHash)
            }
        }
        onPlaybackProgress(audioHash = curState.current.playingId, positionInMs = positionInMs)
        val newState = curState.copy(
            current = curState.current.copy(
                isPlaying = true,
                playingProgress = progress,
                playbackInMs = positionInMs,
                durationInMs = progressState.duration,
            ),
            seekTo = curState.seekTo - curState.current.playingId,
        )
        setState(newState)
    }

    /**
     * Marks the pending message as played once the track's position moves past the first position it reported.
     */
    private fun onPlaybackProgress(audioHash: Int, positionInMs: Int) {
        val pending = pendingPlaybackStart?.takeIf { it.audioHash == audioHash } ?: return
        val startPositionInMs = pending.startPositionInMs
        when {
            startPositionInMs == null -> pendingPlaybackStart = pending.copy(startPositionInMs = positionInMs)
            positionInMs > startPositionInMs -> {
                pendingPlaybackStart = null
                logger.d { "[onPlaybackProgress] playback started; messageId: ${pending.message.id}" }
                playedMarker?.markPlayed(pending.message)
            }
        }
    }

    private fun onAudioPlayingSpeed(speed: Float) {
        val curState = state.value
        if (curState.current.playingId == NO_ID) {
            logger.v { "[onAudioPlayingSpeed] rejected (no playingId)" }
            return
        }
        logger.d { "[onAudioPlayingSpeed] speed: $speed, state: ${curState.stringify()}" }
        val audioHash = curState.current.playingId
        val newState = curState.copy(
            current = curState.current.copy(
                playingSpeed = speed,
            ),
            speeds = curState.speeds + (audioHash to speed),
        )
        setState(newState)
    }

    private fun setState(newState: AudioPlayerState) {
        state.value = newState
    }

    /**
     * Resolves the duration of [attachment] in milliseconds. Voice recordings carry it as an extra, while regular
     * audio files only expose it once the player has loaded the track.
     */
    private fun AudioPlayerState.trackDurationInMs(attachment: Attachment): Int =
        attachment.durationInMs?.takeIf { it > 0 }
            ?: current.durationInMs.takeIf { current.playingId == attachment.audioHash }
            ?: 0

    private fun AudioPlayerState.newCurrentState(
        audioHash: Int,
        recordingUri: String,
        waveform: List<Float>,
        playbackInMs: Int,
        durationInMs: Int,
    ): AudioPlayerState {
        return copy(
            current = AudioPlayerState.CurrentAudioState(
                playingId = audioHash,
                audioUri = recordingUri,
                waveform = waveform,
                durationInMs = durationInMs,
                playbackInMs = playbackInMs,
                playingProgress = if (durationInMs > 0) playbackInMs.toFloat() / durationInMs else 0f,
            ),
            seekTo = when (current.playingId != audioHash && current.playingId != NO_ID && current.playingProgress > 0) {
                true -> seekTo + (current.playingId to current.playingProgress)
                else -> seekTo
            },
        )
    }

    private data class PendingPlaybackStart(
        val audioHash: Int,
        val message: Message,
        val startPositionInMs: Int? = null,
    )

    private companion object {
        private const val NO_ID = -1
    }

    internal operator fun IntFloatMap.plus(that: Pair<Int, Float>): IntFloatMap {
        val newMap = MutableIntFloatMap(this.size + 1)
        this.forEach { key, value ->
            newMap[key] = value
        }
        val (key, value) = that
        newMap[key] = value
        return newMap
    }

    internal operator fun IntFloatMap.minus(key: Int): IntFloatMap {
        if (this.contains(key).not()) {
            return this
        }

        val newMap = MutableIntFloatMap(this.size)
        this.forEach { k, v ->
            if (k != key) {
                newMap[k] = v
            }
        }
        return newMap
    }
}
