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

package io.getstream.chat.android.compose.viewmodel.channels

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.event.ChatEventHandler
import io.getstream.chat.android.client.api.event.ChatEventHandlerFactory
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.state.ChannelsStateData
import io.getstream.chat.android.client.api.state.GlobalState
import io.getstream.chat.android.client.api.state.QueryChannelsState
import io.getstream.chat.android.client.api.state.globalStateFlow
import io.getstream.chat.android.client.api.state.initGroupedQueryChannelsAsState
import io.getstream.chat.android.client.api.state.queryChannelsAsState
import io.getstream.chat.android.client.internal.state.event.handler.grouped.internal.groupAwareChatEventHandlerFactory
import io.getstream.chat.android.client.internal.state.plugin.QueryChannelsIdentifier
import io.getstream.chat.android.compose.state.QueryConfig
import io.getstream.chat.android.compose.state.channels.list.ChannelListAction
import io.getstream.chat.android.compose.state.channels.list.ChannelListEvent
import io.getstream.chat.android.compose.state.channels.list.ChannelsState
import io.getstream.chat.android.compose.state.channels.list.ItemState
import io.getstream.chat.android.compose.state.channels.list.SearchQuery
import io.getstream.chat.android.compose.util.extensions.asState
import io.getstream.chat.android.core.utils.Debouncer
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.FilterObject
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.chat.android.ui.common.state.channels.actions.ChannelAction
import io.getstream.chat.android.ui.common.utils.SearchDebounce
import io.getstream.chat.android.ui.common.utils.extensions.defaultChannelListFilter
import io.getstream.chat.android.ui.common.utils.extensions.isOneToOne
import io.getstream.chat.android.ui.common.utils.extensions.userSessionEnds
import io.getstream.log.taggedLogger
import io.getstream.result.Result
import io.getstream.result.call.Call
import io.getstream.result.call.toUnitCall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlin.coroutines.cancellation.CancellationException

