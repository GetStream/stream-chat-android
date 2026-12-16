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

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import java.text.Normalizer
import java.util.Locale

/**
 * [text] on one line, with each word of [query] in bold where a word of the text starts with it, ignoring the case and
 * accents: "jose" matches "José".
 */
internal fun highlightMatches(text: String, query: String): AnnotatedString {
    val line = text.replace(LineBreaks, " ")
    val folded = FoldedText(line)
    val terms = query.split(Whitespace).map { FoldedText(it).text }.filter(String::isNotEmpty)
    val matches = terms.flatMap { term ->
        generateSequence(folded.text.indexOf(term).takeIf { it >= 0 }) { previous ->
            folded.text.indexOf(term, startIndex = previous + 1).takeIf { it >= 0 }
        }
            .filter { start -> start == 0 || !folded.text[start - 1].isLetterOrDigit() }
            .map { start -> folded.originalRange(start, start + term.length) }
            .toList()
    }
    return buildAnnotatedString {
        append(line)
        matches.forEach { range -> addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), range.first, range.last + 1) }
    }
}

/**
 * The [original] text in lower case and without accents, to match a query, with the position of each of its characters
 * in [original].
 */
private class FoldedText(private val original: String) {
    private val origins = mutableListOf<Int>()

    val text: String = buildString {
        original.forEachIndexed { index, char ->
            // Composed again after removing the accents, so a Korean syllable stays one letter.
            Normalizer.normalize(char.toString(), Normalizer.Form.NFD)
                .filterNot(::isAccent)
                .let { Normalizer.normalize(it, Normalizer.Form.NFC) }
                .lowercase(Locale.ROOT)
                .forEach { folded ->
                    append(folded)
                    origins += index
                }
        }
    }

    /**
     * The range in [original] of the characters from [start] to [end], exclusive, of [text], with the accents that
     * follow them.
     */
    fun originalRange(start: Int, end: Int): IntRange {
        var originalEnd = origins[end - 1] + 1
        while (originalEnd < original.length && isAccent(original[originalEnd])) originalEnd++
        return origins[start] until originalEnd
    }
}

/**
 * Whether [char] is an accent that matching ignores. The Japanese voicing marks are kept, as they make another letter:
 * "パ" is not "ハ".
 */
private fun isAccent(char: Char): Boolean =
    Character.getType(char) == Character.NON_SPACING_MARK.toInt() && char !in KanaVoicingMarks

private val KanaVoicingMarks = setOf('\u3099', '\u309A')

private val LineBreaks = Regex("[\\r\\n]+")
private val Whitespace = Regex("\\s+")
