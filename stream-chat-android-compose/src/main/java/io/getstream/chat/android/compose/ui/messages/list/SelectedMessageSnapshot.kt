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

package io.getstream.chat.android.compose.ui.messages.list

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import io.getstream.chat.android.ui.common.state.messages.list.MessagePosition

/**
 * Snapshot of the selected message's window-space bounds, its group position in the list, and the channel values its
 * footer needs to show the played mark.
 */
internal data class SelectedMessageSnapshot(
    val bounds: Rect,
    val groupPosition: MessagePosition,
    val playedMarksEnabled: Boolean = false,
    val channelMemberCount: Int = 0,
)

/**
 * CompositionLocal that provides a mutable holder for the selected message's snapshot.
 */
internal val LocalSelectedMessageSnapshot: ProvidableCompositionLocal<MutableState<SelectedMessageSnapshot?>> =
    compositionLocalOf { mutableStateOf(null) }
