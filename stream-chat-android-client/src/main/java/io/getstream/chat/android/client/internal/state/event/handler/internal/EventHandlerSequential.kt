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

package io.getstream.chat.android.client.internal.state.event.handler.internal

import androidx.annotation.VisibleForTesting
import io.getstream.chat.android.client.ChatEventListener
import io.getstream.chat.android.client.api.MessageBufferConfig
import io.getstream.chat.android.client.api.MessageBufferOverflow
import io.getstream.chat.android.client.api.event.EventHandlingResult
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.events.AnswerCastedEvent
import io.getstream.chat.android.client.events.ChannelDeletedEvent
import io.getstream.chat.android.client.events.ChannelHiddenEvent
import io.getstream.chat.android.client.events.ChannelTruncatedEvent
import io.getstream.chat.android.client.events.ChannelUpdatedByUserEvent
import io.getstream.chat.android.client.events.ChannelUpdatedEvent
import io.getstream.chat.android.client.events.ChannelUserBannedEvent
import io.getstream.chat.android.client.events.ChannelUserUnbannedEvent
import io.getstream.chat.android.client.events.ChannelVisibleEvent
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.CidEvent
import io.getstream.chat.android.client.events.ConnectedEvent
import io.getstream.chat.android.client.events.DraftMessageDeletedEvent
import io.getstream.chat.android.client.events.DraftMessageUpdatedEvent
import io.getstream.chat.android.client.events.GlobalUserBannedEvent
import io.getstream.chat.android.client.events.GlobalUserUnbannedEvent
import io.getstream.chat.android.client.events.HasChannel
import io.getstream.chat.android.client.events.HasGroupedUnreadChannels
import io.getstream.chat.android.client.events.HasMessage
import io.getstream.chat.android.client.events.HasOwnUser
import io.getstream.chat.android.client.events.HasPoll
import io.getstream.chat.android.client.events.HasReminder
import io.getstream.chat.android.client.events.HasUnreadCounts
import io.getstream.chat.android.client.events.HasUnreadThreadCounts
import io.getstream.chat.android.client.events.MarkAllReadEvent
import io.getstream.chat.android.client.events.MemberAddedEvent
import io.getstream.chat.android.client.events.MemberRemovedEvent
import io.getstream.chat.android.client.events.MemberUpdatedEvent
import io.getstream.chat.android.client.events.MessageDeletedEvent
import io.getstream.chat.android.client.events.MessageMarkAddedEvent
import io.getstream.chat.android.client.events.MessageReadEvent
import io.getstream.chat.android.client.events.MessageUpdatedEvent
import io.getstream.chat.android.client.events.NewMessageEvent
import io.getstream.chat.android.client.events.NotificationAddedToChannelEvent
import io.getstream.chat.android.client.events.NotificationChannelDeletedEvent
import io.getstream.chat.android.client.events.NotificationChannelPartialUpdatedEvent
import io.getstream.chat.android.client.events.NotificationChannelTruncatedEvent
import io.getstream.chat.android.client.events.NotificationInviteAcceptedEvent
import io.getstream.chat.android.client.events.NotificationInviteRejectedEvent
import io.getstream.chat.android.client.events.NotificationInvitedEvent
import io.getstream.chat.android.client.events.NotificationMarkReadEvent
import io.getstream.chat.android.client.events.NotificationMarkUnreadEvent
import io.getstream.chat.android.client.events.NotificationMessageNewEvent
import io.getstream.chat.android.client.events.NotificationRemovedFromChannelEvent
import io.getstream.chat.android.client.events.NotificationSoftUnreadClearedEvent
import io.getstream.chat.android.client.events.NotificationThreadMessageNewEvent
import io.getstream.chat.android.client.events.PollClosedEvent
import io.getstream.chat.android.client.events.PollDeletedEvent
import io.getstream.chat.android.client.events.PollUpdatedEvent
import io.getstream.chat.android.client.events.ReactionDeletedEvent
import io.getstream.chat.android.client.events.ReactionNewEvent
import io.getstream.chat.android.client.events.ReactionUpdateEvent
import io.getstream.chat.android.client.events.ReminderCreatedEvent
import io.getstream.chat.android.client.events.ReminderDeletedEvent
import io.getstream.chat.android.client.events.ReminderUpdatedEvent
import io.getstream.chat.android.client.events.ThreadUpdatedEvent
import io.getstream.chat.android.client.events.UserEvent
import io.getstream.chat.android.client.events.UserMessagesDeletedEvent
import io.getstream.chat.android.client.events.UserPresenceChangedEvent
import io.getstream.chat.android.client.events.UserStartWatchingEvent
import io.getstream.chat.android.client.events.UserStopWatchingEvent
import io.getstream.chat.android.client.events.UserUpdatedEvent
import io.getstream.chat.android.client.events.VoteCastedEvent
import io.getstream.chat.android.client.events.VoteChangedEvent
import io.getstream.chat.android.client.events.VoteRemovedEvent
import io.getstream.chat.android.client.extensions.cidToTypeAndId
import io.getstream.chat.android.client.extensions.internal.addMark
import io.getstream.chat.android.client.extensions.internal.addMember
import io.getstream.chat.android.client.extensions.internal.addMembership
import io.getstream.chat.android.client.extensions.internal.applyThreadUpdatedEventChanges
import io.getstream.chat.android.client.extensions.internal.enrichIfNeeded
import io.getstream.chat.android.client.extensions.internal.markAsReadByUser
import io.getstream.chat.android.client.extensions.internal.markAsUnreadByUser
import io.getstream.chat.android.client.extensions.internal.mergeReactions
import io.getstream.chat.android.client.extensions.internal.processPoll
import io.getstream.chat.android.client.extensions.internal.removeMember
import io.getstream.chat.android.client.extensions.internal.removeMembership
import io.getstream.chat.android.client.extensions.internal.toMemberInfo
import io.getstream.chat.android.client.extensions.internal.toMessageReminderInfo
import io.getstream.chat.android.client.extensions.internal.truncatedBefore
import io.getstream.chat.android.client.extensions.internal.updateMember
import io.getstream.chat.android.client.extensions.internal.updateMemberBanned
import io.getstream.chat.android.client.extensions.internal.updateMembership
import io.getstream.chat.android.client.extensions.internal.updateMembershipBanned
import io.getstream.chat.android.client.extensions.internal.updateParentOrReply
import io.getstream.chat.android.client.extensions.internal.updateReads
import io.getstream.chat.android.client.extensions.internal.withMarksFrom
import io.getstream.chat.android.client.extensions.internal.withReadsAfterTruncationAt
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserState
import io.getstream.chat.android.client.internal.state.event.handler.grouped.internal.GroupedUnreadChannelsUpdater
import io.getstream.chat.android.client.internal.state.event.handler.internal.batch.BatchEvent
import io.getstream.chat.android.client.internal.state.event.handler.internal.batch.SocketEventCollector
import io.getstream.chat.android.client.internal.state.event.handler.internal.utils.isConnectionEvent
import io.getstream.chat.android.client.internal.state.event.handler.internal.utils.realType
import io.getstream.chat.android.client.internal.state.event.handler.internal.utils.toChannelUserRead
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelLogic
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.ChannelToWatch
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.ChannelsWatcher
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.QueryChannelsLogic
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.internal.TypingStore
import io.getstream.chat.android.client.internal.state.utils.internal.mergePartialUpdate
import io.getstream.chat.android.client.internal.state.utils.internal.unhidesChannel
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.persistance.repository.write
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.utils.channel.calculateNewLastMessageAt
import io.getstream.chat.android.client.utils.channel.isUnreadableChannelStub
import io.getstream.chat.android.client.utils.internal.ChannelId
import io.getstream.chat.android.client.utils.mergePartially
import io.getstream.chat.android.client.utils.observable.Disposable
import io.getstream.chat.android.client.utils.observable.PublicCallbackHold
import io.getstream.chat.android.core.internal.lazy.parameterizedLazy
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageReminder
import io.getstream.chat.android.models.Thread
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserId
import io.getstream.chat.android.models.mergeChannelFromEvent
import io.getstream.log.StreamLog
import io.getstream.log.taggedLogger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "Chat:EventHandlerSeq"
private const val TAG_SOCKET = "Chat:SocketEvent"

