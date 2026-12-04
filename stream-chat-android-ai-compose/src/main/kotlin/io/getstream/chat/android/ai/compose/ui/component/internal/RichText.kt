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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownDimens
import com.mikepenz.markdown.compose.LocalMarkdownPadding
import com.mikepenz.markdown.compose.components.MarkdownComponent
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownCodeBackground
import com.mikepenz.markdown.compose.elements.MarkdownCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownCodeFence
import com.mikepenz.markdown.compose.elements.MarkdownHighlightedCode
import com.mikepenz.markdown.compose.elements.material.MarkdownBasicText
import io.getstream.chat.android.ai.compose.util.internal.AIMarkdown
import io.getstream.chat.android.ai.compose.util.internal.OpenableLinkUriHandler
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode

/**
 * Type alias for a composable function that renders rich text content.
 * Custom implementations can be provided to override the default markdown rendering behavior.
 */
internal typealias RichTextComponent = @Composable (text: String, modifier: Modifier) -> Unit

/**
 * Composable that renders rich text content with markdown support.
 * Supports standard markdown features including code blocks, code fences, and Chart.js diagrams.
 *
 * When a code fence is marked with the "chartjs" language, it will be rendered as an interactive
 * chart diagram instead of plain code.
 *
 * @param text The markdown text content to render
 * @param modifier Modifier to be applied to the rich text container
 * @param component Custom component for rendering the text. Defaults to markdown rendering with
 *   Chart.js diagram support.
 */
@Composable
internal fun RichText(
    text: String,
    modifier: Modifier = Modifier,
    component: RichTextComponent = DefaultRichTextComponent,
) {
    component(text, modifier)
}

private val DefaultRichTextComponent: RichTextComponent = { text, modifier ->
    // The model writes every link, so a tap opens only web and email links.
    val uriHandler = LocalUriHandler.current
    val linkHandler = remember(uriHandler) { OpenableLinkUriHandler(uriHandler) }
    CompositionLocalProvider(LocalUriHandler provides linkHandler) {
        AIMarkdown(text = text, modifier = modifier, components = MarkdownComponents)
    }
}

private val CodeFence: MarkdownComponent = {
    MarkdownCodeFence(
        content = it.content,
        node = it.node,
        style = it.typography.code,
    ) { code, language, style ->
        // If it's a chartjs and complete, render it as a chart diagram
        val codeContent = extractCodeFenceContent(it.content, it.node)
        if (language?.lowercase() == "chartjs" && codeContent != null) {
            val backgroundCodeColor = LocalMarkdownColors.current.codeBackground
            val codeBackgroundCornerSize = LocalMarkdownDimens.current.codeBackgroundCornerSize
            MarkdownCodeBackground(
                color = backgroundCodeColor,
                shape = RoundedCornerShape(codeBackgroundCornerSize),
            ) {
                ChartJsDiagram(
                    modifier = Modifier.fillMaxWidth(),
                    chartJsJson = codeContent,
                )
            }
        } else {
            // Otherwise, render as a regular code
            Code(code, language, style)
        }
    }
}

private val CodeBlock: MarkdownComponent = {
    MarkdownCodeBlock(content = it.content, node = it.node, style = it.typography.code) { code, language, style ->
        Code(code, language, style)
    }
}

/**
 * How long a code block may be and still show with syntax highlighting.
 *
 * Each time a block's highlighting lands, the main thread lays the whole block out again, so a long
 * block that streams in would block it for hundreds of milliseconds after every update.
 */
private const val MaxHighlightedCodeLength = 10_000

// [code] with syntax highlighting, or without it when it's too long to highlight.
@Composable
private fun Code(code: String, language: String?, style: TextStyle) {
    if (code.length <= MaxHighlightedCodeLength) {
        MarkdownHighlightedCode(code = code, language = language, style = style, showHeader = true)
    } else {
        MarkdownCodeBackground(
            color = LocalMarkdownColors.current.codeBackground,
            shape = RoundedCornerShape(LocalMarkdownDimens.current.codeBackgroundCornerSize),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            showHeader = true,
            language = language,
            code = code,
        ) {
            MarkdownBasicText(
                text = AnnotatedString(code),
                style = style,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(LocalMarkdownPadding.current.codeBlock),
            )
        }
    }
}

private val MarkdownComponents = markdownComponents(
    codeFence = CodeFence,
    codeBlock = CodeBlock,
)

/**
 * Extracts the code content from a code fence (without the language identifier).
 */
private fun extractCodeFenceContent(content: String, node: ASTNode): String? {
    if (node.type != MarkdownElementTypes.CODE_FENCE) {
        return null
    }

    // Get the full text of the code fence node
    val fullText = node.getTextInNode(content).toString()
    val lines = fullText.lines()

    // Must have at least opening fence and closing fence
    if (lines.size < 2) {
        return null
    }

    // Check if last line is closing fence (starts with ```)
    val lastLine = lines.last().trim()
    if (!lastLine.startsWith("```")) {
        return null
    }

    return lines.drop(1).dropLast(1).joinToString("\n").trim()
}
