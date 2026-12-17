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

package io.getstream.chat.android.client.internal.offline.plugin.listener.internal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.integration.BaseRepositoryFacadeIntegrationTest
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.randomReaction
import io.getstream.result.Result
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.amshove.kluent.shouldBeEqualTo
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
internal class SendReactionListenerDatabaseIntegrationTest : BaseRepositoryFacadeIntegrationTest() {

    private val clientState: ClientState = mock { on { isNetworkAvailable } doReturn true }

    @Test
    fun `a reaction to a message that is not stored is sent without being stored`(): Unit = runBlocking {
        withTimeout(TIMEOUT_MILLIS) {
            val listener = SendReactionListenerDatabase(
                store = repositoryFacade.store,
                clientState = clientState,
                reactionsRepository = repositoryFacade,
                messageRepository = repositoryFacade,
                userRepository = repositoryFacade,
                ignoredChannelTypes = emptySet(),
                requiresStoredMessage = false,
            )
            val reaction = randomReaction(user = currentUser, userId = currentUser.id, deletedAt = null)

            val precondition = listener.onSendReactionPrecondition("messaging:123", currentUser, reaction)
            listener.onSendReactionRequest("messaging:123", reaction, false, false, currentUser)
            listener.onSendReactionResult(
                "messaging:123",
                reaction,
                false,
                currentUser,
                Result.Success(reaction.copy(syncStatus = SyncStatus.COMPLETED)),
            )

            precondition shouldBeEqualTo Result.Success(Unit)
            repositoryFacade.selectUserReactionToMessage(reaction.type, reaction.messageId, currentUser.id) shouldBeEqualTo
                null
        }
    }

    private companion object {
        private const val TIMEOUT_MILLIS = 10_000L
    }
}
