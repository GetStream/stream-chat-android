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

import androidx.annotation.VisibleForTesting
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import java.text.Normalizer
import java.util.Locale

/**
 * [text] with the matches of [query] marked for [HighlightedText] and in the primary text color.
 *
 * @param text The text to show.
 * @param query The text searched for.
 * @param fontWeight The font weight of the matches, or null to keep the one of the text around them.
 * @param matchedTerms The words of [text] that the server matched, to mark instead of those of [query]. The words of
 * [query] are marked when it is empty.
 */
@Composable
internal fun rememberHighlightedMatches(
    text: String,
    query: String,
    fontWeight: FontWeight? = null,
    matchedTerms: List<String> = emptyList(),
): AnnotatedString {
    val matchStyle = SpanStyle(color = ChatTheme.colors.textPrimary, fontWeight = fontWeight)
    return remember(text, query, matchStyle, matchedTerms) { highlightMatches(text, query, matchStyle, matchedTerms) }
}

/**
 * [text] on one line, with a rounded highlight behind each match marked by [highlightMatches].
 *
 * @param text The text to show.
 * @param style The style of the text.
 * @param color The color of the text outside the matches.
 * @param modifier Modifier for styling.
 */
@Composable
internal fun HighlightedText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    var matches by remember { mutableStateOf(emptyList<Rect>()) }
    val highlightColor = ChatTheme.colors.backgroundCoreHighlight
    Text(
        modifier = modifier.drawBehind { drawMatches(matches, highlightColor) },
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout -> matches = layout.matchBounds() },
    )
}

/**
 * Draws a rounded box in [color] behind each of [matches], the bounds of the matches.
 */
private fun DrawScope.drawMatches(matches: List<Rect>, color: Color) {
    val overhang = HighlightOverhang.toPx()
    matches.forEach { bounds ->
        // Wider than the match, and shorter than the line so the highlights of two lines don't touch.
        drawRoundRect(
            color = color,
            topLeft = Offset(x = bounds.left - overhang, y = bounds.top + overhang),
            size = Size(width = bounds.width + 2 * overhang, height = bounds.height - 2 * overhang),
            cornerRadius = CornerRadius(StreamTokens.radiusXs.toPx(size, this)),
        )
    }
}

/**
 * The bounds of each match marked by [highlightMatches] on the only line of this layout. The ellipsis is not part of a
 * match that it cuts, and a match that it hides has no bounds.
 */
@VisibleForTesting
internal fun TextLayoutResult.matchBounds(): List<Rect> {
    val visibleEnd = getLineEnd(lineIndex = 0, visibleEnd = true)
    return layoutInput.text.getStringAnnotations(AnnotationTagMatch, 0, visibleEnd).map { match ->
        getPathForRange(match.start, minOf(match.end, visibleEnd)).getBounds()
    }
}

/**
 * [text] on one line, with the matches marked and in [matchStyle]: the [matchedTerms], or the words of [query] when
 * there are none.
 */
internal fun highlightMatches(
    text: String,
    query: String,
    matchStyle: SpanStyle,
    matchedTerms: List<String> = emptyList(),
): AnnotatedString {
    val line = text.replace(LineBreaks, " ")
    val matches = if (matchedTerms.isEmpty()) queryMatches(line, query) else termMatches(line, matchedTerms)
    return buildAnnotatedString {
        append(line)
        matches.forEach { range ->
            addStyle(matchStyle, range.first, range.last + 1)
            addStringAnnotation(AnnotationTagMatch, annotation = "", start = range.first, end = range.last + 1)
        }
    }
}

/**
 * Where a word of [text] starts with a word of [query], ignoring the case and accents: "jose" matches "José".
 */
private fun queryMatches(text: String, query: String): List<IntRange> {
    val folded = FoldedText(text)
    val terms = query.split(Whitespace).map { FoldedText(it).text }.filter(String::isNotEmpty)
    return terms.flatMap { term ->
        folded.text.startsOf(term)
            .filter { start -> start == 0 || !folded.text[start - 1].isLetterOrDigit() }
            .map { start -> folded.originalRange(start, start + term.length) }
    }
}

/**
 * Where [terms] are whole words of [text], ignoring the case. Accents count, as the terms are spelled as in the text. A
 * term that is never a whole word matches everywhere, because the server can split a word further: "iPhone15を買った" has
 * the term "iphone".
 */
private fun termMatches(text: String, terms: List<String>): List<IntRange> =
    terms.filter(String::isNotEmpty).flatMap { term ->
        val starts = text.startsOf(term, ignoreCase = true)
        starts.filterNot { start -> text.isInsideWord(start) || text.isInsideWord(start + term.length) }
            .ifEmpty { starts }
            .map { start -> start until start + term.length }
    }

private fun String.startsOf(term: String, ignoreCase: Boolean = false): List<Int> =
    generateSequence(indexOf(term, ignoreCase = ignoreCase).takeIf { it >= 0 }) { previous ->
        indexOf(term, startIndex = previous + 1, ignoreCase = ignoreCase).takeIf { it >= 0 }
    }.toList()

/**
 * Whether the characters before and at [index] belong to the same word. An accent, a tone or a vowel sign always
 * belongs to the letter before it. Any other character next to one of [BlocksWithoutSpaces] does not count as the same
 * word, because the end of a word can't be told there.
 */
private fun String.isInsideWord(index: Int): Boolean = index in 1 until length &&
    (this[index].isCombiningMark() || (this[index - 1].isSpacedWordPart() && this[index].isSpacedWordPart()))

private fun Char.isSpacedWordPart(): Boolean =
    (isLetterOrDigit() || isCombiningMark()) && Character.UnicodeBlock.of(this) !in BlocksWithoutSpaces

/** Whether this is an accent, a tone or a vowel sign. A variation selector, which ends many emoji, is not. */
private fun Char.isCombiningMark(): Boolean =
    Character.getType(this).toByte() in CombiningMarkTypes &&
        Character.UnicodeBlock.of(this) != Character.UnicodeBlock.VARIATION_SELECTORS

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

private val CombiningMarkTypes = setOf(Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK)

/**
 * The scripts written without spaces that the server splits into words: Chinese, Japanese and Thai. The block of the
 * CJK symbols has the letter "々".
 */
private val BlocksWithoutSpaces = setOf(
    Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS,
    Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A,
    Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION,
    Character.UnicodeBlock.HIRAGANA,
    Character.UnicodeBlock.KATAKANA,
    Character.UnicodeBlock.THAI,
)

private val KanaVoicingMarks = setOf('\u3099', '\u309A')

/** Marks a match in the text, for [HighlightedText] to draw its highlight. */
private const val AnnotationTagMatch = "searchMatch"

private val HighlightOverhang = 1.dp

private val LineBreaks = Regex("[\\r\\n]+")
private val Whitespace = Regex("\\s+")
