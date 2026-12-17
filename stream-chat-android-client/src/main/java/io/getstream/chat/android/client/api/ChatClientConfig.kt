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

package io.getstream.chat.android.client.api

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.cache.StreamCacheConfig
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.TimeDuration

/**
 * Provides a configuration for the [ChatClient] behavior.
 *
 * @param userPresence Controls whether the SDK subscribes to and processes user presence events (online/offline status,
 * last active time). When enabled (default: `true`), the SDK receives real-time updates about user presence changes
 * and updates the user objects in channels, members, and watchers accordingly. This affects both WebSocket event
 * subscriptions and the `presence` parameter in API requests. Disabling this can reduce network traffic and processing
 * overhead if your application doesn't need to display user online/offline status.
 *
 * @param isAutomaticSyncOnReconnectEnabled Specifies if local data is updated with subscribing to web-socket events
 * after reconnection.
 * When turning this off, it is up for SDK user to observe web-socket connection state for
 * reconnection and syncing data by calling, for example [ChatClient.queryChannels], or the [StatePlugin] methods such
 * as [ChatClient.queryChannelsAsState] / [ChatClient.watchChannelAsState]. Note that these calls fetch the latest
 * state and also subscribe to web-socket events if the query's `watch` is set to true.
 *
 * Web-socket connection status can be monitored by observing the [ClientState.connectionState] flow, exposed from the
 * [ChatClient.clientState]:
 * ```kotlin
 * client.clientState.connectionState.collectLatest { state ->
 *     when (state) {
 *         is ConnectionState.Connected -> {
 *             // Data can be updated and watching can be resumed
 *         }
 *         else -> {}
 *     }
 * }
 * ```
 *
 * @param syncMaxThreshold The maximum age threshold for pending local operations (channels, messages, reactions)
 * before they are considered too old to retry and are discarded. Default is 12 hours. When the SDK attempts to
 * retry failed operations (e.g., sending a message, creating a channel, adding a reaction) upon reconnection, it
 * checks if the operation's timestamp (createdLocallyAt, updatedLocallyAt, deletedAt, or createdAt) exceeds this
 * threshold. If it does, the operation is removed from the local database instead of being retried, preventing
 * the SDK from attempting to sync stale operations that are no longer relevant. A message that was never sent is
 * kept instead, marked as failed, so the user can resend or delete it. It is removed only when it has no local
 * creation date, or when its channel was never created and was itself removed as too old.
 *
 * @param now A function that provides the current time in milliseconds since epoch (Unix timestamp). Defaults to
 * [System.currentTimeMillis]. This is used throughout the state plugin for time-based operations such as:
 * - Determining if pinned messages have expired (based on `pinExpires` timestamp)
 * - Calculating sync thresholds and time differences
 * - Timestamping state updates
 * This parameter primarily exists for testing purposes, allowing tests to inject a controlled time source, but can
 * also be used in production if you need custom time handling (e.g., using a synchronized server time).
 *
 * @param messageLimitConfig Configuration that controls the maximum number of messages kept in memory for different
 * channel types. This helps manage memory usage in channels with large message histories. When the number of messages
 * exceeds the configured limit (plus a buffer), older messages are automatically trimmed from the in-memory state.
 * By default, no limits are applied, meaning all messages are kept in memory. See [MessageLimitConfig] and
 * [ChannelMessageLimit] for configuration details.
 *
 * @param useLegacyChannelLogic When set to true, the SDK uses the legacy channel state management logic for
 * handling channel updates and events. This may be necessary for compatibility with existing implementations.
 * When set to false, the SDK employs the new channel state management logic, which includes optimizations and
 * performance improvements. Default is false.
 *
 * @param offlineEnabled Flag to enable or disable offline support. Default is `true`.
 *
 * @param ignoredOfflineChannelTypes Set of channel types to be ignored by offline support. Default is
 *   an empty set.
 *
 * @param fastEventParsing Enables the fast event-parsing path for events received over the WebSocket, returned by
 * `/sync` (including [io.getstream.chat.android.client.ChatClient.getSyncHistory]), or returned when sending an event.
 * When enabled, supported event types are parsed directly into domain models; other event types, and events the fast
 * path cannot read, go through the default parser, so behavior is preserved for events the fast path does not handle.
 * Currently supported event types: `message.new`. Disabled by default. The set of supported event types may grow over
 * time.
 *
 * @param cacheConfig Configuration for the SDK's user-configurable on-disk caches. By default all caches are off. See
 * [StreamCacheConfig] for the available cache types and their options.
 *
 * @param isLocalUnreadCountEnabled When enabled, the per-channel unread count is tracked on-device for channels where
 * server-side read events are disabled ([io.getstream.chat.android.models.Config.readEventsEnabled] is `false`, typical
 * for livestream channels): incoming messages increment a local counter and marking the channel as read resets it
 * without a network request. Defaults to `false`.
 *
 * @param isEventProtocolV3Enabled When enabled, the client connects with WebSocket event protocol v3, which leaves
 * `channel.members` out of `channel.updated`, `member.*`, `notification.message_new` and
 * `notification.added_to_channel` events of channels with more than 100 members. The SDK keeps the members it already
 * has, but [io.getstream.chat.android.models.Channel.members] on these events is empty, so read the members from the
 * channel state and the count from [io.getstream.chat.android.models.Channel.memberCount]. Defaults to `false`.
 */
