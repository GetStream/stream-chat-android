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

package io.getstream.chat.android.compose.viewmodel.messages

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.audio.AudioPlayer
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.ui.common.feature.messages.list.AudioPlayerController
import io.getstream.chat.android.ui.common.feature.messages.list.MessagePlayedMarker
import io.getstream.chat.android.ui.common.state.messages.list.AudioPlayerState
import kotlinx.coroutines.flow.StateFlow

/**
 * ViewModel class for the AudioPlayer.
 */
public class AudioPlayerViewModel(
    private val controller: AudioPlayerController,
) : ViewModel() {

    /**
     * State of the audio player.
     */
    public val state: StateFlow<AudioPlayerState> = controller.state

    override fun onCleared() {
        super.onCleared()
        controller.reset()
    }

    /**
     *  Play or pause the audio.
     */
    public fun playOrPause(attachment: Attachment) {
        controller.togglePlayback(attachment)
    }

    /**
     * Play or pause the audio of a message. Once the playback advances, another user's message is marked as played
     * for the current user, when the channel supports played marks.
     *
     * @param attachment The audio attachment to play or pause.
     * @param message The message that holds [attachment].
     */
    public fun playOrPause(attachment: Attachment, message: Message) {
        controller.togglePlayback(attachment, message)
    }

    /**
     * Pause any running audio.
     */
    public fun pause() {
        controller.pause()
    }

    /**
     * Change the speed of the audio.
     */
    public fun changeSpeed(attachment: Attachment) {
        controller.changeSpeed(attachment)
    }

    /**
     * Seek to a specific progress in the audio.
     */
    public fun seekTo(attachment: Attachment, progress: Float) {
        controller.seekTo(attachment, progress)
    }

    /**
     * Start seeking the audio.
     */
    public fun startSeek(attachment: Attachment) {
        controller.startSeek(attachment)
    }

    /**
     * Stop seeking the audio.
     */
    public fun reset(attachment: Attachment) {
        controller.resetAudio(attachment)
    }
}

/**
 * The [AudioPlayerViewModelFactory] used by the built-in audio attachment components: it plays from the uploaded
 * asset, falling back to the local file while the attachment is still being uploaded.
 */
internal fun defaultAudioPlayerViewModelFactory(): AudioPlayerViewModelFactory = AudioPlayerViewModelFactory(
    getAudioPlayer = { ChatClient.instance().audioPlayer },
    getRecordingUri = { it.assetUrl ?: it.upload?.toUri()?.toString() },
    getPlayedMarker = { MessagePlayedMarker(ChatClient.instance()) },
)

@InternalStreamChatApi
public class AudioPlayerViewModelFactory(
    private val getAudioPlayer: () -> AudioPlayer,
    private val getRecordingUri: (Attachment) -> String?,
    private val getPlayedMarker: () -> MessagePlayedMarker? = { null },
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AudioPlayerViewModel(AudioPlayerController(getAudioPlayer(), getRecordingUri, getPlayedMarker())) as T
    }
}