/**
 * Processes events sequentially. That means a new event will not be processed
 * until the previous event processing is not completed.
 */
@Suppress("LongParameterList", "TooManyFunctions", "LargeClass")
internal class EventHandlerSequential(
    private val currentUserId: UserId,
    private val subscribeForEvents: (ChatEventListener<ChatEvent>) -> Disposable,
    private val holdSubscribeCallbacks: ((ChatEvent) -> Boolean) -> PublicCallbackHold = { NO_HOLD },
    private val logicRegistry: LogicRegistry,
    private val channelsWatcher: ChannelsWatcher,
    private val stateRegistry: StateRegistry,
    private val clientState: ClientState,
    private val mutableGlobalState: MutableGlobalState,
    private val repos: RepositoryFacade,
    private val sideEffect: suspend () -> Unit,
    private val syncedEvents: Flow<List<ChatEvent>>,
    private val bufferConfig: MessageBufferConfig,
    private val isLocalUnreadCountEnabled: Boolean,
    scope: CoroutineScope,
    private val typingStore: TypingStore,
    private val groupedUnreadChannelsUpdater: GroupedUnreadChannelsUpdater = GroupedUnreadChannelsUpdater(
        stateRegistry = stateRegistry,
        currentUserId = currentUserId,
    ),
) : EventHandler {

    private val logger by taggedLogger(TAG)
    private val scope = scope + SupervisorJob() + CoroutineExceptionHandler { context, throwable ->
        logger.e(throwable) { "[uncaughtCoroutineException] throwable: $throwable, context: $context" }
    }

    private val mutex = Mutex()
    private val socketEvents = MutableSharedFlow<ChatEvent>(extraBufferCapacity = Int.MAX_VALUE)

    /**
     * Secondary flow used only when [bufferConfig] opts specific channel types into a bounded buffer.
     * Allocated lazily so the default configuration pays no cost for it.
     */
    private val bufferedNewMessageEvents: MutableSharedFlow<ChatEvent> by lazy {
        MutableSharedFlow(
            extraBufferCapacity = bufferConfig.capacity,
            onBufferOverflow = when (bufferConfig.overflow) {
                MessageBufferOverflow.DROP_OLDEST -> BufferOverflow.DROP_OLDEST
                MessageBufferOverflow.DROP_LATEST -> BufferOverflow.DROP_LATEST
            },
        )
    }
    private val socketEventCollector = SocketEventCollector(scope) { batchEvent ->
        handleBatchEvent(batchEvent)
    }

    private var eventsDisposable: Disposable = EMPTY_DISPOSABLE

    @Volatile
    private var callbackHold: PublicCallbackHold = NO_HOLD

    /**
     * Default listener — emits every event into the unbuffered [socketEvents] flow without
     * inspecting [bufferConfig]. Used whenever no channel types are opted in for buffering.
     */
    private val defaultSocketEventListener: ChatEventListener<ChatEvent> = ChatEventListener { event ->
        logEmitOutcome(event, socketEvents.tryEmit(event))
    }

    /**
     * Listener used only when [bufferConfig] opts specific channel types into a bounded buffer.
     * Routes matching [NewMessageEvent]s to [bufferedNewMessageEvents] and everything else to
     * [socketEvents].
     */
    private val bufferedSocketEventListener: ChatEventListener<ChatEvent> = ChatEventListener { event ->
        val target = if (event is NewMessageEvent && event.channelType in bufferConfig.channelTypes) {
            bufferedNewMessageEvents
        } else {
            socketEvents
        }
        logEmitOutcome(event, target.tryEmit(event))
    }

    private fun logEmitOutcome(event: ChatEvent, emitted: Boolean) {
        if (emitted) {
            val cCount = collectedCount.get()
            val eCount = emittedCount.incrementAndGet()
            val ratio = eCount.toDouble() / cCount.toDouble()
            StreamLog.v(TAG_SOCKET) {
                "[onSocketEventReceived] event.type: ${event.realType}; $eCount => $cCount ($ratio)"
            }
        } else {
            StreamLog.e(TAG_SOCKET) { "[onSocketEventReceived] failed to emit socket event: $event" }
        }
    }

    init {
        logger.d { "<init> no args" }
    }

    private val emittedCount = AtomicInteger()
    private val collectedCount = AtomicInteger()

    /**
     * Start listening to chat events.
     */
    override fun startListening() {
        val isDisposed = eventsDisposable.isDisposed
        logger.i { "[startListening] isDisposed: $isDisposed, currentUserId: $currentUserId" }
        if (isDisposed) {
            val initJob = scope.launch {
                repos.cacheChannelConfigs()
                logger.v { "[startListening] initialization completed" }
            }
            scope.launch {
                syncedEvents.collect {
                    logger.i { "[onSyncEventsReceived] events.size: ${it.size}" }
                    handleBatchEvent(
                        BatchEvent(sortedEvents = it, isFromHistorySync = true),
                    )
                }
            }
            val collectSocketEvent: suspend (ChatEvent) -> Unit = { event ->
                collectedCount.incrementAndGet()
                initJob.join()
                // Connection events are not held: a sync changes nothing they carry, and one that waited would also
                // hold the connected event behind it, which has the unread counts of the current user.
                if (!event.isConnectionEvent()) sideEffect()
                socketEventCollector.collect(event)
            }
            // Undispatched, so the flows have their collector before the first event: they keep no event without one.
            scope.launch(start = CoroutineStart.UNDISPATCHED) { socketEvents.collect(collectSocketEvent) }
            val isBufferingEnabled = bufferConfig.channelTypes.isNotEmpty()
            if (isBufferingEnabled) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    bufferedNewMessageEvents.collect(collectSocketEvent)
                }
            }
            val activeListener = if (isBufferingEnabled) {
                bufferedSocketEventListener
            } else {
                defaultSocketEventListener
            }
            eventsDisposable = subscribeForEvents(activeListener)
            // Opened last: an event parked before this handler is subscribed would never be released by a batch.
            callbackHold = holdSubscribeCallbacks(::isBatched)
        }
    }

    /**
     * Whether the event goes through a batch. The others are handled as they arrive, and a buffered message can be
     * dropped before it is handled.
     */
    private fun isBatched(event: ChatEvent): Boolean =
        !event.isConnectionEvent() && !(event is NewMessageEvent && event.channelType in bufferConfig.channelTypes)

    /**
     * Stop listening for events.
     */
    override fun stopListening() {
        logger.i { "[stopListening] no args" }
        eventsDisposable.dispose()
        scope.coroutineContext.job.cancelChildren()
        // Nobody is known to be typing once the events stop.
        typingStore.clear()
        // The events that were not handled are not handled later, so their callbacks are released now.
        callbackHold.close()
    }

    private fun handleUserMessagesDeletedEvent(event: UserMessagesDeletedEvent) {
        if (event.cid != null) {
            // if cid is present, the event applies to that channel only
            val (channelType, channelId) = event.cid.cidToTypeAndId()
            if (logicRegistry.isActiveChannel(channelType = channelType, channelId = channelId)) {
                val channelLogic: ChannelLogic = logicRegistry.channel(
                    channelType = channelType,
                    channelId = channelId,
                )
                channelLogic.handleEvent(event)
            }
        } else {
            // global - apply to all active channels where the user is present
            logicRegistry.getActiveChannelsLogic().forEach { channelLogic: ChannelLogic ->
                channelLogic.handleEvent(event)
            }
        }
    }

    /** Updates the channel lists with the events. The lists with no channel to watch do not wait for the others. */
    private suspend fun updateQueryChannels(batchEvent: BatchEvent) {
        val updates = logicRegistry.getActiveQueryChannelsLogic().associateWith { logic ->
            scope.async {
                applyEventResults(batchEvent, logic).also { if (it.isEmpty()) refreshQueryChannels(batchEvent, logic) }
            }
        }
        // A list that fails, for example in a custom event handler, must not keep the others from showing the changes.
        // The batch still fails after that, so its changes are not stored.
        updates.values.joinAll()
        val channelsToWatch = updates.filterValues { !it.isCancelled }.mapValues { (_, update) -> update.await() }
        watchAndAddChannels(batchEvent, channelsToWatch.filterValues { it.isNotEmpty() })
        updates.values.awaitAll()
    }

    /** Watches the channels of all the lists at once, so a channel that several lists need is requested once. */
    private suspend fun watchAndAddChannels(
        batchEvent: BatchEvent,
        channelsToWatch: Map<QueryChannelsLogic, Map<String, ChannelToWatch>>,
    ) {
        val cids = channelsToWatch.values.flatMapTo(linkedSetOf()) { it.keys }
        if (cids.isEmpty()) return
        val cidsToRequestAlone = channelsToWatch.values.flatMapTo(mutableSetOf()) { channels ->
            channels.filterValues(ChannelToWatch::mayBeUnreadable).keys
        }
        val loadedCids = cids.filterTo(mutableSetOf(), ::isChannelLoaded)
        val watchResults = channelsWatcher.watch(cids, cidsToRequestAlone)
        // Cancelling a call fails it instead of throwing, and a stopped handler must not list its channels.
        currentCoroutineContext().ensureActive()
        channelsToWatch.map { (logic, channels) ->
            scope.async {
                logic.addWatchedChannels(channels, watchResults, loadedCids)
                refreshQueryChannels(batchEvent, logic)
            }
        }.awaitAll()
    }

    private fun isChannelLoaded(cid: String): Boolean =
        ChannelId.fromCid(cid)?.let(stateRegistry::activeChannel)?.channelData?.value?.createdAt != null

    /**
     * Applies what the events of [batchEvent] change in the list, except for the channels it has to watch first.
     *
     * @return The channels to watch, by cid.
     */
    private suspend fun applyEventResults(
        batchEvent: BatchEvent,
        queryChannelsLogic: QueryChannelsLogic,
    ): Map<String, ChannelToWatch> {
        val channelsToWatch = linkedMapOf<String, ChannelToWatch>()
        val results = queryChannelsLogic.parseChatEventResults(batchEvent.sortedEvents)
        batchEvent.sortedEvents.zip(results).forEach { (event, result) ->
            when (result) {
                is EventHandlingResult.Add -> {
                    // Channel events have already updated the state of active channels before this method runs, and
                    // refreshQueryChannels reconciles the query map with it.
                    queryChannelsLogic.addChannelFromEvent(result.channel)
                }
                is EventHandlingResult.WatchAndAdd ->
                    channelsToWatch[result.cid] = event.channelToWatch(result.cid, channelsToWatch[result.cid])
                is EventHandlingResult.Remove -> {
                    channelsToWatch -= result.cid
                    queryChannelsLogic.removeChannel(result.cid)
                }
                is EventHandlingResult.Skip -> Unit
            }
            // A user who left can still have access, for example to a public channel, so the watch is kept.
            event.cidLeftByCurrentUser()?.let { cid ->
                channelsToWatch[cid]?.let { channelsToWatch[cid] = it.copy(mayBeUnreadable = true) }
            }
        }
        return channelsToWatch
    }

    private fun ChatEvent.cidLeftByCurrentUser(): String? = when (this) {
        is NotificationRemovedFromChannelEvent -> cid.takeIf { member.getUserId() == currentUserId }
        is MemberRemovedEvent -> cid.takeIf { member.getUserId() == currentUserId }
        else -> null
    }

    /** The channel with [cid] to watch for this event, given the one to watch for an [earlier] event, if any. */
    private fun ChatEvent.channelToWatch(cid: String, earlier: ChannelToWatch?): ChannelToWatch {
        val channel = (this as? HasChannel)?.channel?.takeIf { it.cid == cid }
        val isUnreadable = channel?.isUnreadableChannelStub() == true
        // The channel of a partial update lacks data a list shows.
        val isComplete = !isUnreadable && this !is NotificationChannelPartialUpdatedEvent
        // The channels of events carry no membership.
        val addedMember = (this as? NotificationAddedToChannelEvent)?.member
        val member = (listOfNotNull(addedMember) + channel?.members.orEmpty()).find { it.getUserId() == currentUserId }
        return ChannelToWatch(
            eventChannel = channel?.takeIf { isComplete }
                ?.copy(membership = member ?: earlier?.eventChannel?.membership)
                ?: earlier?.eventChannel,
            // Only being added again gives access back to a user who left.
            mayBeUnreadable = isUnreadable ||
                (addedMember == null && earlier?.mayBeUnreadable == true),
        )
    }

    private suspend fun refreshQueryChannels(batchEvent: BatchEvent, queryChannelsLogic: QueryChannelsLogic) {
        logger.v { "[refreshQueryChannels] batchId: ${batchEvent.id}, batchEvent.size: ${batchEvent.size}" }
        val hasMarkAllReadEvent = batchEvent.sortedEvents.lastOrNull { it is MarkAllReadEvent } != null
        if (hasMarkAllReadEvent) {
            queryChannelsLogic.refreshAllChannelsState()
            queryChannelsLogic.handleMarkAllRead()
        }

        val cids = batchEvent.sortedEvents
            .filterIsInstance<CidEvent>()
            // skip events that are typically not impacting the query channels overview
            .filterNot { it is UserStartWatchingEvent || it is UserStopWatchingEvent }
            .map { it.cid }
            .distinct()
        if (cids.isNotEmpty()) {
            queryChannelsLogic.refreshChannelsState(cids)
        }

        val presenceUsers = batchEvent.sortedEvents.lastPresenceOfEachUser().map(UserPresenceChangedEvent::user)
        if (presenceUsers.isNotEmpty()) {
            queryChannelsLogic.refreshMembersStateForUsers(presenceUsers)
        }

        logger.v { "[refreshQueryChannels] completed batchId: ${batchEvent.id}" }
    }

    /**
     * For testing purpose only. Simulates socket event handling.
     */
    @VisibleForTesting
    override suspend fun handleEvents(vararg events: ChatEvent) {
        val batchEvent = BatchEvent(sortedEvents = events.toList(), isFromHistorySync = false)
        handleBatchEvent(batchEvent)
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun handleBatchEvent(event: BatchEvent) = mutex.withLock {
        try {
            logger.d {
                "[handleBatchEvent] >>> id: ${event.id}, fromSocket: ${event.isFromSocketConnection}" +
                    ", size: ${event.size}, event.types: '${event.sortedEvents.joinToString { it.realType }}'"
            }
            // First: who is typing depends on nothing the rest of the batch reads or writes.
            typingStore.handle(event.sortedEvents, currentUserId)
            // The batch works out the current user's values from the stored ones, so nothing else may change them
            // until it has stored its own.
            mutableGlobalState.inCurrentUserStateOrder { updateStateAndStorage(event) }
            updateQueryThreadsState(event)
            updateThreadState(event)
            logger.v { "[handleBatchEvent] <<< id: ${event.id}" }
        } catch (e: Throwable) {
            logger.e(e) { "[handleBatchEvent] failed(${event.id}): ${e.message}" }
        } finally {
            // Also after a failure: the callbacks were called without the state before.
            callbackHold.release(event.sortedEvents)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun updateStateAndStorage(event: BatchEvent) {
        val stored = mutableGlobalState.currentUserState
        // Before the channels change: the unread counts are worked out from the channels as they are now.
        val currentUserStateChange = updateGlobalState(event)
        // Shown before the write: the channels of the batch read the current user's mutes and blocked users.
        mutableGlobalState.showCurrentUserState(currentUserStateChange(stored))
        try {
            updateChannelsState(event)
            // The write is not cancelled once it starts, so a stopped handler must not start it.
            currentCoroutineContext().ensureActive()
            // One write, so a failure or a crash in the middle leaves the database as it was before the batch.
            repos.write {
                repos.updateCurrentUserState(currentUserStateChange)
                updateOfflineStorage(event)
            }
        } catch (e: Throwable) {
            mutableGlobalState.showCurrentUserState(stored)
            throw e
        }
    }

    /**
     * Applies [batchEvent] to the live locations, in the order of its events. A history sync changes and removes the
     * stored ones, as it is how a location stopped while offline arrives, and adds none: its events can be older than
     * a removal already made.
     */
    private fun updateLiveLocations(batchEvent: BatchEvent) {
        batchEvent.sortedEvents.forEach { event ->
            when (event) {
                is NewMessageEvent, is MessageUpdatedEvent -> (event as HasMessage).message.sharedLocation?.let(
                    if (batchEvent.isFromHistorySync) {
                        mutableGlobalState::replaceLiveLocation
                    } else {
                        mutableGlobalState::addLiveLocation
                    },
                )
                is MessageDeletedEvent -> mutableGlobalState.removeLiveLocations(listOf(event.message.id))
                is UserMessagesDeletedEvent -> mutableGlobalState.removeLiveLocations { location ->
                    location.userId == event.user.id && (event.cid == null || location.cid == event.cid)
                }
                is ChannelTruncatedEvent -> removeLiveLocationsBefore(event.cid, event.truncatedBefore)
                is NotificationChannelTruncatedEvent -> removeLiveLocationsBefore(event.cid, event.truncatedBefore)
                is ChannelDeletedEvent -> removeLiveLocationsBefore(event.cid, event.createdAt)
                is NotificationChannelDeletedEvent -> removeLiveLocationsBefore(event.cid, event.createdAt)
                // The history is cleared for this user only: their own share is still live for the other members.
                is ChannelHiddenEvent -> if (event.clearHistory) {
                    removeLiveLocationsBefore(event.cid, event.createdAt) { it.userId != currentUserId }
                }
                else -> Unit
            }
        }
    }

    /** Removes the live locations of [cid] shared before [date], as the messages sent before it are removed. */
    private fun removeLiveLocationsBefore(cid: String, date: Date, isRemovable: (Location) -> Boolean = { true }) {
        mutableGlobalState.removeLiveLocations { location ->
            location.cid == cid && location.createdAt?.before(date) == true && isRemovable(location)
        }
    }

    /**
     * Applies the drafts and live locations of [batchEvent] to the global state.
     *
     * @return What the batch changes in what is kept for the current user, to apply to the stored values.
     */
    @SuppressWarnings("LongMethod", "NestedBlockDepth")
    private suspend fun updateGlobalState(batchEvent: BatchEvent): (CurrentUserState) -> CurrentUserState {
        logger.v { "[updateGlobalState] batchId: ${batchEvent.id}, batchEvent.size: ${batchEvent.size}" }

        // Null while no event of the batch sets the value.
        var ownUser: User? = null
        var totalUnreadCount: Int? = null
        var channelUnreadCount: Int? = null
        var groupedUnreadChannels: Map<String, Int>? = null
        var unreadThreadsCount: Int? = null
        var blockedUserIds: List<String>? = null
        val groupedCounts = { groupedUnreadChannels ?: mutableGlobalState.currentUserState.groupedUnreadChannels }

        val sortedEvents = batchEvent.takeUnless { it.isFromHistorySync }?.sortedEvents.orEmpty()

        // Read at once: a batch can carry new messages of many channels.
        val storedCapabilities = sortedEvents
            .mapNotNullTo(mutableSetOf()) { event -> event.cidOfCapabilityCheck() }
            .takeUnless { it.isEmpty() }
            ?.let { cids -> repos.selectChannelsWithoutMessages(cids.toList()) }
            .orEmpty()
            .associate { it.cid to it.ownCapabilities }
        val hasMarkReadCapability = parameterizedLazy<String, Boolean> { cid ->
            checkCapability(cid, storedCapabilities[cid], ChannelCapabilities.MARK_READ)
        }
        // Thread read state does not depend on channel membership, so thread counts don't need mark-read
        val hasReadEventsCapability = parameterizedLazy<String, Boolean> { cid ->
            checkCapability(cid, storedCapabilities[cid], ChannelCapabilities.READ_EVENTS)
        }

        val modifyValuesFromEvent: suspend (HasUnreadCounts) -> Unit = {
            when (it) {
                is MarkAllReadEvent -> it
                is NewMessageEvent -> it.takeIf { hasMarkReadCapability(it.cid) }
                is NotificationAddedToChannelEvent -> it.takeUnless { it.unreadChannels == 0 }
                is NotificationChannelDeletedEvent -> it.takeUnless {
                    it.unreadChannels == 0 && hasMarkReadCapability(it.cid)
                }
                is NotificationChannelTruncatedEvent -> it.takeIf { hasMarkReadCapability(it.cid) }
                is NotificationMarkReadEvent -> it
                is NotificationMarkUnreadEvent -> it
                is NotificationSoftUnreadClearedEvent -> it
                is NotificationMessageNewEvent -> it.takeUnless { it.unreadChannels == 0 }
            }?.let { event: HasUnreadCounts ->
                totalUnreadCount = event.totalUnreadCount
                channelUnreadCount = event.unreadChannels
            }
        }

        val modifyValuesFromUser = { user: User ->
            user.takeUnless { it.id != currentUserId }
                ?.let {
                    ownUser = it
                    totalUnreadCount = it.totalUnreadCount
                    channelUnreadCount = it.unreadChannels
                    unreadThreadsCount = it.unreadThreads
                    blockedUserIds = it.blockedUserIds
                }
        }

        val modifyUnreadThreadsCount: suspend (HasUnreadThreadCounts) -> Unit = {
            when (it) {
                is NotificationThreadMessageNewEvent -> it.takeIf { hasReadEventsCapability(it.cid) }
                is NotificationMarkReadEvent -> it
                is NotificationMarkUnreadEvent -> it
                is NotificationSoftUnreadClearedEvent -> it
            }?.let {
                unreadThreadsCount = it.unreadThreads ?: unreadThreadsCount
            }
        }

        sortedEvents.forEach { event: ChatEvent ->
            (event as? HasUnreadCounts)?.let { modifyValuesFromEvent(it) }
            (event as? HasGroupedUnreadChannels)?.let { e ->
                groupedUnreadChannels = groupedUnreadChannelsUpdater
                    .calculateUpdatedCounts(groupedCounts(), batchEvent.id, e)
            }
            (event as? NotificationRemovedFromChannelEvent)
                ?.takeIf { it.member.getUserId() == currentUserId }
                ?.let { groupedUnreadChannelsUpdater.notifyChannelRemoved(batchEvent.id, it.cid) }
            (event as? ChannelDeletedEvent)
                ?.let { groupedUnreadChannelsUpdater.notifyChannelRemoved(batchEvent.id, it.cid) }
            (event as? ChannelUpdatedEvent)?.let { e ->
                groupedUnreadChannels = groupedUnreadChannelsUpdater
                    .calculateUpdatedCounts(groupedCounts(), batchEvent.id, e)
            }
            (event as? ChannelUpdatedByUserEvent)?.let { e ->
                groupedUnreadChannels = groupedUnreadChannelsUpdater
                    .calculateUpdatedCounts(groupedCounts(), batchEvent.id, e)
            }
            (event as? NotificationChannelPartialUpdatedEvent)?.let { e ->
                groupedUnreadChannels = groupedUnreadChannelsUpdater
                    .calculateUpdatedCounts(groupedCounts(), batchEvent.id, e) { repos.selectChannel(e.cid) }
            }
            (event as? HasOwnUser)?.let { modifyValuesFromUser(it.me) }
            (event as? HasUnreadThreadCounts)?.let { modifyUnreadThreadsCount(it) }
        }
        updateLiveLocations(batchEvent)

        logger.v { "[updateGlobalState] completed batchId: ${batchEvent.id}" }
        return { stored ->
            val user = ownUser
            stored.copy(
                totalUnreadCount = totalUnreadCount ?: stored.totalUnreadCount,
                unreadChannels = channelUnreadCount ?: stored.unreadChannels,
                unreadThreads = unreadThreadsCount ?: stored.unreadThreads,
                groupedUnreadChannels = groupedUnreadChannels ?: stored.groupedUnreadChannels,
                mutes = user?.mutes ?: stored.mutes,
                channelMutes = user?.channelMutes ?: stored.channelMutes,
                blockedUserIds = blockedUserIds ?: stored.blockedUserIds,
                banned = user?.isBanned ?: stored.banned,
                pushPreference = if (user != null) user.pushPreference else stored.pushPreference,
            )
        }
    }

    @Suppress("LongMethod")
    private suspend fun updateChannelsState(batchEvent: BatchEvent) {
        val first = batchEvent.sortedEvents.firstOrNull()
        val last = batchEvent.sortedEvents.lastOrNull()
        val firstDate = first?.createdAt
        val lastDate = last?.createdAt
        val firstLessLast = firstDate?.let { lastDate?.let { firstDate < lastDate } }
        logger.v {
            "[updateChannelsState] batchId: ${batchEvent.id}, batchEvent.size: ${batchEvent.size}" +
                ", first(${first?.seq}) < last(${last?.seq}): $firstLessLast"
        }
        val sortedEvents: List<ChatEvent> = batchEvent.sortedEvents

        // step 3 - forward the events to the active channels
        val deletedChannels = mutableListOf<Pair<String, String>>()
        sortedEvents.filterIsInstance<CidEvent>()
            .groupBy { it.cid }
            .forEach { (cid, events) ->
                val (channelType, channelId) = cid.cidToTypeAndId()
                if (logicRegistry.isActiveChannel(channelType = channelType, channelId = channelId)) {
                    val channelLogic: ChannelLogic = logicRegistry.channel(
                        channelType = channelType,
                        channelId = channelId,
                    )
                    channelLogic.handleEvents(events)
                }
                if (events.any { it is ChannelDeletedEvent || it is NotificationChannelDeletedEvent }) {
                    deletedChannels += channelType to channelId
                }
            }

        // Discard deleted channels only after their events are handled, otherwise the deletion never
        // reaches the channel state and ChannelData.deletedAt stays null. Both registries are evicted
        // back to back to keep the window where they disagree as short as possible.
        deletedChannels.forEach { (channelType, channelId) ->
            logicRegistry.removeChannel(channelType, channelId)
            typingStore.removeChannel("$channelType:$channelId")
        }
        stateRegistry.handleBatchEvent(batchEvent)

        // mark all read applies to all channels
        sortedEvents.filterIsInstance<MarkAllReadEvent>().lastOrNull()?.let { markAllRead ->
            logicRegistry.getActiveChannelsLogic().forEach { channelLogic: ChannelLogic ->
                channelLogic.handleEvent(markAllRead)
            }
        }

        // A presence change applies to the active channels with that member. An update of a user applies to all of
        // them: the author of a message is not always a member.
        val userChanges = sortedEvents.lastChangeOfEachUser()
        if (userChanges.isNotEmpty()) {
            val updatedUserIds = sortedEvents.filterIsInstance<UserUpdatedEvent>().mapTo(HashSet()) { it.user.id }
            stateRegistry.getActiveChannelStates().forEach { (id, state) ->
                val memberIds = state.members.value.mapTo(HashSet()) { it.user.id }
                userChanges
                    .filterKeys { userId -> userId in updatedUserIds || userId in memberIds }
                    .forEach { (_, event) -> logicRegistry.channel(id).handleEvent(event) }
            }
        }

        // Handle `user.messages.deleted` event
        sortedEvents.filterIsInstance<UserMessagesDeletedEvent>().let { events ->
            events.forEach { event ->
                handleUserMessagesDeletedEvent(event)
            }
        }

        // only afterwards forward to the queryRepo since it borrows some data from the channel
        // queryRepo mainly monitors for the notification added to channel event
        updateQueryChannels(batchEvent)
        logger.v { "[updateChannelsState] completed batchId: ${batchEvent.id}" }
    }

    private fun updateQueryThreadsState(batchEvent: BatchEvent) {
        logger.v { "[updateQueryThreadsState] batchEvent.size: ${batchEvent.size}" }
        logicRegistry.getActiveQueryThreadsLogic().forEach { it.handleEvents(batchEvent.sortedEvents) }
    }

    private fun updateThreadState(batchEvent: BatchEvent) {
        logger.v { "[updateThreadState] batchEvent.size: ${batchEvent.size}" }
        val sortedEvents: List<ChatEvent> = batchEvent.sortedEvents
        sortedEvents.filterIsInstance<HasMessage>()
            .groupBy { it.message.parentId ?: it.message.id }
            .filterKeys(logicRegistry::isActiveThread)
            .forEach { (messageId, events) ->
                logicRegistry.thread(messageId).handleMessageEvents(events)
            }
        sortedEvents.filterIsInstance<MessageMarkAddedEvent>()
            .groupBy { it.parentId ?: it.mark.messageId }
            .filterKeys(logicRegistry::isActiveThread)
            .forEach { (messageId, events) ->
                logicRegistry.thread(messageId).handleMarkEvents(currentUserId, events)
            }
        sortedEvents.filterIsInstance<HasReminder>()
            .groupBy { it.reminder.messageId }
            .filterKeys(logicRegistry::isActiveThread)
            .forEach { (messageId, events) ->
                logicRegistry.thread(messageId).handleReminderEvents(events)
            }
        sortedEvents.filterIsInstance<HasPoll>()
            .groupBy { it.messageId }
            .filterKeys { it != null && logicRegistry.isActiveThread(it) }
            .forEach { (messageId, events) ->
                messageId?.let {
                    logicRegistry.thread(it).handlePollEvents(currentUserId, events)
                }
            }

        // A membership change carries no message id, so it cannot be grouped like the events above: every active
        // thread is asked to refresh the author's replies, which the channel state refresh does not reach.
        sortedEvents.filterIsInstance<MemberUpdatedEvent>().forEach { event ->
            val memberInfo = event.member.toMemberInfo()
            logicRegistry.getActiveThreadsLogic().forEach { thread ->
                thread.updateMessagesMemberInfo(event.cid, event.member.getUserId(), memberInfo)
            }
        }

        logger.v { "[updateThreadState] completed batchId: ${batchEvent.id}" }
    }

    @Suppress("LongMethod", "LoopWithTooManyJumpStatements")
    private suspend fun updateOfflineStorage(batchEvent: BatchEvent) {
        logger.v { "[updateOfflineStorage] batchId: ${batchEvent.id}, batchEvent.size: ${batchEvent.size} " }
        val events = batchEvent.sortedEvents.map { it.enrichIfNeeded() }
        val batchBuilder = EventBatchUpdate.Builder(batchEvent.id)
        val cidEvents = events.filterIsInstance<CidEvent>()
        val pollEvents = events.filterIsInstance<HasPoll>()
        batchBuilder.addToFetchChannels(
            cidEvents
                .filterNot { it is ChannelDeletedEvent || it is NotificationChannelDeletedEvent }
                .map { it.cid },
        )

        batchBuilder.addToRemoveChannels(
            cidEvents
                .filter { it is ChannelDeletedEvent || it is NotificationChannelDeletedEvent }
                .map { it.cid },
        )
        pollEvents.forEach { batchBuilder.addPollToFetch(it.poll.id) }

        val users: List<User> = events.filterIsInstance<UserEvent>().map { it.user } +
            events.filterIsInstance<HasOwnUser>().map { it.me }

        batchBuilder.addUsers(users)

        // step 1. see which data we need to retrieve from offline storage

        val messageIds = events.extractMessageIds()
        batchBuilder.addToFetchMessages(messageIds)

        // actually fetch the data
        val batch = batchBuilder.build(mutableGlobalState, repos, currentUserId, isLocalUnreadCountEnabled)

        // The current user as written by this batch, so later events merge into it rather than into older state
        var ownUser: User? = null

        // step 2. second pass through the events, make a list of what we need to update
        for (event in events) {
            when (event) {
                // keep the data in Room updated based on the various events..
                // note that many of these events should also update user information
                is NewMessageEvent -> {
                    val enrichedMessage = event.message.enrichWithOwnReactions(batch, currentUserId, event.user)
                    batch.addMessageData(event.createdAt, event.cid, enrichedMessage, isNewMessage = true)
                    // first check channel in batch, if not found, check in db
                    //  if we ignore batch, we may override existing channel in batch with the one from db
                    val channel = batch.getCurrentChannel(event.cid) ?: repos.selectChannel(event.cid)
                    if (channel == null) {
                        logger.w { "[updateOfflineStorage] #new_message; (now channel found for ${event.cid})" }
                        continue
                    }
                    val newLastMessageAt = calculateNewLastMessageAt(
                        message = enrichedMessage,
                        currentLastMessageAt = channel.lastMessageAt,
                        skipLastMsgUpdateForSystemMsgs = channel.config.skipLastMsgUpdateForSystemMsgs,
                    )
                    val updatedChannel = channel.copy(
                        hidden = channel.hiddenAfter(enrichedMessage),
                        messages = channel.messages + listOf(enrichedMessage),
                        messageCount = event.channelMessageCount ?: channel.messageCount,
                        lastMessageAt = newLastMessageAt,
                    )
                    batch.addChannel(updatedChannel)
                    // Update thread data in DB if the new message is added to a thread
                    batch.addThreadIfExists(enrichedMessage)
                }
                is MessageDeletedEvent -> {
                    val enrichedMessage = event.message.enrichWithOwnReactions(batch, currentUserId, event.user)
                    batch.addMessageData(
                        event.createdAt,
                        event.cid,
                        enrichedMessage,
                        isNewMessage = false,
                    )
                    // Update thread data in DB if deleted message is related to a thread
                    batch.addThreadIfExists(enrichedMessage)
                    (batch.getCurrentChannel(event.cid) ?: repos.selectChannel(event.cid))
                        ?.let {
                            batch.addChannel(
                                it.copy(messageCount = event.channelMessageCount ?: it.messageCount),
                            )
                        }
                }
                is MessageUpdatedEvent -> {
                    val enrichedMessage = event.message
                        .enrichWithOwnReactions(batch, currentUserId, event.user)
                        .enrichWithOwnPoll(batch)
                        .withMarksFrom(batch.getCurrentMessage(event.message.id))
                    batch.addMessageData(
                        event.createdAt,
                        event.cid,
                        enrichedMessage,
                        isNewMessage = false,
                    )
                    // Update thread data in DB if updated message is related to a thread
                    batch.addThreadIfExists(enrichedMessage)
                }
                is NotificationMessageNewEvent -> {
                    batch.addMessageData(event.createdAt, event.cid, event.message, isNewMessage = true)
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeSharedEventChannel(event.channel) ?: event.channel
                    batch.addChannel(channel.copy(hidden = channel.hiddenAfter(event.message)))
                }
                is NotificationAddedToChannelEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeChannelFromEvent(event.channel) ?: event.channel
                    batch.addChannel(
                        channel.addMembership(currentUserId, event.member),
                    )
                }
                is NotificationInvitedEvent -> {
                    batch.addUser(event.user)
                    batch.addUser(event.member.user)
                }
                is NotificationInviteAcceptedEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeChannelFromEvent(event.channel) ?: event.channel
                    batch.addUser(event.user)
                    batch.addUser(event.member.user)
                    batch.addChannel(channel)
                }
                is NotificationInviteRejectedEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeChannelFromEvent(event.channel) ?: event.channel
                    batch.addUser(event.user)
                    batch.addUser(event.member.user)
                    batch.addChannel(channel)
                }
                is ChannelHiddenEvent -> {
                    batch.getCurrentChannel(event.cid)?.let {
                        val updatedChannel = it.copy(
                            hidden = true,
                            hiddenMessagesBefore = event.createdAt.takeIf { event.clearHistory },
                        )
                        batch.addChannel(updatedChannel)
                    }
                }
                is ChannelVisibleEvent -> {
                    batch.getCurrentChannel(event.cid)?.let {
                        batch.addChannel(it.copy(hidden = false))
                    }
                }
                is ReactionNewEvent -> {
                    val enrichedMessage = event.message.enrichWithOwnReactions(batch, currentUserId, event.user)
                        .withMarksFrom(batch.getCurrentMessage(event.message.id))
                    batch.addMessage(enrichedMessage)
                    batch.addThreadIfExists(enrichedMessage)
                    if (event.user.id == currentUserId) batch.clearSoftUnread(event.cid)
                }
                is ReactionDeletedEvent -> {
                    val enrichedMessage = event.message.enrichWithOwnReactions(batch, currentUserId, event.user)
                        .withMarksFrom(batch.getCurrentMessage(event.message.id))
                    batch.addMessage(enrichedMessage)
                    batch.addThreadIfExists(enrichedMessage)
                }
                is ReactionUpdateEvent -> {
                    val enrichedMessage = event.message.enrichWithOwnReactions(batch, currentUserId, event.user)
                        .withMarksFrom(batch.getCurrentMessage(event.message.id))
                    batch.addMessage(enrichedMessage)
                    batch.addThreadIfExists(enrichedMessage)
                    if (event.user.id == currentUserId) batch.clearSoftUnread(event.cid)
                }
                is ChannelUserBannedEvent -> {
                    batch.getCurrentChannel(event.cid)?.let { channel ->
                        batch.addChannel(
                            channel.updateMemberBanned(event.user.id, banned = true, event.shadow)
                                .updateMembershipBanned(event.user.id, banned = true),
                        )
                    }
                }
                is ChannelUserUnbannedEvent -> {
                    batch.getCurrentChannel(event.cid)?.let { channel ->
                        batch.addChannel(
                            channel.updateMemberBanned(event.user.id, banned = false, false)
                                .updateMembershipBanned(event.user.id, banned = false),
                        )
                    }
                }
                is MemberAddedEvent -> {
                    batch.getCurrentChannel(event.cid)?.let { channel ->
                        val enrichedChannel = channel
                            .addMember(event.member)
                            .addMembership(currentUserId, event.member)
                            .withMemberCount(event.channelMemberCount)
                        batch.addChannel(enrichedChannel)
                    }
                }
                is MemberUpdatedEvent -> {
                    batch.getCurrentChannel(event.cid)?.let { channel ->
                        batch.addChannel(
                            channel.updateMember(event.member)
                                .updateMembership(event.member),
                        )
                    }
                }
                is MemberRemovedEvent -> {
                    if (event.user.id == currentUserId) {
                        logger.i { "[updateOfflineStorage] skip MemberRemovedEvent for currentUser" }
                        continue
                    }
                    batch.getCurrentChannel(event.cid)?.let { channel ->
                        batch.addChannel(
                            channel.removeMember(event.user.id)
                                .removeMembership(currentUserId)
                                .withMemberCount(event.channelMemberCount),
                        )
                    }
                }
                is NotificationRemovedFromChannelEvent -> {
                    batch.getCurrentChannel(event.cid)?.let { channel ->
                        batch.addChannel(
                            channel.removeMembership(currentUserId).copy(
                                memberCount = event.channel.memberCount,
                                members = event.channel.members,
                                watcherCount = event.channel.watcherCount,
                                watchers = event.channel.watchers,
                            ),
                        )
                    }
                }
                is ChannelUpdatedEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeSharedEventChannel(event.channel) ?: event.channel
                    batch.addChannel(channel)
                }
                is ChannelUpdatedByUserEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeSharedEventChannel(event.channel) ?: event.channel
                    batch.addChannel(channel)
                }
                is NotificationChannelPartialUpdatedEvent -> {
                    // The event's channel is incomplete, so it is never stored on its own.
                    batch.getCurrentChannel(event.cid)
                        ?.mergePartialUpdate(event.channel)
                        ?.let(batch::addChannel)
                }
                is ChannelDeletedEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeChannelFromEvent(event.channel) ?: event.channel
                    batch.addChannel(channel)
                }
                is ChannelTruncatedEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeSharedEventChannel(event.channel) ?: event.channel
                    batch.addChannel(channel.withReadsAfterTruncationAt(event.truncatedBefore))
                }
                is NotificationChannelDeletedEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeChannelFromEvent(event.channel) ?: event.channel
                    batch.addChannel(channel)
                }
                is NotificationChannelTruncatedEvent -> {
                    val channel = batch.getCurrentChannel(event.cid)
                        ?.mergeSharedEventChannel(event.channel) ?: event.channel
                    batch.addChannel(channel.withReadsAfterTruncationAt(event.truncatedBefore))
                }

                // get the channel, update reads, write the channel
                is MessageReadEvent -> {
                    batch.getCurrentChannel(event.cid)
                        ?.updateReads(event.toChannelUserRead(), currentUserId)
                        ?.let(batch::addChannel)
                    // Update corresponding thread if event was received for marking a thread as read
                    event.thread?.let { threadInfo ->
                        threadFromPendingUpdateOrRepo(batch, threadInfo.parentMessageId)
                            ?.markAsReadByUser(threadInfo, event.user, event.createdAt)
                            ?.let(batch::addThread)
                    }
                }

                is NotificationMarkReadEvent -> {
                    batch.getCurrentChannel(event.cid)
                        ?.updateReads(event.toChannelUserRead(), currentUserId)
                        ?.let(batch::addChannel)
                }
                is NotificationMarkUnreadEvent -> {
                    batch.getCurrentChannel(event.cid)
                        ?.updateReads(event.toChannelUserRead(), currentUserId)
                        ?.let(batch::addChannel)
                    // Update corresponding thread if event was received for marking a thread as unread
                    event.threadId?.let { threadId ->
                        threadFromPendingUpdateOrRepo(batch, threadId)
                            ?.markAsUnreadByUser(event.user, event.createdAt)
                            ?.let(batch::addThread)
                    }
                }
                is NotificationSoftUnreadClearedEvent -> batch.clearSoftUnread(event.cid)
                is ThreadUpdatedEvent -> {
                    // Update thread in offline storage when it is partially updated (title or custom data)
                    threadFromPendingUpdateOrRepo(batch, event.thread.parentMessageId)
                        ?.applyThreadUpdatedEventChanges(event.thread)
                        ?.let(batch::addThread)
                }
                is GlobalUserBannedEvent -> {
                    batch.addUser(event.user.copy(banned = true))
                }
                is GlobalUserUnbannedEvent -> {
                    batch.addUser(event.user.copy(banned = false))
                }
                is PollClosedEvent -> batch.addPoll(event.processPoll(batch::getPoll))
                is PollUpdatedEvent -> batch.addPoll(event.processPoll(batch::getPoll))
                is VoteCastedEvent -> batch.addPoll(event.processPoll(currentUserId, batch::getPoll))
                is VoteChangedEvent -> batch.addPoll(event.processPoll(currentUserId, batch::getPoll))
                is VoteRemovedEvent -> batch.addPoll(event.processPoll(batch::getPoll))
                is AnswerCastedEvent -> batch.addPoll(event.processPoll(batch::getPoll))
                is PollDeletedEvent -> batch.deletePoll(event.poll)
                is MessageMarkAddedEvent -> batch.addMark(event.mark)
                is ReminderCreatedEvent -> batch.upsertReminder(event.messageId, event.reminder)
                is ReminderUpdatedEvent -> batch.upsertReminder(event.messageId, event.reminder)
                is ReminderDeletedEvent -> batch.deleteReminder(event.messageId)
                else -> Unit
            }

            // finally, handle user updates for the current user
            when (event) {
                is ConnectedEvent -> if (batchEvent.isFromSocketConnection) {
                    repos.insertCurrentUser(event.me)
                    ownUser = event.me
                }
                is HasOwnUser -> {
                    repos.insertCurrentUser(user = event.me)
                    ownUser = event.me
                }
                is UserUpdatedEvent -> if (event.user.id == currentUserId) {
                    // The event's user has no own-user fields, such as mutes, so merge it into the current user
                    val currentUser = ownUser ?: clientState.user.value?.takeIf { it.id == currentUserId }
                    val updatedUser = currentUser?.mergePartially(event.user) ?: event.user
                    repos.insertCurrentUser(user = updatedUser)
                    ownUser = updatedUser
                }
                else -> Unit
            }
        }

        // execute the batch
        batch.execute()

        persistLocallyTrackedReads(events)

        // handle delete and truncate events
        for (event in events) {
            when (event) {
                is NotificationChannelTruncatedEvent -> {
                    repos.deleteChannelMessagesBefore(event.cid, event.truncatedBefore)
                }
                is ChannelTruncatedEvent -> {
                    repos.deleteChannelMessagesBefore(event.cid, event.truncatedBefore)
                }
                is ChannelDeletedEvent -> {
                    repos.deleteChannelMessagesBefore(event.cid, event.createdAt)
                    repos.setChannelDeletedAt(event.cid, event.createdAt)
                }
                is ChannelHiddenEvent -> {
                    if (event.clearHistory) {
                        repos.deleteChannelMessagesBefore(event.cid, event.createdAt)
                    }
                }
                is MessageDeletedEvent -> {
                    if (event.hardDelete) {
                        repos.deleteChannelMessage(event.message)
                    } else {
                        repos.markMessageAsDeleted(event.message)
                    }
                }
                is PollDeletedEvent -> {
                    repos.deletePoll(event.poll.id)
                }
                is DraftMessageUpdatedEvent -> {
                    repos.insertDraftMessage(event.draftMessage)
                }
                is DraftMessageDeletedEvent -> {
                    // The event carries an empty message id, so the draft is identified by its channel/thread.
                    repos.deleteDraftMessage(event.draftMessage.cid, event.draftMessage.parentId)
                }
                is UserMessagesDeletedEvent -> {
                    deleteMessagesFromUser(event.cid, event.user.id, event.hardDelete, event.createdAt)
                }
                is MemberUpdatedEvent -> {
                    // The backend does not emit message.updated for membership changes, so the snapshot denormalized
                    // onto the stored messages would otherwise stay stale until they are fetched again.
                    repos.updateChannelUserMessagesMember(
                        cid = event.cid,
                        userId = event.member.getUserId(),
                        member = event.member.toMemberInfo(),
                    )
                }
                else -> Unit // Ignore other events
            }
        }

        logger.v { "[updateOfflineStorage] completed batchId: ${batchEvent.id}" }
    }

    /**
     * This stored channel with the channel of an event applied. The event's channel is shared by all members, so it
     * carries no `hidden` value of the current user, and the stored one is kept.
     */
    private fun Channel.mergeSharedEventChannel(eventChannel: Channel): Channel =
        mergeChannelFromEvent(eventChannel).copy(hidden = eventChannel.hidden ?: hidden)

    /** The hidden state of this channel after the new [message]. */
    private fun Channel.hiddenAfter(message: Message): Boolean? =
        if (message.unhidesChannel(blocked, mutableGlobalState.blockedUserIds.value)) false else hidden

    private fun List<ChatEvent>.extractMessageIds() = mapNotNull { event ->
        (event as? HasMessage)?.message?.id
    }

    /** The last presence change of each user: a batch can carry several users, and several changes of one. */
    private fun List<ChatEvent>.lastPresenceOfEachUser(): Collection<UserPresenceChangedEvent> =
        filterIsInstance<UserPresenceChangedEvent>().associateBy { it.user.id }.values

    /** The last presence change or update of each user, by user id. */
    private fun List<ChatEvent>.lastChangeOfEachUser(): Map<String, ChatEvent> =
        filter { it is UserPresenceChangedEvent || it is UserUpdatedEvent }.associateBy { (it as UserEvent).user.id }

    /**
     * Checks if the channel has the [capability], deciding whether an event updates the unread counts.
     * It uses the [storedCapabilities] of the channel in offline storage, if found.
     * Otherwise (not stored in the DB, or there is no offline support), it checks the local state,
     * without creating one: a channel with no state has no capability.
     *
     * @param cid CID of the channel.
     * @param storedCapabilities The capabilities of the channel in offline storage, or null if it is not stored.
     * @param capability The capability to check.
     *
     * @return True if the channel has the capability.
     */
    private fun checkCapability(cid: String, storedCapabilities: Set<String>?, capability: String): Boolean {
        return if (storedCapabilities != null) {
            storedCapabilities.contains(capability)
        } else {
            // Check local state if channel is not found in offline storage, without creating one: channel lists would
            // copy an empty state as a channel with no members.
            ChannelId.fromCid(cid)
                ?.let(stateRegistry::activeChannel)
                ?.channelData?.value?.ownCapabilities
                ?.contains(capability) == true
        }
    }

    /** The cid of the channel whose capabilities can decide how the event changes the unread counts. */
    private fun ChatEvent.cidOfCapabilityCheck(): String? =
        (this as? CidEvent)?.takeIf { it is HasUnreadCounts || it is HasUnreadThreadCounts }?.cid

    /**
     * Persists the in-memory reads of the locally tracked channels affected by new-message events, so
     * the on-device unread count survives a restart. Runs after the batch stored the server data.
     */
    private suspend fun persistLocallyTrackedReads(events: List<ChatEvent>) {
        if (!isLocalUnreadCountEnabled) return
        events
            .mapNotNullTo(mutableSetOf()) { event ->
                when (event) {
                    is NewMessageEvent -> ChannelId.fromCid(event.cid)
                    is NotificationMessageNewEvent -> ChannelId.fromCid(event.cid)
                    else -> null
                }
            }
            .forEach { channelId ->
                val channelState = stateRegistry.activeChannel(channelId) ?: return@forEach
                if (channelState.channelConfig.value.readEventsEnabled) return@forEach
                val stateReads = channelState.reads.value
                if (stateReads.isEmpty()) return@forEach
                repos.upsertChannelReads(cid = channelId.cid, reads = stateReads)
            }
    }

    private suspend fun deleteMessagesFromUser(cid: String?, userId: String, hard: Boolean, deletedAt: Date) {
        val messages = if (cid != null) {
            // Delete messages only in the specified channel
            repos.selectAllChannelUserMessages(cid, userId)
        } else {
            // Delete messages in all channels
            repos.selectAllUserMessages(userId)
        }
        if (hard) {
            // Remove messages from DB
            repos.deleteMessages(messages)
        } else {
            // Mark messages as deleted
            val markedAsDeleted = messages.map { it.copy(deletedAt = deletedAt) }
            repos.insertMessages(markedAsDeleted)
        }
    }

    private fun Message.enrichWithOwnReactions(
        batch: EventBatchUpdate,
        currentUserId: UserId,
        eventUser: User?,
    ): Message = copy(
        ownReactions = if (eventUser != null && currentUserId != eventUser.id) {
            batch.getCurrentMessage(id)?.ownReactions ?: mutableListOf()
        } else {
            mergeReactions(
                latestReactions.filter { it.userId == currentUserId },
                batch.getCurrentMessage(id)?.ownReactions ?: mutableListOf(),
            ).toMutableList()
        },
    )

    private fun Message.enrichWithOwnPoll(batch: EventBatchUpdate): Message {
        val localMessage = batch.getCurrentMessage(id)
        return copy(poll = poll ?: localMessage?.poll)
    }

    private suspend fun EventBatchUpdate.addThreadIfExists(message: Message) {
        threadFromMessage(this, message)?.let { thread ->
            val updatedThread = thread.updateParentOrReply(message)
            this.addThread(updatedThread)
        }
    }

    private suspend fun threadFromMessage(pendingUpdate: EventBatchUpdate, message: Message): Thread? {
        return threadFromPendingUpdateOrRepo(pendingUpdate, message.id)
            ?: message.parentId?.let { threadFromPendingUpdateOrRepo(pendingUpdate, it) }
    }

    private suspend fun threadFromPendingUpdateOrRepo(pendingUpdate: EventBatchUpdate, threadId: String): Thread? {
        return pendingUpdate.getCurrentThread(threadId) ?: repos.selectThread(threadId)
    }

    private suspend fun EventBatchUpdate.addMark(mark: MessageMark) {
        val message = getCurrentMessage(mark.messageId) ?: repos.selectMessage(mark.messageId)
        if (message != null) {
            addMessage(message.addMark(mark, currentUserId))
        }
    }

    private suspend fun EventBatchUpdate.upsertReminder(messageId: String, reminder: MessageReminder) {
        val message = reminder.message
            ?: this.getCurrentMessage(messageId)
            ?: repos.selectMessage(messageId)
        if (message != null) {
            this.addMessage(message.copy(reminder = reminder.toMessageReminderInfo()))
        }
    }

    private suspend fun EventBatchUpdate.deleteReminder(messageId: String) {
        val message = this.getCurrentMessage(messageId) ?: repos.selectMessage(messageId)
        if (message != null) {
            this.addMessage(message.copy(reminder = null))
        }
    }

    private fun Channel.withMemberCount(count: Int?): Channel =
        if (count != null) copy(memberCount = count) else this

    companion object {
        val EMPTY_DISPOSABLE = object : Disposable {
            override val isDisposed: Boolean = true
            override fun dispose() = Unit
        }

        private val NO_HOLD = object : PublicCallbackHold {
            override fun release(events: List<ChatEvent>) = Unit
            override fun close() = Unit
        }
    }
}