public data class ChatClientConfig @JvmOverloads constructor(
    public val offlineEnabled: Boolean = true,
    public val ignoredOfflineChannelTypes: Set<String> = emptySet(),
    public val userPresence: Boolean = true,
    public val isAutomaticSyncOnReconnectEnabled: Boolean = true,
    public val syncMaxThreshold: TimeDuration = TimeDuration.hours(hours = 12),
    public val now: () -> Long = { System.currentTimeMillis() },
    public val messageLimitConfig: MessageLimitConfig = MessageLimitConfig(),
    public val useLegacyChannelLogic: Boolean = false,
    public val fastEventParsing: Boolean = false,
    public val cacheConfig: StreamCacheConfig = StreamCacheConfig(),
    public val isLocalUnreadCountEnabled: Boolean = false,
    public val isEventProtocolV3Enabled: Boolean = false,
)

/**
 * Configuration for message limits in channels.
 *
 * This configuration allows you to control memory usage by limiting the number of messages kept in the in-memory
 * state for different channel types. When a channel exceeds its configured message limit (plus a 30-message buffer
 * to avoid frequent trimming), the SDK automatically removes the oldest messages from memory while keeping the most
 * recent ones.
 *
 * Message trimming behavior:
 * - Only applies when not loading older messages (to avoid interfering with pagination)
 * - Sorts messages by creation time and keeps the most recent ones
 * - Sets `endOfOlderMessages` to `false` when trimming occurs (indicating more messages exist)
 * - Messages are removed from in-memory state. The local database keeps them, unless offline support is disabled
 *   and the database is itself kept in memory
 *
 * Use cases:
 * - Limit memory usage in channels with extensive message history
 * - Optimize performance in resource-constrained environments
 * - Configure different limits for different channel types (e.g., smaller limits for group channels, larger for DMs)
 *
 * Example configuration:
 * ```kotlin
 * ChatClientConfig(
 *     messageLimitConfig = MessageLimitConfig(
 *         channelMessageLimits = setOf(
 *             ChannelMessageLimit(channelType = "messaging", baseLimit = 1000),
 *             ChannelMessageLimit(channelType = "livestream", baseLimit = 500)
 *         )
 *     )
 * )
 * ```
 *
 * @param channelMessageLimits A set of [ChannelMessageLimit] defining the maximum number of messages to keep in
 * memory for different channel types. By default, this is an empty set, meaning no limits are applied and all
 * messages are kept in memory. Each channel type can have its own limit configured independently.
 *
 * @param messageBufferConfig Configuration for bounding the inbound `NewMessageEvent` buffer on selected channel
 * types. By default, no buffering is applied — events flow through the unbuffered path. See [MessageBufferConfig]
 * for details and trade-offs.
 */
public data class MessageLimitConfig(
    public val channelMessageLimits: Set<ChannelMessageLimit> = setOf(),
    public val messageBufferConfig: MessageBufferConfig = MessageBufferConfig(),
)

