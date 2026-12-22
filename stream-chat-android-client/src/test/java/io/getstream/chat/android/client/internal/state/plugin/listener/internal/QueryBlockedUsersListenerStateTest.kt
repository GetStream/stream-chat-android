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
import io.getstream.chat.android.models.UserBlock
import io.getstream.result.Error
import io.getstream.result.Result
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Date

internal class QueryBlockedUsersListenerStateTest {

    private val globalState = MutableGlobalState("me").apply {
        showCurrentUserState(CurrentUserState(blockedUserIds = listOf("user1")))
    }
    private val listener = QueryBlockedUsersListenerState(globalState)

    @Test
    fun `when queryBlockedUsers is successful, the blocked user ids should be set in the global state`() {
        listener.onQueryBlockedUsersResult(Result.Success(listOf(UserBlock(blockedBy = "me", userId = "user2", blockedAt = Date()))))

        assertEquals(listOf("user2"), globalState.blockedUserIds.value)
    }

    @Test
    fun `when queryBlockedUsers is unsuccessful, the blocked user ids should not be set in the global state`() {
        listener.onQueryBlockedUsersResult(Result.Failure(Error.GenericError("Generic error")))

        assertEquals(listOf("user1"), globalState.blockedUserIds.value)
    }
}
