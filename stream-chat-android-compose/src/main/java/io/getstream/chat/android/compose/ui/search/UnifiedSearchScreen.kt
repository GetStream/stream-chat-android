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

import androidx.activity.compose.BackHandler
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.components.StreamHorizontalDivider
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchChannelItemParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchEmptyContentParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchErrorContentParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchInputParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchLoadingContentParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchMessageItemParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchNoResultsContentParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchQueryLimitNoticeParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchSectionErrorContentParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchSectionHeaderParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchSeeAllHeaderParams
import io.getstream.chat.android.compose.ui.theme.UnifiedSearchUserItemParams
import io.getstream.chat.android.compose.ui.util.StreamSnackbarHost
import io.getstream.chat.android.compose.ui.util.StreamSnackbarVariant
import io.getstream.chat.android.compose.ui.util.StreamSnackbarVisuals
import io.getstream.chat.android.compose.viewmodel.search.UnifiedSearchViewModel
import io.getstream.chat.android.compose.viewmodel.search.UnifiedSearchViewModelFactory
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchSection
import io.getstream.chat.android.ui.common.state.search.UnifiedSearchState
import io.getstream.result.Result
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The unified search screen: one search input that finds channels and messages, and people when the
 * [viewModelFactory] searches them. Each section shows its first results, and "See all" opens its full list, which
 * loads more results as it scrolls. A section that fails, for example after a timeout, can be requested again on its
 * own.
 *
 * A query is searched once typing pauses, and it can be up to 80 characters long: longer input is blocked.
 *
 * @param viewModelFactory The factory of the [UnifiedSearchViewModel].
 * @param modifier The modifier to be applied to the root layout of the screen. The screen applies no window
 * insets: in an edge-to-edge window, pass `Modifier.safeDrawingPadding()` to keep it clear of the system bars.
 * @param onBackPressed Called when the user leaves the screen with the back button.
 * @param onChannelClick Called when the user selects a channel, or the one-to-one conversation of a person.
 * @param onMessageClick Called when the user selects a message.
 * @param onUserClick Called when the user selects a person. When null, the one-to-one conversation with that person
 * is opened with [onChannelClick], or [onStartChatClick] is called when there is none yet. A snackbar shows while a
 * slow lookup runs, and another one with "Try again" when it fails, for example while offline. The current user can't
 * be selected.
 * @param onStartChatClick Called when the user selects a person with whom the current user has no one-to-one
 * conversation yet, and [onUserClick] is null. The app starts the conversation, for example by opening a screen that
 * creates it. The screen creates nothing. When null, selecting a person with a one-to-one conversation still opens it
 * with [onChannelClick], and selecting a person without one does nothing. Set it when people are searched.
 */
@Composable
public fun UnifiedSearchScreen(
    viewModelFactory: UnifiedSearchViewModelFactory = UnifiedSearchViewModelFactory(),
    modifier: Modifier = Modifier,
    onBackPressed: () -> Unit = {},
    onChannelClick: (Channel) -> Unit = {},
    onMessageClick: (Message) -> Unit = {},
    onUserClick: ((User) -> Unit)? = null,
    onStartChatClick: ((User) -> Unit)? = null,
) {
    val viewModel: UnifiedSearchViewModel = viewModel(factory = viewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentUser by viewModel.user.collectAsStateWithLifecycle()
    // The input keeps its own query, as the state of the view model reaches it a frame later and would drop keys.
    var query by rememberSaveable { mutableStateOf("") }
    var seeAllEntity by rememberSaveable { mutableStateOf<String?>(null) }
    // A new view model, for example after the process was restored, searches for the restored query.
    LaunchedEffect(viewModel) { viewModel.setQuery(query) }
    BackHandler(enabled = seeAllEntity != null) { seeAllEntity = null }

    val snackbarHostState = remember(::SnackbarHostState)
    val onUserSelected = onUserClick
        ?: rememberDirectChannelOpener(viewModel, onChannelClick, onStartChatClick, snackbarHostState)
    val actions = viewModel.actions(onUserSelected, onChannelClick, onMessageClick) { entity ->
        seeAllEntity = entity.value
    }
    val title = stringResource(R.string.stream_compose_search_input_hint)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ChatTheme.colors.backgroundCoreApp)
            .semantics { paneTitle = title },
    ) {
        val openEntity = seeAllEntity?.let(::SearchAllEntity)
        if (openEntity == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                UnifiedSearchBar(
                    query = query,
                    onQueryChange = { capped ->
                        query = capped
                        viewModel.setQuery(capped)
                    },
                    onBackPressed = onBackPressed,
                )
                UnifiedSearchContent(
                    state = state,
                    query = query,
                    sections = viewModel.sections,
                    previewItemCount = viewModel.previewItemCount,
                    currentUser = currentUser,
                    actions = actions,
                )
            }
        } else {
            UnifiedSearchSeeAll(
                entity = openEntity,
                state = state,
                currentUser = currentUser,
                actions = actions,
                onBackPressed = { seeAllEntity = null },
            )
            LoadMoreFailedSnackbar(openEntity, state, snackbarHostState, viewModel::loadMore)
        }
        StreamSnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun rememberDirectChannelOpener(
    viewModel: UnifiedSearchViewModel,
    onChannelClick: (Channel) -> Unit,
    onStartChatClick: ((User) -> Unit)?,
    snackbarHostState: SnackbarHostState,
): (User) -> Unit {
    val findDirectChannel = remember(viewModel) { viewModel::findDirectChannel }
    // The result of a lookup reports to this composition, so a lookup it leaves behind, as on rotation, is dropped.
    DisposableEffect(viewModel) { onDispose(viewModel::cancelDirectChannelLookup) }
    return rememberDirectChannelOpener(findDirectChannel, onChannelClick, onStartChatClick, snackbarHostState)
}

