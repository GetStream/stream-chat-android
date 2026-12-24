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

package io.getstream.chat.android.client.persistance.repository

import androidx.annotation.VisibleForTesting
import io.getstream.chat.android.client.extensions.enrichWithCid
import io.getstream.chat.android.client.extensions.internal.users
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.internal.offline.repository.database.internal.writeOrRun
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.internal.hasOwnConfig
import io.getstream.chat.android.client.internal.offline.repository.domain.location.internal.InMemoryLiveLocationRepository
import io.getstream.chat.android.client.internal.offline.repository.domain.location.internal.LiveLocationRepository
import io.getstream.chat.android.client.internal.offline.repository.domain.message.internal.DraftMessageChanges
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserState
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserStateRepository
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.InMemoryCurrentUserStateRepository
import io.getstream.chat.android.client.internal.offline.repository.factory.internal.DatabaseRepositoryFactory
import io.getstream.chat.android.client.persistance.repository.factory.RepositoryFactory
import io.getstream.chat.android.client.persistance.repository.noop.NoOpScheduledMessageRepository
import io.getstream.chat.android.client.query.pagination.AnyChannelPaginationRequest
import io.getstream.chat.android.client.query.pagination.isRequestingMoreThanLastMessage
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.core.internal.coroutines.DispatcherProvider
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelConfig
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.Thread
import io.getstream.chat.android.models.User
import io.getstream.log.taggedLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.Date

