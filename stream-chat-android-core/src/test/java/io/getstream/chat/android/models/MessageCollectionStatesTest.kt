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

package io.getstream.chat.android.models

import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomMessageCollection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

internal class MessageCollectionStatesTest {

    @Test
    fun `The states follow the order of the references`() {
        val dune = randomMessageCollection(name = "movies", id = "dune")
        val message = randomMessage(
            syncStatus = SyncStatus.COMPLETED,
            collectionRefs = listOf("movies:gone", "movies:dune"),
            collections = mapOf(
                "movies:dune" to dune,
                "movies:gone" to randomMessageCollection(status = MessageCollection.Status.NOT_FOUND),
            ),
        )

        assertEquals(
            listOf(MessageCollectionState.NotFound("movies:gone"), MessageCollectionState.Resolved("movies:dune", dune)),
            message.collectionStates,
        )
    }

    @ParameterizedTest
    @EnumSource(SyncStatus::class, names = ["SYNC_NEEDED", "IN_PROGRESS", "AWAITING_ATTACHMENTS"])
    fun `While a send or an edit waits for the server, only references without data are pending`(status: SyncStatus) {
        val dune = randomMessageCollection()
        val message = randomMessage(
            syncStatus = status,
            collectionRefs = listOf("movies:dune", "movies:added"),
            collections = mapOf("movies:dune" to dune),
        )

        assertEquals(
            listOf(MessageCollectionState.Resolved("movies:dune", dune), MessageCollectionState.Pending("movies:added")),
            message.collectionStates,
        )
    }

    @ParameterizedTest
    @EnumSource(SyncStatus::class, names = ["COMPLETED", "FAILED_PERMANENTLY"])
    fun `A reference without data is unavailable when nothing waits for the server`(status: SyncStatus) {
        val message = randomMessage(syncStatus = status, collectionRefs = listOf("movies:dune"))

        assertEquals(listOf(MessageCollectionState.Unavailable("movies:dune")), message.collectionStates)
    }

    @Test
    fun `A collection with a status this version does not know is unavailable`() {
        val message = randomMessage(
            syncStatus = SyncStatus.IN_PROGRESS,
            collectionRefs = listOf("movies:dune"),
            collections = mapOf("movies:dune" to randomMessageCollection(status = MessageCollection.Status("new"))),
        )

        assertEquals(listOf(MessageCollectionState.Unavailable("movies:dune")), message.collectionStates)
    }

    @Test
    fun `The data of a reference removed in an edit is left out`() {
        val message = randomMessage(
            collectionRefs = emptyList(),
            collections = mapOf("movies:dune" to randomMessageCollection()),
        )

        assertEquals(emptyList<MessageCollectionState>(), message.collectionStates)
    }
}
