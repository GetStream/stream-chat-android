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

import io.getstream.chat.android.client.internal.offline.repository.domain.user.internal.CurrentUserState
import io.getstream.chat.android.client.internal.state.plugin.state.global.internal.MutableGlobalState
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.PushPreference
import io.getstream.chat.android.models.PushPreferenceLevel
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomUser
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

internal class FetchCurrentUserListenerStateTest {

    private val me = randomUser(id = "me")
    private val clientState: ClientState = mock { on { user } doReturn MutableStateFlow<User?>(me) }
    private val globalState = MutableGlobalState(me.id)
    private val listener = FetchCurrentUserListenerState(clientState, globalState)

    @Test
    fun `a fetched current user changes what is kept for the current user`() = runTest {
        val fetched = me.copy(
            pushPreference = PushPreference(PushPreferenceLevel.mentions, disabledUntil = null),
            blockedUserIds = listOf("john"),
            totalUnreadCount = 7,
            unreadChannels = 3,
            unreadThreads = 2,
            banned = true,
        )

        listener.onFetchCurrentUserResult(Result.Success(fetched))

        assertEquals(
            CurrentUserState(
                totalUnreadCount = 7,
                unreadChannels = 3,
                unreadThreads = 2,
                mutes = fetched.mutes,
                channelMutes = fetched.channelMutes,
                blockedUserIds = listOf("john"),
                banned = true,
                pushPreference = fetched.pushPreference,
            ),
            globalState.currentUserState,
        )
    }

    @Test
    fun `a failed fetch changes nothing`() = runTest {
        listener.onFetchCurrentUserResult(Result.Failure(Error.GenericError("failed")))

        assertEquals(CurrentUserState(), globalState.currentUserState)
    }
}
