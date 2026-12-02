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

package io.getstream.chat.android.compose.ui.messages.list

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.getstream.chat.android.compose.handlers.DefaultLoadMoreThreshold
import io.getstream.chat.android.compose.handlers.LoadMoreHandler
import io.getstream.chat.android.compose.handlers.shouldLoadMore
import io.getstream.chat.android.compose.ui.attachments.content.FullTranscriptSheetHost
import io.getstream.chat.android.compose.ui.components.LoadingIndicator
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.MessageListHelperContentParams
import io.getstream.chat.android.compose.ui.theme.MessageListItemModifierParams
import io.getstream.chat.android.compose.ui.theme.MessageListLoadingMoreItemContentParams
import io.getstream.chat.android.compose.ui.theme.ScrollToBottomButtonParams
import io.getstream.chat.android.compose.ui.theme.ScrollToFirstUnreadButtonParams
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.compose.util.isAppInForegroundAsState
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.ui.common.state.messages.list.HasMessageListItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessageFocused
import io.getstream.chat.android.ui.common.state.messages.list.MessageItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessageListItemState
import io.getstream.chat.android.ui.common.state.messages.list.MessageListState
import io.getstream.chat.android.ui.common.state.messages.list.MyOwn
import io.getstream.chat.android.ui.common.state.messages.list.NewMessageState
import io.getstream.chat.android.ui.common.state.messages.list.Other
import io.getstream.chat.android.ui.common.state.messages.list.Typing
import io.getstream.chat.android.ui.common.state.messages.list.UnreadSeparatorItemState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Builds a list of message items, based on the [itemContent] parameter and the state provided within
 * [messagesState]. Also handles the pagination events, by propagating the event to the call site.
 *
 * Finally, it handles the scrolling behavior, such as when a new message arrives, be it ours or from
 * someone else.
 *
 * @param messagesState Current state of messages, like messages to display, if we're loading more
 * and if we've reached the end of the list.
 * @param messagesLazyListState State of the lazy list that represents the list of messages. Useful for controlling the
 * scroll state and focused message offset.
 * @param verticalArrangement Vertical arrangement of the regular message list.
 * Default: [Arrangement.Bottom].
 * @param threadsVerticalArrangement Vertical arrangement of the thread message list.
 * Default: [Arrangement.Bottom].
 * @param onMessagesStartReached Handler for pagination, when the user reaches chronologically the start of messages.
 * @param onLastVisibleMessageChanged Handler that notifies us when the user scrolls and the last visible message
 * changes.
 * @param onScrolledToBottom Handler when the list reaches the bottom, and again whenever the newest message
 * changes while it stays there.
 * @param onMessagesEndReached Handler for pagination, when the user reaches chronologically the end of messages.
 * @param onScrollToBottom Handler when the user requests to scroll to the bottom of the messages list.
 * @param onScrollToFirstUnread Handler when the user taps the scroll-to-first-unread pill.
 * @param onDismissUnreadLabel Handler when the user dismisses the scroll-to-first-unread pill via
 * its close affordance.
 * @param modifier Modifier for styling.
 * @param contentPadding Padding values to be applied to the message list surrounding the content inside.
 * @param helperContent Composable that, by default, represents the helper content featuring scrolling behavior based
 * on the list state.
 * @param loadingMoreContent Composable that represents the loading more content, when we're loading the next page.
 * @param itemModifier Modifier for styling the message item container.
 * @param itemContent Composable that represents the item that displays each message.
 * @param headerContent The content shown at the top of the list of message items.
 * @param footerContent The content shown at the bottom of the list of message items.
 */
