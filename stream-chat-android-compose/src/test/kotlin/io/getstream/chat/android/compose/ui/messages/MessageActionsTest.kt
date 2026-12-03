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

package io.getstream.chat.android.compose.ui.messages

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import io.getstream.chat.android.compose.ui.PIXEL_2_HDPI
import io.getstream.chat.android.compose.ui.PaparazziComposeTest
import io.getstream.chat.android.compose.ui.components.messageactions.MessageActions
import io.getstream.chat.android.compose.ui.components.messageactions.MessageActionsForFailedMessage
import io.getstream.chat.android.compose.ui.components.messageactions.MessageActionsForIncomingMessage
import io.getstream.chat.android.compose.ui.components.messageactions.MessageActionsForOutgoingMessage
import io.getstream.chat.android.compose.ui.components.messageoptions.defaultMessageOptionsState
import io.getstream.chat.android.compose.ui.messages.list.LocalSelectedMessageSnapshot
import io.getstream.chat.android.compose.ui.messages.list.SelectedMessageSnapshot
import io.getstream.chat.android.compose.util.extensions.toSet
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.MarkGroup
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.previewdata.PreviewMessageData
import io.getstream.chat.android.previewdata.PreviewUserData
import io.getstream.chat.android.ui.common.state.messages.list.MessagePosition
import org.junit.Rule
import org.junit.Test

internal class MessageActionsTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(
        deviceConfig = PIXEL_2_HDPI,
        renderingMode = SessionParams.RenderingMode.SHRINK,
    )

    @Test
    fun `my message`() {
        snapshot(isInDarkMode = false) {
            MessageActionsForOutgoingMessage()
        }
    }

    @Test
    fun `my message in dark mode`() {
        snapshot(isInDarkMode = true) {
            MessageActionsForOutgoingMessage()
        }
    }

    @Test
    fun `their message`() {
        snapshot(isInDarkMode = false) {
            MessageActionsForIncomingMessage()
        }
    }

    @Test
    fun `their message in dark mode`() {
        snapshot(isInDarkMode = true) {
            MessageActionsForIncomingMessage()
        }
    }

    @Test
    fun `failed message`() {
        snapshot(isInDarkMode = false) {
            MessageActionsForFailedMessage()
        }
    }

    @Test
    fun `failed message in dark mode`() {
        snapshot(isInDarkMode = true) {
            MessageActionsForFailedMessage()
        }
    }

    @Test
    fun `my played message`() {
        val message = PreviewMessageData.message1.copy(
            user = PreviewUserData.user1,
            markGroups = mapOf(MessageMark.TYPE_PLAYED to MarkGroup(count = 1, latestBy = emptyList())),
        )
        val selectedMessageSnapshot = mutableStateOf<SelectedMessageSnapshot?>(
            SelectedMessageSnapshot(
                bounds = Rect.Zero,
                groupPosition = MessagePosition.NONE,
                playedMarksEnabled = true,
                channelMemberCount = 2,
            ),
        )
        snapshot(isInDarkMode = false) {
            CompositionLocalProvider(LocalSelectedMessageSnapshot provides selectedMessageSnapshot) {
                MessageActions(
                    message = message,
                    messageOptions = defaultMessageOptionsState(
                        selectedMessage = message,
                        currentUser = PreviewUserData.user1,
                        isInThread = false,
                        channel = Channel(ownCapabilities = ChannelCapabilities.toSet()),
                    ),
                    ownCapabilities = ChannelCapabilities.toSet(),
                    onMessageAction = {},
                    onShowMoreReactionsSelected = {},
                    currentUser = PreviewUserData.user1,
                )
            }
        }
    }
}
