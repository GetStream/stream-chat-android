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

package io.getstream.chat.android.client

import android.content.Context
import android.util.Log
import androidx.annotation.CheckResult
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC
import androidx.media3.exoplayer.ExoPlayer
import io.getstream.chat.android.client.ChatClient.Companion.MAX_COOLDOWN_TIME_SECONDS
import io.getstream.chat.android.client.api.ChatApi
import io.getstream.chat.android.client.api.ChatApiConfig
import io.getstream.chat.android.client.api.ChatClientConfig
import io.getstream.chat.android.client.api.ErrorCall
import io.getstream.chat.android.client.api.models.GetThreadOptions
import io.getstream.chat.android.client.api.models.PinnedMessagesPagination
import io.getstream.chat.android.client.api.models.QueryChannelRequest
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryChannelsResult
import io.getstream.chat.android.client.api.models.QueryThreadsRequest
import io.getstream.chat.android.client.api.models.QueryUsersRequest
import io.getstream.chat.android.client.api.models.SendActionRequest
import io.getstream.chat.android.client.api.models.UpdatePollRequest
import io.getstream.chat.android.client.api.models.WatchChannelRequest
import io.getstream.chat.android.client.api.models.identifier.AddDeviceIdentifier
import io.getstream.chat.android.client.api.models.identifier.ConnectUserIdentifier
import io.getstream.chat.android.client.api.models.identifier.DeleteDeviceIdentifier
import io.getstream.chat.android.client.api.models.identifier.DeleteMessageForMeIdentifier
import io.getstream.chat.android.client.api.models.identifier.DeleteMessageIdentifier
import io.getstream.chat.android.client.api.models.identifier.DeleteReactionIdentifier
import io.getstream.chat.android.client.api.models.identifier.GetDevicesIdentifier
import io.getstream.chat.android.client.api.models.identifier.GetMessageIdentifier
import io.getstream.chat.android.client.api.models.identifier.GetRepliesIdentifier
import io.getstream.chat.android.client.api.models.identifier.GetRepliesMoreIdentifier
import io.getstream.chat.android.client.api.models.identifier.HideChannelIdentifier
import io.getstream.chat.android.client.api.models.identifier.MarkAllReadIdentifier
import io.getstream.chat.android.client.api.models.identifier.MarkReadIdentifier
import io.getstream.chat.android.client.api.models.identifier.QueryChannelIdentifier
import io.getstream.chat.android.client.api.models.identifier.QueryChannelsIdentifier
import io.getstream.chat.android.client.api.models.identifier.QueryMembersIdentifier
import io.getstream.chat.android.client.api.models.identifier.SendEventIdentifier
import io.getstream.chat.android.client.api.models.identifier.SendGiphyIdentifier
import io.getstream.chat.android.client.api.models.identifier.SendMessageIdentifier
import io.getstream.chat.android.client.api.models.identifier.SendReactionIdentifier
import io.getstream.chat.android.client.api.models.identifier.ShuffleGiphyIdentifier
import io.getstream.chat.android.client.api.models.identifier.UpdateMessageIdentifier
import io.getstream.chat.android.client.api.models.identifier.getNewerRepliesIdentifier
import io.getstream.chat.android.client.api.models.identifier.getRepliesAroundIdentifier
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.api2.mapping.DtoMapping
import io.getstream.chat.android.client.attachment.AttachmentUploader
import io.getstream.chat.android.client.attachment.AttachmentsSender
import io.getstream.chat.android.client.attachment.MessagePreparer
import io.getstream.chat.android.client.attachment.prepareForUpload
import io.getstream.chat.android.client.audio.AudioPlayer
import io.getstream.chat.android.client.audio.NativeMediaPlayerImpl
import io.getstream.chat.android.client.audio.StreamAudioPlayer
import io.getstream.chat.android.client.cache.internal.VideoMediaCache
import io.getstream.chat.android.client.cdn.CDN
import io.getstream.chat.android.client.cdn.internal.StreamMediaDataSource
import io.getstream.chat.android.client.channel.ChannelClient
import io.getstream.chat.android.client.channel.state.ChannelStateLogicProvider
import io.getstream.chat.android.client.clientstate.DisconnectCause
import io.getstream.chat.android.client.clientstate.UserState
import io.getstream.chat.android.client.clientstate.UserStateService
import io.getstream.chat.android.client.debugger.ChatClientDebugger
import io.getstream.chat.android.client.debugger.SendMessageDebugger
import io.getstream.chat.android.client.debugger.StubChatClientDebugger
import io.getstream.chat.android.client.di.ChatModule
import io.getstream.chat.android.client.errorhandler.ErrorHandler
import io.getstream.chat.android.client.errorhandler.onCreateChannelError
import io.getstream.chat.android.client.errorhandler.onMessageError
import io.getstream.chat.android.client.errorhandler.onQueryMembersError
import io.getstream.chat.android.client.errorhandler.onReactionError
import io.getstream.chat.android.client.errors.ChatErrorCode
import io.getstream.chat.android.client.errors.cause.StreamChannelNotFoundException
import io.getstream.chat.android.client.errors.isMessageWindowExpiredError
import io.getstream.chat.android.client.events.ChatEvent
import io.getstream.chat.android.client.events.ConnectedEvent
import io.getstream.chat.android.client.events.ConnectingEvent
import io.getstream.chat.android.client.events.DisconnectedEvent
import io.getstream.chat.android.client.events.HasOwnUser
import io.getstream.chat.android.client.events.MessageMarkAddedEvent
import io.getstream.chat.android.client.events.NewMessageEvent
import io.getstream.chat.android.client.events.NotificationChannelMutesUpdatedEvent
import io.getstream.chat.android.client.events.NotificationMutesUpdatedEvent
import io.getstream.chat.android.client.events.NotificationReminderDueEvent
import io.getstream.chat.android.client.events.UserEvent
import io.getstream.chat.android.client.extensions.ATTACHMENT_TYPE_FILE
import io.getstream.chat.android.client.extensions.ATTACHMENT_TYPE_IMAGE
import io.getstream.chat.android.client.extensions.cidToTypeAndId
import io.getstream.chat.android.client.extensions.extractBaseUrl
import io.getstream.chat.android.client.extensions.getCreatedAtOrNull
import io.getstream.chat.android.client.extensions.internal.hasPendingAttachments
import io.getstream.chat.android.client.extensions.internal.isOlderThanDays
import io.getstream.chat.android.client.header.VersionPrefixHeader
import io.getstream.chat.android.client.helpers.AppSettingManager
import io.getstream.chat.android.client.helpers.CallPostponeHelper
import io.getstream.chat.android.client.interceptor.SendMessageInterceptor
import io.getstream.chat.android.client.internal.file.StreamFileManager
import io.getstream.chat.android.client.internal.offline.plugin.factory.StreamOfflinePluginFactory
import io.getstream.chat.android.client.internal.offline.plugin.factory.inMemoryMessageLimits
import io.getstream.chat.android.client.internal.state.plugin.factory.StreamStatePluginFactory
import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelUpdateResponseHandler
import io.getstream.chat.android.client.internal.state.plugin.logic.querythreads.internal.ThreadResponseHandler
import io.getstream.chat.android.client.internal.state.sync.internal.PendingMessagePins
import io.getstream.chat.android.client.logger.ChatLogLevel
import io.getstream.chat.android.client.logger.ChatLoggerConfigImpl
import io.getstream.chat.android.client.logger.ChatLoggerHandler
import io.getstream.chat.android.client.logger.StreamLogLevelValidator
import io.getstream.chat.android.client.logger.StreamLoggerHandler
import io.getstream.chat.android.client.notifications.ChatNotifications
import io.getstream.chat.android.client.notifications.PushNotificationReceivedListener
import io.getstream.chat.android.client.notifications.handler.ChatNotification
import io.getstream.chat.android.client.notifications.handler.NotificationConfig
import io.getstream.chat.android.client.notifications.handler.NotificationHandler
import io.getstream.chat.android.client.notifications.handler.NotificationHandlerFactory
import io.getstream.chat.android.client.parser2.SyncedEvents
import io.getstream.chat.android.client.parser2.adapters.CustomObjectDtoAdapter
import io.getstream.chat.android.client.parser2.adapters.internal.StreamDateFormatter
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.persistance.repository.factory.RepositoryFactory
import io.getstream.chat.android.client.persistance.repository.noop.NoOpRepositoryFactory
import io.getstream.chat.android.client.persistence.db.ChatClientDatabase
import io.getstream.chat.android.client.persistence.repository.ChatClientRepository
import io.getstream.chat.android.client.plugin.MessageDeliveredPluginFactory
import io.getstream.chat.android.client.plugin.Plugin
import io.getstream.chat.android.client.plugin.factory.PluginFactory
import io.getstream.chat.android.client.plugin.factory.ThrottlingPluginFactory
import io.getstream.chat.android.client.query.AddMembersParams
import io.getstream.chat.android.client.query.CreateChannelParams
import io.getstream.chat.android.client.receipts.MessageReceiptManager
import io.getstream.chat.android.client.receipts.MessageReceiptReporter
import io.getstream.chat.android.client.scheduled.KnownScheduledMessages
import io.getstream.chat.android.client.scheduled.ScheduledMessageManager
import io.getstream.chat.android.client.scope.ClientScope
import io.getstream.chat.android.client.scope.UserScope
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.setup.state.internal.MutableClientState
import io.getstream.chat.android.client.socket.ChatSocket
import io.getstream.chat.android.client.socket.SocketListener
import io.getstream.chat.android.client.token.CacheableTokenProvider
import io.getstream.chat.android.client.token.ConstantTokenProvider
import io.getstream.chat.android.client.token.TokenManager
import io.getstream.chat.android.client.token.TokenManagerImpl
import io.getstream.chat.android.client.token.TokenProvider
import io.getstream.chat.android.client.transformer.ApiModelTransformers
import io.getstream.chat.android.client.uploader.FileTransformer
import io.getstream.chat.android.client.uploader.FileUploader
import io.getstream.chat.android.client.uploader.NoOpFileTransformer
import io.getstream.chat.android.client.uploader.StreamCdnImageMimeTypes
import io.getstream.chat.android.client.user.CredentialConfig
import io.getstream.chat.android.client.user.CurrentUserFetcher
import io.getstream.chat.android.client.user.storage.SharedPreferencesCredentialStorage
import io.getstream.chat.android.client.user.storage.UserCredentialStorage
import io.getstream.chat.android.client.utils.ProgressCallback
import io.getstream.chat.android.client.utils.TokenUtils
import io.getstream.chat.android.client.utils.channel.isChannelBeingCreated
import io.getstream.chat.android.client.utils.internal.ServerClockOffset
import io.getstream.chat.android.client.utils.mergePartially
import io.getstream.chat.android.client.utils.message.ensureId
import io.getstream.chat.android.client.utils.observable.ChatEventsObservable
import io.getstream.chat.android.client.utils.observable.Disposable
import io.getstream.chat.android.client.utils.observable.PublicCallbackHold
import io.getstream.chat.android.client.utils.retry.NoRetryPolicy
import io.getstream.chat.android.client.utils.stringify
import io.getstream.chat.android.core.internal.InternalStreamChatApi
import io.getstream.chat.android.core.internal.StreamHandsOff
import io.getstream.chat.android.core.utils.date.max
import io.getstream.chat.android.models.Answer
import io.getstream.chat.android.models.AppSettings
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.BannedUser
import io.getstream.chat.android.models.BannedUsersSort
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.models.ChatPreferences
import io.getstream.chat.android.models.Config
import io.getstream.chat.android.models.ConnectionData
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.CreatePollParams
import io.getstream.chat.android.models.Device
import io.getstream.chat.android.models.DraftMessage
import io.getstream.chat.android.models.DraftsSort
import io.getstream.chat.android.models.EventType
import io.getstream.chat.android.models.FilterObject
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.Flag
import io.getstream.chat.android.models.GroupedChannels
import io.getstream.chat.android.models.GroupedChannelsGroupQuery
import io.getstream.chat.android.models.GuestUser
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.models.Location
import io.getstream.chat.android.models.Member
import io.getstream.chat.android.models.MemberData
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageMark
import io.getstream.chat.android.models.MessageReminder
import io.getstream.chat.android.models.Mute
import io.getstream.chat.android.models.PendingMessage
import io.getstream.chat.android.models.Poll
import io.getstream.chat.android.models.PollOption
import io.getstream.chat.android.models.PushMessage
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.PushSchedule
import io.getstream.chat.android.models.QueryDraftsResult
import io.getstream.chat.android.models.QueryMessageMarksResult
import io.getstream.chat.android.models.QueryPollAnswersResult
import io.getstream.chat.android.models.QueryPollVotesResult
import io.getstream.chat.android.models.QueryPollsResult
import io.getstream.chat.android.models.QueryReactionsResult
import io.getstream.chat.android.models.QueryRemindersResult
import io.getstream.chat.android.models.QueryScheduledMessagesResult
import io.getstream.chat.android.models.QueryThreadsResult
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.Role
import io.getstream.chat.android.models.RoleType
import io.getstream.chat.android.models.ScheduledMessage
import io.getstream.chat.android.models.ScheduledMessageFailure
import io.getstream.chat.android.models.ScheduledMessageQueryStatus
import io.getstream.chat.android.models.ScheduledMessageStatus
import io.getstream.chat.android.models.SearchAllEntity
import io.getstream.chat.android.models.SearchAllResult
import io.getstream.chat.android.models.SearchMessagesResult
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.Thread
import io.getstream.chat.android.models.ThreadInfo
import io.getstream.chat.android.models.UnreadCounts
import io.getstream.chat.android.models.UploadAttachmentsNetworkType
import io.getstream.chat.android.models.UploadedFile
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.UserBlock
import io.getstream.chat.android.models.UserGroup
import io.getstream.chat.android.models.Vote
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.models.querysort.QuerySorter
import io.getstream.log.AndroidStreamLogger
import io.getstream.log.CompositeStreamLogger
import io.getstream.log.StreamLog
import io.getstream.log.taggedLogger
import io.getstream.result.Error
import io.getstream.result.Result
import io.getstream.result.call.Call
import io.getstream.result.call.CoroutineCall
import io.getstream.result.call.doOnResult
import io.getstream.result.call.doOnStart
import io.getstream.result.call.flatMap
import io.getstream.result.call.map
import io.getstream.result.call.retry
import io.getstream.result.call.retry.RetryPolicy
import io.getstream.result.call.share
import io.getstream.result.call.toUnitCall
import io.getstream.result.call.withPrecondition
import io.getstream.result.flatMapSuspend
import io.getstream.result.onErrorSuspend
import io.getstream.result.onSuccessSuspend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import java.io.File
import java.util.Calendar
import java.util.Date
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.days

/** The `extraData` key of the parent message a thread's typing events carry. */
internal const val EVENT_PARENT_ID_KEY: String = "parent_id"

/**
 * The ChatClient is the main entry point for all low-level operations on chat
 */
