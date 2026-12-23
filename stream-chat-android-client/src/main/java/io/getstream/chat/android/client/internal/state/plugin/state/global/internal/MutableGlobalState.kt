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

package io.getstream.chat.android.client.internal.state.plugin.state.global.internal

import io.getstream.chat.android.client.api.state.GlobalState
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserState
import io.getstream.chat.android.client.internal.state.utils.internal.mapState
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.onFailure
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Mutable global state of [StatePlugin].
 */
@Suppress("TooManyFunctions")
internal class MutableGlobalState(
    val userId: UserId,
    private val now: () -> Long = System::currentTimeMillis,
    override val typingChannels: StateFlow<Map<String, TypingEvent>> = MutableStateFlow(emptyMap()),
) : GlobalState {

    private var _totalUnreadCount: MutableStateFlow<Int>? = MutableStateFlow(0)
    private var _channelUnreadCount: MutableStateFlow<Int>? = MutableStateFlow(0)
    private var _groupedUnreadChannels: MutableStateFlow<Map<String, Int>>? = MutableStateFlow(emptyMap())
    private var _unreadThreadsCount: MutableStateFlow<Int>? = MutableStateFlow(0)
    private var _banned: MutableStateFlow<Boolean>? = MutableStateFlow(false)
    private var _mutedUsers: MutableStateFlow<List<Mute>>? = MutableStateFlow(emptyList())
    private var _channelMutes: MutableStateFlow<List<ChannelMute>>? = MutableStateFlow(emptyList())
    private var _blockedUsersIds: MutableStateFlow<List<String>>? = MutableStateFlow(emptyList())
    private var _channelDraftMessages: MutableStateFlow<Map<String, DraftMessage>>? = MutableStateFlow(emptyMap())
    private var _threadDraftMessages: MutableStateFlow<Map<String, DraftMessage>>? = MutableStateFlow(emptyMap())
    private var _activeLiveLocations: MutableStateFlow<List<Location>> = MutableStateFlow(emptyList())

    @Volatile
    private var isDestroyed = false

    /** End time of each live location ended by [endLiveLocation], by message id. */
    private val locallyEndedLiveLocations = ConcurrentHashMap<String, Date>()

    override val totalUnreadCount: StateFlow<Int> = _totalUnreadCount!!
    override val channelUnreadCount: StateFlow<Int> = _channelUnreadCount!!
    override val groupedUnreadChannels: StateFlow<Map<String, Int>> = _groupedUnreadChannels!!
    override val unreadThreadsCount: StateFlow<Int> = _unreadThreadsCount!!
    override val muted: StateFlow<List<Mute>> = _mutedUsers!!
    override val channelMutes: StateFlow<List<ChannelMute>> = _channelMutes!!
    override val blockedUserIds: StateFlow<List<String>> = _blockedUsersIds!!
    override val banned: StateFlow<Boolean> = _banned!!
    override val channelDraftMessages: StateFlow<Map<String, DraftMessage>> = _channelDraftMessages!!
    override val threadDraftMessages: StateFlow<Map<String, DraftMessage>> = _threadDraftMessages!!
    override val activeLiveLocations: StateFlow<List<Location>> = _activeLiveLocations
    override val currentUserActiveLiveLocations: StateFlow<List<Location>> = activeLiveLocations.mapState {
        it.filter { location -> location.userId == userId }
    }

    /** What the flows of the current user's values show. */
    @Volatile
    var currentUserState = CurrentUserState()
        private set

    @Volatile
    private var currentUserStateUpdater: (((CurrentUserState) -> CurrentUserState) -> Unit)? = null

    /** Shows [state] in the flows of the current user's values. */
    @Synchronized
    fun showCurrentUserState(state: CurrentUserState) {
        currentUserState = state
        _totalUnreadCount?.value = state.totalUnreadCount
        _channelUnreadCount?.value = state.unreadChannels
        _unreadThreadsCount?.value = state.unreadThreads
        _groupedUnreadChannels?.value = state.groupedUnreadChannels + filteredGroupedUnreadChannels
        _mutedUsers?.value = state.mutes
        _channelMutes?.value = state.channelMutes
        _blockedUsersIds?.value = state.blockedUserIds
        _banned?.value = state.banned
    }

    /** Sets what [updateCurrentUserState] runs. Until it is set, a change is shown at once. */
    fun setCurrentUserStateUpdater(updater: ((CurrentUserState) -> CurrentUserState) -> Unit) {
        currentUserStateUpdater = updater
    }

    /** Applies [change] to what is kept for the current user. The flows follow when the change is stored. */
    fun updateCurrentUserState(change: (CurrentUserState) -> CurrentUserState) {
        currentUserStateUpdater?.invoke(change) ?: showCurrentUserState(change(currentUserState))
    }

    @Volatile
    private var currentUserStateOrder: CurrentUserStateOrder? = null

    /** Sets what orders [inCurrentUserStateOrder] with the changes of [updateCurrentUserState]. */
    fun setCurrentUserStateOrder(order: CurrentUserStateOrder) {
        currentUserStateOrder = order
    }

    /**
     * Runs [block] once the changes made before this call are stored. Changes made after it wait for [block] to end,
     * so [currentUserState] is what is stored for as long as [block] runs.
     */
    suspend fun inCurrentUserStateOrder(block: suspend () -> Unit) {
        currentUserStateOrder?.run(block) ?: block()
    }

    /**
     * Destroys the state.
     */
    fun destroy() {
        _totalUnreadCount = null
        _channelUnreadCount = null
        _groupedUnreadChannels = null
        _unreadThreadsCount = null
        _mutedUsers = null
        _channelMutes = null
        _blockedUsersIds = null
        _banned = null
        _channelDraftMessages = null
        _threadDraftMessages = null
        isDestroyed = true
        _activeLiveLocations.value = emptyList()
        locallyEndedLiveLocations.clear()
    }

    private var filteredGroupedUnreadChannels: Map<String, Int> = emptyMap()

    /** Sets the badge count of a filtered group, which replaces the server's count for it. `null` removes it. */
    @Synchronized
    fun setFilteredGroupedUnreadChannels(groupKey: String, count: Int?) {
        filteredGroupedUnreadChannels = when (count) {
            null -> filteredGroupedUnreadChannels - groupKey
            else -> filteredGroupedUnreadChannels + (groupKey to count)
        }
        _groupedUnreadChannels?.value = currentUserState.groupedUnreadChannels + filteredGroupedUnreadChannels
    }

    /** Shows [draftMessages] as the drafts of their channels and threads, in place of the ones shown before. */
    fun showDraftMessages(draftMessages: List<DraftMessage>) {
        val (channelDrafts, threadDrafts) = draftMessages.partition { it.parentId == null }
        _channelDraftMessages?.value = channelDrafts.associateBy(DraftMessage::cid)
        _threadDraftMessages?.value = threadDrafts.associateBy { it.parentId.orEmpty() }
    }

    fun addLiveLocation(location: Location) {
        addLiveLocations(listOf(location))
    }

    @Volatile
    private var liveLocationsUpdater: (((List<Location>) -> List<Location>) -> Deferred<Unit>)? = null

    /** Shows [locations] as the active live locations, in place of the ones shown before. */
    fun showLiveLocations(locations: List<Location>) {
        if (!isDestroyed) _activeLiveLocations.value = locations
    }

    /** Sets what applies the changes of the active live locations. Until it is set, a change is shown at once. */
    fun setLiveLocationsUpdater(updater: ((List<Location>) -> List<Location>) -> Deferred<Unit>) {
        liveLocationsUpdater = updater
    }

    /** Applies [change] to the active live locations. The flow follows when the change is stored. */
    private fun updateLiveLocations(change: (List<Location>) -> List<Location>): Deferred<Unit> {
        val updater = liveLocationsUpdater
            ?: return CompletableDeferred(Unit).also { _activeLiveLocations.update(change) }
        pendingLiveLocationChanges.incrementAndGet()
        return updater(change).also { it.invokeOnCompletion { pendingLiveLocationChanges.decrementAndGet() } }
    }

    // The changes that are not stored yet, which the shown locations do not have.
    private val pendingLiveLocationChanges = AtomicInteger()

    fun addLiveLocations(locations: List<Location>) {
        // Most channels share no location, and each change is a write of its own.
        if (locations.isEmpty()) return
        updateLiveLocations { currentLocations -> currentLocations.with(locations) }
    }

    /**
     * Replaces the live location of the same message with [location], unless the stored one was updated later, and
     * adds none: for a location that can be older than a change already made, as the ones of a history sync are.
     */
    fun replaceLiveLocation(location: Location) {
        val isSameMessage = { stored: Location -> stored.messageId == location.messageId }
        // Each change is a write of its own, and most messages share no location.
        if (_activeLiveLocations.value.none(isSameMessage) && pendingLiveLocationChanges.get() == 0) return
        updateLiveLocations { currentLocations ->
            val stored = currentLocations.firstOrNull(isSameMessage)
            val isOlder = stored?.updatedAt?.let { updatedAt -> location.updatedAt?.before(updatedAt) } == true
            if (stored != null && !isOlder) currentLocations.with(listOf(location)) else currentLocations
        }
    }

    private fun List<Location>.with(locations: List<Location>): List<Location> =
        (asSequence().filterNot { location -> locations.any { it.messageId == location.messageId } } + locations)
            .filter(nonExpiredPredicate())
            .filterNot { location -> locallyEndedLiveLocations[location.messageId] == location.endAt }
            .sortedBy(Location::messageId) // Keep the same order to prevent unnecessary emissions
            .toList()

    /** Removes the live locations of the messages with [messageIds], such as deleted ones. */
    fun removeLiveLocations(messageIds: Collection<String>) = removeLiveLocations { it.messageId in messageIds }

    /** Removes the live locations [isRemoved] matches, the ones of messages that are gone. */
    fun removeLiveLocations(isRemoved: (Location) -> Boolean) {
        // Each change is a write of its own, and most messages share no location.
        val isShown = _activeLiveLocations.value.any(isRemoved)
        if (!isShown && pendingLiveLocationChanges.get() == 0) return
        updateLiveLocations { locations -> locations.filterNot(isRemoved) }
    }

    /**
     * Removes [location] when its end time is reached on this device, without waiting for the server.
     *
     * The same location is not added back, even when the device clock says it is still active. A location
     * with a different end time is.
     *
     * Suspends until the removal is stored.
     *
     * @return `true` if this call removed it, `false` if it was no longer active.
     * @throws kotlin.coroutines.cancellation.CancellationException if the removal is not stored.
     */
    suspend fun endLiveLocation(location: Location): Boolean {
        val isSameLocation = { active: Location ->
            active.messageId == location.messageId && active.endAt == location.endAt
        }
        val ended = AtomicBoolean()
        updateLiveLocations { locations ->
            // Recorded with the removal, so an add made before it is removed and one made after it sees it.
            location.endAt?.let { endAt -> locallyEndedLiveLocations[location.messageId] = endAt }
            ended.set(locations.any(isSameLocation))
            locations.filterNot(isSameLocation)
        }.await()
        return ended.get()
    }

    fun removeExpiredLiveLocations() {
        updateLiveLocations { locations ->
            locations.removeExpired()
        }
    }

    private fun List<Location>.removeExpired(): List<Location> =
        filter(nonExpiredPredicate())

    private fun nonExpiredPredicate(): (location: Location) -> Boolean =
        { location -> location.endAt?.after(Date(now())) ?: false }
}

