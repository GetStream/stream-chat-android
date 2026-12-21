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

package io.getstream.chat.android.client.internal.state.plugin.listener.internal

import io.getstream.chat.android.client.api.state.querychannels.GroupedQueryConfig
import io.getstream.chat.android.client.internal.state.event.handler.grouped.internal.GroupedUnreadChannelsUpdater
import io.getstream.chat.android.client.internal.state.plugin.QueryChannelsIdentifier
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.plugin.listeners.QueryGroupedChannelsListener
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.GroupedChannels
import io.getstream.chat.android.models.GroupedChannelsGroupQuery
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.result.Result

internal class QueryGroupedChannelsListenerState(
    private val logic: LogicRegistry,
    private val globalState: MutableGlobalState,
    private val groupedUnreadChannelsUpdater: GroupedUnreadChannelsUpdater,
) : QueryGroupedChannelsListener {

    override suspend fun onQueryGroupedChannelsRequest(
        limit: Int?,
        groups: Map<String, GroupedChannelsGroupQuery>?,
        watch: Boolean,
        presence: Boolean,
        sort: QuerySorter<Channel>?,
    ) {
        // Capture config for every explicitly named group BEFORE the network call so that a
        // failed request still leaves enough state for SyncManager to retry with the same
        // parameters. When `groups == null` the caller is relying on the server's default group
        // set — we don't know the keys until the response, so we defer to the result-side capture
        // (which only fires on success, but in that case there is no failure to recover from).
        groups?.forEach { (key, groupQuery) ->
            val queryLogic = logic.queryChannels(QueryChannelsIdentifier.Grouped(key))
            queryLogic.setGroupedQueryConfig(
                GroupedQueryConfig(
                    limit = limit,
                    pageSize = groupQuery.limit,
                    watch = watch,
                    presence = presence,
                    filter = groupQuery.filter,
                    sort = sort,
                ),
            )
            // The only point that knows a fetch is starting: grouped state is initialised separately
            // from the query, so the offline load cannot tell an in-flight first page from no fetch.
            if (groupQuery.isFirstPage()) {
                queryLogic.startLoadingFirstPageIfNeverLoaded()
            }
        }
    }

    private fun GroupedChannelsGroupQuery.isFirstPage(): Boolean = next == null && prev == null

    /** Ends the first-page load for every [keys] entry that was requested as a first page. */
    private suspend fun finishFirstPageLoads(
        keys: Set<String>,
        groups: Map<String, GroupedChannelsGroupQuery>?,
        completed: Boolean,
    ) {
        keys.forEach { key ->
            if (groups?.get(key)?.isFirstPage() == true) {
                logic.queryChannels(QueryChannelsIdentifier.Grouped(key)).finishFirstPageLoad(completed)
            }
        }
    }

    override suspend fun onQueryGroupedChannelsResult(
        result: Result<GroupedChannels>,
        limit: Int?,
        groups: Map<String, GroupedChannelsGroupQuery>?,
        watch: Boolean,
        presence: Boolean,
    ) {
        onQueryGroupedChannelsResult(result, limit, groups, watch, presence, sort = null)
    }

    override suspend fun onQueryGroupedChannelsResult(
        result: Result<GroupedChannels>,
        limit: Int?,
        groups: Map<String, GroupedChannelsGroupQuery>?,
        watch: Boolean,
        presence: Boolean,
        sort: QuerySorter<Channel>?,
    ) {
        if (result !is Result.Success) {
            // The success path ends the load while applying the result, so failures must do it here.
            finishFirstPageLoads(groups.orEmpty().keys, groups, completed = false)
            return
        }

        // Only the first page carries initial unread counts.
        val isFirstPageRequest = groups.orEmpty().values.all { it.isFirstPage() }
        if (isFirstPageRequest) {
            globalState.updateCurrentUserState { state ->
                val counts = groupedUnreadChannelsUpdater.calculateUpdatedCounts(
                    current = state.groupedUnreadChannels,
                    result = result.value,
                )
                state.copy(groupedUnreadChannels = counts)
            }
        }

        // Defensive: today the server answers every requested group, with an empty channel list
        // when the group has nothing, so this is expected to be a no-op. It stays because a group
        // the response left out would never reach applyGroupedResult, and the loader it raised
        // would never come down.
        finishFirstPageLoads(groups.orEmpty().keys - result.value.groups.keys, groups, completed = true)

        result.value.groups.values.forEach { group -> globalState.updateChannelDrafts(group.channels) }

        // Route each returned group's channels into the per-group state. The captured config lets
        // both ChannelListViewModel.loadMoreGroupedChannels and SyncManager.updateGroupedQueryChannels
        // reuse the caller's original parameters on paginated and recovery calls respectively.
        result.value.groups.forEach { (key, group) ->
            // A request without `next`/`prev` cursors for this key (or no per-group query at all)
            // is a first-page request → replace channels. With a cursor → paginated → append.
            val perGroupQuery = groups?.get(key)
            val isFirstPage = perGroupQuery?.isFirstPage() ?: true
            val perGroupLimit = perGroupQuery?.limit
            val queryLogic = logic.queryChannels(QueryChannelsIdentifier.Grouped(key))
            queryLogic.setGroupedQueryConfig(
                GroupedQueryConfig(
                    limit = limit,
                    pageSize = perGroupLimit,
                    watch = watch,
                    presence = presence,
                    filter = perGroupQuery?.filter,
                    sort = sort,
                ),
            )
            val keepsLoadedPages = (groups as? ReconnectGroupQueries)?.keysKeepingPages?.contains(key) == true
            queryLogic.applyGroupedResult(group, isFirstPage = isFirstPage, keepsLoadedPages = keepsLoadedPages)
        }
    }
}
