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

package io.getstream.chat.android.client.internal.state.plugin.logic.querychannels.internal

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryChannelsResult
import io.getstream.chat.android.client.errors.isPermanent
import io.getstream.chat.android.client.internal.state.sync.internal.QUERY_CHANNELS_MAX_LIMIT
import io.getstream.chat.android.client.utils.internal.ChannelId
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Filters
import io.getstream.result.Result
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * A channel that an event asked to watch and add to a list.
 *
 * @property eventChannel The channel the last event that carries a complete one has, or `null` when there is none.
 * @property mayBeUnreadable Whether the user may no longer have access to the channel.
 */
internal data class ChannelToWatch(val eventChannel: Channel?, val mayBeUnreadable: Boolean)

/**
 * Watches the channels that events add to the channel lists, with as few requests as possible.
 */
internal class ChannelsWatcher(private val client: ChatClient) {

    /**
     * Watches [cids]. The state, the database and the plugins are updated for each one as by a watch of its own.
     *
     * @param cids The channels to watch. Malformed cids are left out of the results.
     * @param cidsToRequestAlone The ones the user may no longer have access to. The server can reject a whole request
     * for one channel the user cannot read, so they are not requested with the others.
     *
     * @return The result of each channel by its cid.
     */
    suspend fun watch(cids: Set<String>, cidsToRequestAlone: Set<String>): Map<String, Result<Channel>> {
        val (alone, together) = cids.mapNotNull(ChannelId::fromCid).partition { it.cid in cidsToRequestAlone }
        return buildMap {
            together.chunked(QUERY_CHANNELS_MAX_LIMIT).forEach { chunk ->
                putAll(if (chunk.size == 1) watchEach(chunk) else watchTogether(chunk))
            }
            putAll(watchEach(alone))
        }
    }

    private suspend fun watchEach(channelIds: List<ChannelId>): Map<String, Result<Channel>> =
        channelIds.associate { it.cid to client.channel(it.cid).watch().await() }

    private suspend fun watchTogether(channelIds: List<ChannelId>): Map<String, Result<Channel>> = coroutineScope {
        val cids = channelIds.map(ChannelId::cid)
        val request = QueryChannelsRequest(filter = Filters.`in`("cid", cids), limit = cids.size)
        val query = async { client.queryChannelsInternal(request).await() }
        channelIds
            .map { id -> async { id.cid to client.watchChannel(id.type, id.id) { query.await().of(id.cid) }.await() } }
            .awaitAll()
            .toMap()
    }

    /**
     * The result for one channel of the query, or `null` when the channel needs a request of its own: the query leaves
     * out channels that a watch returns, such as hidden ones, and one rejected channel fails the whole query.
     */
    private fun Result<QueryChannelsResult>.of(cid: String): Result<Channel>? = when (this) {
        is Result.Success -> value.channels.find { it.cid == cid }?.let { Result.Success(it) }
        is Result.Failure -> takeUnless { value.isPermanent() }
    }
}