@Composable
@Suppress("LongParameterList", "LongMethod", "ComplexMethod")
internal fun Messages(
    messagesState: MessageListState,
    messagesLazyListState: MessagesLazyListState,
    verticalArrangement: Arrangement.Vertical = Arrangement.Bottom,
    threadsVerticalArrangement: Arrangement.Vertical = Arrangement.Bottom,
    onMessagesStartReached: () -> Unit,
    onLastVisibleMessageChanged: (Message) -> Unit,
    onScrolledToBottom: () -> Unit,
    onMessagesEndReached: (String) -> Unit,
    onScrollToBottom: (() -> Unit) -> Unit,
    onScrollToFirstUnread: () -> Unit = {},
    onDismissUnreadLabel: () -> Unit = {},
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(vertical = 16.dp),
    helperContent: @Composable BoxScope.() -> Unit = {
        with(ChatTheme.componentFactory) {
            MessageListHelperContent(
                params = MessageListHelperContentParams(
                    messageListState = messagesState,
                    messagesLazyListState = messagesLazyListState,
                    contentPadding = contentPadding,
                    onScrollToBottomClick = onScrollToBottom,
                    onScrollToFirstUnreadClick = onScrollToFirstUnread,
                    onDismissUnreadLabel = onDismissUnreadLabel,
                ),
            )
        }
    },
    loadingMoreContent: @Composable LazyItemScope.() -> Unit = {
        with(ChatTheme.componentFactory) {
            MessageListLoadingMoreItemContent(params = MessageListLoadingMoreItemContentParams())
        }
    },
    itemModifier: @Composable LazyItemScope.(index: Int, item: MessageListItemState) -> Modifier = { _, _ ->
        with(ChatTheme.componentFactory) {
            messageListItemModifier(params = MessageListItemModifierParams())
        }
    },
    itemContent: @Composable LazyItemScope.(MessageListItemState) -> Unit,
    headerContent: (@Composable () -> Unit)? = null,
    footerContent: (@Composable () -> Unit)? = null,
) {
    val lazyListState = messagesLazyListState.lazyListState
    val messages = messagesState.messageItems
    // Using rememberUpdatedState to ensure we have the latest value in the LoadMoreHandler effect below
    val endOfOldMessages by rememberUpdatedState(messagesState.endOfOldMessagesReached)
    val endOfNewMessages = messagesState.endOfNewMessagesReached
    val isLoadingMoreNewMessages = messagesState.isLoadingNewerMessages
    val isLoadingMoreOldMessages = messagesState.isLoadingOlderMessages

    val density = LocalDensity.current

    // Hosted outside the lazy items, so a transcript sheet survives its message scrolling out of the list.
    FullTranscriptSheetHost {
        Box(modifier = modifier) {
            LazyColumn(
                modifier = Modifier
                    .graphicsLayer { clip = false }
                    .testTag("Stream_Messages")
                    .fillMaxSize()
                    // Scope the screen-reader ordering of the lazy items to the list itself, so the
                    // explicit traversal indices below compete only with each other and not with
                    // overlaid helper content such as the scroll-to-bottom button.
                    .semantics { isTraversalGroup = true }
                    .onSizeChanged {
                        val bottomPadding = contentPadding.calculateBottomPadding()
                        val topPadding = contentPadding.calculateTopPadding()

                        val paddingPixels = with(density) {
                            bottomPadding.roundToPx() + topPadding.roundToPx()
                        }

                        val parentSize = IntSize(
                            width = it.width,
                            height = it.height + paddingPixels,
                        )
                        messagesLazyListState.updateParentSize(parentSize)
                    },
                state = lazyListState,
                horizontalAlignment = Alignment.Start,
                verticalArrangement = messagesState.getVerticalArrangement(
                    messagesVerticalArrangement = verticalArrangement,
                    threadsVerticalArrangement = threadsVerticalArrangement,
                ),
                reverseLayout = true,
                contentPadding = contentPadding,
            ) {
                // reverseLayout composes items bottom-up, which breaks the geometric ordering
                // heuristic screen readers rely on. Order every lazy item explicitly instead:
                // message items are read by descending index (index 0 is the newest message at the
                // visual bottom), and the fixed items around them follow their visual position.
                footerContent?.let { content ->
                    item {
                        Box(modifier = Modifier.itemTraversalOrder(FooterTraversalIndex)) {
                            content.invoke()
                        }
                    }
                }

                if (isLoadingMoreNewMessages && !endOfNewMessages) {
                    item {
                        Box(modifier = Modifier.itemTraversalOrder(LoadingNewerTraversalIndex)) {
                            loadingMoreContent()
                        }
                    }
                }

                itemsIndexed(
                    items = messages,
                    key = { _, item -> item.id },
                ) { index, item ->
                    val messageItemModifier =
                        if (item is MessageItemState && item.focusState == MessageFocused) {
                            Modifier.onSizeChanged {
                                messagesLazyListState.updateFocusedMessageSize(it)
                            }
                        } else {
                            Modifier
                        }

                    val itemModifier = itemModifier(index, item)
                    val finalItemModifier = messageItemModifier
                        .then(itemModifier)
                        .itemTraversalOrder(-index.toFloat())
                    Box(modifier = finalItemModifier) {
                        itemContent(item)
                    }
                }

                if (isLoadingMoreOldMessages && !endOfOldMessages) {
                    item {
                        Box(modifier = Modifier.itemTraversalOrder(-messages.size.toFloat())) {
                            loadingMoreContent()
                        }
                    }
                }

                headerContent?.let { content ->
                    item {
                        Box(modifier = Modifier.itemTraversalOrder(-messages.size.toFloat() - 1)) {
                            content.invoke()
                        }
                    }
                }
            }

            helperContent()
        }
    }

    // reverseLayout influences the scrolling behavior.
    // When reverseLayout is true, canScrollBackward is false when the list is scrolled to the bottom.
    val isScrolledToBottom by remember { derivedStateOf { !lazyListState.canScrollBackward } }
    // A list that stays at the bottom as new messages arrive never leaves it, so a new newest message counts too.
    val newestMessageId = remember(messages) { messages.firstOrNull { it is MessageItemState }?.id }
    LaunchedEffect(isScrolledToBottom, newestMessageId) {
        if (isScrolledToBottom) {
            onScrolledToBottom()
        }
    }

    // The loading item appears and disappears with every attempt, which re-triggers both handlers below. After a
    // failure, only a drag by the user or a change in the number of messages or the thread allows the next request.
    val loadingOlderMessagesError by rememberUpdatedState(messagesState.loadingOlderMessagesError)
    val currentOnMessagesStartReached by rememberUpdatedState(onMessagesStartReached)
    // Updated during composition, so the layout-driven handlers below already see the new count.
    val messageCount by rememberUpdatedState(remember(messages) { messages.count { it is MessageItemState } })
    // Includes the thread, because another thread can reuse this list with the same number of messages.
    val listContent by rememberUpdatedState(messagesState.parentMessageId to messageCount)
    var listContentAtLastRequest by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    var dragAllowsRetry by remember { mutableStateOf(false) }
    val requestOlderMessages = {
        val retryAllowed = dragAllowsRetry || listContent != listContentAtLastRequest
        if (!endOfOldMessages && (!loadingOlderMessagesError || retryAllowed)) {
            dragAllowsRetry = false
            listContentAtLastRequest = listContent
            currentOnMessagesStartReached()
        }
    }
    LaunchedEffect(lazyListState) {
        lazyListState.interactionSource.interactions
            .filterIsInstance<DragInteraction.Start>()
            .collect {
                dragAllowsRetry = true
                // At the top, on a list too short to scroll, or within the load threshold, the drag may change
                // nothing the handlers below observe.
                val layoutInfo = lazyListState.layoutInfo
                val withinLoadThreshold = shouldLoadMore(
                    totalItemsCount = layoutInfo.totalItemsCount,
                    lastVisibleItemIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1,
                    loadMoreThreshold = DefaultLoadMoreThreshold,
                )
                if (!lazyListState.canScrollForward || withinLoadThreshold) requestOlderMessages()
            }
    }

    LoadMoreHandler(lazyListState = lazyListState, loadMore = requestOlderMessages)

    // Handle edge case: list content doesn't fill the screen but there are older messages to load.
    // This can happen when the message list is cleared and replaced with only a few messages (after a re-watch).
    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.layoutInfo.totalItemsCount to lazyListState.canScrollForward }
            .distinctUntilChanged()
            .collect { (totalItems, canScrollForward) ->
                if (totalItems > 0 && !canScrollForward) {
                    requestOlderMessages()
                }
            }
    }

    // Loads more (newer) messages when the user scrolls to the bottom of the list.
    val isMessagesEndReached by remember(endOfNewMessages) {
        derivedStateOf {
            !endOfNewMessages &&
                lazyListState.firstVisibleItemIndex == 0 &&
                lazyListState.isScrollInProgress
        }
    }
    LaunchedEffect(isMessagesEndReached) {
        if (isMessagesEndReached) {
            val newestMessageItem = messages.firstOrNull { item -> item is MessageItemState } as? MessageItemState
            newestMessageItem?.message?.id?.let {
                onMessagesEndReached(it)
            }
        }
    }

    // Notifies the bottom-most item every time it changes, and the app is in the foreground.
    val isAppInForeground by isAppInForegroundAsState()
    LaunchedEffect(lazyListState, messages, isAppInForeground) {
        if (isAppInForeground) {
            snapshotFlow { messages.getOrNull(lazyListState.firstVisibleItemIndex) }
                .filterIsInstance<HasMessageListItemState>()
                .distinctUntilChanged()
                .collect { item -> onLastVisibleMessageChanged(item.message) }
        }
    }
}

