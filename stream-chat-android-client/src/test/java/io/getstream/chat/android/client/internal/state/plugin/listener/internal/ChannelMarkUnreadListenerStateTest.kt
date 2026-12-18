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

package io.getstream.chat.android.client.internal.state.plugin.listener.internal

import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.channel.state.ChannelState
import io.getstream.chat.android.models.ChannelCapabilities
import io.getstream.chat.android.models.ChannelData
import io.getstream.result.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

internal class ChannelMarkUnreadListenerStateTest {

    private val channelType = "messaging"
    private val channelId = "123"

    @ParameterizedTest(name = "{0}")
    @MethodSource("capabilities")
    fun `onChannelMarkUnreadPrecondition runs the request only when the user has read state or it is unknown`(
        testName: String,
        ownCapabilities: Set<String>?,
        succeeds: Boolean,
    ) = runTest {
        val channelState = ownCapabilities?.let { capabilities ->
            mock<ChannelState> {
                on { it.channelData } doReturn MutableStateFlow(
                    ChannelData(id = channelId, type = channelType, ownCapabilities = capabilities),
                )
            }
        }
        val stateRegistry: StateRegistry = mock {
            on { it.activeChannel(channelType, channelId) } doReturn channelState
        }
        // when
        val result = ChannelMarkUnreadListenerState(stateRegistry).onChannelMarkUnreadPrecondition(channelType, channelId)
        // then
        assertInstanceOf(
            if (succeeds) Result.Success::class.java else Result.Failure::class.java,
            result,
        )
    }

    companion object {

        @JvmStatic
        fun capabilities() = listOf(
            // (test name, ownCapabilities or null for a channel not loaded, succeeds)
            Arguments.of("channel not loaded", null, true),
            Arguments.of("no capabilities yet", emptySet<String>(), true),
            Arguments.of("with mark-read", setOf(ChannelCapabilities.MARK_READ), true),
            Arguments.of("read-events only", setOf(ChannelCapabilities.READ_EVENTS), false),
        )
    }
}
