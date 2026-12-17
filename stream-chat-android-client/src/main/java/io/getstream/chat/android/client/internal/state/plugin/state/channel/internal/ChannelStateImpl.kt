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

package io.getstream.chat.android.client.internal.state.plugin.state.channel.internal

import androidx.collection.LruCache
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.events.HasChannel
import io.getstream.chat.android.client.events.MemberAddedEvent
import io.getstream.chat.android.client.events.MemberRemovedEvent
import io.getstream.chat.android.client.events.NotificationInviteRejectedEvent
import io.getstream.chat.android.client.events.UserStartWatchingEvent
import io.getstream.chat.android.client.events.UserStopWatchingEvent
import io.getstream.chat.android.client.extensions.getCreatedAtOrDefault
import io.getstream.chat.android.client.extensions.getCreatedAtOrNull
import io.getstream.chat.android.client.extensions.internal.NEVER
import io.getstream.chat.android.client.extensions.internal.afterTruncationAt
import io.getstream.chat.android.client.extensions.internal.hasOutdatedMemberInfo
import io.getstream.chat.android.client.extensions.internal.remainingMessageIdsAfterTruncationAt
import io.getstream.chat.android.client.extensions.internal.survivesTruncationAt
import io.getstream.chat.android.client.extensions.internal.toMemberInfo
import io.getstream.chat.android.client.extensions.internal.updateUsers
import io.getstream.chat.android.client.extensions.internal.wasCreatedAfter
import io.getstream.chat.android.client.extensions.internal.withRefreshedMemberInfo
import io.getstream.chat.android.client.internal.state.message.attachments.internal.AttachmentUrlValidator
import io.getstream.chat.android.client.internal.state.plugin.state.channel.internal.ChannelStateImpl.Companion.CACHED_LATEST_MESSAGES_LIMIT
import io.getstream.chat.android.client.internal.state.plugin.state.channel.internal.ChannelStateImpl.Companion.TRIM_BUFFER
import io.getstream.chat.android.client.internal.state.utils.internal.combineStates
import io.getstream.chat.android.client.internal.state.utils.internal.mapState
import io.getstream.chat.android.client.internal.state.utils.internal.mergeSorted
import io.getstream.chat.android.client.internal.state.utils.internal.updateIf
import io.getstream.chat.android.client.internal.state.utils.internal.upsertSorted
import io.getstream.chat.android.client.internal.state.utils.internal.upsertSortedBounded
import io.getstream.chat.android.client.utils.channel.calculateNewLastMessageAt
import io.getstream.chat.android.client.utils.message.isEphemeral
import io.getstream.chat.android.client.utils.message.isLocalOnly
import io.getstream.chat.android.extensions.lastMessageAt
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessagesState
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserId
import io.getstream.chat.android.models.mergeFromEvent
import io.getstream.chat.android.models.toChannelData
import io.getstream.log.taggedLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max

/**
 * Default implementation of the [ChannelState].
 *
 * @property channelType The type of the channel.
 * @property channelId The ID of the channel.
 * @property currentUser A [StateFlow] providing the currently logged in user.
 * @property latestUsers A [StateFlow] providing the latest users map. Used to enrich the members/watcher data with the
 * latest user info retrieved from different, unrelated operations.
 * @property mutedUsers A [StateFlow] providing the list of muted users.
 * @property liveLocations A [StateFlow] providing the active live locations.
 * @property scheduledMessages A [StateFlow] providing the current user's scheduled messages known on the device.
 * @property messageLimit The initial limit specifying how many of the visible messages should be kept in memory. If
 * null, no limit is enforced.
 * @property paginationManager The [MessagesPaginationManager] handling the pagination state tracking.
 */