// Screen-reader order for the fixed lazy items, relative to the message items at -index..0:
// the loading-newer indicator and the footer sit visually below the newest message (index 0).
private const val LoadingNewerTraversalIndex = 1f
private const val FooterTraversalIndex = 2f

/**
 * Positions a lazy item in the screen-reader reading order of the message list.
 * Grouping keeps the focus stops inside one item contiguous, so traversal never interleaves
 * the stops of two messages.
 */
private fun Modifier.itemTraversalOrder(index: Float): Modifier =
    // zIndex mirrors traversalIndex so the semantics tree order equals the reading order.
    // TalkBack needs that agreement to traverse this reversed list (see ACCESSIBILITY.md).
    zIndex(index)
        .semantics {
            isTraversalGroup = true
            traversalIndex = index
        }

/**
 * Returns a vertical arrangement for the message list based on the current state,
 * whether it is in thread mode or not, and the specified arrangements for messages and threads.
 */
private fun MessageListState.getVerticalArrangement(
    messagesVerticalArrangement: Arrangement.Vertical,
    threadsVerticalArrangement: Arrangement.Vertical,
): Arrangement.Vertical =
    if (parentMessageId != null) threadsVerticalArrangement else messagesVerticalArrangement

/**
 * Scrolls to the focused item at [focusedItemIndex], or returns right away when there is none
 * (index -1). A scroll that is still in progress is waited out first instead of skipping the
 * jump: the focused state is consumed either way, so a skipped jump would never be retried.
 */
