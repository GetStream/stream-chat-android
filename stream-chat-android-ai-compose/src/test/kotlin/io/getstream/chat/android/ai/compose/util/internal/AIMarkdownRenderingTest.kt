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

package io.getstream.chat.android.ai.compose.util.internal

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performFirstLinkClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownParagraph
import io.getstream.chat.android.ai.compose.createComposeRuleOnTestThread
import kotlinx.coroutines.Dispatchers
import org.intellij.markdown.ast.getTextInNode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class AIMarkdownRenderingTest {

    // Parses later, so the previous parse stays on screen while the next one waits.
    @get:Rule
    val rule = createComposeRuleOnTestThread(Dispatchers.Main)

    // How many times each paragraph was drawn, by its text.
    private val draws = mutableMapOf<String, Int>()

    private val countingComponents = markdownComponents(
        paragraph = {
            val paragraph = it.node.getTextInNode(it.content).toString()
            draws[paragraph] = (draws[paragraph] ?: 0) + 1
            MarkdownParagraph(it.content, it.node, style = it.typography.paragraph)
        },
    )

    // A text that grows the reply shows once its parse lands.
    private fun waitForText(text: String) = rule.waitUntil {
        rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `while a reply grows, a block that is already complete is not drawn again`() {
        // Links with the same label in both blocks, as the parser stores each in turn.
        val first = "The first paragraph, with a [link](https://example.com/1)."
        var text by mutableStateOf("$first\n\nThe second, with a [link](https://example.com/2)")
        rule.setContent { AIMarkdown(text = text, components = countingComponents) }
        rule.waitForIdle()

        listOf(" that", " keeps", " growing.").forEach {
            text += it
            waitForText(it.trim())
        }

        assertEquals(1, draws[first])
        rule.onNodeWithText("keeps growing.", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a reply that grows faster than it parses ends on its latest text`() {
        var text by mutableStateOf("Start")
        rule.setContent { AIMarkdown(text = text) }
        rule.waitForIdle()

        repeat(50) {
            text += " word$it"
            rule.mainClock.advanceTimeByFrame()
        }
        waitForText("word49")
        rule.waitForIdle()

        rule.onNodeWithText("word49", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a block with a reference link is not drawn again while a link elsewhere grows`() {
        val first = "Read the [docs][d]."
        var text by mutableStateOf("$first\n\nSee https://example.com/")
        rule.setContent { AIMarkdown(text = text, components = countingComponents) }
        rule.waitForIdle()

        "page".forEach {
            text += it
            waitForText(text.substringAfterLast(' '))
        }

        assertEquals(1, draws[first])
    }

    @Test
    fun `a replaced reply draws all of its blocks`() {
        var text by mutableStateOf("The first paragraph.\n\nThe second")
        rule.setContent { AIMarkdown(text = text, components = countingComponents) }
        rule.waitForIdle()

        text = "The first paragraph.\n\nAnother second"
        rule.waitForIdle()

        // A replaced reply drops the links of the old one, so even its unchanged first block redraws.
        assertEquals(2, draws["The first paragraph."])
        assertEquals(1, draws["Another second"])
    }

    @Test
    fun `a reference link resolves when its definition arrives later in the reply`() {
        val opened = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        var text by mutableStateOf("Read the [docs][d].\n\nMore text")
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { AIMarkdown(text = text) }
        }
        rule.waitForIdle()

        text += "\n\n[d]: https://example.com/docs\n\nDone"
        waitForText("Done")

        rule.onNodeWithText("docs", substring = true, useUnmergedTree = true).performFirstLinkClick()
        assertEquals(listOf("https://example.com/docs"), opened)
    }

    @Test
    fun `a reference link from a replaced reply does not resolve`() {
        val opened = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        var text by mutableStateOf("Intro\n\n[d]: https://example.com/old")
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { AIMarkdown(text = text) }
        }
        rule.waitForIdle()

        text = "Read the [docs][d]."
        rule.waitForIdle()

        rule.onNodeWithText("Read the [docs][d].", useUnmergedTree = true).assertExists()
        assertEquals(emptyList<String>(), opened)
    }
}