/**
 * The default action of a selected user: looks up the one-to-one conversation with the user with [findDirectChannel],
 * then opens it with [onChannelClick], or calls [onStartChatClick], when set, when there is none yet. A loading
 * snackbar shows while a lookup runs longer than a moment, unless another snackbar, such as the load more one, is
 * showing. When the lookup fails, an error snackbar replaces any snackbar, and its "Try again" action looks up again.
 *
 * @param findDirectChannel Starts the lookup and returns true, or returns false when a lookup is already running.
 */
@VisibleForTesting
@Composable
internal fun rememberDirectChannelOpener(
    findDirectChannel: (User, (Result<List<Channel>>) -> Unit) -> Boolean,
    onChannelClick: (Channel) -> Unit,
    onStartChatClick: ((User) -> Unit)?,
    snackbarHostState: SnackbarHostState,
): (User) -> Unit {
    val openingMessage = stringResource(R.string.stream_compose_unified_search_opening)
    val failedMessage = stringResource(R.string.stream_compose_unified_search_open_failed)
    val retryLabel = stringResource(R.string.stream_compose_unified_search_try_again)
    val snackbarScope = rememberCoroutineScope()
    val messages = listOf(openingMessage, failedMessage, retryLabel)
    return remember(findDirectChannel, onChannelClick, onStartChatClick, snackbarHostState, messages) {
        lateinit var open: (User) -> Unit
        open = { user ->
            // Cancelling the coroutine that shows the snackbar dismisses it.
            val opening = snackbarScope.launch {
                delay(OpeningSnackbarDelayMs)
                val current = snackbarHostState.currentSnackbarData
                // Only an earlier failure of a lookup is replaced: another snackbar, such as the load more one, stays.
                if (current != null && current.visuals.message != failedMessage) return@launch
                current?.dismiss()
                snackbarHostState.showSnackbar(
                    StreamSnackbarVisuals(
                        message = openingMessage,
                        duration = SnackbarDuration.Indefinite,
                        variant = StreamSnackbarVariant.Loading,
                    ),
                )
            }
            val isStarted = findDirectChannel(user) { result ->
                opening.cancel()
                openDirectChannel(result, user, onChannelClick, onStartChatClick) {
                    snackbarScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val action = snackbarHostState.showSnackbar(
                            StreamSnackbarVisuals(
                                message = failedMessage,
                                actionLabel = retryLabel,
                                duration = SnackbarDuration.Long,
                                variant = StreamSnackbarVariant.Error,
                            ),
                        )
                        if (action == SnackbarResult.ActionPerformed) open(user)
                    }
                }
            }
            if (!isStarted) opening.cancel()
        }
        open
    }
}

/**
 * Opens the one-to-one conversation with [user] that [result] found, calls [onStartChatClick] when it found none, or
 * calls [onLookupFailed] when the lookup failed. Does nothing when it found none and [onStartChatClick] is null.
 */
