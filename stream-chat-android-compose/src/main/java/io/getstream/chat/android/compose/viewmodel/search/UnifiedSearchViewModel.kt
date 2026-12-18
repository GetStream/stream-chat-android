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

package io.getstream.chat.android.compose.viewmodel.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.common.feature.search.UnifiedSearchController
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchState
import io.getstream.result.Result
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel of a unified search of users, channels and messages.
 *
 * @param controller The [UnifiedSearchController] handling the search and its state.
 * @param previewItemCount The number of results each section shows before "See all", at least 1.
 * @param user The currently logged in user.
 */
public class UnifiedSearchViewModel internal constructor(
    private val controller: UnifiedSearchController,
    internal val previewItemCount: Int,
    public val user: StateFlow<User?>,
) : ViewModel(controller) {

    /**
     * The searched sections, in the order they are shown.
     */
    internal val sections: List<SearchAllEntity> = controller.entities

    /**
     * The state of the search.
     */
    public val state: StateFlow<UnifiedSearchState> = controller.state

    /**
     * Searches for [query], once typing pauses, and cancels the request of the previous query. A blank query clears
     * the results.
     *
     * @param query The text to search for, 1 to 80 characters after removing leading and trailing whitespace.
     */
    public fun setQuery(query: String) {
        controller.setQuery(query)
    }

    /**
     * Searches for the last query again, after the whole search failed.
     */
    public fun retry() {
        controller.retry()
    }

    /**
     * Requests the section of [entity] again, after it failed. The other sections are not changed.
     *
     * @param entity The section to request again.
     */
    public fun retry(entity: SearchAllEntity) {
        controller.retry(entity)
    }

    /**
     * Loads the next page of the section of [entity], or tries again after it failed.
     *
     * @param entity The section to load more results for.
     */
    public fun loadMore(entity: SearchAllEntity) {
        controller.loadMore(entity)
    }

    private var directChannelJob: Job? = null

    /**
     * Finds the one-to-one conversation of the current user with [user], and calls [onResult] with a list with it, an
     * empty list when there is none, or a failure when it could not be looked up. Does nothing while a previous call is
     * still looking, so a double tap opens one screen.
     *
     * @return True when the lookup started, false when it was ignored and [onResult] is not called.
     */
    internal fun findDirectChannel(user: User, onResult: (Result<List<Channel>>) -> Unit): Boolean {
        if (directChannelJob?.isActive == true) return false
        directChannelJob = viewModelScope.launch {
            val result = controller.findDirectChannel(user.id)
            // The request may not stop when the lookup is cancelled, so its result is dropped here.
            ensureActive()
            onResult(result)
        }
        return true
    }

    /**
     * Cancels the running lookup of [findDirectChannel], so its result is not delivered, and a new lookup can start.
     */
    internal fun cancelDirectChannelLookup() {
        directChannelJob?.cancel()
    }
}