/**
 * Defines a message limit for a specific channel type.
 *
 * This class specifies the maximum number of messages to keep in memory for channels of a particular type.
 * When the number of messages in a channel exceeds this limit (plus a 30-message buffer), the SDK automatically
 * trims older messages from the in-memory state, keeping only the most recent messages up to the limit.
 *
 * Example usage:
 * ```kotlin
 * // Limit messaging channels to 100 messages in memory
 * ChannelMessageLimit(channelType = "messaging", baseLimit = 1000)
 *
 * // Limit livestream channels to 50 messages in memory
 * ChannelMessageLimit(channelType = "livestream", baseLimit = 500)
 * ```
 *
 * @param channelType The type of the channel for which this limit applies (e.g., "messaging", "livestream",
 * "commerce"). This should match the channel type used when creating channels. Channel types not specified in the
 * configuration will have no message limits applied.
 *
 * @param baseLimit The maximum number of messages to keep in memory for channels of this type. When the message
 * count exceeds `baseLimit + 30` (the buffer), the SDK trims messages down to this limit. Must be a positive integer.
 * The 30-message buffer is included to avoid trimming too frequently during normal message flow.
 */
public data class ChannelMessageLimit(
    public val channelType: String,
    public val baseLimit: Int,
)

/**
 * Configuration for buffering inbound `NewMessageEvent`s for specific channel types before they
 * are dispatched to the sequential event-handling pipeline.
 *
 * High-traffic channel types (e.g. livestreams) can produce a flood of new-message events that
 * arrive faster than they can be processed sequentially. This configuration applies a bounded
 * buffer with a configurable overflow strategy (e.g. drop oldest) for `NewMessageEvent`s on the
 * configured channel types only. Events for other channel types — and all non-`NewMessageEvent`
 * events — continue to flow through the default unbuffered path with `Int.MAX_VALUE` capacity,
 * so signal-critical events such as reads, bans or member updates are never dropped.
 *
 * By default this is a no-op: no channel types are configured, so the buffered code path is not
 * active and the SDK behaves exactly as if this configuration did not exist.
 *
 * **Event ordering caveat.** When buffering is active, `NewMessageEvent`s for opted-in channel
 * types flow through a separate buffer from all other events. As a consequence, the relative
 * ordering between buffered `NewMessageEvent`s and non-buffered events (e.g. `ReactionNewEvent`,
 * `MessageUpdatedEvent`) for the same channel is **not guaranteed** — a reaction added to
 * message X may be processed before the `NewMessageEvent` for X. Because this configuration
 * already tolerates dropping events on overflow, callers opting in are expected to tolerate
 * this consistency relaxation as well.
 *
 * Example — drop the oldest pending `NewMessageEvent` for `messaging` channels when more than
 * 100 are queued:
 * ```kotlin
 * ChatClientConfig(
 *     messageLimitConfig = MessageLimitConfig(
 *         messageBufferConfig = MessageBufferConfig(
 *             channelTypes = setOf("messaging"),
 *             capacity = 100,
 *             overflow = MessageBufferOverflow.DROP_OLDEST,
 *         ),
 *     ),
 * )
 * ```
 *
 * @param channelTypes The set of channel types whose `NewMessageEvent`s should be routed through
 * the bounded buffer. Channel types not in this set continue to use the unbuffered path. When
 * this set is empty (the default), buffering is disabled entirely and the per-event channel-type
 * check is skipped.
 *
 * @param capacity The maximum number of `NewMessageEvent`s that can be queued in the buffer
 * while the consumer is busy. Once exceeded, [overflow] decides which event to drop. Defaults to
 * `Int.MAX_VALUE`, which effectively disables overflow.
 *
 * @param overflow The strategy applied when the buffer is full:
 * - [MessageBufferOverflow.DROP_OLDEST] (default): the oldest queued event is evicted to make
 *   room for the new one. Useful for live channels where freshness matters more than completeness.
 * - [MessageBufferOverflow.DROP_LATEST]: the newest event is discarded and the queued events are
 *   kept.
 */
public data class MessageBufferConfig(
    public val channelTypes: Set<String> = emptySet(),
    public val capacity: Int = Int.MAX_VALUE,
    public val overflow: MessageBufferOverflow = MessageBufferOverflow.DROP_OLDEST,
)

/**
 * Strategy applied when the [MessageBufferConfig] buffer is full.
 *
 * Mirrors a subset of [kotlinx.coroutines.channels.BufferOverflow]: the suspending strategy is
 * intentionally excluded because the SDK emits into the buffer via non-suspending `tryEmit`,
 * which makes the suspending semantics unreachable.
 */
public enum class MessageBufferOverflow {
    /** Evict the oldest queued event to make room for the new one. */
    DROP_OLDEST,

    /** Discard the newest event and keep the queued events. */
    DROP_LATEST,
}