internal fun openDirectChannel(
    result: Result<List<Channel>>,
    user: User,
    onChannelClick: (Channel) -> Unit,
    onStartChatClick: ((User) -> Unit)?,
    onLookupFailed: () -> Unit,
) {
    when (result) {
        is Result.Success -> result.value.firstOrNull()?.let(onChannelClick) ?: onStartChatClick?.invoke(user)
        is Result.Failure -> onLookupFailed()
    }
}

/**
 * Tells with a snackbar that the next page of the section of [entity] in [state] failed to load. Its "Try again" action
 * calls [onRetryClick], for a list too short to scroll. Scrolling to the end of the list again also loads it. The
 * snackbar stays until the user tries again, the page loads, the user leaves the list, or a person lookup fails.
 */
@VisibleForTesting
@Composable
internal fun LoadMoreFailedSnackbar(
    entity: SearchAllEntity,
    state: UnifiedSearchState,
    snackbarHostState: SnackbarHostState,
    onRetryClick: (SearchAllEntity) -> Unit,
) {
    val isFailed = state.section(entity)?.isLoadMoreFailed == true
    val message = stringResource(R.string.stream_compose_unified_search_load_more_failed)
    val retryLabel = stringResource(R.string.stream_compose_unified_search_try_again)
    LaunchedEffect(entity, isFailed) {
        if (isFailed) {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                StreamSnackbarVisuals(
                    message = message,
                    actionLabel = retryLabel,
                    duration = SnackbarDuration.Indefinite,
                    variant = StreamSnackbarVariant.Error,
                ),
            )
            if (result == SnackbarResult.ActionPerformed) onRetryClick(entity)
        }
    }
}

@Composable
private fun UnifiedSearchSeeAll(
    entity: SearchAllEntity,
    state: UnifiedSearchState,
    currentUser: User?,
    actions: UnifiedSearchActions,
    onBackPressed: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        ChatTheme.componentFactory.UnifiedSearchSeeAllHeader(
            params = UnifiedSearchSeeAllHeaderParams(
                entity = entity,
                query = state.query,
                onBackPressed = onBackPressed,
            ),
        )
        UnifiedSearchSectionList(entity = entity, state = state, currentUser = currentUser, actions = actions)
    }
}

/**
 * The actions of the screen: the selections call the given callbacks, and the requests go to this view model.
 */
private fun UnifiedSearchViewModel.actions(
    onUserClick: (User) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onMessageClick: (Message) -> Unit,
    onSeeAllClick: (SearchAllEntity) -> Unit,
) = UnifiedSearchActions(
    onUserClick = onUserClick,
    onChannelClick = onChannelClick,
    onMessageClick = onMessageClick,
    onSeeAllClick = onSeeAllClick,
    onSectionRetryClick = ::retry,
    onLoadMore = ::loadMore,
    onRetryClick = ::retry,
)

/**
 * What the rows and sections of the search do when the user acts on them, one callback per action.
 */
@Suppress("LongParameterList")
internal class UnifiedSearchActions(
    val onUserClick: (User) -> Unit,
    val onChannelClick: (Channel) -> Unit,
    val onMessageClick: (Message) -> Unit,
    val onSeeAllClick: (SearchAllEntity) -> Unit,
    val onSectionRetryClick: (SearchAllEntity) -> Unit,
    val onLoadMore: (SearchAllEntity) -> Unit,
    val onRetryClick: () -> Unit,
)

/**
 * The content below the search bar for the [query] typed in it: a hint while it is empty, placeholder rows while the
 * results load, the results of [sections] in their order, each with its first [previewItemCount] results, or a notice
 * that the search failed or found nothing.
 */
