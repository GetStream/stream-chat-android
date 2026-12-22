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

package io.getstream.chat.android.client.internal.state.plugin.state

import io.getstream.chat.android.client.api.MessageLimitConfig
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelMute
import io.getstream.chat.android.randomChannelMute
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

internal class StateRegistryChannelMutedTest {

    private val channelMutes = MutableStateFlow(emptyList<ChannelMute>())

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `a channel muted before its state is created is muted`(useLegacyChannelState: Boolean) {
        channelMutes.value = listOf(mute("123"))

        val registry = registry(useLegacyChannelState)

        assertTrue(registry.channel("messaging", "123").muted.value)
        assertFalse(registry.channel("messaging", "456").muted.value)
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `a channel follows the channel mutes after its state is created`(useLegacyChannelState: Boolean) {
        val muted = registry(useLegacyChannelState).channel("messaging", "123").muted
        assertFalse(muted.value)

        channelMutes.value = listOf(mute("456"), mute("123"))
        assertTrue(muted.value)

        channelMutes.value = listOf(mute("456"))
        assertFalse(muted.value)
    }

    private fun mute(channelId: String) = randomChannelMute(channel = Channel(type = "messaging", id = channelId))

    private fun registry(useLegacyChannelState: Boolean) = StateRegistry(
        userStateFlow = MutableStateFlow(null),
        latestUsers = MutableStateFlow(emptyMap()),
        activeLiveLocations = MutableStateFlow(emptyList()),
        job = Job(),
        now = { System.currentTimeMillis() },
        scope = TestScope(),
        messageLimitConfig = MessageLimitConfig(),
        useLegacyChannelState = useLegacyChannelState,
        channelMutes = channelMutes,
    )
}