internal suspend fun LazyListState.scrollToFocusedItem(focusedItemIndex: Int, offset: Int) {
    if (focusedItemIndex == -1) return
    snapshotFlow { isScrollInProgress }.first { inProgress -> !inProgress }
    animateScrollToItem(focusedItemIndex, offset)
}

/**
 * Represents the default scrolling behavior and UI for [Messages], based on the state of messages and the scroll state.
 *
 * @param messagesState The state of messages, current message list, thread, user and more.
 * @param messagesLazyListState The scrolling state of the list, used to manipulate and trigger scroll events.
 * @param contentPadding Padding values applied around the message list content.
 * @param scrollToBottom Handler when the user requests to scroll to the bottom of the messages list.
 * @param scrollToFirstUnread Handler when the user taps the scroll-to-first-unread pill.
 * @param dismissUnreadLabel Handler when the user dismisses the scroll-to-first-unread pill via
 * its close affordance.
 */
@Suppress("LongMethod")
@Composable
internal fun BoxScope.DefaultMessagesHelperContent(
    messagesState: MessageListState,
    messagesLazyListState: MessagesLazyListState,
    contentPadding: PaddingValues,
    scrollToBottom: (() -> Unit) -> Unit,
    scrollToFirstUnread: () -> Unit = {},
    dismissUnreadLabel: () -> Unit = {},
) {
    val lazyListState = messagesLazyListState.lazyListState

    val messages = messagesState.messageItems
    val newMessageState = messagesState.newMessageState
    val areNewestMessagesLoaded = messagesState.endOfNewMessagesReached
    val isMessageInThread = messagesState.parentMessageId != null

    val coroutineScope = rememberCoroutineScope()

    val firstVisibleItemIndex by remember(messages) { derivedStateOf { lazyListState.firstVisibleItemIndex } }

    val focusedItemIndex = remember(messages) {
        messages.indexOfFirst { item -> item is MessageItemState && item.focusState is MessageFocused }
    }

    val offset = messagesLazyListState.focusedMessageOffset

    LaunchedEffect(focusedItemIndex, offset) {
        lazyListState.scrollToFocusedItem(focusedItemIndex, offset)
    }

    // The last new message state handled below, kept across configuration changes so the same state isn't handled
    // twice.
    var lastScrollToBottomOnNewMessage by rememberSaveable(
        isMessageInThread,
        saver = MutableStateNewMessageStateSaver,
    ) {
        mutableStateOf(newMessageState)
    }

    var scrollToBottomRequests by remember { mutableIntStateOf(0) }
    val newestMessagesWereLoaded = remember { mutableStateOf(areNewestMessagesLoaded) }
    // Runs before the new items are laid out, so the scroll position is still the one the user left. After the
    // layout, the list keeps its first visible item in place and a burst of new items reads as a scroll away from
    // the bottom.
    SideEffect {
        val wereNewestMessagesLoaded = newestMessagesWereLoaded.value
        newestMessagesWereLoaded.value = areNewestMessagesLoaded
        if (newMessageState == lastScrollToBottomOnNewMessage) return@SideEffect
        lastScrollToBottomOnNewMessage = newMessageState

        val scroll = scrollOnNewMessage(
            newMessageState = newMessageState,
            focusedItemIndex = focusedItemIndex,
            areNewestMessagesLoaded = areNewestMessagesLoaded,
            wereNewestMessagesLoaded = wereNewestMessagesLoaded,
            isScrollInProgress = lazyListState.isScrollInProgress,
            isAtBottom = !lazyListState.canScrollBackward,
            firstVisibleItemIndex = lazyListState.firstVisibleItemIndex,
        )
        when (scroll) {
            NewMessageScroll.KeepAtBottom -> lazyListState.requestScrollToItem(0)
            NewMessageScroll.AnimateToBottom -> scrollToBottomRequests++
            NewMessageScroll.None -> Unit
        }
    }

    LaunchedEffect(scrollToBottomRequests) {
        if (scrollToBottomRequests > 0) {
            lazyListState.animateScrollToItem(0)
        }
    }

    val scrollToBottomButtonVisible = isScrollToBottomButtonVisible(
        isMessageInThread,
        firstVisibleItemIndex,
        areNewestMessagesLoaded,
    )

    val unreadLabel = messagesState.unreadLabel
    val unreadSeparatorId = remember(messages) {
        messages.firstOrNull { it is UnreadSeparatorItemState }?.id
    }
    val isUnreadSeparatorVisible by remember(unreadSeparatorId, lazyListState) {
        derivedStateOf {
            unreadSeparatorId != null &&
                lazyListState.layoutInfo.visibleItemsInfo.any { it.key == unreadSeparatorId }
        }
    }
    val scrollToFirstUnreadVisible = isScrollToFirstUnreadVisible(
        buttonVisibility = unreadLabel?.buttonVisibility == true,
        isUnreadSeparatorVisible = isUnreadSeparatorVisible,
    )

    with(ChatTheme.componentFactory) {
        ScrollToFirstUnreadButton(
            params = ScrollToFirstUnreadButtonParams(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(contentPadding)
                    .padding(top = StreamTokens.spacingMd),
                visible = scrollToFirstUnreadVisible,
                unreadCount = unreadLabel?.unreadCount ?: 0,
                onClick = scrollToFirstUnread,
                onDismiss = dismissUnreadLabel,
            ),
        )

        ScrollToBottomButton(
            params = ScrollToBottomButtonParams(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(contentPadding)
                    .then(
                        if (ChatTheme.config.composer.floatingStyleEnabled) {
                            Modifier.padding(horizontal = StreamTokens.spacingMd)
                        } else {
                            Modifier.padding(StreamTokens.spacingMd)
                        },
                    ),
                visible = scrollToBottomButtonVisible,
                count = messagesState.unreadCount,
                onClick = {
                    scrollToBottom {
                        coroutineScope.launch { lazyListState.scrollToItem(0) }
                    }
                },
            ),
        )
    }
}