@Suppress("LongParameterList") // The searched sections and their preview count come from the view model.
@Composable
internal fun UnifiedSearchContent(
    state: UnifiedSearchState,
    query: String,
    sections: List<SearchAllEntity>,
    previewItemCount: Int,
    currentUser: User?,
    actions: UnifiedSearchActions,
) {
    val contentModifier = Modifier.fillMaxSize()
    val trimmedQuery = query.trim()
    when {
        trimmedQuery.isEmpty() -> ChatTheme.componentFactory.UnifiedSearchEmptyContent(
            params = UnifiedSearchEmptyContentParams(modifier = contentModifier),
        )
        // The typed query is searched once typing pauses.
        state.isLoading || state.query != trimmedQuery -> ChatTheme.componentFactory.UnifiedSearchLoadingContent(
            params = UnifiedSearchLoadingContentParams(entities = sections, modifier = contentModifier),
        )
        state.isFailed -> ChatTheme.componentFactory.UnifiedSearchErrorContent(
            params = UnifiedSearchErrorContentParams(onRetryClick = actions.onRetryClick, modifier = contentModifier),
        )
        sections.none { state.section(it)?.isVisible == true } ->
            ChatTheme.componentFactory.UnifiedSearchNoResultsContent(
                params = UnifiedSearchNoResultsContentParams(query = state.query, modifier = contentModifier),
            )
        else -> LazyColumn(modifier = contentModifier.testTag("Stream_UnifiedSearchResults")) {
            sections.forEach { entity ->
                val section = state.section(entity)
                if (section != null && section.isVisible) {
                    previewSection(entity, section, previewItemCount, state.query, currentUser, actions)
                }
            }
        }
    }
}

/**
 * The header of a section and its first results, its placeholder rows while it is requested again, or its error.
 */
@Suppress("LongParameterList") // Each row needs the query, the current user and the actions.
private fun LazyListScope.previewSection(
    entity: SearchAllEntity,
    section: UnifiedSearchSection<*>,
    previewItemCount: Int,
    query: String,
    currentUser: User?,
    actions: UnifiedSearchActions,
) {
    val hasMore = section.items.size > previewItemCount || section.next != null
    item(key = "header-${entity.value}") {
        ChatTheme.componentFactory.UnifiedSearchSectionHeader(
            params = UnifiedSearchSectionHeaderParams(
                entity = entity,
                onSeeAllClick = { actions.onSeeAllClick(entity) }.takeIf { section.error == null && hasMore },
            ),
        )
    }
    when {
        section.isReloading -> item(key = "loading-${entity.value}") {
            Column { UnifiedSearchLoadingItems(entity = entity, count = LoadingItemCount) }
        }
        section.error != null -> item(key = "error-${entity.value}") {
            ChatTheme.componentFactory.UnifiedSearchSectionErrorContent(
                params = UnifiedSearchSectionErrorContentParams(
                    entity = entity,
                    onRetryClick = { actions.onSectionRetryClick(entity) }.takeIf { section.isRetryable },
                ),
            )
        }
        else -> resultItems(entity, section.items.take(previewItemCount), query, currentUser, actions)
    }
}

/**
 * The rows of [results] of the section of [entity], with a divider between channel and message rows.
 */
private fun LazyListScope.resultItems(
    entity: SearchAllEntity,
    results: List<Any?>,
    query: String,
    currentUser: User?,
    actions: UnifiedSearchActions,
) {
    items(results, key = { result -> "${entity.value}-${result.key}" }) { result ->
        when (result) {
            is User -> ChatTheme.componentFactory.UnifiedSearchUserItem(
                params = UnifiedSearchUserItemParams(
                    user = result,
                    // There is no conversation of the current user with themself to open.
                    onClick = actions.onUserClick.takeIf { result.id != currentUser?.id },
                    query = query,
                ),
            )
            is Channel -> {
                ChatTheme.componentFactory.UnifiedSearchChannelItem(
                    params = UnifiedSearchChannelItemParams(
                        channel = result,
                        currentUser = currentUser,
                        onClick = actions.onChannelClick,
                        query = query,
                    ),
                )
                StreamHorizontalDivider()
            }
            is Message -> {
                ChatTheme.componentFactory.UnifiedSearchMessageItem(
                    params = UnifiedSearchMessageItemParams(
                        message = result,
                        query = query,
                        currentUser = currentUser,
                        onClick = actions.onMessageClick,
                    ),
                )
                StreamHorizontalDivider()
            }
        }
    }
}

/**
 * The full list of the results of the section of [entity], which loads its next page when its end is reached.
 */
