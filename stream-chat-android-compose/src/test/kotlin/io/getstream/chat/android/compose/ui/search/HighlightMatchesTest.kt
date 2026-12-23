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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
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
    fun `an accented word matches a query without accents`() {
        assertEquals(listOf("José"), highlighted("Ask José about it", "jose"))
    }

    @Test
    fun `a word without accents matches an accented query`() {
        assertEquals(listOf("Jose"), highlighted("Ask Jose about it", "josé"))
    }

    @Test
    fun `a decomposed accent is highlighted with its letter`() {
        assertEquals(listOf("Jose\u0301"), highlighted("Ask Jose\u0301 about it", "jose"))
    }

    @Test
    fun `each accented word of the query is highlighted`() {
        assertEquals(listOf("Crème", "brûlée"), highlighted("Crème brûlée for dessert", "creme brulee"))
    }

    @Test
    fun `a match after an accented letter inside a word is not highlighted`() {
        assertEquals(emptyList<String>(), highlighted("Cafe\u0301s", "s"))
    }

    @Test
    fun `a Korean syllable does not match a shorter syllable`() {
        assertEquals(emptyList<String>(), highlighted("한국 여행", "하"))
        assertEquals(listOf("한국"), highlighted("한국 여행", "한국"))
    }

    @Test
    fun `a Japanese voiced kana does not match its unvoiced kana`() {
        assertEquals(emptyList<String>(), highlighted("パン を 買う", "ハン"))
        assertEquals(listOf("パン"), highlighted("パン を 買う", "パン"))
    }

    @Test
    fun `an empty query highlights nothing`() {
        assertEquals(emptyList<String>(), highlighted("Mateo said hi", ""))
    }

    @Test
    fun `line breaks become spaces`() {
        assertEquals("Hello Mateo", highlightMatches("Hello\nMateo", "mateo", MatchStyle).text)
    }

    private fun highlighted(text: String, query: String): List<String> {
        val result = highlightMatches(text, query, MatchStyle)
        return result.spanStyles
            .sortedBy { it.start }
            .map { result.text.substring(it.start, it.end) }
    }

    private companion object {
        private val MatchStyle = SpanStyle(background = Color.Yellow)
    }
}
