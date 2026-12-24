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

import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.extensions.getCreatedAtOrDefault
import io.getstream.chat.android.client.extensions.getCreatedAtOrNull
import io.getstream.chat.android.client.extensions.internal.afterTruncationAt
import io.getstream.chat.android.client.extensions.internal.hasOutdatedMemberInfo
import io.getstream.chat.android.client.extensions.internal.remainingMessageIdsAfterTruncationAt
import io.getstream.chat.android.client.extensions.internal.survivesTruncationAt
import io.getstream.chat.android.client.extensions.internal.toMemberInfo
import io.getstream.chat.android.client.extensions.internal.updateUsers
import io.getstream.chat.android.client.extensions.internal.wasCreatedAfter
import io.getstream.chat.android.client.extensions.internal.withRefreshedMemberInfo
import io.getstream.chat.android.client.extensions.syncUnreadCountWithReads
import io.getstream.chat.android.client.internal.state.utils.internal.combineStates
import io.getstream.chat.android.client.internal.state.utils.internal.mapState
import io.getstream.chat.android.client.utils.message.isDeleted
import io.getstream.chat.android.client.utils.message.isPinned
import io.getstream.chat.android.extensions.lastMessageAt
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelData
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessagesState
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.TypingEvent
import io.getstream.chat.android.models.User
import io.getstream.log.taggedLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger

@Suppress("TooManyFunctions", "LongParameterList")
/**
 * State container with mutable data of a channel.
 *
 * @property channelType The type of the channel.
 * @property channelId The ID of the channel.
 * @property userFlow State flow providing the user once it is set.
 * @property latestUsers Flow holding the latest updated users.
 * @property activeLiveLocations Flow holding the latest live locations.
 * @property baseMessageLimit The initial limit specifying how many of the latest messages should be kept in memory. If
 * provided, the [ChannelStateLegacyImpl] will try to keep the number of messages in memory below this limit. Inserting
 * new messages in the channel (ex. from `message.new` event) will remove the oldest messages if the limit is exceeded.
 * When older messages are loaded (ex. by scrolling upwards), the limit is increased by a factor of [LIMIT_MULTIPLIER]
 * if the number of messages in the channel exceeds the limit. This ensures that the channel limit is not exceeded when
 * loading older messages. However, this means that the [baseMessageLimit] is not guaranteed to be the maximum number of
 * messages in the channel.
 * @property now Function providing the current time in milliseconds. Used to determine if a message is pinned or not.
 */
