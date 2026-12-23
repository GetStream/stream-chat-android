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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import io.getstream.chat.android.compose.ui.DefaultTimeZoneRule
import io.getstream.chat.android.compose.ui.PIXEL_4A_HDPI
import io.getstream.chat.android.compose.ui.PaparazziComposeTest
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The highlight behind the matches of the unified search. Cropped to its rows and in dark mode, because the light
 * highlight can go missing within the difference that a full screen snapshot tolerates.
 */
internal class UnifiedSearchHighlightSnapshotTest : PaparazziComposeTest {

    @get:Rule
    override val paparazzi = Paparazzi(
        deviceConfig = PIXEL_4A_HDPI,
        renderingMode = SessionParams.RenderingMode.SHRINK,
    )

    @get:Rule
    val timeZoneRule = DefaultTimeZoneRule()

    @Test
    fun matches() {
        snapshot(isInDarkMode = true) { UnifiedSearchHighlightedMatches() }
    }

    @Test
    fun `matches in RTL`() {
        snapshot(isInDarkMode = true) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                UnifiedSearchHighlightedMatches()
            }
        }
    }

    @Test
    fun `the ellipsis is not highlighted`() {
        lateinit var cutMatch: TextLayoutResult
        lateinit var hiddenMatch: TextLayoutResult
        snapshot(isInDarkMode = true) {
            Column {
                cutMatch = highlightedLine("Ask Maximiliana Montgomery", query = "Montgomery")
                hiddenMatch = highlightedLine("Pairing with somebody on a fix with Mateo", query = "Mateo")
            }
        }

        // Also checked on a layout, so a small highlight can't pass within the difference that a snapshot tolerates.
        assertTrue(cutMatch.matchBounds().single().right < cutMatch.getLineRight(0))
        assertEquals(emptyList<Rect>(), hiddenMatch.matchBounds())
    }

    /** Shows [text] on a line that is too short for it, and returns a layout measured in the same way. */
    @Composable
    private fun highlightedLine(text: String, query: String): TextLayoutResult {
        val matches = rememberHighlightedMatches(text = text, query = query)
        val style = ChatTheme.typography.bodyDefault
        HighlightedText(
            modifier = Modifier.width(LineWidth),
            text = matches,
            style = style,
            color = ChatTheme.colors.textSecondary,
        )
        return rememberTextMeasurer().measure(
            text = matches,
            style = style,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = Constraints(maxWidth = with(LocalDensity.current) { LineWidth.roundToPx() }),
        )
    }
}

private val LineWidth = 160.dp