/**
 * Saves and restores a [MutableState] of [NewMessageState] across recompositions and configuration changes.
 */
private val MutableStateNewMessageStateSaver = Saver<MutableState<NewMessageState?>, String>(
    save = { state -> with(NewMessageStateSaver) { save(state.value) } },
    restore = { saved -> mutableStateOf(NewMessageStateSaver.restore(saved)) },
)

/**
 * Saves and restores the [NewMessageState] across recompositions and configuration changes.
 */
private val NewMessageStateSaver = Saver<NewMessageState?, String>(
    save = { value ->
        when (value) {
            is MyOwn -> "my:${value.ts}"
            is Other -> "other:${value.ts}"
            is Typing -> "typing"
            null -> null
        }
    },
    restore = { saved ->
        when {
            saved.startsWith("my:") -> MyOwn(saved.removePrefix("my:").toLongOrNull())
            saved.startsWith("other:") -> Other(saved.removePrefix("other:").toLongOrNull())
            saved == "typing" -> Typing
            else -> null
        }
    },
)

/**
 * How the message list follows a new message.
 */
private enum class NewMessageScroll {
    /** The list stays at the bottom while the new items are laid out. */
    KeepAtBottom,

    /** The list animates to the bottom after the new items are laid out. */
    AnimateToBottom,

