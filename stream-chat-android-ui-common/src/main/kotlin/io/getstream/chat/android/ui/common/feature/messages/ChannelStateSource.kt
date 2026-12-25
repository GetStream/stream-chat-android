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

package io.getstream.chat.android.ui.common.feature.messages

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.state.state
import io.getstream.chat.android.client.api.state.watchChannelAsState
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.client.errors.cause.StreamChannelNotFoundException
import io.getstream.chat.android.client.extensions.cidToTypeAndId
import io.getstream.chat.android.client.query.CreateChannelParams
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.ui.common.state.messages.ChannelCreation
import io.getstream.log.taggedLogger
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The state of the channel a channel screen shows, created when [channelCreation] says.
 *
 * With [ChannelCreation.OnOpen] it watches the channel right away, which creates it if it doesn't exist. With
 * [ChannelCreation.OnFirstMessage] it first looks the channel up without creating it: a channel that exists is
 * watched, one that doesn't is shown from its local state until [createChannelIfNeeded] creates it. Offline, the
 * lookup can't tell, so the channel is shown empty until the connection is back or the first message is sent.
 *
 * @param cid The full channel id, i.e. "messaging:123".
 * @param channelCreation When the channel is created.
 * @param messageLimit The number of messages loaded when the channel is watched.
 * @param aroundMessageId The id of the message the first page of messages is loaded around, if any.
 * @param chatClient The client used to look up, create and watch the channel.
 * @param scope The scope the lookup and the watch run in. [cancel] stops the lookup when the screen is gone.
 */
