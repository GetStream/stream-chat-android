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

    @Test
    fun `the matched terms are highlighted instead of the query`() {
        assertEquals(listOf("test"), highlighted("This is a test", "Testing", listOf("test")))
        assertEquals(listOf("party"), highlighted("Big party tonight", "parties", listOf("party")))
    }

    @Test
    fun `a matched term is highlighted only where it is a whole word`() {
        assertEquals(
            listOf("Test", "test"),
            highlighted("Test the testimonial, retest, test2 and test_case", "test", listOf("test")),
        )
    }

    @Test
    fun `a matched full-width word is highlighted only where it is a whole word`() {
        assertEquals(listOf("ｔｅｓｔ"), highlighted("ｔｅｓｔ ｔｅｓｔｉｍｏｎｉａｌ", "test", listOf("ｔｅｓｔ")))
    }

    @Test
    fun `each matched term is highlighted, ignoring the case`() {
        assertEquals(
            listOf("Test", "tested", "Cafe\u0301"),
            highlighted("Test this well-tested Cafe\u0301", "testing cafe", listOf("test", "tested", "cafe\u0301")),
        )
    }

    @Test
    fun `a word that differs from a matched term only in an accent, a tone or a vowel sign is not highlighted`() {
        assertEquals(listOf("bán"), highlighted("bạn có bán không", "bán", listOf("bán")))
        assertEquals(listOf("กัน"), highlighted("เราจะกินผักกันเถอะ", "กัน", listOf("กัน")))
        assertEquals(listOf("สี"), highlighted("เสื้อสีแดงสี่ตัว", "สี", listOf("สี")))
        assertEquals(listOf("cafe"), highlighted("cafe or Cafe\u0301", "cafe", listOf("cafe")))
    }

    @Test
    fun `a matched term that is only a part of a word is highlighted there`() {
        assertEquals(listOf("iPhone"), highlighted("iPhone15を買った", "iphone", listOf("iphone")))
    }

    @Test
    fun `a matched term with an apostrophe is highlighted`() {
        assertEquals(listOf("don’t"), highlighted("I don’t know", "don't", listOf("don’t")))
        assertEquals(listOf("John's"), highlighted("Meet at John's", "john", listOf("john's")))
    }

    @Test
    fun `a matched term is highlighted inside a text without spaces between words`() {
        assertEquals(listOf("世界", "世界"), highlighted("世界、こんにちは世界", "世界", listOf("世界")))
        assertEquals(listOf("東京", "タワー"), highlighted("私は東京タワーに行く", "東京タワー", listOf("東京", "タワー")))
        assertEquals(
            listOf("สวัสดี", "สวัสดี"),
            highlighted("สวัสดี ผมพูดสวัสดีครับ", "สวัสดี", listOf("สวัสดี")),
        )
    }

    @Test
    fun `a matched Latin word next to a text without spaces is highlighted`() {
        assertEquals(listOf("iPhone", "iPhone"), highlighted("iPhone, 我用iPhone拍照", "iphone", listOf("iphone")))
        assertEquals(listOf("LINE", "LINE"), highlighted("時々LINEする。たまにLINEする", "line", listOf("line")))
        assertEquals(listOf("LINE", "LINE"), highlighted("㐂LINEする。LINEする", "line", listOf("line")))
    }

    @Test
    fun `a matched emoji next to a word is highlighted`() {
        assertEquals(listOf("🔥"), highlighted("Party🔥 now", "🔥", listOf("🔥")))
    }

    @Test
    fun `a matched word right after an emoji is highlighted`() {
        assertEquals(listOf("Love", "love"), highlighted("❤\uFE0FLove you, love", "love", listOf("love")))
    }

    @Test
    fun `a matched Hindi word is not highlighted before a vowel sign that makes another word`() {
        assertEquals(listOf("कर"), highlighted("कर दो, करा दो", "कर", listOf("कर")))
    }

    private fun highlighted(
        text: String,
        query: String,
        matchedTerms: List<String> = emptyList(),
    ): List<String> {
        val result = highlightMatches(text, query, MatchStyle, matchedTerms)
        return result.spanStyles
            .sortedBy { it.start }
            .map { result.text.substring(it.start, it.end) }
    }

    private companion object {
        private val MatchStyle = SpanStyle(background = Color.Yellow)
    }
}