@Composable
internal fun UnifiedSearchSectionList(
    entity: SearchAllEntity,
    state: UnifiedSearchState,
    currentUser: User?,
    actions: UnifiedSearchActions,
) {
    val section = state.section(entity)
    // The section can be loading, requested again, empty or failed here, for example after a retry, or when the
    // search runs again after the process was restored.
    when {
        state.isFailed -> ChatTheme.componentFactory.UnifiedSearchErrorContent(
            params = UnifiedSearchErrorContentParams(
                onRetryClick = actions.onRetryClick,
                modifier = Modifier.fillMaxSize(),
            ),
        )
        section == null || section.isReloading ->
            Column(modifier = Modifier.testTag("Stream_UnifiedSearchSectionLoading")) {
                UnifiedSearchLoadingItems(entity = entity, count = LoadingItemCount)
            }
        !section.isVisible -> ChatTheme.componentFactory.UnifiedSearchNoResultsContent(
            params = UnifiedSearchNoResultsContentParams(query = state.query, modifier = Modifier.fillMaxSize()),
        )
        section.error != null -> ChatTheme.componentFactory.UnifiedSearchSectionErrorContent(
            params = UnifiedSearchSectionErrorContentParams(
                entity = entity,
                onRetryClick = { actions.onSectionRetryClick(entity) }.takeIf { section.isRetryable },
            ),
        )
        else -> UnifiedSearchSectionResults(entity, section, state.query, currentUser, actions)
    }
}

@Composable
private fun UnifiedSearchSectionResults(
    entity: SearchAllEntity,
    section: UnifiedSearchSection<*>,
    query: String,
    currentUser: User?,
    actions: UnifiedSearchActions,
) {
    LazyColumn(modifier = Modifier.fillMaxSize().testTag("Stream_UnifiedSearchSectionList")) {
        resultItems(entity, section.items, query, currentUser, actions)
        if (section.next != null) {
            item(key = "load-more") {
                // The end of the list is shown: load the next page. Each page has a new cursor, so this row asks
                // again while it stays shown, also after a page that only had results already loaded. After a
                // failure, it asks again once the user scrolls it back into view.
                LaunchedEffect(section.next) { actions.onLoadMore(entity) }
                val loadingMoreLabel = stringResource(R.string.stream_compose_unified_search_loading_more)
                Column(
                    modifier = Modifier
                        .testTag("Stream_UnifiedSearchLoadingMore")
                        .clearAndSetSemantics { contentDescription = loadingMoreLabel },
                ) {
                    UnifiedSearchLoadingItems(entity = entity, count = 1)
                }
            }
        }
    }
}

/**
 * The back button and the search input, with a warning below while the query is at the length limit. Input that
 * would make the query longer than the limit is cut, and [onQueryChange] gets the cut query. TalkBack reads the warning
 * when it shows.
 */
@Composable
internal fun UnifiedSearchBar(query: String, onQueryChange: (String) -> Unit, onBackPressed: () -> Unit) {
    var isQueryRejected by rememberSaveable { mutableStateOf(false) }
    Column {
        ChatTheme.componentFactory.UnifiedSearchInput(
            params = UnifiedSearchInputParams(
                query = query,
                onValueChange = { input ->
                    val capped = capQuery(input)
                    isQueryRejected = capped != input
                    onQueryChange(capped)
                },
                onBackPressed = onBackPressed,
            ),
        )
        // The live region stays in the layout, so TalkBack reads the warning when it shows inside it.
        Box(modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            if (isQueryRejected || query.codePointCount(0, query.length) >= MaxQueryLength) {
                ChatTheme.componentFactory.UnifiedSearchQueryLimitNotice(
                    params = UnifiedSearchQueryLimitNoticeParams(maxLength = MaxQueryLength),
                )
            }
        }
    }
}

/**
 * [query] cut to [MaxQueryLength] Unicode code points, as the server counts them. The cut never falls inside a code
 * point, so the text stays valid.
 */
internal fun capQuery(query: String): String =
    if (query.codePointCount(0, query.length) <= MaxQueryLength) {
        query
    } else {
        query.substring(0, query.offsetByCodePoints(0, MaxQueryLength))
    }

private fun UnifiedSearchState.section(entity: SearchAllEntity): UnifiedSearchSection<*>? = when (entity) {
    SearchAllEntity.USERS -> users
    SearchAllEntity.CHANNELS -> channels
    SearchAllEntity.MESSAGES -> messages
    else -> null
}

private val Any?.key: String
    get() = when (this) {
        is User -> id
        is Channel -> cid
        is Message -> id
        else -> toString()
    }

/** The length limit of a query, in Unicode code points. */
internal const val MaxQueryLength = 80

/** How long a person lookup runs before its loading snackbar shows, so a fast lookup shows none. */
internal const val OpeningSnackbarDelayMs = 500L
