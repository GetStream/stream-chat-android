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

internal class UnifiedSearchScreenSnapshotTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(deviceConfig = PIXEL_4A_HDPI)

    @get:Rule
    val timeZoneRule = DefaultTimeZoneRule()

    @Test
    fun `empty field`() {
        snapshot { UnifiedSearchEmpty() }
    }

    @Test
    fun loading() {
        snapshot { UnifiedSearchLoading() }
    }

    @Test
    fun results() {
        snapshot { UnifiedSearchResults() }
    }

    @Test
    fun `results without people`() {
        snapshot { UnifiedSearchResultsWithoutPeople() }
    }

    @Test
    fun `no results`() {
        snapshot { UnifiedSearchNoResults() }
    }

    @Test
    fun `request failed`() {
        snapshot { UnifiedSearchFailed() }
    }

    @Test
    fun `messages section failed`() {
        snapshot { UnifiedSearchSectionFailed() }
    }

    @Test
    fun `query too long`() {
        snapshot { UnifiedSearchQueryTooLong() }
    }

    @Test
    fun `see all messages`() {
        snapshot { UnifiedSearchSeeAllMessages() }
    }

    @Test
    fun `see all messages when the next page failed`() {
        snapshot { UnifiedSearchSeeAllLoadMoreFailed() }
    }

    @Test
    fun opening() {
        snapshot { UnifiedSearchOpening() }
    }

    @Test
    fun `open failed`() {
        snapshot { UnifiedSearchOpenFailed() }
    }

    @Test
    fun `results in dark mode`() {
        snapshot(isInDarkMode = true) { UnifiedSearchResults() }
    }

    @Test
    fun `messages section failed in dark mode`() {
        snapshot(isInDarkMode = true) { UnifiedSearchSectionFailed() }
    }

    @Test
    fun `query too long in dark mode`() {
        snapshot(isInDarkMode = true) { UnifiedSearchQueryTooLong() }
    }
}