/**
 * Makes this state show what [repos] keeps for the current user, starting with what is stored, and makes
 * [MutableGlobalState.updateCurrentUserState] change it there, in a coroutine of [scope]. The push preference and
 * the banned flag kept there follow the ones of [user].
 */
internal fun MutableGlobalState.followCurrentUserState(
    repos: RepositoryFacade,
    scope: CoroutineScope,
    user: StateFlow<User?>,
) {
    repos.onCurrentUserStateChanged(::showCurrentUserState)
    val order = CurrentUserStateOrder(first = scope.launch { repos.updateCurrentUserState() })
    setCurrentUserStateOrder(order)
    setCurrentUserStateUpdater { change ->
        order.then { previous ->
            scope.launch {
                previous.join()
                repos.updateCurrentUserState { change(it) }
            }
        }
    }
    // A request changes the push preference, and a ban the banned flag, without an event that carries the current user.
    scope.launch(start = CoroutineStart.UNDISPATCHED) {
        user.filterNotNull()
            // The next user is set while the state of the one before still runs.
            .filter { it.id == userId }
            .map { it.pushPreference to it.isBanned }
            .distinctUntilChanged()
            .drop(1)
            .collect { (preference, banned) ->
                updateCurrentUserState { it.copy(pushPreference = preference, banned = banned) }
            }
    }
}

