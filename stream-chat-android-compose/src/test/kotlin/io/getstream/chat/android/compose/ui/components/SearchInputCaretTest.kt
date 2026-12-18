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

package io.getstream.chat.android.compose.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
internal class SearchInputCaretTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `a field shown again with a query has the caret at the end`() {
        var isShown by mutableStateOf(true)
        composeTestRule.setContent {
            ChatTheme {
                if (isShown) {
                    SearchInput(modifier = Modifier.testTag(InputTag), query = Query, onValueChange = {})
                }
            }
        }

        isShown = false
        composeTestRule.waitForIdle()
        isShown = true

        composeTestRule.onNodeWithTag(InputTag).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(Query.length)),
        )
    }

    private companion object {
        private const val InputTag = "input"
        private const val Query = "mateo"
    }
}
