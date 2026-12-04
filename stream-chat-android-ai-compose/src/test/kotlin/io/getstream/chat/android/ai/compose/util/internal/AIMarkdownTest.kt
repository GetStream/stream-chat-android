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
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.parser.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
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

    private fun table(columns: Int, rows: Int) = buildString {
        append((0 until columns).joinToString(" | ", "| ", " |") { "h$it" }).append('\n')
        append((0 until columns).joinToString(" | ", "| ", " |") { "---" }).append('\n')
        repeat(rows) { r -> append((0 until columns).joinToString(" | ", "| ", " |") { "$r.$it" }).append('\n') }
    }

    private fun tableNode(text: String) = parse(text).children.single { it.type == GFMElementTypes.TABLE }

    private fun ASTNode.rows() = children.filter { it.type == GFMElementTypes.HEADER || it.type == GFMElementTypes.ROW }

    private fun ASTNode.cells() = children.count { it.type == GFMTokenTypes.CELL }

    @Test
    fun `a table within its limits is left as it is`() {
        val table = tableNode(table(columns = 3, rows = 4))

        assertSame(table, limitTable(table, maxColumns = 3, maxCells = 15))
    }

    @Test
    fun `a table keeps only the rows, header included, that fit in its cells`() {
        val limited = limitTable(tableNode(table(columns = 3, rows = 10)), maxColumns = 32, maxCells = 15)

        assertEquals(5, limited.rows().size)
        assertEquals(listOf(3, 3, 3, 3, 3), limited.rows().map { it.cells() })
    }

    @Test
    fun `a table keeps only its first columns`() {
        val limited = limitTable(tableNode(table(columns = 5, rows = 2)), maxColumns = 2, maxCells = 100)

        assertEquals(listOf(2, 2, 2), limited.rows().map { it.cells() })
    }

    @Test
    fun `a row keeps no more cells than its header has`() {
        val limited = limitTable(tableNode("| a |\n|---|\n| 1 | 2 | 3 |"), maxColumns = 32, maxCells = 100)

        assertEquals(listOf(1, 1), limited.rows().map { it.cells() })
    }
}
