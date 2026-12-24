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

package io.getstream.chat.android.client.internal.state.plugin.factory

import android.content.Context
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.ChatClientConfig
import io.getstream.chat.android.client.api.MessageBufferConfig
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.internal.state.errorhandler.StateErrorHandlerFactory
import io.getstream.chat.android.client.internal.state.event.handler.grouped.internal.GroupedUnreadChannelsUpdater
import io.getstream.chat.android.client.internal.state.event.handler.internal.EventHandler
import io.getstream.chat.android.client.internal.state.event.handler.internal.EventHandlerSequential
import io.getstream.chat.android.client.internal.state.plugin.internal.StatePlugin
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelUpdateResponseHandler
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.ChannelsWatcher
import io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal.refreshChannelsOnScheduledMessages
import io.getstream.chat.android.client.internal.state.plugin.logic.querythreads.internal.ThreadResponseHandler
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.followCurrentUserState
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.followDraftMessages
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.followLiveLocations
import io.getstream.chat.android.client.internal.state.plugin.state.internal.TypingStore
import io.getstream.chat.android.client.internal.state.sync.internal.PendingMessagePins
import io.getstream.chat.android.client.internal.state.sync.internal.SyncManager
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.plugin.Plugin
import io.getstream.chat.android.client.plugin.factory.PluginFactory
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.core.internal.coroutines.DispatcherProvider
import io.getstream.chat.android.models.User
import io.getstream.log.StreamLog
import io.getstream.log.taggedLogger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlin.reflect.KClass

/**
 * Implementation of [PluginFactory] that provides [StatePlugin].
 *
 * @param config [ChatClientConfig] Configuration of persistence of the SDK.
 * @param appContext [Context]
 */
