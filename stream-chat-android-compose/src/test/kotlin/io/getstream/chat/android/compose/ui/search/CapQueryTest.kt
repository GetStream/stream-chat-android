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

internal class CapQueryTest {

    @Test
    fun `a query up to the limit is kept`() {
        val query = "a".repeat(MaxQueryLength)

        assertEquals(query, capQuery(query))
    }

    @Test
    fun `a longer query is cut to the limit`() {
        assertEquals("a".repeat(MaxQueryLength), capQuery("a".repeat(MaxQueryLength + 5)))
    }

    @Test
    fun `the limit counts code points, not UTF-16 units`() {
        // Each emoji is 1 code point, but 2 UTF-16 units.
        val query = "😀".repeat(MaxQueryLength)

        assertEquals(query, capQuery(query))
        assertEquals(query, capQuery(query + "😀"))
    }

    @Test
    fun `a code point is never cut in half`() {
        val prefix = "a".repeat(MaxQueryLength - 1)

        assertEquals(prefix + "😀", capQuery(prefix + "😀😀"))
    }
}
