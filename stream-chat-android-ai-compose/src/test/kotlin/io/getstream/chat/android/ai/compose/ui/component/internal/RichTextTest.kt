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

package io.getstream.chat.android.ai.compose.ui.component.internal

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performFirstLinkClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class RichTextTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `each revealed text shows at once`() {
        val words = List(20) { "word$it" }
        var text by mutableStateOf(words.first())
        rule.setContent { RichText(text = text) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false

        words.indices.drop(1).forEach { last ->
            text = words.take(last + 1).joinToString(" ")
            Snapshot.sendApplyNotifications()
            // One frame recomposes, the next one shows the result.
            repeat(2) { rule.mainClock.advanceTimeByFrame() }
            rule.onNodeWithText(words[last], substring = true, useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun `a code fence shows its code`() {
        rule.setContent { RichText(text = "```kotlin\nval answer = 42\n```") }

        rule.onNodeWithText("val answer = 42", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `an indented code block shows its code`() {
        rule.setContent { RichText(text = "Example:\n\n    val answer = 42\n") }

        rule.onNodeWithText("val answer = 42", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a chart that is still streaming shows as code until its fence closes`() {
        rule.setContent { RichText(text = "```chartjs\n{\"type\": \"bar\"") }

        rule.onNodeWithText("\"type\": \"bar\"", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a complete chart no longer shows as code`() {
        rule.setContent { RichText(text = "Sales by month:\n\n```chartjs\n{\"type\": \"bar\"}\n```") }

        rule.onNodeWithText("Sales by month:", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("\"type\": \"bar\"", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a reply nested too deep to render shows as plain text`() {
        val text = ">".repeat(1_000) + " deep"
        rule.setContent { RichText(text = text) }

        rule.onNodeWithText(text, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a list indented too deep to render shows as plain text`() {
        // One marker per line, so only the parsed tree shows how deep it nests.
        val text = (0 until 40).joinToString("\n") { "  ".repeat(it) + "- item$it" }
        rule.setContent { RichText(text = text) }

        rule.onNodeWithText(text, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a reply nested a few levels renders as Markdown`() {
        rule.setContent { RichText(text = ">>> quoted") }

        rule.onNodeWithText("quoted", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a tapped web link opens`() {
        val opened = tapLink("[Docs](https://example.com/docs)", "Docs")

        assertEquals(listOf("https://example.com/docs"), opened)
    }

    @Test
    fun `a tapped link of another scheme does not open`() {
        val opened = tapLink("[Settings](myapp://settings/delete-account)", "Settings")

        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun `a tapped reference link of another scheme does not open`() {
        val opened = tapLink("[Settings][s]\n\n[s]: myapp://settings/delete-account", "Settings")

        assertEquals(emptyList<String>(), opened)
    }

    private fun tapLink(text: String, label: String): List<String> {
        val opened = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { RichText(text = text) }
        }

        rule.onNodeWithText(label, substring = true, useUnmergedTree = true).performFirstLinkClick()
        rule.waitForIdle()
        return opened
    }
}