@InternalStreamChatApi
@SuppressWarnings("LongParameterList", "TooManyFunctions")
public class RepositoryFacade private constructor(
    private val userRepository: UserRepository,
    private val configsRepository: ChannelConfigRepository,
    private val channelsRepository: ChannelRepository,
    private val queryChannelsRepository: QueryChannelsRepository,
    private val threadsRepository: ThreadsRepository,
    private val messageRepository: MessageRepository,
    private val reactionsRepository: ReactionRepository,
    private val syncStateRepository: SyncStateRepository,
    /** Keeps the scheduled messages in the database of the offline support. Without it, they live in memory only. */
    internal val scheduledMessageRepository: ScheduledMessageRepository,
    private val defaultConfig: Config,
    /** Runs the writes of the database repositories. Without a database there is none. */
    internal val store: ChatStore?,
    private val currentUserStateRepository: CurrentUserStateRepository,
    private val liveLocationRepository: LiveLocationRepository,
) : UserRepository by userRepository,
    ChannelRepository by channelsRepository,
    ReactionRepository by reactionsRepository,
    MessageRepository by messageRepository,
    ChannelConfigRepository by configsRepository,
    QueryChannelsRepository by queryChannelsRepository,
    ThreadsRepository by threadsRepository,
    SyncStateRepository by syncStateRepository {

    private val logger by taggedLogger("Chat:RepositoryFacade")

    override suspend fun selectChannels(channelCIDs: List<String>): List<Channel> =
        selectChannels(channelCIDs, null)

    public suspend fun selectChannels(
        channelIds: List<String>,
        pagination: AnyChannelPaginationRequest?,
    ): List<Channel> {
        // fetch the channel entities from room
        val channels = channelsRepository.selectChannels(channelIds)
        // TODO why it is not compared this way?
        //  pagination?.isRequestingMoreThanLastMessage() == true
        val messagesMap = if (pagination?.isRequestingMoreThanLastMessage() != false) {
            // with postgres this could be optimized into a single query instead of N, not sure about sqlite on android
            // sqlite has window functions: https://sqlite.org/windowfunctions.html
            // but android runs a very dated version: https://developer.android.com/reference/android/database/sqlite/package-summary
            // Children of the caller: inside a store write they read in its transaction, where a read from a coroutine
            // outside of it could wait for the write that is waiting for it.
            coroutineScope {
                channelIds
                    .map { cid -> async(DispatcherProvider.IO) { cid to selectMessagesForChannel(cid, pagination) } }
                    .awaitAll()
                    .toMap()
            }
        } else {
            emptyMap()
        }

        return channels.map { channel ->
            channel.enrichChannel(messagesMap, defaultConfig)
        }
    }

    @VisibleForTesting
    public fun Channel.enrichChannel(messageMap: Map<String, List<Message>>, defaultConfig: Config): Channel = copy(
        // A channel can override its type's config, so its own stored copy wins over the per-type row.
        config = config.takeIf { hasOwnConfig } ?: selectChannelConfig(type)?.config ?: defaultConfig,
        messages = if (messageMap.containsKey(cid)) {
            val fullList = (messageMap[cid] ?: error("Messages must be in the map")) + messages
            fullList.distinctBy(Message::id)
        } else {
            messages
        },
    )

    override suspend fun insertChannel(channel: Channel) {
        insertUsers(channel.let(Channel::users))
        channel.draftMessage?.let { insertDraftMessageUnlessPending(it) }
        channelsRepository.insertChannel(channel)
    }

    override suspend fun insertChannels(channels: Collection<Channel>) {
        insertUsers(channels.flatMap(Channel::users))
        channels.forEach { it.draftMessage?.let { insertDraftMessageUnlessPending(it) } }
        channelsRepository.insertChannels(channels)
    }

    /**
     * Calls [listener] after every write that changed the stored draft messages. Repositories without a database
     * never call it.
     */
    internal fun onDraftMessagesChanged(listener: () -> Unit) {
        (messageRepository as? DraftMessageChanges)?.onDraftMessagesChanged(listener)
    }

    // The users of the quoted message too: it can be stored without a message row, which is what stores its users.
    private suspend fun insertDraftMessageUsers(message: DraftMessage) {
        val users = message.mentionedUsers + message.replyMessage?.users().orEmpty()
        if (users.isNotEmpty()) insertUsers(users)
    }

    override suspend fun insertDraftMessage(message: DraftMessage) {
        insertDraftMessageUsers(message)
        messageRepository.insertDraftMessage(message)
    }

    override suspend fun insertDraftMessageUnlessPending(message: DraftMessage) {
        insertDraftMessageUsers(message)
        messageRepository.insertDraftMessageUnlessPending(message)
    }

    override suspend fun insertPendingDraftMessage(message: DraftMessage) {
        insertDraftMessageUsers(message)
        messageRepository.insertPendingDraftMessage(message)
    }

    override suspend fun insertMessage(message: Message) {
        insertUsers(message.users())
        messageRepository.insertMessage(message)
        threadsRepository.upsertMessageInThread(message)
    }

    override suspend fun insertMessages(messages: List<Message>) {
        insertUsers(messages.flatMap(Message::users))
        messageRepository.insertMessages(messages)
        threadsRepository.upsertMessagesInThread(messages)
    }

    /**
     * Deletes channel messages before [hideMessagesBefore] and removes channel from the cache.
     */
    override suspend fun deleteChannelMessagesBefore(cid: String, hideMessagesBefore: Date) {
        messageRepository.deleteChannelMessagesBefore(cid, hideMessagesBefore)
    }

    override suspend fun deleteChannelMessage(message: Message) {
        messageRepository.deleteChannelMessage(message)
    }

    @InternalStreamChatApi
    public suspend fun markMessageAsDeleted(message: Message) {
        messageRepository.insertMessage(message)
        messageRepository.evictMessage(message.id)
    }

    override suspend fun insertReaction(reaction: Reaction) {
        val messageId = reaction.messageId
        if (messageId.isEmpty()) {
            logger.w { "[insertReaction] rejected (message id cannot be empty)" }
            return
        }
        val user = reaction.user
        if (user == null) {
            logger.w { "[insertReaction] rejected (user cannot be null)" }
            return
        }
        if (messageRepository.selectMessage(messageId) == null) {
            logger.w { "[insertReaction] rejected (message cannot be found in local DB)" }
            return
        }
        logger.d { "[insertReaction] reaction: ${reaction.type}, messageId: $messageId" }
        insertUser(user)
        reactionsRepository.insertReaction(reaction)
    }

    override suspend fun updateMembersForChannel(cid: String, members: List<Member>) {
        insertUsers(members.map(Member::user))
        channelsRepository.updateMembersForChannel(cid, members)
    }

    public suspend fun storeStateForChannels(channels: Collection<Channel>) {
        insertChannelConfigs(channels.map { ChannelConfig(it.type, it.config) })
        insertChannels(channels)
        insertMessages(
            channels.flatMap { channel ->
                // Store regular messages and pending messages together so that pending messages
                // surface naturally when the user paginates into their time range
                val regularMessages = channel.messages.map { it.enrichWithCid(channel.cid) }
                val pendingMessages = channel.pendingMessages.map { it.message.enrichWithCid(channel.cid) }
                regularMessages + pendingMessages
            },
        )
    }

    override suspend fun deleteChannel(cid: String) {
        threadsRepository.deleteChannelThreads(cid)
        channelsRepository.deleteChannel(cid)
        messageRepository.deleteChannelMessages(cid)
    }

    /**
     * Replaces the local placeholder channel [placeholderCid] with the server's [serverCid]: its local-only messages
     * and its draft move to [serverCid], replacing any draft there, and the placeholder channel is removed.
     */
    internal suspend fun replacePlaceholderChannel(placeholderCid: String, serverCid: String) {
        val messages = messageRepository.selectLocalOnlyMessagesForChannel(placeholderCid)
        // Re-inserted rather than deleted: both writes are async, and a read between them would find neither copy
        messageRepository.insertMessages(messages.map { it.copy(cid = serverCid) })
        messageRepository.selectDraftMessagesByCid(placeholderCid)?.let {
            messageRepository.deleteDraftMessage(serverCid, parentId = null)
            // Moved in place, so a draft that has not reached the server yet is still sent on the next retry
            messageRepository.moveChannelDraftMessage(placeholderCid, serverCid)
        }
        threadsRepository.deleteChannelThreads(placeholderCid)
        channelsRepository.deleteChannel(placeholderCid)
    }

    override suspend fun setHiddenForChannel(cid: String, hidden: Boolean, hideMessagesBefore: Date) {
        channelsRepository.setHiddenForChannel(cid, hidden, hideMessagesBefore)
        messageRepository.evictMessages()
    }

    override suspend fun setHiddenForChannel(cid: String, hidden: Boolean) {
        channelsRepository.setHiddenForChannel(cid, hidden)
        messageRepository.evictMessages()
    }

    override suspend fun insertThreads(threads: List<Thread>) {
        val parentMessages = threads.map(Thread::parentMessage)
        val replyMessages = threads.flatMap(Thread::latestReplies)
        val messages = parentMessages + replyMessages
        val threadUsers = threads.mapNotNull(Thread::createdBy)
        val users = threadUsers + messages.flatMap(Message::users)
        insertUsers(users)
        threads.forEach { it.draft?.let { insertDraftMessageUnlessPending(it) } }
        messageRepository.insertMessages(messages)
        threadsRepository.insertThreads(threads)
    }

    public suspend fun storeStateForChannel(channel: Channel) {
        storeStateForChannels(listOf(channel))
    }

    override suspend fun clear() {
        userRepository.clear()
        channelsRepository.clear()
        reactionsRepository.clear()
        messageRepository.clear()
        threadsRepository.clear()
        configsRepository.clear()
        queryChannelsRepository.clear()
        syncStateRepository.clear()
        scheduledMessageRepository.clear()
        currentUserStateRepository.clear()
        liveLocationRepository.clear()
    }

    /**
     * Calls [listener] with the live locations that are being shared, once they are first read and after every
     * change of them. It replaces the listener set before.
     */
    internal fun onLiveLocationsChanged(listener: (List<Location>) -> Unit) {
        liveLocationRepository.onChanged(listener)
    }

    /** Stores the result of [change] applied to the live locations that are being shared. */
    internal suspend fun updateLiveLocations(change: (List<Location>) -> List<Location>) {
        liveLocationRepository.update(change)
    }

    /**
     * Calls [listener] with what the server keeps only for the current user, once it is first read and after every
     * change of it that is stored.
     */
    internal fun onCurrentUserStateChanged(listener: (CurrentUserState) -> Unit) {
        currentUserStateRepository.onChanged(listener)
    }

    /**
     * Stores the result of [change] applied to what the server keeps only for the current user. With no change it
     * only reads what is stored.
     */
    internal suspend fun updateCurrentUserState(change: suspend (CurrentUserState) -> CurrentUserState = { it }) {
        currentUserStateRepository.update(::withStoredUsers, change)
    }

    /**
     * The current user as last stored, with what the server keeps only for them, or null when none is stored.
     */
    internal suspend fun selectStoredCurrentUser(): User? {
        val user = selectUser(STORED_CURRENT_USER_ID) ?: return null
        var state = CurrentUserState()
        updateCurrentUserState { stored -> stored.also { state = it } }
        return user.copy(
            totalUnreadCount = state.totalUnreadCount,
            unreadChannels = state.unreadChannels,
            unreadThreads = state.unreadThreads,
            mutes = state.mutes,
            channelMutes = state.channelMutes,
            blockedUserIds = state.blockedUserIds,
            banned = state.banned,
            pushPreference = state.pushPreference ?: user.pushPreference,
        )
    }

    /** Replaces the users of the mutes of [state] with the stored ones, where they are stored. */
    private suspend fun withStoredUsers(state: CurrentUserState): CurrentUserState {
        val userIds = state.mutes.flatMap { listOfNotNull(it.user?.id, it.target?.id) }.distinct()
        val users = userIds.takeUnless { it.isEmpty() }?.let { selectUsers(it) }.orEmpty().associateBy(User::id)
        return state.copy(
            mutes = state.mutes.map { mute ->
                mute.copy(
                    user = mute.user?.let { users[it.id] ?: it },
                    target = mute.target?.let { users[it.id] ?: it },
                )
            },
        )
    }

    /**
     * Clears the stored data in the last write of these repositories. A later write to them is refused, so nothing
     * still running stores data again.
     */
    internal suspend fun clearAndClose() {
        store?.close { clear() } ?: clear()
    }

    @InternalStreamChatApi
    public companion object {

        @Deprecated(
            message = "The scope is not used.",
            replaceWith = ReplaceWith("create(factory, defaultConfig)"),
        )
        @InternalStreamChatApi
        @Suppress("UNUSED_PARAMETER")
        public fun create(
            factory: RepositoryFactory,
            scope: CoroutineScope,
            defaultConfig: Config = Config(),
        ): RepositoryFacade = create(factory, defaultConfig)

        /**
         * Creates a new instance of [RepositoryFacade] and populate the Singleton instance. This method should be
         * used mainly for tests or internally by other constructor methods.
         *
         * @param factory [RepositoryFacade]
         * @param defaultConfig [Config]
         */
        @InternalStreamChatApi
        public fun create(
            factory: RepositoryFactory,
            defaultConfig: Config = Config(),
        ): RepositoryFacade {
            val userRepository = factory.createUserRepository()
            val getUser: suspend (userId: String) -> User = { userId ->
                // Fallback to an empty user if it cannot be found in the DB (in case we try to fetch the user before
                // it was inserted).
                userRepository.selectUser(userId) ?: User(id = userId)
            }

            val messageRepository = factory.createMessageRepository(getUser)
            val getMessage: suspend (messageId: String) -> Message? = messageRepository::selectMessage
            val channelRepository = factory.createChannelRepository(getUser, getMessage)
            val getChannel: suspend (cid: String) -> Channel? = channelRepository::selectChannel

            return RepositoryFacade(
                userRepository = userRepository,
                configsRepository = factory.createChannelConfigRepository(),
                channelsRepository = channelRepository,
                queryChannelsRepository = factory.createQueryChannelsRepository(),
                threadsRepository = factory.createThreadsRepository(getUser, getMessage, getChannel),
                messageRepository = messageRepository,
                reactionsRepository = factory.createReactionRepository(getUser),
                syncStateRepository = factory.createSyncStateRepository(),
                scheduledMessageRepository = (factory as? DatabaseRepositoryFactory)
                    ?.createScheduledMessageRepository(getUser, getMessage)
                    ?: NoOpScheduledMessageRepository,
                defaultConfig = defaultConfig,
                store = (factory as? DatabaseRepositoryFactory)?.store,
                currentUserStateRepository = (factory as? DatabaseRepositoryFactory)?.currentUserStateRepository
                    ?: InMemoryCurrentUserStateRepository(),
                liveLocationRepository = (factory as? DatabaseRepositoryFactory)?.liveLocationRepository
                    ?: InMemoryLiveLocationRepository(),
            )
        }
    }
}

// The id the current user is stored under, next to the row of their own id.
private const val STORED_CURRENT_USER_ID = "me"

/**
 * Runs [block] as one write of the store, or directly when the repositories have no database.
 */
internal suspend fun <T> RepositoryFacade.write(block: suspend () -> T): T = store.writeOrRun(block)
