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

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.MockChatClientBuilder
import io.getstream.chat.android.client.api.ChatClientConfig
import io.getstream.chat.android.client.api.state.GlobalState
import io.getstream.chat.android.client.api.state.StateRegistry
import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserState
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.persistance.repository.RepositoryFacade
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomChannelMute
import io.getstream.chat.android.randomDraftMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

@OptIn(ExperimentalCoroutinesApi::class)
internal class StreamStatePluginFactoryTest {

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `a channel state is muted when the global state's channel mutes hold its channel`(legacy: Boolean) {
        val user = User(id = "me")
        val userFlow = MutableStateFlow<User?>(user)
        val clientState = mock<ClientState> { on { it.user } doReturn userFlow }
        val repos = mock<RepositoryFacade> { on { observeLatestUsers() } doReturn MutableStateFlow(emptyMap()) }
        val client = mock<ChatClient> {
            on { inheritScope(any()) } doReturn TestScope()
            on { it.clientState } doReturn clientState
            on { repositoryFacade } doReturn repos
            on { scheduledMessages } doReturn MutableStateFlow(emptyList())
            on { serverClockOffset } doReturn mock()
        }
        MockChatClientBuilder { client }.build()

        val plugin = StreamStatePluginFactory(ChatClientConfig(useLegacyChannelLogic = legacy), mock()).get(user)
        val globalState = plugin.resolveDependency(GlobalState::class) as MutableGlobalState
        val muted = plugin.resolveDependency(StateRegistry::class)!!.channel("messaging", "123").muted
        assertFalse(muted.value)

        val mute = randomChannelMute(channel = Channel(type = "messaging", id = "123"))
        globalState.showCurrentUserState(CurrentUserState(channelMutes = listOf(mute)))

        assertTrue(muted.value)
    }

    @Test
    fun `the global state shows the draft messages that are stored`() {
        val user = User(id = "me")
        val draft = randomDraftMessage(parentId = null)
        val scope = TestScope()
        val clientState = mock<ClientState> { on { it.user } doReturn MutableStateFlow<User?>(user) }
        val repos = mock<RepositoryFacade> {
            on { observeLatestUsers() } doReturn MutableStateFlow(emptyMap())
            onBlocking { selectDraftMessages() } doReturn listOf(draft)
        }
        val client = mock<ChatClient> {
            on { inheritScope(any()) } doReturn scope
            on { it.clientState } doReturn clientState
            on { repositoryFacade } doReturn repos
            on { scheduledMessages } doReturn MutableStateFlow(emptyList())
            on { serverClockOffset } doReturn mock()
        }
        MockChatClientBuilder { client }.build()

        val plugin = StreamStatePluginFactory(ChatClientConfig(), mock()).get(user)
        scope.runCurrent()

        val globalState = plugin.resolveDependency(GlobalState::class)!!
        assertEquals(mapOf(draft.cid to draft), globalState.channelDraftMessages.value)
    }
}
