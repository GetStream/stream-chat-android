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

package io.getstream.chat.android.ui.common.feature.search

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.core.internal.coroutines.DispatcherProvider
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.SearchAllResult
import io.getstream.chat.android.models.SearchAllSection
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchSection
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchState
import io.getstream.chat.android.ui.common.utils.SearchDebounce
import io.getstream.chat.android.ui.common.utils.extensions.awaitConnectedUser
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Controller of a unified search of users, channels and messages, built on [ChatClient.searchAll].
 *
 * A new query is searched once typing pauses (see [SearchDebounce]), and it cancels the request of the previous one.
 * Each section can be requested again on its own when it failed, and loads its next pages with its own cursor.
 *
 * @param sections The sections to search, in the order they are shown: [SearchAllEntity.USERS],
 * [SearchAllEntity.CHANNELS] and [SearchAllEntity.MESSAGES]. Users are searched only when the list has
 * [SearchAllEntity.USERS]. Other entities and repeated sections are ignored, and the default sections, channels then
 * messages, are searched when none is left.
 * @param pageSize The number of results requested when loading the next page of a section, 1 to 30.
 * @param channelsMatchMemberNames Whether channels also match the query as a prefix of a member's name, so a channel
 * without a name, such as a one-to-one conversation, can be found by who is in it.
 * @param messagesIncludeMembers Whether the [io.getstream.chat.android.models.Message.channelInfo] of each message
 * result includes up to 4 members of its channel.
 * @param chatClient The [ChatClient] that runs the search.
 * @param scope The [CoroutineScope] the controller's work runs under, in a child scope that [close] cancels. The given
 * scope itself is never cancelled.
 */