internal class ChannelStateLegacyImpl(
    override val channelType: String,
    override val channelId: String,
    private val userFlow: StateFlow<User?>,
    latestUsers: StateFlow<Map<String, User>>,
    activeLiveLocations: StateFlow<List<Location>>,
    channelMutes: StateFlow<List<ChannelMute>> = MutableStateFlow(emptyList()),
    private val scheduledMessages: StateFlow<List<ScheduledMessage>> = MutableStateFlow(emptyList()),
    val baseMessageLimit: Int?,
    val isLocalUnreadCountEnabled: Boolean = false,
    override val typing: StateFlow<TypingEvent> = MutableStateFlow(TypingEvent(channelId, emptyList())),
    private val now: () -> Long,
) : ChannelState {

    override val cid: String = "%s:%s".format(channelType, channelId)

    private val seq = seqGenerator.incrementAndGet()
    private val logger by taggedLogger("Chat:ChannelState-$seq")

    private var messageLimit: Int? = baseMessageLimit

    private var _messages: MutableStateFlow<Map<String, Message>>? = MutableStateFlow(emptyMap())

    /**
     * Tracks the creation date of the current user's most recent thread-only reply. Thread-only
     * replies are excluded from the visible [messages] list, so the cooldown derivation tracks them
     * here separately.
     */
    private val _lastSentThreadReplyDate = MutableStateFlow<Date?>(null)
    private var _pinnedMessages: MutableStateFlow<Map<String, Message>>? = MutableStateFlow(emptyMap())
    private var _rawReads: MutableStateFlow<Map<String, ChannelUserRead>>? = MutableStateFlow(emptyMap())
    private val clearedUnread = AtomicInteger(0)
    private var rawReads: StateFlow<Map<String, ChannelUserRead>> = _rawReads!!
    private var _members: MutableStateFlow<Map<String, Member>>? = MutableStateFlow(emptyMap())
    private var _watchers: MutableStateFlow<Map<String, User>>? = MutableStateFlow(emptyMap())
    private var _watcherCount: MutableStateFlow<Int>? = MutableStateFlow(0)
    private var _endOfNewerMessages: MutableStateFlow<Boolean>? = MutableStateFlow(true)
    private var _endOfOlderMessages: MutableStateFlow<Boolean>? = MutableStateFlow(false)
    private var _loading: MutableStateFlow<Boolean>? = MutableStateFlow(false)
    private val _loadedFromServer = MutableStateFlow(false)
    private var _hidden: MutableStateFlow<Boolean>? = MutableStateFlow(false)
    private var _channelData: MutableStateFlow<ChannelData?>? = MutableStateFlow(null)
    private var _repliedMessage: MutableStateFlow<Message?>? = MutableStateFlow(null)
    private var _quotedMessagesMap: MutableStateFlow<MutableMap<String, List<String>>>? =
        MutableStateFlow(mutableMapOf())
    private var _membersCount: MutableStateFlow<Int>? = MutableStateFlow(0)
    private var _insideSearch: MutableStateFlow<Boolean>? = MutableStateFlow(false)
    private var _loadingOlderMessages: MutableStateFlow<Boolean>? = MutableStateFlow(false)
    private var _loadingNewerMessages: MutableStateFlow<Boolean>? = MutableStateFlow(false)
    private val deletedMessagesIds: Set<String>
        get() = _messages
            ?.value
            ?.values
            ?.mapNotNull { it.takeIf { it.isDeleted() }?.id }
            ?.toSet()
            ?: emptySet()

    /** Channel config data. */
    private var _channelConfig: MutableStateFlow<Config>? = MutableStateFlow(Config())

    override val hidden: StateFlow<Boolean> = _hidden!!
    override val muted: StateFlow<Boolean> = channelMutes.mapState { mutes -> mutes.any { it.channel?.cid == cid } }
    override val loading: StateFlow<Boolean> = _loading!!
    override val loadingOlderMessages: StateFlow<Boolean> = _loadingOlderMessages!!
    override val loadingNewerMessages: StateFlow<Boolean> = _loadingNewerMessages!!
    override val endOfOlderMessages: StateFlow<Boolean> = _endOfOlderMessages!!
    override val endOfNewerMessages: StateFlow<Boolean> = _endOfNewerMessages!!
    override val messageCount: StateFlow<Int?> = _channelData!!.mapState { it?.messageCount }
    override val activeLiveLocations: StateFlow<List<Location>> = activeLiveLocations.mapState { locations ->
        locations.filter { it.cid == cid }
    }

    /** the data to hide messages before */
    var hideMessagesBefore: Date? = null

    /**
     * Messages to show on the channels list when the state is inside search to show the latest message in the preview.
     */
    internal val cachedLatestMessages: MutableStateFlow<Map<String, Message>> = MutableStateFlow(emptyMap())

    /** The raw message list updated by recent users value. */
    val messageList: StateFlow<List<Message>> =
        combineStates(_messages!!, latestUsers) { messageMap, userMap -> messageMap.values.updateUsers(userMap) }

    val pinnedMessagesList: StateFlow<List<Message>> =
        combineStates(_pinnedMessages!!, latestUsers) { pinnedMessagesMap, userMap ->
            pinnedMessagesMap.values.filter { it.isPinned(now) }.updateUsers(userMap)
        }

    val rawPinnedMessages get() = _pinnedMessages?.value?.filterValues { it.isPinned(now) }.orEmpty()

    /** a list of messages sorted by message.createdAt */
    private val sortedVisibleMessages: StateFlow<List<Message>> =
        messagesTransformation(messageList)

    /** a list of pinned messages sorted by message.createdAt */
    private val sortedVisiblePinnedMessages: StateFlow<List<Message>> =
        messagesTransformation(pinnedMessagesList) { it.isPinned(now) }

    override val messagesState: StateFlow<MessagesState> =
        combineStates(loading, sortedVisibleMessages) { loading: Boolean, collected: List<Message> ->
            // A collected copy of the messages can lag behind loading, so re-read before reporting no results.
            val messages = if (!loading && collected.isEmpty()) sortedVisibleMessages.value else collected
            when {
                loading -> MessagesState.Loading
                messages.isEmpty() -> MessagesState.OfflineNoResults
                else -> MessagesState.Result(messages)
            }
        }

    private fun messagesTransformation(
        messages: StateFlow<Collection<Message>>,
        extraPredicate: (Message) -> Boolean = { true },
    ): StateFlow<List<Message>> {
        return combineStates(messages, userFlow) { messageCollection, user ->
            messageCollection.asSequence()
                .filter { it.parentId == null || it.showInChannel }
                .filter { it.user.id == user?.id || !it.shadowed }
                .filter(this::isMessageVisible)
                .filter(extraPredicate)
                .sortedBy { it.getCreatedAtOrNull() }
                .toList()
        }
    }

    /** The date of the last typing event. */
    var lastStartTypingEvent: Date? = null
    internal var keystrokeParentMessageId: String? = null

    internal val visibleMessages: StateFlow<Map<String, Message>> = messageList.mapState { messages ->
        messages.filter(this::isMessageVisible)
            .associateBy(Message::id)
    }

    internal val visiblePinnedMessages: StateFlow<Map<String, Message>> = pinnedMessagesList.mapState { messages ->
        messages.filter(this::isMessageVisible)
            .associateBy(Message::id)
    }

    /** Sorted version of messages. */
    val sortedMessages: StateFlow<List<Message>> = visibleMessages.mapState { messagesMap ->
        messagesMap.values.sortedBy { message -> message.getCreatedAtOrNull() }
    }

    /** Sorted version of messages. */
    val sortedPinnedMessages: StateFlow<List<Message>> = visiblePinnedMessages.mapState { messagesMap ->
        messagesMap.values.sortedBy { message -> message.getCreatedAtOrNull() }
    }

    override val repliedMessage: StateFlow<Message?> = _repliedMessage!!

    override val quotedMessagesMap: StateFlow<Map<String, List<String>>> = _quotedMessagesMap!!

    /** Channel config data */
    override val channelConfig: StateFlow<Config> = _channelConfig!!

    override val messages: StateFlow<List<Message>> = sortedVisibleMessages

    override val pinnedMessages: StateFlow<List<Message>> = sortedVisiblePinnedMessages

    override val watcherCount: StateFlow<Int> = _watcherCount!!

    override val watchers: StateFlow<List<User>> =
        combineStates(_watchers!!, latestUsers) { watcherMap, userMap -> watcherMap.values.updateUsers(userMap) }
            .mapState { it.sortedBy(User::createdAt) }

    override val reads: StateFlow<List<ChannelUserRead>> = rawReads
        .mapState { it.values.sortedBy(ChannelUserRead::lastRead) }

    override val read: StateFlow<ChannelUserRead?> =
        combineStates(rawReads, userFlow) { readsMap, user -> user?.id?.let { readsMap[it] } }

    override val unreadCount: StateFlow<Int> = read.mapState { it?.unreadMessages ?: 0 }

    override val members: StateFlow<List<Member>> =
        combineStates(_members!!, latestUsers) { membersMap, usersMap -> membersMap.values.updateUsers(usersMap) }
            .mapState { it.sortedBy(Member::createdAt) }

    override val membersCount: StateFlow<Int> = _membersCount!!

    override val channelData: StateFlow<ChannelData> =
        combineStates(_channelData!!, latestUsers) { channelData, users ->
            if (channelData == null) {
                ChannelData(
                    type = channelType,
                    id = channelId,
                )
            } else {
                channelData.updateUsers(users)
            }
        }

    /** If we need to recover state when connection established again. */
    override var recoveryNeeded: Boolean = false

    /** Whether a load of messages failed, so a watch that loads no messages does not end the recovery. */
    var messagesRecoveryNeeded: Boolean = false

    override val loadedFromServer: StateFlow<Boolean> = _loadedFromServer.asStateFlow()

    override val insideSearch: StateFlow<Boolean> = _insideSearch!!

    private val lastSentChannelMessageDate: StateFlow<Date?> = combineStates(
        userFlow,
        channelConfig,
        messages,
    ) { user, config, messages ->
        user?.id?.let { userId ->
            messages
                .filter { it.user.id == userId }
                .lastMessageAt(config.skipLastMsgUpdateForSystemMsgs)
        }
    }

    override val lastSentMessageDate: StateFlow<Date?> =
        combineStates(lastSentChannelMessageDate, _lastSentThreadReplyDate, ::latestOf)

    override fun toChannel(): Channel {
        // recreate a channel object from the various observables.
        return channelData.value
            .toChannel(
                messages = sortedMessages.value,
                cachedLatestMessages = cachedLatestMessages.value.values.toList(),
                members = members.value,
                reads = rawReads.value.values.toList(),
                watchers = watchers.value,
                watcherCount = watcherCount.value,
                insideSearch = insideSearch.value,
            )
            .copy(
                config = channelConfig.value,
                hidden = hidden.value,
                pinnedMessages = sortedPinnedMessages.value,
                activeLiveLocations = activeLiveLocations.value,
                scheduledMessages = scheduledMessages.value.filter { it.cid == cid },
            )
            // Resolve the user from userFlow (the same clientState.user) instead of the default's
            // ChatClient singleton lookup, which requires an initialized ChatClient.
            .syncUnreadCountWithReads(userFlow.value?.id)
    }

    /**
     * Sets the channel to be loading older messages.
     *
     * @param isLoading Boolean.
     */
    fun setLoadingOlderMessages(isLoading: Boolean) {
        _loadingOlderMessages?.value = isLoading
        val currentMessageCount = _messages?.value?.size ?: return
        if (isLoading) {
            messageLimit = messageLimit?.let { limit ->
                val multiplier = LIMIT_MULTIPLIER.takeIf {
                    currentMessageCount + TRIM_BUFFER >= limit
                } ?: NEUTRAL_MULTIPLIER
                (limit * multiplier).toInt()
            }
        }
    }

    /**
     * Sets the channel to be loading newer messages.
     *
     * @param isLoading Boolean.
     */
    fun setLoadingNewerMessages(isLoading: Boolean) {
        _loadingNewerMessages?.value = isLoading
    }

    /** Sets the end for newer messages. */
    fun setEndOfNewerMessages(isEnd: Boolean) {
        _endOfNewerMessages?.value = isEnd
    }

    /**
     * Sets the end for older messages.
     *
     * @param isEnd Boolean
     */
    fun setEndOfOlderMessages(isEnd: Boolean) {
        _endOfOlderMessages?.value = isEnd
    }

    /**
     * Sets loadings.
     *
     * @param isLoading Boolean.
     */
    fun setLoading(isLoading: Boolean) {
        _loading?.value = isLoading
    }

    /**
     * Marks the first load of the channel as in progress. Does nothing once the channel has data, so refreshing a
     * loaded channel never replaces its content with a loading state.
     */
    fun setLoadingIfEmpty() {
        if (_channelData?.value == null) setLoading(true)
    }

    /**
     * Sets whether a server response was applied since the channel was last watched.
     */
    fun setLoadedFromServer(loaded: Boolean) {
        _loadedFromServer.value = loaded
    }

    /**
     * Sets hidden.
     *
     * @param isHidden Boolean
     */
    fun setHidden(isHidden: Boolean) {
        _hidden?.value = isHidden
    }

    /** Sets [ChannelData]. */
    fun setChannelData(channelData: ChannelData) {
        _channelData?.value = channelData
    }

    fun updateChannelData(update: (ChannelData?) -> ChannelData?) {
        _channelData?.value = update(_channelData?.value)
    }

    /**
     * Sets replied message.
     *
     * @param repliedMessage [Message]
     */
    fun setRepliedMessage(repliedMessage: Message?) {
        _repliedMessage?.value = repliedMessage
    }

    /**
     *  Sets member count.
     *
     * @param count Int.
     */
    fun setMembersCount(count: Int) {
        _membersCount?.value = count
    }

    /** Sets inside search. This must be set when a search is started in the channel and the
     * user is looks sort a older message using the search functionality.
     *
     * @param isInsideSearch Boolean.
     * */
    fun setInsideSearch(isInsideSearch: Boolean) {
        when {
            isInsideSearch && !insideSearch.value -> {
                cacheLatestMessages()
            }

            !isInsideSearch && insideSearch.value -> {
                cachedLatestMessages.value = emptyMap()
            }
        }

        _insideSearch?.value = isInsideSearch
    }

    /**
     * Set channel config
     *
     * @param channelConfig [Config]
     */
    fun setChannelConfig(channelConfig: Config) {
        _channelConfig?.value = channelConfig
    }

    /**
     * Adds a quoted message to the state.
     */
    fun addQuotedMessage(quotedMessageId: String, quotingMessageId: String) {
        _quotedMessagesMap?.apply {
            val quotesMap = value
            quotesMap[quotedMessageId] = quotesMap[quotedMessageId]?.plus(quotingMessageId) ?: listOf(quotingMessageId)
            value = quotesMap
        }
    }

    /**
     * Upsert members in the channel.
     *
     * @param members list of members to be upserted.
     */
    fun upsertMembers(members: List<Member>) {
        logger.d { "[upsertMembers] member.ids: ${members.map { it.getUserId() }}" }
        val membersMap = members.associateBy(Member::getUserId)
        _members?.apply { value = value + membersMap }
    }

    fun setMembers(members: List<Member>, membersCount: Int) {
        logger.d { "[setMembers] member.ids: ${members.map { it.getUserId() }}" }
        _members?.value = members.associateBy(Member::getUserId)
        _membersCount?.value = membersCount
    }

    /**
     * Add a member
     *
     * @param member The member to be added.
     */
    fun addMember(member: Member) {
        logger.d { "[addMember] member.id: ${member.getUserId()}" }
        _membersCount?.value = membersCount.value +
            (1.takeUnless { _members?.value?.keys?.contains(member.getUserId()) == true } ?: 0)
        upsertMembers(listOf(member))
    }

    /**
     * Deletes a member.
     *
     * @param member The member to be removed.
     */
    fun deleteMember(member: Member) {
        logger.d { "[deleteMember] member.id: ${member.getUserId()}" }
        _members?.let {
            _membersCount?.value = membersCount.value - it.value.count { it.key == member.getUserId() }
            it.value = it.value - member.getUserId()
        }
        _watchers?.let {
            deleteWatcher(
                member.user,
                watcherCount.value - it.value.count { it.key == member.getUserId() },
            )
        }
    }

    /**
     * Deletes a watcher.
     *
     * @param user The user to be removed.
     * @param watchersCount The current number of watchers.
     */
    internal fun deleteWatcher(user: User, watchersCount: Int) {
        logger.v { "[deleteWatcher] user.id: ${user.id}, watchersCount: $watchersCount" }
        _watchers?.apply {
            value = value - user.id
            _watcherCount?.value = watchersCount.takeUnless { it < 0 } ?: value.size
        }
    }

    fun deleteMessage(message: Message) {
        logger.v { "[deleteMessage] message.id: ${message.id}" }
        deleteMessages(listOf(message))
    }

    fun deleteMessages(messages: List<Message>) {
        val messageIds = messages.map { it.id }.toSet()
        logger.v { "[deleteMessages] messages.ids: $messageIds" }
        _messages?.apply { value = value - messageIds }
        cachedLatestMessages.value = cachedLatestMessages.value - messageIds
        deletePinnedMessages(messages)
    }

    fun deletePinnedMessage(message: Message) {
        logger.v { "[deletePinnedMessage] message.id=${message.id}, message.text=${message.text}" }
        deletePinnedMessages(listOf(message))
    }

    private fun deletePinnedMessages(messages: List<Message>) {
        val messageIds = messages.map { it.id }.toSet()
        logger.v { "[deletePinnedMessages] messages.ids: $messageIds" }
        setPinned { pinned -> pinned - messageIds }
    }

    fun upsertWatchers(watchers: List<User>, watchersCount: Int) {
        logger.v { "[upsertWatchers] watchers.ids: ${watchers.map { it.id }}, watchersCount: $watchersCount" }
        _watchers?.apply {
            value = value + watchers.associateBy(User::id)
            _watcherCount?.value = watchersCount.takeUnless { it < 0 } ?: value.size
        }
    }

    fun setWatchers(watchers: List<User>, watchersCount: Int) {
        logger.v { "[setWatchers] watchers.ids: ${watchers.map { it.id }}, watchersCount: $watchersCount" }
        _watchers?.value = watchers.associateBy(User::id)
        _watcherCount?.value = watchersCount
    }

    /**
     * Upsert message in the channel.
     *
     * @param message message to be upserted.
     */
    fun upsertMessage(message: Message) {
        upsertMessages(listOf(message))
    }
    fun upsertUserPresence(user: User) {
        logger.d { "[upsertUserPresence] user.id: ${user.id}" }
        _members?.value?.get(user.id)?.copy(user = user)?.let { upsertMembers(listOf(it)) }
        user.takeIf { _watchers?.value?.any { it.key == user.id } == true }
            ?.let { upsertWatchers(listOf(it), watcherCount.value) }
        _channelData?.update { it?.updateUsers(mapOf(user.id to user)) }
        _messages?.apply {
            value = value.values.updateUsers(mapOf(user.id to user)).associateBy { it.id }
        }
        _pinnedMessages?.apply { value = value.updateUsers(mapOf(user.id to user)) }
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
        val refresh: (Map<String, Message>) -> Map<String, Message> = { messages ->
            messages.mapValues { (_, message) ->
                if (message.hasOutdatedMemberInfo(userId, memberInfo)) {
                    message.withRefreshedMemberInfo(userId, memberInfo)
                } else {
                    message
                }
            }
        }
        _messages?.apply { value = refresh(value) }
        _pinnedMessages?.apply { value = refresh(value) }
        cachedLatestMessages.apply { value = refresh(value) }
    }

    /**
     * Adds back the unread count the last tracked [markChannelAsRead] cleared, when its mark read request failed.
     * Nothing is added once a read from the server replaced the local one since.
     *
     * @return True if a count was added back.
     */
    fun restoreClearedUnread(): Boolean {
        val cleared = clearedUnread.getAndSet(0)
        val userId = userFlow.value?.id
        if (cleared == 0 || userId == null) return false
        var restored = false
        _rawReads?.update { current ->
            val read = current[userId] ?: return@update current.also { restored = false }
            restored = true
            current + (userId to read.copy(unreadMessages = read.unreadMessages + cleared))
        }
        return restored
    }

    /**
     * Forgets the unread count the last tracked [markChannelAsRead] cleared, as a read from the server already has it.
     */
    fun forgetClearedUnread() {
        clearedUnread.set(0)
    }

    fun upsertReads(reads: List<ChannelUserRead>) {
        _rawReads?.apply {
            value = value + reads.associateBy(ChannelUserRead::getUserId)
        }
    }

    /**
     * Deletes the read state of the given user, so they no longer count as a reader of the channel.
     *
     * @param userId The id of the user whose read state should be deleted.
     */
    fun deleteRead(userId: String) {
        _rawReads?.apply {
            value = value - userId
        }
    }

    /**
     * Upsert the delivered status for a specific user's read.
     */
    fun upsertDelivered(read: ChannelUserRead) {
        val updatedRead = rawReads.value[read.user.id]?.copy(
            // Update only relevant fields
            user = read.user,
            lastReceivedEventDate = read.lastReceivedEventDate,
            lastDeliveredAt = read.lastDeliveredAt,
            lastDeliveredMessageId = read.lastDeliveredMessageId,
        ) ?: read

        _rawReads?.apply {
            value = value + mapOf(read.user.id to updatedRead)
        }
    }

    /**
     * Marks the channel as read for the current user and returns how the request was handled:
     * remotely, on-device (read events disabled + local tracking enabled), or not at all.
     *
     * @param restoreOnFailure True to keep the unread count cleared for the remote request, so
     * [restoreClearedUnread] can add it back if the request fails.
     */
    fun markChannelAsRead(restoreOnFailure: Boolean = false): MarkReadResult {
        if (restoreOnFailure) clearedUnread.set(0)
        if (!channelConfig.value.readEventsEnabled) {
            if (!isLocalUnreadCountEnabled) {
                return MarkReadResult.NotNeeded
            }
            markReadLocally()
            return MarkReadResult.HandledLocally
        }
        // The server stores no read state for this user, such as an anonymous user or a non-member.
        if (!channelData.value.ownCapabilities.allowsMarkRead()) return MarkReadResult.NotNeeded
        val currentUserRead = read.value
        val lastMessage = messages.value.lastOrNull()
        if (lastMessage == null) {
            // A channel marked unread as a whole needs the request even with no messages: it is what clears the mark.
            return if (currentUserRead?.softUnread == true) MarkReadResult.RemoteRequired else MarkReadResult.NotNeeded
        }
        if (currentUserRead == null) return MarkReadResult.RemoteRequired
        // Mark as read if the last read message differs from the last message, or there are unread
        // messages (server state may differ even when the ids match), or a whole-channel unread mark. The mark is
        // left for the server's mark read to clear, so a failed request keeps it.
        return if (
            currentUserRead.lastReadMessageId != lastMessage.id ||
            currentUserRead.unreadMessages > 0 ||
            currentUserRead.softUnread
        ) {
            // Zero the count optimistically, but leave the read dates untouched: they stay anchored
            // to what the server confirmed, and the server's own message.read echo advances them.
            // Stamping them with the newest loaded message's date here made messages still queued
            // behind this call count as already seen.
            upsertReads(listOf(currentUserRead.copy(unreadMessages = 0)))
            if (restoreOnFailure) clearedUnread.set(currentUserRead.unreadMessages)
            MarkReadResult.RemoteRequired
        } else {
            MarkReadResult.NotNeeded
        }
    }

    /**
     * Resets the current user's unread count on-device, advancing the read state (including
     * [ChannelUserRead.lastReadMessageId], which the remote path leaves to the server).
     */
    private fun markReadLocally() {
        val currentUserRead = read.value ?: return
        val lastMessage = messages.value.lastOrNull()
        // Read strictly past the last message (not exactly its createdAt), mirroring the server's
        // mark-read. An exact match would make the message list treat the user's next own message as
        // a "mark as unread" and show a spurious 0-count separator.
        val lastMessageAt = lastMessage?.getCreatedAtOrDefault(Date()) ?: Date(0)
        val readDate = Date(lastMessageAt.time + 1)
        upsertReads(
            listOf(
                currentUserRead.copy(
                    lastReceivedEventDate = maxOf(currentUserRead.lastReceivedEventDate, readDate),
                    lastRead = readDate,
                    lastReadMessageId = lastMessage?.id ?: currentUserRead.lastReadMessageId,
                    unreadMessages = 0,
                ),
            ),
        )
    }

    fun removeMessagesBefore(date: Date) {
        logger.d { "[removeMessagesBefore] date: $date" }
        retainMessages { it.wasCreatedAfter(date) }
    }

    /**
     * Removes the messages a truncation at [truncatedAt] removed on the server, including the cached latest page, and
     * recalculates the reads as the server does.
     */
    fun removeTruncatedMessages(truncatedAt: Date) {
        logger.d { "[removeTruncatedMessages] truncatedAt: $truncatedAt" }
        val keep: (Message) -> Boolean = { it.survivesTruncationAt(truncatedAt) }
        val showsLatest = !insideSearch.value && endOfNewerMessages.value
        val remainingMessageIds = remainingMessageIdsAfterTruncationAt(
            truncatedAt = truncatedAt,
            latestPage = if (showsLatest) _messages?.value?.values.orEmpty() else cachedLatestMessages.value.values,
            startsAtOldest = showsLatest && endOfOlderMessages.value,
        )
        retainMessages(keep)
        cachedLatestMessages.value = cachedLatestMessages.value.filterValues(keep)
        _rawReads?.apply {
            value = value.mapValues { (_, read) -> read.afterTruncationAt(truncatedAt, remainingMessageIds) }
        }
    }

    private fun retainMessages(keep: (Message) -> Boolean) {
        _messages?.apply { value = value.filterValues(keep) }
        setPinned { pinned -> pinned.filterValues(keep) }
    }

    /** Advances [_lastSentThreadReplyDate] with [date], never moving it backwards. */
    private fun advanceLastSentThreadReplyDate(date: Date?) {
        date ?: return
        _lastSentThreadReplyDate.update { current -> latestOf(current, date) }
    }

    private fun trackOwnThreadReply(messages: Collection<Message>) {
        advanceLastSentThreadReplyDate(messages.latestOwnThreadReplyDate(userFlow.value?.id))
    }

    fun upsertMessages(updatedMessages: Collection<Message>) {
        trackOwnThreadReply(updatedMessages)
        _messages?.apply {
            val newMessageList = (value + (updatedMessages.associateBy(Message::id) - deletedMessagesIds)).values
            value = applyMessageLimitIfNeeded(newMessageList).associateBy(Message::id)
        }
        _pinnedMessages?.value
            ?.let { pinnedMessages ->
                val pinnedMessageIds = pinnedMessages.keys
                updatedMessages
                    .filter { pinnedMessageIds.contains(it.id) }
                    .let { upsertPinnedMessages(it) }
            }
    }

    /**
     * Replaces the loaded copy of [message], even a deleted one, which [upsertMessages] keeps. Does nothing when the
     * message is not loaded.
     */
    fun restoreMessage(message: Message) {
        _messages?.apply {
            if (message.id in value) value = value + (message.id to message)
        }
    }

    fun setMessages(messages: List<Message>) {
        trackOwnThreadReply(messages)
        _messages?.value = applyMessageLimitIfNeeded(messages).associateBy(Message::id)
    }

    fun setPinnedMessages(messages: List<Message>) {
        logger.d { "[setPinnedMessages] messages.size: ${messages.size}" }
        setPinned { messages.associateBy(Message::id) }
    }

    fun upsertPinnedMessages(messages: Collection<Message>) {
        logger.d { "[upsertPinnedMessages] messages.size: ${messages.size}" }
        setPinned { pinned -> pinned + (messages.associateBy(Message::id) - deletedMessagesIds) }
    }

    private inline fun setPinned(producer: (Map<String, Message>) -> Map<String, Message>) {
        val curPinnedMessages = _pinnedMessages?.value
        curPinnedMessages ?: return
        val newPinnedMessages = producer(curPinnedMessages).filterValues { it.isPinned(now) }
        logger.v { "[setPinned] pinned.size: ${curPinnedMessages.size} => ${newPinnedMessages.size}" }
        _pinnedMessages?.value = newPinnedMessages
    }

    /**
     * Checks if the given message is visible based on the `hideMessagesBefore` timestamp.
     *
     * This function returns `true` if `hideMessagesBefore` is `null` or if the message was created
     * after the `hideMessagesBefore` timestamp.
     *
     * @param message The message to check for visibility.
     * @return `true` if the message is visible, `false` otherwise.
     */
    private fun isMessageVisible(message: Message): Boolean {
        return hideMessagesBefore == null || message.wasCreatedAfter(hideMessagesBefore)
    }

    private fun cacheLatestMessages() {
        cachedLatestMessages.value = sortedMessages.value.associateBy(Message::id)
    }

    /**
     * Updates the cached messages with new messages.
     */
    fun updateCachedLatestMessages(messages: Map<String, Message>) {
        cachedLatestMessages.value = messages
    }

    /**
     * Resets the current message limit to the [baseMessageLimit].
     */
    internal fun resetMessageLimit() {
        messageLimit = baseMessageLimit
    }

    /**
     * Returns a list of messages from a specific user.
     *
     * @param userId The ID of the user whose messages are to be retrieved.
     * @return A list of messages sent by the specified user.
     */
    fun getMessagesFromUser(userId: String): List<Message> {
        return _messages?.value?.values?.filter { it.user.id == userId } ?: emptyList()
    }

    override fun getMessageById(id: String): Message? = _messages?.value?.get(id) ?: _pinnedMessages?.value?.get(id)

    internal fun destroy() {
        _messages = null
        _pinnedMessages = null
        _rawReads = null
        _members = null
        _watchers = null
        _watcherCount = null
        _endOfNewerMessages = null
        _endOfOlderMessages = null
        _loading = null
        _hidden = null
        _channelData = null
        _repliedMessage = null
        _quotedMessagesMap = null
        _membersCount = null
        _insideSearch = null
        _loadingOlderMessages = null
        _loadingNewerMessages = null
        _channelConfig = null
    }

    @Suppress("ComplexMethod")
    private fun applyMessageLimitIfNeeded(messages: Collection<Message>): Collection<Message> {
        // If no message limit is set or we are loading older messages, restriction is not applied
        if (messageLimit == null || loadingOlderMessages.value) {
            return messages
        }
        // Add buffer to avoid trimming too often
        return if (messages.size > messageLimit!! + TRIM_BUFFER) {
            val trimmedMessages = messages
                .sortedBy { it.getCreatedAtOrNull() }
                .takeLast(messageLimit!!)
            // Set end of older messages to false, as we trimmed the messages
            setEndOfOlderMessages(false)
            trimmedMessages
        } else {
            messages
        }
    }

    private companion object Companion {
        private val seqGenerator = AtomicInteger()

        private const val TRIM_BUFFER = 30
        private const val NEUTRAL_MULTIPLIER = 1.0
        private const val LIMIT_MULTIPLIER = 1.5
    }
}
