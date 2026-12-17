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
import io.getstream.chat.android.client.extensions.getCreatedAtOrNull
import io.getstream.chat.android.client.internal.offline.createRoomDB
import io.getstream.chat.android.client.internal.offline.repository.database.internal.ChatDatabase
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.MessageType
import io.getstream.chat.android.randomMessage
import kotlinx.coroutines.test.runTest
import org.amshove.kluent.shouldBeEqualTo
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date

@RunWith(AndroidJUnit4::class)
internal class MessageDaoSortOrderTest {

    private lateinit var database: ChatDatabase
    private lateinit var messageDao: MessageDao

    private val first = message(id = "first", createdAt = Date(1_000))

    // The server created it after `third`, but it was sent from this device before it.
    private val own = message(id = "own", createdAt = Date(5_000), createdLocallyAt = Date(2_000))
    private val third = message(id = "third", createdAt = Date(3_000))
    private val pending = message(id = "pending", createdAt = null, createdLocallyAt = Date(4_000))

    // The server created it before `own`, but this device's clock was ahead when it was sent.
    private val ahead = message(id = "ahead", createdAt = Date(1_500), createdLocallyAt = Date(6_000))
    private val messages = listOf(third, ahead, pending, first, own)

    @Before
    fun setUp() {
        database = createRoomDB()
        messageDao = database.messageDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `channel messages are read in the order the message list shows them`(): Unit = runTest {
        givenMessages(messages)

        val newestFirst = messageDao.messagesForChannel(CID).ids()

        newestFirst shouldBeEqualTo listOf("ahead", "pending", "third", "own", "first")
        newestFirst.reversed() shouldBeEqualTo messages.sortedBy { it.getCreatedAtOrNull() }.map(Message::id)
    }

    @Test
    fun `a page of channel messages holds the newest ones of the message list`(): Unit = runTest {
        givenMessages(messages)

        messageDao.messagesForChannel(CID, limit = 2).ids() shouldBeEqualTo listOf("ahead", "pending")
    }

    @Test
    fun `messages newer than a date are the ones after it in the message list`(): Unit = runTest {
        givenMessages(messages)

        messageDao.messagesForChannelNewerThan(CID, sortAt = Date(2_000)).ids() shouldBeEqualTo
            listOf("third", "pending", "ahead")
        messageDao.messagesForChannelEqualOrNewerThan(CID, sortAt = Date(3_000)).ids() shouldBeEqualTo
            listOf("third", "pending", "ahead")
    }

    @Test
    fun `messages older than a date are the ones before it in the message list`(): Unit = runTest {
        givenMessages(messages)

        messageDao.messagesForChannelOlderThan(CID, sortAt = Date(4_000)).ids() shouldBeEqualTo
            listOf("third", "own", "first")
        messageDao.messagesForChannelEqualOrOlderThan(CID, sortAt = Date(4_000)).ids() shouldBeEqualTo
            listOf("pending", "third", "own", "first")
    }

    @Test
    fun `thread messages are read in the order the thread shows them`(): Unit = runTest {
        val replies = listOf(third, ahead, pending, own).map { it.copy(parentId = first.id) }
        givenMessages(replies + first)

        messageDao.messagesForThread(first.id).ids() shouldBeEqualTo
            listOf("ahead", "pending", "third", "own", "first")
    }

    @Test
    fun `local only messages are read in the order the message list shows them`(): Unit = runTest {
        givenMessages(messages)

        val localOnly = messageDao.selectBySyncStatusOrTypeForChannel(
            cid = CID,
            syncStatuses = emptyList(),
            types = listOf(MessageType.REGULAR),
        ).ids()

        localOnly shouldBeEqualTo listOf("first", "own", "third", "pending", "ahead")
        localOnly shouldBeEqualTo messages.sortedBy { it.getCreatedAtOrNull() }.map(Message::id)
    }

    private suspend fun givenMessages(messages: List<Message>) {
        messages.forEach { messageDao.insert(it.toEntity()) }
    }

    private fun List<MessageEntity>.ids(): List<String> = map { it.messageInnerEntity.id }

    private fun message(id: String, createdAt: Date?, createdLocallyAt: Date? = null): Message = randomMessage(
        id = id,
        cid = CID,
        createdAt = createdAt,
        createdLocallyAt = createdLocallyAt,
        parentId = null,
        type = MessageType.REGULAR,
        replyTo = null,
        poll = null,
    )

    private companion object {
        private const val CID = "messaging:sorted"
    }
}