@InternalStreamChatApi
public class UnifiedSearchController(
    sections: List<SearchAllEntity> = DefaultSections,
    pageSize: Int = MAX_PAGE_SIZE,
    private val channelsMatchMemberNames: Boolean = false,
    private val messagesIncludeMembers: Boolean = false,
    private val chatClient: ChatClient = ChatClient.instance(),
    scope: CoroutineScope = CoroutineScope(DispatcherProvider.Main),
) : AutoCloseable {

    private val ownScope = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
    private val searchedSections: List<Section<*>> = sections.distinct()
        .mapNotNull(::supportedSection)
        .ifEmpty { DefaultSections.mapNotNull(::supportedSection) }
    private val pageSize = pageSize.coerceIn(1, MAX_PAGE_SIZE)
    private val _state = MutableStateFlow(UnifiedSearchState())
    private var requestedQuery = ""
    private var searchJob: Job? = null
    private val sectionJobs = mutableMapOf<SearchAllEntity, Job>()

    /**
     * The state of the search.
     */
    public val state: StateFlow<UnifiedSearchState> = _state.asStateFlow()

    /**
     * The searched sections, in the order they are shown, without the ignored ones.
     */
    public val entities: List<SearchAllEntity> = searchedSections.map(Section<*>::entity)

    /**
     * Searches for [query], once typing pauses and a user is connected. The search fails when the client finishes
     * connecting without a user. A query that only differs in leading or trailing whitespace from the last one is not
     * searched again. A blank query clears the results right away.
     *
     * @param query The text to search for, 1 to 80 characters after removing leading and trailing whitespace.
     */
    public fun setQuery(query: String) {
        val trimmedQuery = query.trim()
        if (trimmedQuery == requestedQuery) return
        requestedQuery = trimmedQuery
        search(isDebounced = true)
    }

    /**
     * Searches for the last query again, right away. Use it after the whole search failed.
     */
    public fun retry() {
        search(isDebounced = false)
    }

    /**
     * Requests the first page of the section of [entity] again, after it failed. The other sections are not changed.
     *
     * @param entity The section to request again.
     */
    public fun retry(entity: SearchAllEntity) {
        sectionOf(entity)?.let(::reload)
    }

    /**
     * Loads the next page of the section of [entity] and adds it to the section. Does nothing while the section has
     * no next page or is already loading. Also tries again after loading the next page failed.
     *
     * @param entity The section to load more results for.
     */
    public fun loadMore(entity: SearchAllEntity) {
        sectionOf(entity)?.let(::loadMore)
    }

    /**
     * Finds the one-to-one conversation of the current user with the user with [userId].
     *
     * @param userId The ID of the other user.
     * @return A list with the conversation, an empty list when there is none, or a failure when it could not be looked
     * up, for example while offline or before a user is connected.
     */
    public suspend fun findDirectChannel(userId: String): Result<List<Channel>> {
        val currentUserId = chatClient.getCurrentUser()?.id
            ?: return Result.Failure(Error.GenericError("No user is connected"))
        val request = QueryChannelsRequest(
            filter = Filters.distinct(listOf(userId, currentUserId)),
            querySort = QuerySortByField.descByName("last_updated"),
            limit = 1,
            messageLimit = 0,
        )
        return chatClient.queryChannels(request).await()
    }

    override fun close() {
        ownScope.cancel()
    }

    private fun search(isDebounced: Boolean) {
        cancelRequests()
        val query = requestedQuery
        if (query.isEmpty()) {
            _state.value = UnifiedSearchState()
            return
        }
        searchJob = ownScope.launch {
            if (isDebounced) delay(SearchDebounce.debounceMsFor(query, SEARCH_DEBOUNCE_MS))
            // A section request started while typing paused is for the previous query.
            cancelSectionRequests()
            _state.value = UnifiedSearchState(query = query, isLoading = true)
            // A user who is still connecting, e.g. when the screen comes back after process death, can't search yet.
            if (chatClient.clientState.awaitConnectedUser() == null) {
                _state.value = UnifiedSearchState(query = query, isFailed = true)
                return@launch
            }
            val result = chatClient.searchAll(
                query = query,
                entities = entities.toSet(),
                channelsMatchMemberNames = channelsMatchMemberNames,
                messagesIncludeMembers = messagesIncludeMembers,
            ).awaitCancellable()
            _state.value = when (result) {
                is Result.Success -> searchedSections.fold(UnifiedSearchState(query = query)) { state, section ->
                    section.withFirstPage(state, result.value)
                }
                is Result.Failure -> UnifiedSearchState(query = query, isFailed = true)
            }
        }
    }

    private fun <T : Any> reload(section: Section<T>) {
        val current = section.get(_state.value) ?: return
        if (current.error == null || current.isReloading) return
        update(section) { it.copy(isReloading = true) }
        sectionJobs[section.entity] = ownScope.launch {
            val page = requestPage(section, next = null, limit = null)
            update(section) { latest -> page?.let(section::firstPage) ?: latest.copy(isReloading = false) }
        }
    }

    private fun <T : Any> loadMore(section: Section<T>) {
        val current = section.get(_state.value) ?: return
        val next = current.next ?: return
        if (current.isLoadingMore || current.isReloading) return
        update(section) { it.copy(isLoadingMore = true, isLoadMoreFailed = false) }
        sectionJobs[section.entity] = ownScope.launch {
            val page = requestPage(section, next = next, limit = pageSize)
            update(section) { latest ->
                if (page == null || page.error != null) {
                    latest.copy(isLoadingMore = false, isLoadMoreFailed = true)
                } else {
                    latest.copy(
                        // A result can move between pages, for example a channel with a new message.
                        items = (latest.items + page.items).distinctBy(section.id),
                        next = page.next,
                        isLoadingMore = false,
                    )
                }
            }
        }
    }

    /**
     * Requests one page of [section] for the query of the state, or null when the request failed.
     */
    private suspend fun <T : Any> requestPage(section: Section<T>, next: String?, limit: Int?): SearchAllSection<T>? =
        chatClient.searchAll(
            query = _state.value.query,
            entities = setOf(section.entity),
            limit = limit,
            next = next?.let { mapOf(section.entity to it) },
            channelsMatchMemberNames = channelsMatchMemberNames,
            messagesIncludeMembers = messagesIncludeMembers,
        ).awaitCancellable().getOrNull()?.let(section.result)

    private fun <T : Any> update(section: Section<T>, transform: (UnifiedSearchSection<T>) -> UnifiedSearchSection<T>) {
        _state.update { state -> section.get(state)?.let { section.set(state, transform(it)) } ?: state }
    }

    private fun cancelRequests() {
        searchJob?.cancel()
        cancelSectionRequests()
    }

    private fun cancelSectionRequests() {
        sectionJobs.values.forEach(Job::cancel)
        sectionJobs.clear()
    }

    private fun sectionOf(entity: SearchAllEntity): Section<*>? = searchedSections.firstOrNull { it.entity == entity }

    /**
     * How to read and write one section of the state, and how to read it from a [SearchAllResult].
     */
    private class Section<T : Any>(
        val entity: SearchAllEntity,
        val get: (UnifiedSearchState) -> UnifiedSearchSection<T>?,
        val set: (UnifiedSearchState, UnifiedSearchSection<T>) -> UnifiedSearchState,
        val result: (SearchAllResult) -> SearchAllSection<T>?,
        val id: (T) -> String,
    ) {
        fun firstPage(page: SearchAllSection<T>): UnifiedSearchSection<T> =
            UnifiedSearchSection(items = page.items.distinctBy(id), next = page.next, error = page.error)

        fun withFirstPage(state: UnifiedSearchState, result: SearchAllResult): UnifiedSearchState =
            result(result)?.let { set(state, firstPage(it)) } ?: state
    }

    private companion object {
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val MAX_PAGE_SIZE = 30
        private val DefaultSections = listOf(SearchAllEntity.CHANNELS, SearchAllEntity.MESSAGES)

        private val UsersSection = Section(
            entity = SearchAllEntity.USERS,
            get = UnifiedSearchState::users,
            set = { state, section -> state.copy(users = section) },
            result = SearchAllResult::users,
            id = User::id,
        )
        private val ChannelsSection = Section(
            entity = SearchAllEntity.CHANNELS,
            get = UnifiedSearchState::channels,
            set = { state, section -> state.copy(channels = section) },
            result = SearchAllResult::channels,
            id = Channel::cid,
        )
        private val MessagesSection = Section(
            entity = SearchAllEntity.MESSAGES,
            get = UnifiedSearchState::messages,
            set = { state, section -> state.copy(messages = section) },
            result = SearchAllResult::messages,
            id = Message::id,
        )
        private val SupportedSections = listOf(UsersSection, ChannelsSection, MessagesSection)

        private fun supportedSection(entity: SearchAllEntity): Section<*>? =
            SupportedSections.firstOrNull { it.entity == entity }
    }
}

/**
 * Runs the call and waits for its result. Unlike [Call.await], cancelling the coroutine also cancels the call, so a
 * search that a newer one replaces stops its request.
 */
private suspend fun <T : Any> Call<T>.awaitCancellable(): Result<T> = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue { result -> continuation.resume(result) }
}
