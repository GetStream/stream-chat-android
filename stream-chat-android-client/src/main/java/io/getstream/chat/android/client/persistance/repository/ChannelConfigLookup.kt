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

import io.getstream.chat.android.client.extensions.cidToTypeAndId
import io.getstream.chat.android.client.internal.offline.repository.domain.channel.internal.hasOwnConfig
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.Config

/**
 * The config of the channel [cid]: its own, from [activeChannel] or as saved on this device, else the one saved for
 * its type, which can carry the overrides of another channel of the type. Null when none is known.
 *
 * @param activeChannel The channel as held in memory, if it is.
 */
internal suspend fun RepositoryFacade.selectConfigOfChannel(cid: String, activeChannel: Channel?): Config? =
    activeChannel?.takeIf { it.hasOwnConfig }?.config
        ?: selectChannel(cid)?.takeIf { it.hasOwnConfig }?.config
        ?: selectChannelConfig(cid.cidToTypeAndId().first)?.config