/**
 * ViewModel managing the state of a given Channel List.
 *
 * @param chatClient The prepared [ChatClient] instance required for fetching the data.
 * @param channelLimit How many channels we fetch per page.
 * @param memberLimit How many members are fetched for each channel item when loading channels.
 * When `null`, the server-side default is used.
 * @param messageLimit How many messages are fetched for each channel item when loading channels.
 * When `null`, the server-side default is used.
 * @param chatEventHandlerFactory The instance of [ChatEventHandlerFactory] used to create [ChatEventHandler].
 * @param searchDebounceMs The debounce time for search queries. Message search queries of 1-2 characters
 * are debounced for at least 500ms.
 * @param draftMessagesEnabled If the draft message feature is enabled.
 * @param messageSearchSort Sorting for message search results, used when [searchOptions] returns no message sort.
 * @param globalState A flow emitting the current [GlobalState].
 * @param searchOptions Builds the filters and sort used to search channels and messages.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions", "LongParameterList", "LargeClass")
public class ChannelListViewModel internal constructor(
    public val chatClient: ChatClient,
    private val mode: QueryMode,
    private val channelLimit: Int,
    private val memberLimit: Int?,
    private val messageLimit: Int?,
    private val chatEventHandlerFactory: ChatEventHandlerFactory,
    private val searchDebounceMs: Long,
    private val draftMessagesEnabled: Boolean,
    private val messageSearchSort: QuerySorter<Message>?,
    private val globalState: Flow<GlobalState>,
    private val searchOptions: ChannelListSearchOptions,
) : ViewModel() {

    /** Internal discriminator for the query modes supported by this ViewModel. */
    internal sealed interface QueryMode {
        data class Standard(
            val initialFilter: FilterObject?,
            val initialSort: QuerySorter<Channel>,
        ) : QueryMode

        data class Predefined(
            val name: String,
            val filterValues: Map<String, Any>?,
            val sortValues: Map<String, Any>?,
        ) : QueryMode

        data class Grouped(val groupKey: String) : QueryMode
    }

    /**
     * Creates a view model that queries channels by an explicit filter and sort.
     *
     * @param chatClient The prepared [ChatClient] instance required for fetching the data.
     * @param initialSort The initial sort used for [Channel]s. Can be changed at runtime via [setQuerySort].
     * @param initialFilters The data filter. When `null`, a default filter scoped to "messaging" channels the current
     * user is a member of is used. Can be changed at runtime via [setFilters].
     * @param channelLimit How many channels we fetch per page.
     * @param memberLimit How many members are fetched for each channel item when loading channels.
     * When `null`, the server-side default is used.
     * @param messageLimit How many messages are fetched for each channel item when loading channels.
     * When `null`, the server-side default is used.
     * @param chatEventHandlerFactory The instance of [ChatEventHandlerFactory] used to create [ChatEventHandler].
     * @param searchDebounceMs The debounce time for search queries. Message search queries of 1-2 characters
     * are debounced for at least 500ms.
     * @param draftMessagesEnabled If the draft message feature is enabled.
     * @param globalState A flow emitting the current [GlobalState].
     * @param searchOptions Builds the filters and sort used to search channels and messages.
     */
    public constructor(
        chatClient: ChatClient,
        initialSort: QuerySorter<Channel> = QuerySortByField.descByName("last_updated"),
        initialFilters: FilterObject? = null,
        channelLimit: Int = DEFAULT_CHANNEL_LIMIT,
        memberLimit: Int? = null,
        messageLimit: Int? = null,
        chatEventHandlerFactory: ChatEventHandlerFactory = ChatEventHandlerFactory(chatClient.clientState),
        searchDebounceMs: Long = SEARCH_DEBOUNCE_MS,
        draftMessagesEnabled: Boolean = true,
        globalState: Flow<GlobalState> = chatClient.globalStateFlow,
        searchOptions: ChannelListSearchOptions = ChannelListSearchOptions(),
    ) : this(
        chatClient = chatClient,
        mode = QueryMode.Standard(initialFilter = initialFilters, initialSort = initialSort),
        channelLimit = channelLimit,
        memberLimit = memberLimit,
        messageLimit = messageLimit,
        chatEventHandlerFactory = chatEventHandlerFactory,
        searchDebounceMs = searchDebounceMs,
        draftMessagesEnabled = draftMessagesEnabled,
        messageSearchSort = null,
        globalState = globalState,
        searchOptions = searchOptions,
    )

    /**
     * Creates a view model that queries channels by an explicit filter and sort.
     *
     * @param chatClient The prepared [ChatClient] instance required for fetching the data.
     * @param initialSort The initial sort used for [Channel]s. Can be changed at runtime via [setQuerySort].
     * @param initialFilters The data filter. When `null`, a default filter scoped to "messaging" channels the current
     * user is a member of is used. Can be changed at runtime via [setFilters].
     * @param channelLimit How many channels we fetch per page.
     * @param memberLimit How many members are fetched for each channel item when loading channels.
     * When `null`, the server-side default is used.
     * @param messageLimit How many messages are fetched for each channel item when loading channels.
     * When `null`, the server-side default is used.
     * @param chatEventHandlerFactory The instance of [ChatEventHandlerFactory] used to create [ChatEventHandler].
     * @param searchDebounceMs The debounce time for search queries. Message search queries of 1-2 characters
     * are debounced for at least 500ms.
     * @param draftMessagesEnabled If the draft message feature is enabled.
     * @param messageSearchSort Sorting for message search results. When `null`, the server-side default is used.
     * @param globalState A flow emitting the current [GlobalState].
     */
    @Deprecated(
        message = "Set the message search sort by overriding ChannelListSearchOptions.messageSort, " +
            "and use the constructor without messageSearchSort.",
    )
    public constructor(
        chatClient: ChatClient,
        initialSort: QuerySorter<Channel> = QuerySortByField.descByName("last_updated"),
        initialFilters: FilterObject? = null,
        channelLimit: Int = DEFAULT_CHANNEL_LIMIT,
        memberLimit: Int? = null,
        messageLimit: Int? = null,
        chatEventHandlerFactory: ChatEventHandlerFactory = ChatEventHandlerFactory(chatClient.clientState),
        searchDebounceMs: Long = SEARCH_DEBOUNCE_MS,
        draftMessagesEnabled: Boolean = true,
        messageSearchSort: QuerySorter<Message>?,
        globalState: Flow<GlobalState> = chatClient.globalStateFlow,
    ) : this(
        chatClient = chatClient,
        mode = QueryMode.Standard(initialFilter = initialFilters, initialSort = initialSort),
        channelLimit = channelLimit,
        memberLimit = memberLimit,
        messageLimit = messageLimit,
        chatEventHandlerFactory = chatEventHandlerFactory,
        searchDebounceMs = searchDebounceMs,
        draftMessagesEnabled = draftMessagesEnabled,
        messageSearchSort = messageSearchSort,
        globalState = globalState,
        searchOptions = ChannelListSearchOptions(),
    )

    /**
     * Creates a view model that queries channels using a predefined filter resolved by the server.
     *
     * The filter and sort are identified by [predefinedFilterName] and resolved server-side;
     * [filterValues] and [sortValues] interpolate into the predefined template. [setFilters] and
     * [setQuerySort] do not affect a view model created this way.
     *
     * @param chatClient The prepared [ChatClient] instance required for fetching the data.
     * @param predefinedFilterName The name of the predefined filter registered on the backend.
     * @param filterValues Optional values interpolated into the predefined filter template.
     * @param sortValues Optional values interpolated into the predefined sort template.
     * @param channelLimit How many channels we fetch per page.
     * @param memberLimit How many members are fetched for each channel item when loading channels.
     * When `null`, the server-side default is used.
     * @param messageLimit How many messages are fetched for each channel item when loading channels.
     * When `null`, the server-side default is used.
     * @param chatEventHandlerFactory The instance of [ChatEventHandlerFactory] used to create [ChatEventHandler].
     * @param searchDebounceMs The debounce time for search queries. Message search queries of 1-2 characters
     * are debounced for at least 500ms.
     * @param draftMessagesEnabled If the draft message feature is enabled.
     * @param globalState A flow emitting the current [GlobalState].
     * @param searchOptions Builds the filters and sort used to search channels and messages.
     */
    public constructor(
        chatClient: ChatClient,
        predefinedFilterName: String,
        filterValues: Map<String, Any>? = null,
        sortValues: Map<String, Any>? = null,
        channelLimit: Int = DEFAULT_CHANNEL_LIMIT,
        memberLimit: Int? = null,
        messageLimit: Int? = null,
        chatEventHandlerFactory: ChatEventHandlerFactory = ChatEventHandlerFactory(chatClient.clientState),
        searchDebounceMs: Long = SEARCH_DEBOUNCE_MS,
        draftMessagesEnabled: Boolean = true,
        globalState: Flow<GlobalState> = chatClient.globalStateFlow,
        searchOptions: ChannelListSearchOptions = ChannelListSearchOptions(),
    ) : this(
        chatClient = chatClient,
        mode = QueryMode.Predefined(
            name = predefinedFilterName,
            filterValues = filterValues,
            sortValues = sortValues,
        ),
        channelLimit = channelLimit,
        memberLimit = memberLimit,
        messageLimit = messageLimit,
        chatEventHandlerFactory = chatEventHandlerFactory,
        searchDebounceMs = searchDebounceMs,
        draftMessagesEnabled = draftMessagesEnabled,
        messageSearchSort = null,
        globalState = globalState,
        searchOptions = searchOptions,
    )

    /**
     * Creates a view model that queries channels using a predefined filter resolved by the server.
     *
     * The filter and sort are identified by [predefinedFilterName] and resolved server-side;
     * [filterValues] and [sortValues] interpolate into the predefined template. [setFilters] and
     * [setQuerySort] do not affect a view model created this way.
     *
     * @param chatClient The prepared [ChatClient] instance required for fetching the data.
     * @param predefinedFilterName The name of the predefined filter registered on the backend.
     * @param filterValues Optional values interpolated into the predefined filter template.
     * @param sortValues Optional values interpolated into the predefined sort template.
     * @param channelLimit How many channels we fetch per page.
     * @param memberLimit How many members are fetched for each channel item when loading channels.
     * When `null`, the server-side default is used.
     * @param messageLimit How many messages are fetched for each channel item when loading channels.
     * When `null`, the server-side default is used.
     * @param chatEventHandlerFactory The instance of [ChatEventHandlerFactory] used to create [ChatEventHandler].
     * @param searchDebounceMs The debounce time for search queries. Message search queries of 1-2 characters
     * are debounced for at least 500ms.
     * @param draftMessagesEnabled If the draft message feature is enabled.
     * @param messageSearchSort Sorting for message search results. When `null`, the server-side default is used.
     * @param globalState A flow emitting the current [GlobalState].
     */
    @Deprecated(
        message = "Set the message search sort by overriding ChannelListSearchOptions.messageSort, " +
            "and use the constructor without messageSearchSort.",
    )
    public constructor(
        chatClient: ChatClient,
        predefinedFilterName: String,
        filterValues: Map<String, Any>? = null,
        sortValues: Map<String, Any>? = null,
        channelLimit: Int = DEFAULT_CHANNEL_LIMIT,
        memberLimit: Int? = null,
        messageLimit: Int? = null,
        chatEventHandlerFactory: ChatEventHandlerFactory = ChatEventHandlerFactory(chatClient.clientState),
        searchDebounceMs: Long = SEARCH_DEBOUNCE_MS,
        draftMessagesEnabled: Boolean = true,
        messageSearchSort: QuerySorter<Message>?,
        globalState: Flow<GlobalState> = chatClient.globalStateFlow,
    ) : this(
        chatClient = chatClient,
        mode = QueryMode.Predefined(
            name = predefinedFilterName,
            filterValues = filterValues,
            sortValues = sortValues,
        ),
        channelLimit = channelLimit,
        memberLimit = memberLimit,
        messageLimit = messageLimit,
        chatEventHandlerFactory = chatEventHandlerFactory,
        searchDebounceMs = searchDebounceMs,
        draftMessagesEnabled = draftMessagesEnabled,
        messageSearchSort = messageSearchSort,
        globalState = globalState,
        searchOptions = ChannelListSearchOptions(),
    )

    /**
     * Grouped channel list constructor. Subscribes to the state identified by [groupKey] without
     * issuing a remote call; the state is populated externally by `queryGroupedChannels` responses.
     *
     * **IMPORTANT: This is an enterprise feature and is disabled by default. For more info, reach out to our
     * Contact & Support.**
     *
     * @param groupKey The name of the channels group.
     * @param chatClient The prepared [ChatClient] instance required for fetching the data.
     * @param searchDebounceMs The debounce time for search queries. Message search queries of 1-2 characters
     * are debounced for at least 500ms.
     * @param draftMessagesEnabled If the draft message feature is enabled.
     * @param globalState A flow emitting the current [GlobalState].
     * @param searchOptions Builds the filters and sort used to search channels and messages.
     */
    public constructor(
        groupKey: String,
        chatClient: ChatClient = ChatClient.instance(),
        searchDebounceMs: Long = SEARCH_DEBOUNCE_MS,
        draftMessagesEnabled: Boolean = true,
        globalState: Flow<GlobalState> = chatClient.globalStateFlow,
        searchOptions: ChannelListSearchOptions = ChannelListSearchOptions(),
    ) : this(
        chatClient = chatClient,
        mode = QueryMode.Grouped(groupKey),
        channelLimit = DEFAULT_CHANNEL_LIMIT,
        memberLimit = null,
        messageLimit = null,
        chatEventHandlerFactory = groupAwareChatEventHandlerFactory(
            groupKey = groupKey,
            clientState = chatClient.clientState,
        ),
        searchDebounceMs = searchDebounceMs,
        draftMessagesEnabled = draftMessagesEnabled,
        messageSearchSort = null,
        globalState = globalState,
        searchOptions = searchOptions,
    )

    /**
     * Grouped channel list constructor. Subscribes to the state identified by [groupKey] without
     * issuing a remote call; the state is populated externally by `queryGroupedChannels` responses.
     *
     * **IMPORTANT: This is an enterprise feature and is disabled by default. For more info, reach out to our
     * Contact & Support.**
     *
     * @param groupKey The name of the channels group.
     * @param chatClient The prepared [ChatClient] instance required for fetching the data.
     * @param searchDebounceMs The debounce time for search queries. Message search queries of 1-2 characters
     * are debounced for at least 500ms.
     * @param draftMessagesEnabled If the draft message feature is enabled.
     * @param messageSearchSort Sorting for message search results. When `null`, the server-side default is used.
     * @param globalState A flow emitting the current [GlobalState].
     */
    @Deprecated(
        message = "Set the message search sort by overriding ChannelListSearchOptions.messageSort, " +
            "and use the constructor without messageSearchSort.",
    )
    public constructor(
        groupKey: String,
        chatClient: ChatClient = ChatClient.instance(),
        searchDebounceMs: Long = SEARCH_DEBOUNCE_MS,
        draftMessagesEnabled: Boolean = true,
        messageSearchSort: QuerySorter<Message>?,
        globalState: Flow<GlobalState> = chatClient.globalStateFlow,
    ) : this(
        chatClient = chatClient,
        mode = QueryMode.Grouped(groupKey),
        channelLimit = DEFAULT_CHANNEL_LIMIT,
        memberLimit = null,
        messageLimit = null,
        chatEventHandlerFactory = groupAwareChatEventHandlerFactory(
            groupKey = groupKey,
            clientState = chatClient.clientState,
        ),
        searchDebounceMs = searchDebounceMs,
        draftMessagesEnabled = draftMessagesEnabled,
        messageSearchSort = messageSearchSort,
        globalState = globalState,
        searchOptions = ChannelListSearchOptions(),
    )

    private val logger by taggedLogger("Chat:ChannelListVM")

    /**
     * The scope used for channel list operations.
     */
    private val chListScope = viewModelScope.let { it + SupervisorJob(it.coroutineContext.job) }

    /**
     * The scope used for search operations.
     */
    private val searchScope = viewModelScope.let { it + SupervisorJob(it.coroutineContext.job) }

    /**
     * The debouncer used for search operations.
     */
    private val searchDebouncer = Debouncer(searchDebounceMs, searchScope)

    /**
     * The debouncer used for channel list operations.
     */
    private val queryChannelDebouncer = Debouncer(searchDebounceMs, chListScope)

    /**
     * Keeps track of the current filter. Only relevant for [QueryMode.Standard], the other modes follow a server-side
     * filtering spec.
     */
    private val filterFlow: MutableStateFlow<FilterObject?> = MutableStateFlow(
        when (mode) {
            is QueryMode.Standard -> mode.initialFilter
            is QueryMode.Predefined -> null
            is QueryMode.Grouped -> null
        },
    )

    /**
     * Keeps track of the current sort spec. Only relevant for [QueryMode.Standard], the other modes follow a
     * server-side sorting spec.
     */
    private val querySortFlow: MutableStateFlow<QuerySorter<Channel>> = MutableStateFlow(
        when (mode) {
            is QueryMode.Standard -> mode.initialSort
            is QueryMode.Predefined -> QuerySortByField()
            is QueryMode.Grouped -> QuerySortByField.descByName("last_updated")
        },
    )

    /**
     * The currently active query configuration, stored in a [MutableStateFlow]. It's created using
     * the `initialFilters` parameter and the initial sort, but can be changed.
     */
    private val queryConfigFlow = filterFlow.filterNotNull().combine(querySortFlow) { filters, sort ->
        QueryConfig(filters = filters, querySort = sort)
    }

    /**
     * The current state of the search input. When changed, it emits a new value in a flow, which
     * queries and loads new data.
     */
    private val _searchQuery = MutableStateFlow<SearchQuery>(SearchQuery.Empty)

    /**
     * The current search query.
     */
    public val searchQuery: SearchQuery by _searchQuery.asState(viewModelScope)

    /**
     * The refresh flow used to trigger a refresh of either channels or search results.
     */
    private val refreshFlow = MutableStateFlow(0L)

    /**
     * The current state of the channels screen. It holds all the information required to render the UI.
     */
    public var channelsState: ChannelsState by mutableStateOf(ChannelsState())
        private set

    /**
     * Currently selected channel, if any. Used to show the bottom drawer information when long
     * tapping on a list item.
     */
    public var selectedChannel: MutableState<Channel?> = mutableStateOf(null)
        private set

    /**
     * Currently active channel action, if any. Used to show a dialog for deleting or leaving a
     * channel/conversation.
     */
    public var activeChannelAction: ChannelAction? by mutableStateOf(null)
        private set

    // Buffer one emission so action callbacks aren't dropped if no collector is momentarily active.
    private val _events = MutableSharedFlow<ChannelListEvent>(extraBufferCapacity = 1)

    /**
     * Emits [ChannelListEvent]s as channel actions complete. Hot flow with no replay; collect it while the screen is
     * active to surface transient feedback such as a snackbar.
     */
    internal val events: SharedFlow<ChannelListEvent> = _events.asSharedFlow()

    /**
     * The state of our network connection - if we're online, connecting or offline.
     */
    public val connectionState: StateFlow<ConnectionState> = chatClient.clientState.connectionState

    /**
     * The state of the currently logged in user.
     */
    public val user: StateFlow<User?> = chatClient.clientState.user

    /**
     * Gives us the information about the list of channels mutes by the current user.
     */
    public val channelMutes: StateFlow<List<ChannelMute>> = globalState
        .flatMapLatest { it.channelMutes }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val globalMuted: StateFlow<List<Mute>> = globalState
        .flatMapLatest { it.muted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val globalBlockedUserIds: StateFlow<List<String>> = globalState
        .flatMapLatest { it.blockedUserIds }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val typingChannels: StateFlow<Map<String, TypingEvent>> = globalState
        .flatMapLatest { it.typingChannels }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val channelDraftMessages: StateFlow<Map<String, DraftMessage>> = globalState
        .flatMapLatest { it.channelDraftMessages }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /**
     * Current query channels state that contains filter, sort and other states related to channels query.
     */
    private var queryChannelsState: StateFlow<QueryChannelsState?> = MutableStateFlow(null)

    /**
     * The current state of the search Messages. When changed, it emits a new value in a flow, which
     * queries and loads new data.
     */
    private val searchMessageState: MutableStateFlow<SearchMessageState?> = MutableStateFlow(null)

    /**
     * Tracks the most recent next-page request issued by [loadMoreQueryChannels] so we can dedupe
     * repeated load-more clicks against an identical paginated request.
     */
    private var lastNextQuery: QueryChannelsRequest? = null

    /**
     * Whether the filter is the default one, built from the connected user, rather than one the app provided.
     */
    private var followsDefaultFilter = mode is QueryMode.Standard && mode.initialFilter == null

    /**
     * Emits the effective query input to react to. Standard mode reacts to filter/sort changes
     * (via [queryConfigFlow]) in addition to search and refresh; Predefined and Grouped modes
     * have server-owned filter/sort, so they only react to search and refresh.
     */
    private val activeQuery: Flow<SearchQuery> = when (mode) {
        is QueryMode.Standard ->
            combine(_searchQuery, queryConfigFlow, refreshFlow) { query, _, _ -> query }
        is QueryMode.Predefined ->
            combine(_searchQuery, refreshFlow) { query, _ -> query }
        is QueryMode.Grouped ->
            combine(_searchQuery, refreshFlow) { query, _ -> query }
    }

    /**
     * Combines the latest search query and filter to fetch channels and emit them to the UI.
     */
    init {
        if (followsDefaultFilter) {
            viewModelScope.launch {
                val filter = defaultChannelsFilter().first()
                if (followsDefaultFilter) this@ChannelListViewModel.filterFlow.value = filter
            }
        }

        viewModelScope.launch {
            init()
        }

        viewModelScope.launch {
            chatClient.clientState.userSessionEnds().collectLatest {
                clearUserState()
                // Reload once the next user is ready; their queries and searches are built from scratch.
                chatClient.clientState.initializationState.first { it == InitializationState.COMPLETE }
                if (followsDefaultFilter) {
                    // The default filter is built from the current user, and setting it reloads.
                    filterFlow.value = defaultChannelsFilter().first()
                } else {
                    refresh()
                }
            }
        }
    }

    /**
     * Refreshes either channels or search results.
     */
    public fun refresh() {
        logger.d { "[refresh] no args" }
        refreshFlow.update { it + 1 }
    }

    /**
     * Changes the currently selected channel state. This updates the UI state and allows us to observe
     * the state change.
     */
    public fun selectChannel(channel: Channel?) {
        this.selectedChannel.value = channel
    }

    /**
     * Changes the current query state. This updates the data flow and triggers another query operation.
     *
     * The new operation will hold the channels that match the new query.
     */
    public fun setSearchQuery(searchQuery: SearchQuery) {
        logger.d { "[setSearchQuery] searchQuery: $searchQuery" }
        // Changing the query starts a fresh load, so any pending load-more error no longer applies.
        channelsState = channelsState.copy(loadingError = false)
        this._searchQuery.value = searchQuery
    }

    /**
     * Allows for the change of filters used for channel queries.
     *
     * Use this if you need to support runtime filter changes, through custom filters UI. The applied
     * filter overrides the `initialFilters` set through the constructor.
     *
     * Warning: The filter that's applied will override the `initialFilters` set through the constructor.
     * Has no effect on view models constructed for a predefined-filter query (predefined identity is
     * fixed at construction) or for a grouped query (the group's filter is server-owned).
     *
     * After a user disconnects, setting the next user's filter before they finish connecting makes the reload use it.
     *
     * @param newFilters The new filters to be used as a baseline for filtering channels.
     */
    public fun setFilters(newFilters: FilterObject) {
        when (mode) {
            is QueryMode.Predefined -> {
                logger.w { "[setFilters] ignored — view model uses predefined filter '${mode.name}'" }
                return
            }
            is QueryMode.Grouped -> {
                logger.w { "[setFilters] no-op in Grouped mode (groupKey: ${mode.groupKey})" }
                return
            }
            is QueryMode.Standard -> Unit
        }
        followsDefaultFilter = false
        this.filterFlow.tryEmit(value = newFilters)
    }

    /**
     * Allows for the change of the query sort used for channel queries.
     *
     * Use this if you need to support runtime sort changes, through custom sort UI.
     *
     * Has no effect on view models constructed for a predefined-filter query (sort is resolved by
     * the server) or for a grouped query (the group's sort is fixed).
     */
    public fun setQuerySort(querySort: QuerySorter<Channel>) {
        when (mode) {
            is QueryMode.Predefined -> {
                logger.w { "[setQuerySort] ignored — view model uses predefined filter '${mode.name}'" }
                return
            }
            is QueryMode.Grouped -> {
                logger.w { "[setQuerySort] no-op in Grouped mode (groupKey: ${mode.groupKey})" }
                return
            }
            is QueryMode.Standard -> Unit
        }
        this.querySortFlow.tryEmit(value = querySort)
    }

    /**
     * Loads more data when the user reaches the end of the channels list.
     */
    public fun loadMore() {
        logger.d { "[loadMore] no args" }

        if (chatClient.clientState.isOffline) {
            logger.v { "[loadMore] rejected (client is offline)" }
            return
        }
        when (_searchQuery.value) {
            is SearchQuery.Empty,
            is SearchQuery.Channels,
            -> chListScope.launch { loadMoreQueryChannels() }
            is SearchQuery.Messages,
            -> searchScope.launch { loadMoreQueryMessages() }
        }
    }

    /**
     * Executes the given [ChannelAction] immediately if it doesn't require confirmation,
     * or stores it as [activeChannelAction] to show a confirmation dialog.
     *
     * @param action The action to execute or confirm.
     */
    public fun executeOrConfirm(action: ChannelAction) {
        if (action.confirmationPopup != null) {
            activeChannelAction = action
        } else {
            action.onAction()
            dismissChannelAction()
        }
    }

    /**
     * Executes the currently pending [activeChannelAction] after user confirmation
     * and dismisses it from the UI.
     */
    public fun confirmPendingAction() {
        activeChannelAction?.onAction?.invoke()
        dismissChannelAction()
    }

    /**
     * Mutes a channel.
     *
     * @param channel The channel to mute.
     */
    public fun muteChannel(channel: Channel) {
        dismissChannelAction()

        chatClient.muteChannel(channel.type, channel.id)
            .enqueueTrackingError(ChannelListAction.MuteChannel)
    }

    /**
     * Pins a channel.
     *
     * @param channel The channel to pin.
     */
    public fun pinChannel(channel: Channel) {
        dismissChannelAction()
        chatClient.pinChannel(channel.type, channel.id)
            .enqueueTrackingError(ChannelListAction.PinChannel)
    }

    /**
     * Unpins a channel.
     *
     * @param channel The channel to unpin.
     */
    public fun unpinChannel(channel: Channel) {
        dismissChannelAction()
        chatClient.unpinChannel(channel.type, channel.id)
            .enqueueTrackingError(ChannelListAction.UnpinChannel)
    }

    /**
     * Marks the whole channel as unread, without picking a message. The channel then shows an unread mark with no
     * unread count. Needs the soft unread feature on the app, or the request fails.
     *
     * @param channel The channel to mark as unread.
     */
    public fun markChannelUnread(channel: Channel) {
        dismissChannelAction()
        chatClient.markUnread(channel.type, channel.id)
            .enqueueTrackingError(ChannelListAction.MarkChannelUnread)
    }

    /**
     * Marks the channel as read, which clears its unread count and its unread mark.
     *
     * @param channel The channel to mark as read.
     */
    public fun markChannelRead(channel: Channel) {
        dismissChannelAction()
        chatClient.markRead(channel.type, channel.id)
            .enqueueTrackingError(ChannelListAction.MarkChannelRead)
    }

    public fun archiveChannel(channel: Channel) {
        dismissChannelAction()
        chatClient.archiveChannel(channel.type, channel.id)
            .enqueueTrackingError(ChannelListAction.ArchiveChannel)
    }

    public fun unarchiveChannel(channel: Channel) {
        dismissChannelAction()
        chatClient.unarchiveChannel(channel.type, channel.id)
            .enqueueTrackingError(ChannelListAction.UnarchiveChannel)
    }

    /**
     * Unmutes a channel.
     *
     * @param channel The channel to unmute.
     */
    public fun unmuteChannel(channel: Channel) {
        dismissChannelAction()

        chatClient.unmuteChannel(channel.type, channel.id)
            .enqueueTrackingError(ChannelListAction.UnmuteChannel)
    }

    /**
     * Deletes a channel, after the user chooses the delete [ChannelAction]. It also removes the
     * [activeChannelAction], to remove the dialog from the UI.
     *
     * @param channel The channel to delete.
     */
    public fun deleteConversation(channel: Channel) {
        dismissChannelAction()

        chatClient.channel(channel.cid).delete().toUnitCall().enqueue { result ->
            when (result) {
                is Result.Success -> _events.tryEmit(ChannelListEvent.ChannelDeleted)
                is Result.Failure -> _events.tryEmit(ChannelListEvent.ActionError(ChannelListAction.DeleteChannel))
            }
        }
    }

    /**
     * Leaves a channel, after the user chooses the leave [ChannelAction]. It also removes the
     * [activeChannelAction], to remove the dialog from the UI.
     *
     * @param channel The channel to leave.
     */
    public fun leaveGroup(channel: Channel) {
        dismissChannelAction()

        chatClient.clientState.user.value?.let { user ->
            chatClient.channel(channel.type, channel.id)
                .removeMembers(listOf(user.id))
                .enqueueTrackingError(ChannelListAction.LeaveGroup)
        }
    }

    /**
     * Mutes a user (used for DM channels).
     *
     * @param userId The ID of the user to mute.
     */
    public fun muteUser(userId: String) {
        dismissChannelAction()
        chatClient.muteUser(userId)
            .enqueueTrackingError(ChannelListAction.MuteUser)
    }

    /**
     * Unmutes a user (used for DM channels).
     *
     * @param userId The ID of the user to unmute.
     */
    public fun unmuteUser(userId: String) {
        dismissChannelAction()
        chatClient.unmuteUser(userId)
            .enqueueTrackingError(ChannelListAction.UnmuteUser)
    }

    /**
     * Blocks a user (used for DM channels).
     *
     * @param userId The ID of the user to block.
     */
    public fun blockUser(userId: String) {
        dismissChannelAction()
        chatClient.blockUser(userId)
            .enqueueTrackingError(ChannelListAction.BlockUser)
    }

    /**
     * Unblocks a user (used for DM channels).
     *
     * @param userId The ID of the user to unblock.
     */
    public fun unblockUser(userId: String) {
        dismissChannelAction()
        chatClient.unblockUser(userId)
            .enqueueTrackingError(ChannelListAction.UnblockUser)
    }

    /**
     * Enqueues this call, emitting a [ChannelListEvent.ActionError] for [action] if it fails.
     */
    private fun <T : Any> Call<T>.enqueueTrackingError(action: ChannelListAction) {
        enqueue { result ->
            if (result is Result.Failure) {
                _events.tryEmit(ChannelListEvent.ActionError(action))
            }
        }
    }

    /**
     * Checks if the channel is muted for the current user.
     *
     * @param cid The CID of the channel that needs to be checked.
     * @return True if the channel is muted for the current user.
     */
    public fun isChannelMuted(cid: String): Boolean = channelMutes.value.any { cid == it.channel?.cid }

    /**
     * Checks if a user is muted by the current user.
     *
     * @param userId The ID of the user to check.
     * @return True if the user is muted.
     */
    public fun isUserMuted(userId: String): Boolean = globalMuted.value.any { it.target?.id == userId }

    /**
     * Checks if a user is blocked by the current user.
     *
     * @param userId The ID of the user to check.
     * @return True if the user is blocked.
     */
    public fun isUserBlocked(userId: String): Boolean = globalBlockedUserIds.value.contains(userId)

    /**
     * Dismisses the [activeChannelAction] and removes it from the UI.
     */
    public fun dismissChannelAction() {
        activeChannelAction = null
        selectedChannel.value = null
    }

    /**
     * Makes the initial query to request channels and starts observing state changes.
     */
    private suspend fun init() {
        logger.d { "[init] no args" }
        activeQuery.collectLatest { query ->
            logger.i { "[observeInit] query: $query" }
            when (query) {
                is SearchQuery.Empty,
                is SearchQuery.Channels,
                -> {
                    searchScope.coroutineContext.cancelChildren()
                    when (mode) {
                        is QueryMode.Standard,
                        is QueryMode.Predefined,
                        -> {
                            // Standard QueryChannels
                            observeQueryChannels(query.query)
                        }
                        is QueryMode.Grouped ->
                            if (query.query.length >= MIN_CHANNEL_SEARCH_QUERY_LENGTH) {
                                // Standard QueryChannels (with purpose of searching channels)
                                observeQueryChannels(query.query)
                            } else {
                                // GroupedQueryChannels -> just observe underlying state
                                observeGroupedChannels(mode.groupKey)
                            }
                    }
                }
                is SearchQuery.Messages -> {
                    chListScope.coroutineContext.cancelChildren()
                    handleSearchQuery(query.query)
                    observeSearchMessages(query.query)
                }
            }
        }
    }

    private suspend fun observeSearchMessages(query: String) = runCatching {
        logger.d { "[observeSearchMessages] query: '$query'" }
        searchMessageState.filterNotNull().collectLatest {
            logger.v { "[observeSearchMessages] state: ${it.stringify()}" }
            val channels = chatClient.repositoryFacade.selectChannels(it.messages.map { message -> message.cid })
            channelsState = channelsState.copy(
                searchQuery = _searchQuery.value,
                isLoading = it.isLoading,
                isLoadingMore = it.isLoadingMore,
                endOfChannels = !it.canLoadMore,
                channelItems = it.messages.map {
                    val channel = channels.firstOrNull { channel -> channel.cid == it.cid }
                    ItemState.SearchResultItemState(
                        message = it,
                        channel = channel,
                    )
                },
            )
        }
    }.onFailure {
        when (it is CancellationException) {
            true -> logger.v { "[observeSearchMessages] cancelled('$query')" }
            else -> logger.e { "[observeSearchMessages] failed: $it" }
        }
    }

    private fun handleSearchQuery(query: String) {
        val debounceMs = SearchDebounce.debounceMsFor(query.trim(), searchDebounceMs)
        logger.d { "[handleSearchQuery] query: '$query', debounceMs: $debounceMs" }
        searchDebouncer.submitSuspendable(debounceMs) {
            searchMessagesForQuery(query)
        }
    }

    private suspend fun searchMessagesForQuery(query: String) {
        logger.d { "[searchMessagesForQuery] query: '$query'" }
        val params = messageSearchParams(query)
        val channelFilter = searchOptions.messageChannelFilter(params) ?: run {
            logger.v { "[searchMessagesForQuery] rejected (no channel filter)" }
            return
        }
        val newState = SearchMessageState(query = query, isLoading = true)
        searchMessageState.value = newState
        searchMessageState.value = searchMessages(src = "new", newState, params, channelFilter).also {
            logger.v { "[searchMessagesForQuery] completed('$query'): ${it.messages.size}" }
        }
    }

    private suspend fun loadMoreQueryMessages() {
        logger.d { "[loadMoreQueryMessages] no args" }
        val currentState = searchMessageState.value ?: run {
            logger.v { "[loadMoreQueryMessages] rejected (no current state)" }
            return
        }
        if (currentState.isLoading) {
            logger.v { "[loadMoreQueryMessages] rejected (already loading)" }
            return
        }
        if (currentState.isLoadingMore) {
            logger.v { "[loadMoreQueryMessages] rejected (already loading more)" }
            return
        }
        if (!currentState.canLoadMore) {
            logger.v { "[loadMoreQueryMessages] rejected (end of messages)" }
            return
        }
        val query = currentState.query
        logger.v { "[loadMoreQueryMessages] query: 'query'" }
        val params = messageSearchParams(query)
        val channelFilter = searchOptions.messageChannelFilter(params) ?: run {
            logger.v { "[loadMoreQueryMessages] rejected (no channel filter)" }
            return
        }
        val newState = currentState.copy(isLoadingMore = true)
        searchMessageState.value = newState
        searchMessageState.value = searchMessages(src = "more", newState, params, channelFilter).also {
            logger.v { "[loadMoreQueryMessages] completed('$query'): ${it.messages.size}" }
        }
    }

    /**
     * Searches for messages based on the current query.
     */
    private suspend fun searchMessages(
        src: String,
        currentState: SearchMessageState,
        params: ChannelListSearchOptions.MessageSearchParams,
        channelFilter: FilterObject,
    ): SearchMessageState {
        val limit = channelLimit
        val next = currentState.next
        val sort = searchOptions.messageSort(params) ?: messageSearchSort
        logger.v {
            "[searchMessages] #$src; query: '${currentState.query}', sort: $sort, next: $next, " +
                "limit: $limit"
        }
        val result = chatClient.searchMessages(
            channelFilter = channelFilter,
            messageFilter = searchOptions.messageFilter(params),
            sort = sort,
            limit = limit,
            next = next,
        ).await()
        return when (result) {
            is io.getstream.result.Result.Success -> {
                logger.v { "[searchMessages] #$src; completed(messages.size: ${result.value.messages.size})" }
                currentState.copy(
                    messages = currentState.messages + result.value.messages,
                    isLoading = false,
                    isLoadingMore = false,
                    canLoadMore = !result.value.next.isNullOrEmpty(),
                    next = result.value.next,
                )
            }

            is io.getstream.result.Result.Failure -> {
                logger.e { "[searchMessages] #$src; failed: ${result.value}" }
                currentState.copy(
                    isLoading = false,
                    isLoadingMore = false,
                )
            }
        }
    }

    /**
     * Creates a [QueryChannelsState] by issuing a remote queryChannels request built from the
     * given [searchQuery] (via [buildQueryChannelsRequest]) and starts collecting from it.
     */
    private fun observeQueryChannels(searchQuery: String) =
        observeQueryChannelsInternal(tag = "observeQueryChannels") { scope ->
            val request = buildQueryChannelsRequest(searchQuery) ?: return@observeQueryChannelsInternal null
            chatClient.queryChannelsAsState(
                request = request,
                chatEventHandlerFactory = chatEventHandlerFactory,
                coroutineScope = scope,
            )
        }

    /**
     * Subscribes to the identifier-keyed [QueryChannelsState] for the Grouped variant identified
     * by [groupKey], without triggering a remote API call. State is populated externally by
     * `queryGroupedChannels` responses routed through the listener.
     */
    private fun observeGroupedChannels(groupKey: String) =
        observeQueryChannelsInternal(tag = "observeGroupedChannels") { scope ->
            chatClient.initGroupedQueryChannelsAsState(
                identifier = QueryChannelsIdentifier.Grouped(groupKey),
                chatEventHandlerFactory = chatEventHandlerFactory,
                coroutineScope = scope,
            )
        }

    /**
     * Drops the channels, search results and selection loaded for the previous user, and stops their queries.
     */
    private fun clearUserState() {
        logger.d { "[clearUserState] no args" }
        chListScope.coroutineContext.cancelChildren()
        searchScope.coroutineContext.cancelChildren()
        queryChannelsState = MutableStateFlow(null)
        // The default filter names the previous user, so nothing may query with it until it's rebuilt.
        if (followsDefaultFilter) filterFlow.value = null
        searchMessageState.value = null
        lastNextQuery = null
        dismissChannelAction()
        channelsState = ChannelsState(searchQuery = _searchQuery.value)
    }

    /**
     * Shared implementation for observing a [QueryChannelsState] from a [createState] producer.
     */
    private fun observeQueryChannelsInternal(
        tag: String,
        createState: (CoroutineScope) -> StateFlow<QueryChannelsState?>?,
    ) = runCatching {
        queryChannelDebouncer.submitSuspendable {
            // Ends with this observation, so a replaced query stops instead of re-running for later users.
            val observationScope = CoroutineScope(currentCoroutineContext())
            queryChannelsState = createState(observationScope) ?: return@submitSuspendable
            queryChannelsState.filterNotNull().collectLatest { queryChannelsState ->
                combine(
                    queryChannelsState.channelsStateData,
                    channelMutes,
                    typingChannels,
                    channelDraftMessages,
                    globalMuted,
                ) { state, channelMutes, typingChannels, channelDraftMessages, userMutes ->
                    when (state) {
                        ChannelsStateData.NoQueryActive,
                        ChannelsStateData.Loading,
                        -> {
                            logger.d { "[observeQueryChannels] state: Loading" }
                            channelsState.copy(isLoading = true, searchQuery = _searchQuery.value)
                        }

                        ChannelsStateData.OfflineNoResults -> {
                            logger.v { "[observeQueryChannels] state: OfflineNoResults(channels are empty)" }
                            channelsState.copy(
                                isLoading = false,
                                channelItems = emptyList(),
                                searchQuery = _searchQuery.value,
                            )
                        }

                        is ChannelsStateData.Result -> {
                            logger.v { "[$tag] state: Result(channels.size: ${state.channels.size})" }
                            channelsState.copy(
                                isLoading = false,
                                channelItems = createChannelItems(
                                    channels = state.channels,
                                    channelMutes = channelMutes,
                                    userMutes = userMutes,
                                    typingEvents = typingChannels,
                                    draftMessages = channelDraftMessages.takeIf { draftMessagesEnabled } ?: emptyMap(),
                                ),
                                isLoadingMore = false,
                                endOfChannels = queryChannelsState.endOfChannels.value,
                                searchQuery = _searchQuery.value,
                            )
                        }
                    }
                }.collectLatest { newState -> channelsState = newState }
            }
        }
    }.onFailure {
        when (it is CancellationException) {
            true -> logger.v { "[$tag] cancelled" }
            else -> logger.e { "[$tag] failed: $it" }
        }
    }

    /**
     * Builds a [QueryChannelsRequest] for the current [mode] and [searchQuery]. Returns `null` in Standard
     * mode when the filter has not yet been resolved (e.g. before [buildDefaultFilter] completes); in that
     * case the caller should skip the request — the next emission of [filterFlow] will re-trigger.
     *
     * In Predefined mode with an active channel search, falls back to [channelSearchRequest] (the predefined
     * filter is server-owned and cannot be combined locally).
     */
    private fun buildQueryChannelsRequest(searchQuery: String): QueryChannelsRequest? = when (val mode = mode) {
        is QueryMode.Standard -> {
            val baseFilter = filterFlow.value ?: return null
            QueryChannelsRequest(
                filter = baseFilter,
                limit = channelLimit,
                messageLimit = messageLimit,
                memberLimit = memberLimit,
            ).withStandardFilterAndSort(baseFilter, searchQuery)
        }
        is QueryMode.Predefined -> if (searchQuery.length >= MIN_CHANNEL_SEARCH_QUERY_LENGTH) {
            channelSearchRequest(searchQuery)
        } else {
            QueryChannelsRequest(
                predefinedFilter = mode.name,
                filterValues = mode.filterValues,
                sortValues = mode.sortValues,
                limit = channelLimit,
                messageLimit = messageLimit,
                memberLimit = memberLimit,
            )
        }
        // When in Grouped mode, this is reached only when search is active
        is QueryMode.Grouped -> channelSearchRequest(searchQuery)
    }

    /**
     * Builds the channel search request for the modes whose filter and sort are server-owned, so the search
     * replaces them instead of extending them.
     */
    private fun channelSearchRequest(searchQuery: String): QueryChannelsRequest {
        val params = channelSearchParams(searchQuery, listFilter = null, listSort = null)
        return QueryChannelsRequest(
            filter = searchOptions.channelFilter(params),
            querySort = searchOptions.channelSort(params),
            limit = channelLimit,
            messageLimit = messageLimit,
            memberLimit = memberLimit,
        )
    }

    /**
     * Sets the Standard mode filter and sort: the ones of the channel list, or the channel search ones from
     * [searchOptions] when [searchQuery] is long enough to search.
     */
    private fun QueryChannelsRequest.withStandardFilterAndSort(
        listFilter: FilterObject,
        searchQuery: String,
    ): QueryChannelsRequest {
        val listSort = querySortFlow.value
        if (searchQuery.length < MIN_CHANNEL_SEARCH_QUERY_LENGTH) {
            return copy(filter = listFilter, querySort = listSort)
        }
        val params = channelSearchParams(searchQuery, listFilter, listSort)
        return copy(filter = searchOptions.channelFilter(params), querySort = searchOptions.channelSort(params))
    }

    private suspend fun loadMoreQueryChannels() {
        logger.d { "[loadMoreQueryChannels] no args" }

        // Grouped + no active channel search uses cursor pagination via queryGroupedChannels.
        if (mode is QueryMode.Grouped &&
            _searchQuery.value.query.length < MIN_CHANNEL_SEARCH_QUERY_LENGTH
        ) {
            loadMoreGroupedChannels(mode.groupKey)
            return
        }

        val currentQuery = queryChannelsState.value?.nextPageRequest?.value
        if (currentQuery == null) {
            logger.v { "[loadMoreQueryChannels] rejected (no current query)" }
            return
        }
        if (channelsState.endOfChannels) {
            logger.v { "[loadMoreQueryChannels] rejected (end of channels)" }
            return
        }
        if (channelsState.isLoadingMore) {
            logger.v { "[loadMoreQueryChannels] rejected (already loading more)" }
            return
        }
        val nextQuery = when (mode) {
            is QueryMode.Standard -> {
                val currentFilter = filterFlow.value ?: run {
                    logger.v { "[loadMoreQueryChannels] rejected (no current filter)" }
                    return
                }
                currentQuery.withStandardFilterAndSort(currentFilter, _searchQuery.value.query)
            }
            is QueryMode.Predefined -> currentQuery
            is QueryMode.Grouped -> currentQuery
        }
        if (lastNextQuery == nextQuery) {
            logger.v { "[loadMoreQueryChannels] rejected (same query)" }
            return
        }
        lastNextQuery = nextQuery
        logger.v { "[loadMoreQueryChannels] offset: ${nextQuery.offset}, limit: ${nextQuery.limit}" }
        // Preserve loadingError until the outcome is known, so a failing retry doesn't clear and re-set it.
        channelsState = channelsState.copy(isLoadingMore = true)
        val result = chatClient.queryChannels(nextQuery).await()
        if (result.isSuccess) {
            logger.v { "[loadMoreQueryChannels] completed; channels.size: ${result.getOrNull()?.size}" }
            channelsState = channelsState.copy(isLoadingMore = false, loadingError = false)
        } else {
            logger.e { "[loadMoreQueryChannels] failed: ${result.errorOrNull()}" }
            // Clear the cached query so a retry re-issues this page instead of being rejected as a duplicate.
            lastNextQuery = null
            channelsState = channelsState.copy(isLoadingMore = false, loadingError = true)
        }
    }

    private suspend fun loadMoreGroupedChannels(groupKey: String) {
        logger.d { "[loadMoreGroupedChannels] groupKey: $groupKey" }
        val state = queryChannelsState.value
        if (state == null) {
            logger.v { "[loadMoreGroupedChannels] rejected (no current state)" }
            return
        }
        var cursor = state.nextCursor.value
        if (cursor == null) {
            logger.v { "[loadMoreGroupedChannels] rejected (no next cursor)" }
            return
        }
        if (channelsState.endOfChannels) {
            logger.v { "[loadMoreGroupedChannels] rejected (end of channels)" }
            return
        }
        if (channelsState.isLoadingMore) {
            logger.v { "[loadMoreGroupedChannels] rejected (already loading more)" }
            return
        }
        val config = state.groupedQueryConfig.value
        channelsState = channelsState.copy(isLoadingMore = true)
        var loadingError: Boolean
        do {
            val loadedCids = state.channels.value.orEmpty().map(Channel::cid).toSet()
            val result = chatClient.queryGroupedChannelsInternal(
                limit = config?.limit,
                groups = mapOf(
                    groupKey to io.getstream.chat.android.models.GroupedChannelsGroupQuery(
                        limit = config?.pageSize,
                        next = cursor,
                        filter = config?.filter,
                    ),
                ),
                watch = config?.watch ?: true,
                presence = config?.presence ?: false,
                sort = config?.sort,
            ).await()
            loadingError = !result.isSuccess
            if (result.isSuccess) {
                logger.v { "[loadMoreGroupedChannels] completed (listener applied)" }
            } else {
                logger.e { "[loadMoreGroupedChannels] failed: ${result.errorOrNull()}" }
            }
            val pageCids = result.getOrNull()?.groups?.get(groupKey)?.channels?.map(Channel::cid)
            val requestedCursor = cursor
            cursor = state.nextCursor.value
            // After a reconnect keeps the loaded pages, the next page can hold only loaded channels. The list does not
            // grow then, so it would not ask for more again. An unchanged cursor would request the same page again.
            val hasNewCursor = cursor != null && cursor != requestedCursor
        } while (hasNewCursor && !pageCids.isNullOrEmpty() && loadedCids.containsAll(pageCids))
        channelsState = channelsState.copy(isLoadingMore = false, loadingError = loadingError)
    }

    /**
     * Creates a list of [ItemState.ChannelItemState] that represents channel items we show in the list of channels.
     *
     * @param channels The channels to show.
     * @param channelMutes The list of channels muted for the current user.
     * @param userMutes The list of users muted by the current user.
     */
    @Suppress("DEPRECATION")
    private fun createChannelItems(
        channels: List<Channel>,
        channelMutes: List<ChannelMute>,
        userMutes: List<Mute>,
        typingEvents: Map<String, TypingEvent>,
        draftMessages: Map<String, DraftMessage>,
    ): List<ItemState.ChannelItemState> {
        val mutedChannelIds = channelMutes.map { channelMute -> channelMute.channel?.cid }.toSet()
        val mutedUserIds = userMutes.mapNotNullTo(mutableSetOf()) { it.target?.id }
        val currentUser = user.value
        return channels.map {
            ItemState.ChannelItemState(
                channel = it,
                isMuted = it.cid in mutedChannelIds,
                isUserMuted = it.isOneToOneMutedByUser(currentUser, mutedUserIds),
                typingUsers = typingEvents[it.cid]?.users ?: emptyList(),
                draftMessage = draftMessages[it.cid],
            )
        }
    }

    /** Checks if a 1:1 channel is muted via user mute (i.e. the other member is muted). */
    private fun Channel.isOneToOneMutedByUser(currentUser: User?, mutedUserIds: Set<String>): Boolean =
        if (mutedUserIds.isEmpty() || !isOneToOne(currentUser)) {
            false
        } else {
            members.any { it.user.id != currentUser?.id && it.user.id in mutedUserIds }
        }

    /**
     * Builds the default channel filter, which represents "messaging" channels that the current user is a part of.
     */
    private fun defaultChannelsFilter(): Flow<FilterObject> =
        chatClient.clientState.user.map(Filters::defaultChannelListFilter).filterNotNull()

    private fun channelSearchParams(
        searchQuery: String,
        listFilter: FilterObject?,
        listSort: QuerySorter<Channel>?,
    ) = ChannelListSearchOptions.ChannelSearchParams(
        query = searchQuery,
        currentUser = user.value,
        listFilter = listFilter,
        listSort = listSort,
    )

    private fun messageSearchParams(query: String) = ChannelListSearchOptions.MessageSearchParams(
        query = query,
        currentUser = user.value,
        listFilter = when (mode) {
            is QueryMode.Standard -> filterFlow.value ?: Filters.defaultChannelListFilter(user.value)
            // The filter of Predefined and Grouped modes is server-owned.
            is QueryMode.Predefined,
            is QueryMode.Grouped,
            -> null
        },
    )

    internal companion object {
        /**
         * Default value of number of channels to return when querying channels.
         */
        internal const val DEFAULT_CHANNEL_LIMIT = 30

        /**
         * Debounce time for search queries.
         */
        internal const val SEARCH_DEBOUNCE_MS = 300L

        /**
         * Minimum length of the search query to start searching for channels.
         */
        private const val MIN_CHANNEL_SEARCH_QUERY_LENGTH = 3
    }

    private data class SearchMessageState(
        val query: String = "",
        val canLoadMore: Boolean = true,
        val next: String? = null,
        val messages: List<Message> = emptyList(),
        val isLoading: Boolean = false,
        val isLoadingMore: Boolean = false,
    ) {

        fun stringify(): String {
            return "SearchMessageState(" +
                "query='$query', " +
                "messages.size=${messages.size}, " +
                "isLoading=$isLoading, " +
                "isLoadingMore=$isLoadingMore, " +
                "canLoadMore=$canLoadMore, " +
                "next=$next)"
        }
    }
}
