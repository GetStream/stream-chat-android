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

import io.getstream.chat.android.client.internal.state.plugin.logic.channel.internal.ChannelLogicImplWithRealState
import io.getstream.chat.android.client.internal.state.plugin.logic.internal.LogicRegistry
import io.getstream.chat.android.client.setup.state.ClientState
import io.getstream.chat.android.client.test.randomReactionNewEvent
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageCollectionState
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomMessageCollection
import io.getstream.result.Error
import io.getstream.result.Result
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

/** An event with the copy from before an edit arrives while the edit that adds a collection reference is in flight. */
internal class EditMessageWithEventInFlightTest {

    private val dune = randomMessageCollection(name = "movies", id = "dune")
    private val arrival = randomMessageCollection(name = "movies", id = "arrival")
    private val original = randomMessage(
        id = "message",
        cid = "messaging:general",
        parentId = null,
        user = User(id = "me"),
        syncStatus = SyncStatus.COMPLETED,
        deletedAt = null,
        deletedForMe = false,
        collectionRefs = listOf("movies:dune"),
        collections = mapOf("movies:dune" to dune),
    )
    private val edited = original.copy(collectionRefs = listOf("movies:dune", "movies:arrival"))

    private val channel = ChannelLogicImplWithRealState("messaging", "general", "me", TestScope())
    private val logicRegistry: LogicRegistry = mock {
        on(it.channelFromMessage(any())) doReturn channel.logic
        on(it.getActiveQueryThreadsLogic()) doReturn emptyList()
    }
    private val clientState: ClientState = mock { on(it.isNetworkAvailable) doReturn true }
    private val listener = EditMessageListenerState(logicRegistry, clientState)

    private val shown: Message get() = channel.state.messages.value.single()

    @Test
    fun `The answer of the edit brings back the added reference with its data`() = runTest {
        channel.state.upsertMessage(original)
        listener.onMessageEditRequest(edited)
        assertEquals(
            listOf(
                MessageCollectionState.Resolved("movies:dune", dune),
                MessageCollectionState.Pending("movies:arrival"),
            ),
            shown.collectionStates,
        )

        channel.logic.handleEvent(randomReactionNewEvent(cid = original.cid, message = original))
        assertEquals(listOf("movies:dune"), shown.collectionRefs)

        val answer = edited.copy(collections = mapOf("movies:dune" to dune, "movies:arrival" to arrival))
        listener.onMessageEditResult(edited, Result.Success(answer))
        assertEquals(
            listOf(
                MessageCollectionState.Resolved("movies:dune", dune),
                MessageCollectionState.Resolved("movies:arrival", arrival),
            ),
            shown.collectionStates,
        )
    }

    @Test
    fun `A refused edit keeps the added reference, as unavailable`() = runTest {
        channel.state.upsertMessage(original)
        listener.onMessageEditRequest(edited)
        channel.logic.handleEvent(randomReactionNewEvent(cid = original.cid, message = original))

        listener.onMessageEditResult(edited, Result.Failure(refusedByServer))

        assertEquals(SyncStatus.FAILED_PERMANENTLY, shown.syncStatus)
        assertEquals(
            listOf(
                MessageCollectionState.Resolved("movies:dune", dune),
                MessageCollectionState.Unavailable("movies:arrival"),
            ),
            shown.collectionStates,
        )
    }

    private val refusedByServer = Error.NetworkError(message = "refused", serverErrorCode = 4, statusCode = 400)
}
