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

import org.junit.Assert.assertEquals
import org.junit.Test

internal class HighlightMatchesTest {

    @Test
    fun `a word that starts with the query is highlighted, ignoring the case`() {
        assertEquals(listOf("Mateo"), highlighted("Can you ask Mateo about it?", "mateo"))
    }

    @Test
    fun `a match inside a word is not highlighted`() {
        assertEquals(emptyList<String>(), highlighted("Teammates are here", "mate"))
    }

    @Test
    fun `each word of the query is highlighted`() {
        assertEquals(listOf("Mateo", "launch"), highlighted("Ask Mateo about the launch", "launch mateo"))
    }

    @Test
    fun `a prefix of a word is highlighted`() {
        assertEquals(listOf("Mat"), highlighted("Mateo said hi", "Mat"))
    }

    @Test
    fun `line breaks become spaces`() {
        assertEquals("Hello Mateo", highlightMatches("Hello\nMateo", "mateo").text)
    }

    private fun highlighted(text: String, query: String): List<String> {
        val result = highlightMatches(text, query)
        return result.spanStyles
            .sortedBy { it.start }
            .map { result.text.substring(it.start, it.end) }
    }
}