@Suppress("LargeClass", "LongParameterList", "TooManyFunctions")
internal class ChannelStateImpl(
    override val channelType: String,
    override val channelId: String,
    private val currentUser: StateFlow<User?>,
    private val latestUsers: StateFlow<Map<String, User>>,
    private val mutedUsers: StateFlow<List<Mute>>,
    private val liveLocations: StateFlow<List<Location>>,
    private val scheduledMessages: StateFlow<List<ScheduledMessage>> = MutableStateFlow(emptyList()),
    private val messageLimit: Int?,
    val paginationManager: MessagesPaginationManager = MessagesPaginationManagerImpl(),
    private val attachmentUrlValidator: AttachmentUrlValidator = AttachmentUrlValidator(),
    private val isLocalUnreadCountEnabled: Boolean = false,
) : ChannelState {

    override val cid: String = "$channelType:$channelId"

    // Messages
    private val _repliedMessage = MutableStateFlow<Message?>(null)
    private val _quotedMessagesMap = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    private val localOnlyMessages = MutableStateFlow<List<Message>>(emptyList())

    /**
     * Tracks the creation date of the current user's most recent thread-only reply. Thread-only
     * replies are excluded from [_messages], so the cooldown derivation tracks them here separately.
     */
    private val _lastSentThreadReplyDate = MutableStateFlow<Date?>(null)
    private val _pendingEnabled = MutableStateFlow(false)
    private val _pendingMessages = MutableStateFlow<List<Message>>(emptyList())

    /**
     * Keeps track of the latest messages in the channel, if `Jump to message` was called, and a different, non-latest
     * message set was loaded.
     */
    private val _cachedLatestMessages = MutableStateFlow<List<Message>>(emptyList())
    private val _pinnedMessages = MutableStateFlow<List<Message>>(emptyList())

    // Watchers
    private val _watcherCount = MutableStateFlow(0)
    private val _watchers = MutableStateFlow<List<User>>(emptyList())

    // Typing events
    private val _typing = MutableStateFlow(TypingEvent(channelId, emptyList()))

    // Read state
    private val _reads = MutableStateFlow<Map<UserId, ChannelUserRead>>(emptyMap())
    private val clearedUnread = AtomicInteger(0)

    // Members
    private val _memberCount = MutableStateFlow(0)
    private val _members = MutableStateFlow<List<Member>>(emptyList())

    // Channel data
    private val _channelData = MutableStateFlow<ChannelData?>(null)
    private val _hidden = MutableStateFlow(false)
    private val _muted = MutableStateFlow(false)
    private val _channelConfig = MutableStateFlow(Config())

    // Non-channel states
    private val _loadingFirstPage = MutableStateFlow(false)
    private val _loadedFromServer = MutableStateFlow(false)
    private val _loading = combineStates(_loadingFirstPage, paginationManager.state) { firstPage, pagination ->
        firstPage || pagination.isLoadingMessages
    }
    private var _recoveryNeeded = false
    private val _insideSearch = MutableStateFlow(false)
    private var lastStartTypingEvent: Date? = null
    private var keystrokeParentMessageId: String? = null

    /**
     * Keeps track of messages who are linked with polls.
     * Key: Poll ID
     * Value: Set of Message IDs linked to the poll
     */
    private val messagesWithPolls = ConcurrentHashMap<String, Set<String>>()
    private val polls = ConcurrentHashMap<String, Poll>()

    /* Keeps track of messages processed when updating the current user read state */
    private val processedMessageIds = LruCache<String, Boolean>(maxSize = 100)

    /* The latest date the server's unread count for the current user already covers */
    private val serverReadCoveredUntil = AtomicReference<Date?>(null)

    /* The local-only messages fitting into the currently loaded range */
    private val localOnlyMessagesInRange: StateFlow<List<Message>> =
        combineStates(localOnlyMessages, paginationManager.state) { localOnly, pagination ->
            if (localOnly.isEmpty()) return@combineStates emptyList()
            localOnly.filter { pagination.isInWindow(it) }
        }

    /* The pending messages fitting into the currently loaded range */
    private val pendingMessagesInRange: StateFlow<List<Message>> =
        combineStates(_pendingEnabled, _pendingMessages, paginationManager.state) { enabled, pending, pagination ->
            if (!enabled || pending.isEmpty()) return@combineStates emptyList()
            pending.filter { pagination.isInWindow(it) }
        }

    private val seq = seqGenerator.incrementAndGet()
    private val logger by taggedLogger("ChannelStateImpl-$seq")

    override val repliedMessage: StateFlow<Message?> = _repliedMessage.asStateFlow()

    override val quotedMessagesMap: StateFlow<Map<String, List<String>>> = _quotedMessagesMap.mapState {
        it.mapValues { entry -> entry.value.toList() }
    }

    override val messages: StateFlow<List<Message>> = combineStates(
        _messages,
        pendingMessagesInRange,
        localOnlyMessagesInRange,
    ) { regular, pending, localOnly ->
        // Pending and local-only are most often empty — skip merge entirely
        when {
            pending.isEmpty() && localOnly.isEmpty() -> regular
            // Only one extra list is non-empty — single merge with regular
            pending.isEmpty() ->
                localOnly.mergeSorted(regular, idSelector = Message::id, comparator = MESSAGE_COMPARATOR)
            localOnly.isEmpty() ->
                pending.mergeSorted(regular, idSelector = Message::id, comparator = MESSAGE_COMPARATOR)
            // Both non-empty — merge pending+localOnly first, then with regular
            else ->
                pending
                    .mergeSorted(localOnly, idSelector = Message::id, comparator = MESSAGE_COMPARATOR)
                    .mergeSorted(regular, idSelector = Message::id, comparator = MESSAGE_COMPARATOR)
        }
    }

    override val pinnedMessages: StateFlow<List<Message>> = _pinnedMessages.asStateFlow()

    override val messagesState: StateFlow<MessagesState> = combineStates(_loading, messages) { loading, messages ->
        when {
            loading && messages.isEmpty() -> MessagesState.Loading
            messages.isEmpty() -> MessagesState.OfflineNoResults
            else -> MessagesState.Result(messages)
        }
    }

    override val watcherCount: StateFlow<Int> = _watcherCount.asStateFlow()

    override val watchers: StateFlow<List<User>> = combineStates(_watchers, latestUsers) { watchers, users ->
        watchers.updateUsers(users)
    }

    override val typing: StateFlow<TypingEvent> = _typing.asStateFlow()

    override val reads: StateFlow<List<ChannelUserRead>> = _reads.mapState { reads ->
        reads.values.sortedBy(ChannelUserRead::lastRead)
    }

    override val read: StateFlow<ChannelUserRead?> = combineStates(_reads, currentUser) { reads, currentUser ->
        currentUser?.id?.let { reads[it] }
    }

    override val unreadCount: StateFlow<Int> = read.mapState { read ->
        read?.unreadMessages ?: 0
    }

    override val membersCount: StateFlow<Int> = _memberCount.asStateFlow()

    override val members: StateFlow<List<Member>> = combineStates(_members, latestUsers) { members, users ->
        members
            .updateUsers(users)
            .sortedBy(Member::createdAt)
    }

    override val channelData: StateFlow<ChannelData> = combineStates(_channelData, latestUsers) { data, users ->
        if (data == null) {
            ChannelData(type = channelType, id = channelId)
        } else {
            data.updateUsers(users)
        }
    }

    override val hidden: StateFlow<Boolean> = _hidden.asStateFlow()

    override val muted: StateFlow<Boolean> = _muted.asStateFlow()

    override val loading: StateFlow<Boolean> = _loading

    override val loadingOlderMessages: StateFlow<Boolean> =
        paginationManager.state.mapState(MessagesPaginationState::isLoadingPreviousMessages)

    override val loadingNewerMessages: StateFlow<Boolean> =
        paginationManager.state.mapState(MessagesPaginationState::isLoadingNextMessages)

    override val endOfOlderMessages: StateFlow<Boolean> =
        paginationManager.state.mapState(MessagesPaginationState::hasLoadedAllPreviousMessages)

    override val endOfNewerMessages: StateFlow<Boolean> =
        paginationManager.state.mapState(MessagesPaginationState::hasLoadedAllNextMessages)

    override val recoveryNeeded: Boolean
        get() = _recoveryNeeded

    override val loadedFromServer: StateFlow<Boolean> = _loadedFromServer.asStateFlow()

    override val channelConfig: StateFlow<Config> = _channelConfig.asStateFlow()

    override val insideSearch: StateFlow<Boolean> = _insideSearch.asStateFlow()

    private val lastSentChannelMessageDate: StateFlow<Date?> =
        combineStates(channelConfig, messages) { config, messages ->
            messages
                .filter { it.user.id == currentUser.value?.id }
                .lastMessageAt(config.skipLastMsgUpdateForSystemMsgs)
        }

    override val lastSentMessageDate: StateFlow<Date?> =
        combineStates(lastSentChannelMessageDate, _lastSentThreadReplyDate, ::latestOf)

    override val activeLiveLocations: StateFlow<List<Location>> = liveLocations.mapState { locations ->
        // Filter locations to only include those for this channel
        locations.filter { it.cid == cid }
    }

    override val messageCount: StateFlow<Int?> = _channelData.mapState { data ->
        data?.messageCount
    }

    override fun toChannel(): Channel {
        // Reconstruct the Channel object based on the current state
        return channelData.value
            .toChannel(
                messages = messages.value,
                cachedLatestMessages = _cachedLatestMessages.value,
                members = members.value,
                reads = reads.value,
                watchers = watchers.value,
                watcherCount = watcherCount.value,
                insideSearch = insideSearch.value,
            )
            .copy(
                config = channelConfig.value,
                hidden = hidden.value,
                pinnedMessages = pinnedMessages.value,
                activeLiveLocations = activeLiveLocations.value,
                scheduledMessages = scheduledMessages.value.filter { it.cid == cid },
            )
    }

    override fun getMessageById(id: String): Message? {
        return _messages.value.find { it.id == id }
            ?: _cachedLatestMessages.value.find { it.id == id }
            ?: _pinnedMessages.value.find { it.id == id }
    }

    // region Messages

    /** Advances [_lastSentThreadReplyDate] with [date], never moving it backwards. */
    private fun advanceLastSentThreadReplyDate(date: Date?) {
        date ?: return
        _lastSentThreadReplyDate.update { current -> latestOf(current, date) }
    }

    private fun trackOwnThreadReply(message: Message) {
        val currentUserId = currentUser.value?.id ?: return
        advanceLastSentThreadReplyDate(message.ownThreadReplyDate(currentUserId))
    }

    private fun trackOwnThreadReply(messages: Collection<Message>) {
        advanceLastSentThreadReplyDate(messages.latestOwnThreadReplyDate(currentUser.value?.id))
    }

    /**
     * Sets the list of messages (overriding the current one).
     *
     * @param messages The list of messages to set.
     */
    fun setMessages(messages: List<Message>) {
        trackOwnThreadReply(messages)
        val messagesToSet = messages.filterNot { shouldIgnoreUpsertion(it) }
        for (message in messagesToSet) {
            message.replyTo?.let { addQuotedMessage(it.id, message.id) }
            message.replyMessageId?.let { addQuotedMessage(it, message.id) }
            message.poll?.let { registerPollForMessage(it, message.id) }
        }
        _messages.value = messagesToSet
    }

    /**
     * Upserts a single message into the current state.
     * Uses optimized single-element upsert with binary search insertion.
     * When updating an existing message, valid attachment URLs from the old message are preserved
     * to prevent unnecessary image reloads caused by CDN signature changes.
     *
     * @param message The message to upsert.
     */
    fun upsertMessage(message: Message) {
        trackOwnThreadReply(message)
        if (shouldIgnoreUpsertion(message)) return
        message.replyTo?.let { addQuotedMessage(it.id, message.id) }
        message.replyMessageId?.let { addQuotedMessage(it, message.id) }
        message.poll?.let { registerPollForMessage(it, message.id) }
        _messages.update { current ->
            current.upsertSorted(
                element = message,
                idSelector = Message::id,
                comparator = MESSAGE_COMPARATOR,
                update = { old -> preserveAttachmentUrls(message, old) },
            )
        }
        // Update can be called for "ephemeral" messages (ex. Shuffle Giphy)
        if (message.isEphemeral()) {
            localOnlyMessages.update { current ->
                current.upsertSorted(
                    element = message,
                    idSelector = Message::id,
                    comparator = MESSAGE_COMPARATOR,
                    update = { old -> preserveAttachmentUrls(message, old) },
                )
            }
        } else {
            removeEphemeralCopies(listOf(message))
        }
    }

    /**
     * Upserts the list of messages into the current state.
     * Uses optimized batch merge for O(n + m) time complexity with single emission.
     *
     * **Precondition:** [messages] must be sorted by `createdAt` ascending.
     * This is guaranteed when messages come from API responses or database queries.
     *
     * @param messages The list of messages to upsert (must be sorted by createdAt).
     * @param preserveAttachmentUrls When `true`, valid attachment URLs from existing messages in state are
     * preserved to prevent unnecessary image reloads caused by CDN signature changes. Defaults to `false`
     * for pagination performance; set to `true` for reconnection/sync paths where messages may overlap.
     */
    fun upsertMessages(messages: List<Message>, preserveAttachmentUrls: Boolean = false) {
        trackOwnThreadReply(messages)
        val messagesToUpsert = messages.filterNot { shouldIgnoreUpsertion(it) }
        if (messagesToUpsert.isEmpty()) return
        for (message in messagesToUpsert) {
            message.replyTo?.let { addQuotedMessage(it.id, message.id) }
            message.replyMessageId?.let { addQuotedMessage(it, message.id) }
            message.poll?.let { registerPollForMessage(it, message.id) }
        }
        _messages.update { current ->
            val enriched = if (preserveAttachmentUrls) {
                preserveAttachmentUrls(messagesToUpsert, current)
            } else {
                messagesToUpsert
            }
            current.mergeSorted(
                other = enriched,
                idSelector = Message::id,
                comparator = MESSAGE_COMPARATOR,
            )
        }
        removeEphemeralCopies(messagesToUpsert.filterNot { it.isEphemeral() })
    }

    /**
     * Drops ephemeral local-only entries superseded by [messages], such as a giphy preview once it's sent, so they
     * can't resurface when the server copy is later removed from the message list. Pending and failed entries stay.
     */
    private fun removeEphemeralCopies(messages: List<Message>) {
        if (localOnlyMessages.value.isEmpty() || messages.isEmpty()) return
        val ids = messages.mapTo(HashSet(), Message::id)
        val isSuperseded = { message: Message -> message.isEphemeral() && message.id in ids }
        localOnlyMessages.update { current ->
            if (current.none(isSuperseded)) current else current.filterNot(isSuperseded)
        }
    }

    /**
     * Upserts a single message into the cached latest messages state.
     * The cached messages are bounded to [CACHED_LATEST_MESSAGES_LIMIT] to prevent unbounded growth
     * while the user is in search mode. When updating an existing message, valid attachment URLs
     * from the old message are preserved to prevent unnecessary image reloads.
     *
     * @param message The message to upsert.
     */
    fun upsertCachedMessage(message: Message) {
        if (shouldIgnoreUpsertion(message)) return
        message.replyTo?.let { addQuotedMessage(it.id, message.id) }
        message.replyMessageId?.let { addQuotedMessage(it, message.id) }
        message.poll?.let { registerPollForMessage(it, message.id) }
        _cachedLatestMessages.update { current ->
            current.upsertSortedBounded(
                element = message,
                maxSize = CACHED_LATEST_MESSAGES_LIMIT,
                idSelector = Message::id,
                comparator = MESSAGE_COMPARATOR,
                update = { old -> preserveAttachmentUrls(message, old) },
            )
        }
    }

    /**
     * Updates a message in the current state. Does nothing if the message does not exist.
     * Valid attachment URLs from the existing message are preserved to prevent unnecessary
     * image reloads caused by CDN signature changes.
     *
     * @param message The message to update.
     */
    fun updateMessage(message: Message) {
        updateMessageById(message.id) { old ->
            preserveAttachmentUrls(message, old)
        }
    }

    /**
     * Finds a message by ID and updates it using the provided transform function.
     * Only calls update on message sets that contain the message, avoiding unnecessary
     * StateFlow emissions.
     *
     * @param id The ID of the message to update.
     * @param transform A function that takes the existing message and returns the updated message.
     */
    fun updateMessageById(id: String, transform: (Message) -> Message) {
        _messages.update { it.updateIf({ msg -> msg.id == id }, transform) }
        _cachedLatestMessages.update { it.updateIf({ msg -> msg.id == id }, transform) }
        _pinnedMessages.update { it.updateIf({ msg -> msg.id == id }, transform) }
    }

    /**
     * Replaces an existing message with [eventMessage] while preserving valid attachment URLs
     * from the old message, then applies the [enrich] function for caller-specific field merging.
     *
     * Use this for event-driven full-message replacements (e.g. reaction events) where the event
     * payload may carry attachment URLs with different CDN signatures than the ones already in state.
     *
     * @param eventMessage The new message from the event payload.
     * @param enrich A function that receives the old message and the URL-preserved new message,
     * returning the final merged message. Typically used to preserve fields like `ownReactions`.
     */
    fun updateMessageFromEvent(
        eventMessage: Message,
        enrich: (old: Message, new: Message) -> Message,
    ) {
        updateMessageById(eventMessage.id) { old ->
            val urlPreserved = preserveAttachmentUrls(eventMessage, old)
            enrich(old, urlPreserved)
        }
    }

    /**
     * Hard deletes a message from the current state.
     * Note: Soft deletes are handled via [updateMessage].
     *
     * @param id The ID of the message to delete.
     */
    fun deleteMessage(id: String) {
        _messages.update { current ->
            current.filterNot { id == it.id }
        }
        moveFetchedMessagesIf { it.id == id }
        _cachedLatestMessages.update { current ->
            current.filterNot { id == it.id }
        }
        _pinnedMessages.update { current ->
            current.filterNot { id == it.id }
        }
        localOnlyMessages.update { current ->
            current.filterNot { id == it.id }
        }
    }

    /**
     * Removes all messages created before the specified date.
     *
     * @param date The cutoff date; messages created before this date will be removed.
     */
    fun removeMessagesBefore(date: Date) {
        retainMessages { it.wasCreatedAfter(date) }
    }

    /**
     * Removes the messages a truncation at [truncatedAt] removed on the server and recalculates the reads as the
     * server does.
     *
     * @param truncatedAt The channel's truncation date.
     * @param systemMessage The truncation's system message, upserted after removal.
     */
    fun removeTruncatedMessages(truncatedAt: Date, systemMessage: Message?) {
        val showsLatest = !_insideSearch.value && endOfNewerMessages.value
        val remainingMessageIds = remainingMessageIdsAfterTruncationAt(
            truncatedAt = truncatedAt,
            latestPage = if (showsLatest) _messages.value else _cachedLatestMessages.value,
            startsAtOldest = showsLatest && endOfOlderMessages.value,
        )
        retainMessages { it.survivesTruncationAt(truncatedAt) }
        _reads.update { current ->
            current.mapValues { (_, read) -> read.afterTruncationAt(truncatedAt, remainingMessageIds) }
        }
        logger.d { "[removeTruncatedMessages] cid: $cid; unreadMessages: ${read.value?.unreadMessages}" }
        systemMessage?.let { message ->
            // The server counts the system message after recalculating the reads, and its message.new is skipped
            // once the message is in the state, so it is counted here
            updateCurrentUserRead(message.createdAt ?: truncatedAt, message)
            upsertMessage(message)
        }
    }

    private fun retainMessages(keep: (Message) -> Boolean) {
        _messages.update { current ->
            if (current.all(keep)) current else current.filter(keep)
        }
        moveFetchedMessagesIf { !keep(it) }
        _cachedLatestMessages.update { current -> current.filter(keep) }
        _pinnedMessages.update { current -> current.filter(keep) }
    }

    /**
     * Hides all messages created before the specified date.
     * This is an alias for [removeMessagesBefore].
     *
     * **Note: Kept for backwards compatibility**
     *
     * @param date The cutoff date; messages created before this date will be hidden.
     */
    fun hideMessagesBefore(date: Date) {
        removeMessagesBefore(date)
    }

    /**
     * Deletes all messages from a specific user.
     *
     * @param userId The ID of the user whose messages should be deleted.
     * @param hard If true, messages are hard deleted; if false, they are soft deleted (marked as deleted).
     * @param deletedAt The timestamp to set for soft-deleted messages.
     */
    fun deleteMessagesFromUser(userId: String, hard: Boolean, deletedAt: Date) {
        if (hard) {
            _messages.update { current ->
                if (current.none { it.user.id == userId }) {
                    current
                } else {
                    current.filterNot { it.user.id == userId }
                }
            }
            moveFetchedMessagesIf { it.user.id == userId }
            _cachedLatestMessages.update { current ->
                current.filterNot { it.user.id == userId }
            }
            _pinnedMessages.update { current ->
                current.filterNot { it.user.id == userId }
            }
        } else {
            // Soft delete: mark user messages as deleted per message set
            _messages.update { current ->
                current.updateIf(
                    filter = { it.user.id == userId },
                    update = { it.copy(deletedAt = deletedAt) },
                )
            }
            _cachedLatestMessages.update { current ->
                current.updateIf(
                    filter = { it.user.id == userId },
                    update = { it.copy(deletedAt = deletedAt) },
                )
            }
            _pinnedMessages.update { current ->
                current.updateIf(
                    filter = { it.user.id == userId },
                    update = { it.copy(deletedAt = deletedAt) },
                )
            }
        }
    }

    /**
     * Retrieves the message to load older messages before: the oldest message in the list, or the oldest
     * fetched message when that is older.
     */
    fun getOldestMessage(): Message? {
        // A fetched page never reaches the list when all of it is ignored (e.g. shadowed), so the list's
        // oldest message alone would request the same page again. On a date tie, the fetched one wins for
        // the same reason.
        return listOfNotNull(paginationManager.state.value.oldestMessage, _messages.value.firstOrNull())
            .minByOrNull { it.getCreatedAtOrDefault(NEVER) }
    }

    /**
     * Retrieves the message to load newer messages after: the newest fetched message or, without one, the newest
     * message in the list the server knows.
     */
    fun getNewestMessage(): Message? {
        // An own message sent after a jump sits past the window's end, so anchoring on it would skip the messages
        // in between. Local only messages are skipped because the server resolves the cursor by id.
        return paginationManager.state.value.newestMessage?.takeUnless { it.isLocalOnly() }
            ?: _messages.value.lastOrNull { !it.isLocalOnly() }
    }

    // The server rejects a pagination cursor it no longer has, so a removed fetched message is replaced
    private fun moveFetchedMessagesIf(isRemoved: (Message) -> Boolean) {
        val pagination = paginationManager.state.value
        if (pagination.oldestMessage?.let(isRemoved) == true) {
            paginationManager.setOldestMessage(_messages.value.firstOrNull())
        }
        // A null newest fetched message means the latest page is loaded, so it is only replaced, never cleared.
        // Own messages sent after a jump sit past the window's end, so the replacement stays within the window.
        val newestFetched = pagination.newestMessage
        if (newestFetched != null && isRemoved(newestFetched)) {
            val windowEnd = newestFetched.getCreatedAtOrDefault(NEVER)
            _messages.value
                .lastOrNull { !it.isLocalOnly() && it.getCreatedAtOrDefault(NEVER) <= windowEnd }
                ?.let(paginationManager::setNewestMessage)
        }
    }

    /**
     * Sets the state for the local-only messages.
     *
     * @param messages The local-only list of messages.
     */
    fun setLocalOnlyMessages(messages: List<Message>) {
        localOnlyMessages.update { messages }
    }

    // endregion

    // region PendingMessages

    /**
     * Replaces the pending messages list with [messages]. The server is authoritative — every
     * channel response returns the latest 100 pending messages sorted by createdAt ASC, so we
     * always replace rather than merge.
     */
    fun setPendingMessages(messages: List<Message>) {
        _pendingMessages.value = messages
    }

    /**
     * Removes a single pending message by [id]. Called when a pending message is promoted to a
     * regular message (message.new event) or deleted (message.deleted event).
     */
    fun removePendingMessage(id: String) {
        _pendingMessages.update { current ->
            if (current.none { it.id == id }) current else current.filterNot { it.id == id }
        }
    }

    // endregion

    // region QuotedMessages

    /**
     * Sets the message being replied to.
     */
    fun setRepliedMessage(message: Message?) {
        _repliedMessage.value = message
    }

    /**
     * Adds a quoted message to the state.
     *
     * @param quotedMessageId The ID of the quoted message.
     * @param quotingMessageId The ID of the message that is quoting.
     */
    fun addQuotedMessage(quotedMessageId: String, quotingMessageId: String) {
        _quotedMessagesMap.update { current ->
            val newValue = current[quotedMessageId].orEmpty() + quotingMessageId
            current + (quotedMessageId to newValue)
        }
    }

    /**
     * Updates each message that quotes the given message.
     * Valid attachment URLs from the existing quoted message are preserved to prevent
     * unnecessary image reloads caused by CDN signature changes.
     *
     * @param quotedMessage The message whose quoting messages should be updated.
     */
    fun updateQuotedMessageReferences(quotedMessage: Message) {
        val quotingMessageIds = _quotedMessagesMap.value[quotedMessage.id]
        if (quotingMessageIds.isNullOrEmpty()) return

        fun preservedReplyTo(existing: Message): Message {
            val oldReplyTo = existing.replyTo ?: return quotedMessage
            return preserveAttachmentUrls(quotedMessage, oldReplyTo)
        }

        _messages.update { current ->
            current.updateIf(
                filter = { it.id in quotingMessageIds },
                update = { it.copy(replyTo = preservedReplyTo(it)) },
            )
        }
        _cachedLatestMessages.update { current ->
            current.updateIf(
                filter = { it.id in quotingMessageIds },
                update = { it.copy(replyTo = preservedReplyTo(it)) },
            )
        }
        _pinnedMessages.update { current ->
            current.updateIf(
                filter = { it.id in quotingMessageIds },
                update = { it.copy(replyTo = preservedReplyTo(it)) },
            )
        }
    }

    /**
     * Deletes references to a quoted message from all messages.
     *
     * @param quotedMessageId The ID of the quoted message to remove references for.
     */
    fun deleteQuotedMessageReferences(quotedMessageId: String) {
        val quotingMessageIds = _quotedMessagesMap.value[quotedMessageId]
        if (quotingMessageIds.isNullOrEmpty()) {
            // Still clean up the map entry even if empty
            _quotedMessagesMap.update { current -> current - quotedMessageId }
            return
        }

        _messages.update { current ->
            current.updateIf(
                filter = { it.id in quotingMessageIds },
                update = { it.copy(replyTo = null) },
            )
        }
        _cachedLatestMessages.update { current ->
            current.updateIf(
                filter = { it.id in quotingMessageIds },
                update = { it.copy(replyTo = null) },
            )
        }
        _pinnedMessages.update { current ->
            current.updateIf(
                filter = { it.id in quotingMessageIds },
                update = { it.copy(replyTo = null) },
            )
        }
        _quotedMessagesMap.update { current ->
            current - quotedMessageId
        }
    }

    // endregion

    // region PinnedMessages

    /**
     * Adds a pinned message to the current pinned messages list.
     *
     * @param pinnedMessage The pinned message to add.
     */
    fun addPinnedMessage(pinnedMessage: Message) = addPinnedMessages(listOf(pinnedMessage))

    /**
     * Adds pinned messages to the current pinned messages list.
     * When updating an existing pinned message, valid attachment URLs from the old message
     * are preserved to prevent unnecessary image reloads caused by CDN signature changes.
     *
     * @param pinnedMessages The list of pinned messages to add.
     */
    fun addPinnedMessages(pinnedMessages: List<Message>) {
        if (pinnedMessages.isEmpty()) return
        for (pinnedMessage in pinnedMessages) {
            pinnedMessage.poll?.let { registerPollForMessage(it, pinnedMessage.id) }
            pinnedMessage.replyTo?.let { addQuotedMessage(it.id, pinnedMessage.id) }
            pinnedMessage.replyMessageId?.let { addQuotedMessage(it, pinnedMessage.id) }
        }
        _pinnedMessages.update { current ->
            var result = current
            // Upsert sorted each pinned message separately - there is no guarantee that the list is pre-sorted
            for (pinnedMessage in pinnedMessages) {
                result = result.upsertSorted(
                    element = pinnedMessage,
                    idSelector = Message::id,
                    comparator = compareBy { it.pinnedAt },
                    update = { old -> preserveAttachmentUrls(pinnedMessage, old) },
                )
            }
            result
        }
    }

    /**
     * Deletes a pinned message from the current pinned messages list.
     *
     * @param messageId The ID of the pinned message to delete.
     */
    fun deletePinnedMessage(messageId: String) {
        // This method can be called frequently, but rarely updates the state. So do a pre-check for existence.
        _pinnedMessages.update { current ->
            if (current.none { it.id == messageId }) {
                current
            } else {
                current.filterNot { it.id == messageId }
            }
        }
    }

    // endregion

    // region Members

    /**
     * Updates the ban status of a member.
     *
     * @param memberId The ID of the member to update.
     * @param banned `true` if the member is banned, `false` otherwise.
     * @param expiry The expiry date of the ban, or `null` if the ban does not expire.
     * @param shadow `true` if the ban is a shadow ban, `false` otherwise.
     */
    fun updateMemberBan(
        memberId: String?,
        banned: Boolean,
        expiry: Date?,
        shadow: Boolean,
    ) {
        _members.update { current ->
            current.updateIf(
                filter = { it.user.id == memberId },
                update = { it.copy(banned = banned, banExpires = expiry, shadowBanned = shadow) },
            )
        }
    }

    /**
     * Sets the member count, also on the channel data so that [toChannel] reports the same value.
     *
     * @param count The total count of members.
     */
    fun setMemberCount(count: Int) = updateMemberCount { count }

    private fun updateMemberCount(transform: (current: Int) -> Int) {
        val count = _memberCount.updateAndGet(transform)
        _channelData.update { current -> current?.copy(memberCount = count) }
    }

    /**
     * Sets the list of members.
     *
     * @param members The list of members.
     */
    fun setMembers(members: List<Member>) {
        _members.value = members
    }

    /**
     * Adds a [Member] to the channel from the given [MemberAddedEvent].
     *
     * **Important:** Sets [membersCount] from the event when it carries the count. Otherwise increments it if the
     * member wasn't already a member.
     *
     * @param event The [MemberAddedEvent] informing the channel of the new member.
     */
    fun addMember(event: MemberAddedEvent) = addMember(event.member, event.channelMemberCount)

    /**
     * Adds the [member] to the channel.
     *
     * **Important:** Sets [membersCount] to [memberCount] when given. Otherwise increments it if the member wasn't
     * already a member.
     *
     * @param member The member added to the channel.
     * @param memberCount The number of members in the channel after the addition, if known.
     */
    fun addMember(member: Member, memberCount: Int? = null) {
        val isAlreadyMember = _members.value.any { it.getUserId() == member.getUserId() }
        if (!isAlreadyMember) {
            _members.update { current -> current + member }
        }
        updateMemberCount { current -> memberCount ?: if (isAlreadyMember) current else current + 1 }
    }

    /**
     * Removes a [Member] from the channel according the given [MemberRemovedEvent].
     * Removes the member from the list if present (list may be partial - not all members loaded).
     *
     * **Important:** Sets [membersCount] from the event when it carries the count. Otherwise always decrements it,
     * because the member may not be in the partial list.
     *
     * @param event The [MemberRemovedEvent] informing the channel about the member removal.
     */
    fun removeMember(event: MemberRemovedEvent) =
        deleteMember(event.member.getUserId(), event.channelMemberCount)

    /**
     * Removes a [Member] from the channel according the given [NotificationInviteRejectedEvent]. Happens when the user
     * has a pending invite (considered a member), but the invite is rejected.
     * Removes the member from the list if present (list may be partial - not all members loaded).
     * Updates [membersCount] the same way as for a [MemberRemovedEvent].
     *
     * @param event The [NotificationInviteRejectedEvent] informing the channel about the rejected invite.
     */
    fun removeMember(event: NotificationInviteRejectedEvent) =
        deleteMember(event.member.getUserId(), event.channelMemberCount)

    /**
     * Upserts a single member into the current state.
     *
     * **Important:** It wouldn't increment the [membersCount], only adds the newly acquired member of the channel.
     *
     * @param member The member to upsert.
     */
    fun upsertMember(member: Member) {
        upsertMembers(listOf(member))
    }

    /**
     * Upserts the list of members into the current state.
     *
     * **Important:** It wouldn't increment the [membersCount], only adds the newly acquired members of the channel.
     *
     * @param members The list of members to upsert.
     */
    fun upsertMembers(members: List<Member>) {
        _members.update { current ->
            val merged = current.associateBy(Member::getUserId).toMutableMap()
            merged += members.associateBy(Member::getUserId)
            merged.values.toList()
        }
    }

    /**
     * Refreshes the [Message.member] snapshot carried by the messages the [member] authored.
     *
     * The backend does not emit `message.updated` when a membership changes, so without this the snapshot stored on
     * already delivered messages would stay stale until they are fetched again.
     *
     * @param member The member whose messages should be refreshed.
     */
    fun updateMessagesMemberInfo(member: Member) {
        val userId = member.getUserId()
        val memberInfo = member.toMemberInfo()
        val isOutdated = { message: Message -> message.hasOutdatedMemberInfo(userId, memberInfo) }
        val refresh = { message: Message -> message.withRefreshedMemberInfo(userId, memberInfo) }
        _messages.update { it.updateIf(isOutdated, refresh) }
        _cachedLatestMessages.update { it.updateIf(isOutdated, refresh) }
        _pinnedMessages.update { it.updateIf(isOutdated, refresh) }
    }

    // endregion

    // region Membership

    /**
     * Sets the membership of the channel (relation between the current user and the channel).
     *
     * @param membership The membership to set.
     */
    fun setMembership(membership: Member) {
        updateChannelData { current ->
            current?.copy(membership = membership)
        }
    }

    /**
     * Removes the membership of the channel (relation between the current user and the channel).
     */
    fun deleteMembership() {
        updateChannelData { current ->
            current?.copy(membership = null)
        }
    }

    // endregion

    // region Watchers

    /**
     * Sets the list of watchers and the watcher count.
     *
     * @param watchers The list of watchers (may not contain all watchers).
     * @param watcherCount The total count of watchers.
     */
    fun setWatchers(watchers: List<User>, watcherCount: Int) {
        _watchers.value = watchers
        _watcherCount.value = max(0, watcherCount)
    }

    /**
     * Adds a watcher from a [UserStartWatchingEvent].
     *
     * @param event The event containing the watcher information.
     */
    fun addWatcher(event: UserStartWatchingEvent) {
        upsertWatchers(listOf(event.user), event.watcherCount)
    }

    /**
     * Removes a watcher from a [UserStopWatchingEvent].
     *
     * @param event The event containing the watcher information.
     */
    fun removeWatcher(event: UserStopWatchingEvent) {
        _watchers.update { current ->
            current.filterNot { it.id == event.user.id }
        }
        _watcherCount.value = max(0, event.watcherCount)
    }

    /**
     * Upserts the list of watchers and updates the watcher count.
     *
     * @param watchers The list of watchers to upsert.
     * @param watcherCount The total count of watchers.
     */
    fun upsertWatchers(watchers: List<User>, watcherCount: Int) {
        _watchers.update { current ->
            val merged = current.associateBy { it.id }.toMutableMap()
            for (watcher in watchers) {
                merged[watcher.id] = watcher
            }
            merged.values.sortedBy(User::createdAt)
        }
        _watcherCount.update { max(0, watcherCount) }
    }

    // endregion

    // region Polls

    /**
     * Retrieves a poll by its ID.
     *
     * @param id The ID of the poll to retrieve.
     * @return The [Poll] if found, or null if not found.
     */
    fun getPoll(id: String): Poll? {
        return polls[id]
    }

    /**
     * Upserts a poll into the current state.
     *
     * @param poll The poll to upsert.
     */
    fun upsertPoll(poll: Poll) {
        polls[poll.id] = poll
        // Update the poll in associated messages
        val messageIds = messagesWithPolls[poll.id].orEmpty()
        for (messageId in messageIds) {
            val message = getMessageById(messageId)
            if (message != null) {
                val updatedMessage = message.copy(poll = poll)
                updateMessage(updatedMessage)
            }
        }
    }

    /**
     * Deletes a poll from the current state.
     *
     * @param poll The poll to delete.
     */
    fun deletePoll(poll: Poll) {
        polls.remove(poll.id)
        // Remove the poll from associated messages
        val messageIds = messagesWithPolls.remove(poll.id).orEmpty()
        for (messageId in messageIds) {
            val message = getMessageById(messageId)
            if (message != null) {
                val updatedMessage = message.copy(poll = null)
                updateMessage(updatedMessage)
            }
        }
    }

    // endregion

    // region ReadReceipts

    /**
     * Updates the read state for a single user.
     *
     * @param read The read state for a user.
     */
    fun updateRead(read: ChannelUserRead) {
        updateReads(listOf(read))
    }

    /**
     * Updates the read states for the channel. For the current user, the incoming read is reconciled
     * with the local one by [mergeCurrentUserRead] (a locally tracked read is preserved).
     *
     * @param reads The list of [ChannelUserRead] states to update.
     * @param fromServer True when [reads] come with the channel data of a server response, whose current user count
     * covers every message up to the read's [ChannelUserRead.lastReceivedEventDate].
     */
    fun updateReads(reads: List<ChannelUserRead>, fromServer: Boolean = false) {
        val currentUserId = currentUser.value?.id
        val incomingCurrentUserRead = reads.firstOrNull { it.getUserId() == currentUserId }
        if (incomingCurrentUserRead != null) {
            clearedUnread.set(0)
            if (fromServer && !isReadTrackedLocally) coverUnreadUntil(incomingCurrentUserRead.lastReceivedEventDate)
        }
        val before = read.value?.unreadMessages
        // Merge inside the update, against the live map, so a concurrent increment is not lost to a
        // pre-increment snapshot.
        _reads.update { current ->
            val merged = reads.associateBy(ChannelUserRead::getUserId).mapValues { (userId, serverRead) ->
                val localRead = current[userId]
                if (userId == currentUserId && localRead != null) {
                    mergeCurrentUserRead(localRead, serverRead)
                } else {
                    serverRead
                }
            }
            current + merged
        }
        val after = read.value?.unreadMessages
        if (before != after) {
            val incoming = incomingCurrentUserRead?.unreadMessages
            logger.d { "[updateReads] cid: $cid; unreadMessages: $before -> $after; incoming: $incoming" }
        }
    }

    private fun coverUnreadUntil(date: Date) {
        serverReadCoveredUntil.updateAndGet { current -> if (current == null || date.after(current)) date else current }
    }

    /**
     * Adds back the unread count the last tracked [markRead] cleared, when its mark read request failed. Nothing is
     * added once a read from the server was applied since: that read already has the count.
     *
     * @return True if a count was added back.
     */
    fun restoreClearedUnread(): Boolean {
        val cleared = clearedUnread.getAndSet(0)
        val userId = currentUser.value?.id
        if (cleared == 0 || userId == null) return false
        var restored = false
        _reads.update { current ->
            val read = current[userId] ?: return@update current.also { restored = false }
            restored = true
            current + (userId to read.copy(unreadMessages = read.unreadMessages + cleared))
        }
        return restored
    }

    /**
     * Replaces the read state of [read]'s user with no arbitration against the local one.
     *
     * For read states the server reports explicitly, where the reported position and count are
     * the truth even when the position moves backwards, as a mark unread does. [updateReads]
     * cannot be used for those, because it protects the local count against stale payloads.
     */
    fun replaceRead(read: ChannelUserRead) {
        if (read.getUserId() == currentUser.value?.id) clearedUnread.set(0)
        val previous = _reads.value[read.getUserId()]?.unreadMessages
        logger.d { "[replaceRead] cid: $cid; unreadMessages: $previous -> ${read.unreadMessages}" }
        _reads.update { current -> current + (read.getUserId() to read) }
    }

    /**
     * Clears the current user's whole-channel unread mark, as the server does when the user acts in the channel.
     */
    fun clearSoftUnread() {
        val userId = currentUser.value?.id ?: return
        _reads.update { current ->
            val read = current[userId]
            if (read?.softUnread == true) current + (userId to read.copy(softUnread = false)) else current
        }
    }

    /**
     * Updates the reads state for the current user based on a received event.
     * Handles `message.new` and `notification.message_new` events.
     *
     * @param eventReceivedDate The date when the event was received.
     * @param message The new message that triggered the event.
     */
    fun updateCurrentUserRead(eventReceivedDate: Date, message: Message) {
        // The user's own message clears the whole-channel unread mark, as on the server. It is usually in the state
        // already, as a message sent from this device, so this runs before the checks below.
        if (message.user.id == currentUser.value?.id) clearSoftUnread()
        // Skip update if the message was already processed
        if (processedMessageIds[message.id] == true) {
            logUnreadCountSkip(message, "already processed")
            return
        }
        // Skip messages already in the channel state - e.g. a sync-replayed event after a restart,
        // when the in-memory processed cache is empty
        if (getMessageById(message.id) != null) {
            logUnreadCountSkip(message, "already in state")
            processedMessageIds.put(message.id, true)
            return
        }
        val currentRead = read.value
        val skipReason = unreadCountSkipReason(currentRead, message)
        if (skipReason != null) {
            logUnreadCountSkip(message, skipReason)
            processedMessageIds.put(message.id, true)
            return
        }
        incrementUnreadCount(currentRead, eventReceivedDate)
        processedMessageIds.put(message.id, true)
    }

    private fun isCoveredByServerRead(message: Message): Boolean {
        val coveredUntil = serverReadCoveredUntil.get() ?: return false
        val createdAt = message.createdAt ?: return false
        return !createdAt.after(coveredUntil)
    }

    private fun logUnreadCountSkip(message: Message, reason: String) {
        logger.v { "[updateCurrentUserRead] cid: $cid, skipping ${message.id}: $reason" }
    }

    private val isReadTrackedLocally: Boolean
        get() = isLocalUnreadCountEnabled && !channelConfig.value.readEventsEnabled

    /**
     * Increments the current user's unread count, creating a read for a locally tracked channel
     * that has none yet. Upserted directly, bypassing the [updateReads] merge, which is for server
     * data. The read-modify-write is atomic so a burst of events cannot lose an increment, and the
     * clock only moves forward, so an out of order event cannot regress it.
     */
    private fun incrementUnreadCount(currentRead: ChannelUserRead?, eventReceivedDate: Date) {
        val user = currentUser.value ?: return
        if (currentRead == null && !isReadTrackedLocally) return
        val userId = currentRead?.getUserId() ?: user.id
        _reads.update { current ->
            val existing = current[userId] ?: currentRead ?: ChannelUserRead(
                user = user,
                lastReceivedEventDate = eventReceivedDate,
                unreadMessages = 0,
                // lastRead/lastReadMessageId are unset: there is no server read to anchor them to.
                lastRead = Date(0),
                lastReadMessageId = null,
            )
            current + (
                userId to existing.copy(
                    lastReceivedEventDate = maxOf(existing.lastReceivedEventDate, eventReceivedDate),
                    unreadMessages = existing.unreadMessages.inc(),
                    softUnread = false,
                )
                )
        }
        logger.v { "[incrementUnreadCount] cid: $cid, unreadMessages: ${read.value?.unreadMessages}" }
    }

    /**
     * Why [message] does not increment the current user's unread count, or `null` when it does.
     *
     * The returned reason is logged, so a wrong count can be traced to the exact condition that
     * suppressed it.
     */
    private fun unreadCountSkipReason(currentRead: ChannelUserRead?, message: Message): String? = when {
        muted.value -> "channel is muted"
        message.parentId != null && !message.showInChannel -> "thread reply not shown in channel"
        message.user.id == currentUser.value?.id -> "own message"
        mutedUsers.value.any { it.target?.id == message.user.id } -> "author is muted"
        message.shadowed -> "message is shadowed"
        message.silent -> "message is silent"
        // The read dates only advance with server-confirmed values, so a replayed event for a
        // message older than the last read must not count again.
        currentRead != null && !message.getCreatedAtOrDefault(Date()).after(currentRead.lastRead) ->
            "already read: createdAt(${message.createdAt}) <= lastRead(${currentRead.lastRead})"
        // A server read counts every message up to the channel's last message, including ones a short
        // message limit left out of the state, so an event for one of them must not count again.
        isCoveredByServerRead(message) ->
            "already counted by the server: createdAt(${message.createdAt}) <= ${serverReadCoveredUntil.get()}"
        else -> null
    }

    /**
     * Marks the channel as read for the current user and returns how the request was handled:
     * remotely, on-device (read events disabled + local tracking enabled), or not at all.
     *
     * @param restoreOnFailure True to keep the unread count cleared for the remote request, so
     * [restoreClearedUnread] can add it back if the request fails.
     */
    fun markRead(restoreOnFailure: Boolean = false): MarkReadResult {
        if (restoreOnFailure) clearedUnread.set(0)
        if (!channelConfig.value.readEventsEnabled) {
            if (!isLocalUnreadCountEnabled) {
                // Ignore request, `read_events = false`
                return MarkReadResult.NotNeeded
            }
            markReadLocally()
            return MarkReadResult.HandledLocally
        }
        val lastMessage = _messages.value.lastOrNull()
        if (lastMessage == null) {
            // No messages in the channel, nothing to mark as read
            return MarkReadResult.RemoteRequired
        }
        val currentUserRead = read.value
        if (currentUserRead == null) {
            // No read state for current user, but we can still mark the channel as read, and create a new read state
            // later when we receive the updated read state from the backend
            return MarkReadResult.RemoteRequired
        }
        // A whole-channel unread mark needs the request too. It is left for the server's mark read to clear, so a
        // failed request keeps it.
        return if (lastMessage.id != currentUserRead.lastReadMessageId || currentUserRead.softUnread) {
            // Zero the count optimistically, but leave the read dates untouched: they stay
            // anchored to what the server confirmed, and the server's own message.read echo
            // advances them. Stamping them with the newest loaded message's date here made
            // messages that were still queued behind this call count as already seen.
            // Zero the live read, not the snapshot, so a concurrent write is not overwritten.
            var cleared = 0
            _reads.update { current ->
                val latest = current[currentUserRead.getUserId()] ?: currentUserRead
                cleared = latest.unreadMessages
                current + (latest.getUserId() to latest.copy(unreadMessages = 0))
            }
            if (restoreOnFailure) clearedUnread.set(cleared)
            MarkReadResult.RemoteRequired
        } else {
            // Already marked up to the latest message
            MarkReadResult.NotNeeded
        }
    }

    /**
     * Resets the current user's unread count on-device, advancing the read state (including
     * [ChannelUserRead.lastReadMessageId], which the remote path leaves to the server).
     */
    private fun markReadLocally() {
        val currentUserRead = read.value ?: return
        val lastMessage = _messages.value.lastOrNull()
        // Read strictly past the last message (not exactly its createdAt), mirroring the server's
        // mark-read. An exact match would make the message list treat the user's next own message as
        // a "mark as unread" and show a spurious 0-count separator.
        val lastMessageAt = lastMessage?.getCreatedAtOrDefault(Date()) ?: Date(0)
        val readDate = Date(lastMessageAt.time + 1)
        val updatedRead = currentUserRead.copy(
            lastReceivedEventDate = maxOf(currentUserRead.lastReceivedEventDate, readDate),
            lastRead = readDate,
            lastReadMessageId = lastMessage?.id ?: currentUserRead.lastReadMessageId,
            unreadMessages = 0,
        )
        logger.v { "[markReadLocally] cid: $cid, lastRead: ${updatedRead.lastRead}" }
        _reads.update { current ->
            current + (updatedRead.getUserId() to updatedRead)
        }
    }

    /**
     * Removes the read state of the given user, so they no longer count as a reader of the channel.
     *
     * @param userId The id of the user whose read state should be removed.
     */
    fun removeRead(userId: UserId) {
        _reads.update { current -> current - userId }
    }

    /**
     * Updates the delivered status for a user's read state.
     *
     * @param read The [ChannelUserRead] containing the delivered status to update.
     */
    fun updateDelivered(read: ChannelUserRead) {
        val updatedRead = _reads.value[read.user.id]?.copy(
            // Update only relevant fields
            user = read.user,
            lastReceivedEventDate = read.lastReceivedEventDate,
            lastDeliveredAt = read.lastDeliveredAt,
            lastDeliveredMessageId = read.lastDeliveredMessageId,
        ) ?: read
        _reads.update { current ->
            current + (updatedRead.user.id to updatedRead)
        }
    }

    // endregion

    // region ChannelData

    /**
     * Updates the channel data using the provided update function.
     *
     * @param update A function that takes the current [ChannelData] and returns the updated [ChannelData].
     */
    fun updateChannelData(update: (ChannelData?) -> ChannelData?) {
        _channelData.update { current -> update(current) }
    }

    /**
     * Updates the channel data based on a [HasChannel] event.
     *
     * @param event The event containing the channel information.
     */
    fun updateChannelData(event: HasChannel) {
        updateChannelData { current ->
            event.channel.toChannelData().let { newData ->
                current?.mergeFromEvent(newData) ?: newData
            }
        }
    }

    /**
     * Marks the first load of the channel as in progress. Does nothing once the channel has data, so refreshing a
     * loaded channel never replaces its content with a loading state.
     */
    fun setLoadingIfEmpty() {
        if (_channelData.value == null) _loadingFirstPage.value = true
    }

    /**
     * Ends the first load, once channel data arrived or the query failed.
     */
    fun endFirstPageLoad() {
        _loadingFirstPage.value = false
    }

    /**
     * Sets whether a server response was applied since the channel was last watched.
     */
    fun setLoadedFromServer(loaded: Boolean) {
        _loadedFromServer.value = loaded
    }

    /**
     * Sets whether the channel is hidden.
     *
     * @param hidden `true` if the channel is hidden, `false` otherwise.
     */
    fun setHidden(hidden: Boolean) {
        _hidden.value = hidden
    }

    /**
     * Sets whether the channel is muted.
     *
     * @param muted `true` if the channel is muted, `false` otherwise.
     */
    fun setMuted(muted: Boolean) {
        _muted.value = muted
    }

    /**
     * Sets the push notification preference for the channel.
     *
     * @param preference The [PushPreference] to set.
     */
    fun setPushPreference(preference: PushPreference) {
        updateChannelData { current ->
            current?.copy(pushPreference = preference)
        }
    }

    /**
     * Sets the message count in the channel data.
     *
     * @param count The new message count to set.
     */
    fun setMessageCount(count: Int) {
        updateChannelData { current ->
            current?.copy(messageCount = count)
        }
    }

    /**
     * Updates the channel `lastMessageAt` with the new [message].
     *
     * @param message The [Message] to use to update the channel `lastMessageAt` property.
     */
    fun updateLastMessageAt(message: Message) {
        val skipSystemMsg = _channelConfig.value.skipLastMsgUpdateForSystemMsgs
        updateChannelData { channelData ->
            val newLastMessageAt = calculateNewLastMessageAt(
                message = message,
                currentLastMessageAt = channelData?.lastMessageAt,
                skipLastMsgUpdateForSystemMsgs = skipSystemMsg,
            )
            if (newLastMessageAt != channelData?.lastMessageAt) {
                channelData?.copy(lastMessageAt = newLastMessageAt)
            } else {
                channelData
            }
        }
    }

    /**
     * Marks the channel as deleted by setting the [deletedAt] timestamp.
     *
     * @param deletedAt The timestamp when the channel was deleted.
     */
    fun deleteChannel(deletedAt: Date) {
        updateChannelData { current ->
            // The deletion can arrive before the channel data is loaded, and it has to be recorded anyway.
            (current ?: ChannelData(type = channelType, id = channelId)).copy(deletedAt = deletedAt)
        }
    }

    // endregion

    // region ChannelConfig

    /**
     * Sets the channel configuration.
     *
     * @param config The new [Config] to set.
     */
    fun setChannelConfig(config: Config) {
        _channelConfig.value = config
        val enabled = config.markMessagesPending
        if (!enabled) _pendingMessages.value = emptyList()
        _pendingEnabled.value = enabled
    }

    // endregion

    // region Users

    /**
     * Updates the user presence information across all relevant state (members, watchers, messages, channel data).
     *
     * @param user The [User] with updated presence information.
     */
    fun upsertUserPresence(user: User) {
        // Update members state
        _members.update { current ->
            current.updateIf(
                filter = { member -> member.getUserId() == user.id },
                update = { member -> member.copy(user = user) },
            )
        }

        // Update watchers state
        _watchers.update { current ->
            current.updateIf(
                filter = { watcher -> watcher.id == user.id },
                update = { _ -> user },
            )
        }

        // Update channel data createdBy and truncatedBy if needed
        _channelData.update { it?.updateUsers(mapOf(user.id to user)) }

        // Update messages state
        _messages.update { current ->
            current.updateIf(
                filter = { message -> message.user.id == user.id },
                update = { message -> message.copy(user = user) },
            )
        }
        _cachedLatestMessages.update { current ->
            current.updateIf(
                filter = { message -> message.user.id == user.id },
                update = { message -> message.copy(user = user) },
            )
        }
        _pinnedMessages.update { current ->
            current.updateIf(
                filter = { message -> message.user.id == user.id },
                update = { message -> message.copy(user = user) },
            )
        }
    }

    // endregion

    // region Typing

    /**
     * Sets the typing state for a user.
     *
     * @param typingEvent The [TypingEvent] to set.
     */
    fun setTyping(typingEvent: TypingEvent) {
        _typing.value = typingEvent
    }

    /**
     * Retrieves the last start typing event date.
     *
     * @return The [Date] of the last start typing event, or null if not set.
     */
    fun getLastStartTypingEvent(): Date? {
        return lastStartTypingEvent
    }

    /**
     * Sets the last start typing event date.
     *
     * @param date The [Date] to set as the last start typing event.
     */
    fun setLastStartTypingEvent(date: Date?) {
        lastStartTypingEvent = date
    }

    /**
     * Sets the keystroke parent message ID.
     *
     * @param messageId The parent message ID to set for keystrokes.
     */
    fun setKeystrokeParentMessageId(messageId: String?) {
        keystrokeParentMessageId = messageId
    }

    // endregion

    // region NonChannelStates

    /**
     * Trims messages from the oldest end if the limit is exceeded.
     * Call after loading newer messages or receiving new messages via WebSocket while at the end of the list.
     *
     * When trimming occurs:
     * - [endOfOlderMessages] is set to `false` since the oldest messages are no longer available.
     */
    fun trimOldestMessages() {
        applyMessageLimitIfNeeded(TrimDirection.FROM_OLDEST)
    }

    /**
     * Trims messages from the newest end if the limit is exceeded.
     * Call after loading older messages.
     *
     * When trimming occurs:
     * - [endOfNewerMessages] is set to `false` since the newest messages are no longer available.
     * - [insideSearch] is set to `true` since we're no longer viewing the latest messages.
     * - The current messages are cached before trimming to preserve them for later retrieval.
     */
    fun trimNewestMessages() {
        applyMessageLimitIfNeeded(TrimDirection.FROM_NEWEST)
    }

    /**
     * Applies the message limit by trimming messages from the specified direction.
     * Updates pagination flags accordingly.
     *
     * @param direction The direction from which to trim messages.
     */
    private fun applyMessageLimitIfNeeded(direction: TrimDirection) {
        val limit = messageLimit ?: return
        val currentSize = _messages.value.size
        if (currentSize <= limit + TRIM_BUFFER) return

        when (direction) {
            TrimDirection.FROM_OLDEST -> {
                _messages.update { it.takeLast(limit) }
                paginationManager.setEndOfOlderMessages(false)
                paginationManager.setOldestMessage(_messages.value.firstOrNull())
            }

            TrimDirection.FROM_NEWEST -> {
                // Cache the latest messages before trimming to preserve them for later
                cacheLatestMessages()
                _messages.update { it.take(limit) }
                paginationManager.setEndOfNewerMessages(false)
                paginationManager.setNewestMessage(_messages.value.lastOrNull())
                _insideSearch.value = true
            }
        }
    }

    /**
     * Sets whether the loading of the channel resulted in a error, and a recovery is needed.
     *
     * @param recoveryNeeded `true` if recovery is needed, `false` otherwise.
     */
    fun setRecoveryNeeded(recoveryNeeded: Boolean) {
        _recoveryNeeded = recoveryNeeded
    }

    /**
     * Sets whether the user is inside a search context in the channel.
     * IMPORTANT: InsideSearch means that the channel has loaded messages around a given message ID, and not the regular
     * latest messages.
     *
     * @param insideSearch `true` if inside search, `false` otherwise.
     */
    fun setInsideSearch(insideSearch: Boolean) {
        _insideSearch.value = insideSearch
    }

    /**
     * Caches the latest messages for the channel.
     * Call when calling `Jump to message` to preserve the current latest messages.
     * Only the last [CACHED_LATEST_MESSAGES_LIMIT] messages are cached to prevent unbounded memory growth.
     */
    fun cacheLatestMessages() {
        _cachedLatestMessages.value = _messages.value.takeLast(CACHED_LATEST_MESSAGES_LIMIT)
    }

    /**
     * Clears the cached latest messages for the channel.
     * Call when loading the latest messages again.
     */
    fun clearCachedLatestMessages() {
        _cachedLatestMessages.value = emptyList()
    }

    /**
     * Merges [messages] into the cached latest messages, replacing any existing entry
     * with the same id and capping the list at [CACHED_LATEST_MESSAGES_LIMIT].
     *
     * Called during reconnection to refresh the "jump to latest" cache with the server's
     * current latest page without disturbing the user's active scroll position.
     *
     * @param messages The list of messages to merge.
     * @param preserveAttachmentUrls When `true`, valid attachment URLs from existing cached messages are
     * preserved to prevent unnecessary image reloads caused by CDN signature changes. Defaults to `false`;
     * set to `true` for reconnection/sync paths where messages may overlap.
     */
    fun upsertCachedLatestMessages(messages: List<Message>, preserveAttachmentUrls: Boolean = false) {
        if (messages.isEmpty()) return
        val messagesToUpsert = messages.filterNot { shouldIgnoreUpsertion(it) }
        if (messagesToUpsert.isEmpty()) return
        _cachedLatestMessages.update { current ->
            val enriched = if (preserveAttachmentUrls) {
                preserveAttachmentUrls(messagesToUpsert, current)
            } else {
                messagesToUpsert
            }
            current.mergeSorted(
                other = enriched,
                idSelector = Message::id,
                comparator = MESSAGE_COMPARATOR,
            ).takeLast(CACHED_LATEST_MESSAGES_LIMIT)
        }
    }

    // endregion

    // region Destroy

    /**
     * Resets all state to default/empty values.
     * This clears the data held by the channel state without nullifying the flows themselves,
     * allowing collectors to continue receiving (empty) updates until they are cancelled.
     */
    fun destroy() {
        // Messages
        _repliedMessage.value = null
        _quotedMessagesMap.value = emptyMap()
        _messages.value = emptyList()
        _lastSentThreadReplyDate.value = null
        _pendingMessages.value = emptyList()
        _pendingEnabled.value = false
        _cachedLatestMessages.value = emptyList()
        _pinnedMessages.value = emptyList()

        // Watchers
        _watcherCount.value = 0
        _watchers.value = emptyList()

        // Typing events
        _typing.value = TypingEvent(channelId, emptyList())

        // Read state
        _reads.value = emptyMap()

        // Members
        _memberCount.value = 0
        _members.value = emptyList()

        // Channel data
        _channelData.value = null
        _hidden.value = false
        _muted.value = false
        _channelConfig.value = Config()

        // Non-channel states
        paginationManager.reset()
        _recoveryNeeded = false
        _insideSearch.value = false
        lastStartTypingEvent = null
        keystrokeParentMessageId = null

        // Clear non-StateFlow mutable state
        messagesWithPolls.clear()
        polls.clear()
        processedMessageIds.evictAll()
        serverReadCoveredUntil.set(null)
    }

    // endregion

    private fun shouldIgnoreUpsertion(message: Message): Boolean {
        // Skip messages from other shadow banned users
        val isFromCurrentUser = message.user.id == currentUser.value?.id
        val isFromShadowBannedUser = message.shadowed
        if (!isFromCurrentUser && isFromShadowBannedUser) {
            return true
        }
        // Skip thread replies that are not shown in channel
        // Note: If we add `threads` handling directly in the channel state,
        // we would need to handle them separately
        val isThreadReply = message.parentId != null
        val isShownInChannel = message.showInChannel
        if (isThreadReply && !isShownInChannel) {
            return true
        }
        return false
    }

    private fun registerPollForMessage(poll: Poll, messageId: String) {
        polls[poll.id] = poll
        val currentSet = messagesWithPolls[poll.id].orEmpty()
        messagesWithPolls[poll.id] = currentSet + messageId
    }

    /**
     * Combines the read the server sent with the one tracked locally for the current user. A server
     * read's unread count can be stale, so the read position (how far the user has read) decides
     * which count to keep.
     */
    private fun mergeCurrentUserRead(
        localRead: ChannelUserRead,
        serverRead: ChannelUserRead,
    ): ChannelUserRead {
        if (isReadTrackedLocally) {
            // Locally tracked reads must never be overwritten by server data. A recency check is not
            // enough: server reads carry lastReceivedEventDate = last_message_at, tying the local value.
            if (localRead.unreadMessages != serverRead.unreadMessages) {
                logger.d {
                    "[updateReads] preserving locally tracked read, " +
                        "local.unreadMessages=${localRead.unreadMessages}, " +
                        "server.unreadMessages=${serverRead.unreadMessages}"
                }
            }
            return localRead.copy(
                user = serverRead.user,
                lastDeliveredAt = serverRead.lastDeliveredAt ?: localRead.lastDeliveredAt,
                lastDeliveredMessageId = serverRead.lastDeliveredMessageId ?: localRead.lastDeliveredMessageId,
            )
        }
        if (serverRead.lastRead.after(localRead.lastRead)) {
            // The server is further ahead: the user read the channel elsewhere, so its read is correct.
            return serverRead
        }
        // Same or older position: we can't tell a stale count (e.g. an old channel-list copy) from a
        // correct one, so bias to the higher value. The bug this guards against is the count settling
        // too low and never recovering, so never shrinking here is the safer error.
        val unreadMessages = maxOf(localRead.unreadMessages, serverRead.unreadMessages)
        return localRead.copy(
            // A whole-channel mark leaves the read position as it is, so only the server knows it: a stored mark
            // that was cleared elsewhere must not survive. A channel never has both a mark and a count.
            softUnread = serverRead.softUnread && unreadMessages == 0,
            user = serverRead.user,
            lastRead = maxOf(localRead.lastRead, serverRead.lastRead),
            lastReadMessageId = serverRead.lastReadMessageId ?: localRead.lastReadMessageId,
            lastDeliveredAt = serverRead.lastDeliveredAt ?: localRead.lastDeliveredAt,
            lastDeliveredMessageId = serverRead.lastDeliveredMessageId ?: localRead.lastDeliveredMessageId,
            unreadMessages = unreadMessages,
        )
    }

    private fun deleteMember(memberId: String, memberCount: Int?) {
        _members.update { current ->
            current.filter { it.getUserId() != memberId }
        }
        updateMemberCount { current -> memberCount ?: max(0, current - 1) }
    }

    /**
     * Specifies the direction from which messages should be trimmed when the limit is exceeded.
     */
    private enum class TrimDirection {
        /** Trim oldest messages (beginning of the sorted list). */
        FROM_OLDEST,

        /** Trim newest messages (end of the sorted list). */
        FROM_NEWEST,
    }

    /**
     * Preserves valid attachment URLs from [oldMessage] onto [newMessage].
     * Prevents unnecessary image reloads when the backend delivers events with different CDN signatures.
     */
    private fun preserveAttachmentUrls(newMessage: Message, oldMessage: Message): Message =
        attachmentUrlValidator.updateValidAttachmentsUrl(newMessage, oldMessage)

    /**
     * Preserves valid attachment URLs for a batch of messages.
     * Builds a lookup map from [oldMessages] and enriches each message in [newMessages].
     */
    private fun preserveAttachmentUrls(
        newMessages: List<Message>,
        oldMessages: List<Message>,
    ): List<Message> {
        val oldById = oldMessages.associateBy(Message::id)
        return attachmentUrlValidator.updateValidAttachmentsUrl(newMessages, oldById)
    }

    private companion object {
        /** Distinguishes instances of the same channel in the logs. */
        private val seqGenerator = AtomicInteger()

        /**
         * Hard limit for cached latest messages to prevent unbounded memory growth while in search mode.
         * When the user is viewing messages around a specific message (e.g., from a deep link or search),
         * new incoming messages are cached here. This limit ensures memory usage stays bounded even if
         * the user remains in search mode for an extended period in an active channel.
         */
        private const val CACHED_LATEST_MESSAGES_LIMIT = 25

        /**
         * Buffer to avoid trimming too frequently. Messages are only trimmed when the count exceeds
         * [messageLimit] + [TRIM_BUFFER].
         */
        private const val TRIM_BUFFER = 30

        /**
         * Comparator for sorting messages by creation date (ascending).
         * Used for maintaining sorted order in message lists.
         */
        private val MESSAGE_COMPARATOR: Comparator<Message> = compareBy { it.getCreatedAtOrNull() }
    }
}
