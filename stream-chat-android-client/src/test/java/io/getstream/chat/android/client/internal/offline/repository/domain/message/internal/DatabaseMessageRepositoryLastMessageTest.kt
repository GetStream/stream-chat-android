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

package io.getstream.chat.android.client.internal.offline.repository.domain.message.internal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.randomChannelEntity
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.client.internal.offline.repository.database.internal.testChatStore
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.randomMessage
import io.getstream.chat.android.randomUser
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date

@RunWith(AndroidJUnit4::class)
internal class DatabaseMessageRepositoryLastMessageTest {

    private lateinit var database: ChatDatabase
    private lateinit var sut: DatabaseMessageRepository

    @Before
    fun setUp() {
        database = createRoomDB()
        sut = DatabaseMessageRepository(
            testChatStore(),
            database.messageDao(),
            database.replyMessageDao(),
            database.pollDao(),
            { randomUser(id = it) },
            randomUser(id = "current-user"),
            emptySet(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `the last message of a channel is the newest one the server created`(): Unit = runTest {
        givenChannel()
        givenMessages(message("older", createdAt = 1_000), message("newest", createdAt = 3_000), message("middle", createdAt = 2_000))

        lastMessageIds() shouldBeEqualTo mapOf(CID to "newest")
    }

    @Test
    fun `a message not created by the server yet is the last one when it is newer`(): Unit = runTest {
        givenChannel()
        givenMessages(
            message("sent", createdAt = 2_000),
            message("pending", createdAt = null, createdLocallyAt = 3_000),
            message("older-pending", createdAt = null, createdLocallyAt = 2_500),
        )

        lastMessageIds() shouldBeEqualTo mapOf(CID to "pending")
    }

    @Test
    fun `a message not created by the server yet is not the last one when a created one is newer`(): Unit = runTest {
        givenChannel()
        givenMessages(message("sent", createdAt = 4_000), message("pending", createdAt = null, createdLocallyAt = 3_000))

        lastMessageIds() shouldBeEqualTo mapOf(CID to "sent")
    }

    @Test
    fun `a created message is compared by the date the server gave it`(): Unit = runTest {
        givenChannel()
        givenMessages(
            message("sent", createdAt = 4_000, createdLocallyAt = 1_000),
            message("pending", createdAt = null, createdLocallyAt = 3_000),
        )

        lastMessageIds() shouldBeEqualTo mapOf(CID to "sent")
    }

    @Test
    fun `a deleted message stays the last one`(): Unit = runTest {
        givenChannel()
        givenMessages(message("older", createdAt = 1_000), message("deleted", createdAt = 2_000, deletedAt = 2_500))

        lastMessageIds() shouldBeEqualTo mapOf(CID to "deleted")
    }

    @Test
    fun `a message deleted for the current user is not the last one`(): Unit = runTest {
        givenChannel()
        givenMessages(
            message("older", createdAt = 1_000),
            message("deleted-for-me", createdAt = 2_000).copy(deletedForMe = true),
            message("pending-deleted-for-me", createdAt = null, createdLocallyAt = 3_000).copy(deletedForMe = true),
        )

        lastMessageIds() shouldBeEqualTo mapOf(CID to "older")
    }

    @Test
    fun `a hard deleted message whose row is still stored is not the last one`(): Unit = runTest {
        givenChannel()
        givenMessages(message("older", createdAt = 1_000))
        sut.insertDeletedMessage(message("hard-deleted", createdAt = 2_000, deletedAt = 2_500), hard = true)
        sut.insertDeletedMessage(
            message("pending-hard-deleted", createdAt = null, createdLocallyAt = 3_000, deletedAt = 3_500),
            hard = true,
        )

        lastMessageIds() shouldBeEqualTo mapOf(CID to "older")
    }

    @Test
    fun `an ephemeral or error message is not the last one`(): Unit = runTest {
        givenChannel()
        givenMessages(
            message("regular", createdAt = 1_000),
            message("ephemeral", createdAt = 2_000, type = MessageType.EPHEMERAL),
            message("error", createdAt = 3_000, type = MessageType.ERROR),
            message("pending-error", createdAt = null, createdLocallyAt = 4_000, type = MessageType.ERROR),
        )

        lastMessageIds() shouldBeEqualTo mapOf(CID to "regular")
    }

    @Test
    fun `a system message is the last one`(): Unit = runTest {
        givenChannel()
        givenMessages(message("regular", createdAt = 1_000), message("system", createdAt = 2_000, type = MessageType.SYSTEM))

        lastMessageIds() shouldBeEqualTo mapOf(CID to "system")
    }

    @Test
    fun `a thread reply is the last one only when it is shown in the channel`(): Unit = runTest {
        givenChannel()
        givenMessages(
            message("parent", createdAt = 1_000),
            message("shown", createdAt = 2_000, parentId = "parent").copy(showInChannel = true),
            message("thread-only", createdAt = 3_000, parentId = "parent"),
            message("pending-thread-only", createdAt = null, createdLocallyAt = 4_000, parentId = "parent"),
        )

        lastMessageIds() shouldBeEqualTo mapOf(CID to "shown")
    }

    @Test
    fun `a message the channel truncation removed is not the last one`(): Unit = runTest {
        givenChannel(truncatedAt = Date(2_000))
        givenMessages(message("truncated", createdAt = 1_999), message("pending", createdAt = null, createdLocallyAt = 1_000))

        lastMessageIds() shouldBeEqualTo mapOf(CID to "pending")
    }

    @Test
    fun `a message created at the channel truncation is the last one`(): Unit = runTest {
        givenChannel(truncatedAt = Date(2_000))
        givenMessages(message("at", createdAt = 2_000))

        lastMessageIds() shouldBeEqualTo mapOf(CID to "at")
    }

    @Test
    fun `a message from before the date the channel hides its messages is not the last one`(): Unit = runTest {
        givenChannel(hideMessagesBefore = Date(2_000))
        givenMessages(
            message("hidden", createdAt = 2_000),
            message("hidden-pending", createdAt = null, createdLocallyAt = 1_000),
        )

        lastMessageIds() shouldBeEqualTo emptyMap()
    }

    @Test
    fun `a message from after the date the channel hides its messages is the last one`(): Unit = runTest {
        givenChannel(hideMessagesBefore = Date(2_000))
        givenMessages(message("hidden", createdAt = 1_000), message("visible", createdAt = 2_001))

        lastMessageIds() shouldBeEqualTo mapOf(CID to "visible")
    }

    @Test
    fun `each channel gets its own last message and a channel without messages none`(): Unit = runTest {
        givenChannel()
        givenChannel(id = "other")
        givenChannel(id = "empty")
        givenMessages(
            message("one", createdAt = 1_000),
            message("two", createdAt = 5_000, cid = "$TYPE:other"),
            message("not-asked", createdAt = 9_000, cid = "$TYPE:not-asked"),
        )

        lastMessageIds(CID, "$TYPE:other", "$TYPE:empty", "$TYPE:missing") shouldBeEqualTo
            mapOf(CID to "one", "$TYPE:other" to "two")
    }

    private suspend fun lastMessageIds(vararg cids: String = arrayOf(CID)): Map<String, String> =
        sut.selectLastMessagesForChannels(cids.toList()).associate { it.cid to it.id }

    private suspend fun givenChannel(id: String = ID, truncatedAt: Date? = null, hideMessagesBefore: Date? = null) {
        database.channelStateDao().insert(
            randomChannelEntity(
                type = TYPE,
                channelId = id,
                truncatedAt = truncatedAt,
                hideMessagesBefore = hideMessagesBefore,
            ),
        )
    }

    private suspend fun givenMessages(vararg messages: Message) {
        messages.forEach { database.messageDao().insert(it.toEntity()) }
    }

    private fun message(
        id: String,
        createdAt: Long?,
        createdLocallyAt: Long? = null,
        deletedAt: Long? = null,
        parentId: String? = null,
        cid: String = CID,
        type: String = MessageType.REGULAR,
    ): Message = randomMessage(
        id = id,
        cid = cid,
        createdAt = createdAt?.let(::Date),
        createdLocallyAt = createdLocallyAt?.let(::Date),
        deletedAt = deletedAt?.let(::Date),
        parentId = parentId,
        showInChannel = false,
        type = type,
        replyTo = null,
        poll = null,
    ).copy(deletedForMe = false)

    private companion object {
        private const val TYPE = "messaging"
        private const val ID = "channel"
        private const val CID = "$TYPE:$ID"
    }
}