@InternalStreamChatApi
public class ChannelStateSource(
    private val cid: String,
    private val channelCreation: ChannelCreation,
    private val messageLimit: Int,
    private val aroundMessageId: String?,
    private val chatClient: ChatClient,
    private val scope: CoroutineScope,
) {

    private val logger by taggedLogger("Chat:ChannelStateSource")

    private val creationMutex = Mutex()
    private val lookupScope = scope + SupervisorJob(scope.coroutineContext[Job])
    private var lookupJob: Job? = null

    /** Completed once the first lookup has settled, so that a send doesn't create a channel that exists. */
    private val firstLookup = CompletableDeferred<Unit>()

    private val _isChannelCreated = MutableStateFlow(channelCreation is ChannelCreation.OnOpen)

    /**
     * Whether the channel exists, or is being created on the server. Until it is, nothing the screen does may query
     * the channel, since querying it creates it.
     */
    public val isChannelCreated: StateFlow<Boolean> = _isChannelCreated.asStateFlow()

    /**
     * Holds the flow the state currently comes from. It also keeps the watched flow referenced, as the client tracks
     * it weakly to watch the channel again after a reconnect.
     */
    private val source = MutableStateFlow<StateFlow<ChannelState?>>(MutableStateFlow(null))

    /**
     * The state of the channel, or null until it is available.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    public val channelState: StateFlow<ChannelState?> = when (channelCreation) {
        is ChannelCreation.OnOpen -> watchChannel()
        // Switching to the watched flow must not briefly empty the screen while the watch starts.
        is ChannelCreation.OnFirstMessage -> source.flatMapLatest { it }.filterNotNull()
            .stateIn(lookupScope, SharingStarted.Eagerly, null)
    }

    init {
        if (channelCreation is ChannelCreation.OnFirstMessage) {
            lookupJob = lookupScope.launch {
                try {
                    lookUpChannel()
                } finally {
                    firstLookup.complete(Unit)
                }
            }
        } else {
            firstLookup.complete(Unit)
        }
    }

    /**
     * Stops looking the channel up, for when the screen is gone. A channel already watched stays watched, as with
     * [ChannelCreation.OnOpen].
     */
    public fun cancel() {
        lookupScope.cancel()
    }

    /**
     * Creates the channel with the members and data of [ChannelCreation.OnFirstMessage] if it isn't created yet, then
     * watches it. Calls made together share one creation.
     *
     * Offline, the channel is stored locally and created on the server once the connection is back, as with
     * [ChatClient.createChannel].
     *
     * @return The result of the creation, or success if the channel was already created.
     */
    public suspend fun createChannelIfNeeded(): Result<Unit> {
        val creation = channelCreation as? ChannelCreation.OnFirstMessage ?: return Result.Success(Unit)
        firstLookup.await()
        return creationMutex.withLock { createChannel(creation) }
    }

    private suspend fun createChannel(creation: ChannelCreation.OnFirstMessage): Result<Unit> {
        if (_isChannelCreated.value) return Result.Success(Unit)
        logger.d { "[createChannelIfNeeded] cid: $cid, members: ${creation.members.size}" }
        val (channelType, channelId) = cid.cidToTypeAndId()
        val params = CreateChannelParams(members = creation.members, extraData = creation.extraData)
        return when (val result = chatClient.createChannel(channelType, channelId, params).await()) {
            is Result.Success -> {
                lookupJob?.cancel()
                showWatchedChannel()
                Result.Success(Unit)
            }
            is Result.Failure -> {
                logger.e { "[createChannelIfNeeded] cid: $cid, error: ${result.value.message}" }
                result
            }
        }
    }

    /**
     * Shows the channel watched if it exists, else its local state. When the lookup fails, for example offline, the
     * channel is shown from its local state and looked up again on the next connection, unless it was created first.
     */
    private suspend fun lookUpChannel() {
        chatClient.clientState.initializationState.first { it == InitializationState.COMPLETE }
        while (true) {
            val result = chatClient.getChannel(cid).await()
            val exists = when (result) {
                is Result.Success -> true
                is Result.Failure -> if (result.value.isChannelNotFound()) false else null
            }
            creationMutex.withLock {
                if (_isChannelCreated.value) return
                when (exists) {
                    true -> showWatchedChannel()
                    else -> showUncreatedChannel()
                }
            }
            firstLookup.complete(Unit)
            if (exists != null) return
            logger.w { "[lookUpChannel] cid: $cid, lookup failed: ${(result as Result.Failure).value.message}" }
            chatClient.clientState.connectionState
                .dropWhile { it is ConnectionState.Connected }
                .first { it is ConnectionState.Connected }
        }
    }

    /**
     * The capabilities of the current user in the channel: [serverCapabilities] once the server reported them, else
     * [UNCREATED_CHANNEL_CAPABILITIES] while the channel isn't created, or was created offline and isn't on the
     * server yet, so that the user can keep writing.
     */
    public fun ownCapabilities(isChannelCreated: Boolean, serverCapabilities: Set<String>): Set<String> = when {
        channelCreation is ChannelCreation.OnOpen -> serverCapabilities
        !isChannelCreated || serverCapabilities.isEmpty() -> UNCREATED_CHANNEL_CAPABILITIES
        else -> serverCapabilities
    }

    private fun showWatchedChannel() {
        _isChannelCreated.value = true
        source.value = watchChannel()
    }

    private fun showUncreatedChannel() {
        if (source.value.value != null) return
        val (channelType, channelId) = cid.cidToTypeAndId()
        // A registered state would be watched by the sync after a reconnect, which creates the channel.
        val state = chatClient.state.activeChannel(channelType, channelId)
            ?: chatClient.state.untrackedChannel(channelType, channelId)
        source.value = MutableStateFlow(state)
    }

    private fun watchChannel(): StateFlow<ChannelState?> = if (aroundMessageId != null) {
        chatClient.watchChannelAsState(cid, messageLimit, aroundMessageId, scope)
    } else {
        chatClient.watchChannelAsState(cid, messageLimit, scope)
    }

    private fun Error.isChannelNotFound(): Boolean =
        this is Error.ThrowableError && cause is StreamChannelNotFoundException

    public companion object {
        /**
         * The capabilities of the current user in a channel that isn't created yet: enough to write the first message.
         * Once the channel is created, the server's capabilities apply.
         */
        public val UNCREATED_CHANNEL_CAPABILITIES: Set<String> = setOf(
            ChannelCapabilities.SEND_MESSAGE,
            ChannelCapabilities.SEND_REPLY,
            ChannelCapabilities.SEND_LINKS,
            ChannelCapabilities.UPLOAD_FILE,
        )
    }
}
