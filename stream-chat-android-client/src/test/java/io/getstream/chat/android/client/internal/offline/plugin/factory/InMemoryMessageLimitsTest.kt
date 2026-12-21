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

import io.getstream.chat.android.client.api.ChannelMessageLimit
import io.getstream.chat.android.client.api.ChatClientConfig
import io.getstream.chat.android.client.api.MessageLimitConfig
import org.amshove.kluent.shouldBeEqualTo
import org.junit.jupiter.api.Test

internal class InMemoryMessageLimitsTest {

    private val limits = MessageLimitConfig(
        channelMessageLimits = linkedSetOf(
            ChannelMessageLimit(channelType = "livestream", baseLimit = 500),
            ChannelMessageLimit(channelType = "messaging", baseLimit = 1000),
            ChannelMessageLimit(channelType = "livestream", baseLimit = 50),
        ),
    )

    @Test
    fun `a database on disk has no message limits`() {
        val config = ChatClientConfig(offlineEnabled = true, messageLimitConfig = limits)

        config.inMemoryMessageLimits() shouldBeEqualTo emptyMap()
    }

    @Test
    fun `a database in memory takes the first limit of each channel type`() {
        val config = ChatClientConfig(offlineEnabled = false, messageLimitConfig = limits)

        config.inMemoryMessageLimits() shouldBeEqualTo mapOf("livestream" to 500, "messaging" to 1000)
    }

    @Test
    fun `a database in memory has no message limits when none are configured`() {
        ChatClientConfig(offlineEnabled = false).inMemoryMessageLimits() shouldBeEqualTo emptyMap()
    }
}
