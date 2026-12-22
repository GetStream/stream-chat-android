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

package io.getstream.chat.android.client.internal.offline.plugin.factory

import android.content.Context
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.ChatClientConfig
import io.getstream.chat.android.client.internal.offline.plugin.OfflinePlugin
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.CreateChannelListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.DeleteChannelListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.DeleteMessageForMeListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.DeleteMessageListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.DeleteReactionListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.DraftMessageListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.EditMessageListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.FetchCurrentUserListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.GetMessageListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.HideChannelListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.QueryChannelListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.QueryMembersListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.QueryThreadsListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.SendAttachmentsListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.SendGiphyListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.SendMessageListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.SendReactionListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.ShuffleGiphyListenerDatabase
import io.getstream.chat.android.client.internal.offline.plugin.listener.internal.ThreadQueryListenerDatabase
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.factory.internal.DatabaseRepositoryFactory
import io.getstream.chat.android.client.persistance.repository.factory.RepositoryFactory
import io.getstream.chat.android.client.plugin.Plugin
import io.getstream.chat.android.client.plugin.factory.PluginFactory
import io.getstream.chat.android.client.plugin.listeners.CreateChannelListener
import io.getstream.chat.android.client.plugin.listeners.DeleteChannelListener
import io.getstream.chat.android.client.plugin.listeners.DeleteMessageListener
import io.getstream.chat.android.client.plugin.listeners.DeleteReactionListener
import io.getstream.chat.android.client.plugin.listeners.GetMessageListener
import io.getstream.chat.android.client.plugin.listeners.HideChannelListener
import io.getstream.chat.android.client.plugin.listeners.QueryMembersListener
import io.getstream.chat.android.client.plugin.listeners.SendAttachmentListener
import io.getstream.chat.android.client.plugin.listeners.SendGiphyListener
import io.getstream.chat.android.client.plugin.listeners.SendMessageListener
import io.getstream.chat.android.client.plugin.listeners.ShuffleGiphyListener
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.User
import io.getstream.log.taggedLogger
import kotlinx.coroutines.SupervisorJob
import kotlin.reflect.KClass

/**
 * Implementation of [PluginFactory] that provides [OfflinePlugin].
 *
 * @param appContext [Context]
 * @param ignoredChannelTypes Set of channel types that should be ignored by the offline plugin.
 * @param isLocalUnreadCountEnabled Whether the on-device unread count tracking is enabled.
 * @param now Not used.
 */
