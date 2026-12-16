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

import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SearchAllSectionError
import io.getstream.chat.android.models.User

/**
 * The state of a unified search of users, channels and messages.
 *
 * @param query The text the shown results, or their absence, belong to, without leading and trailing whitespace.
 * Empty when nothing is searched.
 * @param isLoading Whether the first results of [query] are loading.
 * @param isFailed Whether the whole search of [query] failed, for example while offline or rate limited.
 * @param users The users section, or null when users are not searched or no results are loaded.
 * @param channels The channels section, or null when no results are loaded.
 * @param messages The messages section, or null when no results are loaded.
 */
public data class UnifiedSearchState(
    val query: String = "",
    val isLoading: Boolean = false,
    val isFailed: Boolean = false,
    val users: UnifiedSearchSection<User>? = null,
    val channels: UnifiedSearchSection<Channel>? = null,
    val messages: UnifiedSearchSection<Message>? = null,
)

/**
 * One section of a [UnifiedSearchState].
 *
 * @param items The results loaded so far, without duplicates.
 * @param next The cursor of the next page, or null when every result is loaded.
 * @param error Set when the first page of the section failed. The other sections are not affected.
 * @param isReloading Whether the first page of the section is requested again after it failed.
 * @param isLoadingMore Whether the next page is loading.
 * @param isLoadMoreFailed Whether the last attempt to load the next page failed.
 */
public data class UnifiedSearchSection<T>(
    val items: List<T> = emptyList(),
    val next: String? = null,
    val error: SearchAllSectionError? = null,
    val isReloading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isLoadMoreFailed: Boolean = false,
) {

    /**
     * Whether the section has something to show: results, or an error. A section the app's configuration can't serve
     * ([SearchAllSectionError.Code.UNSUPPORTED]) is not shown. See [isRetryable] for the errors that requesting the
     * section again can fix.
     */
    val isVisible: Boolean
        get() = items.isNotEmpty() || (error != null && error.code != SearchAllSectionError.Code.UNSUPPORTED)

    /**
     * Whether requesting the section again can fix its [error]: only after a timeout
     * ([SearchAllSectionError.Code.BACKEND_TIMEOUT]) or under load ([SearchAllSectionError.Code.BACKEND_UNAVAILABLE]).
     */
    val isRetryable: Boolean
        get() = error?.code in RetryableErrorCodes
}

private val RetryableErrorCodes = setOf(
    SearchAllSectionError.Code.BACKEND_TIMEOUT,
    SearchAllSectionError.Code.BACKEND_UNAVAILABLE,
)