@Suppress("NEWER_VERSION_IN_SINCE_KOTLIN", "TooManyFunctions", "LargeClass")
public class ChatClient
@Suppress("LongParameterList")
internal constructor(
    internal val config: ChatApiConfig,
    private val api: ChatApi,
    private val dtoMapping: DtoMapping,
    private val notifications: ChatNotifications,
    private val tokenManager: TokenManager = TokenManagerImpl(),
    private val userCredentialStorage: UserCredentialStorage,
    private val userStateService: UserStateService = UserStateService(),
    private val clientDebugger: ChatClientDebugger = StubChatClientDebugger,
    private val tokenUtils: TokenUtils = TokenUtils,
    private val clientScope: ClientScope,
    private val userScope: UserScope,
    internal val retryPolicy: RetryPolicy,
    private val appSettingsManager: AppSettingManager,
    private val chatSocket: ChatSocket,
    @InternalStreamChatApi
    public val pluginFactories: List<PluginFactory>,
    private val mutableClientState: MutableClientState,
    private val currentUserFetcher: CurrentUserFetcher,
    private val repositoryFactoryProvider: RepositoryFactory.Provider,
    @InternalStreamChatApi
    public val audioPlayer: AudioPlayer,
    private val now: () -> Date = ::Date,
    @InternalStreamChatApi
    public val serverClockOffset: ServerClockOffset,
    private val repository: ChatClientRepository,
    private val messageReceiptReporter: MessageReceiptReporter,
    internal val messageReceiptManager: MessageReceiptManager,
    @InternalStreamChatApi
    public val cdn: CDN? = null,
    @InternalStreamChatApi
    public val videoCache: VideoMediaCache? = null,
    internal val fileTransformer: FileTransformer = NoOpFileTransformer,
) {
    private val logger by taggedLogger(TAG)
    private val fileManager = StreamFileManager()
    private val waitConnection = MutableSharedFlow<Result<ConnectionData>>()
    public val clientState: ClientState = mutableClientState

    private val streamDateFormatter: StreamDateFormatter = StreamDateFormatter()
    private val eventsObservable = ChatEventsObservable(waitConnection, userScope, chatSocket)
    private val eventMutex = Mutex()
    private val channelMutesMutex = Mutex()

    // Keeps concurrent updates from leaving getCurrentUser and clientState with different users.
    private val currentUserMutex = Mutex()

    /**
     * The user's id for which the client is initialized.
     * Used in [initializeClientWithUser] to prevent recreating objects like repository, plugins, etc.
     */
    private val initializedUserId = AtomicReference<String?>(null)

    /**
     * The user of a [setUser] call that is waiting for its first connection. While it is set, that call
     * disconnects on its own failure path.
     */
    private val connectingUser = AtomicReference<User?>(null)

    /**
     * Launches a new coroutine in the [UserScope] without blocking the current thread
     * and returns a reference to the coroutine as a [Job].
     */
    internal fun launch(
        block: suspend CoroutineScope.() -> Unit,
    ) = userScope.launch(block = block)

    /**
     * Inherits the [UserScope] and provides its [Job] as an anchor for children.
     */
    @InternalStreamChatApi
    public fun inheritScope(block: (Job) -> CoroutineContext): CoroutineScope {
        if (userScope.userId.value == null) {
            logger.e { "[inheritScope] userId is null" }
            clientDebugger.onNonFatalErrorOccurred(
                tag = TAG,
                src = "inheritScope",
                desc = "ChatClient::connectUser() must be called before inheriting scope",
                error = Error.GenericError("userScope.userId.value is null"),
            )
        }
        return userScope + block(userScope.coroutineContext.job)
    }

    /**
     * The repositories of the user the client is initialized for. Without one they are empty and store nothing,
     * so reading them never opens a database.
     */
    @InternalStreamChatApi
    public val repositoryFacade: RepositoryFacade
        get() = userRepositoryFacade.get() ?: emptyRepositoryFacade

    /** Set only by [initializeClientWithUser], so a user's repositories are created once. */
    private val userRepositoryFacade = AtomicReference<RepositoryFacade?>(null)

    private val emptyRepositoryFacade: RepositoryFacade by lazy { createRepositoryFacade() }

    private var pushNotificationReceivedListener: PushNotificationReceivedListener =
        PushNotificationReceivedListener { _, _ -> }

    /**
     * The list of plugins added once user is connected.
     *
     * @see [Plugin]
     */
    @Volatile
    @InternalStreamChatApi
    public var plugins: List<Plugin> = emptyList()

    /**
     * Resolves dependency [T] from the [PluginFactory] of type [F].
     *
     * @throws IllegalStateException if the factory was not added or the dependency is not found.
     */
    @Throws(IllegalStateException::class)
    @Suppress("ThrowsCount")
    internal inline fun <reified F : PluginFactory, reified T : Any> resolveFactoryDependency(): T {
        StreamLog.v(TAG) { "[resolveFactoryDependency] F: ${F::class.simpleName}, T: ${T::class.simpleName}" }
        val resolver = pluginFactories.find { plugin ->
            plugin is F
        } ?: throw IllegalStateException(
            "Factory '${F::class.qualifiedName}' was not found. Did you init it within ChatClient?",
        )
        return resolver.resolveDependency(T::class)
            ?: throw IllegalStateException(
                "Dependency '${T::class.qualifiedName}' was not resolved by factory '${F::class.qualifiedName}'",
            )
    }

    /**
     * Resolves dependency [T] from the [Plugin] of type [P].
     * This method can't be called before user is connected because plugins are added only after user
     * connection is completed.
     *
     * @throws IllegalStateException if the plugin was not added or the dependency is not found.
     */
    @Throws(IllegalStateException::class)
    @Suppress("ThrowsCount")
    internal inline fun <reified P : Plugin, reified T : Any> resolvePluginDependency(): T {
        StreamLog.v(TAG) { "[resolvePluginDependency] P: ${P::class.simpleName}, T: ${T::class.simpleName}" }
        // Snapshot plugins BEFORE checking initializationState to avoid a race with disconnect().
        // disconnect() sets initializationState to NOT_INITIALIZED before clearing plugins,
        // so if we snapshot plugins first and then see COMPLETE, the snapshot is guaranteed valid.
        val currentPlugins = plugins
        val initState = awaitInitializationState(RESOLVE_DEPENDENCY_TIMEOUT)
        if (initState != InitializationState.COMPLETE) {
            StreamLog.e(TAG) { "[resolvePluginDependency] failed (initializationState is not COMPLETE): $initState " }
            throw ClientNotInitializedException()
        }
        val resolver = currentPlugins.find { plugin ->
            plugin is P
        } ?: throw IllegalStateException(
            "Plugin '${P::class.qualifiedName}' was not found. Did you init it within ChatClient?",
        )
        return resolver.resolveDependency(T::class)
            ?: throw IllegalStateException(
                "Dependency '${T::class.qualifiedName}' was not resolved by plugin '${P::class.qualifiedName}'",
            )
    }

    @InternalStreamChatApi
    @StreamHandsOff(
        "This method is used to avoid race-condition between plugin initialization and dependency resolution.",
    )
    public fun awaitInitializationState(timeoutMilliseconds: Long): InitializationState? {
        var initState: InitializationState? = clientState.initializationState.value
        var spendTime = 0L
        inheritScope { Job(it) }.launch {
            initState = withTimeoutOrNull(timeoutMilliseconds) {
                clientState.initializationState.first { it == InitializationState.COMPLETE }
            }
        }
        while (initState == InitializationState.INITIALIZING && spendTime < timeoutMilliseconds) {
            java.lang.Thread.sleep(INITIALIZATION_DELAY)
            spendTime += INITIALIZATION_DELAY
        }
        return initState
    }

    /**
     * Error handlers for API calls.
     */
    private val errorHandlers: List<ErrorHandler>
        get() = plugins.mapNotNull { it.getErrorHandler() }.sorted()

    public var logicRegistry: ChannelStateLogicProvider? = null

    /**
     * Stores the responses of the channel changes the current user makes. Set by the state plugin.
     */
    internal var channelUpdateResponseHandler: ChannelUpdateResponseHandler? = null

    /**
     * Stores the threads returned by [getThread] and [partialUpdateThread]. Set by the state plugin.
     */
    internal var threadResponseHandler: ThreadResponseHandler? = null

    /**
     * Keeps the pins and unpins that failed offline, to send them again on the next connection. Set by the state
     * plugin.
     */
    internal var pendingMessagePins: PendingMessagePins? = null

    internal lateinit var attachmentsSender: AttachmentsSender

    private val scheduledMessageManager = ScheduledMessageManager(
        api = api,
        attachmentUploader = AttachmentUploader(this),
        clientState = clientState,
        getRepositoryFacade = { repositoryFacade },
        getActiveChannel = ::activeChannelReadState,
        now = now,
        onSentAsMessage = { message ->
            val (channelType, channelId) = message.cid.cidToTypeAndId()
            plugins.forEach { listener ->
                listener.onMessageSendResult(Result.Success(message), channelType, channelId, message)
            }
        },
    )

    init {
        eventsObservable.subscribeSuspend { event ->
            eventMutex.withLock {
                handleEvent(event)
            }
        }
    }

    private suspend fun handleEvent(event: ChatEvent) {
        when (event) {
            is ConnectedEvent -> {
                logger.i { "[handleEvent] event: ConnectedEvent(userId='${event.me.id}')" }
                val user = event.me
                val connectionId = event.connectionId
                api.setConnection(user.id, connectionId)
                notifications.onSetUser(user)

                mutableClientState.setConnectionState(ConnectionState.Connected)
                mutableClientState.setConfirmedUser(user)
            }

            is NewMessageEvent -> {
                notifications.onChatEvent(event)
                // The receipt can need a network call, so it must not hold up the events behind this one
                userScope.launch { markReceivedMessageAsDelivered(event.message) }
            }

            is NotificationReminderDueEvent -> notifications.onChatEvent(event)

            is ConnectingEvent -> {
                logger.i { "[handleEvent] event: ConnectingEvent" }
                mutableClientState.setConnectionState(ConnectionState.Connecting)
            }

            is DisconnectedEvent -> {
                logger.i { "[handleEvent] event: DisconnectedEvent(disconnectCause=${event.disconnectCause})" }
                api.releaseConnection()
                mutableClientState.setConnectionState(ConnectionState.Offline)
                when (event.disconnectCause) {
                    is DisconnectCause.ConnectionReleased,
                    is DisconnectCause.NetworkNotAvailable,
                    is DisconnectCause.WebSocketNotAvailable,
                    is DisconnectCause.Error,
                    -> {
                    }

                    is DisconnectCause.UnrecoverableError -> {
                        // Like a failed connectUser, this is not a logout: keep the offline data and credentials.
                        // The disconnect cancels the user scope this event runs in, so it must not be cancellable.
                        if (connectingUser.get() == null) {
                            withContext(NonCancellable) {
                                disconnectSuspend(flushPersistence = false)
                            }
                        }
                    }
                }
            }

            else -> Unit // Ignore other events
        }

        scheduledMessageManager.onEvent(event)

        event.extractCurrentUser()?.let { currentUser ->
            setCurrentUser(currentUser)
            storePushNotificationsConfig(
                currentUser.id,
                currentUser.name,
                userStateService.state !is UserState.UserSet,
            )
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun markReceivedMessageAsDelivered(message: Message) {
        try {
            messageReceiptManager.markMessageAsDelivered(message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(e) { "[markReceivedMessageAsDelivered] failed for message ${message.id}" }
        }
    }

    /**
     * The config, reads and own capabilities of the channel as held in memory by the state plugin, or null if it has
     * no state for it. Never creates the state.
     */
    private fun activeChannelReadState(cid: String): Channel? =
        // Not resolvePluginDependency: it waits for initialization and throws, and this runs for every new message
        plugins.firstNotNullOfOrNull { it.resolveDependency(StateRegistry::class) }?.activeChannelReadState(cid)

    /** Registers [device] for push for the current user. */
    internal fun setPushDevice(device: Device) {
        // Until the server returns the user, its devices are the last stored ones, which it may no longer have.
        val user = getCurrentUser()?.let { mutableClientState.confirmedUser ?: it.copy(devices = emptyList()) }
        notifications.setDevice(user, device)
    }

    /**
     * Sets [user] as the current user, for both [getCurrentUser] and [clientState].
     *
     * @param confirmed Whether the server returned [user] as the current user.
     */
    private suspend fun setCurrentUser(user: User, confirmed: Boolean = false) = currentUserMutex.withLock {
        // Client state first, so a user the server returned never shows in getCurrentUser before it is confirmed.
        if (confirmed) mutableClientState.setConfirmedUser(user) else mutableClientState.setUser(user)
        userStateService.onUserUpdated(user)
    }

    /**
     * Either entirely extracts current user from the event
     * or merges the one from the event into the existing current user.
     */
    private fun ChatEvent.extractCurrentUser(): User? {
        return when (this) {
            is HasOwnUser -> me
            is UserEvent -> getCurrentUser()
                ?.takeIf { it.id == user.id }
                ?.mergePartially(user)

            else -> null
        }
    }

    //region Set user

    /**
     * Initializes [ChatClient] for a specific user. The [tokenProvider] implementation is used
     * for the initial token, and it's also invoked whenever the user's token has expired, to
     * fetch a new token.
     *
     * @param user The user to set.
     * @param tokenProvider A [TokenProvider] implementation.
     * @param timeoutMilliseconds A timeout in milliseconds when the process will be aborted.
     *
     * @return [Result] of [ConnectionData] with the info of the established connection or a detailed error.
     */
    private suspend fun setUser(
        user: User,
        tokenProvider: TokenProvider,
        timeoutMilliseconds: Long?,
    ): Result<ConnectionData> =
        try {
            setUserOrDisconnect(user, tokenProvider, timeoutMilliseconds)
        } finally {
            connectingUser.compareAndSet(user, null)
        }

    @Suppress("LongMethod")
    private suspend fun setUserOrDisconnect(
        user: User,
        tokenProvider: TokenProvider,
        timeoutMilliseconds: Long?,
    ): Result<ConnectionData> {
        val isAnonymous = user == anonUser
        val cacheableTokenProvider = CacheableTokenProvider(tokenProvider)
        val userState = userStateService.state
        val token = cacheableTokenProvider.loadToken()

        return when {
            token.isBlank() -> {
                logger.e {
                    "The token provided by the TokenProvider is empty; unable to connect the user"
                }
                // Keep the existing message unchanged for backwards compatibility (callers may
                // match on it); the distinct `code` is what differentiates this from a real mismatch.
                Result.Failure(
                    Error.GenericError(
                        message = "The user_id provided on the JWT token doesn't match " +
                            "with the current user you try to connect",
                        code = ChatErrorCode.UNDEFINED_TOKEN.code,
                    ),
                )
            }

            tokenUtils.getUserId(token) != user.id -> {
                logger.e {
                    "The user_id provided on the JWT token doesn't match with the current user you try to connect"
                }
                Result.Failure(
                    Error.GenericError(
                        message = "The user_id provided on the JWT token doesn't match " +
                            "with the current user you try to connect",
                        code = ChatErrorCode.INVALID_TOKEN.code,
                    ),
                )
            }

            userState is UserState.NotSet -> {
                logger.v { "[setUser] user is NotSet" }
                val isReplacingUser = initializedUserId.get().let { it != null && it != user.id }
                // The receipts are stored for the whole app, so the ones the other user queued would be reported
                // as this user.
                if (isReplacingUser) repository.clear()
                val replacedRepositoryFacade = userRepositoryFacade.get().takeIf { isReplacingUser }
                mutableClientState.setUser(user)
                initializeClientWithUser(user, cacheableTokenProvider, isAnonymous)
                // A database kept in memory holds the data of one session only, and no disconnect ends this one.
                if (!config.offlineEnabled) replacedRepositoryFacade?.clearAndClose()
                // After the repositories are the ones of this user, so a start of the other user still to run loads
                // them, and before this user is set, so no scheduled message change goes to the other user.
                if (isReplacingUser) scheduledMessageManager.stop()
                startScheduledMessages()
                userStateService.onSetUser(user, isAnonymous)
                // After the user is set, as only a set user can be updated.
                showStoredUser(user)
                connectingUser.set(user)
                chatSocket.connectUser(user, isAnonymous)
                mutableClientState.setInitializationState(InitializationState.COMPLETE)
                waitFirstConnection(timeoutMilliseconds)
            }

            userState is UserState.UserSet -> {
                logger.w {
                    "[setUser] Trying to set user without disconnecting the previous one - " +
                        "make sure that previously set user is disconnected."
                }
                when {
                    userState.user.id != user.id -> {
                        logger.e { "[setUser] Trying to set different user without disconnect previous one." }
                        Result.Failure(
                            Error.GenericError(
                                "User cannot be set until the previous one is disconnected.",
                            ),
                        )
                    }

                    else -> {
                        getConnectionId()?.let {
                            mutableClientState.setInitializationState(InitializationState.COMPLETE)
                            Result.Success(ConnectionData(userState.user, it))
                        }
                            ?: run {
                                logger.e {
                                    "[setUser] Trying to connect the same user twice without a previously completed " +
                                        "connection."
                                }
                                Result.Failure(
                                    Error.GenericError(
                                        "Failed to connect user. Please check you haven't connected a user already.",
                                    ),
                                )
                            }
                    }
                }
            }

            else -> {
                logger.e { "[setUser] Failed to connect user. Please check you don't have connected user already." }
                Result.Failure(
                    Error.GenericError(
                        "Failed to connect user. Please check you don't have connected user already.",
                    ),
                )
            }
        }.onErrorSuspend {
            // A failed connection is not a logout: keep the offline data and stored credentials.
            disconnectSuspend(flushPersistence = false)
        }
    }

    @Synchronized
    private fun initializeClientWithUser(
        user: User,
        tokenProvider: CacheableTokenProvider,
        isAnonymous: Boolean,
    ) {
        logger.i { "[initializeClientWithUser] user.id: '${user.id}'" }
        val clientJobCount = clientScope.coroutineContext[Job]?.children?.count() ?: -1
        val userJobCount = userScope.coroutineContext[Job]?.children?.count() ?: -1
        logger.v { "[initializeClientWithUser] clientJobCount: $clientJobCount, userJobCount: $userJobCount" }
        if (initializedUserId.get() != user.id) {
            // Plugins set for another user without a connection, as a push notification does, are still listening.
            plugins.forEach { it.onUserDisconnected() }
            userRepositoryFacade.set(createRepositoryFacade(createRepositoryFactory(user)))
            plugins = pluginFactories.map { it.get(user) }
            initializedUserId.set(user.id)
        } else {
            logger.i {
                "[initializeClientWithUser] initializing client with the same user id." +
                    " Skipping repository and plugins recreation"
            }
        }
        plugins.forEach { it.onUserSet(user) }
        // fire a handler here that the chatDomain and chatUI can use
        config.isAnonymous = isAnonymous
        tokenManager.setTokenProvider(tokenProvider)
        appSettingsManager.loadAppSettings()
        warmUp()
        messageReceiptReporter.start()
        logger.i { "[initializeClientWithUser] user.id: '${user.id}'completed" }
    }

    /**
     * Shows the current user as last stored until the server returns it, in [clientState] and [getCurrentUser], so
     * the fields the app does not pass are there without a connection. What the app passed stays on top. It does not
     * hold up the connection, and a failed read leaves the user the app passed.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun showStoredUser(user: User) {
        val repositoryFacade = repositoryFacade
        userScope.launch {
            val stored = try {
                repositoryFacade.selectStoredCurrentUser()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.e(e) { "[showStoredUser] failed to read the stored user" }
                null
            }?.takeIf { it.id == user.id } ?: return@launch
            // The read is not cancelled with this scope.
            ensureActive()
            val shown = stored.copy(
                name = user.name.ifEmpty { stored.name },
                image = user.image.ifEmpty { stored.image },
                language = user.language.ifEmpty { stored.language },
                invisible = user.invisible ?: stored.invisible,
                privacySettings = user.privacySettings ?: stored.privacySettings,
                extraData = stored.extraData + user.extraData,
                // Stored while connected, and there is no connection yet.
                online = false,
            )
            currentUserMutex.withLock {
                if (mutableClientState.showStoredUser(connecting = user, stored = shown)) {
                    userStateService.onUserUpdated(shown)
                }
            }
        }
    }

    private fun startScheduledMessages() {
        // A failure stops sending until the next connection, and is logged instead of crashing the app.
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            logger.e(throwable) { "[startScheduledMessages] scheduled messages failed: $throwable" }
        }
        inheritScope { SupervisorJob(it) + exceptionHandler }
            .launch { scheduledMessageManager.start(this) }
    }

    private fun createRepositoryFactory(user: User): RepositoryFactory =
        repositoryFactoryProvider.createRepositoryFactory(user)

    private fun createRepositoryFacade(repositoryFactory: RepositoryFactory = NoOpRepositoryFactory): RepositoryFacade =
        RepositoryFacade.create(repositoryFactory)

    /**
     * Get the current settings of the app. Check [AppSettings].
     *
     * @return [AppSettings] the settings of the app.
     */
    @CheckResult
    public fun appSettings(): Call<AppSettings> = api.appSettings()

    /**
     * Initializes [ChatClient] for a specific user.
     * The [tokenProvider] implementation is used for the initial token,
     * and it's also invoked whenever the user's token has expired, to fetch a new token.
     *
     * This method performs required operations before connecting with the Stream API.
     * Moreover, it warms up the connection, sets up notifications, and connects to the socket.
     *
     * Check out [docs](https://getstream.io/chat/docs/android/init_and_users/) for more info about tokens.
     * Also visit [this site](https://jwt.io) to find more about Json Web Token standard.
     * You can generate the JWT token on using one of the available libraries or use our manual
     * [tool](https://getstream.io/chat/docs/react/token_generator/) for token generation.
     *
     * @see TokenProvider
     *
     * @param user The user to set.
     * @param tokenProvider A [TokenProvider] implementation.
     * @param timeoutMilliseconds The timeout in milliseconds to be waiting until the connection is established.
     *
     * @return Executable [Call] responsible for connecting the user.
     */
    @CheckResult
    @JvmOverloads
    public fun connectUser(
        user: User,
        tokenProvider: TokenProvider,
        timeoutMilliseconds: Long? = null,
    ): Call<ConnectionData> {
        return CoroutineCall(clientScope) {
            userScope.userId.value = user.id
            connectUserSuspend(user, tokenProvider, timeoutMilliseconds)
        }
            .share(clientScope) { ConnectUserIdentifier(user) }
    }

    private suspend fun connectUserSuspend(
        user: User,
        tokenProvider: TokenProvider,
        timeoutMilliseconds: Long?,
    ): Result<ConnectionData> {
        mutableClientState.setInitializationState(InitializationState.INITIALIZING)
        logger.d { "[connectUserSuspend] userId: '${user.id}', username: '${user.name}'" }
        return setUser(user, tokenProvider, timeoutMilliseconds).also { result ->
            logger.v {
                "[connectUserSuspend] " +
                    "completed: ${result.stringify { "ConnectionData(connectionId=${it.connectionId})" }}"
            }
        }
    }

    /**
     * Changes the user. Disconnects the current user and connects to a new one.
     * The [tokenProvider] implementation is used for the initial token,
     * and it's also invoked whenever the user's token has expired, to fetch a new token.
     *
     * This method disconnects from the SDK and right after connects to it with the new User.
     *
     * @see TokenProvider
     *
     * @param user The user to set.
     * @param tokenProvider A [TokenProvider] implementation.
     * @param timeoutMilliseconds The timeout in milliseconds to be waiting until the connection is established.
     *
     * @return Executable [Call] responsible for connecting the user.
     */
    @CheckResult
    @JvmOverloads
    public fun switchUser(
        user: User,
        tokenProvider: TokenProvider,
        timeoutMilliseconds: Long? = null,
        onDisconnectionComplete: () -> Unit = {},
    ): Call<ConnectionData> {
        return CoroutineCall(clientScope) {
            logger.d { "[switchUser] user.id: '${user.id}'" }
            notifications.deleteDevice(getCurrentUser()) // always delete device if switching users
            disconnectUserSuspend(flushPersistence = true)
            // change userId only after disconnect,
            // otherwise the userScope won't cancel coroutines related to the previous user.
            userScope.userId.value = user.id
            onDisconnectionComplete()
            connectUserSuspend(user, tokenProvider, timeoutMilliseconds).also {
                logger.v { "[switchUser] completed('${user.id}')" }
            }
        }
    }

    /**
     * Changes the user. Disconnects the current user and connects to a new one.
     * The [tokenProvider] implementation is used for the initial token,
     * and it's also invoked whenever the user's token has expired, to fetch a new token.
     *
     * This method disconnects from the SDK and right after connects to it with the new User.
     *
     * @see TokenProvider
     *
     * @param user The user to set.
     * @param token Instance of JWT token.
     * @param timeoutMilliseconds The timeout in milliseconds to be waiting until the connection is established.
     *
     * @return Executable [Call] responsible for connecting the user.
     */
    @CheckResult
    @JvmOverloads
    public fun switchUser(
        user: User,
        token: String,
        timeoutMilliseconds: Long? = null,
        onDisconnectionComplete: () -> Unit = {},
    ): Call<ConnectionData> {
        return switchUser(user, ConstantTokenProvider(token), timeoutMilliseconds, onDisconnectionComplete)
    }

    /**
     * Initializes [ChatClient] for a specific user using the given user [token].
     * Check [ChatClient.connectUser] with [TokenProvider] parameter for advanced use cases.
     *
     * @param user Instance of [User] type.
     * @param token Instance of JWT token.
     *
     * @return Executable [Call] responsible for connecting the user.
     */
    @CheckResult
    @JvmOverloads
    public fun connectUser(
        user: User,
        token: String,
        timeoutMilliseconds: Long? = null,
    ): Call<ConnectionData> {
        return connectUser(user, ConstantTokenProvider(token), timeoutMilliseconds)
    }

    /**
     * Initializes [ChatClient] with stored user data.
     * Caution: This method doesn't establish connection to the web socket, you should use [connectUser] instead.
     *
     * This method initializes [ChatClient] to allow the use of Stream REST API client.
     * Moreover, it warms up the connection, and sets up notifications.
     */
    internal suspend fun setUserWithoutConnectingIfNeeded() {
        if (clientState.initializationState.value == InitializationState.INITIALIZING) {
            delay(INITIALIZATION_DELAY)
            return setUserWithoutConnectingIfNeeded()
        } else if (isUserSet() || clientState.initializationState.value == InitializationState.COMPLETE) {
            logger.d {
                "[setUserWithoutConnectingIfNeeded] User is already set: ${isUserSet()}" +
                    " Initialization state: ${clientState.initializationState.value}"
            }
            return
        }

        userCredentialStorage.get()?.let { credentialConfig ->
            val tokenProvider = config.notificationConfig.tokenProvider
            initializeClientWithUser(
                User(
                    id = credentialConfig.userId,
                    name = credentialConfig.userName,
                ),
                tokenProvider = CacheableTokenProvider(
                    tokenProvider = tokenProvider ?: ConstantTokenProvider(credentialConfig.userToken),
                ),
                isAnonymous = credentialConfig.isAnonymous,
            )
            startScheduledMessages()
        }
    }

    /**
     * Checks if there are currently stored user credentials in the local storage.
     */
    @InternalStreamChatApi
    public fun containsStoredCredentials(): Boolean {
        return userCredentialStorage.get() != null
    }

    private fun storePushNotificationsConfig(userId: String, userName: String, isAnonymous: Boolean) {
        userCredentialStorage.put(
            CredentialConfig(
                userToken = getCurrentToken() ?: "",
                userId = userId,
                userName = userName,
                isAnonymous = isAnonymous,
            ),
        )
    }

    @CheckResult
    @JvmOverloads
    public fun connectAnonymousUser(timeoutMilliseconds: Long? = null): Call<ConnectionData> {
        return CoroutineCall(clientScope) {
            logger.d { "[connectAnonymousUser] no args" }
            userScope.userId.value = ANONYMOUS_USER_ID
            setUser(
                anonUser,
                ConstantTokenProvider(devToken(ANONYMOUS_USER_ID)),
                timeoutMilliseconds,
            ).also { result ->
                logger.v {
                    "[connectAnonymousUser] " +
                        "completed: ${result.stringify { "ConnectionData(connectionId=${it.connectionId})" }}"
                }
            }
        }
    }

    private suspend fun waitFirstConnection(timeoutMilliseconds: Long?): Result<ConnectionData> =
        timeoutMilliseconds?.let {
            withTimeoutOrNull(timeoutMilliseconds) { waitConnection.first() }
                ?: Result.Failure(
                    Error.GenericError("Connection wasn't established in ${timeoutMilliseconds}ms"),
                )
        } ?: waitConnection.first()

    @CheckResult
    @JvmOverloads
    public fun connectGuestUser(
        userId: String,
        username: String,
        timeoutMilliseconds: Long? = null,
    ): Call<ConnectionData> {
        return CoroutineCall(clientScope) {
            logger.d { "[connectGuestUser] userId: '$userId', username: '$username'" }
            userScope.userId.value = userId

            getGuestToken(userId, username).await()
                .flatMapSuspend { setUser(it.user, ConstantTokenProvider(it.token), timeoutMilliseconds) }
                .onSuccess { connectionData ->
                    logger.v {
                        "[connectGuestUser] completed: ConnectionData(connectionId=${connectionData.connectionId})"
                    }
                }
        }
    }

    @CheckResult
    public fun getGuestToken(userId: String, userName: String): Call<GuestUser> {
        return api.getGuestUser(userId, userName)
    }

    /**
     * Query members and apply side effects if there are any.
     *
     * @param channelType The type of channel.
     * @param channelId The id of the channel.
     * @param offset Offset limit.
     * @param limit Number of members to fetch.
     * @param filter [FilterObject] to filter members of certain type.
     * @param sort Sort the list of members.
     * @param members List of members to search in distinct channels.
     *
     * @return [Call] with a list of members or an error.
     */
    @Suppress("LongParameterList")
    @CheckResult
    public fun queryMembers(
        channelType: String,
        channelId: String,
        offset: Int,
        limit: Int,
        filter: FilterObject,
        sort: QuerySorter<Member>,
        members: List<Member> = emptyList(),
    ): Call<List<Member>> {
        logger.d { "[queryMembers] cid: $channelType:$channelId, offset: $offset, limit: $limit" }
        return api.queryMembers(channelType, channelId, offset, limit, filter, sort, members)
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[queryMembers] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onQueryMembersResult(
                        result,
                        channelType,
                        channelId,
                        offset,
                        limit,
                        filter,
                        sort,
                        members,
                    )
                    logger.v { "[queryMembers] result: ${result.stringify { "Members(count=${it.size})" }}" }
                }
            }
            .onQueryMembersError(errorHandlers, channelType, channelId, offset, limit, filter, sort, members)
            .share(userScope) { QueryMembersIdentifier(channelType, channelId, offset, limit, filter, sort, members) }
    }

    /**
     * Uploads a file for the given channel. Progress can be accessed via [callback].
     *
     * The Stream CDN imposes the following restrictions on file uploads:
     * - The maximum file size is 100 MB
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param file The file that needs to be uploaded.
     * @param callback The callback to track progress.
     *
     * @return Executable async [Call] which completes with [Result] containing an instance of [UploadedFile]
     * if the file was successfully uploaded.
     *
     * @see FileUploader
     * @see <a href="https://getstream.io/chat/docs/android/file_uploads/?language=kotlin">File Uploads</a>
     */
    @CheckResult
    @JvmOverloads
    public fun sendFile(
        channelType: String,
        channelId: String,
        file: File,
        callback: ProgressCallback? = null,
    ): Call<UploadedFile> {
        return sendFile(channelType, channelId, file, messageId = null, callback = callback)
    }

    /**
     * Uploads a file that belongs to the message with [messageId], so the id can be propagated to the
     * [FileUploader] as part of the upload context.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param file The file that needs to be uploaded.
     * @param messageId The id of the message the file belongs to, or null when the upload is not part of
     * sending a message.
     * @param callback The callback to track progress.
     * @param transform Whether to run [file] through the [FileTransformer] first. Pass false when it has already
     * been transformed.
     *
     * @return Executable async [Call] which completes with [Result] containing an instance of [UploadedFile]
     * if the file was successfully uploaded.
     */
    @CheckResult
    @InternalStreamChatApi
    public fun sendFile(
        channelType: String,
        channelId: String,
        file: File,
        messageId: String?,
        callback: ProgressCallback?,
        transform: Boolean = true,
    ): Call<UploadedFile> {
        return api.sendFile(channelType, channelId, file, messageId, callback, transform)
    }

    /**
     * Uploads an image for the given channel. Progress can be accessed via [callback].
     *
     * The Stream CDN imposes the following restrictions on image uploads:
     * - The maximum image size is 100 MB
     * - Supported MIME types are listed in [StreamCdnImageMimeTypes.SUPPORTED_IMAGE_MIME_TYPES]
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId Еhe channel id. ie 123.
     * @param file The image file that needs to be uploaded.
     * @param callback The callback to track progress.
     *
     * @return Executable async [Call] which completes with [Result] containing an instance of [UploadedFile]
     * if the image was successfully uploaded.
     *
     * @see FileUploader
     * @see StreamCdnImageMimeTypes.SUPPORTED_IMAGE_MIME_TYPES
     * @see <a href="https://getstream.io/chat/docs/android/file_uploads/?language=kotlin">File Uploads</a>
     */
    @CheckResult
    @JvmOverloads
    public fun sendImage(
        channelType: String,
        channelId: String,
        file: File,
        callback: ProgressCallback? = null,
    ): Call<UploadedFile> {
        return sendImage(channelType, channelId, file, messageId = null, callback = callback)
    }

    /**
     * Uploads an image that belongs to the message with [messageId], so the id can be propagated to the
     * [FileUploader] as part of the upload context.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param file The image file that needs to be uploaded.
     * @param messageId The id of the message the image belongs to, or null when the upload is not part of
     * sending a message.
     * @param callback The callback to track progress.
     * @param transform Whether to run [file] through the [FileTransformer] first. Pass false when it has already
     * been transformed.
     *
     * @return Executable async [Call] which completes with [Result] containing an instance of [UploadedFile]
     * if the image was successfully uploaded.
     */
    @CheckResult
    @InternalStreamChatApi
    public fun sendImage(
        channelType: String,
        channelId: String,
        file: File,
        messageId: String?,
        callback: ProgressCallback?,
        transform: Boolean = true,
    ): Call<UploadedFile> {
        return api.sendImage(channelType, channelId, file, messageId, callback, transform)
    }

    /**
     * Deletes the file represented by [url] from the given channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param url The URL of the file to be deleted.
     *
     * @return Executable async [Call] responsible for deleting a file.
     *
     * @see FileUploader
     * @see <a href="https://getstream.io/chat/docs/android/file_uploads/?language=kotlin">File Uploads</a>
     */
    @CheckResult
    public fun deleteFile(channelType: String, channelId: String, url: String): Call<Unit> {
        return api.deleteFile(channelType, channelId, url)
    }

    /**
     * Deletes the image represented by [url] from the given channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param url The URL of the image to be deleted.
     *
     * @return Executable async [Call] responsible for deleting an image.
     *
     * @see FileUploader
     * @see <a href="https://getstream.io/chat/docs/android/file_uploads/?language=kotlin">File Uploads</a>
     */
    @CheckResult
    public fun deleteImage(channelType: String, channelId: String, url: String): Call<Unit> {
        return api.deleteImage(channelType, channelId, url)
    }

    /**
     * Uploads a file not related to any channel. Progress can be accessed via [progressCallback].
     *
     * @param file The file to be uploaded.
     * @param progressCallback The callback to be invoked periodically to report upload progress.
     *
     * @return Executable async [Call] which completes with [Result] containing an instance of [UploadedFile]
     * if the file was successfully uploaded.
     *
     * @see FileUploader
     */
    @CheckResult
    @JvmOverloads
    public fun uploadFile(
        file: File,
        progressCallback: ProgressCallback? = null,
    ): Call<UploadedFile> = api.uploadFile(
        file = file,
        progressCallback = progressCallback,
    )

    /**
     * Deletes a file not related to any channel.
     *
     * @param url The URL of the file to be deleted.
     * @return The empty [Result] object, or [Result] object with exception if the operation failed.
     *
     * @return Executable async [Call] which completes with [Result] containing an instance of [Unit]
     * if the file was successfully deleted.
     *
     * @see FileUploader
     */
    @CheckResult
    public fun deleteFile(
        url: String,
    ): Call<Unit> = api.deleteFile(url)

    /**
     * Uploads an image not related to any channel. Progress can be accessed via [progressCallback].
     *
     * @param file The image to be uploaded.
     * @param progressCallback The callback to be invoked periodically to report upload progress.
     * @return The [Result] object containing an instance of [UploadedFile] in the case of a successful upload
     * or an exception if the upload failed.
     *
     * @return Executable async [Call] which completes with [Result] containing an instance of [UploadedFile]
     * if the file was successfully uploaded.
     *
     * @see FileUploader
     */
    @CheckResult
    @JvmOverloads
    public fun uploadImage(
        file: File,
        progressCallback: ProgressCallback? = null,
    ): Call<UploadedFile> = api.uploadImage(
        file = file,
        progressCallback = progressCallback,
    )

    /**
     * Deletes an image not related to any channel.
     *
     * @param url The URL of the image to be deleted.
     * @return The empty [Result] object, or [Result] object with exception if the operation failed.
     *
     * @return Executable async [Call] which completes with [Result] containing an instance of [Unit]
     * if the file was successfully deleted.
     *
     * @see FileUploader
     */
    @CheckResult
    public fun deleteImage(
        url: String,
    ): Call<Unit> = api.deleteImage(url)

    //region Reactions
    /**
     * Retrieves the reactions on a given message.
     *
     * @param messageId The ID of the message to which the reactions belong.
     * @param offset The offset of the first reaction to retrieve.
     * @param limit The maximum number of reactions to retrieve.
     */
    @CheckResult
    public fun getReactions(
        messageId: String,
        offset: Int,
        limit: Int,
    ): Call<List<Reaction>> {
        return api.getReactions(messageId, offset, limit)
    }

    /**
     * Queries reactions for a given message.
     *
     * @param messageId The ID of the message to which the reactions belong.
     * @param filter The filter to apply to the reactions.
     * @param limit The maximum number of reactions to retrieve.
     * @param next The pagination token for fetching the next set of results.
     * @param sort The sorting criteria for the reactions.
     */
    @CheckResult
    public fun queryReactions(
        messageId: String,
        filter: FilterObject? = null,
        limit: Int? = null,
        next: String? = null,
        sort: QuerySorter<Reaction>? = null,
    ): Call<QueryReactionsResult> {
        return api.queryReactions(messageId, filter, limit, next, sort)
    }

    /**
     * Deletes the reaction associated with the message with the given message id.
     * [cid] parameter is being used in side effect functions executed by plugins.
     * You can skip it if plugins are not being used.
     *
     * The call will be retried accordingly to [retryPolicy].
     *
     * @see [Plugin]
     * @see [RetryPolicy]
     *
     * @param messageId The id of the message to which reaction belongs.
     * @param reactionType The type of reaction.
     * @param cid The full channel id, i.e. "messaging:123" to which the message with reaction belongs.
     *
     * @return Executable async [Call] responsible for deleting the reaction.
     */
    @CheckResult
    public fun deleteReaction(messageId: String, reactionType: String, cid: String? = null): Call<Message> {
        val currentUser = getCurrentUser()

        return api.deleteReaction(messageId = messageId, reactionType = reactionType)
            .retry(scope = userScope, retryPolicy = retryPolicy)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[deleteReaction] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onDeleteReactionRequest(
                        cid = cid,
                        messageId = messageId,
                        reactionType = reactionType,
                        currentUser = currentUser!!,
                    )
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[deleteReaction] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onDeleteReactionResult(
                        cid = cid,
                        messageId = messageId,
                        reactionType = reactionType,
                        currentUser = currentUser!!,
                        result = result,
                    )
                }
            }
            .precondition(plugins) { onDeleteReactionPrecondition(currentUser) }
            .onMessageError(errorHandlers, cid, messageId)
            .share(userScope) { DeleteReactionIdentifier(messageId, reactionType, cid) }
    }

    /**
     * Sends the reaction.
     * Use [enforceUnique] parameter to specify whether the reaction should replace other reactions added by the
     * current user.
     * [cid] parameter is being used in side effect functions executed by plugins.
     * You can skip it if plugins are not being used.
     *
     * The call will be retried accordingly to [retryPolicy].
     *
     * @see [Plugin]
     * @see [RetryPolicy]
     *
     * @param reaction The [Reaction] to send.
     * @param enforceUnique Flag to determine whether the reaction should replace other ones added by the current user.
     * @param cid The full channel id, i.e. "messaging:123" to which the message with reaction belongs.
     * @param skipPush If set to "true", skips sending push notification when reacting to a message.
     *
     * @return Executable async [Call] responsible for sending the reaction.
     */
    @CheckResult
    @JvmOverloads
    public fun sendReaction(
        reaction: Reaction,
        enforceUnique: Boolean,
        cid: String? = null,
        skipPush: Boolean = false,
    ): Call<Reaction> {
        val currentUser = getCurrentUser()
        val finalReaction = reaction.copy(createdLocallyAt = now())
        return api.sendReaction(finalReaction, enforceUnique, skipPush)
            .retry(scope = userScope, retryPolicy = retryPolicy)
            .doOnStart(userScope) {
                logger.v { "[sendReaction] #doOnStart; reaction: ${reaction.type}, messageId: ${reaction.messageId}" }
                plugins.forEach { plugin ->
                    plugin.onSendReactionRequest(
                        cid = cid,
                        reaction = finalReaction,
                        enforceUnique = enforceUnique,
                        skipPush = skipPush,
                        currentUser = currentUser!!,
                    )
                }
            }
            .doOnResult(userScope) { result ->
                logger.v { "[sendReaction] #doOnResult; completed: $result" }
                plugins.forEach { plugin ->
                    plugin.onSendReactionResult(
                        cid = cid,
                        reaction = finalReaction,
                        enforceUnique = enforceUnique,
                        currentUser = currentUser!!,
                        result = result,
                    )
                }
            }
            .onReactionError(errorHandlers, reaction, enforceUnique, skipPush, currentUser!!)
            .precondition(plugins) { onSendReactionPrecondition(cid, currentUser, reaction) }
            .share(userScope) { SendReactionIdentifier(reaction, enforceUnique, cid) }
    }
    //endregion

    /**
     * Marks another user's message for the current user, for example with [MessageMark.TYPE_PLAYED] once the current
     * user played its voice recording, audio file or video.
     *
     * The server keeps one mark per message, user and type: a repeated mark, or a mark on the current user's own
     * message, changes nothing. The channel needs the [ChannelCapabilities.SEND_MESSAGE_MARK] capability, its type
     * must list [type] in [Config.markTypes], and the message needs an attachment the mark type accepts (for
     * [MessageMark.TYPE_PLAYED] by default: a voice recording, an audio file or a video). The marked message is
     * updated when the [MessageMarkAddedEvent] arrives.
     *
     * @param messageId The ID of the message to mark.
     * @param type The mark type, for example [MessageMark.TYPE_PLAYED].
     *
     * @return Executable async [Call] responsible for marking the message, with the mark the server returns.
     */
    @CheckResult
    public fun sendMessageMark(messageId: String, type: String): Call<MessageMark> =
        api.sendMessageMark(messageId, type)

    /**
     * Queries the marks other users put on one of the current user's messages, newest first. Only the author of the
     * message can query its marks.
     *
     * [Message.markGroups] holds the count and the latest marks of each type, while this call pages through all of
     * them, with the users who made them.
     *
     * @param messageId The ID of the message.
     * @param type The mark type to list, for example [MessageMark.TYPE_PLAYED], or null for every type the channel
     * type lists.
     * @param limit The number of marks to load, from 1 to 100. The server loads 25 when null.
     * @param next The [QueryMessageMarksResult.next] token of the previous page, or null for the first page.
     *
     * @return Executable async [Call] responsible for loading the page of marks.
     */
    @CheckResult
    public fun queryMessageMarks(
        messageId: String,
        type: String? = null,
        limit: Int? = null,
        next: String? = null,
    ): Call<QueryMessageMarksResult> = api.queryMessageMarks(messageId, type, limit, next)

    @CheckResult
    public fun disconnectSocket(): Call<Unit> =
        CoroutineCall(userScope) {
            Result.Success(chatSocket.disconnect())
        }

    /**
     * Fetches the current user.
     * Works only if the user was previously set and the WS connections is closed.
     */
    public fun fetchCurrentUser(): Call<User> {
        return CoroutineCall(userScope) {
            logger.d { "[fetchCurrentUser] isUserSet: ${isUserSet()}, isSocketConnected: ${isSocketConnected()}" }
            when {
                !isUserSet() -> Result.Failure(Error.GenericError("User is not set, can't fetch current user"))
                isSocketConnected() -> Result.Failure(
                    Error.GenericError(
                        "Socket is connected, can't fetch current user",
                    ),
                )

                else -> currentUserFetcher.fetch(getCurrentUser()!!)
            }
        }.doOnResult(userScope) { result ->
            logger.v { "[fetchCurrentUser] completed: $result" }
            result.getOrNull()?.also { currentUser ->
                setCurrentUser(currentUser, confirmed = true)
            }
            plugins.forEach { plugin ->
                logger.v { "[fetchCurrentUser] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                plugin.onFetchCurrentUserResult(result)
            }
        }
    }

    /**
     * Reconnects the socket.
     * Works only if the user was previously set and the WS connections is closed.
     */
    @CheckResult
    public fun reconnectSocket(): Call<Unit> =
        CoroutineCall(userScope) {
            when (val userState = userStateService.state) {
                is UserState.UserSet, is UserState.AnonymousUserSet -> Result.Success(
                    chatSocket.reconnectUser(
                        userState.userOrError(),
                        userState is UserState.AnonymousUserSet,
                        true,
                    ),
                )

                else -> Result.Failure(Error.GenericError("Invalid user state $userState without user being set!"))
            }
        }

    public fun addSocketListener(listener: SocketListener) {
        chatSocket.addListener(listener)
    }

    public fun removeSocketListener(listener: SocketListener) {
        chatSocket.removeListener(listener)
    }

    /**
     * Subscribes to the events of the client.
     *
     * With the state plugin installed, the [listener] is called for an event after the SDK has applied it to the
     * state and the offline storage, or failed to. A running sync delays it. [ConnectingEvent], [ConnectedEvent]
     * and [DisconnectedEvent], and new messages of the channel types of
     * [io.getstream.chat.android.client.api.MessageBufferConfig], are delivered as they arrive instead, and can
     * come before earlier events.
     * When the user disconnects, the events that were not applied yet are dropped by the SDK, and the [listener]
     * can still be called for them.
     * An exception thrown by the [listener] is logged, not rethrown, and the other listeners still get the event.
     * The same holds for every other `subscribe` method of the client and of [ChannelClient].
     */
    public fun subscribe(
        listener: ChatEventListener<ChatEvent>,
    ): Disposable {
        return eventsObservable.subscribe(listener = listener)
    }

    /**
     * Subscribes one of the SDK's own consumers, which gets events without waiting for the callbacks of [subscribe].
     * The [listener] must not block.
     */
    internal fun subscribeInternal(listener: ChatEventListener<ChatEvent>): Disposable {
        return eventsObservable.subscribeInternal(listener)
    }

    /**
     * Parks the callbacks of [subscribe] for the events [isHeld] accepts until the returned hold releases them.
     */
    internal fun holdSubscribeCallbacks(isHeld: (ChatEvent) -> Boolean): PublicCallbackHold {
        return eventsObservable.holdPublicCallbacks(isHeld)
    }

    /**
     * Subscribes to the specific [eventTypes] of the client.
     *
     * @see [EventType] for type constants
     */
    public fun subscribeFor(
        vararg eventTypes: String,
        listener: ChatEventListener<ChatEvent>,
    ): Disposable {
        val filter = { event: ChatEvent ->
            event.type in eventTypes
        }
        return eventsObservable.subscribe(filter, listener)
    }

    /**
     * Subscribes to the specific [eventTypes] of the client, in the lifecycle of [lifecycleOwner].
     *
     * Only receives events when the lifecycle is in a STARTED state, otherwise events are dropped.
     */
    public fun subscribeFor(
        lifecycleOwner: LifecycleOwner,
        vararg eventTypes: String,
        listener: ChatEventListener<ChatEvent>,
    ): Disposable {
        val disposable = subscribeFor(
            *eventTypes,
            listener = { event ->
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    listener.onEvent(event)
                }
            },
        )

        lifecycleOwner.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    disposable.dispose()
                }
            },
        )

        return disposable
    }

    /**
     * Subscribes to the specific [eventTypes] of the client.
     */
    public fun subscribeFor(
        vararg eventTypes: Class<out ChatEvent>,
        listener: ChatEventListener<ChatEvent>,
    ): Disposable {
        val filter = { event: ChatEvent ->
            eventTypes.any { type -> type.isInstance(event) }
        }
        return eventsObservable.subscribe(filter, listener)
    }

    /**
     * Subscribes to the specific [eventTypes] of the client, in the lifecycle of [lifecycleOwner].
     *
     * Only receives events when the lifecycle is in a STARTED state, otherwise events are dropped.
     */
    public fun subscribeFor(
        lifecycleOwner: LifecycleOwner,
        vararg eventTypes: Class<out ChatEvent>,
        listener: ChatEventListener<ChatEvent>,
    ): Disposable {
        val disposable = subscribeFor(
            *eventTypes,
            listener = { event ->
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    listener.onEvent(event)
                }
            },
        )

        lifecycleOwner.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    disposable.dispose()
                }
            },
        )

        return disposable
    }

    /**
     * Subscribes for the next event with the given [eventType].
     */
    public fun subscribeForSingle(
        eventType: String,
        listener: ChatEventListener<ChatEvent>,
    ): Disposable {
        val filter = { event: ChatEvent ->
            event.type == eventType
        }
        return eventsObservable.subscribeSingle(filter, listener)
    }

    /**
     * Subscribes for the next event with the given [eventType].
     */
    public fun <T : ChatEvent> subscribeForSingle(
        eventType: Class<T>,
        listener: ChatEventListener<T>,
    ): Disposable {
        val filter = { event: ChatEvent ->
            eventType.isInstance(event)
        }
        return eventsObservable.subscribeSingle(filter) { event ->
            @Suppress("UNCHECKED_CAST")
            listener.onEvent(event as T)
        }
    }

    /**
     * Clear local data stored on the device from the current user.
     *
     * This method can be called even if the user is not connected, on that case the stored credentials
     * will be used.
     *
     * If there is already a connection alive for the current user, it will be disconnected.
     *
     * @return Executable async [Call] which performs the cleanup.
     */
    @CheckResult
    public fun clearPersistence(): Call<Unit> =
        CoroutineCall(clientScope) {
            disconnectSuspend(true)
            Result.Success(Unit)
        }.doOnStart(clientScope) { setUserWithoutConnectingIfNeeded() }

    /**
     * Clears all cache and temporary files created by the Stream Chat SDK.
     *
     * This method removes:
     * - All cached files from the default cache directory
     * - All cached images from the image cache directory
     * - All cached files during the upload/download process
     * - All temporary files stored in external storage by the SDK (Photos and videos captured using the SDK)
     *
     * **Note**: This method does NOT clear database persistence. Use [clearPersistence] to clear
     * database data, or call both methods if you need to clear all SDK data.
     *
     * **Note**: This method does NOT clear downloads made by the SDK to the file system. Those files are
     * stored outside of the SDK's control and cannot be removed automatically.
     *
     * @param context The Android [Context] for accessing cache and external storage directories
     * @return Executable async [Call] which performs the cleanup
     */
    @CheckResult
    public fun clearCacheAndTemporaryFiles(context: Context): Call<Unit> =
        CoroutineCall(clientScope) {
            logger.d { "[clearCacheAndTemporaryFiles] Clearing all cache and temporary files" }
            // Clear the video cache for its directory atomically: if a live cache owns the
            // directory, clear it in place (keeps the SimpleCache alive so playback continues to
            // work); otherwise delete the directory from disk. Deciding and deleting under the
            // registry lock prevents a concurrent client build from registering a new cache for the
            // directory mid-delete, which would corrupt Media3's on-disk index and lock.
            val videoCacheResult = VideoMediaCache.clearOrDelete(
                cacheDir = fileManager.getVideoCache(context),
                deleteOnDisk = { fileManager.clearVideoCache(context) },
            )
            // Clear all cache directories
            val cacheResult = fileManager.clearAllCache(context)
            // Clear external (temporary) storage files - always run regardless of cache result
            val externalStorageResult = fileManager.clearExternalStorage(context)
            // Return the first failure if any, otherwise success
            when {
                videoCacheResult is Result.Failure -> videoCacheResult
                cacheResult is Result.Failure -> cacheResult
                externalStorageResult is Result.Failure -> externalStorageResult
                else -> Result.Success(Unit)
            }
        }

    /**
     * Disconnect the current user, stop all observers and clear user data.
     * This method should only be used whenever the user logouts from the main app.
     * You shouldn't call this method, if the user will continue using the Chat in the future.
     *
     * @param flushPersistence if true will clear user data, also when no user is connected.
     * @param deleteDevice If set to true, will attempt to delete the registered device from Stream backend. For
     * backwards compatibility, by default it's set to the value of [flushPersistence].
     *
     * @return Executable async [Call] which performs the disconnection.
     */
    @CheckResult
    @JvmOverloads
    public fun disconnect(
        flushPersistence: Boolean,
        deleteDevice: Boolean = flushPersistence,
    ): Call<Unit> =
        CoroutineCall(clientScope) {
            logger.d { "[disconnect] flushPersistence: $flushPersistence" }
            when (isUserSet()) {
                true -> {
                    if (deleteDevice) {
                        notifications.deleteDevice(getCurrentUser())
                    }
                    disconnectSuspend(flushPersistence)
                    Result.Success(Unit)
                }

                false -> if (flushPersistence) {
                    // The data of a previous session can outlive it, e.g. after a failed connectUser.
                    clearPersistence().await()
                } else {
                    logger.i { "[disconnect] cannot disconnect as the user wasn't connected" }
                    Result.Failure(
                        Error.GenericError(
                            message = "ChatClient can't be disconnected because user wasn't connected previously",
                        ),
                    )
                }
            }
        }

    private suspend fun disconnectSuspend(flushPersistence: Boolean) {
        disconnectUserSuspend(flushPersistence)
        userScope.userId.value = null
    }

    private suspend fun disconnectUserSuspend(flushPersistence: Boolean) {
        val userId = getCurrentUser()?.id
        val disconnectedRepositoryFacade = userRepositoryFacade.get()
        initializedUserId.set(null)
        logger.d { "[disconnectUserSuspend] userId: '$userId', flushPersistence: $flushPersistence" }

        notifications.onLogout()
        // Set initializationState to NOT_INITIALIZED BEFORE clearing plugins to prevent race condition.
        // resolvePluginDependency() snapshots plugins before checking state, so if it sees COMPLETE
        // here, the snapshot is guaranteed to still contain the plugins.
        mutableClientState.setInitializationState(InitializationState.NOT_INITIALIZED)
        plugins.forEach { it.onUserDisconnected() }
        plugins = emptyList()
        userStateService.onLogout()
        chatSocket.disconnect()
        clientState.awaitConnectionState(ConnectionState.Offline)
        userScope.cancelChildren(userId)
        scheduledMessageManager.stop()

        if (flushPersistence) {
            // With no user set, the data left on the device is the stored user's.
            val flushedRepositoryFacade = disconnectedRepositoryFacade
                ?: getStoredUser()?.let { createRepositoryFacade(createRepositoryFactory(it)) }
            flushedRepositoryFacade?.clearAndClose()
            userCredentialStorage.clear()
        } else if (!config.offlineEnabled) {
            // A database kept in memory holds the data of one session only.
            disconnectedRepositoryFacade?.clearAndClose()
        }

        repository.clear()

        // A user set while this was running has repositories of its own, which stay.
        userRepositoryFacade.compareAndSet(disconnectedRepositoryFacade, null)
        attachmentsSender.cancelJobs()
        appSettingsManager.clear()
        mutableClientState.clearState()
        audioPlayer.dispose()
        logger.v { "[disconnectUserSuspend] completed('$userId')" }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun ClientState.awaitConnectionState(
        state: ConnectionState,
        timeoutInMillis: Long = DEFAULT_CONNECTION_STATE_TIMEOUT,
    ) = try {
        withTimeout(timeoutInMillis) {
            connectionState.first {
                it == state
            }
        }
    } catch (e: Throwable) {
        logger.e { "[awaitConnectionState] failed: $e" }
    }

    //region: api calls

    @CheckResult
    public fun getDevices(): Call<List<Device>> {
        return api.getDevices()
            .share(userScope) { GetDevicesIdentifier() }
    }

    @CheckResult
    public fun deleteDevice(device: Device): Call<Unit> {
        return api.deleteDevice(device.token)
            .share(userScope) { DeleteDeviceIdentifier(device) }
    }

    @CheckResult
    public fun addDevice(device: Device): Call<Unit> {
        return api.addDevice(device)
            .share(userScope) { AddDeviceIdentifier(device) }
    }

    /**
     * Sets the push notification preference level for the current user.
     * This controls which messages will trigger push notifications for the user across all channels.
     *
     * @param level The notification level to set. Available options: [PushPreferenceLevel.all],
     * [PushPreferenceLevel.mentions], [PushPreferenceLevel.none]
     *
     * @return Executable async [Call] responsible for setting the user's push preference.
     * Returns a [PushPreference] object containing the updated preference settings on success.
     */
    @CheckResult
    public fun setUserPushPreference(level: PushPreferenceLevel): Call<PushPreference> {
        return api.setUserPushPreference(level)
            .updateCurrentUserPushPreference()
    }

    /**
     * Temporarily disables push notifications for the current user until the specified date.
     * This is useful for implementing "Do Not Disturb" functionality where users can snooze
     * notifications for a specific period of time.
     *
     * Once the specified date is reached, notifications will resume according to the user's
     * previously configured notification level.
     *
     * @param until The [Date] until which push notifications should be disabled.
     * Must be a future date. After this date, notifications will resume automatically.
     *
     * @return Executable async [Call] responsible for snoozing the user's push notifications.
     * Returns a [PushPreference] object containing the updated preference settings with the
     * `disabledUntil` field set to the specified date.
     */
    @CheckResult
    public fun snoozeUserPushNotifications(until: Date): Call<PushPreference> {
        return api.snoozeUserPushNotifications(until)
            .updateCurrentUserPushPreference()
    }

    /**
     * Sets a recurring quiet-hours schedule for the current user. While any of its windows is
     * active, the server drops (does not delay) the user's push notifications for chat messages,
     * calls (including ringing calls) and feeds. Reminder pushes are still delivered.
     *
     * The schedule replaces the stored one. It does not clear an active
     * [snoozeUserPushNotifications] snooze.
     *
     * @param schedule The [PushSchedule] to set. Use `TimeZone.getDefault().id` for the device zone.
     *
     * @return Executable async [Call] responsible for setting the schedule.
     * Returns a [PushPreference] object containing the updated preference settings on success.
     * A [PushPreference.schedule] of `null` in the result means the server did not store it.
     */
    @CheckResult
    public fun setUserPushSchedule(schedule: PushSchedule): Call<PushPreference> {
        return api.setUserPushSchedule(schedule)
            .updateCurrentUserPushPreference()
    }

    /**
     * Removes the current user's quiet-hours schedule set with [setUserPushSchedule].
     *
     * @return Executable async [Call] responsible for removing the schedule.
     * Returns a [PushPreference] object containing the updated preference settings on success.
     */
    @CheckResult
    public fun removeUserPushSchedule(): Call<PushPreference> {
        return api.removeUserPushSchedule()
            .updateCurrentUserPushPreference()
    }

    /**
     * Copies a successful result into the current user's [User.pushPreference]. Needed because push preference
     * updates don't come with a WS event.
     */
    private fun Call<PushPreference>.updateCurrentUserPushPreference(): Call<PushPreference> =
        doOnResult(userScope) { result ->
            if (result is Result.Success) {
                val currentUser = mutableClientState.user.value ?: return@doOnResult
                setCurrentUser(currentUser.copy(pushPreference = result.value))
            }
        }

    /**
     * Sets the push notification preference level for a specific channel.

     *
     * @param cid The full channel identifier (e.g., "messaging:123") for which to set the preference.
     * @param level The notification level to set for this channel. Available options: [PushPreferenceLevel.all],
     * [PushPreferenceLevel.mentions], [PushPreferenceLevel.none]
     *
     * @return Executable async [Call] responsible for setting the channel's push preference.
     * Returns a [PushPreference] object containing the updated preference settings on success.
     */
    @CheckResult
    public fun setChannelPushPreference(cid: String, level: PushPreferenceLevel): Call<PushPreference> {
        return api.setChannelPushPreference(cid, level)
            .doOnResult(userScope) { result ->
                plugins.forEach { it.onChannelPushPreferenceSet(cid, level, result) }
            }
    }

    /**
     * Temporarily disables push notifications for a specific channel until the specified date.
     *
     * @param cid The full channel identifier (e.g., "messaging:123") for which to snooze notifications.
     * @param until The [Date] until which push notifications should be disabled for this channel.
     * Must be a future date. After this date, notifications will resume automatically.
     *
     * @return Executable async [Call] responsible for snoozing the channel's push notifications.
     * Returns a [PushPreference] object containing the updated preference settings with the
     * `disabledUntil` field set to the specified date.
     */
    @CheckResult
    public fun snoozeChannelPushNotifications(cid: String, until: Date): Call<PushPreference> {
        return api.snoozeChannelPushNotifications(cid, until)
            .doOnResult(userScope) { result ->
                plugins.forEach { it.onChannelPushNotificationsSnoozed(cid, until, result) }
            }
    }

    /**
     * Sets per-category push toggles for the current user. Use this when
     * [setUserPushPreference] is too coarse. Setting either clears the other server-side.
     */
    @CheckResult
    public fun setUserChatPreferences(preferences: ChatPreferences): Call<PushPreference> {
        return api.setUserChatPreferences(preferences)
            .updateCurrentUserPushPreference()
    }

    /**
     * Per-channel version of [setUserChatPreferences].
     *
     * @param cid Full channel identifier (e.g. `messaging:123`).
     */
    @CheckResult
    public fun setChannelChatPreferences(cid: String, preferences: ChatPreferences): Call<PushPreference> {
        return api.setChannelChatPreferences(cid, preferences)
            .doOnResult(userScope) { result ->
                plugins.forEach { it.onChannelChatPreferencesSet(cid, preferences, result) }
            }
    }

    /**
     * Creates a user group.
     *
     * @param name Display name (1–255 chars), unique within app/team.
     * @param id Group ID (max 255 chars). A UUID v7 is generated server-side when null.
     * @param description Optional description (max 1024 chars).
     * @param teamId Team to scope the group to. Required when multi-tenancy is enabled.
     * @param memberIds Initial member user IDs (max 100).
     */
    @CheckResult
    public fun createUserGroup(
        name: String,
        id: String? = null,
        description: String? = null,
        teamId: String? = null,
        memberIds: List<String>? = null,
    ): Call<UserGroup> {
        return api.createUserGroup(
            name = name,
            id = id,
            description = description,
            teamId = teamId,
            memberIds = memberIds,
        )
    }

    /**
     * Lists user groups, ordered for cursor pagination.
     *
     * @param limit Max groups to return (1–100). Server default applies when null.
     * @param idGt Cursor: groups whose ID sorts after this value.
     * @param createdAtGt Cursor: groups created after this RFC3339 timestamp.
     * @param teamId Restrict to a specific team.
     */
    @CheckResult
    public fun queryUserGroups(
        limit: Int? = null,
        idGt: String? = null,
        createdAtGt: String? = null,
        teamId: String? = null,
    ): Call<List<UserGroup>> {
        return api.queryUserGroups(
            limit = limit,
            idGt = idGt,
            createdAtGt = createdAtGt,
            teamId = teamId,
        )
    }

    /**
     * Searches user groups by name prefix.
     *
     * @param query Search term (1–255 chars).
     * @param limit Maximum number of groups to return (1–25). Server default applies when null.
     * @param teamId Restrict the search to a specific team. Required when multi-tenancy is enabled.
     * @param nameGt Cursor: groups whose name sorts after this value.
     * @param idGt Cursor: groups whose ID sorts after this value.
     */
    @CheckResult
    public fun searchUserGroups(
        query: String,
        limit: Int? = null,
        teamId: String? = null,
        nameGt: String? = null,
        idGt: String? = null,
    ): Call<List<UserGroup>> {
        return api.searchUserGroups(
            query = query,
            limit = limit,
            teamId = teamId,
            nameGt = nameGt,
            idGt = idGt,
        )
    }

    /**
     * Fetches a user group by ID.
     *
     * @param teamId Required when multi-tenancy is enabled.
     */
    @CheckResult
    public fun getUserGroup(
        id: String,
        teamId: String? = null,
    ): Call<UserGroup> {
        return api.getUserGroup(id = id, teamId = teamId)
    }

    /**
     * Updates a user group's metadata. Members are managed via [addUserGroupMembers] and
     * [removeUserGroupMembers].
     *
     * @param name New display name (1–255 chars).
     * @param description New description (max 1024 chars).
     * @param teamId Required when multi-tenancy is enabled.
     */
    @CheckResult
    public fun updateUserGroup(
        id: String,
        name: String? = null,
        description: String? = null,
        teamId: String? = null,
    ): Call<UserGroup> {
        return api.updateUserGroup(
            id = id,
            name = name,
            description = description,
            teamId = teamId,
        )
    }

    /**
     * Deletes a user group.
     *
     * @param teamId Required when multi-tenancy is enabled.
     */
    @CheckResult
    public fun deleteUserGroup(
        id: String,
        teamId: String? = null,
    ): Call<Unit> {
        return api.deleteUserGroup(id = id, teamId = teamId)
    }

    /**
     * Adds members to a user group.
     *
     * @param memberIds User IDs to add (1–100).
     * @param asAdmin Whether to add the members as group admins.
     * @param teamId Required when multi-tenancy is enabled.
     */
    @CheckResult
    public fun addUserGroupMembers(
        id: String,
        memberIds: List<String>,
        asAdmin: Boolean? = null,
        teamId: String? = null,
    ): Call<UserGroup> {
        return api.addUserGroupMembers(
            id = id,
            memberIds = memberIds,
            asAdmin = asAdmin,
            teamId = teamId,
        )
    }

    /**
     * Removes members from a user group.
     *
     * @param memberIds User IDs to remove (1–100).
     * @param teamId Required when multi-tenancy is enabled.
     */
    @CheckResult
    public fun removeUserGroupMembers(
        id: String,
        memberIds: List<String>,
        teamId: String? = null,
    ): Call<UserGroup> {
        return api.removeUserGroupMembers(
            id = id,
            memberIds = memberIds,
            teamId = teamId,
        )
    }

    /**
     * Searches roles by name prefix.
     *
     * @param query Case-insensitive name prefix (1-255 chars).
     * @param limit Max number of roles to return (1-25). Server default applies when null.
     * @param roleType Optional filter by what the role can be assigned to. Both kinds are
     * returned when null.
     * @param includeGlobalRoles When `true`, include cross-team operator roles whose name starts
     * with `global_`. Defaults to `false` server-side.
     * @param nameGt Cursor: roles whose name sorts after this value.
     */
    @CheckResult
    public fun searchRoles(
        query: String,
        limit: Int? = null,
        roleType: RoleType? = null,
        includeGlobalRoles: Boolean? = null,
        nameGt: String? = null,
    ): Call<List<Role>> {
        return api.searchRoles(
            query = query,
            limit = limit,
            roleType = roleType,
            includeGlobalRoles = includeGlobalRoles,
            nameGt = nameGt,
        )
    }

    /**
     * Dismiss notifications from a given [channelType] and [channelId].
     * Be sure to initialize ChatClient before calling this method!
     *
     * @param channelType String that represent the channel type of the channel you want to dismiss notifications.
     * @param channelId String that represent the channel id of the channel you want to dismiss notifications.
     *
     */
    public fun dismissChannelNotifications(channelType: String, channelId: String) {
        notifications.dismissChannelNotifications(channelType, channelId)
    }

    /**
     * Search messages across channels. There are two ways to paginate through search results:
     *
     * 1. Using [limit] and [offset] parameters
     * 1. Using [limit] and [next] parameters
     *
     * Limit and offset will allow you to access up to 1000 results matching your query.
     * You will not be able to sort using limit and offset. The results will instead be
     * sorted by relevance and message ID.
     *
     * Next pagination will allow you to access all search results that match your query,
     * and you will be able to sort using any filter-able fields and custom fields.
     * Pages of sort results will be returned with **next** and **previous** strings which
     * can be supplied as a next parameter when making a query to get a new page of results.
     *
     * @param channelFilter Channel filter conditions.
     * @param messageFilter Message filter conditions.
     * @param offset Pagination offset, cannot be used with sort or next.
     * @param limit The number of messages to return.
     * @param next Pagination parameter, cannot be used with non-zero offset.
     * @param sort The sort criteria applied to the result, cannot be used with non-zero offset.
     *
     * @return Executable async [Call] responsible for searching messages across channels.
     */
    @CheckResult
    public fun searchMessages(
        channelFilter: FilterObject,
        messageFilter: FilterObject,
        offset: Int? = null,
        limit: Int? = null,
        next: String? = null,
        sort: QuerySorter<Message>? = null,
    ): Call<SearchMessagesResult> {
        if (offset != null && next != null) {
            return ErrorCall(
                userScope,
                Error.GenericError("Cannot use both offset and next values. Specify only one of these options."),
            )
        }
        return api.searchMessages(
            channelFilter = channelFilter,
            messageFilter = messageFilter,
            offset = offset,
            limit = limit,
            next = next,
            sort = sort,
        )
    }

    /**
     * Searches messages, users and channels with one query and returns one section per requested entity.
     *
     * The server picks how each section matches and sorts: messages match the query as full text, newest first.
     * Users match it as a prefix of their name. Channels match it as a prefix of their name, or also of a member's name
     * with [channelsMatchMemberNames], and only channels the current user is a member of are searched.
     * A section can fail on its own while the others return results, see
     * [io.getstream.chat.android.models.SearchAllSection.error]. Each section that fails reports it there, even when
     * every requested section fails.
     *
     * To load the next page of a section, call this again with the same [query], that section in [entities] and its
     * [io.getstream.chat.android.models.SearchAllSection.next] in [next]. Each requested section counts as one request
     * against the rate limit. When every cursor passed fails to decode, for example because the query changed, the call
     * fails. When only some of them fail, those sections start again from the first page, see
     * [io.getstream.chat.android.models.SearchAllSection.isCursorRejected].
     *
     * When a newer search replaces this one, for example as the user types, cancel this call with [Call.cancel].
     * That stops the request. Cancelling the coroutine that waits on [Call.await] does not stop it.
     *
     * @param query The search text, 1 to 80 characters after removing leading and trailing whitespace.
     * @param entities The sections to search, for example [SearchAllEntity.MESSAGES]. Searches every section when
     * null. Must not be empty, and every entity must be one the server knows, or the call fails.
     * @param limit The number of results per section, 1 to 30. The server uses 10 when null.
     * @param next The cursors of the next pages, keyed by entity. Every key must be an entity the server knows, or
     * the call fails. Cursors of sections not in [entities] are ignored.
     * @param channelsMatchMemberNames If true, the channels section also matches the query as a prefix of a member's
     * name, so a channel without a name, such as a one-to-one conversation, can be found by who is in it. Any
     * member's name counts, the current user's included.
     * @param messagesIncludeMembers If true, the [Message.channelInfo] of each message result includes up to 4
     * members of its channel, oldest first, in [io.getstream.chat.android.models.ChannelInfo.members].
     *
     * @return Executable async [Call] responsible for the search.
     */
    @CheckResult
    @JvmOverloads
    public fun searchAll(
        query: String,
        entities: Set<SearchAllEntity>? = null,
        limit: Int? = null,
        next: Map<SearchAllEntity, String>? = null,
        channelsMatchMemberNames: Boolean = false,
        messagesIncludeMembers: Boolean = false,
    ): Call<SearchAllResult> = api.searchAll(
        query = query,
        entities = entities,
        limit = limit,
        next = next,
        channelsMatchMemberNames = channelsMatchMemberNames,
        messagesIncludeMembers = messagesIncludeMembers,
    )

    /**
     * Returns a list of messages pinned in the channel.
     * You can sort the list by specifying [sort] parameter.
     * Keep in mind that for now we only support sorting by [Message.pinnedAt].
     * The list can be paginated in a few different ways using [limit] and [pagination].
     * @see [PinnedMessagesPagination]
     *
     * @param channelType The channel type. (e.g. messaging, livestream)
     * @param channelId The id of the channel we're querying.
     * @param limit Max limit of messages to be fetched.
     * @param sort Parameter by which we sort the messages.
     * @param pagination Provides different options for pagination.
     *
     * @return Executable async [Call] responsible for getting pinned messages.
     */
    @CheckResult
    public fun getPinnedMessages(
        channelType: String,
        channelId: String,
        limit: Int,
        sort: QuerySorter<Message>,
        pagination: PinnedMessagesPagination,
    ): Call<List<Message>> {
        return api.getPinnedMessages(
            channelType = channelType,
            channelId = channelId,
            limit = limit,
            sort = sort,
            pagination = pagination,
        )
    }

    /**
     * Sends a static location message to the given channel.
     *
     * @param cid The full channel id, i.e. "messaging:123" to which the location will be sent.
     * @param latitude The latitude of the location.
     * @param longitude The longitude of the location.
     * @param deviceId The device ID from which the location is sent.
     */
    @CheckResult
    public fun sendStaticLocation(
        cid: String,
        latitude: Double,
        longitude: Double,
        deviceId: String,
    ): Call<Location> = sendLocationMessage(
        location = Location(
            cid = cid,
            latitude = latitude,
            longitude = longitude,
            deviceId = deviceId,
        ),
    )

    /**
     * Starts live location sharing for the given channel.
     *
     * @param cid The full channel id, i.e. "messaging:123" to which the live location will be shared.
     * @param latitude The latitude of the location.
     * @param longitude The longitude of the location.
     * @param deviceId The device ID from which the location is shared.
     * @param endAt The date when the live location sharing will end.
     */
    @CheckResult
    public fun startLiveLocationSharing(
        cid: String,
        latitude: Double,
        longitude: Double,
        deviceId: String,
        endAt: Date,
    ): Call<Location> = Location(
        cid = cid,
        latitude = latitude,
        longitude = longitude,
        deviceId = deviceId,
        endAt = endAt,
    ).let { location ->
        sendLocationMessage(location).doOnResult(userScope) { result ->
            plugins.forEach { plugin ->
                logger.v { "[startLiveLocationSharing] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                plugin.onStartLiveLocationSharingResult(
                    location = location,
                    result = result,
                )
            }
        }
    }

    @CheckResult
    private fun sendLocationMessage(location: Location): Call<Location> {
        val (channelType, channelId) = location.cid.cidToTypeAndId()
        return sendMessage(
            channelType = channelType,
            channelId = channelId,
            message = Message(sharedLocation = location),
        ).flatMap { message ->
            message.sharedLocation?.let { sharedLocation ->
                CoroutineCall(scope = userScope) { Result.Success(sharedLocation) }
            } ?: ErrorCall<Location>(
                userScope,
                Error.GenericError("Location was not sent."),
            ).also {
                logger.e { "Location was not sent" }
            }
        }
    }

    /**
     * Queries the active locations (non-expired) shared by the current user.
     */
    @CheckResult
    public fun queryActiveLocations(): Call<List<Location>> = api.queryActiveLocations()
        .doOnResult(userScope) { result ->
            plugins.forEach { plugin ->
                logger.v { "[queryActiveLocations] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                plugin.onQueryActiveLocationsResult(result)
            }
        }

    /**
     * Updates the live location info of a message.
     *
     * Updates are throttled to one every 3 seconds per message. An update made sooner is held until the
     * window ends and then sent, which adds up to 3 seconds before the request starts; avoid [Call.execute] on the
     * main thread. A held update fails at once if a newer update for the same message, a successful
     * [stopLiveLocationSharing] or a disconnect comes first.
     *
     * @param messageId The ID of the message to update.
     * @param latitude The latitude of the new location.
     * @param longitude The longitude of the new location.
     * @param deviceId DEPRECATED: has no effect, since this endpoint does not accept a device id. The
     * stored value is the one set when the location was created. Remove in the next major, AND-1402.
     */
    @CheckResult
    public fun updateLiveLocation(
        messageId: String,
        latitude: Double,
        longitude: Double,
        deviceId: String,
    ): Call<Location> = Location(
        messageId = messageId,
        latitude = latitude,
        longitude = longitude,
        deviceId = deviceId,
    ).let { location ->
        api.updateLiveLocation(location)
            .precondition(plugins) { onUpdateLiveLocationPrecondition(location) }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[updateLiveLocation] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onUpdateLiveLocationResult(location, result)
                }
            }
    }

    /**
     * Stops the live location sharing for a message.
     *
     * @param messageId The ID of the message to stop sharing live location.
     * @param deviceId DEPRECATED: has no effect, since this endpoint does not accept a device id. The
     * stored value is the one set when the location was created. Remove in the next major, AND-1402.
     */
    @CheckResult
    public fun stopLiveLocationSharing(
        messageId: String,
        deviceId: String,
    ): Call<Location> = Location(
        messageId = messageId,
        deviceId = deviceId,
        endAt = now(),
    ).let { location ->
        api.stopLiveLocation(location)
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[stopLiveLocationSharing] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onStopLiveLocationSharingResult(location, result)
                }
            }
    }

    /**
     * Send a message with a poll to the given channel.
     *
     * IMPORTANT: Polls cannot be sent inside a thread!
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param createPollParams The poll configuration.
     *
     * @return Executable async [Call] responsible for sending a poll.
     */
    @CheckResult
    public fun sendPoll(
        channelType: String,
        channelId: String,
        createPollParams: CreatePollParams,
    ): Call<Message> {
        return api.createPoll(createPollParams)
            .flatMap { poll ->
                sendMessage(
                    channelType = channelType,
                    channelId = channelId,
                    Message(
                        extraData = mapOf("poll_id" to poll.id),
                    ),
                )
            }
    }

    /**
     * Update a poll.
     *
     * IMPORTANT: All the poll properties that are omitted in the update request will either be removed or set to their
     * default values.
     *
     * @param poll The poll to update.
     *
     * @return Executable async [Call] responsible for updating a poll.
     */
    @CheckResult
    public fun updatePoll(poll: UpdatePollRequest): Call<Poll> {
        return api.updatePoll(poll)
    }

    /**
     * Get a poll by id.
     *
     * @param pollId The poll id.
     * @return Executable async [Call] responsible for fetching a poll.
     */
    @CheckResult
    public fun getPoll(pollId: String): Call<Poll> {
        return api.getPoll(pollId)
    }

    /**
     * Partially update a poll.
     *
     * @param pollId The poll id.
     * @param set Map of fields to set.
     * @param unset List of fields to unset.
     * @return Executable async [Call] responsible for updating a poll.
     */
    @CheckResult
    public fun partialUpdatePoll(
        pollId: String,
        set: Map<String, Any> = emptyMap(),
        unset: List<String> = emptyList(),
    ): Call<Poll> {
        return api.partialUpdatePoll(pollId, set, unset)
    }

    /**
     * Close a poll in a message.
     *
     * @param pollId The poll id.
     *
     * @return Executable async [Call] responsible for closing a poll.
     */
    @CheckResult
    public fun closePoll(pollId: String): Call<Poll> {
        return api.closePoll(pollId)
    }

    /**
     * Deletes a poll.
     *
     * @param pollId The ID of the poll to delete.
     * @return Executable async [Call] responsible for deleting a poll.
     */
    @CheckResult
    public fun deletePoll(pollId: String): Call<Unit> {
        return api.deletePoll(pollId)
    }

    /**
     * Create a new option for a poll.
     *
     * @param pollId The poll id.
     * @param option The option to create. Note: Don't pass [PollOption.id] as it is ignored for creation.
     *
     * @return Executable async [Call] responsible for creating a new option.
     */
    @CheckResult
    public fun createPollOption(
        pollId: String,
        option: PollOption,
    ): Call<PollOption> {
        return api.createPollOption(pollId, option)
    }

    /**
     * Update an existing option in a poll.
     *
     * @param pollId The poll id.
     * @param option The option to update. Note: [PollOption.id] is mandatory for performing an update.
     */
    @CheckResult
    public fun updatePollOption(
        pollId: String,
        option: PollOption,
    ): Call<PollOption> {
        return api.updatePollOption(pollId, option)
    }

    /**
     * Delete an option from a poll.
     *
     * @param pollId The poll id.
     * @param optionId The option id to delete.
     *
     * @return Executable async [Call] responsible for deleting an option.
     */
    @CheckResult
    public fun deletePollOption(pollId: String, optionId: String): Call<Unit> {
        return api.deletePollOption(pollId, optionId)
    }

    /**
     * Query votes for a specific poll with optional filtering, pagination, and sorting.
     *
     * @param pollId The poll id.
     * @param filter The filter conditions to filter the votes. For available fields check
     * [Votes Queryable Fields](https://getstream.io/chat/docs/android/polls_api/#votes-queryable-built-in-fields).
     * @param limit The maximum number of votes to return.
     * @param next The pagination token for fetching the next set of results.
     * @param sort The sort object for the query: Supported fields:
     *  - `created_at` Vote creation timestamp
     *
     * @return Executable async [Call] responsible for querying votes for a specific poll.
     */
    @CheckResult
    public fun queryPollVotes(
        pollId: String,
        filter: FilterObject? = null,
        limit: Int? = null,
        next: String? = null,
        sort: QuerySorter<Vote>? = null,
    ): Call<QueryPollVotesResult> {
        return api.queryPollVotes(pollId, filter, limit, next, sort)
    }

    /**
     * Query the answers (comments) of a poll with optional filtering, pagination, and sorting.
     *
     * Unlike [Poll.answers], which holds only the latest answers and the current user's own, this pages through
     * all of them.
     *
     * @param pollId The poll id.
     * @param filter Additional filter conditions, combined with the answers-only condition. For available
     * fields check
     * [Votes Queryable Fields](https://getstream.io/chat/docs/android/polls_api/#votes-queryable-built-in-fields).
     * @param limit The maximum number of answers to return.
     * @param next The pagination token for fetching the next set of results.
     * @param sort The sort object for the query. Supported fields:
     *  - `created_at` Answer creation timestamp
     *
     * @return Executable async [Call] responsible for querying the answers of a poll.
     */
    @CheckResult
    public fun queryPollAnswers(
        pollId: String,
        filter: FilterObject? = null,
        limit: Int? = null,
        next: String? = null,
        sort: QuerySorter<Answer>? = null,
    ): Call<QueryPollAnswersResult> {
        return api.queryPollAnswers(pollId, filter, limit, next, sort)
    }

    /**
     * Query polls with optional filtering, pagination, and sorting.
     *
     * @param filter The filter conditions to filter the polls. For available fields check
     * [Poll Queryable Fields](https://getstream.io/chat/docs/android/polls_api/#poll-queryable-built-in-fields).
     * @param limit The maximum number of polls to return.
     * @param next The pagination token for fetching the next set of results.
     * @param sort The sort object for the query: Supported fields:
     *  - `id` Unique identifier of the poll
     *  - `name` Name of the poll
     *  - `created_at` Poll creation timestamp
     *  - `updated_at` Poll last update timestamp
     *  - `is_closed` Whether the poll is closed or not
     *
     * @return Executable async [Call] responsible for querying polls.
     */
    @CheckResult
    public fun queryPolls(
        filter: FilterObject? = null,
        limit: Int? = null,
        next: String? = null,
        sort: QuerySorter<Poll>? = null,
    ): Call<QueryPollsResult> {
        return api.queryPolls(filter, limit, next, sort)
    }

    /**
     * Cast a vote for a poll in a message.
     *
     * Note: This function does not validate that the vote can be cast (e.g. that the poll is open or that
     * the user is still within the [Poll.maxVotesAllowed] limit). Callers are responsible for these checks.
     *
     * @param messageId The message id where the poll is.
     * @param pollId The poll id.
     * @param optionId The id of the option to vote for.
     *
     * @return Executable async [Call] responsible for casting a vote.
     */
    @CheckResult
    public fun castPollVote(
        messageId: String,
        pollId: String,
        optionId: String,
    ): Call<Vote> {
        return api.castPollVote(messageId, pollId, optionId)
    }

    /**
     * Cast an answer in a poll.
     *
     * @param messageId The message id where the poll is.
     * @param pollId The poll id.
     * @param answer The answer to cast.
     */
    @CheckResult
    public fun castPollAnswer(
        messageId: String,
        pollId: String,
        answer: String,
    ): Call<Vote> {
        return api.castPollAnswer(messageId, pollId, answer)
    }

    /**
     * Remove a vote for a poll in a message.
     *
     * @param messageId The message id where the poll is.
     * @param pollId The poll id.
     * @param voteId The id of the vote to remove.
     */
    @CheckResult
    public fun removePollVote(
        messageId: String,
        pollId: String,
        voteId: String,
    ): Call<Vote> {
        return api.removePollVote(messageId, pollId, voteId)
    }

    /**
     * Retrieves the file attachments from the given channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param offset The attachments offset.
     * @param limit Max limit attachments to be fetched.
     */
    @CheckResult
    public fun getFileAttachments(
        channelType: String,
        channelId: String,
        offset: Int,
        limit: Int,
    ): Call<List<Attachment>> =
        getAttachments(channelType, channelId, offset, limit, ATTACHMENT_TYPE_FILE)

    /**
     * Retrieves the image attachments from the given channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param offset The attachments offset.
     * @param limit Max limit attachments to be fetched.
     */
    @CheckResult
    public fun getImageAttachments(
        channelType: String,
        channelId: String,
        offset: Int,
        limit: Int,
    ): Call<List<Attachment>> =
        getAttachments(channelType, channelId, offset, limit, ATTACHMENT_TYPE_IMAGE)

    @CheckResult
    private fun getAttachments(
        channelType: String,
        channelId: String,
        offset: Int,
        limit: Int,
        type: String,
    ): Call<List<Attachment>> =
        getMessagesWithAttachments(channelType, channelId, offset, limit, listOf(type)).map { messages ->
            messages.flatMap { message -> message.attachments.filter { it.type == type } }
        }

    /**
     * Returns a [Call] with messages that contain at least one desired type attachment but
     * not necessarily all of them will have a specified type.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param offset The messages offset.
     * @param limit Max limit messages to be fetched.
     * @param types Desired attachment's types list.
     */
    @CheckResult
    public fun getMessagesWithAttachments(
        channelType: String,
        channelId: String,
        offset: Int,
        limit: Int,
        types: List<String>,
    ): Call<List<Message>> {
        val channelFilter = Filters.`in`("cid", "$channelType:$channelId")
        val messageFilter = Filters.`in`("attachments.type", types)
        return searchMessages(
            channelFilter = channelFilter,
            messageFilter = messageFilter,
            offset = offset,
            limit = limit,
        ).map { it.messages }
    }

    @CheckResult
    public fun getReplies(messageId: String, limit: Int): Call<List<Message>> {
        logger.d { "[getReplies] messageId: $messageId, limit: $limit" }

        return api.getReplies(messageId, limit)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[getReplies] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onGetRepliesRequest(messageId, limit)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[getReplies] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onGetRepliesResult(result, messageId, limit)
                }
            }
            .precondition(plugins) { onGetRepliesPrecondition(messageId) }
            .share(userScope) { GetRepliesIdentifier(messageId, limit) }
    }

    /**
     * Fetch replies to the specified message with id [parentId] that are newer than the message with [lastId].
     * If [lastId] is null, the oldest replies are returned.
     *
     * @param parentId The id of the parent message.
     * @param limit The number of replies to fetch.
     * @param lastId The id of the last message to fetch from exclusively.
     *
     * @return Executable async [Call] responsible for fetching newer replies.
     */
    @CheckResult
    public fun getNewerReplies(
        parentId: String,
        limit: Int,
        lastId: String? = null,
    ): Call<List<Message>> {
        logger.d { "[getNewerReplies] parentId: $parentId, limit: $limit, lastId: $lastId" }

        return api.getNewerReplies(parentId, limit, lastId)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[getNewerReplies] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onGetNewerRepliesRequest(parentId, limit, lastId)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[getNewerReplies] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onGetNewerRepliesResult(result, parentId, limit, lastId)
                }
            }
            .precondition(plugins) { onGetRepliesPrecondition(parentId) }
            .share(userScope) { getNewerRepliesIdentifier(parentId, limit, lastId) }
    }

    @CheckResult
    public fun getRepliesMore(
        messageId: String,
        firstId: String,
        limit: Int,
    ): Call<List<Message>> {
        logger.d { "[getRepliesMore] messageId: $messageId, firstId: $firstId, limit: $limit" }

        return api.getRepliesMore(messageId, firstId, limit)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[getRepliesMore] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onGetRepliesMoreRequest(messageId, firstId, limit)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[getRepliesMore] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onGetRepliesMoreResult(result, messageId, firstId, limit)
                }
            }
            .precondition(plugins) { onGetRepliesPrecondition(messageId) }
            .share(userScope) { GetRepliesMoreIdentifier(messageId, firstId, limit) }
    }

    /**
     * Fetch replies to the specified message with id [parentId] around the reply with id [aroundId].
     *
     * @param parentId The id of the parent message.
     * @param aroundId The id of the reply to fetch the surrounding page for.
     * @param limit The number of replies to fetch.
     *
     * @return Executable async [Call] responsible for fetching replies around a reply.
     */
    @CheckResult
    public fun getRepliesAround(
        parentId: String,
        aroundId: String,
        limit: Int,
    ): Call<List<Message>> {
        logger.d { "[getRepliesAround] parentId: $parentId, aroundId: $aroundId, limit: $limit" }

        return api.getRepliesAround(parentId, aroundId, limit)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[getRepliesAround] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onGetRepliesAroundRequest(parentId, aroundId, limit)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[getRepliesAround] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onGetRepliesAroundResult(result, parentId, aroundId, limit)
                }
            }
            .precondition(plugins) { onGetRepliesPrecondition(parentId) }
            .share(userScope) { getRepliesAroundIdentifier(parentId, aroundId, limit) }
    }

    @CheckResult
    public fun sendAction(request: SendActionRequest): Call<Message> {
        return api.sendAction(request)
    }

    /**
     * Sends selected giphy message to the channel specified by [Message.cid].
     * The call will be retried accordingly to [retryPolicy].
     * @see [RetryPolicy]
     *
     * @param message The message to send.
     *
     * @return Executable async [Call] responsible for sending the Giphy.
     */
    @CheckResult
    public fun sendGiphy(message: Message): Call<Message> {
        val request = message.run {
            SendActionRequest(cid, id, type, mapOf(KEY_MESSAGE_ACTION to MESSAGE_ACTION_SEND))
        }

        return sendAction(request)
            .retry(scope = userScope, retryPolicy = retryPolicy)
            .doOnResult(userScope) { result ->
                plugins.forEach { listener ->
                    logger.v { "[sendGiphy] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                    listener.onGiphySendResult(cid = message.cid, result = result)
                }
            }
            .share(userScope) { SendGiphyIdentifier(request) }
    }

    /**
     * Performs Giphy shuffle operation in the channel specified by [Message.cid].
     * Returns new "ephemeral" message with new giphy url.
     * The call will be retried accordingly to [retryPolicy].
     * @see [RetryPolicy]
     *
     * @param message The message to send.
     *
     * @return Executable async [Call] responsible for shuffling the Giphy.
     */
    @CheckResult
    public fun shuffleGiphy(message: Message): Call<Message> {
        val request = message.run {
            SendActionRequest(cid, id, type, mapOf(KEY_MESSAGE_ACTION to MESSAGE_ACTION_SHUFFLE))
        }

        return sendAction(request)
            .retry(scope = userScope, retryPolicy = retryPolicy)
            .doOnResult(userScope) { result ->
                plugins.forEach { listener ->
                    logger.v { "[shuffleGiphy] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                    listener.onShuffleGiphyResult(cid = message.cid, result = result)
                }
            }
            .share(userScope) { ShuffleGiphyIdentifier(request) }
    }

    /**
     * Deletes a message.
     *
     * @param messageId The ID of the message to be deleted.
     * @param hard True if the message should be hard deleted.
     */
    @CheckResult
    @JvmOverloads
    public fun deleteMessage(messageId: String, hard: Boolean = false): Call<Message> {
        logger.d { "[deleteMessage] messageId: $messageId, hard: $hard" }
        return api.deleteMessage(messageId, hard, deleteForMe = false)
            .doOnStart(userScope) {
                plugins.forEach { listener ->
                    logger.v { "[deleteMessage] #doOnStart; plugin: ${listener::class.qualifiedName}" }
                    listener.onMessageDeleteRequest(messageId, hard)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { listener ->
                    logger.v { "[deleteMessage] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                    listener.onMessageDeleteResult(messageId, result)
                }
            }
            .precondition(plugins) {
                onMessageDeletePrecondition(messageId)
            }
            .share(userScope) { DeleteMessageIdentifier(messageId, hard) }
    }

    /**
     * Deletes a message for the current user only, making it invisible for them while keeping it visible for others.
     *
     * @param messageId The ID of the message to be deleted.
     */
    @CheckResult
    public fun deleteMessageForMe(messageId: String): Call<Message> {
        logger.d { "[deleteMessageForMe] messageId: $messageId" }
        return api.deleteMessage(messageId, hard = false, deleteForMe = true)
            .doOnStart(userScope) {
                plugins.forEach { listener ->
                    logger.v { "[deleteMessageForMe] #doOnStart; plugin: ${listener::class.qualifiedName}" }
                    listener.onDeleteMessageForMeRequest(messageId)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { listener ->
                    logger.v { "[deleteMessageForMe] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                    listener.onDeleteMessageForMeResult(messageId, result)
                }
            }
            .precondition(plugins) {
                onDeleteMessageForMePrecondition(messageId)
            }
            .share(userScope) { DeleteMessageForMeIdentifier(messageId) }
    }

    /**
     * Fetches a single message from the backend.
     *
     * @param messageId The ID of the message we are fetching from the backend.
     *
     * @return The message wrapped inside [Result] if the call was successful,
     * otherwise returns a [Error] instance wrapped inside [Result].
     */
    @CheckResult
    public fun getMessage(messageId: String): Call<Message> {
        logger.d { "[getMessage] messageId: $messageId" }

        return api.getMessage(messageId)
            .doOnResult(userScope) { result ->
                plugins.forEach { listener ->
                    logger.v { "[getMessage] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                    listener.onGetMessageResult(messageId, result)
                }
            }
            .share(userScope) { GetMessageIdentifier(messageId) }
    }

    /**
     * Fetches a single pending message from the backend.
     *
     * @param messageId The ID of the pending message we are fetching from the backend.
     *
     * @return Executable async [Call] responsible for fetching a pending message.
     */
    @CheckResult
    public fun getPendingMessage(messageId: String): Call<PendingMessage> {
        return api.getPendingMessage(messageId)
            .share(userScope) { GetMessageIdentifier(messageId) }
    }

    /**
     * Sends the message to the given channel. If [isRetrying] is set to true, the message may not be prepared again.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param message Message object
     * @param isRetrying True if this message is being retried.
     *
     * @return Executable async [Call] responsible for sending a message.
     */
    @CheckResult
    public fun sendMessage(
        channelType: String,
        channelId: String,
        message: Message,
        isRetrying: Boolean = false,
    ): Call<Message> {
        val messageWithId = message.ensureId()
        return CoroutineCall(userScope) {
            messageWithId.ensureCreatedLocallyAt(cid = "$channelType:$channelId")
                .let { messageWithLocalDate ->
                    val debugger =
                        clientDebugger.debugSendMessage(channelType, channelId, messageWithLocalDate, isRetrying)
                    debugger.onStart(messageWithLocalDate)
                    sendAttachments(channelType, channelId, messageWithLocalDate, isRetrying, debugger)
                        .flatMapSuspend { newMessage ->
                            debugger.onSendStart(newMessage)
                            doSendMessage(channelType, channelId, newMessage).also { result ->
                                debugger.onSendStop(result, newMessage)
                                debugger.onStop(result, newMessage)
                            }
                        }
                }
        }.share(userScope) {
            SendMessageIdentifier(channelType, channelId, messageWithId.id)
        }
    }

    /**
     * Ensure the message has a [Message.createdLocallyAt] timestamp, renewing it when a failed message that was
     * never sent is resent. A new one is the max of the channel's [Channel.lastMessageAt] + 1 millisecond and the
     * estimated server time. Using estimated server time (instead of raw local clock) prevents
     * cross-user ordering issues when the device clock is skewed.
     */
    private suspend fun Message.ensureCreatedLocallyAt(cid: String): Message {
        // A resend of a message that was never sent is sent now, and the server dates it on arrival
        val currentCreatedLocallyAt = createdLocallyAt
            .takeUnless { syncStatus == SyncStatus.FAILED_PERMANENTLY && createdAt == null }
        val parentId = this.parentId
        if (parentId != null) {
            // Thread reply
            val lastMessage = repositoryFacade.selectMessagesForThread(parentId, limit = 1).lastOrNull()
            val lastMessageAt = lastMessage?.getCreatedAtOrNull()
            val lastMessageAtPlusOneMillisecond = lastMessageAt?.let {
                Date(it.time + 1)
            }
            val createdLocallyAt = max(lastMessageAtPlusOneMillisecond, serverClockOffset.estimatedServerTime())
            return copy(createdLocallyAt = currentCreatedLocallyAt ?: createdLocallyAt)
        } else {
            // Regular message
            val (type, id) = cid.cidToTypeAndId()
            // Fetch channel lastMessageAt from state, fallback to offline storage
            val channelState = logicRegistry?.channelStateLogic(type, id)?.channelState()
            val lastMessageAt = channelState?.channelData?.value?.lastMessageAt
                ?: repositoryFacade.selectChannel(cid = cid)?.lastMessageAt
            val lastMessageAtPlusOneMillisecond = lastMessageAt?.let {
                Date(it.time + 1)
            }
            val createdLocallyAt = max(lastMessageAtPlusOneMillisecond, serverClockOffset.estimatedServerTime())
            return copy(createdLocallyAt = currentCreatedLocallyAt ?: createdLocallyAt)
        }
    }

    /**
     * Create a new draft message.
     * The call will be retried accordingly to [retryPolicy].
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param message The draft message to create.
     *
     * @return Executable async [Call] responsible for creating a draft message.
     */
    @CheckResult
    public fun createDraftMessage(
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ): Call<DraftMessage> {
        return message.ensureId().let { processedDraftMessage ->
            api.createDraftMessage(channelType, channelId, processedDraftMessage)
                .retry(userScope, retryPolicy)
                .doOnStart(userScope) {
                    logger.v { "[createDraftMessage] #doOnStart; cid: $channelType:$channelId" }
                    plugins.forEach { listener ->
                        listener.onCreateDraftMessageRequest(channelType, channelId, processedDraftMessage)
                    }
                }
                .doOnResult(userScope) { result ->
                    logger.i { "[createDraftMessage] result: ${result.stringify { it.toString() }}" }
                    plugins.forEach { listener ->
                        logger.v { "[createDraftMessage] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                        listener.onCreateDraftMessageResult(result, channelType, channelId, processedDraftMessage)
                    }
                }
        }
    }

    /**
     * Delete a draft message.
     * The call will be retried accordingly to [retryPolicy].
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param message The draft message to delete.
     *
     * @return Executable async [Call] responsible for deleting a draft message.
     */
    @CheckResult
    public fun deleteDraftMessages(
        channelType: String,
        channelId: String,
        message: DraftMessage,
    ): Call<Unit> {
        // Each call gets its own instance, which tells its result from the one of another call for the same draft.
        val deletedDraftMessage = message.copy()
        return api.deleteDraftMessage(channelType, channelId, deletedDraftMessage)
            .retry(userScope, retryPolicy)
            .doOnStart(userScope) {
                logger.v { "[deleteDraftMessages] #doOnStart; cid: $channelType:$channelId" }
                plugins.forEach { listener ->
                    listener.onDeleteDraftMessagesRequest(channelType, channelId, deletedDraftMessage)
                }
            }
            .doOnResult(userScope) { result ->
                logger.i { "[deleteDraftMessages] result: ${result.stringify { it.toString() }}" }
                plugins.forEach { listener ->
                    logger.v { "[deleteDraftMessages] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                    listener.onDeleteDraftMessagesResult(result, channelType, channelId, deletedDraftMessage)
                }
            }
    }

    /**
     * Query draft messages for the current user.
     *
     * @param filter The filter to apply to the query.
     * @param limit The number of draft messages to return.
     * @param next The pagination token for the next page of results.
     * @param sort The sorting criteria for the results. Possible only the 'created_at' field. By default, draft
     * messages are returned with the newest first.
     */
    @CheckResult
    public fun queryDrafts(
        filter: FilterObject,
        limit: Int,
        next: String? = null,
        sort: QuerySorter<DraftsSort> = QuerySortByField.descByName("created_at"),
    ): Call<QueryDraftsResult> {
        return api.queryDrafts(filter, limit, next, sort)
            .retry(userScope, retryPolicy)
            .doOnResult(userScope) { result ->
                plugins.forEach { listener ->
                    listener.onQueryDraftMessagesResult(result, filter, limit, next, sort)
                }
            }
    }

    private suspend fun doSendMessage(
        channelType: String,
        channelId: String,
        message: Message,
    ): Result<Message> {
        return api.sendMessage(channelType, channelId, message)
            .retry(userScope, retryPolicy)
            .doOnResult(userScope) { result ->
                logger.i { "[sendMessage] result: ${result.stringify { it.toString() }}" }
                plugins.forEach { listener ->
                    logger.v { "[sendMessage] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                    listener.onMessageSendResult(result, channelType, channelId, message)
                }
            }.await()
    }

    private suspend fun sendAttachments(
        channelType: String,
        channelId: String,
        message: Message,
        isRetrying: Boolean = false,
        debugger: SendMessageDebugger,
    ): Result<Message> {
        debugger.onInterceptionStart(message)
        val prepareMessageLogic = MessagePreparer(clientState, logicRegistry)

        val preparedMessage = getCurrentUser()?.let { user ->
            prepareMessageLogic.prepareMessage(message, channelId, channelType, user)
        } ?: message
        debugger.onInterceptionUpdate(preparedMessage)

        plugins.forEach { listener -> listener.onAttachmentSendRequest(channelType, channelId, preparedMessage) }

        return attachmentsSender
            .sendAttachments(preparedMessage, channelType, channelId, isRetrying)
            .also { result ->
                debugger.onInterceptionStop(result, preparedMessage)
            }
    }

    /**
     * Updates the message in the API and calls the plugins that handle this request. [OfflinePlugin] can be used here
     * to store the updated message locally.
     *
     * @param message [Message] The message to be updated.
     */
    @CheckResult
    public fun updateMessage(message: Message): Call<Message> {
        return api.updateMessage(message)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[updateMessage] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onMessageEditRequest(message)
                }
            }
            .doOnResult(userScope) { result ->
                val editResult = result.serverCopyIfWindowExpired(message.id)
                plugins.forEach { plugin ->
                    logger.v { "[updateMessage] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onMessageEditResult(message, editResult)
                }
            }
            .share(userScope) { UpdateMessageIdentifier(message) }
    }

    /**
     * When the server refused the edit because the edit window of the message has passed, it still has the message
     * as it was before the edit. Returns that copy, so the plugins replace the local edit with it and do not send the
     * edit again. Returns this result for any other outcome, or when the copy cannot be loaded.
     */
    private suspend fun Result<Message>.serverCopyIfWindowExpired(messageId: String): Result<Message> {
        val error = (this as? Result.Failure)?.value ?: return this
        if (!error.isMessageWindowExpiredError()) return this
        return when (val serverCopy = api.getMessage(messageId).await()) {
            is Result.Success -> serverCopy
            is Result.Failure -> {
                logger.w { "[updateMessage] Could not load the server copy of $messageId: ${serverCopy.value.message}" }
                this
            }
        }
    }

    /**
     * Edits an existing message, uploading any new attachments through the standard
     * [AttachmentsSender] / [UploadAttachmentsAndroidWorker][io.getstream.chat.android.client.attachment.worker.UploadAttachmentsAndroidWorker]
     * pipeline before updating the message on the server.
     *
     * When the message contains new attachments (i.e. attachments with a local [Attachment.upload]
     * file), the method will:
     * 1. Prepare attachments (mark new ones as [Attachment.UploadState.Idle]).
     * 2. Optimistically upsert the prepared message into channel state so the UI shows upload
     *    progress.
     * 3. Delegate upload to [AttachmentsSender] (which enqueues [WorkManager][androidx.work.WorkManager]
     *    work).
     * 4. On success, call [updateMessage] which fires the standard edit plugin hooks.
     * 5. On failure, revert the channel state to the original message.
     *
     * If the message has no new attachments, the call delegates directly to [updateMessage].
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param message The edited [Message] with resolved attachment files.
     *
     * @return Executable async [Call] responsible for editing the message.
     */
    @CheckResult
    public fun editMessage(
        channelType: String,
        channelId: String,
        message: Message,
    ): Call<Message> = CoroutineCall(userScope) {
        val prepared = message.copy(attachments = message.attachments.prepareForUpload())
        if (!prepared.hasPendingAttachments()) {
            return@CoroutineCall updateMessage(prepared).await()
        }

        val channelLogic = logicRegistry?.channelStateLogic(channelType, channelId)
        val original = channelLogic?.channelState()?.getMessageById(message.id)

        channelLogic?.upsertMessage(prepared)

        val uploadResult = attachmentsSender.sendAttachments(
            message = prepared,
            channelType = channelType,
            channelId = channelId,
            isRetrying = false,
        )

        when (uploadResult) {
            is Result.Success -> updateMessage(uploadResult.value).await()
            is Result.Failure -> {
                if (original != null) {
                    channelLogic.upsertMessage(original)
                } else {
                    logger.w {
                        "[editMessage] Upload failed and original message is unavailable for rollback " +
                            "(messageId=${message.id}). Channel state may be stale."
                    }
                }
                uploadResult
            }
        }
    }

    /**
     * Partially updates specific [Message] fields retaining the fields which were set previously.
     *
     * @param messageId The message ID.
     * @param set The key-value data which will be added to the existing message object.
     * @param unset The list of fields which will be removed from the existing message object.
     *
     * @return Executable async [Call] responsible for partially updating the message.
     */
    @CheckResult
    public fun partialUpdateMessage(
        messageId: String,
        set: Map<String, Any> = emptyMap(),
        unset: List<String> = emptyList(),
    ): Call<Message> = api.partialUpdateMessage(
        messageId = messageId,
        set = set,
        unset = unset,
    ).doOnResult(userScope) { result ->
        if (result is Result.Success) {
            val message = result.value
            plugins.forEach { plugin ->
                logger.v { "[partialUpdateMessage] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                plugin.onMessageEditResult(message, result)
            }
        }
    }

    /**
     * Pin the channel for the current user.
     *
     * @param channelType The channel type.
     * @param channelId The channel ID.
     *
     * @return Executable async [Call] responsible for pinning the channel.
     */
    public fun pinChannel(
        channelType: String,
        channelId: String,
    ): Call<Member> {
        logger.d { "[pinChannel] channelType: $channelType, channelId: $channelId" }
        val set = mapOf("pinned" to true)
        return partialUpdateMember(
            channelType = channelType,
            channelId = channelId,
            set = set,
        )
    }

    /**
     * Unpin the channel for the current user.
     *
     * @param channelType The channel type.
     * @param channelId The channel ID.
     *
     * @return Executable async [Call] responsible for unpinning the channel.
     */
    public fun unpinChannel(
        channelType: String,
        channelId: String,
    ): Call<Member> {
        logger.d { "[unpinChannel] channelType: $channelType, channelId: $channelId" }
        return partialUpdateMember(
            channelType = channelType,
            channelId = channelId,
            unset = listOf("pinned"),
        )
    }

    /**
     * Archive the channel for the current user.
     *
     * @param channelType The channel type.
     * @param channelId The channel ID.
     *
     * @return Executable async [Call] responsible for archiving the channel.
     */
    public fun archiveChannel(
        channelType: String,
        channelId: String,
    ): Call<Member> {
        logger.d { "[archiveChannel] channelType: $channelType, channelId: $channelId" }
        val set = mapOf("archived" to true)
        return partialUpdateMember(
            channelType = channelType,
            channelId = channelId,
            set = set,
        )
    }

    /**
     * Unarchive the channel for the current user.
     *
     * @param channelType The channel type.
     * @param channelId The channel ID.
     *
     * @return Executable async [Call] responsible for un-archiving the channel.
     */
    public fun unarchiveChannel(
        channelType: String,
        channelId: String,
    ): Call<Member> {
        logger.d { "[unarchiveChannel]channelType: $channelType, channelId: $channelId" }
        return partialUpdateMember(
            channelType = channelType,
            channelId = channelId,
            unset = listOf("archived"),
        )
    }

    /**
     * Pins the message.
     *
     * With the state plugin, a pin that fails because the device has no network is applied to the local state at once
     * and sent again on the next connection. The returned [Call] still fails with that error. The change is kept in
     * memory only, so it is not sent if the app process ends first.
     *
     * @param message The message object containing the ID of the message to be pinned.
     * @param expirationDate The exact expiration date.
     *
     * @return Executable async [Call] responsible for pinning the message.
     */
    @CheckResult
    public fun pinMessage(message: Message, expirationDate: Date? = null): Call<Message> {
        logger.d {
            "[pinMessage] message: Message(id=${message.id}, text=${message.text})" +
                ", expirationDate: $expirationDate"
        }
        val set: MutableMap<String, Any> = LinkedHashMap()
        set["pinned"] = true
        expirationDate?.let { set["pin_expires"] = it }
        return partialUpdateMessage(
            messageId = message.id,
            set = set,
        ).doOnResult(userScope) { result ->
            pendingMessagePins?.onPinResult(message, pinned = true, pinExpires = expirationDate, result = result)
        }
    }

    /**
     * Pins the message.
     *
     * With the state plugin, a pin that fails because the device has no network is applied to the local state at once
     * and sent again on the next connection. The returned [Call] still fails with that error. The change is kept in
     * memory only, so it is not sent if the app process ends first.
     *
     * @param message The message object containing the ID of the message to be pinned.
     * @param timeout The expiration timeout in seconds, counted from this call.
     *
     * @return Executable async [Call] responsible for pinning the message.
     */
    @CheckResult
    public fun pinMessage(message: Message, timeout: Int): Call<Message> {
        logger.d {
            "[pinMessage] message: Message(id=${message.id}, text=${message.text})" +
                ", timeout: $timeout seconds"
        }
        val calendar = Calendar.getInstance().apply {
            add(Calendar.SECOND, timeout)
        }
        return partialUpdateMessage(
            messageId = message.id,
            set = mapOf(
                "pinned" to true,
                "pin_expires" to calendar.time,
            ),
        ).doOnResult(userScope) { result ->
            pendingMessagePins?.onPinResult(message, pinned = true, pinExpires = calendar.time, result = result)
        }
    }

    /**
     * Unpins the message that was previously pinned.
     *
     * With the state plugin, an unpin that fails because the device has no network is applied to the local state at
     * once and sent again on the next connection. The returned [Call] still fails with that error. The change is kept
     * in memory only, so it is not sent if the app process ends first.
     *
     * @param message The message object containing the ID of the message to be unpinned.
     *
     * @return Executable async [Call] responsible for unpinning the message.
     */
    @CheckResult
    public fun unpinMessage(message: Message): Call<Message> {
        logger.d { "[unpinMessage] message: Message(text=${message.text}, id=${message.id})" }
        return partialUpdateMessage(
            messageId = message.id,
            set = mapOf("pinned" to false),
        ).doOnResult(userScope) { result ->
            pendingMessagePins?.onPinResult(message, pinned = false, pinExpires = null, result = result)
        }
    }

    /**
     * Gets the channels without running any side effects.
     *
     * @param request The request's parameters combined into [QueryChannelsRequest] class.
     *
     * @see [queryChannels]
     *
     * @return Executable async [Call] responsible for querying channels.
     */
    @CheckResult
    @InternalStreamChatApi
    public fun queryChannelsInternal(request: QueryChannelsRequest): Call<QueryChannelsResult> {
        return api.queryChannels(request)
            .saveScheduledMessages(request.includeScheduledMessages, QueryChannelsResult::channels)
    }

    /**
     * Gets the channel from the server based on [cid].
     *
     * @param cid The full channel id. ie messaging:123.
     * @param messageLimit The number of messages to retrieve for the channel.
     * @param memberLimit The number of members to retrieve for the channel.
     * @param state if true returns the Channel state.
     */
    public fun getChannel(
        cid: String,
        messageLimit: Int = 0,
        memberLimit: Int = 0,
        state: Boolean = false,
    ): Call<Channel> {
        return CoroutineCall(userScope) {
            val request = QueryChannelsRequest(
                filter = Filters.eq("cid", cid),
                limit = 1,
                messageLimit = messageLimit,
                memberLimit = memberLimit,
            ).apply {
                this.watch = false
                this.state = state
            }
            when (val result = api.queryChannels(request).map { it.channels }.await()) {
                is Result.Success -> {
                    val channels = result.value
                    if (channels.isEmpty()) {
                        val cause = StreamChannelNotFoundException(cid)
                        Result.Failure(Error.ThrowableError(cause.message, cause))
                    } else {
                        Result.Success(channels.first())
                    }
                }

                is Result.Failure -> result
            }
        }
    }

    /**
     * Gets the channel from the server based on [channelType] and [channelId].
     *
     * @param channelType The channel type.
     * @param channelId The channel id.
     * @param messageLimit The number of messages to retrieve for the channel.
     * @param memberLimit The number of members to retrieve for the channel.
     * @param state if true returns the Channel state.
     */
    public fun getChannel(
        channelType: String,
        channelId: String,
        messageLimit: Int = 0,
        memberLimit: Int = 0,
        state: Boolean = false,
    ): Call<Channel> {
        return getChannel(
            cid = "$channelType:$channelId",
            messageLimit = messageLimit,
            memberLimit = memberLimit,
            state = state,
        )
    }

    /**
     * Runs [queryChannel] without applying side effects.
     *
     * @see [queryChannel]
     */
    @CheckResult
    private fun queryChannelInternal(
        channelType: String,
        channelId: String,
        request: QueryChannelRequest,
    ): Call<Channel> = api.queryChannel(channelType, channelId, request)
        .saveScheduledMessages(request.includeScheduledMessages, ::listOf)

    /**
     * Stores the channel returned by a channel update of the current user, see [ChannelUpdateResponseHandler].
     */
    private fun Call<Channel>.saveChannelUpdateResponse(): Call<Channel> = doOnResult(userScope) { result ->
        result.onSuccessSuspend { channelUpdateResponseHandler?.onChannelUpdated(it) }
    }

    /**
     * Saves the scheduled messages of the returned channels in [scheduledMessages] when [isIncluded]. A channel
     * returned with them has all the ones the server has, so its others are removed.
     */
    private fun <T : Any> Call<T>.saveScheduledMessages(
        isIncluded: Boolean,
        channels: (T) -> List<Channel>,
    ): Call<T> {
        if (!isIncluded) return this
        var known = KnownScheduledMessages(ids = emptySet(), onServerIds = emptySet())
        return doOnStart(userScope) { known = scheduledMessageManager.known() }
            .doOnResult(userScope) { result ->
                result.onSuccessSuspend { value ->
                    channels(value).forEach { channel ->
                        channel.scheduledMessages?.let { scheduledMessageManager.saveChannel(channel.cid, it, known) }
                    }
                }
            }
    }

    /**
     * Gets the channel from the server based on [channelType], [channelId] and parameters from [QueryChannelRequest].
     * The call requires active socket connection if [QueryChannelRequest.watch] or [QueryChannelRequest.presence] is
     * enabled, and will be automatically postponed and retried until the connection is established or the maximum
     * number of attempts is reached.
     *
     * @see [CallPostponeHelper]
     *
     * @param request The request's parameters combined into [QueryChannelRequest] class.
     *
     * @return Executable async [Call] responsible for querying channels.
     */
    @CheckResult
    public fun queryChannel(
        channelType: String,
        channelId: String,
        request: QueryChannelRequest,
        skipOnRequest: Boolean = false,
    ): Call<Channel> = queryChannelWithStart(channelType, channelId, request) {
        if (!skipOnRequest) notifyQueryChannelRequest(channelType, channelId, request)
    }

    /**
     * Same as [ChannelClient.watch], but takes the channel from [load], so channels can share a request. The channel
     * is requested on its own when [load] returns `null`. The call is not shared with identical ones in flight, since
     * they would depend on [load].
     */
    @CheckResult
    internal fun watchChannel(
        channelType: String,
        channelId: String,
        load: suspend () -> Result<Channel>?,
    ): Call<Channel> {
        val request = WatchChannelRequest()
        return CoroutineCall(userScope) { load() ?: queryChannelInternal(channelType, channelId, request).await() }
            .notifyPlugins(channelType, channelId, request) {
                notifyQueryChannelRequest(channelType, channelId, request)
            }
    }

    private suspend fun notifyQueryChannelRequest(
        channelType: String,
        channelId: String,
        request: QueryChannelRequest,
    ) = plugins.forEach { plugin -> plugin.onQueryChannelRequest(channelType, channelId, request) }

    /**
     * Same as [queryChannel], but runs [onStart] in place of the plugins' request callbacks. [onStart] runs only
     * when this call executes the request; a call that joins an identical request already in flight skips it.
     */
    @CheckResult
    internal fun queryChannelWithStart(
        channelType: String,
        channelId: String,
        request: QueryChannelRequest,
        onStart: suspend () -> Unit,
    ): Call<Channel> = queryChannelInternal(channelType, channelId, request)
        .notifyPlugins(channelType, channelId, request, onStart)
        .share(userScope) { QueryChannelIdentifier(channelType, channelId, request) }

    /** Runs the plugins' callbacks of a channel query around this call, with [onStart] for the request ones. */
    private fun Call<Channel>.notifyPlugins(
        channelType: String,
        channelId: String,
        request: QueryChannelRequest,
        onStart: suspend () -> Unit,
    ): Call<Channel> {
        return this
            .doOnStart(userScope) {
                logger.d { "[queryChannel] #doOnStart; cid: $channelType:$channelId, request: $request" }
                onStart()
            }
            .doOnResult(userScope) { result ->
                logger.v {
                    "[queryChannel] #doOnResult; " +
                        "completed($channelType:$channelId): ${result.errorOrNull() ?: Unit}"
                }
                plugins.forEach { plugin ->
                    plugin.onQueryChannelResult(result, channelType, channelId, request)
                }
            }.precondition(plugins) {
                onQueryChannelPrecondition(channelType, channelId, request)
            }
    }

    /**
     * Gets the channels from the server based on parameters from [QueryChannelsRequest].
     * The call requires active socket connection if [QueryChannelsRequest.watch] or [QueryChannelsRequest.presence] is
     * enabled, and will be automatically postponed and retried until the connection is established or
     * the maximum number of attempts is reached.
     * @see [CallPostponeHelper]
     *
     * @param request The request's parameters combined into [QueryChannelsRequest] class.
     *
     * @return Executable async [Call] responsible for querying channels.
     */
    @CheckResult
    public fun queryChannels(request: QueryChannelsRequest): Call<List<Channel>> {
        logger.d { "[queryChannels] offset: ${request.offset}, limit: ${request.limit}" }
        return queryChannelsInternal(request).doOnStart(userScope) {
            plugins.forEach { listener ->
                logger.v { "[queryChannels] #doOnStart; plugin: ${listener::class.qualifiedName}" }
                listener.onQueryChannelsRequest(request)
            }
        }.doOnResult(userScope) { result ->
            plugins.forEach { listener ->
                logger.v { "[queryChannels] #doOnResult; plugin: ${listener::class.qualifiedName}" }
                listener.onQueryChannelsResult(result, request)
            }
        }.precondition(plugins) {
            onQueryChannelsPrecondition(request)
        }.map {
            it.channels
        }.share(userScope) {
            QueryChannelsIdentifier(request)
        }
    }

    /**
     * Queries channels grouped into the specified groups and returns the first page of each.
     *
     * **IMPORTANT: This is an enterprise feature and is disabled by default. For more info, reach out to our
     * Contact & Support.**
     *
     * @param groups The group names to fetch. Required; must contain at least one group name.
     * Duplicate names are silently de-duplicated.
     * @param limit Default max channels per group. Accepted range is `1..10`. `null` uses the
     * server default.
     * @param watch Whether to start watching the returned channels for real-time events.
     * @param presence Whether to receive presence events for the members of the returned channels.
     *
     * @return A [Call] containing a [GroupedChannels] with per-group channels and cursors.
     */
    @CheckResult
    public fun queryGroupedChannels(
        groups: List<String>,
        limit: Int? = null,
        watch: Boolean = true,
        presence: Boolean = false,
    ): Call<GroupedChannels> = queryGroupedChannelsInternal(
        limit = limit,
        groups = groups.associateWith { GroupedChannelsGroupQuery() },
        watch = watch,
        presence = presence,
    )

    /**
     * Queries channels grouped into the specified groups, with per-group options, and returns the first page of
     * each.
     *
     * **IMPORTANT: This is an enterprise feature and is disabled by default. For more info, reach out to our
     * Contact & Support.**
     *
     * @param groups The per-group options keyed by group name. Required; must contain at least one group. Use
     * [GroupedChannelsGroupQuery.filter] to narrow a group by `query_timestamp`, or the `all` group by `group`
     * and `query_timestamp`.
     * @param sort The order of the channels in every group. Required as `query_timestamp` descending when any group
     * has a filter. `null` uses the server default.
     * @param limit Default max channels per group. Accepted range is `1..10`. `null` uses the
     * server default.
     * @param watch Whether to start watching the returned channels for real-time events.
     * @param presence Whether to receive presence events for the members of the returned channels.
     *
     * @return A [Call] containing a [GroupedChannels] with per-group channels and cursors.
     */
    @CheckResult
    public fun queryGroupedChannels(
        groups: Map<String, GroupedChannelsGroupQuery>,
        sort: QuerySorter<Channel>? = null,
        limit: Int? = null,
        watch: Boolean = true,
        presence: Boolean = false,
    ): Call<GroupedChannels> = queryGroupedChannelsInternal(
        limit = limit,
        groups = groups,
        sort = sort,
        watch = watch,
        presence = presence,
    )

    /**
     * Internal variant of [queryGroupedChannels] that accepts a per-group configuration map.
     *
     * Supports per-group request options (`limit`, `next`/`prev` cursors) and returns per-group
     * pagination cursors. Pagination (`next` or `prev` on any group) is only allowed when
     * exactly one group is requested.
     *
     * **IMPORTANT: This is an enterprise feature and is disabled by default. For more info, reach out to our
     * Contact & Support.**
     *
     * @param limit Default max channels per group when a group does not specify its own limit.
     * Accepted range is `1..10`. `null` uses the server default.
     * @param groups Optional per-group configuration keyed by group name. `null` returns the
     * first pages of the server-defined default set.
     * @param watch Whether to start watching the returned channels for real-time events.
     * @param presence Whether to receive presence events for the members of the returned channels.
     * @param sort The order of the channels in every group, or `null` for the server default.
     *
     * @return A [Call] containing a [GroupedChannels] with per-group channels and cursors.
     */
    @CheckResult
    @InternalStreamChatApi
    public fun queryGroupedChannelsInternal(
        limit: Int? = null,
        groups: Map<String, GroupedChannelsGroupQuery>? = null,
        watch: Boolean = true,
        presence: Boolean = false,
        sort: QuerySorter<Channel>? = null,
    ): Call<GroupedChannels> {
        return api.queryGroupedChannels(
            limit = limit,
            groups = groups,
            sort = sort,
            watch = watch,
            presence = presence,
        )
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    plugin.onQueryGroupedChannelsRequest(limit, groups, watch, presence, sort)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    plugin.onQueryGroupedChannelsResult(result, limit, groups, watch, presence, sort)
                }
            }
    }

    /**
     * Deletes the channel specified by the [channelType] and [channelId].
     *
     * @param channelType The type of the channel.
     * @param channelId The ID of the channel.
     */
    @CheckResult
    public fun deleteChannel(channelType: String, channelId: String): Call<Channel> {
        return api.deleteChannel(channelType, channelId)
            .doOnStart(userScope) {
                logger.d { "[deleteChannel] #doOnStart; cid: $channelType:$channelId" }
                plugins.forEach { listener ->
                    listener.onDeleteChannelRequest(getCurrentUser(), channelType, channelId)
                }
            }
            .doOnResult(userScope) { result ->
                logger.v { "[deleteChannel] #doOnResult; completed($channelType:$channelId): $result" }
                plugins.forEach { listener ->
                    listener.onDeleteChannelResult(channelType, channelId, result)
                }
                result.onSuccessSuspend { channelUpdateResponseHandler?.onChannelDeleted(it) }
            }
            .precondition(plugins) {
                onDeleteChannelPrecondition(getCurrentUser(), channelType, channelId)
            }
    }

    /**
     * Request to mark the message with the given id as delivered if:
     *
     * - Delivery receipts are enabled for the current user.
     * - Delivery events are enabled in the channel config.
     *
     * and if all of the following conditions are met for the message:
     *
     * - Not sent by the current user.
     * - Not shadow banned.
     * - Not sent by a muted user.
     * - Not yet marked as read by the current user.
     * - Not yet marked as delivered by the current user.
     *
     * IMPORTANT: For this feature to function correctly and efficiently,
     * the [offline plugin](https://getstream.io/chat/docs/sdk/android/client/guides/offline-support/)
     * must be enabled to avoid extra API calls to retrieve message and channel data.
     *
     * @param messageId The ID of the message to mark as delivered.
     *
     * @return Executable async [Call] which completes with [Result] having data equal to true if the message
     * was marked as delivered, false otherwise.
     */
    @CheckResult
    public fun markMessageAsDelivered(messageId: String): Call<Boolean> =
        CoroutineCall(userScope) {
            runCatching {
                // A push service can call this in a process where no user is set yet.
                setUserWithoutConnectingIfNeeded()
                messageReceiptManager.markMessageAsDelivered(messageId)
            }
                .fold(
                    onSuccess = { Result.Success(it) },
                    onFailure = { Result.Failure(Error.GenericError(it.message.orEmpty())) },
                )
        }.doOnStart(userScope) {
            logger.d { "[markMessageAsDelivered] #doOnStart; messageId: $messageId" }
        }.doOnResult(userScope) {
            logger.v { "[markMessageAsDelivered] #doOnResult; completed($messageId)" }
        }

    /**
     * Marks the given message as read.
     *
     * @param channelType The type of the channel in which the thread resides.
     * @param channelId The ID of the channel in which the thread resides.
     * @param messageId The ID of the message to mark as read.
     */
    @CheckResult
    public fun markMessageRead(
        channelType: String,
        channelId: String,
        messageId: String,
    ): Call<Unit> {
        return api.markRead(channelType, channelId, messageId)
            .doOnStart(userScope) {
                logger.d { "[markMessageRead] #doOnStart; cid: $channelType:$channelId, msgId: $messageId" }
            }
            .doOnResult(userScope) {
                logger.v { "[markMessageRead] #doOnResult; completed($channelType:$channelId-$messageId): $it" }
            }
    }

    /**
     * Marks a given thread as read.
     *
     * @param channelType The type of the channel in which the thread resides.
     * @param channelId The ID of the channel in which the thread resides.
     * @param threadId The ID of the thread to mark as read.
     */
    @CheckResult
    public fun markThreadRead(
        channelType: String,
        channelId: String,
        threadId: String,
    ): Call<Unit> {
        return api.markThreadRead(channelType, channelId, threadId)
    }

    /**
     * Shows the specified channel (if previously hidden).
     *
     * @param channelType The type of the channel.
     * @param channelId Id of the channel.
     */
    @CheckResult
    public fun showChannel(channelType: String, channelId: String): Call<Unit> {
        return api.showChannel(channelType, channelId)
    }

    /**
     * Hides the specified channel with side effects.
     *
     * @param channelType The type of the channel.
     * @param channelId Id of the channel.
     * @param clearHistory Boolean, if you want to clear the history of this channel or not.
     *
     * @return Executable async [Call] responsible for hiding a channel.
     *
     * @see <a href="https://getstream.io/chat/docs/channel_delete/?language=kotlin">Hiding a channel</a>
     */
    @CheckResult
    public fun hideChannel(
        channelType: String,
        channelId: String,
        clearHistory: Boolean = false,
    ): Call<Unit> {
        logger.d { "[hideChannel] cid: $channelType:$channelId, clearHistory: $clearHistory" }
        return api.hideChannel(channelType, channelId, clearHistory)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[hideChannel] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onHideChannelRequest(channelType, channelId, clearHistory)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[hideChannel] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onHideChannelResult(result, channelType, channelId, clearHistory)
                }
            }
            .precondition(plugins) { onHideChannelPrecondition(channelType, channelId, clearHistory) }
            .share(userScope) { HideChannelIdentifier(channelType, channelId, clearHistory) }
    }

    /**
     * Removes all of the messages of the channel but doesn't affect the channel data or members.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param systemMessage The system message that will be shown in the channel.
     * @param hardDelete If true, the messages are deleted instead of hidden. Requires the permission to
     * delete the channel.
     * @param skipPush If true, no push notification is sent for the system message.
     *
     * @return Executable async [Call] which completes with [Result] having data equal to the truncated channel
     * if the channel was successfully truncated.
     */
    @CheckResult
    @JvmOverloads
    public fun truncateChannel(
        channelType: String,
        channelId: String,
        systemMessage: Message? = null,
        hardDelete: Boolean = false,
        skipPush: Boolean = false,
    ): Call<Channel> {
        return api.truncateChannel(
            channelType = channelType,
            channelId = channelId,
            systemMessage = systemMessage,
            hardDelete = hardDelete,
            skipPush = skipPush,
        ).doOnResult(userScope) { result ->
            result.onSuccessSuspend { channelUpdateResponseHandler?.onChannelTruncated(it) }
        }
    }

    /**
     * Stops watching the channel which means you won't receive more events for the channel.
     * The call requires active socket connection and will be automatically postponed and
     * retried until the connection is established.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     *
     * @return Executable async [Call] responsible for stop watching the channel.
     */
    @CheckResult
    public fun stopWatching(channelType: String, channelId: String): Call<Unit> {
        return api.stopWatching(channelType, channelId)
    }

    /**
     * Updates all of the channel data. Any data that is present on the channel and not included in a full update
     * will be deleted.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param updateMessage The message object allowing you to show a system message in the channel.
     * @param channelExtraData The updated channel extra data.
     *
     * @return Executable async [Call] responsible for updating channel data.
     */
    @CheckResult
    public fun updateChannel(
        channelType: String,
        channelId: String,
        updateMessage: Message?,
        channelExtraData: Map<String, Any> = emptyMap(),
    ): Call<Channel> =
        api.updateChannel(
            channelType,
            channelId,
            channelExtraData,
            updateMessage,
        ).saveChannelUpdateResponse()

    /**
     * Updates specific fields of channel data retaining the custom data fields which were set previously.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param set The key-value data which will be added to the existing channel data object.
     * @param unset The list of fields which will be removed from the existing channel data object.
     *
     * @return Executable async [Call] responsible for updating channel data.
     */
    @CheckResult
    public fun updateChannelPartial(
        channelType: String,
        channelId: String,
        set: Map<String, Any> = emptyMap(),
        unset: List<String> = emptyList(),
    ): Call<Channel> {
        return api.updateChannelPartial(
            channelType = channelType,
            channelId = channelId,
            set = set,
            unset = unset,
        ).saveChannelUpdateResponse()
    }

    /**
     * Updates specific fields of the current user's member data, retaining the custom data fields which were set
     * previously.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param set The key-value data to be updated in the member data.
     * @param unset The list of keys to be removed from the member data.
     *
     * @return Executable async [Call] responsible for updating member data.
     */
    @CheckResult
    public fun partialUpdateMember(
        channelType: String,
        channelId: String,
        set: Map<String, Any> = emptyMap(),
        unset: List<String> = emptyList(),
    ): Call<Member> {
        return api.partialUpdateMember(
            channelType = channelType,
            channelId = channelId,
            set = set,
            unset = unset,
        )
    }

    /**
     * Same as the overload without [userId], which is ignored: only the current user's member data can be updated.
     */
    @Deprecated(
        message = "Only the current user's member data can be updated, so userId is ignored. Use the overload " +
            "without userId.",
        replaceWith = ReplaceWith("partialUpdateMember(channelType, channelId, set, unset)"),
        level = DeprecationLevel.WARNING,
    )
    @CheckResult
    public fun partialUpdateMember(
        channelType: String,
        channelId: String,
        @Suppress("UNUSED_PARAMETER") userId: String,
        set: Map<String, Any> = emptyMap(),
        unset: List<String> = emptyList(),
    ): Call<Member> = partialUpdateMember(channelType, channelId, set, unset)

    /**
     * Enables slow mode for the channel. When slow mode is enabled, users can only send a message every
     * [cooldownTimeInSeconds] time interval. The [cooldownTimeInSeconds] is specified in seconds, and should be
     * between 1-[MAX_COOLDOWN_TIME_SECONDS].
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param cooldownTimeInSeconds The duration of the time interval users have to wait between messages.
     *
     * @return Executable async [Call] responsible for enabling slow mode.
     */
    @CheckResult
    public fun enableSlowMode(
        channelType: String,
        channelId: String,
        cooldownTimeInSeconds: Int,
    ): Call<Channel> {
        return if (cooldownTimeInSeconds in 1..MAX_COOLDOWN_TIME_SECONDS) {
            api.enableSlowMode(channelType, channelId, cooldownTimeInSeconds)
        } else {
            ErrorCall(
                userScope,
                Error.GenericError(
                    "You can't specify a value outside the range 1-$MAX_COOLDOWN_TIME_SECONDS for cooldown duration.",
                ),
            )
        }
    }

    /**
     * Disables slow mode for the channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     *
     * @return Executable async [Call] responsible for disabling slow mode.
     */
    @CheckResult
    public fun disableSlowMode(
        channelType: String,
        channelId: String,
    ): Call<Channel> {
        return api.disableSlowMode(channelType, channelId)
    }

    /**
     * Accepts the invitation to join a channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param message The message to send with the accept invitation.
     */
    @CheckResult
    public fun acceptInvite(
        channelType: String,
        channelId: String,
        message: String?,
    ): Call<Channel> {
        return api.acceptInvite(channelType, channelId, message)
    }

    /**
     * Rejects the invitation to join the channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     */
    @CheckResult
    public fun rejectInvite(channelType: String, channelId: String): Call<Channel> {
        return api.rejectInvite(channelType, channelId)
    }

    /**
     * Sends an event to all users watching the channel.
     *
     * @param eventType The event name.
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param extraData The event payload.
     *
     * @return Executable async [Call] responsible for sending an event.
     */
    @CheckResult
    public fun sendEvent(
        eventType: String,
        channelType: String,
        channelId: String,
        extraData: Map<Any, Any> = emptyMap(),
    ): Call<ChatEvent> = api.sendEvent(eventType, channelType, channelId, extraData)

    /**
     * Gets the unread counts for the current user.
     */
    public fun getUnreadCounts(): Call<UnreadCounts> = api.getUnreadCounts()

    /**
     * Marks all the channel as read.
     *
     * @return [Result] Empty unit result.
     */
    @CheckResult
    public fun markAllRead(): Call<Unit> {
        return api.markAllRead()
            .doOnStart(userScope) {
                logger.d { "[markAllRead] #doOnStart; no args" }
                plugins.forEach { it.onMarkAllReadRequest() }
            }
            .doOnResult(userScope) {
                logger.v { "[markAllRead] #doOnResult; completed" }
            }
            .share(userScope) { MarkAllReadIdentifier() }
    }

    /**
     * Marks the specified channel as read.
     *
     * @param channelType Type of the channel.
     * @param channelId Id of the channel.
     */
    @CheckResult
    public fun markRead(channelType: String, channelId: String): Call<Unit> {
        return api.markRead(channelType, channelId)
            .precondition(plugins) { onChannelMarkReadPrecondition(channelType, channelId) }
            .doOnStart(userScope) {
                logger.d { "[markRead] #doOnStart; cid: $channelType:$channelId" }
            }
            .doOnResult(userScope) { result ->
                logger.v { "[markRead] #doOnResult; completed($channelType:$channelId): $result" }
                if (result is Result.Failure) channelUpdateResponseHandler?.onMarkReadFailed(channelType, channelId)
            }
            .share(userScope) { MarkReadIdentifier(channelType, channelId) }
    }

    /**
     * Marks the whole channel as unread, without picking a message. The channel then has an unread mark with no
     * unread count: [ChannelUserRead.softUnread] is true and [ChannelUserRead.unreadMessages] stays 0. Marking the
     * channel read, sending a message or reacting in it clears the mark.
     *
     * Needs the soft unread feature on the app; without it, the request fails. It also fails when the user already
     * has the most channels marked this way that the app allows. A channel that already has unread messages, or is
     * already marked, does not change.
     *
     * @param channelType Type of the channel.
     * @param channelId Id of the channel.
     */
    @CheckResult
    public fun markUnread(
        channelType: String,
        channelId: String,
    ): Call<Unit> {
        return api.markUnread(channelType, channelId)
            .precondition(plugins) { onChannelMarkUnreadPrecondition(channelType, channelId) }
    }

    /**
     * Marks the specified channel as unread.
     *
     * @param channelType Type of the channel.
     * @param channelId Id of the channel.
     * @param messageId Id of the message.
     */
    @CheckResult
    public fun markUnread(
        channelType: String,
        channelId: String,
        messageId: String,
    ): Call<Unit> {
        return api.markUnread(channelType, channelId, messageId = messageId)
            .precondition(plugins) { onChannelMarkUnreadPrecondition(channelType, channelId) }
    }

    /**
     * Marks all messages in the channel as unread that were created after the specified timestamp.
     *
     * @param channelType Type of the channel.
     * @param channelId Id of the channel.
     * @param timestamp The timestamp used to find the first message to mark as unread.
     */
    @CheckResult
    public fun markUnread(
        channelType: String,
        channelId: String,
        timestamp: Date,
    ): Call<Unit> {
        return api.markUnread(channelType, channelId, messageTimestamp = timestamp)
            .precondition(plugins) { onChannelMarkUnreadPrecondition(channelType, channelId) }
    }

    /**
     * Marks a thread as unread.
     *
     * @param channelType Type of the channel.
     * @param channelId Id of the channel.
     * @param threadId Id of the thread to mark as unread.
     */
    @CheckResult
    public fun markThreadUnread(
        channelType: String,
        channelId: String,
        threadId: String,
    ): Call<Unit> {
        return api.markUnread(channelType, channelId, threadId = threadId)
    }

    /**
     * Updates multiple users in a single request.
     *
     * @param users The list of users to be updated.
     */
    @CheckResult
    public fun updateUsers(users: List<User>): Call<List<User>> {
        return api.updateUsers(users)
    }

    /**
     * Updates a single user.
     *
     * @param user The user to be updated.
     */
    @CheckResult
    public fun updateUser(user: User): Call<User> {
        return updateUsers(listOf(user)).map { it.first() }
    }

    /**
     * Block a user by ID.
     *
     * @param userId the ID of the user that will be blocked.
     *
     * @return a list of [UserBlock] which will contain the block that just occured.
     */
    @CheckResult
    public fun blockUser(userId: String): Call<UserBlock> {
        return api.blockUser(userId).doOnResult(userScope) { result ->
            plugins.forEach { it.onBlockUserResult(result) }
            if (result is Result.Success) {
                // Note: Update local user state manually as we don't get WS events for blocked users updates
                val currentUser = mutableClientState.user.value ?: return@doOnResult
                if (!currentUser.blockedUserIds.contains(userId)) {
                    val updatedCurrentUser = currentUser.copy(blockedUserIds = currentUser.blockedUserIds + userId)
                    setCurrentUser(updatedCurrentUser)
                }
            }
        }
    }

    /**
     * Unblock a user by ID.
     *
     * @param userId the user ID of the user that will be unblocked.
     */
    @CheckResult
    public fun unblockUser(userId: String): Call<Unit> {
        return api.unblockUser(userId).doOnResult(userScope) { result ->
            plugins.forEach { it.onUnblockUserResult(userId, result) }
            if (result is Result.Success) {
                // Note: Update local user state manually as we don't get WS events for blocked users updates
                val currentUser = mutableClientState.user.value ?: return@doOnResult
                if (currentUser.blockedUserIds.contains(userId)) {
                    val updatedCurrentUser = currentUser.copy(blockedUserIds = currentUser.blockedUserIds - userId)
                    setCurrentUser(updatedCurrentUser)
                }
            }
        }
    }

    /**
     * Return na list of blocked users.
     */
    @CheckResult
    public fun queryBlockedUsers(): Call<List<UserBlock>> {
        return api.queryBlockedUsers().doOnResult(userScope) { result ->
            plugins.forEach { it.onQueryBlockedUsersResult(result) }
        }
    }

    /**
     * Updates specific user fields retaining the custom data fields which were set previously.
     *
     * @param id User ids.
     * @param set The key-value data which will be added to the existing user object.
     * @param unset The list of fields which will be removed from the existing user object.
     *
     * @return Executable async [Call].
     */
    @CheckResult
    public fun partialUpdateUser(
        id: String,
        set: Map<String, Any> = emptyMap(),
        unset: List<String> = emptyList(),
    ): Call<User> {
        if (id != getCurrentUser()?.id) {
            val errorMessage = "The client-side partial update allows you to update only the current user. " +
                "Make sure the user is set before updating it."
            logger.e { errorMessage }
            return ErrorCall(userScope, Error.GenericError(errorMessage))
        }

        return api.partialUpdateUser(
            id = id,
            set = set,
            unset = unset,
        )
            .flatMap { users ->
                when (val user = users.firstOrNull { it.id == id }) {
                    null -> ErrorCall(userScope, Error.GenericError("User with id $id not found"))
                    else -> CoroutineCall(userScope) { Result.Success(user) }
                }
            }
            .doOnResult(userScope) { result ->
                if (result is Result.Success) {
                    // Update local user state without waiting for the user.updated event
                    val currentUser = mutableClientState.user.value ?: return@doOnResult
                    if (currentUser.id == id) {
                        val updatedCurrentUser = currentUser.mergePartially(result.value)
                        setCurrentUser(updatedCurrentUser)
                    }
                }
            }
    }

    /**
     * Query users matching [query] request.
     *
     * The call requires active socket connection if [QueryUsersRequest.presence] is enabled, and will be
     * automatically postponed and retried until the connection is established.
     *
     * @param query [QueryUsersRequest] with query parameters like filters, sort to get matching users.
     *
     * @return [Call] with a list of [User].
     */
    @CheckResult
    public fun queryUsers(query: QueryUsersRequest): Call<List<User>> {
        return api.queryUsers(query)
    }

    /**
     * Adds members to a given channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param memberIds The list of the member ids to be added.
     * @param systemMessage The system message that will be shown in the channel.
     * @param hideHistory Hides the history of the channel to the added member.
     * @param hideHistoryBefore Hides the channel history before the provided date from the added members. If
     * [hideHistory] and [hideHistoryBefore] are both specified, [hideHistoryBefore] takes precedence.
     * @param skipPush If true, skips sending push notifications.
     *
     * @return Executable async [Call] responsible for adding the members.
     */
    @CheckResult
    public fun addMembers(
        channelType: String,
        channelId: String,
        memberIds: List<String>,
        systemMessage: Message? = null,
        hideHistory: Boolean? = null,
        hideHistoryBefore: Date? = null,
        skipPush: Boolean? = null,
    ): Call<Channel> {
        val params = AddMembersParams(
            members = memberIds.map(::MemberData),
            systemMessage = systemMessage,
            hideHistory = hideHistory,
            hideHistoryBefore = hideHistoryBefore,
            skipPush = skipPush,
        )
        return addMembers(channelType, channelId, params)
    }

    /**
     * Adds members to a given channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param params The [AddMembersParams] holding data about the members to be added.
     *
     * @return Executable async [Call] responsible for adding the members.
     */
    @CheckResult
    public fun addMembers(
        channelType: String,
        channelId: String,
        params: AddMembersParams,
    ): Call<Channel> {
        return api.addMembers(
            channelType = channelType,
            channelId = channelId,
            members = params.members,
            systemMessage = params.systemMessage,
            hideHistory = params.hideHistory,
            hideHistoryBefore = params.hideHistoryBefore,
            skipPush = params.skipPush,
        ).doOnResult(userScope) { result ->
            val addedIds = params.members.map(MemberData::userId)
            result.onSuccessSuspend { channelUpdateResponseHandler?.onMembersAdded(it, addedIds) }
        }
    }

    /**
     * Removes members from a given channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param memberIds The list of the member ids to be removed.
     * @param systemMessage The system message that will be shown in the channel.
     * @param skipPush If true, skips sending push notifications.
     *
     * @return Executable async [Call] responsible for removing the members.
     */
    @CheckResult
    public fun removeMembers(
        channelType: String,
        channelId: String,
        memberIds: List<String>,
        systemMessage: Message? = null,
        skipPush: Boolean? = null,
    ): Call<Channel> = api.removeMembers(
        channelType,
        channelId,
        memberIds,
        systemMessage,
        skipPush,
    ).doOnResult(userScope) { result ->
        result.onSuccessSuspend { channelUpdateResponseHandler?.onMembersRemoved(it, memberIds) }
    }

    /**
     * Invites members to a given channel.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param memberIds The list of the member ids to be invited.
     * @param systemMessage The system message that will be shown in the channel.
     * @param skipPush If true, skips sending push notifications.
     *
     * @return Executable async [Call] responsible for inviting the members.
     */
    @CheckResult
    public fun inviteMembers(
        channelType: String,
        channelId: String,
        memberIds: List<String>,
        systemMessage: Message? = null,
        skipPush: Boolean? = null,
    ): Call<Channel> = api.inviteMembers(
        channelType,
        channelId,
        memberIds,
        systemMessage,
        skipPush,
    ).doOnResult(userScope) { result ->
        result.onSuccessSuspend { channelUpdateResponseHandler?.onMembersAdded(it, memberIds) }
    }

    /**
     * Mutes a channel for the current user. Messages added to the channel will not trigger
     * push notifications, and will not change the unread count for the users that muted it.
     * By default, mutes stay in place indefinitely until the user removes it. However, you
     * can optionally set an expiration time. Triggers `notification.channel_mutes_updated`
     * event.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param expiration The duration of mute in **millis**.
     *
     * @return Executable async [Call] responsible for muting a channel.
     *
     * @see [NotificationChannelMutesUpdatedEvent]
     */
    @JvmOverloads
    @CheckResult
    public fun muteChannel(
        channelType: String,
        channelId: String,
        expiration: Int? = null,
    ): Call<Unit> {
        return api.muteChannel(
            channelType = channelType,
            channelId = channelId,
            expiration = expiration,
        ).doOnResult(userScope) { result ->
            result.onSuccessSuspend { mutes ->
                val cid = "$channelType:$channelId"
                val mutedCids = mutes.mapNotNull { it.channel?.cid }.toSet() + cid
                updateChannelMutes(channelType, channelId) { current ->
                    current.filterNot { it.channel?.cid in mutedCids } + mutes
                }
            }
        }.toUnitCall()
    }

    /**
     * Unmutes a channel for the current user. Triggers `notification.channel_mutes_updated`
     * event.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     *
     * @return Executable async [Call] responsible for unmuting a channel.
     *
     * @see [NotificationChannelMutesUpdatedEvent]
     */
    @CheckResult
    public fun unmuteChannel(
        channelType: String,
        channelId: String,
    ): Call<Unit> {
        return api.unmuteChannel(channelType, channelId).doOnResult(userScope) { result ->
            result.onSuccessSuspend {
                val cid = "$channelType:$channelId"
                updateChannelMutes(channelType, channelId) { current ->
                    current.filterNot { it.channel?.cid == cid }
                }
            }
        }
    }

    /**
     * Updates the current user's channel mutes after a channel mute or unmute, as
     * [NotificationChannelMutesUpdatedEvent] does, so they show at once and stay when the event is late or missed.
     * Results of several requests can arrive at the same time, so each update reads and writes under a lock and
     * none of them is lost.
     */
    private suspend fun updateChannelMutes(
        channelType: String,
        channelId: String,
        update: (List<ChannelMute>) -> List<ChannelMute>,
    ) = channelMutesMutex.withLock {
        val currentUser = mutableClientState.user.value ?: return@withLock
        val channelMutes = update(currentUser.channelMutes)
        setCurrentUser(currentUser.copy(channelMutes = channelMutes))
        channelUpdateResponseHandler?.onChannelMuteChanged(channelType, channelId, channelMutes)
    }

    /**
     * Mutes a user. Messages from muted users will not trigger push notifications. By default,
     * mutes stay in place indefinitely until the user removes it. However, you can optionally
     * set a mute timeout. Triggers `notification.mutes_updated` event.
     *
     * @param userId The user id to mute.
     * @param timeout The timeout in **minutes** until the mute is expired.
     *
     * @return Executable async [Call] responsible for muting a user.
     *
     * @see [NotificationMutesUpdatedEvent]
     */
    @JvmOverloads
    @CheckResult
    public fun muteUser(
        userId: String,
        timeout: Int? = null,
    ): Call<Mute> {
        return api.muteUser(userId, timeout)
    }

    /**
     * Unmutes a previously muted user. Triggers `notification.mutes_updated` event.
     *
     * @param userId The user id to unmute.
     *
     * @return Executable async [Call] responsible for unmuting a user.
     *
     * @see [NotificationMutesUpdatedEvent]
     */
    @CheckResult
    public fun unmuteUser(userId: String): Call<Unit> {
        return api.unmuteUser(userId)
    }

    @CheckResult
    public fun unmuteCurrentUser(): Call<Unit> = api.unmuteCurrentUser()

    @CheckResult
    public fun muteCurrentUser(): Call<Mute> = api.muteCurrentUser()

    /**
     * Flags a user.
     *
     * @param userId The ID of the user to flag.
     * @param reason The (optional) reason for flagging the user.
     * @param customData Custom data to be attached to the flag.
     */
    @CheckResult
    public fun flagUser(
        userId: String,
        reason: String?,
        customData: Map<String, String>,
    ): Call<Flag> = api.flagUser(
        userId,
        reason,
        customData,
    )

    /**
     * Un-flags a previously flagged user.
     *
     * @param userId The ID of the user to un-flag.
     */
    @Deprecated(
        message = "The backend no longer supports un-flagging. This call does nothing and will be removed " +
            "in the next major version.",
        level = DeprecationLevel.WARNING,
    )
    @CheckResult
    public fun unflagUser(userId: String): Call<Flag> = api.unflagUser(userId)

    /**
     * Flags a message.
     *
     * @param messageId The ID of the message to flag.
     * @param reason The (optional) reason for flagging the message.
     * @param customData Custom data to be attached to the flag.
     */
    @CheckResult
    public fun flagMessage(
        messageId: String,
        reason: String?,
        customData: Map<String, String>,
    ): Call<Flag> = api.flagMessage(
        messageId,
        reason,
        customData,
    )

    /**
     * Un-flags a previously flagged message.
     *
     * @param messageId The ID of the message to un-flag.
     */
    @Deprecated(
        message = "The backend no longer supports un-flagging. This call does nothing and will be removed " +
            "in the next major version.",
        level = DeprecationLevel.WARNING,
    )
    @CheckResult
    public fun unflagMessage(messageId: String): Call<Flag> = api.unflagMessage(messageId)

    /**
     * Translate a message.
     *
     * @param messageId The ID of the message to translate.
     * @param language The language to translate the message to.
     */
    @CheckResult
    public fun translate(messageId: String, language: String): Call<Message> =
        api.translate(messageId, language)

    /**
     * Requests a transcript of the voice recordings of a message.
     *
     * Transcription runs in the background: each recording gets a pending [Attachment.voiceTranscript], then the
     * transcript, each arriving with a `message.updated` event. Recordings that already have a transcript, or are
     * being transcribed, are skipped, so the call can be repeated safely. It works in channels that don't transcribe
     * automatically ([Config.voiceTranscription] off), but fails when voice transcription is not enabled for the app,
     * or when the message is not a regular message or reply with a voice recording.
     *
     * The recordings without a transcript show as pending in the local state as soon as the request starts, ahead of
     * the server's `message.updated`, and go back to no transcript if the request fails.
     *
     * @param messageId The ID of the message whose voice recordings to transcribe.
     * @return The message with its transcripts as the request left them: existing ones, or pending for the recordings
     * it queued.
     */
    @CheckResult
    public fun transcribeMessage(messageId: String): Call<Message> =
        api.transcribeMessage(messageId)
            .doOnStart(userScope) {
                plugins.forEach { it.onTranscribeMessageRequest(messageId) }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { it.onTranscribeMessageResult(messageId, result) }
            }

    /**
     * Enriches the given URL with Open Graph data.
     */
    @CheckResult
    public fun enrichUrl(url: String): Call<Attachment> = api.og(url)
        .doOnStart(userScope) {
            logger.d { "[enrichUrl] #doOnStart; url: $url" }
        }
        .doOnResult(userScope) {
            logger.v { "[enrichUrl] #doOnResult; completed($url): $it" }
        }

    /**
     * Bans a user from a given channel.
     *
     * @param targetId The ID of the user to ban.
     * @param channelType The type of the channel.
     * @param channelId The ID of the channel.
     * @param reason The (optional) reason for banning the user.
     * @param timeout The (optional) duration of the ban in **minutes**.
     */
    @CheckResult
    public fun banUser(
        targetId: String,
        channelType: String,
        channelId: String,
        reason: String?,
        timeout: Int?,
    ): Call<Unit> = api.banUser(
        targetId = targetId,
        channelType = channelType,
        channelId = channelId,
        reason = reason,
        timeout = timeout,
        shadow = false,
    ).toUnitCall()

    /**
     * Unbans a user from a given channel.
     *
     * @param targetId The ID of the user to unban.
     * @param channelType The type of the channel.
     * @param channelId The ID of the channel.
     */
    @CheckResult
    public fun unbanUser(
        targetId: String,
        channelType: String,
        channelId: String,
    ): Call<Unit> = api.unbanUser(
        targetId = targetId,
        channelType = channelType,
        channelId = channelId,
        shadow = false,
    ).toUnitCall()

    /**
     * Shadow bans a user from a given channel.
     *
     * @param targetId The ID of the user to shadow ban.
     * @param channelType The type of the channel.
     * @param channelId The ID of the channel.
     * @param reason The (optional) reason for shadow banning the user.
     * @param timeout The (optional) duration of the shadow ban in **minutes**.
     */
    @CheckResult
    public fun shadowBanUser(
        targetId: String,
        channelType: String,
        channelId: String,
        reason: String?,
        timeout: Int?,
    ): Call<Unit> = api.banUser(
        targetId = targetId,
        channelType = channelType,
        channelId = channelId,
        reason = reason,
        timeout = timeout,
        shadow = true,
    ).toUnitCall()

    /**
     * Removes a shadow ban from a user in a given channel.
     *
     * @param targetId The ID of the user to un-shadow ban.
     * @param channelType The type of the channel.
     * @param channelId The ID of the channel.
     */
    @CheckResult
    public fun removeShadowBan(
        targetId: String,
        channelType: String,
        channelId: String,
    ): Call<Unit> = api.unbanUser(
        targetId = targetId,
        channelType = channelType,
        channelId = channelId,
        shadow = true,
    ).toUnitCall()

    /**
     * Queries the banned users matching the provided filters.
     *
     * @param filter The filter object to apply to the query.
     * @param sort The sorter object to apply to the query.
     * @param offset The offset to start from.
     * @param limit The maximum number of banned users to return.
     * @param createdAtAfter The date after which the ban was created.
     * @param createdAtAfterOrEqual The date after (or at) which the ban was created.
     * @param createdAtBefore The date before which the ban was created.
     * @param createdAtBeforeOrEqual The date before (or at) which the ban was created.
     */
    @CheckResult
    @JvmOverloads
    public fun queryBannedUsers(
        filter: FilterObject,
        sort: QuerySorter<BannedUsersSort> = QuerySortByField.ascByName("created_at"),
        offset: Int? = null,
        limit: Int? = null,
        createdAtAfter: Date? = null,
        createdAtAfterOrEqual: Date? = null,
        createdAtBefore: Date? = null,
        createdAtBeforeOrEqual: Date? = null,
    ): Call<List<BannedUser>> {
        return api.queryBannedUsers(
            filter = filter,
            sort = sort,
            offset = offset,
            limit = limit,
            createdAtAfter = createdAtAfter,
            createdAtAfterOrEqual = createdAtAfterOrEqual,
            createdAtBefore = createdAtBefore,
            createdAtBeforeOrEqual = createdAtBeforeOrEqual,
        )
    }

    //endregion

    /**
     * Return the [User] stored on the credential storage
     *
     * @return The stored user or null if it was logged out
     */
    internal fun getStoredUser(): User? = userCredentialStorage.get()?.let {
        User(id = it.userId, name = it.userName)
    }

    @InternalStreamChatApi
    public fun setPushNotificationReceivedListener(pushNotificationReceivedListener: PushNotificationReceivedListener) {
        this.pushNotificationReceivedListener = pushNotificationReceivedListener
    }

    public fun getConnectionId(): String? {
        return runCatching { chatSocket.connectionIdOrError() }.getOrNull()
    }

    /**
     * The current user, or null if no user is set. Until the server returns the user, it is the one passed when
     * connecting, completed with the last stored one when there is one.
     */
    public fun getCurrentUser(): User? {
        return runCatching { userStateService.state.userOrError() }.getOrNull()
    }

    @InternalStreamChatApi
    public fun getCurrentOrStoredUserId(): String? {
        return getCurrentUser()?.id ?: getStoredUser()?.id
    }

    /**
     * Retrieves the current user token (or null if it doesn't exist).
     */
    public fun getCurrentToken(): String? {
        return runCatching {
            when (userStateService.state) {
                is UserState.UserSet -> if (tokenManager.hasToken()) tokenManager.getToken() else null
                else -> null
            }
        }.getOrNull()
    }

    /**
     * Returns application settings from the server or the default ones as a fallback.
     *
     * @return The application settings.
     */
    public fun getAppSettings(): AppSettings {
        return appSettingsManager.getAppSettings()
    }

    /**
     * Checks if the chat socket is connected.
     */
    public fun isSocketConnected(): Boolean = chatSocket.isConnected()

    /**
     * Returns a [ChannelClient] for given type and id.
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     */
    public fun channel(channelType: String, channelId: String): ChannelClient {
        return ChannelClient(channelType, channelId, this)
    }

    /**
     * Returns a [ChannelClient] for given cid.
     *
     * @param cid The full channel id. ie messaging:123.
     */
    public fun channel(cid: String): ChannelClient {
        val (type, id) = cid.cidToTypeAndId()
        return channel(type, id)
    }

    /**
     * Creates the channel.
     * You can either create an id-based channel by passing not blank [channelId] or
     * member-based (distinct) channel by leaving [channelId] empty.
     * Use [memberIds] list to create a channel together with members. Make sure the list is not empty in case of
     * creating member-based channel!
     * Extra channel's information, for example name, can be passed in the [extraData] map.
     *
     * The call will be retried accordingly to [retryPolicy].
     *
     * @see [Plugin]
     * @see [RetryPolicy]
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param memberIds The list of members' ids.
     * @param extraData Map of key-value pairs that let you store extra data.
     *
     * @return Executable async [Call] responsible for creating the channel.
     */
    @CheckResult
    public fun createChannel(
        channelType: String,
        channelId: String,
        memberIds: List<String>,
        extraData: Map<String, Any>,
    ): Call<Channel> {
        val data = CreateChannelParams(
            members = memberIds.map(::MemberData),
            extraData = extraData,
        )
        return createChannel(channelType, channelId, data)
    }

    /**
     * Creates the channel.
     * You can either create an id-based channel by passing not blank [channelId] or
     * member-based (distinct) channel by leaving [channelId] empty.
     * Use [CreateChannelParams.members] list to create a channel together with members. Make sure the list is not
     * empty in case of creating member-based channel!
     * Extra channel's information, for example name, can be passed in the [CreateChannelParams.extraData] map.
     *
     * The call will be retried accordingly to [retryPolicy].
     *
     * @see [Plugin]
     * @see [RetryPolicy]
     *
     * @param channelType The channel type. ie messaging.
     * @param channelId The channel id. ie 123.
     * @param params The [CreateChannelParams] holding the data required for creating a channel.
     *
     * @return Executable async [Call] responsible for creating the channel.
     */
    @CheckResult
    public fun createChannel(
        channelType: String,
        channelId: String,
        params: CreateChannelParams,
    ): Call<Channel> {
        val currentUser = getCurrentUser()
        val members = with(dtoMapping) { params.members.map { it.toChannelMemberRequest() } }
        val queryChannelRequest = QueryChannelRequest()
            .withData(params.extraData + mapOf(QueryChannelRequest.KEY_MEMBERS to members))
        return queryChannelInternal(
            channelType = channelType,
            channelId = channelId,
            request = queryChannelRequest,
        )
            .retry(scope = userScope, retryPolicy = retryPolicy)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[createChannel] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onCreateChannelRequest(
                        channelType = channelType,
                        channelId = channelId,
                        params = params,
                        currentUser = currentUser!!,
                    )
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[createChannel] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onCreateChannelResult(
                        channelType = channelType,
                        channelId = channelId,
                        memberIds = params.memberIds,
                        result = result,
                    )
                }
            }
            .onCreateChannelError(
                errorHandlers = errorHandlers,
                channelType = channelType,
                channelId = channelId,
                memberIds = params.memberIds,
                extraData = params.extraData,
            )
            .precondition(plugins) {
                onCreateChannelPrecondition(
                    currentUser = currentUser,
                    channelId = channelId,
                    memberIds = params.memberIds,
                )
            }
            .share(userScope) { QueryChannelIdentifier(channelType, channelId, queryChannelRequest) }
    }

    /**
     * Returns all events that happened for a list of channels since last sync (while the user was not
     * connected to the web-socket). An event that can't be read is left out and logged.
     *
     * @param channelsIds The list of channel CIDs. Cannot be empty.
     * @param lastSyncAt The last time the user was online and in sync. Shouldn't be later than 30 days.
     *
     * @return Executable async [Call] responsible for obtaining missing events.
     */
    @CheckResult
    public fun getSyncHistory(
        channelsIds: List<String>,
        lastSyncAt: Date,
    ): Call<List<ChatEvent>> = getSyncHistoryInternal(channelsIds, lastSyncAt, watch = false).map { it.events }

    /**
     * Variant of [getSyncHistory] that can also start watching the channels.
     *
     * @param channelsIds The list of channel CIDs. Cannot be empty.
     * @param lastSyncAt The last time the user was online and in sync. Shouldn't be later than 30 days.
     * @param watch Whether to start watching the channels the user is an active member of.
     *
     * @return Executable async [Call] responsible for obtaining missing events.
     */
    @CheckResult
    internal fun getSyncHistoryInternal(
        channelsIds: List<String>,
        lastSyncAt: Date,
        watch: Boolean,
    ): Call<SyncedEvents> {
        val stringDate = streamDateFormatter.format(lastSyncAt)

        return api.getSyncHistory(channelsIds, stringDate, watch)
            .withPrecondition(userScope) {
                checkSyncHistoryPreconditions(channelsIds, lastSyncAt)
            }
    }

    /**
     * Returns all events that happened for a list of channels since last sync (while the user was not
     * connected to the web socket). [lastSyncAt] is in _yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'_ format.  Use this version of
     * getSyncHistory when high precision is necessary. An event that can't be read is left out and logged.
     *
     * @param channelsIds The list of channel CIDs. Cannot be empty.
     * @param lastSyncAt The last time the user was online and in sync. Shouldn't be later than 30 days.
     *
     * @return Executable async [Call] responsible for obtaining missing events.
     */
    @CheckResult
    public fun getSyncHistory(
        channelsIds: List<String>,
        lastSyncAt: String,
    ): Call<List<ChatEvent>> = getSyncHistoryInternal(channelsIds, lastSyncAt, watch = false).map { it.events }

    /**
     * Variant of [getSyncHistory] that can also start watching the channels. [lastSyncAt] is in
     * _yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'_ format.
     *
     * @param channelsIds The list of channel CIDs. Cannot be empty.
     * @param lastSyncAt The last time the user was online and in sync. Shouldn't be later than 30 days.
     * @param watch Whether to start watching the channels the user is an active member of.
     *
     * @return Executable async [Call] responsible for obtaining missing events.
     */
    @CheckResult
    internal fun getSyncHistoryInternal(
        channelsIds: List<String>,
        lastSyncAt: String,
        watch: Boolean,
    ): Call<SyncedEvents> {
        val parsedDate = streamDateFormatter.parse(lastSyncAt) ?: return ErrorCall(
            userScope,
            Error.GenericError(
                "The string for data: $lastSyncAt could not be parsed for format: ${streamDateFormatter.datePattern}",
            ),
        )

        return api.getSyncHistory(channelsIds, lastSyncAt, watch)
            .withPrecondition(userScope) {
                checkSyncHistoryPreconditions(channelsIds, parsedDate)
            }
    }

    /**
     * Checks if sync history request parameters meet preconditions:
     * 1. If [channelsIds] is not empty.
     * 2. If [lastSyncAt] is no later than 30 days
     */
    private fun checkSyncHistoryPreconditions(channelsIds: List<String>, lastSyncAt: Date): Result<Unit> {
        return when {
            channelsIds.isEmpty() -> {
                Result.Failure(Error.GenericError("channelsIds must contain at least 1 id."))
            }

            lastSyncAt.isOlderThanDays(THIRTY_DAYS_IN_MILLISECONDS) -> {
                Result.Failure(Error.GenericError("lastSyncAt cannot by later than 30 days."))
            }

            else -> {
                Result.Success(Unit)
            }
        }
    }

    /**
     * Sends a [EventType.TYPING_START] event to the backend.
     *
     * @param channelType The type of this channel i.e. messaging etc.
     * @param channelId The id of this channel.
     * @param parentId Set this field to `message.id` to indicate that typing event is happening in a thread.
     *
     * @return Executable async [Call] which completes with [Result] having [ChatEvent] data if successful or
     * [Error] if fails.
     */
    @CheckResult
    public fun keystroke(channelType: String, channelId: String, parentId: String? = null): Call<ChatEvent> {
        val currentUser = clientState.user.value
        if (currentUser?.privacySettings?.typingIndicators?.enabled == false) {
            logger.v { "[keystroke] rejected (typing indicators are disabled)" }
            return ErrorCall(
                userScope,
                Error.GenericError("Typing indicators are disabled for the current user."),
            )
        }
        val extraData: Map<Any, Any> = parentId?.let {
            mapOf(EVENT_PARENT_ID_KEY to parentId)
        } ?: emptyMap()
        val eventTime = now()
        val eventType = EventType.TYPING_START
        return api.sendEvent(
            eventType = eventType,
            channelType = channelType,
            channelId = channelId,
            extraData = extraData,
        )
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[keystroke] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onTypingEventRequest(eventType, channelType, channelId, extraData, eventTime)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[keystroke] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onTypingEventResult(result, eventType, channelType, channelId, extraData, eventTime)
                }
            }
            .precondition(plugins) {
                this.onTypingEventPrecondition(eventType, channelType, channelId, extraData, eventTime)
            }
            .share(userScope) { SendEventIdentifier(eventType, channelType, channelId, parentId) }
    }

    /**
     * Sends a [EventType.TYPING_STOP] event to the backend.
     *
     * @param channelType The type of this channel i.e. messaging etc.
     * @param channelId The id of this channel.
     * @param parentId Set this field to `message.id` to indicate that typing event is happening in a thread.
     *
     * @return Executable async [Call] which completes with [Result] having [ChatEvent] data if successful or
     * [Error] if fails.
     */
    @CheckResult
    public fun stopTyping(channelType: String, channelId: String, parentId: String? = null): Call<ChatEvent> {
        val currentUser = clientState.user.value
        if (currentUser?.privacySettings?.typingIndicators?.enabled == false) {
            logger.v { "[stopTyping] rejected (typing indicators are disabled)" }
            return ErrorCall(
                userScope,
                Error.GenericError("Typing indicators are disabled for the current user."),
            )
        }
        val extraData: Map<Any, Any> = parentId?.let {
            mapOf(EVENT_PARENT_ID_KEY to parentId)
        } ?: emptyMap()
        val eventTime = now()
        val eventType = EventType.TYPING_STOP
        return api.sendEvent(
            eventType = eventType,
            channelType = channelType,
            channelId = channelId,
            extraData = extraData,
        )
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    logger.v { "[stopTyping] #doOnStart; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onTypingEventRequest(eventType, channelType, channelId, extraData, eventTime)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    logger.v { "[stopTyping] #doOnResult; plugin: ${plugin::class.qualifiedName}" }
                    plugin.onTypingEventResult(result, eventType, channelType, channelId, extraData, eventTime)
                }
            }
            .precondition(plugins) {
                this.onTypingEventPrecondition(eventType, channelType, channelId, extraData, eventTime)
            }
            .share(userScope) { SendEventIdentifier(eventType, channelType, channelId, parentId) }
    }

    /**
     * Downloads the given file which can be fetched through the response body.
     *
     * @param fileUrl The URL of the file that we are downloading.
     *
     * @return A Retrofit [ResponseBody] wrapped inside a [Call].
     */
    @InternalStreamChatApi
    @CheckResult
    public fun downloadFile(fileUrl: String): Call<ResponseBody> {
        return api.downloadFile(fileUrl)
    }

    /**
     * Query threads matching [query] request.
     *
     * @param query [QueryThreadsRequest] with query parameters to get matching users.
     */
    @CheckResult
    public fun queryThreads(query: QueryThreadsRequest): Call<QueryThreadsResult> {
        return api.queryThreads(query)
            .doOnStart(userScope) {
                plugins.forEach { plugin ->
                    plugin.onQueryThreadsRequest(query)
                }
            }
            .doOnResult(userScope) { result ->
                plugins.forEach { plugin ->
                    plugin.onQueryThreadsResult(result, query)
                }
            }
            .precondition(plugins) {
                onQueryThreadsPrecondition(query)
            }
    }

    /**
     * Get a thread by message id.
     *
     * @param messageId The message id.
     * @param options The query options.
     */
    @CheckResult
    public fun getThread(
        messageId: String,
        options: GetThreadOptions = GetThreadOptions(),
    ): Call<Thread> {
        return api.getThread(messageId, options).doOnResult(userScope) { result ->
            result.onSuccessSuspend { threadResponseHandler?.onThreadFetched(it) }
        }
    }

    /**
     * Partially updates specific [Thread] fields retaining the fields which were set previously.
     *
     * @param messageId The message ID.
     * @param set The key-value data which will be added to the existing message object.
     * @param unset The list of fields which will be removed from the existing message object.
     *
     * @return Executable async [Call] responsible for partially updating the message.
     */
    @CheckResult
    public fun partialUpdateThread(
        messageId: String,
        set: Map<String, Any> = emptyMap(),
        unset: List<String> = emptyList(),
    ): Call<ThreadInfo> {
        return api.partialUpdateThread(
            messageId = messageId,
            set = set,
            unset = unset,
        ).doOnResult(userScope) { result ->
            result.onSuccessSuspend { threadResponseHandler?.onThreadPartiallyUpdated(it) }
        }
    }

    /**
     * Creates a reminder for a message.
     *
     * @param messageId The message id.
     * @param remindAt The date when the reminder should be triggered. If null, this is a bookmark type reminder without
     * a notification.
     *
     * @return Executable async [Call] responsible for creating the reminder.
     */
    @CheckResult
    public fun createReminder(messageId: String, remindAt: Date?): Call<MessageReminder> {
        return api.createReminder(messageId, remindAt)
    }

    /**
     * Updates an existing reminder for a message.
     *
     * @param messageId The message id.
     * @param remindAt The date when the reminder should be triggered. If null, this is a bookmark type reminder without
     * a notification.
     *
     * @return Executable async [Call] responsible for updating the reminder.
     */
    @CheckResult
    public fun updateReminder(messageId: String, remindAt: Date?): Call<MessageReminder> {
        return api.updateReminder(messageId, remindAt)
    }

    /**
     * Deletes a reminder for a message.
     *
     * @param messageId The message id whose reminder should be deleted.
     *
     * @return Executable async [Call] responsible for deleting the reminder.
     */
    @CheckResult
    public fun deleteReminder(messageId: String): Call<Unit> {
        return api.deleteReminder(messageId)
    }

    /**
     * Queries the message reminders for the current user matching the provided filters.
     *
     * @param filter The [FilterObject] to filter the reminders.
     * @param limit The maximum number of reminders to return.
     * @param next The pagination token for the next page of results.
     * @param sort The sorter object to apply to the query.
     *
     * @return Executable async [Call] responsible for obtaining the message reminders.
     */
    @CheckResult
    public fun queryReminders(
        filter: FilterObject,
        limit: Int,
        next: String? = null,
        sort: QuerySorter<MessageReminder> = QuerySortByField(),
    ): Call<QueryRemindersResult> {
        return api.queryReminders(filter, limit, next, sort)
    }

    /**
     * The current user's scheduled messages known on this device: the pending ones first, then the failed ones, each
     * sorted by [ScheduledMessage.scheduledAt]. A change made with this client shows right away, and the events of
     * the user's other devices keep it up to date. [queryScheduledMessages] loads the ones this device does not know
     * yet. With the state plugin, the channel queries the plugin makes also load the ones of their channels, when the
     * server sends them in [Channel.scheduledMessages], for example when a channel is watched with
     * `watchChannelAsState` or its messages are paged.
     */
    public val scheduledMessages: StateFlow<List<ScheduledMessage>>
        get() = scheduledMessageManager.scheduledMessages

    /**
     * Whether [scheduledMessages] holds all the current user's scheduled messages from the server, so an empty list
     * means the user has none. It becomes true once a [queryScheduledMessages] of every channel and every status
     * returns all of them in a single page, with no `next` cursor before or after, as only such a query also removes
     * the ones the server no longer has. It becomes false again when the connection is lost, as the events of other
     * devices can be missed until the next query, and when the user disconnects. While it is false,
     * [scheduledMessages] holds only the ones known on this device, for example from earlier sessions or channel
     * queries.
     */
    public val hasLoadedAllScheduledMessages: StateFlow<Boolean>
        get() = scheduledMessageManager.hasLoadedAll

    /**
     * Emits a scheduled message deleted with [deleteScheduledMessage] that the server had already sent, so it is in
     * its channel. It is emitted once the server answers the delete, after the message is removed from
     * [scheduledMessages], and only to the collectors at that time. A server that does not tell an already sent
     * message apart from one deleted on another device emits nothing. A delete of a message this device does not know
     * emits nothing either: its call fails with the answer of the server.
     */
    @InternalStreamChatApi
    public val deletedScheduledMessagesAlreadySent: Flow<ScheduledMessage>
        get() = scheduledMessageManager.deletedAlreadySent

    /**
     * The current user's scheduled messages in a channel or a thread, from [scheduledMessages].
     *
     * @param cid The channel of the scheduled messages in the format `type:id`.
     * @param parentId The ID of the thread, or null for the messages scheduled in the channel, outside threads.
     *
     * @return A [Flow] of the scheduled messages, in the order of [scheduledMessages].
     */
    @JvmOverloads
    public fun scheduledMessages(cid: String, parentId: String? = null): Flow<List<ScheduledMessage>> =
        scheduledMessageManager.scheduledMessages.map { scheduledMessages ->
            scheduledMessages.filter { it.cid == cid && it.message.parentId == parentId }
        }.distinctUntilChanged()

    /**
     * Schedules a message to be sent at [scheduledAt]. Set [Message.parentId] to schedule a thread reply.
     *
     * The message is saved locally first, so it is in [scheduledMessages] right away with the
     * [ScheduledMessageStatus.PreparingToSchedule] status. It is sent to the server once its attachments are uploaded
     * and the device is online. The server answers later, on the scheduled message: a rejection sets its status to
     * [ScheduledMessageStatus.Failed], and [ScheduledMessage.failure] says why. When [scheduledAt] has passed by then,
     * the server sends it right away as a normal message.
     *
     * The message is refused before it is saved when it starts with `/` in a channel that has commands, when it
     * quotes a message that was deleted, when [scheduledAt] is further ahead than
     * [Config.scheduledMessagesMaxLeadTimeSeconds], or when the user already has as many pending scheduled messages as
     * [Config.scheduledMessagesMaxPerChannel] in the channel or [Config.scheduledMessagesMaxPerUser] in all channels,
     * as known from the channel config and messages saved on this device. It is also refused when no user is set.
     *
     * @param channelType The type of the channel.
     * @param channelId The ID of the channel.
     * @param message The message to send. Its attachments can have local files to upload.
     * @param scheduledAt The date when the message is sent. The server rounds it up to the next minute.
     *
     * @return Executable async [Call] responsible for scheduling the message, with the scheduled message as saved
     * locally.
     */
    @CheckResult
    public fun scheduleMessage(
        channelType: String,
        channelId: String,
        message: Message,
        scheduledAt: Date,
    ): Call<ScheduledMessage> {
        val messageWithId = message.ensureId()
        return CoroutineCall(userScope) {
            // Without a user, the message would be kept in memory and sent as the next user to connect.
            if (!isUserSet()) return@CoroutineCall Result.Failure(Error.GenericError("User is not set, can't schedule"))
            scheduledMessageManager.schedule("$channelType:$channelId", messageWithId, scheduledAt)
        }
    }

    /**
     * Queries the current user's scheduled messages: the pending ones first, then the failed ones, each sorted by
     * [ScheduledMessage.scheduledAt]. By default, a user has at most 100 pending scheduled messages, so the first
     * page of the default size holds all of them. The failed ones are kept for 7 days.
     *
     * The results are saved in [scheduledMessages]. When the query has no status filter and returns a single page, the
     * scheduled messages of the queried channel, or of every channel, that are not in the results are removed from
     * [scheduledMessages], for example the ones sent while the device was offline. The ones not on the server yet, or
     * scheduled while the query ran, are kept. Such a query of every channel also sets
     * [hasLoadedAllScheduledMessages].
     *
     * @param cid The channel of the scheduled messages in the format `type:id`, or null for every channel.
     * @param statuses The statuses of the scheduled messages, or empty for every status.
     * @param limit The maximum number of scheduled messages to return, from 1 to 100. A value outside that range is
     * moved into it.
     * @param next The cursor of the page to return, from [QueryScheduledMessagesResult.next], or null for the first
     * page.
     *
     * @return Executable async [Call] responsible for querying the scheduled messages.
     */
    @CheckResult
    @JvmOverloads
    public fun queryScheduledMessages(
        cid: String? = null,
        statuses: Set<ScheduledMessageQueryStatus> = emptySet(),
        limit: Int = DEFAULT_SCHEDULED_MESSAGES_LIMIT,
        next: String? = null,
    ): Call<QueryScheduledMessagesResult> {
        return CoroutineCall(userScope) {
            scheduledMessageManager.query(cid, statuses, limit, next)
        }
    }

    /**
     * Edits the content of a scheduled message, and reschedules it when [scheduledAt] is set. The change is saved
     * locally first, and sent to the server like a new scheduled message (see [scheduleMessage]). An edit made
     * before the message reached the server goes out with it.
     *
     * A pending [sendScheduledMessageNow] is kept when only the content changes: the edit is sent first, then the
     * message is sent now. A [scheduledAt] other than the current date cancels it, unless its request was already
     * sent, so the message is sent at that date.
     *
     * The edit is refused before it is saved when the message starts with `/` in a channel that has commands, when it
     * quotes a message that was deleted, or when [scheduledAt] is further ahead than
     * [Config.scheduledMessagesMaxLeadTimeSeconds], as known from the channel config and messages saved on this
     * device. A message the server failed to send ([ScheduledMessageFailure.ServerFailedPublishing]) can't be edited:
     * the server rejects the edit, so delete it and schedule a new message instead.
     *
     * @param id The ID of the scheduled message.
     * @param message The new content, which replaces the whole content of the scheduled message. The
     * [ScheduledMessage.message] can be passed back with its changes. For a message a backend scheduled, remove the
     * `mml` of its [Message.extraData] first, as a client can't send it without the permission.
     * @param scheduledAt The new date when the message is sent, or null to keep it. The server rounds it up to the next
     * minute.
     *
     * @return Executable async [Call] responsible for editing the scheduled message, with the scheduled message as
     * saved locally.
     */
    @CheckResult
    @JvmOverloads
    public fun updateScheduledMessage(
        id: String,
        message: Message,
        scheduledAt: Date? = null,
    ): Call<ScheduledMessage> = CoroutineCall(userScope) {
        scheduledMessageManager.update(id, message, scheduledAt)
    }

    /**
     * Changes the date when a scheduled message is sent. The change is saved locally first, and sent to the server
     * like a new scheduled message (see [scheduleMessage]). It cancels a pending [sendScheduledMessageNow] whose
     * request was not sent yet, so the message is sent at the new date.
     *
     * It is refused before it is saved when the message quotes a message that was deleted, or when [scheduledAt] is
     * further ahead than [Config.scheduledMessagesMaxLeadTimeSeconds], as known from the channel config and messages
     * saved on this device. A message the server failed to send ([ScheduledMessageFailure.ServerFailedPublishing])
     * can't be rescheduled: the server rejects it, so delete it and schedule a new message instead.
     *
     * @param id The ID of the scheduled message.
     * @param scheduledAt The new date when the message is sent. The server rounds it up to the next minute.
     *
     * @return Executable async [Call] responsible for rescheduling the message, with the scheduled message as saved
     * locally.
     */
    @CheckResult
    public fun rescheduleMessage(id: String, scheduledAt: Date): Call<ScheduledMessage> = CoroutineCall(userScope) {
        scheduledMessageManager.reschedule(id, scheduledAt)
    }

    /**
     * Deletes a scheduled message, so it is never sent. Failed scheduled messages can be deleted too. The message
     * leaves [scheduledMessages] right away, and is deleted on the server once the device is online. A message that is
     * not on the server yet is only deleted locally, and deleted on the server too if its scheduling is in flight. If
     * the server can't delete it, the message comes back in [scheduledMessages] with a [ScheduledMessage.failure], and
     * [resendScheduledMessage] or another delete deletes it again. When the server had already sent it, or it was
     * already deleted, it is only removed.
     *
     * @param id The ID of the scheduled message.
     *
     * @return Executable async [Call] responsible for deleting the scheduled message locally, or on the server when
     * this device does not know it.
     */
    @CheckResult
    public fun deleteScheduledMessage(id: String): Call<Unit> = CoroutineCall(userScope) {
        scheduledMessageManager.delete(id)
    }

    /**
     * Sends a scheduled message right away, instead of at its date. The message is only marked locally: it is sent
     * once its pending changes and attachments are on the server, so it never goes out with older content.
     *
     * When the latest changes of the message failed to reach the server, they are sent again first.
     *
     * A [rescheduleMessage], or an [updateScheduledMessage] that changes the date, cancels it. An edit of the content
     * alone keeps it. A send now already sent to the server is not cancelled.
     *
     * It is refused when the message quotes a message that was deleted, as known from the messages saved on this
     * device. A message the server failed to send ([ScheduledMessageFailure.ServerFailedPublishing]) can't be sent
     * now: the server rejects it.
     *
     * @param id The ID of the scheduled message.
     *
     * @return Executable async [Call] responsible for sending the scheduled message, with the scheduled message as
     * saved locally.
     */
    @CheckResult
    public fun sendScheduledMessageNow(id: String): Call<ScheduledMessage> = CoroutineCall(userScope) {
        scheduledMessageManager.sendNow(id)
    }

    /**
     * Sends again the changes of a scheduled message that could not reach the server, when
     * [ScheduledMessage.failure] is a [ScheduledMessageFailure.ServerRejectedScheduling] or a
     * [ScheduledMessageFailure.LocalDeviceFailedScheduling], whatever its [ScheduledMessageFailure.isRetryable] says.
     * Attachments that failed to upload are uploaded again, and a message whose deletion failed is deleted again.
     *
     * @param id The ID of the scheduled message.
     *
     * @return Executable async [Call] responsible for resending the changes, with the scheduled message as saved
     * locally.
     */
    @CheckResult
    public fun resendScheduledMessage(id: String): Call<ScheduledMessage> = CoroutineCall(userScope) {
        scheduledMessageManager.resend(id)
    }

    private fun warmUp() {
        if (config.warmUp) {
            api.warmUp()
        }
    }

    private fun isUserSet() = userStateService.state !is UserState.NotSet

    /**
     * Generate a developer token that can be used to connect users while the app is using a development environment.
     *
     * @param userId the desired id of the user to be connected.
     */
    public fun devToken(userId: String): String = tokenUtils.devToken(userId)

    @CheckResult
    internal fun <R, T : Any> Call<T>.precondition(
        pluginsList: List<R>,
        preconditionCheck: suspend R.() -> Result<Unit>,
    ): Call<T> = withPrecondition(userScope) {
        pluginsList.map { plugin ->
            plugin.preconditionCheck()
        }.firstOrNull { it is Result.Failure } ?: Result.Success(Unit)
    }

    /**
     * Builder to initialize the singleton [ChatClient] instance and configure its parameters.
     *
     * @param apiKey The API key of your Stream Chat app obtained from the
     * [Stream Dashboard](https://dashboard.getstream.io/).
     * @param appContext The application [Context].
     */
    @Suppress("TooManyFunctions")
    public class Builder(private val apiKey: String, private val appContext: Context) : ChatClientBuilder() {

        private var forceInsecureConnection = false
        private var forceHttpUrl: String? = null
        private var forceWsUrl: String? = null
        private var baseUrl: String = "chat.stream-io-api.com"
        private var cdnUrl: String? = null
        private var logLevel = ChatLogLevel.NOTHING
        private var warmUp: Boolean = true
        private var loggerHandler: ChatLoggerHandler? = null
        private var clientDebugger: ChatClientDebugger? = null
        private var notificationsHandler: NotificationHandler? = null
        private var notificationConfig: NotificationConfig = NotificationConfig(pushNotificationsEnabled = false)
        private var fileUploader: FileUploader? = null
        private var sendMessageInterceptor: SendMessageInterceptor? = null
        private val tokenManager: TokenManager = TokenManagerImpl()
        private var customOkHttpClient: OkHttpClient? = null
        private var userCredentialStorage: UserCredentialStorage? = null
        private var retryPolicy: RetryPolicy = NoRetryPolicy()
        private var distinctApiCalls: Boolean = true
        private var debugRequests: Boolean = false
        private var chatClientConfig: ChatClientConfig = ChatClientConfig()
        private var uploadAttachmentsNetworkType = UploadAttachmentsNetworkType.CONNECTED
        private var fileTransformer: FileTransformer = NoOpFileTransformer
        private var apiModelTransformers: ApiModelTransformers = ApiModelTransformers()
        private var cdn: CDN? = null
        private var appName: String? = null
        private var appVersion: String? = null

        /**
         * Sets the log level to be used by the client.
         *
         * See [ChatLogLevel] for details about the available options.
         *
         * We strongly recommend using [ChatLogLevel.NOTHING] in production builds,
         * which produces no logs.
         *
         * @param level The log level to use.
         */
        public fun logLevel(level: ChatLogLevel): Builder {
            logLevel = level
            return this
        }

        /**
         * Sets a [ChatLoggerHandler] instance that will receive log events from the SDK.
         *
         * Use this to forward SDK events to your own logging solutions.
         *
         * See the FirebaseLogger class in the UI Components sample app for an example implementation.
         *
         * @param loggerHandler Your custom [ChatLoggerHandler] implementation.
         */
        public fun loggerHandler(loggerHandler: ChatLoggerHandler): Builder {
            this.loggerHandler = loggerHandler
            return this
        }

        /**
         * Sets a [ChatClientDebugger] instance that will be invoked accordingly through various flows within SDK.
         *
         * Use this to debug SDK inner processes like [Message] sending.
         *
         * @param clientDebugger Your custom [ChatClientDebugger] implementation.
         */
        public fun clientDebugger(clientDebugger: ChatClientDebugger): Builder {
            this.clientDebugger = clientDebugger
            return this
        }

        /**
         * Sets a custom [NotificationHandler] that the SDK will use to handle everything
         * around push notifications. Create your own subclass and override methods to customize
         * notification appearance and behavior.
         *
         * See the
         * [Push Notifications](https://staging.getstream.io/chat/docs/sdk/android/client/guides/push-notifications/)
         * documentation for more information.
         *
         *
         * @param notificationConfig Config push notification.
         * @param notificationsHandler Your custom class implementation of [NotificationHandler].
         */
        @JvmOverloads
        public fun notifications(
            notificationConfig: NotificationConfig,
            notificationsHandler: NotificationHandler =
                NotificationHandlerFactory.createNotificationHandler(
                    context = appContext,
                    notificationConfig = notificationConfig,
                ),
        ): Builder = apply {
            this.notificationConfig = notificationConfig
            this.notificationsHandler = notificationsHandler
        }

        /**
         * Sets a custom [FileTransformer] implementation that will be used by the client to transform
         * files before uploading them.
         */
        public fun fileTransformer(fileTransformer: FileTransformer): Builder = apply {
            this.fileTransformer = fileTransformer
        }

        /**
         * Sets a custom [ApiModelTransformers] implementation that will be used by the client to transform models.
         */
        public fun withApiModelTransformer(apiModelTransformers: ApiModelTransformers): Builder = apply {
            this.apiModelTransformers = apiModelTransformers
        }

        /**
         * Sets a custom file uploader implementation that will be used by the client
         * to upload files and images.
         *
         * The default implementation uses Stream's own CDN to store these files,
         * which has a 100 MB upload size limit.
         *
         * For more info, see
         * [the File Uploads documentation](https://getstream.io/chat/docs/android/file_uploads/?language=kotlin).
         *
         * @param fileUploader Your custom implementation of [FileUploader].
         */
        public fun fileUploader(fileUploader: FileUploader): Builder {
            this.fileUploader = fileUploader
            return this
        }

        /**
         * Sets a custom message sender implementation that will be used to send messages to the server.
         * By providing a custom [SendMessageInterceptor] you can override the logic for sending messages with your own
         * custom logic.
         *
         * Example: You can use this to send any message to your own server (instead of the Stream server), which would
         * later be synced between your own server and the Stream server.
         *
         * See [SendMessageInterceptor] for more information.
         *
         * IMPORTANT: This is an experimental API and can be changed or removed in the future.
         *
         * @param sendMessageInterceptor Your custom implementation of [SendMessageInterceptor].
         */
        public fun sendMessageInterceptor(sendMessageInterceptor: SendMessageInterceptor): Builder {
            this.sendMessageInterceptor = sendMessageInterceptor
            return this
        }

        /**
         * By default, ChatClient performs a dummy HTTP call to the Stream API
         * when a user is set to initialize the HTTP connection and make subsequent
         * requests reusing this connection execute faster.
         *
         * Calling this method disables this connection warm-up behavior.
         */
        public fun disableWarmUp(): Builder = apply {
            warmUp = false
        }

        /**
         * Sets a custom [OkHttpClient] that will be used by the client to
         * perform API calls to Stream.
         *
         * Use this to configure parameters like timeout values, or to
         * add interceptors to process all network requests.
         *
         * @param okHttpClient The client to use for API calls.
         */
        public fun okHttpClient(okHttpClient: OkHttpClient): Builder = apply {
            this.customOkHttpClient = okHttpClient
        }

        /**
         * Sets the base URL to be used by the client.
         *
         * By default, this is the URL of Stream's
         * [Edge API Infrastructure](https://getstream.io/blog/chat-edge-infrastructure/),
         * which provides low latency regardless of which region your Stream
         * app is hosted in.
         *
         * You should only change this URL if you're on dedicated Stream
         * Chat infrastructure.
         *
         * @param value The base URL to use.
         */
        public fun baseUrl(value: String): Builder = apply {
            baseUrl = value.extractBaseUrl()
        }

        /**
         * Sets the HTTP URL to be used by the client.
         *
         * This for internal use only.
         *
         * @param value The HTTP URL to use.
         */
        @InternalStreamChatApi
        public fun forceHttpUrl(value: String): Builder = apply {
            forceHttpUrl = value
        }

        /**
         * Sets the WebSocket URL to be used by the client.
         *
         * This for internal use only.
         *
         * @param value The WebSocket URL to use.
         */
        @InternalStreamChatApi
        public fun forceWsUrl(value: String): Builder = apply {
            forceWsUrl = value
        }

        /**
         * Sets a custom [CDN] implementation to be used by the client.
         *
         * @param cdn The custom CDN implementation.
         */
        public fun cdn(cdn: CDN): Builder = apply {
            this.cdn = cdn
        }

        /**
         * Sets the CDN URL to be used by the client.
         */
        public fun cdnUrl(value: String): Builder = apply {
            cdnUrl = value.extractBaseUrl()
        }

        /**
         * Force to use insecure connection (HTTP) instead of secure connection (HTTPS).
         * This is useful for testing purposes.
         * By default, the client uses HTTPS.
         * Production apps should always use HTTPS.
         */
        public fun forceInsecureConnection(): Builder = apply {
            forceInsecureConnection = true
        }

        /**
         * Specifies the client configuration.
         *
         * @param config The [ChatClientConfig] to be used.
         */
        public fun config(config: ChatClientConfig): Builder = apply {
            chatClientConfig = config
        }

        /**
         * Overrides a default, based on shared preferences implementation for [UserCredentialStorage].
         */
        public fun credentialStorage(credentialStorage: UserCredentialStorage): Builder = apply {
            userCredentialStorage = credentialStorage
        }

        /**
         * Debug requests using [io.getstream.chat.android.client.plugins.requests.ApiRequestsAnalyser]. Use this to
         * debug your requests. This shouldn't be enabled in release builds as it uses a memory cache.
         */
        public fun debugRequests(shouldDebug: Boolean): Builder = apply {
            this.debugRequests = shouldDebug
        }

        /**
         * Sets a custom [RetryPolicy] used to determine whether a particular call should be retried.
         * By default, no calls are retried.
         * @see [NoRetryPolicy]
         *
         * @param retryPolicy Custom [RetryPolicy] implementation.
         */
        public fun retryPolicy(retryPolicy: RetryPolicy): Builder = apply {
            this.retryPolicy = retryPolicy
        }

        /**
         * Allows simultaneous network calls of the same request, avoiding combining them into one.
         * By default [distinctApiCalls] is enabled.
         */
        public fun disableDistinctApiCalls(): Builder = apply {
            this.distinctApiCalls = false
        }

        /**
         * An enumeration of various network types used as a constraint inside upload attachments worker.
         */
        public fun uploadAttachmentsNetworkType(type: UploadAttachmentsNetworkType): Builder = apply {
            this.uploadAttachmentsNetworkType = type
        }

        /**
         * Sets name of the application that is using the Stream Chat SDK. Used for logging and debugging purposes.
         */
        public fun appName(appName: String): Builder = apply {
            this.appName = appName
        }

        /**
         * Sets version of the application that is using the Stream Chat SDK. Used for logging and debugging purposes.
         * Eg: 1.0.0
         */
        public fun appVersion(appVersion: String): Builder = apply {
            this.appVersion = appVersion
        }

        public override fun build(): ChatClient {
            return super.build()
        }

        @InternalStreamChatApi
        @SuppressWarnings("LongMethod")
        override fun internalBuild(): ChatClient {
            if (apiKey.isEmpty()) {
                throw IllegalStateException("apiKey is not defined in " + this::class.java.simpleName)
            }

            instance?.run {
                Log.e(
                    "Chat",
                    "[ERROR] You have just re-initialized ChatClient, old configuration has been overridden [ERROR]",
                )
            }

            // Use clear text traffic for instrumented tests
            val isInsecureConnection = forceInsecureConnection || baseUrl.contains("localhost")
            val httpProtocol = if (isInsecureConnection) "http" else "https"
            val wsProtocol = if (isInsecureConnection) "ws" else "wss"
            val lifecycle = ProcessLifecycleOwner.get().lifecycle

            val config = ChatApiConfig(
                apiKey = apiKey,
                httpUrl = forceHttpUrl ?: "$httpProtocol://$baseUrl/",
                cdnHttpUrl = "$httpProtocol://${cdnUrl ?: baseUrl}/",
                wssUrl = forceWsUrl ?: "$wsProtocol://$baseUrl/",
                warmUp = warmUp,
                loggerConfig = ChatLoggerConfigImpl(logLevel, loggerHandler),
                distinctApiCalls = distinctApiCalls,
                debugRequests = debugRequests,
                notificationConfig = notificationConfig,
                fastEventParsing = chatClientConfig.fastEventParsing,
                isEventProtocolV3Enabled = chatClientConfig.isEventProtocolV3Enabled,
                offlineEnabled = chatClientConfig.offlineEnabled,
            )
            setupStreamLog()

            val clientScope = ClientScope()
            val userScope = UserScope(clientScope)

            clientScope.launch {
                warmUpReflection()
            }

            val serverClockOffset = ServerClockOffset()

            val module =
                ChatModule(
                    appContext = appContext,
                    clientScope = clientScope,
                    userScope = userScope,
                    config = config,
                    notificationsHandler = notificationsHandler,
                    apiModelTransformers = apiModelTransformers,
                    fileTransformer = fileTransformer,
                    fileUploader = fileUploader,
                    sendMessageInterceptor = sendMessageInterceptor,
                    cdn = cdn,
                    tokenManager = tokenManager,
                    customOkHttpClient = customOkHttpClient,
                    clientDebugger = clientDebugger,
                    lifecycle = lifecycle,
                    appName = this.appName,
                    appVersion = this.appVersion,
                    serverClockOffset = serverClockOffset,
                )

            val api = module.api()
            val appSettingsManager = AppSettingManager(api)

            val videoCache = chatClientConfig.cacheConfig.video?.let {
                VideoMediaCache.create(appContext, StreamFileManager().getVideoCache(appContext), it)
            }
            val mediaDataSourceFactory = StreamMediaDataSource.factory(appContext, cdn, videoCache)
            val audioPlayer: AudioPlayer = StreamAudioPlayer(
                mediaPlayer = NativeMediaPlayerImpl(mediaDataSourceFactory) {
                    ExoPlayer.Builder(appContext)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AUDIO_CONTENT_TYPE_MUSIC)
                                .build(),
                            true,
                        )
                        .build()
                },
                userScope = userScope,
            )

            val database = ChatClientDatabase.build(appContext)
            val repository = ChatClientRepository.from(database)

            val allPluginFactories = setupPluginFactories(
                chatClientConfig = chatClientConfig,
            )
            val mutableClientState = MutableClientState(module.networkStateProvider)

            return ChatClient(
                config = config,
                api = api,
                dtoMapping = module.dtoMapping,
                notifications = module.notifications(),
                tokenManager = tokenManager,
                userCredentialStorage = userCredentialStorage ?: SharedPreferencesCredentialStorage(appContext),
                userStateService = module.userStateService,
                clientDebugger = clientDebugger ?: StubChatClientDebugger,
                clientScope = clientScope,
                userScope = userScope,
                retryPolicy = retryPolicy,
                appSettingsManager = appSettingsManager,
                chatSocket = module.chatSocket,
                serverClockOffset = serverClockOffset,
                pluginFactories = allPluginFactories,
                repositoryFactoryProvider = allPluginFactories
                    .filterIsInstance<RepositoryFactory.Provider>()
                    .firstOrNull()
                    ?: NoOpRepositoryFactory.Provider,
                mutableClientState = mutableClientState,
                currentUserFetcher = module.currentUserFetcher,
                audioPlayer = audioPlayer,
                repository = repository,
                fileTransformer = fileTransformer,
                messageReceiptReporter = MessageReceiptReporter(
                    scope = userScope,
                    messageReceiptRepository = repository,
                    api = api,
                ),
                messageReceiptManager = MessageReceiptManager(
                    now = ::Date,
                    getRepositoryFacade = { instance().repositoryFacade },
                    getConfirmedUser = { mutableClientState.confirmedUser },
                    getActiveChannel = { cid -> instance().activeChannelReadState(cid) },
                    messageReceiptRepository = repository,
                    api = api,
                ),
                cdn = cdn,
                videoCache = videoCache,
            ).apply {
                attachmentsSender = AttachmentsSender(
                    context = appContext,
                    networkType = uploadAttachmentsNetworkType,
                    clientState = clientState,
                    scope = clientScope,
                    isChannelBeingCreated = { cid -> logicRegistry.isChannelBeingCreated(cid, repositoryFacade) },
                )
            }
        }

        private fun setupPluginFactories(
            chatClientConfig: ChatClientConfig,
        ): List<PluginFactory> {
            return buildList {
                // Mandatory plugins first
                add(ThrottlingPluginFactory)
                add(MessageDeliveredPluginFactory)
                // State plugin
                add(StreamStatePluginFactory(chatClientConfig, appContext))
                // Always installed: with offline support disabled its database is kept in memory only.
                add(
                    StreamOfflinePluginFactory(
                        appContext = appContext,
                        ignoredChannelTypes = chatClientConfig.ignoredOfflineChannelTypes,
                        isLocalUnreadCountEnabled = chatClientConfig.isLocalUnreadCountEnabled,
                        inMemory = !chatClientConfig.offlineEnabled,
                        inMemoryMessageLimits = chatClientConfig.inMemoryMessageLimits(),
                    ),
                )
            }
        }

        private fun setupStreamLog() {
            if (!StreamLog.isInstalled && logLevel != ChatLogLevel.NOTHING) {
                StreamLog.setValidator(StreamLogLevelValidator(logLevel))
                StreamLog.install(
                    CompositeStreamLogger(
                        AndroidStreamLogger(),
                        StreamLoggerHandler(loggerHandler),
                    ),
                )
            }
        }

        /**
         * Our [CustomObjectDtoAdapter] is using KClass.members - the first call for
         * each class is quite slow (can be hundreds of milliseconds). We can launch this
         * asynchronously while the Chat SDK is being prepared. This will save us from
         * the reflection delay later.
         */
        private fun warmUpReflection() {
            io.getstream.chat.android.network.models.MessageResponse::class.members
            io.getstream.chat.android.network.models.UserResponse::class.members
            io.getstream.chat.android.network.models.UserResponseCommonFields::class.members
            io.getstream.chat.android.network.models.OwnUserResponse::class.members
            io.getstream.chat.android.network.models.ChannelResponse::class.members
            io.getstream.chat.android.network.models.ChannelMemberResponse::class.members
            io.getstream.chat.android.network.models.Attachment::class.members
            io.getstream.chat.android.network.models.ReactionResponse::class.members
        }
    }

    public abstract class ChatClientBuilder @InternalStreamChatApi public constructor() {

        /**
         * Create a [ChatClient] instance based on the current configuration
         * of the [Builder].
         */
        public open fun build(): ChatClient = internalBuild()
            .also {
                instance = it
            }

        @InternalStreamChatApi
        public abstract fun internalBuild(): ChatClient
    }

    public companion object {
        @PublishedApi
        @InternalStreamChatApi
        internal const val TAG: String = "Chat:Client"

        /**
         * Header used to track which SDK is being used.
         */
        @InternalStreamChatApi
        @JvmStatic
        public var VERSION_PREFIX_HEADER: VersionPrefixHeader = VersionPrefixHeader.Default

        /**
         * Flag used to track whether offline support is enabled. No longer read or written by the SDK.
         */
        @Deprecated("Use ChatClientConfig.offlineEnabled instead. This flag will be removed in v8.")
        @InternalStreamChatApi
        @JvmStatic
        public var OFFLINE_SUPPORT_ENABLED: Boolean = false

        private const val MAX_COOLDOWN_TIME_SECONDS = 120
        private const val DEFAULT_CONNECTION_STATE_TIMEOUT = 10_000L
        private const val KEY_MESSAGE_ACTION = "image_action"
        private const val MESSAGE_ACTION_SEND = "send"
        private const val MESSAGE_ACTION_SHUFFLE = "shuffle"
        private val THIRTY_DAYS_IN_MILLISECONDS = 30.days.inWholeMilliseconds
        private const val INITIALIZATION_DELAY = 100L
        internal const val DEFAULT_SCHEDULED_MESSAGES_LIMIT = 100
        public const val RESOLVE_DEPENDENCY_TIMEOUT: Long = 10_000L

        private var instance: ChatClient? = null

        @JvmField
        public val DEFAULT_SORT: QuerySorter<Member> = QuerySortByField.descByName("last_updated")

        internal const val ANONYMOUS_USER_ID = "!anon"
        private val anonUser by lazy { User(id = ANONYMOUS_USER_ID) }

        @JvmStatic
        public fun instance(): ChatClient {
            return instance
                ?: throw IllegalStateException(
                    "ChatClient.Builder::build() must be called before obtaining ChatClient instance",
                )
        }

        @JvmStatic
        public val isInitialized: Boolean
            get() = instance != null

        /**
         * Handles push message.
         * If user is not connected - automatically restores last user credentials and sets user without
         * connecting to the socket.
         * Push message will be handled internally unless user overrides [NotificationHandler.onPushMessage]
         * Be sure to initialize ChatClient before calling this method!
         *
         * @param pushMessage The push message to handle.
         *
         * @see [NotificationHandler.onPushMessage]
         * @throws IllegalStateException if called before initializing ChatClient
         */
        @Throws(IllegalStateException::class)
        @JvmStatic
        public fun handlePushMessage(pushMessage: PushMessage) {
            ensureClientInitialized().run {
                val type = pushMessage.type.orEmpty()
                if (!config.notificationConfig.ignorePushMessageWhenUserOnline(type) || !isSocketConnected()) {
                    clientScope.launch {
                        setUserWithoutConnectingIfNeeded()
                        notifications.onPushMessage(pushMessage, pushNotificationReceivedListener)
                    }
                } else {
                    // We ignore push messages if the WS is connected (this prevents unnecessary IO).
                    // Push notifications can also be fully disabled from the dashboard for not connected users.
                    logger.v { "[handlePushMessage] received push message while WS is connected - ignoring" }
                }
            }
        }

        @Throws(IllegalStateException::class)
        internal fun displayNotification(notification: ChatNotification) {
            ensureClientInitialized().notifications.displayNotification(notification)
        }

        /**
         * Sets device.
         * Be sure to initialize ChatClient before calling this method!
         *
         * @throws IllegalStateException if called before initializing ChatClient
         */
        @Throws(IllegalStateException::class)
        internal fun setDevice(device: Device) {
            ensureClientInitialized().setPushDevice(device)
        }

        @Throws(IllegalStateException::class)
        private fun ensureClientInitialized(): ChatClient {
            check(isInitialized) { "ChatClient should be initialized first!" }
            return instance()
        }
    }
}