@InternalStreamChatApi
public class StreamOfflinePluginFactory @JvmOverloads constructor(
    private val appContext: Context,
    private val ignoredChannelTypes: Set<String> = emptySet(),
    private val isLocalUnreadCountEnabled: Boolean = false,
    @Suppress("UNUSED_PARAMETER") now: () -> Long = { System.currentTimeMillis() },
) : PluginFactory, RepositoryFactory.Provider {

    // Whether the database is kept in memory only, where nothing is retried after a failure.
    private var inMemory: Boolean = false

    // The most messages a channel of each type keeps stored, see [inMemoryMessageLimits].
    private var inMemoryMessageLimits: Map<String, Int> = emptyMap()

    internal constructor(
        appContext: Context,
        ignoredChannelTypes: Set<String>,
        isLocalUnreadCountEnabled: Boolean,
        inMemory: Boolean,
        inMemoryMessageLimits: Map<String, Int>,
    ) : this(appContext, ignoredChannelTypes, isLocalUnreadCountEnabled) {
        this.inMemory = inMemory
        this.inMemoryMessageLimits = inMemoryMessageLimits
    }

    private val logger by taggedLogger("Chat:OfflinePluginFactory")

    @InternalStreamChatApi
    override fun <T : Any> resolveDependency(klass: KClass<T>): T? {
        return when (klass) {
            else -> null
        }
    }

    override fun createRepositoryFactory(user: User): RepositoryFactory {
        logger.d { "[createRepositoryFactory] user.id: '${user.id}'" }
        return DatabaseRepositoryFactory(
            database = createDatabase(appContext, user),
            currentUser = user,
            scope = ChatClient.instance().inheritScope { SupervisorJob(it) },
            ignoredChannelTypes = ignoredChannelTypes,
            isLocalUnreadCountEnabled = isLocalUnreadCountEnabled,
            messageLimits = inMemoryMessageLimits,
        )
    }

    /**
     * Creates a [Plugin]
     *
     * @return The [Plugin] instance.
     */
    override fun get(user: User): Plugin {
        logger.d { "[get] user.id: ${user.id}" }
        return createOfflinePlugin(user)
    }

    /**
     * Tries to get cached [OfflinePlugin] instance for the user if it exists or
     * creates the new [OfflinePlugin] and initialized its dependencies.
     *
     * This method must be called after the user is set in the SDK.
     */
    @Suppress("LongMethod")
    private fun createOfflinePlugin(user: User): OfflinePlugin {
        logger.v { "[createOfflinePlugin] user.id: ${user.id}" }

        val chatClient = ChatClient.instance()
        val clientState = chatClient.clientState
        val repositoryFacade = chatClient.repositoryFacade
        val store = repositoryFacade.store

        val queryChannelListener = QueryChannelListenerDatabase(repositoryFacade)

        val threadQueryListener = ThreadQueryListenerDatabase(store, repositoryFacade, repositoryFacade)

        val editMessageListener = EditMessageListenerDatabase(
            store = store,
            userRepository = repositoryFacade,
            messageRepository = repositoryFacade,
            clientState = clientState,
        )

        val hideChannelListener: HideChannelListener = HideChannelListenerDatabase(
            store = store,
            channelRepository = repositoryFacade,
            messageRepository = repositoryFacade,
        )

        val deleteReactionListener: DeleteReactionListener = DeleteReactionListenerDatabase(
            store = store,
            clientState = clientState,
            reactionsRepository = repositoryFacade,
            messageRepository = repositoryFacade,
        )

        val sendReactionListener = SendReactionListenerDatabase(
            store = store,
            clientState = clientState,
            messageRepository = repositoryFacade,
            reactionsRepository = repositoryFacade,
            userRepository = repositoryFacade,
            ignoredChannelTypes = ignoredChannelTypes,
            requiresStoredMessage = !inMemory,
        )

        val deleteMessageListener: DeleteMessageListener = DeleteMessageListenerDatabase(
            store = store,
            clientState = clientState,
            messageRepository = repositoryFacade,
            userRepository = repositoryFacade,
        )

        val deleteMessageForMeListener = DeleteMessageForMeListenerDatabase(
            store = store,
            clientState = clientState,
            messageRepository = repositoryFacade,
        )

        val sendMessageListener: SendMessageListener = SendMessageListenerDatabase(
            store = store,
            userRepository = repositoryFacade,
            messageRepository = repositoryFacade,
            clientState = clientState,
        )

        val sendAttachmentListener: SendAttachmentListener = SendAttachmentsListenerDatabase(
            store,
            repositoryFacade,
            repositoryFacade,
        )

        val shuffleGiphyListener: ShuffleGiphyListener = ShuffleGiphyListenerDatabase(
            store = store,
            userRepository = repositoryFacade,
            messageRepository = repositoryFacade,
        )

        val sendGiphyListener: SendGiphyListener = SendGiphyListenerDatabase(
            store = store,
            userRepository = repositoryFacade,
            messageRepository = repositoryFacade,
        )

        val queryMembersListener: QueryMembersListener = QueryMembersListenerDatabase(
            store,
            repositoryFacade,
            repositoryFacade,
        )

        val createChannelListener: CreateChannelListener = CreateChannelListenerDatabase(
            clientState = clientState,
            repos = repositoryFacade,
            userRepository = repositoryFacade,
        )

        val deleteChannelListener: DeleteChannelListener = DeleteChannelListenerDatabase(
            clientState = clientState,
            channelRepository = repositoryFacade,
            userRepository = repositoryFacade,
        )

        val getMessageListener: GetMessageListener = GetMessageListenerDatabase(
            repositoryFacade = repositoryFacade,
        )

        val fetchCurrentUserListener = FetchCurrentUserListenerDatabase(
            store = store,
            userRepository = repositoryFacade,
        )

        val queryThreadsListener = QueryThreadsListenerDatabase(
            store = store,
            threadsRepository = repositoryFacade,
        )

        val draftMessageListener = DraftMessageListenerDatabase(
            store = store,
            messageRepository = repositoryFacade,
            retriesFailedDrafts = !inMemory,
        )

        return OfflinePlugin(
            activeUser = user,
            queryChannelListener = queryChannelListener,
            threadQueryListener = threadQueryListener,
            editMessageListener = editMessageListener,
            hideChannelListener = hideChannelListener,
            deleteReactionListener = deleteReactionListener,
            sendReactionListener = sendReactionListener,
            deleteMessageListener = deleteMessageListener,
            deleteMessageForMeListener = deleteMessageForMeListener,
            sendMessageListener = sendMessageListener,
            sendAttachmentListener = sendAttachmentListener,
            shuffleGiphyListener = shuffleGiphyListener,
            sendGiphyListener = sendGiphyListener,
            queryMembersListener = queryMembersListener,
            createChannelListener = createChannelListener,
            deleteChannelListener = deleteChannelListener,
            getMessageListener = getMessageListener,
            fetchCurrentUserListener = fetchCurrentUserListener,
            queryThreadsListener = queryThreadsListener,
            draftMessageListener = draftMessageListener,
        )
    }

    private fun createDatabase(
        context: Context,
        user: User,
    ): ChatDatabase {
        return if (inMemory) {
            ChatDatabase.getInMemoryDatabase(context, user.id)
        } else {
            ChatDatabase.getDatabase(context, user.id)
        }
    }
}

/**
 * The most messages a channel of each type keeps stored, by channel type. Only a database kept in memory is limited,
 * so there are none with offline support enabled.
 */
internal fun ChatClientConfig.inMemoryMessageLimits(): Map<String, Int> = when {
    offlineEnabled -> emptyMap()
    // The first limit of a type wins, as it does for the messages kept in state.
    else ->
        messageLimitConfig.channelMessageLimits
            .groupBy({ it.channelType }, { it.baseLimit })
            .mapValues { (_, limits) -> limits.first() }
}
