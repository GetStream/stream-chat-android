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

package io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.event.EventHandlingResult
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryChannelsResult
import io.getstream.chat.android.client.api.state.ChannelsStateData
import io.getstream.chat.android.client.api.state.querychannels.GroupedQueryConfig
import io.getstream.chat.android.client.errors.isPermanent
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.CidEvent
import io.getstream.chat.android.client.extensions.getCreatedAtOrDefault
import io.getstream.chat.android.client.extensions.internal.NEVER
import io.getstream.chat.android.client.internal.state.event.handler.grouped.internal.isUnreadInGroupFor
import io.getstream.chat.android.client.internal.state.model.querychannels.pagination.internal.toOfflinePaginationRequest
import io.getstream.chat.android.client.internal.state.plugin.QueryChannelsIdentifier
import io.getstream.chat.android.client.query.pagination.AnyChannelPaginationRequest
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.FilterObject
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.GroupedChannelsGroup
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.mergeChannelFromEvent
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.log.taggedLogger
import io.getstream.result.Result
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Date

private const val INITIAL_CHANNEL_OFFSET = 0
private const val CHANNEL_LIMIT = 30

@Suppress("TooManyFunctions")
internal class QueryChannelsLogic(
    internal val identifier: QueryChannelsIdentifier,
    private val client: ChatClient,
    private val queryChannelsStateLogic: QueryChannelsStateLogic,
    private val queryChannelsDatabaseLogic: QueryChannelsDatabaseLogic,
) {

    private val logger by taggedLogger("Chat:QueryChannelsLogic")

    /**
     * Serialises [applyGroupedResult] so concurrent grouped responses (e.g. recovery overlapping
     * with pagination) cannot interleave their multi-step writes to [queryChannelsStateLogic].
     */
    private val groupedResultMutex = Mutex()

    /**
     * Whether a grouped query has ever finished for this group, successfully or not. Distinguishes
     * a group that has never loaded from one that loaded and is genuinely empty, which state alone
     * cannot express: both hold an empty channel map.
     */
    @Volatile
    private var hasCompletedAQuery = false

    /**
     * Sets the current request and optimistically loads any cached channels for the given
     * [request] from the local database. The cached channels are added to the in-memory state.
     * No remote API call is made.
     */
    internal suspend fun loadOfflineChannels(request: QueryChannelsRequest) {
        setCurrentRequest(request)
        val offlineChannels = fetchChannelsFromCache(request.toOfflinePaginationRequest())
        // fetchChannelsFromCache suspends for DB I/O. During that suspension, fresh data may have
        // landed via another path. Check after the DB read to avoid appending stale offline data on
        // top of fresh channels.
        val existing = queryChannelsStateLogic.getChannels()
        if (!existing.isNullOrEmpty()) {
            logger.d { "[loadOfflineChannels] skipped (channels already populated: ${existing.size})" }
            return
        }
        if (offlineChannels != null) {
            queryChannelsStateLogic.addChannelsState(offlineChannels)
        }
        // Ensure channels map is non-null (empty if no cache) and loading is reset, so
        // channelsStateData transitions to OfflineNoResults instead of staying in Loading.
        queryChannelsStateLogic.initializeChannelsIfNeeded()
        queryChannelsStateLogic.setLoadingFirstPage(false)
    }

    /**
     * Grouped-only offline cache read. Called from the Grouped init flow. Standard's
     * [loadOfflineChannels] is untouched.
     *
     * Reads channels stored under the stable identifier-derived id and seeds in-memory state,
     * guarding against the case where a concurrent [applyGroupedResult] call has already populated
     * the state with fresh data.
     */
    internal suspend fun loadOfflineGroupedChannels() {
        if (identifier !is QueryChannelsIdentifier.Grouped) {
            logger.w { "[loadOfflineGroupedChannels] rejected (non-Grouped identifier: $identifier)" }
            return
        }
        val pagination = AnyChannelPaginationRequest().apply {
            channelOffset = 0
            channelLimit = CHANNEL_LIMIT
        }
        val cached = queryChannelsDatabaseLogic.fetchChannelsFromCache(pagination, identifier)
        val cachedChannels = cached?.channels
        groupedResultMutex.withLock {
            cached?.spec?.let { spec -> queryChannelsStateLogic.restoreGroupedQueryConfig(spec.filter, spec.querySort) }
            val existing = queryChannelsStateLogic.getChannels()
            val hasCachedChannels = !cachedChannels.isNullOrEmpty()
            if (existing.isNullOrEmpty() && hasCachedChannels) {
                logger.d { "[loadOfflineGroupedChannels] showing ${cachedChannels.size} cached channels" }
                queryChannelsStateLogic.addChannelsState(cachedChannels)
            }
            queryChannelsStateLogic.initializeChannelsIfNeeded()
            // Only stop loading once there is something to show. On a miss the flag is left as it
            // is: raised if a request is in flight, false if none is coming.
            if (hasCachedChannels || !existing.isNullOrEmpty()) {
                queryChannelsStateLogic.setLoadingFirstPage(false)
            }
        }
    }

    internal suspend fun queryOffline(pagination: AnyChannelPaginationRequest) {
        if (queryChannelsStateLogic.isLoading()) {
            logger.i { "[queryOffline] another query channels request is in progress. Ignoring this request." }
            return
        }

        val hasOffset = pagination.channelOffset > 0
        loadingPerPage(true, hasOffset)

        when (val cached = queryChannelsDatabaseLogic.fetchChannelsFromCache(pagination, identifier)) {
            null -> {
                // No cached spec found, rely on online data. Don't reset loading state here, and await online data.
            }

            else -> {
                // For predefined queries this restores the last persisted resolved filter/sort so
                // cached channels are sorted correctly before any network response. Not invoked for
                // standard or grouped queries — Standard's spec is fixed at construction; Grouped
                // doesn't reach this path in practice (its listener routes via applyGroupedResult).
                if (cached.spec.predefinedFilterName != null) {
                    applyResolvedSpec(cached.spec.filter, cached.spec.querySort)
                }
                addChannels(cached.channels)
                loadingPerPage(false, hasOffset)
            }
        }
    }

    private fun loadingPerPage(isLoading: Boolean, hasOffset: Boolean) {
        if (hasOffset) {
            queryChannelsStateLogic.setLoadingMore(isLoading)
        } else {
            queryChannelsStateLogic.setLoadingFirstPage(isLoading)
        }
    }

    /**
     * Marks a grouped first page as loading, for a group that has nothing to show and has never had
     * a query finish.
     *
     * Both halves are needed. Without [hasCompletedAQuery] a settled empty group would go back to a
     * spinner on every reconnect, since `SyncManager` recovers grouped lists through this listener.
     * Without the emptiness check a request would hide cached channels behind a spinner, because
     * [ChannelsStateData] reports `Loading` whenever the flag is set, regardless of content.
     *
     * Shares [groupedResultMutex] so the check cannot read a half-applied update.
     *
     * The raise is undone by the matching result, so an explicit `Call.cancel()` between the two
     * leaves the group on the loader until a later grouped query finishes. Cancelling the calling
     * coroutine or its scope is fine, the result listener still runs, and nothing in the SDK
     * cancels this call.
     */
    internal suspend fun startLoadingFirstPageIfNeverLoaded() {
        groupedResultMutex.withLock {
            if (!hasCompletedAQuery && queryChannelsStateLogic.getChannels().isNullOrEmpty()) {
                queryChannelsStateLogic.setLoadingFirstPage(true)
            }
        }
    }

    /**
     * Ends a grouped first-page load that produced no channels of its own: a failed request, or the
     * defensive case of a requested group the response left out.
     *
     * Both steps are needed to leave `Loading`, which [ChannelsStateData] reports while the flag is
     * set *or* while channels are still null.
     *
     * [completed] tells the two apart. A group the response omits has been answered, so it settles
     * and a later request leaves it on the empty state. A failure has not, so the group stays
     * never-loaded and a retry raises the loader again, which is what `queryOffline` does for a
     * standard list after a failed empty first page.
     */
    internal suspend fun finishFirstPageLoad(completed: Boolean) {
        groupedResultMutex.withLock {
            // Set with the clear, matching applyGroupedResult, so both writers hold the lock.
            if (completed) hasCompletedAQuery = true
            queryChannelsStateLogic.initializeChannelsIfNeeded()
            queryChannelsStateLogic.setLoadingFirstPage(false)
        }
    }

    internal fun setCurrentRequest(request: QueryChannelsRequest) {
        queryChannelsStateLogic.setCurrentRequest(request)
    }

    /** The cids of the channels this query has loaded. */
    internal fun cids(): Set<String> = queryChannelsStateLogic.getQuerySpecs().cids

    internal fun groupKey(): String? = (identifier as? QueryChannelsIdentifier.Grouped)?.groupKey

    internal fun groupedQueryConfig(): GroupedQueryConfig? = queryChannelsStateLogic.getGroupedQueryConfig()

    internal fun isGroupedQueryConfigRestored(): Boolean = queryChannelsStateLogic.isGroupedQueryConfigRestored()

    /**
     * Shares [groupedResultMutex], so storing a request's configuration cannot interleave with a result
     * being applied or with the cache restore.
     */
    internal suspend fun setGroupedQueryConfig(config: GroupedQueryConfig) {
        groupedResultMutex.withLock {
            queryChannelsStateLogic.setGroupedQueryConfig(config)
        }
    }

    internal fun currentRequest(): QueryChannelsRequest? = queryChannelsStateLogic.getState().currentRequest.value

    internal fun recoveryNeeded(): StateFlow<Boolean> {
        return queryChannelsStateLogic.getState().recoveryNeeded
    }

    /**
     * Forwards the resolved filter/sort to the state logic. Called by the listener with values
     * from `QueryChannelsResult.predefinedFilter`. A no-op for standard and grouped queries (the
     * state-logic guard short-circuits non-Predefined identifiers).
     */
    internal fun applyResolvedSpec(filter: FilterObject, sort: QuerySorter<Channel>) {
        queryChannelsStateLogic.applyResolvedSpec(filter, sort)
    }

    /**
     * Reads cached channels for this query's [identifier] from the offline DB and returns them.
     * Returns `null` when no spec is persisted under the identifier.
     */
    private suspend fun fetchChannelsFromCache(pagination: AnyChannelPaginationRequest): List<Channel>? {
        val channels = queryChannelsDatabaseLogic.fetchChannelsFromCache(pagination, identifier)?.channels
        logger.i {
            val message = if (channels == null) {
                "no channels found in the local storage"
            } else {
                "${channels.size} channels found in the local storage"
            }
            "[fetchChannelsFromCache] $message"
        }
        return channels
    }

    /**
     * Adds a new channel to the query.
     *
     * @param channel [Channel]
     */
    internal suspend fun addChannel(channel: Channel) {
        addChannels(listOf(channel))
    }

    /**
     * Registers [channel] in this query's tracking without updating the shared per-channel
     * state. Use this during event handling where per-channel state is already authoritative.
     * A subsequent [refreshChannelState] / [refreshChannelsState] call will reconcile the
     * query map with the live per-channel state.
     */
    internal fun trackChannel(channel: Channel) {
        queryChannelsStateLogic.trackChannel(channel)
    }

    /**
     * Adds [channel], resolved from an event, to the query. A channel with active state is only tracked, so its live
     * state is not replaced by a possibly stale copy. Any other channel is added like a channel from a query result,
     * which creates its state and stores the query.
     *
     * @param channel The channel to add.
     */
    internal suspend fun addChannelFromEvent(channel: Channel) {
        if (queryChannelsStateLogic.isActiveChannel(channel.cid)) trackChannel(channel) else addChannel(channel)
    }

    /**
     * Adds the channels that events asked to watch. A channel whose watch failed with a temporary error is added too,
     * when it was loaded or its event carries it. A grouped query does not add hidden channels.
     *
     * @param channelsToWatch The channels to add, by cid.
     * @param watchResults The results of [ChannelsWatcher.watch], by cid.
     * @param loadedCids The channels that already had their data in memory before the watch.
     */
    internal suspend fun addWatchedChannels(
        channelsToWatch: Map<String, ChannelToWatch>,
        watchResults: Map<String, Result<Channel>>,
        loadedCids: Set<String>,
    ) {
        val channelsToAdd = mutableListOf<Channel>()
        channelsToWatch.forEach { (cid, channelToWatch) ->
            when (val result = watchResults[cid]) {
                is Result.Success -> result.value.takeIf(::canList)?.let(channelsToAdd::add)
                is Result.Failure -> {
                    logger.e { "[addWatchedChannels] failed to watch $cid: ${result.value}" }
                    when {
                        result.value.isPermanent() || channelToWatch.mayBeUnreadable -> Unit
                        cid in loadedCids ->
                            queryChannelsStateLogic.getActiveChannelState(cid)?.takeIf(::canList)?.let(::trackChannel)
                        else -> channelToWatch.eventChannel?.withStoredData()?.let(channelsToAdd::add)
                    }
                }
                null -> Unit
            }
        }
        if (channelsToAdd.isNotEmpty()) addChannels(channelsToAdd)
    }

    /**
     * Adds what is stored of this channel of an event. A watch loads a stored channel before its request, and the event
     * is newer than that copy.
     */
    private fun Channel.withStoredData(): Channel {
        val storedChannel = queryChannelsStateLogic.getActiveChannelState(cid)?.takeIf { it.createdAt != null }
        val merged = storedChannel?.mergeChannelFromEvent(this) ?: this
        // The merge keeps the stored membership, which is missing when the user was added again.
        return merged.copy(membership = membership ?: merged.membership)
    }

    /** A partial channel update can reach a member who hid the channel. */
    private fun canList(channel: Channel): Boolean =
        identifier !is QueryChannelsIdentifier.Grouped || channel.hidden != true

    private suspend fun addChannels(channels: List<Channel>, fromServer: Boolean = false) {
        queryChannelsStateLogic.addChannelsState(channels, fromServer)
        queryChannelsStateLogic.getQuerySpecs().let { specs ->
            queryChannelsDatabaseLogic.insertQueryChannels(specs)
        }
    }

    /**
     * Applies a [GroupedChannelsGroup] response payload to this query's state.
     * Replaces channels on the first page, appends on subsequent pages.
     * Updates the next-page cursor and persists fresh data to the local database.
     *
     * With [keepsLoadedPages], a first page keeps the loaded channels when the group has more of them than the page and
     * more pages to load. The cursor still comes from the first page, so channels added since stay reachable.
     */
    internal suspend fun applyGroupedResult(
        group: GroupedChannelsGroup,
        isFirstPage: Boolean,
        keepsLoadedPages: Boolean = false,
    ) {
        if (identifier !is QueryChannelsIdentifier.Grouped) {
            logger.w { "[applyGroupedResult] rejected (non-Grouped identifier: $identifier)" }
            return
        }
        logger.d {
            "[applyGroupedResult] channels.size: ${group.channels.size}, isFirstPage: $isFirstPage, " +
                "keepsLoadedPages: $keepsLoadedPages, next: ${group.next}"
        }

        groupedResultMutex.withLock {
            val existing = queryChannelsStateLogic.getChannels()
            // The server's copy lacks messages only this device has; listed channels keep theirs through the merge.
            val channels = coroutineScope {
                group.channels.map { channel ->
                    async {
                        if (existing?.containsKey(channel.cid) == true) channel else channel.withLocalOnlyMessages()
                    }
                }.awaitAll()
            }
            if (isFirstPage) {
                val keepsPages = keepsLoadedPages && group.next != null && existing.orEmpty().size > channels.size
                // Only channels listed before the merge started are dropped; one an event listed since is newer than
                // the page. Channels still in the page keep their copy, so messages only this device has survive.
                if (!keepsPages) {
                    val pageCids = channels.mapTo(mutableSetOf()) { it.cid }
                    queryChannelsStateLogic.resetToPage(existing.orEmpty().keys - pageCids)
                }
                // Defensive: Grouped uses cursor pagination, not offset. Resetting guards against any
                // future cross-path leakage from a Standard offset query mistakenly sharing this state.
                queryChannelsStateLogic.setChannelsOffset(0)
            }

            queryChannelsStateLogic.setNextCursor(group.next)
            queryChannelsStateLogic.setEndOfChannels(group.next == null)
            queryChannelsStateLogic.addChannelsState(channels, fromServer = true)
            updateGroupedUnreadBase(group)
            queryChannelsStateLogic.setLoadingFirstPage(false)
            queryChannelsStateLogic.setLoadingMore(false)
            queryChannelsStateLogic.setRecoveryNeeded(false)
            hasCompletedAQuery = true

            queryChannelsDatabaseLogic.storeStateForChannels(
                channels = group.channels.toSet(),
                spec = queryChannelsStateLogic.getQuerySpecs(),
            )
        }
    }

    /**
     * A filtered group's badge is the unread channels not loaded yet plus the loaded ones that are unread now.
     * The server counts the whole group again on every page, so the loaded unread channels are taken out of that count.
     */
    private fun updateGroupedUnreadBase(group: GroupedChannelsGroup) {
        val userId = client.getCurrentUser()?.id
        if (queryChannelsStateLogic.getFilter() == Filters.neutral() || userId == null) {
            queryChannelsStateLogic.setGroupedUnreadBase(null)
            return
        }
        val notLoaded = group.unreadChannels - countLoadedUnreadChannels(userId)
        queryChannelsStateLogic.setGroupedUnreadBase(notLoaded.coerceAtLeast(0))
    }

    /**
     * The badge of a filtered group, or `null` when the group has no filter. Shares [groupedResultMutex], so it never
     * combines the channels of a page with the count from before that page.
     */
    internal suspend fun filteredGroupUnreadCount(): Int? = groupedResultMutex.withLock {
        val base = queryChannelsStateLogic.getGroupedUnreadBase()
        val userId = client.getCurrentUser()?.id
        if (base == null || userId == null) null else base + countLoadedUnreadChannels(userId)
    }

    /**
     * Mark-all-read also reads the channels of a filtered group that are not loaded, so none of them count any more.
     */
    internal suspend fun handleMarkAllRead() {
        groupedResultMutex.withLock {
            if (queryChannelsStateLogic.getGroupedUnreadBase() != null) {
                queryChannelsStateLogic.setGroupedUnreadBase(0)
            }
        }
    }

    private fun countLoadedUnreadChannels(userId: String): Int =
        queryChannelsStateLogic.getLoadedChannelsShownNow().count { it.isUnreadInGroupFor(userId) }

    private suspend fun Channel.withLocalOnlyMessages(): Channel {
        val serverIds: Set<String> = messages.mapTo(mutableSetOf()) { it.id }
        val newestServerMessageAt = messages.maxOfOrNull { it.getCreatedAtOrDefault(NEVER) }
        // Only messages newer than the server's page, so older pending edits don't leave a gap in the message list.
        val localOnly = queryChannelsDatabaseLogic.selectLocalOnlyMessages(cid)
            .filter { message ->
                message.id !in serverIds &&
                    (message.parentId == null || message.showInChannel) &&
                    message.isCreatedAfter(newestServerMessageAt) &&
                    message.isCreatedAfter(hiddenMessagesBefore)
            }
            .sortedBy { it.getCreatedAtOrDefault(NEVER) }
        return if (localOnly.isEmpty()) this else copy(messages = messages + localOnly)
    }

    private fun Message.isCreatedAfter(date: Date?): Boolean =
        date == null || getCreatedAtOrDefault(NEVER).after(date)

    /**
     * Applies the result of [request] to the list.
     *
     * @return The channels from the server that were listed: the page, plus the later pages when a first page
     * re-queried them. Empty when the request failed.
     */
    suspend fun onQueryChannelsResult(result: Result<List<Channel>>, request: QueryChannelsRequest): List<Channel> {
        logger.d { "[onQueryChannelsResult] result.isSuccess: ${result is Result.Success}, request: $request" }
        onOnlineQueryResult(result, request)

        val listedChannels = if (result is Result.Success) {
            logger.d { "Number of returned channels: ${result.value.size}" }
            updateOnlineChannels(request, result.value)
        } else {
            queryChannelsStateLogic.initializeChannelsIfNeeded()
            emptyList()
        }

        loadingPerPage(false, request.offset > 0)
        return listedChannels
    }

    /**
     * Runs [QueryChannelsRequest] which is querying the first page.
     *
     * Rebuilds the request from the [identifier] so the request stays consistent with how this
     * logic was registered: standard queries rebuild from filter/sort, predefined queries from
     * the predefined name + value maps (filter/querySort default; backend ignores them). Grouped
     * identifiers short-circuit — the grouped path uses `queryGroupedChannels` instead.
     *
     * @return The channels from the server that were listed: the first page, plus the later pages when they were
     * re-queried.
     */
    internal suspend fun queryFirstPage(): Result<List<Channel>> {
        logger.d { "[queryFirstPage] no args" }
        val currentRequest = queryChannelsStateLogic.getState().currentRequest.value
        val messageLimit = currentRequest?.messageLimit
        val memberLimit = currentRequest?.memberLimit
        val includeActiveMemberCount = currentRequest?.includeActiveMemberCount ?: false
        val request = when (identifier) {
            is QueryChannelsIdentifier.Standard -> QueryChannelsRequest(
                filter = identifier.filter,
                offset = INITIAL_CHANNEL_OFFSET,
                limit = CHANNEL_LIMIT,
                querySort = identifier.sort,
                messageLimit = messageLimit,
                memberLimit = memberLimit,
                includeActiveMemberCount = includeActiveMemberCount,
            )
            is QueryChannelsIdentifier.Predefined -> QueryChannelsRequest(
                predefinedFilter = identifier.name,
                limit = CHANNEL_LIMIT,
                filterValues = identifier.filterValues,
                sortValues = identifier.sortValues,
                offset = INITIAL_CHANNEL_OFFSET,
                messageLimit = messageLimit,
                memberLimit = memberLimit,
                includeActiveMemberCount = includeActiveMemberCount,
            )
            is QueryChannelsIdentifier.Grouped -> {
                logger.v { "[queryFirstPage] no-op for Grouped identifier" }
                return Result.Success(emptyList())
            }
        }.apply { includeScheduledMessages = currentRequest?.includeScheduledMessages == true }

        queryChannelsStateLogic.setCurrentRequest(request)

        val result = client.queryChannelsInternal(request).await()
        // Apply the server-resolved predefined filter/sort before processing channels, so the
        // cached state reflects the latest backend template (e.g. after sync recovery, where the
        // plugin listener path doesn't fire).
        if (result is Result.Success) {
            result.value.predefinedFilter?.let { predefined ->
                applyResolvedSpec(predefined.filter, predefined.sort)
            }
        }
        val channelsResult = result.map(QueryChannelsResult::channels)
        val listedChannels = onQueryChannelsResult(channelsResult, request)
        return channelsResult.map { listedChannels }
    }

    private suspend fun onOnlineQueryResult(result: Result<List<Channel>>, request: QueryChannelsRequest) {
        queryChannelsStateLogic.setRecoveryNeeded(result is Result.Failure)

        when (result) {
            is Result.Success -> {
                val channelsCount = result.value.toSet().size
                queryChannelsStateLogic.setEndOfChannels(channelsCount < request.limit)
                logger.i { "[onOnlineQueryResult] api call returned $channelsCount channels" }
                queryChannelsDatabaseLogic.storeStateForChannels(result.value.toSet())
            }

            is Result.Failure -> {
                logger.i { "[onOnlineQueryResult] query with filter ${request.filter} failed; recovery needed" }
            }
        }
    }

    /**
     * Updates the state based on the channels collection we received from the API.
     *
     * A first page that leaves out loaded channels also re-queries the later pages: see [refreshLaterPages]. Any other
     * page is added to the list.
     *
     * @param request The [QueryChannelsRequest].
     * @param channels The list of channels to update.
     * @return The channels from the server that were listed.
     */
    private suspend fun updateOnlineChannels(request: QueryChannelsRequest, channels: List<Channel>): List<Channel> {
        val existingChannels = queryChannelsStateLogic.getChannels()
        logger.d {
            "[updateOnlineChannels] isFirstPage: ${request.isFirstPage}, " +
                "channels.size: ${channels.size}, " +
                "existingChannels.size: ${existingChannels?.size ?: "null"}, " +
                "currentChannelsOffset: ${queryChannelsStateLogic.getChannelsOffset()}"
        }
        if (!request.isFirstPage || existingChannels.isNullOrEmpty()) {
            queryChannelsStateLogic.incrementChannelsOffset(channels.size)
            addChannels(channels, fromServer = true)
            return channels
        }
        val pageCids: Set<String> = channels.mapTo(mutableSetOf()) { it.cid }
        val notUpdatedCids = existingChannels.keys - pageCids
        logger.v { "[updateOnlineChannels] notUpdatedCids.size: ${notUpdatedCids.size}" }
        if (notUpdatedCids.isEmpty()) {
            addChannels(channels, fromServer = true)
            queryChannelsStateLogic.setChannelsOffset(queryChannelsStateLogic.getQuerySpecs().cids.size)
            return channels
        }
        return refreshLaterPages(request, channels, notUpdatedCids, loadedCids = existingChannels.keys)
    }

    /**
     * Re-queries the pages after the first one, up to as many channels as [loadedCids], and lists their channels with
     * the [firstPage]. The [notUpdatedCids] none of the pages returns are removed. A later-page channel that was
     * loaded and is no longer listed was removed while the pages were re-queried, so it is not listed again. The next
     * page then starts after the listed channels, so a page loaded while the pages are re-queried is kept.
     *
     * When a page fails, only the [firstPage] is added and the loaded channels stay: nothing is removed and the offset
     * is left as it is, since a page can load while the pages are re-queried.
     *
     * @return The channels from the server that were listed.
     */
    private suspend fun refreshLaterPages(
        request: QueryChannelsRequest,
        firstPage: List<Channel>,
        notUpdatedCids: Set<String>,
        loadedCids: Set<String>,
    ): List<Channel> {
        val laterChannels = fetchLaterPages(request, loadedCids.size)
        if (laterChannels == null) {
            addChannels(firstPage, fromServer = true)
            return firstPage
        }
        queryChannelsDatabaseLogic.storeStateForChannels(laterChannels.toSet())
        val removedMeanwhile = loadedCids - queryChannelsStateLogic.getQuerySpecs().cids
        val remoteCids: Set<String> = laterChannels.mapTo(mutableSetOf()) { it.cid }
        val cidsToRemove = notUpdatedCids - remoteCids
        logger.v {
            "[refreshLaterPages] laterChannels.size: ${laterChannels.size}, cidsToRemove.size: ${cidsToRemove.size}, " +
                "removedMeanwhile.size: ${removedMeanwhile.size}"
        }
        removeChannels(cidsToRemove.toList())
        val listedChannels = (firstPage + laterChannels.filterNot { it.cid in removedMeanwhile }).distinctBy { it.cid }
        addChannels(listedChannels, fromServer = true)
        queryChannelsStateLogic.setChannelsOffset(queryChannelsStateLogic.getQuerySpecs().cids.size)
        return listedChannels
    }

    /**
     * Returns the channels of the pages after the first one, by re-issuing [firstPageRequest] at advancing offsets
     * until [loadedCount] is reached or the server returns a short page. Might produce several requests.
     *
     * For [QueryChannelsIdentifier.Predefined] this is another predefined-filter request. The server-resolved filter
     * is never used instead, since the server owns the filter definition and the cached resolved value may be stale
     * (e.g. if the template changed).
     *
     * @return The channels, or null when a page fails.
     */
    private suspend fun fetchLaterPages(firstPageRequest: QueryChannelsRequest, loadedCount: Int): List<Channel>? {
        // Grouped queries do not use offset pagination; this path is unreachable in practice.
        if (identifier is QueryChannelsIdentifier.Grouped) return emptyList()
        val limit = firstPageRequest.limit
        logger.d { "[fetchLaterPages] limit: $limit, loadedCount: $loadedCount" }
        val laterChannels = mutableListOf<Channel>()
        var offset = limit
        while (offset < loadedCount) {
            val channels = fetchPage(firstPageRequest, offset) ?: return null
            laterChannels += channels
            offset += limit
            if (channels.size < limit) break
        }
        return laterChannels
    }

    /** @return The channels of the page at [offset], or null when the request fails. */
    private suspend fun fetchPage(firstPageRequest: QueryChannelsRequest, offset: Int): List<Channel>? {
        logger.v { "[fetchPage] offset: $offset, limit: ${firstPageRequest.limit}" }
        // copy() resets the properties declared in the class body.
        val request = firstPageRequest.copy(offset = offset).apply {
            includeScheduledMessages = firstPageRequest.includeScheduledMessages
        }
        return when (val result = client.queryChannelsInternal(request).await()) {
            is Result.Success -> result.value.channels
            is Result.Failure -> {
                logger.w { "[fetchPage] offset: $offset failed: ${result.value}" }
                null
            }
        }
    }

    internal suspend fun removeChannel(cid: String) = removeChannels(listOf(cid))

    private suspend fun removeChannels(cidList: List<String>) {
        if (queryChannelsStateLogic.getQuerySpecs().cids.isEmpty()) {
            logger.w { "[removeChannels] skipping remove channels as they are not loaded yet." }
            return
        }

        val cidSet = cidList.toSet()

        queryChannelsStateLogic.removeChannels(cidSet)
        queryChannelsStateLogic.getQuerySpecs().let { specs ->
            queryChannelsDatabaseLogic.insertQueryChannels(specs)
        }
    }

    /**
     * Refreshes multiple channels in this query.
     *
     * @param cidList The channels to refresh.
     */
    internal fun refreshChannelsState(cidList: Collection<String>) {
        queryChannelsStateLogic.refreshChannels(cidList)
    }

    internal fun refreshMembersStateForUsers(newUsers: Collection<User>) {
        queryChannelsStateLogic.refreshMembersStateForUsers(newUsers)
    }

    /**
     * Refreshes all channels returned in this query.
     * Supports use cases like marking all channels as read.
     */
    internal fun refreshAllChannelsState() {
        queryChannelsStateLogic.getQuerySpecs().cids.let(::refreshChannelsState)
    }

    internal suspend fun parseChatEventResults(chatEvents: List<ChatEvent>): List<EventHandlingResult> {
        val cids = chatEvents.filterIsInstance<CidEvent>().map { it.cid }.distinct()
        // Prefer in-memory per-channel state which has already been updated by the channel
        // event handlers. Fall back to DB for channels that are not currently active in memory.
        val inMemoryChannels = cids.mapNotNull { cid ->
            queryChannelsStateLogic.getActiveChannelState(cid)?.let { cid to it }
        }.toMap()
        val remainingCids = cids - inMemoryChannels.keys
        val dbChannels = if (remainingCids.isEmpty()) {
            emptyMap()
        } else {
            queryChannelsDatabaseLogic.selectChannels(remainingCids).associateBy { it.cid }
        }
        val resolvedChannels = inMemoryChannels + dbChannels

        return chatEvents.map { event ->
            val channel = (event as? CidEvent)?.let { resolvedChannels[it.cid] }
            val result = queryChannelsStateLogic.handleChatEvent(event, channel)
            when (identifier) {
                is QueryChannelsIdentifier.Grouped ->
                    result.skipWatchBelowLoadedChannels(event, channel, queryChannelsStateLogic.getState())
                        // Without a known request, the list is treated as watching, as the reconnect sync does.
                        .withoutWatchUnlessListWatches(event, channel, watch = groupedQueryConfig()?.watch ?: true)
                else -> result
            }
        }
    }

    /**
     * Refreshes a single channel.
     * @see [refreshChannelsState]
     *
     * @param cid The channel's cid to update.
     *
     */
    internal fun refreshChannelState(cid: String) {
        refreshChannelsState(listOf(cid))
    }
}
