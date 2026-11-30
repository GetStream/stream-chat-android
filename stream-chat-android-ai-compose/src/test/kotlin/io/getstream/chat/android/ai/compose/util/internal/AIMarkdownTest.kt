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

import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.CompositeASTNode
import org.intellij.markdown.ast.LeafASTNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class AIMarkdownTest {

    private fun parse(text: String) = MarkdownParser(GFMFlavourDescriptor()).buildMarkdownTreeFromString(text)

    // A root with one child per level, [levels] levels deep.
    private fun chain(levels: Int): ASTNode {
        var node: ASTNode = LeafASTNode(MarkdownTokenTypes.TEXT, 0, 0)
        repeat(levels - 1) { node = CompositeASTNode(MarkdownElementTypes.BLOCK_QUOTE, listOf(node)) }
        return CompositeASTNode(MarkdownElementTypes.MARKDOWN_FILE, listOf(node))
    }

    @Test
    fun `a tree as deep as the limit is not too deep`() {
        assertFalse(isNestedDeeperThan(chain(levels = 3), maxDepth = 3))
    }

    @Test
    fun `a tree one level past the limit is too deep`() {
        assertTrue(isNestedDeeperThan(chain(levels = 4), maxDepth = 3))
    }

    @Test
    fun `a tree far deeper than the thread's stack is measured without overflowing`() {
        assertTrue(isNestedDeeperThan(chain(levels = 100_000), maxDepth = 32))
    }

    @Test
    fun `a few nested quotes and lists are not too deep`() {
        val text = ">>> quoted\n\n- one\n  - two\n    - three **bold [link](https://example.com)**"

        assertFalse(isNestedDeeperThan(parse(text), maxDepth = 32))
    }

    @Test
    fun `quotes nested past the limit are too deep`() {
        assertTrue(isNestedDeeperThan(parse(">".repeat(40) + " deep"), maxDepth = 32))
    }

    @Test
    fun `a line with as many markers as the limit is not nested too deep`() {
        assertFalse(hasLineNestedDeeperThan(">>> quoted", maxDepth = 3))
    }

    @Test
    fun `a line with one marker past the limit is nested too deep`() {
        assertTrue(hasLineNestedDeeperThan(">>>> quoted", maxDepth = 3))
    }

    @Test
    fun `quote and list markers count together, with or without spaces between them`() {
        assertTrue(hasLineNestedDeeperThan("> - >\t* 1. 2) + quoted", maxDepth = 6))
        assertFalse(hasLineNestedDeeperThan("> - >\t* 1. 2) + quoted", maxDepth = 7))
    }

    @Test
    fun `a deep line after other lines is found`() {
        assertTrue(hasLineNestedDeeperThan("Intro\n\n  > > > > deep", maxDepth = 3))
    }

    @Test
    fun `text that only looks like markers is not counted`() {
        val text = "a > b\n-5 degrees\n*emphasis*\n---\n2026.11 release\n1234567890. not a marker"

        assertFalse(hasLineNestedDeeperThan(text, maxDepth = 0))
    }
}