    /** The list keeps its position. */
    None,
}

/**
 * Decides how the list follows a new message, from the scroll position before the new items are laid out.
 *
 * The list doesn't move while an item is focused, while a scroll is in progress, or when the newest messages are not
 * loaded. Otherwise it follows the current user's own messages anywhere, and other users' messages only when it is
 * at or near the bottom and the newest messages were already loaded, so a newer page doesn't skip to its end.
 *
 * @param newMessageState The [NewMessageState] of the new message.
 * @param focusedItemIndex The index of the focused item, or -1 if none is focused.
 * @param areNewestMessagesLoaded Whether the newest messages are loaded.
 * @param wereNewestMessagesLoaded Whether the newest messages were loaded before this update.
 * @param isScrollInProgress Whether the list is scrolling.
 * @param isAtBottom Whether the list is scrolled to the bottom.
 * @param firstVisibleItemIndex The index of the first visible item.
 */
@Suppress("LongParameterList")
private fun scrollOnNewMessage(
    newMessageState: NewMessageState?,
    focusedItemIndex: Int,
    areNewestMessagesLoaded: Boolean,
    wereNewestMessagesLoaded: Boolean,
    isScrollInProgress: Boolean,
    isAtBottom: Boolean,
    firstVisibleItemIndex: Int,
): NewMessageScroll {
    val canFollow = newMessageState != null && focusedItemIndex == -1 && !isScrollInProgress && areNewestMessagesLoaded
    return when {
        !canFollow -> NewMessageScroll.None
        isAtBottom && wereNewestMessagesLoaded -> NewMessageScroll.KeepAtBottom
        newMessageState is MyOwn -> NewMessageScroll.AnimateToBottom
        wereNewestMessagesLoaded && firstVisibleItemIndex < NearBottomItemCount -> NewMessageScroll.AnimateToBottom
        else -> NewMessageScroll.None
    }
}

