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

package io.getstream.chat.android.ui.common.utils.extensions

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

internal class TranscriptPreviewTest {

    @Test
    fun `a transcript of up to 400 characters is not cut`() {
        assertNull("a".repeat(400).transcriptPreview())
    }

    @Test
    fun `a long transcript is cut at the last whole word`() {
        // 79 five-character words end at 395, so the 80th word runs past 400.
        val text = "word ".repeat(79) + "longerword rest"

        assertEquals("word ".repeat(79).trimEnd() + "…", text.transcriptPreview())
    }

    @Test
    fun `a word ending right at the cut is kept`() {
        val text = "a".repeat(399) + "b next"

        assertEquals("a".repeat(399) + "b…", text.transcriptPreview())
    }

    @Test
    fun `a single word longer than the cut is cut at 400 characters`() {
        assertEquals("a".repeat(400) + "…", "a".repeat(450).transcriptPreview())
    }

    @Test
    fun `emoji and accented letters count as one character each`() {
        // An emoji outside the Basic Multilingual Plane is two UTF-16 units, and a decomposed accented e is two code points.
        val accented = "e\u0301"

        assertNull((EMOJI.repeat(200) + accented.repeat(200)).transcriptPreview())
    }

    @Test
    fun `a cut inside a single word keeps emoji whole`() {
        val text = "a".repeat(399) + EMOJI + EMOJI

        assertEquals("a".repeat(399) + EMOJI + "\u2026", text.transcriptPreview())
    }

    @Test
    fun `a cut inside a single word keeps accented letters whole`() {
        val text = "a".repeat(399) + "e\u0301" + "a".repeat(10)

        assertEquals("a".repeat(399) + "e\u0301\u2026", text.transcriptPreview())
    }

    @Test
    fun `a transcript is cut at the given limit`() {
        assertEquals("one two…", "one two three".transcriptPreview(characterLimit = 9))
    }

    @Test
    fun `a transcript as long as the given limit is not cut`() {
        assertNull("one two three".transcriptPreview(characterLimit = 13))
    }

    @Test
    fun `a limit of zero shows only the ellipsis`() {
        assertEquals("…", "one two".transcriptPreview(characterLimit = 0))
    }

    @Test
    fun `a negative limit counts as zero`() {
        assertEquals("…", "one two".transcriptPreview(characterLimit = -5))
    }

    private companion object {
        // Emoji joined with zero-width joiners are left out: the JDK only keeps them together from version 20.
        const val EMOJI = "\uD83D\uDE00"
    }
}
