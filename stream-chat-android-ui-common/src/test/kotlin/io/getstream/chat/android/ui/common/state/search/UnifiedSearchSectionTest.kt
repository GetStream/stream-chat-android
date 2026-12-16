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

package io.getstream.chat.android.ui.common.state.search

import io.getstream.chat.android.models.SearchAllSectionError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class UnifiedSearchSectionTest {

    @Test
    fun `only a timeout or a backend under load can be retried`() {
        val retryable = listOf(
            SearchAllSectionError.Code.BACKEND_TIMEOUT,
            SearchAllSectionError.Code.BACKEND_UNAVAILABLE,
            SearchAllSectionError.Code.UNSUPPORTED,
            SearchAllSectionError.Code.INTERNAL_ERROR,
            SearchAllSectionError.Code("unknown"),
        ).map { code -> UnifiedSearchSection<Any>(error = SearchAllSectionError(code, "Failed")).isRetryable }

        assertEquals(listOf(true, true, false, false, false), retryable)
    }

    @Test
    fun `a section without an error can't be retried`() {
        assertEquals(false, UnifiedSearchSection<Any>(items = listOf(Any())).isRetryable)
    }
}
