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

package io.getstream.chat.android.compose.ui.search

import app.cash.paparazzi.Paparazzi
import io.getstream.chat.android.compose.ui.DefaultTimeZoneRule
import io.getstream.chat.android.compose.ui.PIXEL_4A_HDPI
import io.getstream.chat.android.compose.ui.PaparazziComposeTest
import org.junit.Rule
import org.junit.Test

/**
 * The unified search at a large font scale: the channel of a message row moves to its own line and its text wraps.
 */
internal class UnifiedSearchLargeFontSnapshotTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(deviceConfig = PIXEL_4A_HDPI.copy(fontScale = 1.3f))

    @get:Rule
    val timeZoneRule = DefaultTimeZoneRule()

    @Test
    fun results() {
        snapshot { UnifiedSearchResults() }
    }

    @Test
    fun `see all messages`() {
        snapshot { UnifiedSearchSeeAllMessages() }
    }
}

/**
 * The unified search at the largest font scales: the name of a message row also wraps, its date moves to the last
 * line, and "See all" moves below the title of its section.
 */
internal class UnifiedSearchLargestFontSnapshotTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(deviceConfig = PIXEL_4A_HDPI.copy(fontScale = 1.8f))

    @get:Rule
    val timeZoneRule = DefaultTimeZoneRule()

    @Test
    fun results() {
        snapshot { UnifiedSearchResults() }
    }

    @Test
    fun `see all messages`() {
        snapshot { UnifiedSearchSeeAllMessages() }
    }
}