/**
 * Number of items the user can scroll away from the bottom and still have the list follow other users' messages.
 */
private const val NearBottomItemCount = 3

/**
 * Determines whether the scroll to the bottom button should be visible or not.
 *
 * @param isInThread If we are currently in a thread or not.
 * @param firstVisibleItemIndex The index of the first visible item in the messages list.
 * @param areNewestMessagesLoaded Whether the newest messages are loaded inside the list or not.
 *
 * @return Whether the scroll to bottom button should be visible or not.
 */
private fun isScrollToBottomButtonVisible(
    isInThread: Boolean,
    firstVisibleItemIndex: Int,
    areNewestMessagesLoaded: Boolean,
): Boolean {
    return if (isInThread) {
        isScrollToBottomButtonVisibleInThread(firstVisibleItemIndex)
    } else {
        isScrollToBottomButtonVisibleInMessageList(firstVisibleItemIndex, areNewestMessagesLoaded)
    }
}

/**
 * Determines whether the scroll to bottom button should be visible if thread is currently showing.
 *
 * @param firstVisibleItemIndex The index of the first visible item in the messages list.
 *
 * @return Whether the scroll to bottom button should be visible inside a thread.
 */
private fun isScrollToBottomButtonVisibleInThread(firstVisibleItemIndex: Int): Boolean {
    return shouldScrollToBottomButtonBeVisibleAtIndex(firstVisibleItemIndex)
}

/**
 * Determines whether the scroll to bottom button should be visible if messages list is currently showing.
 *
 * @param firstVisibleItemIndex The index of the first visible item in the messages list.
 * @param areNewestMessagesLoaded Whether the newest messages are currently loaded inside the messages list or not.
 *
 * @return Whether the scroll to bottom button should be visible inside messages list or not.
 */
private fun isScrollToBottomButtonVisibleInMessageList(
    firstVisibleItemIndex: Int,
    areNewestMessagesLoaded: Boolean,
): Boolean {
    return shouldScrollToBottomButtonBeVisibleAtIndex(firstVisibleItemIndex) || !areNewestMessagesLoaded
}

/**
 * Determines whether the scroll to bottom button should be visible given the first visible index.
 *
 * @param firstVisibleItemIndex The index of the first visible item in the messages list.
 *
 * @return Whether the scroll to bottom button should be visible given the first visible item index.
 */
private fun shouldScrollToBottomButtonBeVisibleAtIndex(firstVisibleItemIndex: Int): Boolean {
    return abs(firstVisibleItemIndex) >= 3
}

/**
 * Determines whether the scroll-to-first-unread pill should be visible.
 *
 * The pill shows when the controller has produced an unread label with [buttonVisibility] enabled
 * and the inline unread separator is not present in the visible viewport — either because the
 * boundary lies above the loaded window, or because it has not been loaded into the list yet.
 *
 * @param buttonVisibility Whether the controller currently allows the button to be shown.
 * @param isUnreadSeparatorVisible Whether the inline unread separator is currently within the
 * visible viewport.
 *
 * @return Whether the scroll-to-first-unread pill should be shown.
 */
private fun isScrollToFirstUnreadVisible(
    buttonVisibility: Boolean,
    isUnreadSeparatorVisible: Boolean,
): Boolean = buttonVisibility && !isUnreadSeparatorVisible

/**
 * The default loading more indicator.
 */
@Composable
internal fun DefaultMessagesLoadingMoreIndicator() {
    LoadingIndicator(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .padding(8.dp),
    )
}
