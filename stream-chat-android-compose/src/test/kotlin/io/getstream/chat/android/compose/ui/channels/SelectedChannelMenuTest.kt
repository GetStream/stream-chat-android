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

package io.getstream.chat.android.compose.ui.channels

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.getstream.chat.android.compose.ui.PaparazziComposeTest
import io.getstream.chat.android.compose.ui.channels.info.SelectedChannelMenu
import io.getstream.chat.android.compose.ui.components.channels.ChannelOptionItemVisibility
import io.getstream.chat.android.compose.ui.theme.ChannelOptionsTheme
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.util.extensions.toSet
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.User
import io.getstream.chat.android.previewdata.PreviewChannelData
import io.getstream.chat.android.previewdata.PreviewUserData
import org.junit.Rule
import org.junit.Test
import java.util.Date

internal class SelectedChannelMenuTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_2)

    @Test
    fun `selected channel`() {
        snapshot {
            Box(modifier = Modifier.fillMaxSize()) {
                SelectedChannelMenu(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    selectedChannel = PreviewChannelData.channelWithManyMembers.copy(
                        ownCapabilities = ChannelCapabilities.toSet(),
                    ),
                    isMuted = false,
                    currentUser = PreviewUserData.user1,
                    onChannelOptionClick = {},
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun `selected channel in dark mode`() {
        snapshot(isInDarkMode = true) {
            Box(modifier = Modifier.fillMaxSize()) {
                SelectedChannelMenu(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    selectedChannel = PreviewChannelData.channelWithManyMembers.copy(
                        ownCapabilities = ChannelCapabilities.toSet(),
                    ),
                    isMuted = false,
                    currentUser = PreviewUserData.user1,
                    onChannelOptionClick = {},
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun `selected channel with mark as unread`() {
        snapshot {
            MarkUnreadMenu(read = null, isInDarkMode = false)
        }
    }

    @Test
    fun `selected channel with mark as read for soft unread channel`() {
        snapshot {
            MarkUnreadMenu(read = currentUserRead(softUnread = true), isInDarkMode = false)
        }
    }

    @Test
    fun `selected channel with mark as read for soft unread channel in dark mode`() {
        snapshot(isInDarkMode = true) {
            MarkUnreadMenu(read = currentUserRead(softUnread = true), isInDarkMode = true)
        }
    }

    @Test
    fun `selected channel with mark as read for channel with unread messages`() {
        snapshot {
            MarkUnreadMenu(read = currentUserRead(unreadMessages = 3), isInDarkMode = false)
        }
    }

    @Test
    fun `selected channel without the read events capability has no mark option`() {
        snapshot {
            MarkUnreadMenu(
                read = currentUserRead(softUnread = true),
                isInDarkMode = false,
                ownCapabilities = ChannelCapabilities.toSet() - ChannelCapabilities.READ_EVENTS,
            )
        }
    }

    @Test
    fun `selected channel without a current user has no mark option`() {
        snapshot {
            MarkUnreadMenu(read = currentUserRead(softUnread = true), isInDarkMode = false, currentUser = null)
        }
    }

    @Composable
    private fun MarkUnreadMenu(
        read: ChannelUserRead?,
        isInDarkMode: Boolean,
        ownCapabilities: Set<String> = ChannelCapabilities.toSet(),
        currentUser: User? = PreviewUserData.user1,
    ) {
        ChatTheme(
            isInDarkMode = isInDarkMode,
            channelOptionsTheme = ChannelOptionsTheme.defaultTheme(
                optionVisibility = ChannelOptionItemVisibility(isMarkUnreadChannelVisible = true),
            ),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SelectedChannelMenu(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    selectedChannel = PreviewChannelData.channelWithManyMembers.copy(
                        ownCapabilities = ownCapabilities,
                        read = listOfNotNull(read),
                    ),
                    isMuted = false,
                    currentUser = currentUser,
                    onChannelOptionClick = {},
                    onDismiss = {},
                )
            }
        }
    }

    private fun currentUserRead(unreadMessages: Int = 0, softUnread: Boolean = false) = ChannelUserRead(
        user = PreviewUserData.user1,
        lastReceivedEventDate = Date(0),
        unreadMessages = unreadMessages,
        lastRead = Date(0),
        lastReadMessageId = null,
        softUnread = softUnread,
    )
}
