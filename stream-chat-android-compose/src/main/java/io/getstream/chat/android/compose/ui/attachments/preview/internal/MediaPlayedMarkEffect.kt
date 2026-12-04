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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.media3.common.Player
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.ui.common.feature.messages.list.MessagePlayedMarker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

private const val PlaybackPollIntervalMs = 200L

/**
 * Marks [message] as played once the playback of [player] advances past the position where it started, so a tap,
 * loading and buffering do not count. It marks the latest [message] with that id. Once the mark is known to be sent,
 * it stops until the id of [message] or [mediaKey] changes, for example when the gallery moves to another page, also
 * across a new [player] and a recreated screen, such as after a rotation. When the request fails, the next play
 * sends it again.
 *
 * @param player The player of the media, or null while there is none.
 * @param message The message that holds the media, or null when it is unknown.
 * @param mediaKey Identifies the media the player plays, so a new media starts a new count.
 */
@Composable
internal fun MediaPlayedMarkEffect(
    player: Player?,
    message: Message?,
    mediaKey: Any?,
) {
    if (LocalInspectionMode.current) return
    val marker = remember { MessagePlayedMarker(ChatClient.instance()) }
    val currentMessage by rememberUpdatedState(message)
    var marked by rememberSaveable(message?.id, mediaKey) { mutableStateOf(false) }
    LaunchedEffect(player, message?.id, mediaKey) {
        val activePlayer = player ?: return@LaunchedEffect
        if (message == null || marked) return@LaunchedEffect
        val isPlaying = MutableStateFlow(activePlayer.isPlaying)
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying.value = playing
            }
        }
        activePlayer.addListener(listener)
        try {
            markOnEachPlay(
                isPlaying = isPlaying,
                currentPosition = activePlayer::getCurrentPosition,
                isMarked = { marked },
                mark = { currentMessage?.let { latestMessage -> marker.markPlayed(latestMessage) { marked = true } } },
            )
        } finally {
            activePlayer.removeListener(listener)
        }
    }
}

/**
 * Calls [mark] each time a play advances, until [isMarked] is true. Only a new play counts as the next one: after
 * [mark], it waits for the playback to stop first.
 *
 * @param isPlaying Whether the player is playing.
 * @param currentPosition Reads the current playback position, in milliseconds.
 * @param isMarked Whether the mark is known to be sent.
 * @param mark Sends the mark.
 */
internal suspend fun markOnEachPlay(
    isPlaying: StateFlow<Boolean>,
    currentPosition: () -> Long,
    isMarked: () -> Boolean,
    mark: () -> Unit,
) {
    while (!isMarked()) {
        awaitPlaybackAdvance(isPlaying, currentPosition)
        mark()
        isPlaying.first { !it }
    }
}

/**
 * Suspends until the playback advances: the position moves past the one it had when playing started. A pause before
 * that starts the count again from the position where playing resumes.
 *
 * @param isPlaying Whether the player is playing.
 * @param currentPosition Reads the current playback position, in milliseconds.
 */
internal suspend fun awaitPlaybackAdvance(
    isPlaying: StateFlow<Boolean>,
    currentPosition: () -> Long,
) {
    while (true) {
        isPlaying.first { it }
        val startPosition = currentPosition()
        while (isPlaying.value) {
            delay(PlaybackPollIntervalMs)
            if (currentPosition() > startPosition) return
        }
    }
}
