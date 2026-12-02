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

package io.getstream.chat.android.client.internal.offline.repository.domain.channelconfig.internal

import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatStore
import io.getstream.chat.android.client.persistance.repository.ChannelConfigRepository
import io.getstream.chat.android.models.ChannelConfig
import java.util.Collections

/**
 * The channel config repository stores all channel configs in room as well as in memory.
 * Call channelConfigRepository.load to load all configs into memory.
 *
 * A config stays in memory when the write that stores it is rolled back.
 */
internal class DatabaseChannelConfigRepository(
    private val store: ChatStore,
    private val channelConfigDao: ChannelConfigDao,
) : ChannelConfigRepository {
    private val channelConfigs: MutableMap<String, ChannelConfig> = Collections.synchronizedMap(mutableMapOf())

    /**
     * Caches in memory data from DB.
     */
    override suspend fun cacheChannelConfigs() {
        channelConfigs += channelConfigDao.selectAll().map(ChannelConfigEntity::toModel)
            .associateBy(ChannelConfig::type)
    }

    /**
     * Select the [ChannelConfig] for a channel type.
     */
    override fun selectChannelConfig(channelType: String): ChannelConfig? {
        return channelConfigs[channelType]
    }

    /**
     * Writes many [ChannelConfig]
     */
    override suspend fun insertChannelConfigs(configs: Collection<ChannelConfig>) {
        // Channel configs are keyed by type, so a page of same-type channels yields many configs
        // that collapse to one row. Dedup by type to avoid the redundant per-row writes.
        val configsByType = configs.associateBy(ChannelConfig::type)

        // update the local configs
        channelConfigs += configsByType

        // insert into room db
        store.write { channelConfigDao.insert(configsByType.values.map(ChannelConfig::toEntity)) }
    }

    /**
     * Writes [ChannelConfig]
     */
    override suspend fun insertChannelConfig(config: ChannelConfig) {
        channelConfigs += config.type to config
        store.write { channelConfigDao.insert(config.toEntity()) }
    }

    override suspend fun clear() = store.write {
        channelConfigDao.deleteAll()
    }
}