/** Runs the changes of what is kept for the current user one after the other, in the order they were made. */
internal class CurrentUserStateOrder(first: Job) {

    private var last: Job = first

    /** Makes the job [start] returns the next one. [start] gets the job to wait for. */
    @Synchronized
    fun then(start: (previous: Job) -> Job) {
        last = start(last)
    }

    /** Runs [block] as the next one, in the caller's coroutine. */
    suspend fun run(block: suspend () -> Unit) {
        val mine = Job()
        val previous = synchronized(this) { last.also { last = mine } }
        try {
            previous.join()
            block()
        } finally {
            mine.complete()
        }
    }
}

/**
 * Makes this state show the draft messages [repos] stores, starting with what is stored and again after every change
 * of them, in a coroutine of [scope].
 */
internal fun MutableGlobalState.followDraftMessages(repos: RepositoryFacade, scope: CoroutineScope) {
    // Holds one change at most: a read that starts after several changes shows them all.
    val changes = MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    changes.tryEmit(Unit)
    repos.onDraftMessagesChanged { changes.tryEmit(Unit) }
    scope.launch { changes.collect { showDraftMessages(repos.selectDraftMessages()) } }
}

/**
 * Makes this state show the live locations [repos] keeps, starting with the stored ones that have not ended, and makes
 * it change them there, one change at a time in the order they were made, in a coroutine of [scope].
 */
internal fun MutableGlobalState.followLiveLocations(repos: RepositoryFacade, scope: CoroutineScope) {
    val changes = Channel<Pair<(List<Location>) -> List<Location>, CompletableDeferred<Unit>>>(Channel.UNLIMITED)
    repos.onLiveLocationsChanged(::showLiveLocations)
    setLiveLocationsUpdater { change ->
        CompletableDeferred<Unit>().also { stored -> changes.trySend(change to stored).onFailure { stored.cancel() } }
    }
    scope.launch {
        for ((change, stored) in changes) {
            // In a coroutine of its own, so a change that fails does not end the ones after it.
            scope.launch {
                try {
                    repos.updateLiveLocations(change)
                    stored.complete(Unit)
                } finally {
                    stored.cancel()
                }
            }.join()
        }
    }.invokeOnCompletion {
        // Ends the wait for the changes that are never stored.
        changes.close()
        generateSequence { changes.tryReceive().getOrNull() }.forEach { (_, stored) -> stored.cancel() }
    }
    removeExpiredLiveLocations()
}