@InternalStreamChatApi
public class StreamStatePluginFactory(
    private val config: ChatClientConfig,
    private val appContext: Context,
) : PluginFactory {
    private val logger by taggedLogger("Chat:StatePluginFactory")

    @InternalStreamChatApi
    override fun <T : Any> resolveDependency(klass: KClass<T>): T? {
        return when (klass) {
            ChatClientConfig::class -> config as T
            else -> null
        }
    }

    /**
     * Creates a [Plugin]
     *
     * @return The [Plugin] instance.
     */
    override fun get(user: User): Plugin {
        logger.d { "[get] user.id: ${user.id}" }
        return createStatePlugin(user)
    }

    private fun createStatePlugin(user: User): StatePlugin {
        val exceptionHandler = CoroutineExceptionHandler { context, throwable ->
            StreamLog.e("StreamStatePlugin", throwable) {
                "[uncaughtCoroutineException] throwable: $throwable, context: $context"
            }
        }
        val scope = ChatClient.instance().inheritScope { parentJob ->
            SupervisorJob(parentJob) + DispatcherProvider.IO + exceptionHandler
        }
        val typingStore = TypingStore(scope)
        val globalState = MutableGlobalState(user.id, typingChannels = typingStore.channels)
        return createStatePlugin(user, scope, globalState, typingStore)
    }

    @SuppressWarnings("LongMethod")
    private fun createStatePlugin(
        user: User,
        scope: CoroutineScope,
        mutableGlobalState: MutableGlobalState,
        typingStore: TypingStore,
    ): StatePlugin {
        logger.v { "[createStatePlugin] user.id: ${user.id}" }
        val chatClient = ChatClient.instance()
        val repositoryFacade = chatClient.repositoryFacade
        val clientState = chatClient.clientState
        mutableGlobalState.followCurrentUserState(repositoryFacade, scope, clientState.user)
        mutableGlobalState.followDraftMessages(repositoryFacade, scope)
        mutableGlobalState.followLiveLocations(repositoryFacade, scope)

        val stateRegistry = StateRegistry(
            userStateFlow = clientState.user,
            latestUsers = repositoryFacade.observeLatestUsers(),
            activeLiveLocations = mutableGlobalState.activeLiveLocations,
            job = scope.coroutineContext.job,
            now = config.now,
            scope = scope,
            messageLimitConfig = config.messageLimitConfig,
            mutedUsers = mutableGlobalState.muted,
            useLegacyChannelState = config.useLegacyChannelLogic,
            isLocalUnreadCountEnabled = config.isLocalUnreadCountEnabled,
            scheduledMessages = chatClient.scheduledMessages,
            typingChannels = typingStore.channels,
            typingThreads = typingStore.threads,
            channelMutes = mutableGlobalState.channelMutes,
        )

        val isQueryingFree = MutableStateFlow(true)

        val logic = LogicRegistry(
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            userPresence = config.userPresence,
            repos = repositoryFacade,
            client = chatClient,
            coroutineScope = scope,
            now = config.now,
            useLegacyChannelLogic = config.useLegacyChannelLogic,
            isLocalUnreadCountEnabled = config.isLocalUnreadCountEnabled,
        )

        chatClient.logicRegistry = logic
        chatClient.channelUpdateResponseHandler = ChannelUpdateResponseHandler(
            logic = logic,
            repos = repositoryFacade,
            mutableGlobalState = mutableGlobalState,
            getCurrentUserId = { clientState.user.value?.id },
        )
        chatClient.threadResponseHandler = ThreadResponseHandler(logic = logic, repos = repositoryFacade)
        val pendingMessagePins = PendingMessagePins(
            logic = logic,
            sendPin = { messageId, set -> chatClient.partialUpdateMessage(messageId, set).await() },
            getCurrentUser = { clientState.user.value },
            isNetworkAvailable = { clientState.isNetworkAvailable },
        )
        chatClient.pendingMessagePins = pendingMessagePins
        scope.refreshChannelsOnScheduledMessages(chatClient.scheduledMessages, logic::getActiveQueryChannelsLogic)

        val groupedUnreadChannelsUpdater = GroupedUnreadChannelsUpdater(
            stateRegistry = stateRegistry,
            currentUserId = user.id,
        )

        val syncManager = SyncManager(
            currentUserId = user.id,
            scope = scope,
            chatClient = chatClient,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            repos = repositoryFacade,
            logicRegistry = logic,
            stateRegistry = stateRegistry,
            userPresence = config.userPresence,
            isAutomaticSyncOnReconnectEnabled = config.isAutomaticSyncOnReconnectEnabled,
            syncMaxThreshold = config.syncMaxThreshold,
            serverClockOffset = chatClient.serverClockOffset,
            now = { System.currentTimeMillis() },
            pendingMessagePins = pendingMessagePins,
            retriesFailedEntities = config.offlineEnabled,
        )

        val eventHandler: EventHandler = createEventHandler(
            user = user,
            scope = scope,
            client = chatClient,
            logicRegistry = logic,
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            repos = repositoryFacade,
            groupedUnreadChannelsUpdater = groupedUnreadChannelsUpdater,
            syncedEvents = syncManager.syncedEvents,
            sideEffect = syncManager::awaitSyncing,
            bufferConfig = config.messageLimitConfig.messageBufferConfig,
            isLocalUnreadCountEnabled = config.isLocalUnreadCountEnabled,
            typingStore = typingStore,
        )

        val stateErrorHandlerFactory = StateErrorHandlerFactory(
            scope = scope,
            logicRegistry = logic,
            clientState = clientState,
            repositoryFacade = repositoryFacade,
            retriesFailedEntities = config.offlineEnabled,
        )

        return StatePlugin(
            errorHandlerFactory = stateErrorHandlerFactory,
            logic = logic,
            repositoryFacade = repositoryFacade,
            clientState = clientState,
            stateRegistry = stateRegistry,
            syncManager = syncManager,
            eventHandler = eventHandler,
            mutableGlobalState = mutableGlobalState,
            groupedUnreadChannelsUpdater = groupedUnreadChannelsUpdater,
            queryingChannelsFree = isQueryingFree,
            chatClientConfig = config,
        )
    }

    @Suppress("LongMethod", "LongParameterList")
    private fun createEventHandler(
        user: User,
        scope: CoroutineScope,
        client: ChatClient,
        logicRegistry: LogicRegistry,
        stateRegistry: StateRegistry,
        clientState: ClientState,
        mutableGlobalState: MutableGlobalState,
        repos: RepositoryFacade,
        groupedUnreadChannelsUpdater: GroupedUnreadChannelsUpdater,
        sideEffect: suspend () -> Unit,
        syncedEvents: Flow<List<ChatEvent>>,
        bufferConfig: MessageBufferConfig,
        isLocalUnreadCountEnabled: Boolean,
        typingStore: TypingStore,
    ): EventHandler {
        return EventHandlerSequential(
            scope = scope,
            currentUserId = user.id,
            subscribeForEvents = { listener -> client.subscribeInternal(listener) },
            holdSubscribeCallbacks = client::holdSubscribeCallbacks,
            logicRegistry = logicRegistry,
            channelsWatcher = ChannelsWatcher(client),
            stateRegistry = stateRegistry,
            clientState = clientState,
            mutableGlobalState = mutableGlobalState,
            repos = repos,
            groupedUnreadChannelsUpdater = groupedUnreadChannelsUpdater,
            syncedEvents = syncedEvents,
            sideEffect = sideEffect,
            bufferConfig = bufferConfig,
            isLocalUnreadCountEnabled = isLocalUnreadCountEnabled,
            typingStore = typingStore,
        )
    }
}
