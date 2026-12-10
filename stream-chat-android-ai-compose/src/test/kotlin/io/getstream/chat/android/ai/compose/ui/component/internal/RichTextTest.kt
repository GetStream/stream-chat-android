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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performFirstLinkClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.ai.compose.createComposeRuleOnTestThread
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class RichTextTest {

    // Parses later, so the previous parse stays on screen while the next one waits.
    @get:Rule
    val rule = createComposeRuleOnTestThread(Dispatchers.Main)

    @Test
    fun `a growing reply keeps its text on screen until each new text shows`() {
        val words = List(20) { "word$it" }
        var text by mutableStateOf(words.first())
        rule.setContent { RichText(text = text) }
        rule.waitForIdle()

        words.indices.drop(1).forEach { last ->
            text = words.take(last + 1).joinToString(" ")
            rule.onNodeWithText(words[last - 1], substring = true, useUnmergedTree = true).assertExists()
            rule.waitUntil {
                rule.onAllNodesWithText(words[last], substring = true, useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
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
    fun `a code block too long to highlight shows its code without highlighting`() {
        val short = "val answer = 42"
        val long = "val long = 1\n".repeat(800)
        rule.setContent { RichText(text = "```kotlin\n$short\n```\n\n```kotlin\n$long```") }

        rule.waitUntil(timeoutMillis = 5_000) { isHighlighted(short) }
        rule.onNodeWithText("val long = 1", substring = true, useUnmergedTree = true).assertExists()
        assertFalse(becomesHighlighted("val long = 1"))
    }

    @Test
    fun `an indented code block too long to highlight shows its code without highlighting`() {
        val long = "    val long = 1\n".repeat(800)
        rule.setContent { RichText(text = "```kotlin\nval answer = 42\n```\n\nExample:\n\n$long") }

        rule.waitUntil(timeoutMillis = 5_000) { isHighlighted("val answer = 42") }
        rule.onNodeWithText("val long = 1", substring = true, useUnmergedTree = true).assertExists()
        assertFalse(becomesHighlighted("val long = 1"))
    }

    // Whether the code block showing [code] gets syntax highlighting, which lands in the background.
    private fun becomesHighlighted(code: String): Boolean =
        runCatching { rule.waitUntil(timeoutMillis = 3_000) { isHighlighted(code) } }.isSuccess

    // Whether the code block showing [code] has any syntax highlighting.
    private fun isHighlighted(code: String): Boolean = rule
        .onNodeWithText(code, substring = true, useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsProperties.Text]
        .any { it.spanStyles.isNotEmpty() }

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
    fun `a table past its limits shows only the columns and rows that fit`() {
        val columns = 40
        val text = buildString {
            append((0 until columns).joinToString(" | ", "| ", " |") { "head$it" }).append('\n')
            append((0 until columns).joinToString(" | ", "| ", " |") { "---" }).append('\n')
            repeat(50) { r -> append((0 until columns).joinToString(" | ", "| ", " |") { "row$r" }).append('\n') }
        }
        rule.setContent { RichText(text = text) }

        // 32 columns, so 400 cells hold the header and 11 rows.
        rule.onNodeWithText("head31", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("head32", substring = true, useUnmergedTree = true).assertDoesNotExist()
        rule.onAllNodesWithText("row10", substring = true, useUnmergedTree = true).onFirst().assertExists()
        rule.onAllNodesWithText("row11", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `a table within the limit renders as a table`() {
        val text = "| Name | Size |\n|---|---|\n| Alpha | 3 |"
        rule.setContent { RichText(text = text) }

        rule.onNodeWithText("Alpha", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText(text, useUnmergedTree = true).assertDoesNotExist()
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
